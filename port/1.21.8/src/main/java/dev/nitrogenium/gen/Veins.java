package dev.nitrogenium.gen;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The long veins of copper and iron. */
final class Veins {
	static final int COPPER_BOTTOM = 0, COPPER_TOP = 50, IRON_BOTTOM = -60, IRON_TOP = -8;
	static final int BOTTOM = IRON_BOTTOM, TOP = COPPER_TOP;
	/** a vein starts where its function is this far from zero */
	static final float LEAST = 0.4F;

	private Veins() {
	}

	static BlockState ore(boolean copper) {
		return (copper ? Blocks.COPPER_ORE : Blocks.DEEPSLATE_IRON_ORE).defaultBlockState();
	}

	static BlockState raw(boolean copper) {
		return (copper ? Blocks.RAW_COPPER_BLOCK : Blocks.RAW_IRON_BLOCK).defaultBlockState();
	}

	static BlockState filler(boolean copper) {
		return (copper ? Blocks.GRANITE : Blocks.TUFF).defaultBlockState();
	}
}
