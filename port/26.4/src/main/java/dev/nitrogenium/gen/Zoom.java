package dev.nitrogenium.gen;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;

import java.util.Arrays;

/**
 * The biomes of a chunk block by block. The game bends the borders between its four block cells: it throws dice for every
 * corner of the chunk and measures eight distances for each block near a border. Here the dice are thrown only where biomes
 * meet, the parts of the distances are shared by the 64 blocks between eight corners, and a section is written in one go.
 */
public final class Zoom implements BiomeResolver {
	/** corners along x and z: the four of the chunk and one on either side */
	private static final int W = 6;
	private static final ThreadLocal<Zoom> OWN = ThreadLocal.withInitial(Zoom::new);

	private long seed;
	private int x0, y0, z0, h;
	/** the biome of a corner as a number in the list, upwards first, then z, then x */
	private byte[] corner = new byte[0];
	@SuppressWarnings("unchecked")
	private final Holder<Biome>[] list = new Holder[64];
	private int kinds;
	/** the biomes on a level, a bit for each */
	private long[] level = new long[0];
	/** where the dice of a corner lie in {@link #way}; -1: not thrown */
	private int[] place = new int[0];
	/** x y z after one another: the square of the way to the corner for the four places of a block, first as the near corner, then as the far one */
	private double[] way = new double[64 * 24];
	private int thrown;
	private final double[] flat = new double[8 * 16];
	private final byte[] block = new byte[4096], winner = new byte[64];
	private final int[] id = new int[64];

	private Zoom() {
	}

	/** Puts the biomes into the sections of the chunk; false if this is a case for the game itself. */
	public static boolean fill(ChunkAccess chunk, NoiseBiomeResolver from, long seed) {
		Zoom z = OWN.get();
		if (!z.open(chunk, from, seed)) return false;
		chunk.fillBiomes(z);
		Arrays.fill(z.list, 0, z.kinds, null);
		return true;
	}

	private boolean open(ChunkAccess chunk, NoiseBiomeResolver from, long seed) {
		this.seed = seed;
		x0 = (chunk.getPos().getMinBlockX() >> 2) - 1;
		y0 = (chunk.getMinY() >> 2) - 1;
		z0 = (chunk.getPos().getMinBlockZ() >> 2) - 1;
		h = chunk.getSectionsCount() * 4 + 2;
		int n = W * W * h;
		if (corner.length < n) {
			corner = new byte[n];
			level = new long[h];
			place = new int[n];
		} else {
			Arrays.fill(level, 0, h, 0L);
		}
		Arrays.fill(place, 0, n, -1);
		thrown = 0;
		kinds = 0;
		int i = 0;
		for (int x = 0; x < W; x++) {
			for (int z = 0; z < W; z++) {
				Holder<Biome> last = null;
				int k = 0;
				for (int y = 0; y < h; y++) {
					Holder<Biome> b = from.getNoiseBiome(x0 + x, y0 + y, z0 + z);
					if (b != last) {
						k = number(b);
						if (k < 0) return false;
						last = b;
					}
					corner[i++] = (byte) k;
					level[y] |= 1L << k;
				}
			}
		}
		return true;
	}

