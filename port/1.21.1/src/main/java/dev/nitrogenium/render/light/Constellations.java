package dev.nitrogenium.render.light;

import java.util.Random;

/**
 * The bright stars: some hundred anywhere, and the figures of this sky, which are our own. Gives the shaders a small
 * picture with one star per cell of the six faces of a cube (see {@code onFace} in {@code night.glsl}), and the ends of
 * the lines between the stars of a figure. Knows neither the game nor OpenGL.
 */
final class Constellations {
	/** Cells along the edge of a face. */
	static final int CELLS = 16;
	/** Below the cells come the lines, two points for each. */
	static final int WIDTH = CELLS * 6, HEIGHT = CELLS + 3;
	private static final int MOST_LINES = WIDTH * 3 / 2;

	/** The middle of the galaxy, its pole, and what is overhead at midnight, among the stars. */
	static final double[] CORE = amongStars(world(-32, 19)), POLE = unit(cross(CORE, amongStars(world(60, 62)))), ZENITH = amongStars(new double[]{0, 1, 0});

	/** x, y, brightness of every star, in degrees around the middle; then the pairs that are joined. */
	private record Figure(double azimuth, double height, double roll, double scale, double[] stars, int[] lines) {
	}

	private static final Figure[] ALL = {
			// a crystal of ice near the pole: it can be seen all night
			new Figure(24, 31, 8, 1.0, new double[]{0, 0, .7, 7, 0, 1, 3.5, 6.1, .8, -3.5, 6.1, .8, -7, 0, 1, -3.5, -6.1, .8, 3.5, -6.1, .9, 4.4, 2, .3, -4.4, -2, .3},
					new int[]{0, 1, 0, 2, 0, 3, 0, 4, 0, 5, 0, 6}),
			// the dragon
			new Figure(78, 44, -10, 1.15, new double[]{-13, 4, .9, -10.4, 6.4, .6, -9.6, 2.6, .6, -6, 1.2, .7, -2.2, 3.4, 1.0, 1.6, 1.0, .6, 5, 3, .8, 8.6, .6, .6, 12, 2.6, .5, 15.6, 5.8, .8, -1.6, 9.2, .7, 3.4, 8.4, .5},
					new int[]{0, 1, 0, 2, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 4, 10, 10, 11, 11, 6}),
			// the pickaxe
			new Figure(132, 36, 24, 1.0, new double[]{0, -8, .8, 0, -2.6, .5, 0, 2.6, .7, 0, 6.8, 1.0, -4.2, 6.2, .6, -7.8, 3.6, .9, 4.2, 6.2, .6, 7.8, 3.6, .9},
					new int[]{0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 3, 6, 6, 7}),
			// the sword
			new Figure(205, 34, -34, 1.0, new double[]{0, 10, 1.1, 0, 5, .5, 0, 0, .6, 0, -4, .9, -3.4, -4.4, .7, 3.4, -4.4, .7, 0, -8.6, .8},
					new int[]{0, 1, 1, 2, 2, 3, 3, 4, 3, 5, 3, 6}),
			// the wolf
			new Figure(246, 40, 0, 1.1, new double[]{-9, 5.4, .9, -7, 8.2, .6, -5, 5.4, .7, -10.6, 3, .5, -4, 2, .6, 3.6, 2.4, .8, 6.6, 4.6, .6, 9.4, 3.2, .5, -3.8, -4, .7, 4.2, -4, .8, .2, -1, .3},
					new int[]{0, 1, 1, 2, 2, 0, 0, 3, 2, 4, 3, 4, 4, 5, 5, 6, 6, 7, 4, 8, 5, 9}),
			// the cat that sleeps
			new Figure(288, 52, 12, 1.0, new double[]{-5.6, 3, .6, -4.4, 5.6, .8, -2.8, 3.6, .5, -1, 5.2, .7, .2, 2.6, .6, 5, 1.4, .8, 6, -2.4, .7, 1.2, -4, .9, -4.6, -2.6, .6, -8, -3.6, .5},
					new int[]{0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 0, 8, 9}),
			// the ship
			new Figure(334, 60, 0, 1.05, new double[]{-8, -2, .9, -4.6, -5, .7, 4.6, -5, .7, 8, -2, .9, 0, -2, .5, 0, 8.4, 1.0, 5.6, 1.6, .6, -4.2, 1.6, .5},
					new int[]{0, 1, 1, 2, 2, 3, 3, 4, 4, 0, 4, 5, 5, 6, 6, 4, 5, 7}),
			// the bee
			new Figure(158, 68, 30, .95, new double[]{-5.4, 0, .8, -1.8, 1.4, .7, 2, 1.2, .6, 5.6, -.4, .9, 2, -2.2, .6, -1.8, -2, .6, -3, 6.4, .8, 1.6, 6, .7},
					new int[]{0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 0, 1, 6, 6, 7, 7, 2}),
			// the house, low in the east
			new Figure(52, 13, 0, .9, new double[]{-5, -4.6, .8, 5, -4.6, .8, 5, 1.6, .7, -5, 1.6, .7, 0, 6.4, 1.1, 1.4, -4.4, .4, 1.4, -1.2, .4},
					new int[]{0, 1, 1, 2, 2, 3, 3, 0, 3, 4, 4, 2, 5, 6}),
			// these rise before and after midnight
			new Figure(110, -24, 15, 1.1, new double[]{-7, 0, .9, -2.4, 3, .7, 3, 2.2, .6, 6, 0, .8, 3, -2.4, .6, -2.4, -2.8, .7, 9.8, 3, .7, 9.8, -3, .7, -4, .8, .4},
					new int[]{0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 0, 3, 6, 6, 7, 7, 3}),
			new Figure(252, -22, 0, 1.1, new double[]{0, -8, .8, 0, -2, .6, -5.6, 1.6, .7, 5.4, 1.2, .8, 0, 3.6, .5, -3.4, 6.6, .9, 3.4, 6.4, .7, 0, 9.6, 1.0},
					new int[]{0, 1, 1, 2, 1, 3, 1, 4, 2, 5, 3, 6, 5, 7, 6, 7, 4, 7})};

