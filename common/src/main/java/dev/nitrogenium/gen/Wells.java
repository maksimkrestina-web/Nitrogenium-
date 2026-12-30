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

		/** With everything in place: other threads find it in the table without waiting for anybody. */
		private Column(int gridX, int gridZ, int[] x, int[] y, int[] z) {
			this.gridX = gridX;
			this.gridZ = gridZ;
			this.x = x;
			this.y = y;
			this.z = z;
			rounded = new Aquifer.FluidStatus[x.length];
			plain = new Aquifer.FluidStatus[x.length];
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
		int[] x = new int[rows], y = new int[rows], z = new int[rows];
		for (int k = 0; k < rows; k++) {
			RandomSource r = random.at(gridX, k + gridY, gridZ);
			x[k] = (gridX << 4) + r.nextInt(10);
			y[k] = (k + gridY) * 12 + r.nextInt(9);
			z[k] = (gridZ << 4) + r.nextInt(10);
		}
		return table[i] = new Column(gridX, gridZ, x, y, z);
	}
}
