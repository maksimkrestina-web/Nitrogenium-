package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;

/** Several octaves on top of each other, the empty ones left out. */
final class Octaves {
	final Octave[] octave;
	final double[] amp;
	/** what the coordinates are multiplied by */
	final double[] scale;
	/** what the noise is multiplied by, after its amplitude */
	final double[] value;

	Octaves(PerlinNoise noise) {
		ImprovedNoise[] all = noise.noiseLevels;
		int n = 0;
		for (ImprovedNoise i : all) if (i != null) n++;
		octave = new Octave[n];
		amp = new double[n];
		scale = new double[n];
		value = new double[n];
		double s = noise.lowestFreqInputFactor, v = noise.lowestFreqValueFactor;
		int k = 0;
		for (int i = 0; i < all.length; i++) {
			if (all[i] != null) {
				octave[k] = new Octave(all[i]);
				amp[k] = noise.amplitudes.getDouble(i);
				scale[k] = s;
				value[k++] = v;
			}
			s *= 2.0;
			v /= 2.0;
		}
	}

	/** One octave stays within 1.04 of zero; a little room on top. */
	double reach() {
		double r = 0.0;
		for (int i = 0; i < octave.length; i++) r += Math.abs(amp[i] * value[i]) * 1.2;
		return r;
	}

	double at(double x, double y, double z) {
		double sum = 0.0;
		for (int i = 0; i < octave.length; i++) {
			double s = scale[i];
			sum += amp[i] * octave[i].at(Num.wrap(x * s), Num.wrap(y * s), Num.wrap(z * s)) * value[i];
		}
		return sum;
	}

	Lattice[] rows(double[] y) {
		Lattice[] l = new Lattice[octave.length];
		for (int i = 0; i < l.length; i++) l[i] = Lattice.of(y, scale[i], octave[i].yo);
		return l;
	}

	void column(double x, double z, Lattice[] rows, double[] out, int from, int to) {
		java.util.Arrays.fill(out, from, to, 0.0);
		for (int i = 0; i < octave.length; i++) {
			double s = scale[i];
			octave[i].add(Num.wrap(x * s), Num.wrap(z * s), rows[i], out, from, to, amp[i], value[i]);
		}
	}
}