	private int number(Holder<Biome> b) {
		for (int i = 0; i < kinds; i++) if (list[i] == b) return i;
		if (kinds == list.length) {
			Arrays.fill(list, null);
			return -1;
		}
		list[kinds] = b;
		return kinds++;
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

	@Override
	public PalettedContainer<Holder<Biome>> fillSection(PalettedContainerRO<Holder<Biome>> biomes, int minX, int minY, int minZ) {
		int q = (minY >> 2) - y0 - 1;
		int count = Long.bitCount(level[q] | level[q + 1] | level[q + 2] | level[q + 3] | level[q + 4] | level[q + 5]);
		PalettedContainer<Holder<Biome>> c = biomes.recreate(list[corner[(W + 1) * h + q + 1]], count == 1 ? 0 : 32 - Integer.numberOfLeadingZeros(count - 1));
		if (count > 1) blocks(c, q);
		return c;
	}

	private int id(PalettedContainer<Holder<Biome>> c, int k) {
		return id[k] >= 0 ? id[k] : (id[k] = c.data.palette().idFor(list[k], c));
	}

	private void blocks(PalettedContainer<Holder<Biome>> c, int q) {
		Arrays.fill(id, 0, kinds, -1);
		byte[] to = block;
		// the game's order, so that the palette gets the same one
		for (int i = 0; i < 5; i++) {
			int xa = i == 0 ? 0 : i * 4 - 2, xb = i == 4 ? 16 : i * 4 + 2;
			for (int k = 0; k < 5; k++) {
				int za = k == 0 ? 0 : k * 4 - 2, zb = k == 4 ? 16 : k * 4 + 2;
				for (int j = 0; j < 5; j++) {
					int ya = j == 0 ? 0 : j * 4 - 2, yb = j == 4 ? 16 : j * 4 + 2, at = (i * W + k) * h + q + j;
					int b = corner[at];
					if (corner[at + 1] == b && corner[at + h] == b && corner[at + h + 1] == b && corner[at + W * h] == b && corner[at + W * h + 1] == b && corner[at + W * h + h] == b && corner[at + W * h + h + 1] == b) {
						byte n = (byte) id(c, b);
						for (int y = ya; y < yb; y++) for (int z = za; z < zb; z++) Arrays.fill(to, y << 8 | z << 4 | xa, (y << 8 | z << 4) + xb, n);
						continue;
					}
					nearest(at);
					for (int x = xa; x < xb; x++) {
						for (int z = za; z < zb; z++) {
							int w = (x + 2 & 3) << 4 | (z + 2 & 3) << 2;
							for (int y = ya; y < yb; y++) to[y << 8 | z << 4 | x] = (byte) id(c, winner[w | y + 2 & 3]);
						}
					}
				}
			}
		}
		var storage = c.data.storage();
		int bits = storage.getBits(), each = 64 / bits, at = 0;
		long[] raw = storage.getRaw();
		for (int i = 0; i < raw.length; i++) {
			long v = 0;
			for (int b = 0; b < each * bits && at < 4096; b += bits) v |= (to[at++] & 255L) << b;
			raw[i] = v;
		}
	}

	/** Which biome each of the 64 blocks between eight corners belongs to: x, then z, then y. */
	private void nearest(int at) {
		int far = W * h;
		int z0 = dice(at) + 16, z1 = dice(at + h) + 20, z2 = dice(at + 1) + 16, z3 = dice(at + h + 1) + 20;
		int z4 = dice(at + far) + 16, z5 = dice(at + far + h) + 20, z6 = dice(at + far + 1) + 16, z7 = dice(at + far + h + 1) + 20;
		double[] way = this.way, flat = this.flat;
		for (int c = 0; c < 8; c++) {
			int i = place[at + (c >> 2) * far + (c & 1) * h + (c >> 1 & 1)], x = i + (c >> 2) * 4, y = i + 8 + (c >> 1 & 1) * 4;
			for (int u = 0; u < 4; u++) for (int v = 0; v < 4; v++) flat[c << 4 | u << 2 | v] = way[x + u] + way[y + v];
		}
		int b0 = corner[at], b1 = corner[at + h], b2 = corner[at + 1], b3 = corner[at + h + 1];
		int b4 = corner[at + far], b5 = corner[at + far + h], b6 = corner[at + far + 1], b7 = corner[at + far + h + 1];
		for (int u = 0; u < 4; u++) {
			for (int w = 0; w < 4; w++) {
				double w0 = way[z0 + w], w1 = way[z1 + w], w2 = way[z2 + w], w3 = way[z3 + w];
				double w4 = way[z4 + w], w5 = way[z5 + w], w6 = way[z6 + w], w7 = way[z7 + w];
				for (int v = 0; v < 4; v++) {
					int f = u << 2 | v, n = b0;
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
					winner[u << 4 | w << 2 | v] = (byte) n;
				}
			}
		}
	}

	@Override
	public Holder<Biome> getBiome(int x, int y, int z) {
		int i = x - 2, j = y - 2, k = z - 2;
		nearest((((i >> 2) - x0) * W + (k >> 2) - z0) * h + (j >> 2) - y0);
		return list[winner[(i & 3) << 4 | (k & 3) << 2 | j & 3]];
	}
}
