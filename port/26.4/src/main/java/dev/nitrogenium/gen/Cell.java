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
	/** limits on their way through a function */
	final float[] pair = new float[2];
	/** A block is asked about without the ones under it, for which some versions of the game count in another way. */
	boolean alone;
	private float[][] room = new float[8][];
	private int taken;

	Cell(int w, int h) {
		this.w = w;
		this.h = h;
		spot.volume = true;
	}

	float[] take() {
		if (taken == room.length) room = java.util.Arrays.copyOf(room, taken * 2);
		float[] r = room[taken];
		if (r == null) r = room[taken] = new float[w * w * h];
		taken++;
		return r;
	}

	void give(int n) {
		taken -= n;
	}
}
