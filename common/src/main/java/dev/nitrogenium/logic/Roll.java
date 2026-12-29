package dev.nitrogenium.logic;

/** Implemented by the game's map of chunks: the list of ticking chunks is out of date. */
public interface Roll {
	void nitrogenium$stale();
}
