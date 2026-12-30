package dev.nitrogenium.gen;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;

/**
 * Blocks as bytes. While a chunk is made it is a plain array of these; the same block has the same number in all chunks
 * of a world. A liquid that has to be looked at again later has a number of its own.
 */
final class Kinds {
	static final int AIR = 0, ROCK = 1;
	private static final int MOST = 255;

	/** Too many different blocks for a byte. */
	static final class Full extends RuntimeException {
		Full() {
			super("too many kinds of blocks", null, false, false);
		}
	}

	private volatile int count;
	final BlockState[] state = new BlockState[256];
	final boolean[] air = new boolean[256], fluid = new boolean[256], flows = new boolean[256];
	/** the same block without the wish to flow */
	final byte[] still = new byte[256];

	/** What the rock is made of as long as no rule has said anything else; null: nothing, it gets its block from the rules. */
	Kinds(BlockState rock) {
		put(AIR, Blocks.AIR.defaultBlockState(), false);
		put(ROCK, rock, false);
		count = 2;
	}

	private void put(int k, BlockState s, boolean flowing) {
		if (k >= MOST) throw new Full();
		state[k] = s;
		if (s != null) {
			air[k] = s.isAir();
			fluid[k] = !s.getFluidState().isEmpty();
		}
		flows[k] = flowing;
		still[k] = (byte) (flowing ? k - 1 : k);
	}

	int count() {
		return count;
	}

	int of(BlockState s) {
		int n = count;
		for (int i = 0; i < n; i++) if (state[i] == s) return i;
		synchronized (this) {
			for (int i = n; i < count; i++) if (state[i] == s) return i;
			int k = count;
			put(k, s, false);
			if (fluid[k]) put(k + 1, s, true);
			// the others look without waiting: what they see has to be complete
			count = fluid[k] ? k + 2 : k + 1;
			return k;
		}
	}

	/** A liquid that has to be looked at again; anything else is just itself. */
	int flowing(BlockState s) {
		int k = of(s);
		return fluid[k] ? k + 1 : k;
	}

	BlockState[] states() {
		return Arrays.copyOf(state, count);
	}
}
