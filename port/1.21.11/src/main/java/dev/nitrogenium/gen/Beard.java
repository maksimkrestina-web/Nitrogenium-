package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** The ground that is drawn up to buildings and cut away around them, and how far that reaches. */
public final class Beard {
	final DensityFunctions.BeardifierOrMarker source;
	final int x0, y0, z0, x1, y1, z1;

	private Beard(DensityFunctions.BeardifierOrMarker source, BoundingBox b) {
		this.source = source;
		x0 = b.minX();
		y0 = b.minY();
		z0 = b.minZ();
		x1 = b.maxX();
		y1 = b.maxY();
		z1 = b.maxZ();
	}

	/** null: no buildings near. */
	public static Beard of(DensityFunctions.BeardifierOrMarker b) {
		if (b == DensityFunctions.BeardifierMarker.INSTANCE) return null;
		if (b instanceof Beardifier k) return k.affectedBox == null ? null : new Beard(b, k.affectedBox);
		return new Beard(b, new BoundingBox(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE));
	}

	boolean touches(Cell c) {
		return x0 < c.x + c.w && x1 >= c.x && y0 < c.y + c.h && y1 >= c.y && z0 < c.z + c.w && z1 >= c.z;
	}
}