	/** Somebody stands over the horizon; only one style knows him. */
	private static final Figure HIM = new Figure(180, 21, 0, 1.25, new double[]{0, 9.6, .9, 0, 6, .7, -3, 5.4, .8, 3, 5.4, .8, -3.6, -.6, .7, 3.6, -.6, .7, -1.7, -1, .5, 1.7, -1, .5, -1.8, -9, .9, 1.8, -9, .9},
			new int[]{0, 1, 1, 2, 1, 3, 2, 4, 3, 5, 2, 6, 3, 7, 6, 7, 6, 8, 7, 9});

	private final float[] cells = new float[WIDTH * HEIGHT * 4];
	private int lineCount;

	private Constellations() {
	}

	/** @param cuprum whether the one figure that others do not see is there */
	static Constellations make(boolean cuprum) {
		Constellations c = new Constellations();
		for (Figure f : ALL) c.add(f);
		if (cuprum) c.add(HIM);
		Random luck = new Random(20_270_101L);
		for (int i = 0; i < 520; i++) {
			double y = luck.nextDouble() * 2 - 1, a = luck.nextDouble() * Math.PI * 2, r = Math.sqrt(1 - y * y);
			double[] d = {Math.cos(a) * r, y, Math.sin(a) * r};
			c.put(d, (float) (0.06 + 0.70 * Math.pow(luck.nextDouble(), 7)), luck.nextFloat(), false);
		}
		return c;
	}

	/** Four numbers per cell: place in it, brightness (0: no star), heat; then the directions to the ends of the lines. */
	float[] picture() {
		return cells;
	}

	int lineCount() {
		return lineCount;
	}

