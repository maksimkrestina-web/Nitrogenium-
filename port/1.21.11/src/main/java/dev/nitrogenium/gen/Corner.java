package dev.nitrogenium.gen;

import java.util.Arrays;

/** One edge that cells share: the values of the interpolated functions over its heights, worked out from below as far as somebody needs. */
final class Corner {
	/** what is this far under zero stays there whatever is done to it */
	static final double BELOW = -1.0E-6;
	private final Engine engine;
	private final Column column;
	int x, z;
	private Atlas.Place place;
	final double[][] v;
	/** the part of every row that is there */
	private final int[] from, to;
	/** only a few levels are wanted: rows grow downwards bit by bit */
	private boolean few;
	/** from this level up the ground's density is under zero for certain, without a look at any noise */
	int sky;

	Corner(Engine engine, Column column) {
		this.engine = engine;
		this.column = column;
		v = new double[engine.corners.length][engine.levels];
		from = new int[engine.corners.length];
		to = new int[engine.corners.length];
	}

	Corner open(int x, int z, boolean few) {
		this.few = few;
		this.x = x;
		this.z = z;
		place = engine.atlas.at(x >> 2, z >> 2);
		Arrays.fill(from, 0);
		Arrays.fill(to, 0);
		Column c = column.at(x, z, place);
		Fn f = engine.corners[0];
		double[] l = c.take(), h = c.take();
		int b = engine.levels;
		sky = b;
		search:
		while (b > 0) {
			int a = Math.max(0, b - 12);
			f.range(c, l, h, a, b);
			for (int k = b - 1; k >= a; k--) {
				if (!(h[k] < BELOW)) break search;
				sky = k;
			}
			b = a;
		}
		c.give(2);
		if (sky > 0 && !few) {
			f.fill(c, v[0], 0, sky);
			to[0] = sky;
		}
		return this;
	}

	boolean unseen(int i, int level) {
		return level < from[i] || level >= to[i];
	}

	/** The levels [a, b) are there afterwards. */
	double[] need(int i, int a, int b) {
		int f = from[i], t = to[i];
		if (a >= f && b <= t) return v[i];
		Column c = column.at(x, z, place);
		Fn fn = engine.corners[i];
		int low = few ? Math.max(0, a - 2) : 0;
		if (f == t) {
			fn.fill(c, v[i], f = low, t = b);
		} else {
			if (a < f) {
				fn.fill(c, v[i], low, f);
				f = low;
			}
			if (b > t) {
				fn.fill(c, v[i], t, b);
				t = b;
			}
		}
		from[i] = f;
		to[i] = t;
		return v[i];
	}
}
