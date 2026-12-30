package dev.nitrogenium.gen;

/** The game's arithmetic, operation for operation: the same numbers in must give the same world out. */
final class Num {
	private Num() {
	}

	static int floor(double d) {
		int i = (int) d;
		return d < i ? i - 1 : i;
	}

	static double wrap(double d) {
		double q = d / 3.3554432E7 + 0.5;
		long l = (long) q;
		return d - (q < l ? l - 1L : l) * 3.3554432E7;
	}

	static double smooth(double d) {
		return d * d * d * (d * (d * 6.0 - 15.0) + 10.0);
	}

	static double lerp(double t, double a, double b) {
		return a + t * (b - a);
	}

	static float lerp(float t, float a, float b) {
		return a + t * (b - a);
	}

	static double clampedLerp(double t, double a, double b) {
		return t < 0.0 ? a : t > 1.0 ? b : a + t * (b - a);
	}

	/** v from [a, b] to [c, d], held at the ends. */
	static double clampedMap(double v, double a, double b, double c, double d) {
		return clampedLerp((v - a) / (b - a), c, d);
	}

	static double map(double v, double a, double b, double c, double d) {
		return lerp((v - a) / (b - a), c, d);
	}

	static double clamp(double v, double a, double b) {
		return v < a ? a : Math.min(v, b);
	}
}
