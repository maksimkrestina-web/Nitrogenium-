package dev.nitrogenium.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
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
 * Ore veins: the same balls on the same string of random numbers. Sections are found once per vein, places already
 * seen are kept in a reused set, and which rock takes which ore is remembered per block state.
 */
public final class Lode {
	/** For tests: the game's own way. */
	public static boolean off;

	private static final ThreadLocal<Lode> OWN = ThreadLocal.withInitial(Lode::new);

	private double[] balls = new double[256];
	private long[] seen = new long[256];
	private double[] along = new double[64], up = new double[64], across = new double[64];
	private final LevelChunkSection[] sections = new LevelChunkSection[4 * 4 * 26];

	private OreFeature ore;
	/** Bit per target: 0 cannot be, 1 can be; negative: the rule rolls dice, the game's way then. */
	private final BlockState[] states = new BlockState[32];
	private final long[] takes = new long[32];
	private boolean plain;

	private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
	private WorldGenLevel world;
	private int cx;
	private int cz;
	private int bottom;
	private int floors;

	private Lode() {
	}

	public static boolean place(WorldGenLevel world, RandomSource random, BlockPos at, OreFeature ore) {
		return OWN.get().put(world, random, at, ore);
	}

	private boolean put(WorldGenLevel world, RandomSource random, BlockPos at, OreFeature ore) {
		float angle = random.nextFloat() * (float) Math.PI;
		float reach = ore.size() / 8.0F;
		int thick = Mth.ceil((ore.size() / 16.0F * 2.0F + 1.0F) / 2.0F);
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
		int h = 2 * (2 + thick);
		if (!ground(world, bx, by, bz, w)) return false;
		return dig(world, random, ore, x0, x1, z0, z1, y0, y1, bx, by, bz, w, h);
	}

