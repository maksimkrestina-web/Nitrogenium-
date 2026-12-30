package dev.nitrogenium.logic;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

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
	/** A liquid that does more to a body than putting out a fire: anything but water. */
	public static final int BURNS = 64;
	/** Mobs keep away from it when they walk. */
	public static final int HAZARD = 128;
	public static final int ALL = KNOWN | FLUID | TOUCH | SOLID | LARGE | LIQUID | BURNS | HAZARD;

	/** Goes up when data packs were loaded: what is known about states and sections may be different now. */
	public static int epoch;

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

	/** Implemented by the game's block states: everything above may have changed, the tags were loaded again. */
	public interface Forgetful {
		void nitrogenium$forget();
	}

	public static int of(BlockState state) {
		return ((Holder) (Object) state).nitrogenium$marks();
	}

	/** Worked out once per state. */
	public static int make(BlockState state, Form form) {
		int m = KNOWN;
		if (!state.getFluidState().isEmpty()) {
			m |= FLUID;
			if (!state.getFluidState().is(Fluids.WATER) || !state.getFluidState().getType().getClass().getName().startsWith("net.minecraft.")) m |= BURNS;
		}
		if (Samples.TOUCH.in(state.getBlock().getClass()) || state.is(BlockTags.FALL_DAMAGE_RESETTING)) m |= TOUCH;
		if (Road.harmful(((Road.Holder) (Object) state).nitrogenium$road())) m |= HAZARD;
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
