package dev.nitrogenium.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.BlockReplacement;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.structure.templatesystem.AlwaysTrueTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockMatchTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockStateMatchTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.TagMatchTest;

import java.util.Arrays;
import java.util.List;

/**
 * Ore veins: the same balls on the same string of random numbers. A ball that lies inside what a column already holds is
 * passed over, sections are found once per vein, and which rock takes which ore is remembered per block state.
 */
public final class Lode {
	/** For tests: the game's own way. */
	public static boolean off;

	private static final ThreadLocal<Lode> OWN = ThreadLocal.withInitial(Lode::new);

	private double[] balls = new double[256];
	/** the vein's lowest and highest block in every column of its box */
	private int[] low = new int[256], high = new int[256];
	private final LevelChunkSection[] sections = new LevelChunkSection[4 * 4 * 26];

	private OreFeature ore;
	/** which target a block state goes to: its number, or -1; only for targets that look at nothing but the state */
	private final BlockState[] states = new BlockState[32];
	private final int[] takes = new int[32];
	private boolean plain;

	private WorldGenLevel world;
	private int cx, cz, bottom, floors;

	private Lode() {
	}

	public static boolean place(WorldGenLevel world, RandomSource random, BlockPos at, OreFeature ore) {
		return OWN.get().put(world, random, at, ore);
	}

	private boolean put(WorldGenLevel world, RandomSource random, BlockPos at, OreFeature ore) {
		int size = ore.size();
		float angle = random.nextFloat() * (float) Math.PI;
		float reach = size / 8.0F;
		int thick = Mth.ceil((size / 16.0F * 2.0F + 1.0F) / 2.0F);
		double x0 = at.getX() + Math.sin(angle) * reach;
		double x1 = at.getX() - Math.sin(angle) * reach;
		double z0 = at.getZ() + Math.cos(angle) * reach;
		double z1 = at.getZ() - Math.cos(angle) * reach;
		double y0 = at.getY() + random.nextInt(3) - 2;
		double y1 = at.getY() + random.nextInt(3) - 2;
		int bx = at.getX() - Mth.ceil(reach) - thick;
		int by = at.getY() - 2 - thick;
		int bz = at.getZ() - Mth.ceil(reach) - thick;
		int w = 2 * (Mth.ceil(reach) + thick);
		if (!ground(world, bx, by, bz, w)) return false;
		return dig(world, random, ore, size, x0, x1, z0, z1, y0, y1, bx, bz, w);
	}

	/** Whether the lowest corner is under the ground at any column of the box. */
	private static boolean ground(WorldGenLevel world, int bx, int by, int bz, int w) {
		if (!(world instanceof WorldGenRegion)) return world.anyHeightMatches(Heightmap.Types.OCEAN_FLOOR_WG, bx, bz, bx + w - 1, bz + w - 1, by, Integer.MAX_VALUE);
		for (int c = bx >> 4; c <= bx + w - 1 >> 4; c++) {
			for (int d = bz >> 4; d <= bz + w - 1 >> 4; d++) {
				Heightmap map = world.getChunk(c, d).getHeightmap(Heightmap.Types.OCEAN_FLOOR_WG);
				if (by > ((Peaks) map).nitrogenium$peak()) continue;
				int xa = Math.max(bx, c << 4), xb = Math.min(bx + w - 1, (c << 4) + 15), za = Math.max(bz, d << 4), zb = Math.min(bz + w - 1, (d << 4) + 15);
				for (int x = xa; x <= xb; x++) for (int z = za; z <= zb; z++) if (map.getFirstAvailable(x & 15, z & 15) >= by) return true;
			}
		}
		return false;
	}

