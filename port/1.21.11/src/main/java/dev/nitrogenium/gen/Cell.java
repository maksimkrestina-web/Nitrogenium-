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

	void give(int n) {
		taken -= n;
	}
}
