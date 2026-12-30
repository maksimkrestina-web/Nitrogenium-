package dev.nitrogenium.gen;

/** How this version of the game goes from the corners of a cell to the blocks between them, sum for sum. */
final class Blend {
	private Blend() {
	}

	/** All blocks of a cell: along x, then z, then upwards; the corners are x0 z0, x1 z0, x0 z1, x1 z1. */
	static void cell(float[] a, float[] b, float[] c, float[] d, int t, int w, int h, float[] o) {
		float a0 = a[t], a1 = a[t + 1], b0 = b[t], b1 = b[t + 1], c0 = c[t], c1 = c[t + 1], d0 = d[t], d1 = d[t + 1], up = 1.0F / h;
		int i = 0;
		for (int x = 0; x < w; x++) {
			float v = (float) x / w, u = 1.0F - v;
			float p0 = u * a0 + v * b0, p1 = u * a1 + v * b1, q0 = u * c0 + v * d0, q1 = u * c1 + v * d1;
			for (int z = 0; z < w; z++) {
				float n = (float) z / w, m = 1.0F - n;
				float e = m * p0 + n * q0, step = (m * p1 + n * q1 - e) * up;
				for (int y = 0; y < h; y++) o[i++] = e + step * y;
			}
		}
	}

	/** One block of a cell. */
	static float one(float[] a, float[] b, float[] c, float[] d, int t, int w, int h, int x, int y, int z) {
		float v = (float) x / w, u = 1.0F - v, n = (float) z / w, m = 1.0F - n;
		float e = m * (u * a[t] + v * b[t]) + n * (u * c[t] + v * d[t]), f = m * (u * a[t + 1] + v * b[t + 1]) + n * (u * c[t + 1] + v * d[t + 1]);
		return e + (f - e) * (1.0F / h) * y;
	}

	/** One column between the four corners of a flat grid. */
	static float plane(float a, float b, float c, float d, int w, int x, int z) {
		float v = (float) x / w, u = 1.0F - v, e = u * a + v * b, f = u * c + v * d;
		return e + (f - e) * (1.0F / w) * z;
	}
}
