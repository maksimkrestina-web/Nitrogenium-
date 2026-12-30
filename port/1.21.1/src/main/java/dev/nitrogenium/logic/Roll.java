package dev.nitrogenium.logic;

/** Implemented by the game's map of chunks: lists of ticking chunks that are kept until chunks or players move. */
public interface Roll {
	/** Tickets of chunks have changed. */
	void nitrogenium$stale();

	/** Another number after every change of what is loaded or ticks. */
	int nitrogenium$changes();

	/** Implemented by the keeper of the distances to players. */
	interface Players {
		/** Goes up when a player enters another chunk. */
		int nitrogenium$steps();

		/** See {@link Range}. */
		int nitrogenium$moves();
	}

	/** Implemented by the game's list of the chunks that tick; it changes without a chunk being loaded, too. */
	interface Range {
		/** Goes up with every chunk that begins or ends to tick. */
		int nitrogenium$moves();
	}
}
