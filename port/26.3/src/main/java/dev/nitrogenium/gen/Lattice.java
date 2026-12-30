package dev.nitrogenium.gen;

/**
 * Where a row of heights falls in one octave of noise: the lattice cell, the place in it and the weight of its top.
 * Every column of the world asks the same heights, so all of this is worked out once.
 */
final class Lattice {
	final int[] cell;
	/** the place in the cell that the slopes see; differs from the real one only in the smeared noise of the terrain */
	final float[] at;
	final float[] weight;

	private Lattice(int n) {
		cell = new int[n];
		at = new float[n];
		weight = new float[n];
	}

	/** smear: steps of the old terrain noise, 0 for any other. */
	static Lattice of(int[] block, double scale, double origin, double smear) {
		Lattice l = new Lattice(block.length);
		for (int i = 0; i < block.length; i++) {
			double h = block[i] * scale, p = Num.wrap(h) + origin;
			int c = Num.floor(p);
			double f = p - c;
			l.cell[i] = c;
			l.at[i] = smear == 0.0 ? (float) f : (float) (f - smear(h, f, smear));
			l.weight[i] = Num.smooth((float) f);
		}
		return l;
	}

	/** How far the slopes are looked at below the real place. */
	static double smear(double height, double at, double smear) {
		return Num.floor((height >= 0.0 && height < at ? height : at) / smear + 1.0E-7F) * smear;
	}
}
