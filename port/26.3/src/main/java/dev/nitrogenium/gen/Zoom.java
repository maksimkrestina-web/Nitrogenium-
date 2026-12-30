package dev.nitrogenium.gen;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;

import java.util.Arrays;

/**
 * The biome of single blocks in and right around one chunk. The game bends the borders between its four block cells and
 * for that throws dice for eight corners and measures as many distances at every block it is asked about. Here nothing is
 * measured where all eight are one biome, and otherwise the 64 blocks between them are done at once.
 */
final class Zoom {
	/** corners along x and z: the four of the chunk and one on either side */
	private static final int W = 6;
	/** biomes that have a bit of their own */
	private static final int MANY = 63;

	private long seed;
	private int x0, y0, z0, h;
	/** the biome of a corner as a number in the list, upwards first, then z, then x */
	private short[] corner = new short[0];
	@SuppressWarnings("unchecked")
	private Holder<Biome>[] list = new Holder[64];
	private int kinds;
	/** the biomes on a level of corners, a bit for each */
	private long[] level = new long[0];
	/** cells between corners: 0 nobody has asked, -1 it is one biome, otherwise the number of its blocks in {@link #won} */
	private int[] known = new int[0];
	private short[] won = new short[32 * 64];
	private int cells;
	/** where the dice of a corner lie in {@link #way}; -1: not thrown */
	private int[] place = new int[0];
	/** x y z after one another: the square of the way to the corner for the four places of a block, first as the near corner, then as the far one */
	private double[] way = new double[64 * 24];
	private int thrown;
	private final double[] flat = new double[8 * 16];

	/** The chunk's lowest corner, and the highest block that will be asked about. */
	void open(BiomeManager from, int minX, int minY, int minZ, int top) {
		seed = from.biomeZoomSeed;
		x0 = (minX >> 2) - 1;
		y0 = (minY >> 2) - 1;
		z0 = (minZ >> 2) - 1;
		h = (top - 2 >> 2) + 2 - y0;
		int n = W * W * h;
		if (corner.length < n) {
			corner = new short[n];
			level = new long[h];
			known = new int[n];
			place = new int[n];
		} else {
			Arrays.fill(level, 0L);
			Arrays.fill(known, 0, n, 0);
		}
		Arrays.fill(place, 0, n, -1);
		thrown = 0;
		cells = 0;
		kinds = 0;
		int i = 0;
		for (int x = 0; x < W; x++) {
			for (int z = 0; z < W; z++) {
				Holder<Biome> last = null;
				int k = 0;
				for (int y = 0; y < h; y++) {
					Holder<Biome> b = from.noiseBiomeSource.getNoiseBiome(x0 + x, y0 + y, z0 + z);
					if (b != last) {
						k = number(b);
						last = b;
					}
					corner[i++] = (short) k;
					level[y] |= 1L << Math.min(k, MANY);
				}
			}
		}
	}

	void close() {
		Arrays.fill(list, 0, kinds, null);
	}

	private int number(Holder<Biome> b) {
		for (int i = 0; i < kinds; i++) if (list[i] == b) return i;
		if (kinds == list.length) list = Arrays.copyOf(list, kinds * 2);
		list[kinds] = b;
		return kinds++;
	}

	int kinds() {
		return kinds;
	}

	Holder<Biome> biome(int number) {
		return list[number];
	}

	/** The biomes that a section can hold, a bit for each; the last bit stands for all that have none of their own. */
	long of(int section) {
		long m = 0;
		for (int y = section * 4; y < section * 4 + 6 && y < h; y++) m |= level[y];
		return m;
	}

	private static long next(long l, long k) {
		return l * (l * 6364136223846793005L + 1442695040888963407L) + k;
	}

	private static double nudge(long l) {
		return (Math.floorMod(l >> 24, 1024) / 1024.0 - 0.5) * 0.9;
	}

