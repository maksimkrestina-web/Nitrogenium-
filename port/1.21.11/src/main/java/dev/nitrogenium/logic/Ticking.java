package dev.nitrogenium.logic;

/** Implemented by the game's chunk sections: a bit for every block that random ticks do something to. */
public interface Ticking {
	/** 64 numbers of 64 bits by {@code y << 8 | z << 4 | x}, or null while the section has not earned them yet. */
	long[] nitrogenium$ticks();
}
