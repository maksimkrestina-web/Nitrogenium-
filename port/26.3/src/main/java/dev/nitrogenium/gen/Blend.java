package dev.nitrogenium.gen;

/** How this version of the game goes from the corners of a cell to the blocks between them, sum for sum. */
final class Blend {
	private Blend() {
	}

	/**
	 * All blocks of a cell: along x, then z, then upwards; the corners are x0 z0, x1 z0, x0 z1, x1 z1. The game counts
	 * upwards step by step; a block that is asked about alone is reached in one go, which can differ in the last bit.
	 * Only n blocks from the one with the number from are wanted.
	 */
	static void cell(float[] a, float[] b, float[] c, float[] d, int t, int w, int h, int from, int n, boolean alone, float[] o) {
		float a0 = a[t], a1 = a[t + 1], b0 = b[t], b1 = b[t + 1], c0 = c[t], c1 = c[t + 1], d0 = d[t], d1 = d[t + 1], up = 1.0F / h, side = 1.0F / w;
		for (int z = 0; z < w; z++) {
			float m = z * side;
			float p0 = Num.lerp(m, a0, c0), p1 = Num.lerp(m, a1, c1), q0 = Num.lerp(m, b0, d0), q1 = Num.lerp(m, b1, d1);
			for (int x = 0; x < w; x++) {
				float v = x * side, e = Num.lerp(v, p0, q0), step = (Num.lerp(v, p1, q1) - e) * up;
				int i = (x * w + z) * n;
				if (alone) {
					for (int y = from; y < from + n; y++) o[i++] = e + step * y;
				} else {
					for (int y = 0; y < from; y++) e += step;
					for (int y = 0; y < n; y++) {
						o[i++] = e;
						e += step;
					}
				}
			}
		}
	}

	/** One column between the four corners of a flat grid. */
	static float plane(float a, float b, float c, float d, int w, int x, int z) {
		float side = 1.0F / w, n = z * side;
		return Num.lerp(x * side, Num.lerp(n, a, c), Num.lerp(n, b, d));
	}
}
