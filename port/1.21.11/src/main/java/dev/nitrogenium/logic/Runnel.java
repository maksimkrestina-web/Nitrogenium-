package dev.nitrogenium.logic;

import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;

/**
 * The surroundings of a flowing block while it looks for the nearest hole: a square of 17×17 blocks around it and the
 * places the search still has to go. Reused, one search at a time.
 */
public final class Runnel {
	/** Middle of the square. */
	public static final int MIDDLE = 8 * 17 + 8;
	/** Steps of the four sides in the square: north, east, south, west. */
	public static final int[] STEP = {-17, 1, 17, -1};

	public final BlockState[] states = new BlockState[289];
	/** 0 not looked at, 1 water can fall there, 2 it cannot. */
	public final byte[] holes = new byte[289];
	public final byte[] seen = new byte[289];
	public final int[] queue = new int[289];
	private int round;

	/** Implemented by the game's block states: whether any liquid may flow in, 0 not known yet, 1 yes, 2 no. */
	public interface Holder {
		byte nitrogenium$holds();

		void nitrogenium$holds(byte b);
	}

	public void begin() {
		Arrays.fill(states, null);
		Arrays.fill(holes, (byte) 0);
		Arrays.fill(seen, (byte) 0);
		round = 0;
	}

	/** A new number for {@link #seen}. */
	public byte round() {
		return (byte) ++round;
	}
}
