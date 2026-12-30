package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;

/** The old three part noise that gives the terrain its shape, a column at a time. */
final class Smeared {
	private final Octave[] main, low, high;
	private final double xz, y, xzFactor, yFactor, smear;
	/** Slopes of at most one up and one across, sixteen octaves that add up to 65535, divided by 512 and 128. */
	static final double MAX = 2.01;

	Smeared(BlendedNoise n) {
		main = octaves(n.mainNoise, 8);
		low = octaves(n.minLimitNoise, 16);
		high = octaves(n.maxLimitNoise, 16);
		xz = n.xzMultiplier;
		y = n.yMultiplier;
		xzFactor = n.xzFactor;
		yFactor = n.yFactor;
		smear = n.yMultiplier * n.smearScaleMultiplier;
	}

	private static Octave[] octaves(PerlinNoise n, int count) {
		Octave[] o = new Octave[count];
		for (int i = 0; i < count; i++) {
			ImprovedNoise k = n.getOctaveNoise(i);
			if (k != null) o[i] = new Octave(k);
		}
		return o;
	}

	static final class Rows {
		private final Lattice[] main, low, high;

		private Rows(Lattice[] main, Lattice[] low, Lattice[] high) {
			this.main = main;
			this.low = low;
			this.high = high;
		}
	}

	private static Lattice[] rows(Octave[] o, double[] y, double smear) {
		Lattice[] l = new Lattice[o.length];
		double s = 1.0;
		for (int i = 0; i < l.length; i++) {
			if (o[i] != null) l[i] = Lattice.smeared(y, s, o[i].yo, smear);
			s /= 2.0;
		}
		return l;
	}

	/** Heights in blocks. */
	Rows rows(double[] block) {
		double[] e = new double[block.length], h = new double[block.length];
		for (int i = 0; i < e.length; i++) {
			e[i] = block[i] * y;
			h[i] = e[i] / yFactor;
		}
		return new Rows(rows(main, h, smear / yFactor), rows(low, e, smear), rows(high, e, smear));
	}

	/** spare: three rows of room. */
	void column(int blockX, int blockZ, Rows rows, double[] out, int from, int to, double[] mix, double[] a, double[] b) {
		double d = blockX * xz, f = blockZ * xz, g = d / xzFactor, i = f / xzFactor;
		java.util.Arrays.fill(mix, from, to, 0.0);
		double s = 1.0, v = 1.0;
		for (int k = 0; k < main.length; k++) {
			if (main[k] != null) main[k].add(Num.wrap(g * s), Num.wrap(i * s), rows.main[k], mix, from, to, 1.0, v);
			s /= 2.0;
			v *= 2.0;
		}
		for (int k = from; k < to; k++) mix[k] = (mix[k] / 10.0 + 1.0) / 2.0;
		limit(low, rows.low, d, f, a, mix, from, to, true);
		limit(high, rows.high, d, f, b, mix, from, to, false);
		for (int k = from; k < to; k++) out[k] = Num.clampedLerp(mix[k], a[k] / 512.0, b[k] / 512.0) / 128.0;
	}

	/** Only the heights where this side of the mix can be seen. */
	private static void limit(Octave[] o, Lattice[] rows, double d, double f, double[] sum, double[] mix, int from, int to, boolean lower) {
		java.util.Arrays.fill(sum, from, to, 0.0);
		int i = from;
		while (i < to) {
			while (i < to && !(lower ? mix[i] < 1.0 : mix[i] > 0.0)) i++;
			int a = i;
			while (i < to && (lower ? mix[i] < 1.0 : mix[i] > 0.0)) i++;
			if (a == i) break;
			double s = 1.0, v = 1.0;
			for (int k = 0; k < o.length; k++) {
				if (o[k] != null) o[k].add(Num.wrap(d * s), Num.wrap(f * s), rows[k], sum, a, i, 1.0, v);
				s /= 2.0;
				v *= 2.0;
			}
		}
	}
}
