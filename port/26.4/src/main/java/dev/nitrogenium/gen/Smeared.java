package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.synth.BlendedNoise;

/** The old three part noise that gives the terrain its shape, a column at a time. */
final class Smeared {
	private static final double BASE = 684.412;
	private final Stack low, high, main;
	private final double xz, y, mainXz, mainY;
	final float max;

	Smeared(BlendedNoise n, BlendedNoise.FbmSet f) {
		low = new Stack(f.minLimitNoise());
		high = new Stack(f.maxLimitNoise());
		main = new Stack(f.mainNoise());
		xz = BASE * n.xzScale();
		y = BASE * n.yScale();
		mainXz = xz / n.xzFactor();
		mainY = y / n.yFactor();
		max = Math.max(low.max, high.max);
	}

	static final class Rows {
		private final Stack.Rows low, high, main;

		private Rows(Stack.Rows low, Stack.Rows high, Stack.Rows main) {
			this.low = low;
			this.high = high;
			this.main = main;
		}
	}

	Rows rows(int[] heights) {
		return new Rows(low.rows(heights, xz, y), high.rows(heights, xz, y), main.rows(heights, mainXz, mainY));
	}

	private static float mix(float t, float a, float b) {
		return t == 0.0F ? a : t == 1.0F ? b : Num.lerp(t, a, b);
	}

	/** The octaves here double exactly, so a point alone and a point of a volume are the same. */
	float at(int bx, int by, int bz) {
		float t = Num.clamp(main.at(bx * mainXz, by * mainY, bz * mainXz) + 0.5F, 0.0F, 1.0F);
		double u = bx * xz, v = by * y, w = bz * xz;
		return mix(t, t == 1.0F ? 0.0F : low.at(u, v, w), t == 0.0F ? 0.0F : high.at(u, v, w));
	}

	/** t, b: room for a row each. */
	void column(int x, int z, Rows rows, float[] out, int from, int to, float[] t, float[] b) {
		main.column(x, z, rows.main, t, from, to);
		for (int i = from; i < to; i++) t[i] = Num.clamp(t[i] + 0.5F, 0.0F, 1.0F);
		limit(low, rows.low, x, z, out, t, from, to, 1.0F);
		limit(high, rows.high, x, z, b, t, from, to, 0.0F);
		for (int i = from; i < to; i++) out[i] = mix(t[i], out[i], b[i]);
	}

	/** Only the heights where this side of the mix can be seen. */
	private static void limit(Stack s, Stack.Rows rows, int x, int z, float[] out, float[] t, int from, int to, float hidden) {
		int i = from;
		while (i < to) {
			while (i < to && t[i] == hidden) i++;
			int a = i;
			while (i < to && t[i] != hidden) i++;
			if (a < i) s.column(x, z, rows, out, a, i);
		}
	}
}
