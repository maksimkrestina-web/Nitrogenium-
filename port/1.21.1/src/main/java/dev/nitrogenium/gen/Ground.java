package dev.nitrogenium.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.BlockColumn;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import net.minecraft.world.level.levelgen.WorldGenerationContext;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Grass, sand, deepslate and the rest of what lies on the rock. The game's own rules decide, but they are only asked
 * where the answer is open, with the rules of other biomes taken out, and on a plain array instead of the chunk.
 */
public final class Ground implements BlockColumn, Supplier<Holder<Biome>> {
	private static final BlockState AIR = Blocks.AIR.defaultBlockState(), OUTSIDE = Blocks.VOID_AIR.defaultBlockState();
	private static final int MOST = 120;

	/** The game's own special shapes; they need the system's insides. */
	public interface Shapes {
		void nitrogenium$pillars(BlockColumn c, int x, int z, int height, ChunkAccess chunk);

		void nitrogenium$icebergs(int least, Biome biome, BlockColumn c, BlockPos.MutableBlockPos pos, int x, int z, int height);

		BlockState nitrogenium$rock();
	}

	private final Zoom zoom = new Zoom();
	private byte[] kinds = new byte[0];
	private int minY, height;
	private BlockState[] states = new BlockState[MOST + 8];
	private boolean[] air = new boolean[MOST + 8], fluid = new boolean[MOST + 8];
	private int count;
	private final int[] tally = new int[MOST + 8];
	private long dirty;

	private ChunkAccess chunk;
	private Heightmap[] maps = new Heightmap[0];
	private Heightmap.Types[] types = new Heightmap.Types[0];
	private boolean[][] opaque = new boolean[0][];
	private int x, z, at;
	private Holder<Biome> biome;
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private final Map<Holder<Biome>, SurfaceRules.SurfaceRule> rules = new IdentityHashMap<>();

	/** false: nothing has been done, the game has to do it. */
	public boolean build(Rules plan, SurfaceSystem system, RandomState random, BiomeManager biomes, Registry<Biome> registry, boolean legacy, WorldGenerationContext heights, ChunkAccess chunk, NoiseChunk noise) {
		if (!open(chunk)) return false;
		Shapes shapes = (Shapes) system;
		BlockState rock = shapes.nitrogenium$rock();
		int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
		zoom.open(biomes, x0, minY, z0, height);
		SurfaceRules.Context context = new SurfaceRules.Context(system, random, chunk, noise, p -> zoom.at(p.getX(), p.getY(), p.getZ()), registry, heights);
		BlockPos.MutableBlockPos spare = new BlockPos.MutableBlockPos();
		Heightmap surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
		int stone = kind(rock);
		for (int k = 0; k < 16; k++) {
			for (int l = 0; l < 16; l++) {
				x = x0 + k;
				z = z0 + l;
				at = l << 4 | k;
				int top = surface.getFirstAvailable(k, l);
				Holder<Biome> over = zoom.at(x, legacy ? 0 : top, z);
				if (over.is(Biomes.ERODED_BADLANDS)) {
					shapes.nitrogenium$pillars(this, x, z, top, chunk);
				}
				context.updateXZ(x, z);
				column(plan, context, stone, surface.getFirstAvailable(k, l));
				if (over.is(Biomes.FROZEN_OCEAN) || over.is(Biomes.DEEP_FROZEN_OCEAN)) {
					shapes.nitrogenium$icebergs(context.getMinSurfaceLevel(), over.value(), this, spare, x, z, top);
				}
			}
		}
		close();
		return true;
	}

	private void column(Rules plan, SurfaceRules.Context context, int stone, int from) {
		byte[] kinds = this.kinds;
		int rough = plan.asksGround ? context.getMinSurfaceLevel() : Integer.MAX_VALUE, depth = 0, water = Integer.MIN_VALUE, floor = 0, low = lowest(), thick = plan.thick(context.surfaceDepth);
		BlockState rock = states[stone];
		boolean known = false;
		for (int y = Math.min(from, minY + height - 1); y >= minY; y--) {
			int i = y - minY << 8 | at, k = kinds[i];
			if (air[k]) {
				depth = 0;
				water = Integer.MIN_VALUE;
				known = false;
				continue;
			}
			if (fluid[k]) {
				if (water == Integer.MIN_VALUE) water = y + 1;
				known = false;
				continue;
			}
			depth++;
			if (!known) {
				known = true;
				int v = y - 1;
				while (v >= minY && solid(v)) v--;
				floor = v + 1;
			}
			if (k != stone) continue;
			int about = (y >= rough ? Rules.OVER : 0) | (depth > thick && y - floor + 1 > thick ? Rules.INSIDE : 0) | (water == Integer.MIN_VALUE ? Rules.DRY : 0);
			Object o = plan.table[about][y - minY];
			if (o == null || o == rock) continue;
			BlockState s;
			if (o == Rules.ASK) {
				biome = zoom.at(x, y, z);
				SurfaceRules.SurfaceRule rule = rule(plan, context);
				if (rule == null) continue;
				context.lastUpdateY++;
				context.biome = this;
				context.blockY = y;
				context.waterHeight = water;
				context.stoneDepthBelow = y - floor + 1;
				context.stoneDepthAbove = depth;
				s = rule.tryApply(x, y, z);
				if (s == null) continue;
			} else {
				s = (BlockState) o;
			}
			int n = kind(s);
			if (y <= low - 2) {
				kinds[i] = (byte) n;
				dirty |= 1L << (y - minY >> 4);
			} else {
				set(y, n);
				low = lowest();
			}
			if (fluid[n]) chunk.markPosForPostprocessing(pos.set(x, y, z));
		}
	}

