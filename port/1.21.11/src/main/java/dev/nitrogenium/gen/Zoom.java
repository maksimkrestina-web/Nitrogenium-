package dev.nitrogenium.gen;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;

/**
 * The biome of single blocks in and right around one chunk. The game bends the borders between its four block cells and
 * for that measures eight distances for every block; where all eight corners are the same biome there is nothing to measure.
 */
final class Zoom {
	private static final int W = 6;
	private BiomeManager from;
	private long seed;
	private int x0, y0, z0, h;
	/** biomes of the corners as far as somebody has asked */
	private Holder<Biome>[] corner;
	/** cells between eight equal corners: that biome; the marks for "not looked at" and "not equal" are apart */
	private byte[] cell;

	@SuppressWarnings("unchecked")
	void open(BiomeManager from, int minX, int minY, int minZ, int height) {
		this.from = from;
		seed = from.biomeZoomSeed;
		x0 = minX - 2 >> 2;
		z0 = minZ - 2 >> 2;
		y0 = (minY - 2 >> 2) - 1;
		int n = (height >> 2) + 5;
		if (corner == null || h != n) {
			h = n;
			corner = new Holder[W * W * h];
			cell = new byte[W * W * h];
		} else {
			java.util.Arrays.fill(corner, null);
			java.util.Arrays.fill(cell, (byte) 0);
		}
	}

	void close() {
		from = null;
		java.util.Arrays.fill(corner, null);
	}

	private Holder<Biome> corner(int x, int y, int z) {
		int i = ((y - y0) * W + z - z0) * W + x - x0;
		Holder<Biome> b = corner[i];
		if (b == null) corner[i] = b = from.noiseBiomeSource.getNoiseBiome(x, y, z);
		return b;
	}

	Holder<Biome> at(int bx, int by, int bz) {
		int i = bx - 2, j = by - 2, k = bz - 2, x = i >> 2, y = j >> 2, z = k >> 2;
		if (y < y0 || y + 1 >= y0 + h) return from.getBiome(new net.minecraft.core.BlockPos(bx, by, bz));
		int c = ((y - y0) * W + z - z0) * W + x - x0;
		if (cell[c] == 0) {
			Holder<Biome> b = corner(x, y, z);
			boolean same = true;
			for (int q = 1; q < 8 && same; q++) same = corner(x + (q >> 2), y + (q >> 1 & 1), z + (q & 1)) == b;
			cell[c] = (byte) (same ? 1 : 2);
		}
		if (cell[c] == 1) return corner[c];
		double u = (i & 3) / 4.0, v = (j & 3) / 4.0, w = (k & 3) / 4.0, best = Double.POSITIVE_INFINITY;
		int o = 0;
		for (int q = 0; q < 8; q++) {
			int a = q >> 2, b = q >> 1 & 1, d = q & 1;
			double e = far(x + a, y + b, z + d, a == 0 ? u : u - 1.0, b == 0 ? v : v - 1.0, d == 0 ? w : w - 1.0);
			if (best > e) {
				o = q;
				best = e;
			}
		}
		return corner(x + (o >> 2), y + (o >> 1 & 1), z + (o & 1));
	}

	private static long next(long l, long k) {
		return l * (l * 6364136223846793005L + 1442695040888963407L) + k;
	}

	private static double nudge(long l) {
		return (Math.floorMod(l >> 24, 1024) / 1024.0 - 0.5) * 0.9;
	}

	private double far(int x, int y, int z, double u, double v, double w) {
		long m = next(next(next(next(next(next(seed, x), y), z), x), y), z);
		double a = u + nudge(m);
		m = next(m, seed);
		double b = v + nudge(m);
		m = next(m, seed);
		double c = w + nudge(m);
		return c * c + b * b + a * a;
	}
}
