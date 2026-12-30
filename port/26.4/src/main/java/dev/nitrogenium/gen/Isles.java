package dev.nitrogenium.gen;

import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/** How high the End's outer islands reach at a point, for the points asked about lately. The game looks at 625 of them every time. */
public final class Isles {
	private static final int SIZE = 64;

	private record Point(int x, int z, float height) {
	}

	private final SimplexNoise noise;
	private final Point[] seen = new Point[SIZE * SIZE];

	public Isles(SimplexNoise noise) {
		this.noise = noise;
	}

	/** Coordinates in steps of eight blocks. */
	public float height(int x, int z) {
		int i = (z & SIZE - 1) * SIZE + (x & SIZE - 1);
		Point p = seen[i];
		if (p == null || p.x != x || p.z != z) seen[i] = p = new Point(x, z, compute(x, z));
		return p.height;
	}

	private float compute(int x, int z) {
		int k = x / 2, l = z / 2, m = x % 2, n = z % 2;
		float f = -100.0F;
		for (int o = -12; o <= 12; o++) {
			for (int p = -12; p <= 12; p++) {
				long q = k + o, r = l + p;
				if (q * q + r * r <= 4096L) continue;
				float g = (Mth.abs((float) q) * 3439.0F + Mth.abs((float) r) * 147.0F) % 13.0F + 9.0F, h = m - o * 2, s = n - p * 2;
				float t = Num.clamp(100.0F - Mth.sqrt(h * h + s * s) * g, -100.0F, 80.0F);
				// an island that would not reach higher than what is there does not have to be looked for
				if (t > f && noise.get(q, r) < -0.9F) f = t;
			}
		}
		return f;
	}
}