	private SurfaceRules.SurfaceRule rule(Rules plan, SurfaceRules.Context context) {
		SurfaceRules.SurfaceRule r = rules.get(biome);
		if (r == null && !rules.containsKey(biome)) {
			SurfaceRules.RuleSource s = plan.of(biome);
			r = s == null ? null : s.apply(context);
			rules.put(biome, r);
		}
		return r;
	}

	/** The biome of the block the rules are looking at. */
	@Override
	public Holder<Biome> get() {
		return biome;
	}

	private boolean solid(int y) {
		int k = kinds[y - minY << 8 | at];
		return !air[k] && !fluid[k];
	}

	/** The lowest of the height maps in this column: what changes well under it changes none of them. */
	private int lowest() {
		int l = Integer.MAX_VALUE;
		for (Heightmap m : maps) l = Math.min(l, m.getFirstAvailable(at & 15, at >> 4));
		return l;
	}

	private int kind(BlockState s) {
		for (int i = 0; i < count; i++) if (states[i] == s) return i;
		if (count == states.length) {
			states = Arrays.copyOf(states, 128);
			air = Arrays.copyOf(air, 128);
			fluid = Arrays.copyOf(fluid, 128);
		}
		states[count] = s;
		air[count] = s.isAir();
		fluid[count] = !s.isAir() && !s.getFluidState().isEmpty();
		for (int i = 0; i < opaque.length; i++) opaque[i][count] = types[i].isOpaque().test(s);
		return count++;
	}

	private boolean open(ChunkAccess c) {
		if (c.getHeightAccessorForGeneration() != c || c.getHeight() > 1024) return false;
		minY = c.getMinBuildHeight();
		if (height != c.getHeight()) {
			height = c.getHeight();
			kinds = new byte[height << 8];
		}
		chunk = c;
		EnumSet<Heightmap.Types> after = c.getPersistedStatus().heightmapsAfter();
		types = after.toArray(new Heightmap.Types[0]);
		maps = new Heightmap[types.length];
		opaque = new boolean[types.length][128];
		for (int i = 0; i < types.length; i++) {
			if (!c.hasPrimedHeightmap(types[i])) return false;
			maps[i] = c.getOrCreateHeightmapUnprimed(types[i]);
		}
		count = 0;
		dirty = 0;
		rules.clear();
		kind(AIR);
		for (int s = 0; s < height >> 4; s++) {
			LevelChunkSection section = c.getSection(s);
			if (section.hasOnlyAir()) {
				Arrays.fill(kinds, s << 12, s + 1 << 12, (byte) 0);
				continue;
			}
			var data = section.getStates().data;
			int bits = data.storage().getBits();
			if (bits > 6) return false;
			int size = data.palette().getSize();
			if (count + size > MOST) return false;
			byte[] kind = new byte[1 << bits];
			for (int i = 0; i < size; i++) kind[i] = (byte) kind(data.palette().valueFor(i));
			int a = s << 12, end = a + 4096;
			if (bits == 0) {
				Arrays.fill(kinds, a, end, kind[0]);
				continue;
			}
			int each = 64 / bits, mask = (1 << bits) - 1;
			for (long v : data.storage().getRaw()) for (int b = 0; b < each && a < end; b++, v >>>= bits) kinds[a++] = kind[(int) v & mask];
		}
		return true;
	}

	private void close() {
		for (int s = 0; s < height >> 4; s++) {
			if ((dirty >> s & 1) == 0) continue;
			int[] n = tally;
			Arrays.fill(n, 0, count, 0);
			for (int i = s << 12, e = i + 4096; i < e; i++) n[kinds[i]]++;
			Writer.section(chunk.getSection(s), kinds, s << 12, states, n, count);
		}
		zoom.close();
		chunk = null;
		biome = null;
		rules.clear();
	}

	private void set(int y, int k) {
		int i = y - minY << 8 | at, cx = at & 15, cz = at >> 4;
		kinds[i] = (byte) k;
		dirty |= 1L << (y - minY >> 4);
		for (int m = 0; m < maps.length; m++) {
			int h = maps[m].getFirstAvailable(cx, cz);
			if (y <= h - 2) continue;
			boolean[] is = opaque[m];
			if (is[k]) {
				if (y >= h) maps[m].setHeight(cx, cz, y + 1);
			} else if (h - 1 == y) {
				int v = y - 1;
				while (v >= minY && !is[kinds[v - minY << 8 | at]]) v--;
				maps[m].setHeight(cx, cz, v + 1);
			}
		}
	}

	@Override
	public BlockState getBlock(int y) {
		return y < minY || y >= minY + height ? OUTSIDE : states[kinds[y - minY << 8 | at]];
	}

	@Override
	public void setBlock(int y, BlockState s) {
		if (y < minY || y >= minY + height) return;
		int k = kind(s);
		set(y, k);
		if (!s.getFluidState().isEmpty()) chunk.markPosForPostprocessing(pos.set(x, y, z));
	}
}
