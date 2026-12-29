package dev.nitrogenium.logic;

/** Implemented by the game's entities. */
public interface Resident {
	/** The bits of {@link Kin}. */
	int nitrogenium$kin();

	/** The store of the section the body is in, and its place there. */
	Folk nitrogenium$home();

	int nitrogenium$place();

	void nitrogenium$settle(Folk home, int place);
}
