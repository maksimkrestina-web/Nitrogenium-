package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.generator.GradientFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.upscale.UpscaleFunction;

/** The few density functions that differ between the versions of the game this generator is for. */
final class Versed {
	/** what is left of rock that no rule has anything to say about */
	static final int BARE = Kinds.AIR;

	private Versed() {
	}

	static int height(VerticalAnchor a, Engine e) {
		return a.resolveY(e.random.verticalAnchors());
	}

	static Fn.Ramp ramp(GradientFunction g, DensityFunction.CompileContext game) {
		return new Fn.Ramp(g.fromCoordinate().resolve(game), g.toCoordinate().resolve(game), g.fromValue(), g.toValue());
	}

	/** What is interpolated between the corners of the coarse grid; null if that is not what the function does. */
	static DensityFunction between(DensityFunction f, Engine e) {
		if (!(f instanceof UpscaleFunction u)) return null;
		if (!straight(u.x()) || !straight(u.y()) || !straight(u.z()) || u.x().cellSize() != u.z().cellSize()) throw new Reader.Unfit("an unusual way between the corners of the grid");
		e.grid(u.x().cellSize(), u.y().cellSize());
		return u.input();
	}

	private static boolean straight(UpscaleFunction.Axis a) {
		return a.mode() == UpscaleFunction.Mode.INTERPOLATE_LINEAR;
	}

	/** What is interpolated over a flat grid of sixteen blocks; null if that is not what the function does. */
	static DensityFunction plane(DensityFunction f) {
		return f instanceof UpscaleFunction u && straight(u.x()) && straight(u.z()) && u.x().cellSize() == 16 && u.z().cellSize() == 16 && u.y().cellSize() == 1 ? u.input() : null;
	}

	/** The last point of a curve that is not beyond f, or -1, as the game finds it even if the points are in disorder. */
	static int before(float[] at, float f) {
		return Num.before(at, f);
	}
}
