package dev.nitrogenium.mixin.start;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.nitrogenium.start.Judged;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;

/** Whether a shape is a full block is asked for every state at the start and all the time later on; the shape remembers the answer instead of a cache with locks. */
@Mixin(Block.class)
public abstract class BlockMixin {
	@WrapMethod(method = "isShapeFullBlock")
	private static boolean nitrogenium$full(VoxelShape shape, Operation<Boolean> ask) {
		Judged j = (Judged) shape;
		byte known = j.nitrogenium$full();
		if (known != 0) return known == 1;
		boolean full = ask.call(shape);
		j.nitrogenium$full((byte) (full ? 1 : 2));
		return full;
	}
}
