package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.Beardifier;

/** One point to ask the functions about. */
final class Spot {
	int x, y, z;
	/** Asked as part of a volume: the game multiplies coordinates in another order then, which can show in the last bit. */
	boolean volume;
	/** the buildings that reach this place, for functions that ask about them; null: none */
	Beardifier near;
	/** values of the first {@link #ready} kept functions of this column, if it lies on the grid of four blocks */
	float[] flat;
	int ready;

	Spot to(int x, int y, int z) {
		this.x = x;
		this.y = y;
		this.z = z;
		return this;
	}
}
