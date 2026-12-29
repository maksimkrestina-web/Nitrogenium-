package dev.nitrogenium.logic;

/** Implemented by the game's map of chunks: lists of ticking chunks that are kept until chunks or players move. */
public interface Roll {
	/** Tickets of chunks have changed. */
	void nitrogenium$stale();

	/** Goes up with every such change. */
	int nitrogenium$changes();

	/** Implemented by the keeper of the distances to players. */
	interface Players {
		/** Goes up when a player enters another chunk. */
		int nitrogenium$steps();
	}
}
