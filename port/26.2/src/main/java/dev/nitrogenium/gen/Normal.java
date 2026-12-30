package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.synth.NormalNoise;

/** The game's "normal" noise: two stacks of octaves a little out of step, added and scaled. */
final class Normal {
	private static final double STEP = 1.0181268882175227;
	private final Octaves a, b;
	private final double factor;
	/** no point is farther from zero than this; the game's own limit is twice as wide */
	final double max;

	Normal(NormalNoise n) {
		a = new Octaves(n.first);
		b = new Octaves(n.second);
		factor = n.valueFactor;
		max = (a.reach() + b.reach()) * Math.abs(factor);
	}

	double at(double x, double y, double z) {
		return (a.at(x, y, z) + b.at(x * STEP, y * STEP, z * STEP)) * factor;
	}

	/** The heights of a column prepared for this noise. */
	static final class Rows {
		final Lattice[] a, b;
		/** all heights are the same point to the noise */
		final boolean level;

		private Rows(Lattice[] a, Lattice[] b, boolean level) {
			this.a = a;
			this.b = b;
			this.level = level;
		}
	}

	Rows rows(double[] y) {
		double[] y2 = new double[y.length];
		boolean level = true;
		for (int i = 0; i < y.length; i++) {
			y2[i] = y[i] * STEP;
			level &= y[i] == y[0];
		}
		return new Rows(a.rows(y), b.rows(y2), level);
	}

	void column(double x, double z, Rows r, double[] out, int from, int to, double[] spare) {
		if (r.level && to - from > 1) {
			column(x, z, r, out, from, from + 1, spare);
			java.util.Arrays.fill(out, from + 1, to, out[from]);
			return;
		}
		a.column(x, z, r.a, out, from, to);
		b.column(x * STEP, z * STEP, r.b, spare, from, to);
		for (int i = from; i < to; i++) out[i] = (out[i] + spare[i]) * factor;
	}
}
