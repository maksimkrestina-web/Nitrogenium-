package dev.nitrogenium.logic;

import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a block state can mean to a moving body, as bits. A chunk section keeps the union of its blocks, so most
 * questions ("is there water here?") are answered without reading a single block.
 */
public final class Marks {
	/** The bits below are known. */
	public static final int KNOWN = 1;
	public static final int FLUID = 2;
	/** Does something to a body inside it. */
	public static final int TOUCH = 4;
	/** Has a shape to run into, or only the game can tell. */
	public static final int SOLID = 8;
	/** The shape reaches out of the block. */
	public static final int LARGE = 16;
	/** A liquid; only striders and the like can stand on it. */
	public static final int LIQUID = 32;
	public static final int ALL = KNOWN | FLUID | TOUCH | SOLID | LARGE | LIQUID;

	private Marks() {
	}

	/** Implemented by the game's chunk sections: the union over what the section holds (it can only be too large). */
	public interface Of {
		int nitrogenium$marks();
	}

	/** Implemented by the game's block states. */
	public interface Holder {
		int nitrogenium$marks();

		Form nitrogenium$form();
	}

	public static int of(BlockState state) {
		return ((Holder) (Object) state).nitrogenium$marks();
	}

	/** Worked out once per state. */
	public static int make(BlockState state, Form form) {
		int m = KNOWN;
		if (!state.getFluidState().isEmpty()) m |= FLUID;
		if (Samples.TOUCH.in(state.getBlock().getClass())) m |= TOUCH;
		if (form == Form.LIQUID) m |= LIQUID;
		else if (form != Form.NONE) {
			m |= SOLID;
			if (state.hasLargeCollisionShape()) m |= LARGE;
		}
		return m;
	}

	static boolean liquid(BlockState state) {
		return state.getBlock().getClass() == LiquidBlock.class;
	}
}
