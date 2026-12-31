package dev.nitrogenium.gen;

/** The cell of the coarse grid that is being filled with blocks. */
final class Cell {
	/** width and height in blocks */
	final int w, h;
	/** lowest block */
	int x, y, z;
	/** level of the lower corners */
	int level;
	/** x0 z0, x1 z0, x0 z1, x1 z1 */
	Corner a, b, c, d;
	final Spot spot = new Spot();
	private double[][] room = new double[8][];
	private int taken;

	Cell(int w, int h) {
		this.w = w;
		this.h = h;
	}

	double[] take() {
		if (taken == room.length) room = java.util.Arrays.copyOf(room, taken * 2);
		double[] r = room[taken];
		if (r == null) r = room[taken] = new double[w * w * h];
		taken++;
		return r;
	}

	/** What a function that does not depend on the height is at the blocks of a column of cells: along x, then z. */
	static final class Plan {
		private int x, z;
		private boolean known;
		final double[] v;
		double lo, hi;

		private Plan(int n) {
			v = new double[n];
		}
	}

	private Plan[] plans = new Plan[4];

	Plan plan(int index, Fn fn) {
		if (index >= plans.length) plans = java.util.Arrays.copyOf(plans, index + 4);
		Plan p = plans[index];
		if (p == null) p = plans[index] = new Plan(w * w);
		if (p.known && p.x == x && p.z == z) return p;
		p.lo = Double.POSITIVE_INFINITY;
		p.hi = Double.NEGATIVE_INFINITY;
		int i = 0;
		for (int a = 0; a < w; a++) {
			for (int b = 0; b < w; b++) {
				double v = p.v[i++] = fn.at(spot.to(x + a, y, z + b));
				p.lo = Math.min(p.lo, v);
				p.hi = Math.max(p.hi, v);
			}
		}
		p.x = x;
		p.z = z;
		p.known = true;
		return p;
	}

	void give(int n) {
		taken -= n;
	}
}
