package dev.nitrogenium.mixin.light;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.phys.shapes.Shapes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

/** Where the open sky ends in every column. */
@Mixin(ChunkSkyLightSources.class)
public abstract class ChunkSkyLightSourcesMixin {
	/**
	 * @author Nitrogenium
	 * @reason asked for every block from the top of a chunk down to the ground; two blocks without a shape of their own need no comparing
	 */
	@Overwrite
	private static boolean isEdgeOccluded(BlockGetter level, BlockPos over, BlockState above, BlockPos under, BlockState below) {
		if (below.getLightBlock(level, under) != 0) return true;
		if (LightEngine.isEmptyShape(above) && LightEngine.isEmptyShape(below)) return false;
		return Shapes.faceShapeOccludes(LightEngine.getOcclusionShape(level, over, above, Direction.DOWN), LightEngine.getOcclusionShape(level, under, below, Direction.UP));
	}
}