	private int dice(int i) {
		if (place[i] >= 0) return place[i];
		int x = x0 + i / h / W, y = y0 + i % h, z = z0 + i / h % W;
		long m = next(next(next(next(next(next(seed, x), y), z), x), y), z);
		int o = thrown++ * 24, start = o;
		if (way.length < o + 24) way = Arrays.copyOf(way, way.length * 2);
		for (int axis = 0; axis < 3; axis++, o += 8) {
			double f = nudge(m);
			for (int u = 0; u < 4; u++) {
				double near = u / 4.0 + f, far = u / 4.0 - 1.0 + f;
				way[o + u] = near * near;
				way[o + 4 + u] = far * far;
			}
			m = next(m, seed);
		}
		return place[i] = start;
	}

	/** The number of a block's biome. */
	int at(int x, int y, int z) {
		int i = x - 2, j = y - 2, k = z - 2, c = (((i >> 2) - x0) * W + (k >> 2) - z0) * h + (j >> 2) - y0;
		if (known[c] == 0) {
			int f = W * h;
			short b = corner[c];
			boolean one = corner[c + 1] == b && corner[c + h] == b && corner[c + h + 1] == b && corner[c + f] == b && corner[c + f + 1] == b && corner[c + f + h] == b && corner[c + f + h + 1] == b;
			known[c] = one ? -1 : nearest(c);
		}
		return known[c] < 0 ? corner[c] : won[known[c] << 6 | (i & 3) << 4 | (k & 3) << 2 | j & 3];
	}

	/** Which biome each of the 64 blocks between eight corners belongs to: x, then z, then y. */
	private int nearest(int at) {
		int far = W * h, cell = ++cells, o = cell << 6;
		if (won.length < o + 64) won = Arrays.copyOf(won, won.length * 2);
		int x0 = dice(at), x1 = dice(at + h), x2 = dice(at + 1), x3 = dice(at + h + 1);
		int x4 = dice(at + far) + 4, x5 = dice(at + far + h) + 4, x6 = dice(at + far + 1) + 4, x7 = dice(at + far + h + 1) + 4;
		double[] way = this.way, flat = this.flat;
		for (int c = 0; c < 8; c++) {
			int i = place[at + (c >> 2) * far + (c & 1) * h + (c >> 1 & 1)], z = i + 16 + (c & 1) * 4, y = i + 8 + (c >> 1 & 1) * 4;
			for (int w = 0; w < 4; w++) for (int v = 0; v < 4; v++) flat[c << 4 | w << 2 | v] = way[z + w] + way[y + v];
		}
		short b0 = corner[at], b1 = corner[at + h], b2 = corner[at + 1], b3 = corner[at + h + 1];
		short b4 = corner[at + far], b5 = corner[at + far + h], b6 = corner[at + far + 1], b7 = corner[at + far + h + 1];
		for (int u = 0; u < 4; u++) {
			double w0 = way[x0 + u], w1 = way[x1 + u], w2 = way[x2 + u], w3 = way[x3 + u];
			double w4 = way[x4 + u], w5 = way[x5 + u], w6 = way[x6 + u], w7 = way[x7 + u];
			for (int f = 0; f < 16; f++) {
				short n = b0;
				double best = flat[f] + w0, d = flat[16 | f] + w1;
				if (best > d) {
					best = d;
					n = b1;
				}
				d = flat[32 | f] + w2;
				if (best > d) {
					best = d;
					n = b2;
				}
				d = flat[48 | f] + w3;
				if (best > d) {
					best = d;
					n = b3;
				}
				d = flat[64 | f] + w4;
				if (best > d) {
					best = d;
					n = b4;
				}
				d = flat[80 | f] + w5;
				if (best > d) {
					best = d;
					n = b5;
				}
				d = flat[96 | f] + w6;
				if (best > d) {
					best = d;
					n = b6;
				}
				if (best > flat[112 | f] + w7) n = b7;
				won[o++] = n;
			}
		}
		return cell;
	}
}
