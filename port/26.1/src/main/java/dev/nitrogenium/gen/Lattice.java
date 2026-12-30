package dev.nitrogenium.gen;

/**
 * Where a row of heights falls in one octave of noise: the lattice cell, the place in it and the weight of its top.
 * Every column of the world asks the same heights, so all of this is worked out once.
 */
final class Lattice {
	final int[] cell;
	/** the place in the cell that the slopes see; differs from the real one only in the smeared noise of the terrain */
	final double[] at;
	final double[] weight;

	private Lattice(int n) {
		cell = new int[n];
		at = new double[n];
		weight = new double[n];
	}

	/** Heights as the noise is asked for them, before the octave's own scale. */
	static Lattice of(double[] y, double scale, double origin) {
		Lattice l = new Lattice(y.length);
		for (int i = 0; i < y.length; i++) {
			double p = Num.wrap(y[i] * scale) + origin;
			int c = Num.floor(p);
			double f = p - c;
			l.cell[i] = c;
			l.at[i] = f;
			l.weight[i] = Num.smooth(f);
		}
		return l;
	}

	/** The same with the vertical smear of the old terrain noise. */
	static Lattice smeared(double[] y, double scale, double origin, double smear) {
		Lattice l = new Lattice(y.length);
		double g = smear * scale;
		for (int i = 0; i < y.length; i++) {
			double h = y[i] * scale, p = Num.wrap(h) + origin;
			int c = Num.floor(p);
			double f = p - c, s = 0.0;
			if (g != 0.0) {
				double r = h >= 0.0 && h < f ? h : f;
				s = Num.floor(r / g + 1.0E-7F) * g;
			}
			l.cell[i] = c;
			l.at[i] = f - s;
			l.weight[i] = Num.smooth(f);
		}
		return l;
	}
}
