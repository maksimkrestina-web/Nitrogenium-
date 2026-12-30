package dev.nitrogenium.gen;

/** The game's arithmetic, operation for operation: the same numbers in must give the same world out. */
final class Num {
	private static final double HALF = Math.nextDown(1.6777216E7);

	private Num() {
	}

	static int floor(double d) {
		int i = (int) d;
		return d < i ? i - 1 : i;
	}

	static int floor(float f) {
		int i = (int) f;
		return f < i ? i - 1 : i;
	}

	static double wrap(double d) {
		return d >= -HALF && d < HALF ? d : d - Math.floor(d / 3.3554432E7 + 0.5) * 3.3554432E7;
	}

	static float smooth(float f) {
		return f * f * f * (f * (f * 6.0F - 15.0F) + 10.0F);
	}

	static float lerp(float t, float a, float b) {
		return a + t * (b - a);
	}

	static float clamp(float v, float a, float b) {
		return Math.min(b, Math.max(v, a));
	}

	static double lerp(double t, double a, double b) {
		return a + t * (b - a);
	}

	/** v from [a, b] to [c, d], held at the ends. */
	static double clampedMap(double v, double a, double b, double c, double d) {
		double t = (v - a) / (b - a);
		return t < 0.0 ? c : t > 1.0 ? d : lerp(t, c, d);
	}

	static double map(double v, double a, double b, double c, double d) {
		return lerp((v - a) / (b - a), c, d);
	}

	/** The last of some rising numbers that is not beyond f, or -1; the ends count as beyond themselves. */
	static int before(float[] at, float f) {
		int n = at.length - 1, i = 1;
		if (f <= at[0]) return -1;
		if (f >= at[n]) return n;
		while (i < n && !(f < at[i])) i++;
		return i - 1;
	}
}