	private void add(Figure f) {
		double[] at = world(f.azimuth, f.height), right = world(f.azimuth + 90, 0);
		double[] up = cross(right, at);
		if (up[1] < 0) up = new double[]{-up[0], -up[1], -up[2]};
		int n = f.stars.length / 3;
		double[][] d = new double[n][];
		double cos = Math.cos(Math.toRadians(f.roll)), sin = Math.sin(Math.toRadians(f.roll));
		for (int i = 0; i < n; i++) {
			double x0 = Math.tan(Math.toRadians(f.stars[i * 3] * f.scale)), y0 = Math.tan(Math.toRadians(f.stars[i * 3 + 1] * f.scale));
			double x = x0 * cos - y0 * sin, y = y0 * cos + x0 * sin;
			double[] v = new double[3];
			for (int k = 0; k < 3; k++) v[k] = at[k] + right[k] * x + up[k] * y;
			d[i] = amongStars(unit(v));
			put(d[i], (float) (0.14 + 0.50 * Math.pow(f.stars[i * 3 + 2], 1.6)), (float) ((i * 0.37 + f.azimuth * 0.013) % 1.0 + 1.0) % 1f, true);
		}
		for (int i = 0; i < f.lines.length && lineCount < MOST_LINES; i += 2) {
			int o = (CELLS * WIDTH + lineCount * 2) * 4;
			for (int k = 0; k < 3; k++) {
				cells[o + k] = (float) d[f.lines[i]][k];
				cells[o + 4 + k] = (float) d[f.lines[i + 1]][k];
			}
			lineCount++;
		}
	}

	/** Stars of figures come first and stay; another one goes only where a cell is free. */
	private void put(double[] d, float bright, float heat, boolean always) {
		int major = Math.abs(d[0]) >= Math.abs(d[1]) && Math.abs(d[0]) >= Math.abs(d[2]) ? 0 : Math.abs(d[1]) >= Math.abs(d[2]) ? 1 : 2;
		boolean placed = false;
		// near the edge of a face its light reaches over to the next one: there it stands a second time, outside the last cell
		for (int axis = 0; axis < 3; axis++) {
			if (Math.abs(d[axis]) < 0.5) continue;
			int face = axis * 2 + (d[axis] > 0 ? 0 : 1);
			double m = Math.abs(d[axis]), a = axis == 0 ? d[1] : axis == 1 ? d[2] : d[0], b = axis == 0 ? d[2] : axis == 1 ? d[0] : d[1];
			double p = (Math.atan(a / m) * (2 / Math.PI) + 0.5) * CELLS, q = (Math.atan(b / m) * (2 / Math.PI) + 0.5) * CELLS;
			if (axis != major && (p < -0.5 || q < -0.5 || p > CELLS + 0.5 || q > CELLS + 0.5)) continue;
			int x = Math.max(0, Math.min(CELLS - 1, (int) Math.floor(p))), y = Math.max(0, Math.min(CELLS - 1, (int) Math.floor(q)));
			int o = ((y * WIDTH) + face * CELLS + x) * 4;
			if (cells[o + 2] > 0) {
				if (axis != major || !always) {
					if (axis == major) return;
					continue;
				}
				// two of a figure in one cell: the brighter one stays
				if (cells[o + 2] >= bright) return;
			}
			if (axis != major && !placed && !always) continue;
			placed |= axis == major;
			cells[o] = (float) (p - x);
			cells[o + 1] = (float) (q - y);
			cells[o + 2] = bright;
			cells[o + 3] = heat;
		}
	}

	/** Direction in the world: degrees from north over east, and above the horizon. */
	static double[] world(double azimuth, double height) {
		double a = Math.toRadians(azimuth), h = Math.toRadians(height);
		return new double[]{Math.sin(a) * Math.cos(h), Math.sin(h), -Math.cos(a) * Math.cos(h)};
	}

	/** What stands there at midnight: the sky has made half a turn around its axis then. */
	static double[] amongStars(double[] w) {
		double k = 2 * (SkyState.AXIS.x * w[0] + SkyState.AXIS.y * w[1] + SkyState.AXIS.z * w[2]);
		return new double[]{SkyState.AXIS.x * k - w[0], SkyState.AXIS.y * k - w[1], SkyState.AXIS.z * k - w[2]};
	}

	static double[] cross(double[] a, double[] b) {
		return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
	}

	static double[] unit(double[] v) {
		double l = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
		return new double[]{v[0] / l, v[1] / l, v[2] / l};
	}
}