	/** Whether the lowest corner is under the ground at any column of the box. */
	private static boolean ground(WorldGenLevel world, int bx, int by, int bz, int w) {
		for (int c = bx >> 4; c <= bx + w >> 4; c++) {
			for (int d = bz >> 4; d <= bz + w >> 4; d++) {
				ChunkAccess chunk = world.getChunk(c, d);
				// one question to the chunk makes sure the map is there; a finished chunk answers with another map
				chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, bx & 15, bz & 15);
				Heightmap map = chunk instanceof ImposterProtoChunk ? null : chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
				if (map != null && by > ((Peaks) map).nitrogenium$peak()) continue;
				int xa = Math.max(bx, c << 4), xb = Math.min(bx + w, (c << 4) + 15), za = Math.max(bz, d << 4), zb = Math.min(bz + w, (d << 4) + 15);
				for (int x = xa; x <= xb; x++) for (int z = za; z <= zb; z++) {
					if (by <= (map != null ? map.getFirstAvailable(x & 15, z & 15) : chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x & 15, z & 15) + 1)) return true;
				}
			}
		}
		return false;
	}

	private boolean dig(WorldGenLevel world, RandomSource random, OreFeature ore, double x0, double x1, double z0, double z1, double y0, double y1, int bx, int by, int bz, int w, int h) {
		int size = ore.size(), put = 0;
		if (balls.length < size * 4) balls = new double[size * 4];
		double[] b = balls;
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
		}
		// balls inside others are left out; those further along the string than the widest differs from the narrowest cannot be
		double least = Double.MAX_VALUE, most = 0.0;
		for (int i = 0; i < size; i++) {
			least = Math.min(least, b[i * 4 + 3]);
			most = Math.max(most, b[i * 4 + 3]);
		}
		double step = Math.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0) + (z1 - z0) * (z1 - z0)) / size;
		int reach = (int) Math.min(size, Math.ceil((most - least) * 1.001 / step) + 1.0);
		for (int i = 0; i < size - 1; i++) {
			if (b[i * 4 + 3] <= 0.0) continue;
			for (int j = i + 1, e = Math.min(size, i + 1 + reach); j < e; j++) {
				if (b[j * 4 + 3] <= 0.0) continue;
				double dx = b[i * 4] - b[j * 4], dy = b[i * 4 + 1] - b[j * 4 + 1], dz = b[i * 4 + 2] - b[j * 4 + 2], dr = b[i * 4 + 3] - b[j * 4 + 3];
				if (dr * dr > dx * dx + dy * dy + dz * dz) {
					if (dr > 0.0) b[j * 4 + 3] = -1.0;
					else b[i * 4 + 3] = -1.0;
				}
			}
		}
		if (along.length < w + h) {
			along = new double[w + h];
			up = new double[w + h];
			across = new double[w + h];
		}
		// a number for every row of blocks along z, a bit for every block that has been looked at
		int rows = w * h;
		if (seen.length < rows) seen = new long[rows * 2];
		else Arrays.fill(seen, 0, rows, 0L);
		learn(ore);
		open(world, bx, bz);
		int low = world.getMinY(), high = low + world.getHeight();
		for (int i = 0; i < size; i++) {
			double r = b[i * 4 + 3];
			if (r < 0.0) continue;
			double x = b[i * 4], y = b[i * 4 + 1], z = b[i * 4 + 2];
			int xa = Math.max(Mth.floor(x - r), bx), ya = Math.max(Mth.floor(y - r), by), za = Math.max(Mth.floor(z - r), bz);
			int xb = Math.max(Mth.floor(x + r), xa), yb = Math.max(Mth.floor(y + r), ya), zb = Math.max(Mth.floor(z + r), za);
			// the parts of the distance that hang on one coordinate alone
			for (int v = xa; v <= xb; v++) {
				double d = (v + 0.5 - x) / r;
				along[v - xa] = d * d;
			}
			for (int v = ya; v <= yb; v++) {
				double d = (v + 0.5 - y) / r;
				up[v - ya] = d * d;
			}
			int mid = 0, last = zb - za;
			for (int v = za; v <= zb; v++) {
				double d = (v + 0.5 - z) / r;
				across[v - za] = d * d;
				if (d * d < across[mid]) mid = v - za;
			}
			int from = mid, to = mid;
			for (int px = xa; px <= xb; px++) {
				double dx = along[px - xa];
				if (dx >= 1.0) continue;
				for (int py = ya; py <= yb; py++) {
					double dy = dx + up[py - ya];
					if (dy >= 1.0 || py < low || py >= high || dy + across[mid] >= 1.0) continue;
					// what lies inside the ball lies side by side, and about where it did in the row before
					if (dy + across[from] < 1.0) {
						while (from > 0 && dy + across[from - 1] < 1.0) from--;
					} else {
						do from++; while (dy + across[from] >= 1.0);
					}
					if (dy + across[to] < 1.0) {
						while (to < last && dy + across[to + 1] < 1.0) to++;
					} else {
						do to--; while (dy + across[to] >= 1.0);
					}
					int row = px - bx + (py - by) * w;
					long m = (2L << to - from) - 1 << za - bz + from & ~seen[row];
					if (m == 0) continue;
					seen[row] |= m;
					put += row(world, random, ore, px, py, bz, m);
				}
			}
		}
		Arrays.fill(sections, null);
		this.world = null;
		return put > 0;
	}

	/** The blocks of one row that have not been looked at, a bit for each. */
	private int row(WorldGenLevel world, RandomSource random, OreFeature ore, int px, int py, int bz, long m) {
		int put = 0, chunk = Integer.MIN_VALUE;
		float chance = ore.discardChanceOnAirExposure();
		LevelChunkSection s = null;
		for (; m != 0; m &= m - 1) {
			int pz = bz + Long.numberOfTrailingZeros(m);
			if (pz >> 4 != chunk) {
				chunk = pz >> 4;
				s = world.ensureCanWrite(at.set(px, py, pz)) ? section(px, py, pz) : null;
			}
			if (s == null) continue;
			BlockState here = s.getBlockState(px & 15, py & 15, pz & 15);
			if (plain) {
				long can = takes(here);
				while (can != 0) {
					int t = Long.numberOfTrailingZeros(can);
					can &= can - 1;
					if (free(random, chance) || !airy(px, py, pz)) {
						s.setBlockState(px & 15, py & 15, pz & 15, ore.targetStates().get(t).state(), false);
						put++;
						break;
					}
				}
			} else {
				for (BlockReplacement t : ore.targetStates()) {
					if (t.target().test(here, at.set(px, py, pz), random) && (free(random, chance) || !airy(px, py, pz))) {
						s.setBlockState(px & 15, py & 15, pz & 15, t.state(), false);
						put++;
						break;
					}
				}
			}
		}
		return put;
	}

	/** Whether this block does not mind if there is air beside it. */
	private static boolean free(RandomSource random, float chance) {
		return chance <= 0.0F || chance < 1.0F && random.nextFloat() >= chance;
	}

	private void learn(OreFeature ore) {
		if (this.ore == ore) return;
		this.ore = ore;
		Arrays.fill(states, null);
		plain = ore.targetStates().size() <= 64;
		for (BlockReplacement t : ore.targetStates()) {
			Class<? extends RuleTest> c = t.target().getClass();
			if (c != TagMatchTest.class && c != BlockMatchTest.class && c != BlockStateMatchTest.class && c != AlwaysTrueTest.class) plain = false;
		}
	}

	private long takes(BlockState s) {
		int at = System.identityHashCode(s) & 31;
		if (states[at] == s) return takes[at];
		long m = 0;
		List<BlockReplacement> all = ore.targetStates();
		for (int i = 0; i < all.size(); i++) if (all.get(i).target().test(s, BlockPos.ZERO, null)) m |= 1L << i;
		states[at] = s;
		return takes[at] = m;
	}

	private void open(WorldGenLevel world, int bx, int bz) {
		this.world = world;
		cx = (bx >> 4) - 1;
		cz = (bz >> 4) - 1;
		bottom = world.getMinY() >> 4;
		floors = world.getHeight() >> 4;
	}

	private LevelChunkSection section(int x, int y, int z) {
		int s = (y >> 4) - bottom;
		if (s < 0 || s >= floors) return null;
		int i = (x >> 4) - cx, j = (z >> 4) - cz;
		if (s >= 26 || i < 0 || j < 0 || i > 3 || j > 3) return world.getChunk(x >> 4, z >> 4).getSection(s);
		int k = (i * 4 + j) * 26 + s;
		LevelChunkSection q = sections[k];
		return q != null ? q : (sections[k] = world.getChunk(x >> 4, z >> 4).getSection(s));
	}

	private boolean air(int x, int y, int z) {
		LevelChunkSection s = section(x, y, z);
		return s == null || s.getBlockState(x & 15, y & 15, z & 15).isAir();
	}

	private boolean airy(int x, int y, int z) {
		return air(x, y - 1, z) || air(x, y + 1, z) || air(x, y, z - 1) || air(x, y, z + 1) || air(x - 1, y, z) || air(x + 1, y, z);
	}
}
