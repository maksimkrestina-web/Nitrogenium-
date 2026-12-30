package dev.nitrogenium.start;

/** A shape that remembers what was found out about it. */
public interface Judged {
	/** 0: nobody has asked yet, 1: a full block, 2: something else. */
	byte nitrogenium$full();

	void nitrogenium$full(byte answer);

	/** Which of its sides carry what, or null. */
	boolean[] nitrogenium$sides();

	void nitrogenium$sides(boolean[] sides);
}
