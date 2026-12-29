package dev.nitrogenium.logic;

import net.minecraft.world.level.chunk.LevelChunk;

/** Implemented by the game's worlds: a loaded chunk without a search, null when it has to be asked for. */
public interface Near {
	LevelChunk nitrogenium$near(int x, int z);

	Walls nitrogenium$walls();

	/** Only on the server. */
	Current nitrogenium$current();
}
