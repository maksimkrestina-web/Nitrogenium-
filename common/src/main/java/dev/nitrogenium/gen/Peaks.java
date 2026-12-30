package dev.nitrogenium.gen;

/** Implemented by the game's height maps. */
public interface Peaks {
	/** the highest number in the map */
	int nitrogenium$peak();

	void nitrogenium$set(int x, int z, int y);
}
