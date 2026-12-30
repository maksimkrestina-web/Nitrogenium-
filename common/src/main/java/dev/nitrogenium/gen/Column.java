package dev.nitrogenium.gen;

/** A column of heights that is being filled in: the room for the rows in between and what has already been found out about it. */
final class Column {
	final Engine engine;
	final Spot spot = new Spot();
	/** 2D functions that are only worked out where somebody asks */
	final double[] own;
	final boolean[] known;
	/** rows that more than one function asks for, and which part of them is there */
	final double[][] shared;
	final int[] from, to;
	/** the buildings of the chunk that is being filled, if some function wants to know about them; or null */
	Beard beard;
	private double[][] room = new double[16][];
	private int taken;

	Column(Engine engine) {
		this.engine = engine;
		own = new double[engine.lazy];
		known = new boolean[engine.lazy];
		shared = new double[engine.shares][engine.levels];
		from = new int[engine.shares];
		to = new int[engine.shares];
	}

	/** Blocks; both on the grid of four. */
	Column at(int x, int z) {
		return at(x, z, engine.atlas.at(x >> 2, z >> 2));
	}

	Column at(int x, int z, Atlas.Place p) {
		spot.to(x, 0, z);
		spot.flat = p.v;
		spot.ready = p.v.length;
		spot.near = beard == null ? null : beard.in(x, z);
		java.util.Arrays.fill(known, false);
		java.util.Arrays.fill(to, 0);
		java.util.Arrays.fill(from, 0);
		taken = 0;
		return this;
	}

	double[] take() {
		if (taken == room.length) room = java.util.Arrays.copyOf(room, taken * 2);
		double[] r = room[taken];
		if (r == null) r = room[taken] = new double[engine.levels];
		taken++;
		return r;
	}

	void give(int n) {
		taken -= n;
	}
}
