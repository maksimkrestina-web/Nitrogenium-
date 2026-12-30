package dev.nitrogenium.gen;

/** A column of heights that is being filled in: the room for the rows in between and what has already been found out about it. */
final class Column {
	final Engine engine;
	final Spot spot = new Spot();
	/** 2D functions that are only worked out where somebody asks */
	final float[] own;
	final boolean[] known;
	/** rows that more than one function asks for, and which part of them is there */
	final float[][] shared;
	final int[] from, to;
	/** a lower and an upper limit on their way through a function */
	final float[] pair = new float[2];
	private float[][] room = new float[16][];
	private int taken;

	Column(Engine engine) {
		this.engine = engine;
		spot.volume = true;
		own = new float[engine.lazy];
		known = new boolean[engine.lazy];
		shared = new float[engine.shares][engine.levels];
		from = new int[engine.shares];
		to = new int[engine.shares];
	}

	/** Blocks; both on the grid of four. */
	Column at(int x, int z, Atlas.Place p) {
		spot.to(x, 0, z);
		spot.flat = p.v;
		spot.ready = p.v.length;
		java.util.Arrays.fill(known, false);
		java.util.Arrays.fill(to, 0);
		java.util.Arrays.fill(from, 0);
		taken = 0;
		return this;
	}

	float[] take() {
		if (taken == room.length) room = java.util.Arrays.copyOf(room, taken * 2);
		float[] r = room[taken];
		if (r == null) r = room[taken] = new float[engine.levels];
		taken++;
		return r;
	}

	void give(int n) {
		taken -= n;
	}
}
