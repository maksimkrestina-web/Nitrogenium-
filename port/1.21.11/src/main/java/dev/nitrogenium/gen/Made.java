package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.DensityFunctions;

/** What the mod adds to the game's {@code NoiseChunk}. */
public interface Made {
	/** null: the game fills this one itself. */
	Engine nitrogenium$engine();

	DensityFunctions.BeardifierOrMarker nitrogenium$beard();
}
