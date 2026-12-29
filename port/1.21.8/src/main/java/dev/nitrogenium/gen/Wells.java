package dev.nitrogenium.gen;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;

/**
 * The middles of the liquids under the ground, kept for a square of 512 by 512 blocks: a chunk needs nine columns of
 * them, and its neighbours need the same ones again.
 */
final class Wells {
	private static final int SIZE = 32;

	/** One column of middles; where they are and what stands in them, as far as somebody has asked. */
	static final class Column {
		final int gridX, gridZ;
		final int[] x, y, z;
		/** near the chunk that is made the game rounds some numbers to its grid of four blocks, farther away it does not */
		final Aquifer.FluidStatus[] rounded, plain;

		private Column(int gridX, int gridZ, int n) {
			this.gridX = gridX;
			this.gridZ = gridZ;
			x = new int[n];
			y = new int[n];
			z = new int[n];
			rounded = new Aquifer.FluidStatus[n];
			plain = new Aquifer.FluidStatus[n];
		}
	}

	private final PositionalRandomFactory random;
	/** lowest row and how many there are */
	final int gridY, rows;
	private final Column[] table = new Column[SIZE * SIZE];

	Wells(PositionalRandomFactory random, int minY, int height) {
		this.random = random;
		gridY = Math.floorDiv(minY + 1, 12) - 1;
		rows = Math.floorDiv(minY + height + 1, 12) + 1 - gridY + 1;
	}

	/** Two threads may work out the same column, with the same result. */
	Column at(int gridX, int gridZ) {
		int i = (gridZ & SIZE - 1) * SIZE + (gridX & SIZE - 1);
		Column c = table[i];
		if (c != null && c.gridX == gridX && c.gridZ == gridZ) return c;
		c = new Column(gridX, gridZ, rows);
		for (int k = 0; k < rows; k++) {
			RandomSource r = random.at(gridX, k + gridY, gridZ);
			c.x[k] = (gridX << 4) + r.nextInt(10);
			c.y[k] = (k + gridY) * 12 + r.nextInt(9);
			c.z[k] = (gridZ << 4) + r.nextInt(10);
		}
		table[i] = c;
		return c;
	}
}
