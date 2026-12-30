package dev.nitrogenium.logic;

/**
 * Implemented by the game's store of beds, workplaces and portals: the sections of one column of chunks that have any.
 * Looking for a bed asks 81 columns of 24 sections each; all but a few of them are empty.
 */
public interface Haunts {
	/** The sections that hold something, from the bottom up; loads the column like the game would. */
	Object[] nitrogenium$column(int x, int z);
}
