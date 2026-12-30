package dev.nitrogenium.logic;

import net.minecraft.world.level.chunk.LevelChunk;

/** Implemented by the server's store of chunks. */
public interface Loaded {
	/** A chunk that was asked for since the store last changed, only on the server's thread; null otherwise. */
	LevelChunk nitrogenium$loaded(int x, int z);
}
