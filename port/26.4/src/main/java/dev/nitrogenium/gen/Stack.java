package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.synth.Noise;
import net.minecraft.world.level.levelgen.synth.NoiseStack;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import net.minecraft.world.level.levelgen.synth.SmearedPerlinNoise;

/** A noise of the game: octaves of different size and weight on top of each other. */
final class Stack {
	private final Octave[] octave;
	private final double[] frequency;
	private final float[] weight;
	/** no point is farther from zero than this; the game's own limit is nearly twice as wide */
	final float max;

	Stack(Noise noise) {
		if (!(noise instanceof NoiseStack s)) throw new Reader.Unfit("an unknown noise: " + noise.getClass().getSimpleName());
		int n = s.layers.length;
		octave = new Octave[n];
		frequency = new double[n];
		weight = new float[n];
		float m = 0.0F;
		for (int i = 0; i < n; i++) {
			NoiseStack.Layer l = s.layers[i];
			Class<?> c = l.noise().getClass();
			if (c != PerlinNoise.class && c != SmearedPerlinNoise.class) throw new Reader.Unfit("an unknown octave: " + c.getSimpleName());
			octave[i] = new Octave((PerlinNoise) l.noise());
			frequency[i] = l.frequency();
			weight[i] = l.amplitude();
			// one octave stays within 1.04 of zero, a smeared one within 2; a little room on top
			m += Math.abs(l.amplitude()) * (c == PerlinNoise.class ? 1.2F : 2.01F);
		}
		max = m;
	}

	float at(double x, double y, double z) {
		float v = 0.0F;
		for (int i = 0; i < octave.length; i++) {
			double f = frequency[i];
			v += weight[i] * octave[i].at(x * f, y * f, z * f);
		}
		return v;
	}

	/** The heights of a column prepared for one of the places where this noise is used. */
	static final class Rows {
		private final double[] scale;
		private final Lattice[] lattice;

		/** With everything in place: threads hand it on without waiting for each other. */
		private Rows(double[] scale, Lattice[] lattice) {
			this.scale = scale;
			this.lattice = lattice;
		}
	}

	/** Heights in blocks; what blocks are multiplied by along and up. */
	Rows rows(int[] heights, double xz, double y) {
		int n = octave.length;
		double[] scale = new double[n];
		Lattice[] lattice = new Lattice[n];
		for (int i = 0; i < n; i++) {
			scale[i] = xz * frequency[i];
			lattice[i] = Lattice.of(heights, y * frequency[i], octave[i].yo, octave[i].smear);
		}
		return new Rows(scale, lattice);
	}

	/** The noise over the heights [from, to) of one column of the world, as the game has it in a volume. */
	void column(int x, int z, Rows r, float[] out, int from, int to) {
		java.util.Arrays.fill(out, from, to, 0.0F);
		for (int i = 0; i < octave.length; i++) {
			double s = r.scale[i];
			octave[i].add(Num.wrap(x * s), Num.wrap(z * s), r.lattice[i], out, from, to, weight[i]);
		}
	}

	/** One point as the game has it in a volume. */
	float volume(int x, int y, int z, double xz, double up) {
		float v = 0.0F;
		for (int i = 0; i < octave.length; i++) {
			double f = frequency[i], a = xz * f;
			v += weight[i] * octave[i].at(x * a, y * (up * f), z * a);
		}
		return v;
	}
}
