package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.DensityFunction;

/** One point to ask the functions about. */
final class Spot implements DensityFunction.FunctionContext {
	int x, y, z;
	/** values of the first {@link #ready} kept functions of this column, if it lies on the grid of four blocks */
	double[] flat;
	int ready;
	/** the buildings that reach this place, for functions that ask about them; null: none */
	DensityFunction near;
	/** the number that is handed to a function of another mod */
	double carried;
	/** the columns for which the game rounds down to the grid of four blocks; empty when {@link #wide} is 0 */
	int areaX, areaZ, wide;

	Spot to(int x, int y, int z) {
		this.x = x;
		this.y = y;
		this.z = z;
		return this;
	}

	boolean rounded() {
		int a = (x >> 2) - areaX, b = (z >> 2) - areaZ;
		return a >= 0 && b >= 0 && a < wide && b < wide;
	}

	@Override
	public int blockX() {
		return x;
	}

	@Override
	public int blockY() {
		return y;
	}

	@Override
	public int blockZ() {
		return z;
	}
}
