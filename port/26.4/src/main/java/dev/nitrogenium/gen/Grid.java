package dev.nitrogenium.gen;

/**
 * The heights at which functions are worked out before the blocks between them get theirs. Data packs may have several of
 * these; the finest one gives the cells that a chunk is filled by, and every other fits into it a whole number of times.
 */
final class Grid {
	final int index;
	/** blocks from one level to the next, and how many cells of the finest grid lie between them */
	final int step, scale;
	final int[] heights;

	Grid(int index, int step, int finest, int minY, int height) {
		this.index = index;
		this.step = step;
		scale = step / finest;
		heights = new int[height / step + 1];
		for (int i = 0; i < heights.length; i++) heights[i] = minY + i * step;
	}
}
