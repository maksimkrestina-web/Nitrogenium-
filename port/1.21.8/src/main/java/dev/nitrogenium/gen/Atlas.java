package dev.nitrogenium.gen;

/**
 * Everything the world decides per column of four by four blocks - how far inland it is, how worn, how warm, how high -
 * kept for a square of 512 by 512 blocks. The game works these numbers out again for every chunk, and for the water
 * under the ground once more for the chunks around it.
 */
final class Atlas {
	private static final int SIZE = 128;

	static final class Place {
		final int x, z;
		final double[] v;
		/** the rough height of the ground; {@link Integer#MIN_VALUE} until somebody asks */
		int ground = Integer.MIN_VALUE;

		Place(int x, int z, double[] v) {
			this.x = x;
			this.z = z;
			this.v = v;
		}
	}

	private final Engine engine;
	private final Place[] table = new Place[SIZE * SIZE];

	Atlas(Engine engine) {
		this.engine = engine;
	}

	/** Quarter coordinates. Threads may fill the same place twice, which costs time and nothing else. */
	Place at(int x, int z) {
		int i = (z & SIZE - 1) * SIZE + (x & SIZE - 1);
		Place p = table[i];
		if (p != null && p.x == x && p.z == z) return p;
		p = new Place(x, z, engine.place(x, z));
		table[i] = p;
		return p;
	}
}
