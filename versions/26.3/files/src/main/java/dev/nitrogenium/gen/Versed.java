package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.generator.GradientFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.InterpolatedFunction;

/** The few density functions that differ between the versions of the game this generator is for. */
final class Versed {
	/** what is left of rock that no rule has anything to say about */
	static final int BARE = Kinds.ROCK;

	private Versed() {
	}

	static int height(VerticalAnchor a, Engine e) {
		return a.resolveY(e.span);
	}

	static Fn.Ramp ramp(GradientFunction g, DensityFunction.CompileContext game) {
		return new Fn.Ramp(g.fromCoordinate(), g.toCoordinate(), g.fromValue(), g.toValue());
	}

	/** What is interpolated between the corners of the coarse grid; null if that is not what the function does. */
	static DensityFunction between(DensityFunction f, Engine e) {
		if (!(f instanceof InterpolatedFunction i)) return null;
		e.grid(i.cellSizeXz(), i.cellSizeY());
		return i.input();
	}

	/** What is interpolated over a flat grid of sixteen blocks; null if that is not what the function does. */
	static DensityFunction plane(DensityFunction f) {
		return f instanceof InterpolatedFunction i && i.cellSizeXz() == 16 && i.cellSizeY() == 1 ? i.input() : null;
	}

	/** The last point of a curve that is not beyond f, or -1, as the game finds it even if the points are in disorder. */
	static int before(float[] at, float f) {
		int i = 0, k = at.length;
		while (k > 0) {
			int half = k / 2;
			if (f < at[i + half]) {
				k = half;
			} else {
				i += half + 1;
				k -= half + 1;
			}
		}
		return i - 1;
	}
}