	private boolean dig(WorldGenLevel world, RandomSource random, OreFeature ore, int size, double x0, double x1, double z0, double z1, double y0, double y1, int bx, int bz, int w) {
		if (balls.length < size * 4) balls = new double[size * 4];
		double[] b = balls;
		double widest = 0.0;
		for (int i = 0; i < size; i++) {
			float t = (float) i / size;
			double x = Mth.lerp((double) t, x0, x1);
			double y = Mth.lerp((double) t, y0, y1);
			double z = Mth.lerp((double) t, z0, z1);
			double s = random.nextDouble() * size / 16.0;
			double r = ((Mth.sin((float) Math.PI * t) + 1.0F) * s + 1.0) / 2.0;
			b[i * 4] = x;
			b[i * 4 + 1] = y;
			b[i * 4 + 2] = z;
			b[i * 4 + 3] = r;
			widest = Math.max(widest, r);
		}
		// balls inside others are left out
		double step = Mth.length(x1 - x0, y1 - y0, z1 - z0) / size;
		for (int i = 0; i < size - 1; i++) {
			double r = b[i * 4 + 3];
			if (r <= 0.0) continue;
			for (int j = i + 1; j < size; j++) {
				double q = b[j * 4 + 3];
				if (q <= 0.0) continue;
				double far = (j - i) * step, more = r - q;
				if (more * more > far * far) {
					if (!(more > 0.0)) {
						b[i * 4 + 3] = -1.0;
						break;
					}
					b[j * 4 + 3] = -1.0;
				}
				if (far > widest) break;
			}
		}
		if (low.length < w * w) {
			low = new int[w * w];
			high = new int[w * w];
		}
		int[] low = this.low, high = this.high;
		Arrays.fill(low, 0, w * w, Integer.MAX_VALUE);
		Arrays.fill(high, 0, w * w, Integer.MIN_VALUE);
		int least = world.getMinY(), most = world.getMaxY();
		int west = w, east = -1, north = w, south = -1;
		for (int i = 0; i < size; i++) {
			double r = b[i * 4 + 3];
			if (r < 0.0) continue;
			double x = b[i * 4], z = b[i * 4 + 2], middle = b[i * 4 + 1] - 0.5, whole = r * r;
			int xa = Math.max(Mth.floor(x - r), bx), za = Math.max(Mth.floor(z - r), bz);
			int xb = Math.min(Math.max(Mth.floor(x + r), xa), bx + w - 1), zb = Math.min(Math.max(Mth.floor(z + r), za), bz + w - 1);
			west = Math.min(west, xa - bx);
			east = Math.max(east, xb - bx);
			north = Math.min(north, za - bz);
			south = Math.max(south, zb - bz);
			for (int px = xa; px <= xb; px++) {
				double dx = px + 0.5 - x, left = whole - dx * dx;
				if (left <= 0.0) continue;
				int row = (px - bx) * w - bz;
				for (int pz = za; pz <= zb; pz++) {
					double dz = pz + 0.5 - z, rest = left - dz * dz;
					if (rest <= 0.0) continue;
					int k = row + pz;
					// how far this ball may go up and down without getting past what the column has; the last bit is left out of it
					double room = Math.min(middle - low[k] + 1.0, high[k] + 1.0 - middle) - 1.0E-9;
					if (room > 0.0 && rest <= room * room) continue;
					double half = Math.sqrt(rest);
					int ya = Math.max(Mth.floor(middle - half) + 1, least), yb = Math.min(Mth.ceil(middle + half) - 1, most);
					if (ya > yb) continue;
					low[k] = Math.min(low[k], ya);
					high[k] = Math.max(high[k], yb);
				}
			}
		}
		learn(ore);
		open(world, bx, bz);
		boolean free = world instanceof WorldGenRegion g && !g.getChunk(g.getCenter().x(), g.getCenter().z()).isUpgrading();
		float chance = ore.discardChanceOnAirExposure();
		List<BlockReplacement> targets = ore.targetStates();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		long open = Long.MIN_VALUE;
		int put = 0;
		for (int i = west; i <= east; i++) {
			int x = bx + i;
			for (int j = north; j <= south; j++) {
				int from = low[i * w + j], to = high[i * w + j];
				if (from == Integer.MAX_VALUE) continue;
				int z = bz + j;
				long chunk = (long) (x >> 4) << 32 | (z >> 4) & 0xFFFFFFFFL;
				boolean all = chunk == open;
				if (!all) {
					all = world.ensureCanWrite(p.set(x, from, z)) && (to == from || world.ensureCanWrite(p.set(x, to, z)));
					if (all && free) open = chunk; // it hangs on nothing but the chunk
				}
				LevelChunkSection s = null;
				int of = Integer.MIN_VALUE;
				for (int y = from; y <= to; y++) {
					if (!all && !world.ensureCanWrite(p.set(x, y, z))) continue;
					if (y >> 4 != of) s = section(x, of = y >> 4, z);
					if (s == null) continue;
					BlockState here = s.getBlockState(x & 15, y & 15, z & 15);
					int t = -1;
					if (plain) t = takes(here, targets);
					else for (int n = 0; n < targets.size() && t < 0; n++) if (targets.get(n).target().test(here, p.set(x, y, z), random)) t = n;
					if (t < 0) continue;
					if (chance > 0.0F && (chance >= 1.0F || random.nextFloat() < chance) && airy(x, y, z)) continue;
					s.setBlockState(x & 15, y & 15, z & 15, targets.get(t).state(), false);
					put++;
				}
			}
		}
		Arrays.fill(sections, null);
		this.world = null;
		return put > 0;
	}

	private void learn(OreFeature ore) {
		if (this.ore == ore) return;
		this.ore = ore;
		Arrays.fill(states, null);
		plain = true;
		for (BlockReplacement t : ore.targetStates()) {
			Class<? extends RuleTest> c = t.target().getClass();
			if (c != TagMatchTest.class && c != BlockMatchTest.class && c != BlockStateMatchTest.class && c != AlwaysTrueTest.class) plain = false;
		}
	}

	private int takes(BlockState s, List<BlockReplacement> targets) {
		int at = System.identityHashCode(s) & 31;
		if (states[at] == s) return takes[at];
		int t = -1;
		for (int i = 0; i < targets.size() && t < 0; i++) if (targets.get(i).target().test(s, BlockPos.ZERO, null)) t = i;
		states[at] = s;
		return takes[at] = t;
	}

	private void open(WorldGenLevel world, int bx, int bz) {
		this.world = world;
		cx = (bx >> 4) - 1;
		cz = (bz >> 4) - 1;
		bottom = world.getMinY() >> 4;
		floors = world.getHeight() >> 4;
	}

	/** Blocks along, a section's number up. */
	private LevelChunkSection section(int x, int section, int z) {
		int s = section - bottom;
		if (s < 0 || s >= floors) return null;
		int i = (x >> 4) - cx, j = (z >> 4) - cz;
		if (s >= 26 || i < 0 || j < 0 || i > 3 || j > 3) return world.getChunk(x >> 4, z >> 4).getSection(s);
		int k = (i * 4 + j) * 26 + s;
		LevelChunkSection q = sections[k];
		return q != null ? q : (sections[k] = world.getChunk(x >> 4, z >> 4).getSection(s));
	}

	private boolean air(int x, int y, int z) {
		LevelChunkSection s = section(x, y >> 4, z);
		return s == null || s.getBlockState(x & 15, y & 15, z & 15).isAir();
	}

	private boolean airy(int x, int y, int z) {
		return air(x, y - 1, z) || air(x, y + 1, z) || air(x, y, z - 1) || air(x, y, z + 1) || air(x - 1, y, z) || air(x + 1, y, z);
	}
}
