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
	private final int[] have;
	/** from this level up the ground's density is under zero for certain, without a look at any noise */
	int sky;

	Corner(Engine engine, Column column) {
		this.engine = engine;
		this.column = column;
		v = new double[engine.corners.length][engine.levels];
		have = new int[engine.corners.length];
	}

	Corner open(int x, int z) {
		this.x = x;
		this.z = z;
		place = engine.atlas.at(x >> 2, z >> 2);
		Arrays.fill(have, 0);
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
		if (sky > 0) {
			f.fill(c, v[0], 0, sky);
			have[0] = sky;
		}
		return this;
	}

	boolean unseen(int i, int level) {
		return level >= have[i];
	}

	/** Every level under this one is there afterwards. */
	double[] need(int i, int to) {
		if (have[i] < to) {
			engine.corners[i].fill(column.at(x, z, place), v[i], have[i], to);
			have[i] = to;
		}
		return v[i];
	}
}
