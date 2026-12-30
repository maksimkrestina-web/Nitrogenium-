package dev.nitrogenium.mixin.memory;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.nitrogenium.memory.Pool;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The side of a shape: while the blocks are set up, equal ones are kept once, see {@link Pool}. */
@Mixin(VoxelShape.class)
public abstract class VoxelShapeMixin {
	@ModifyReturnValue(method = "calculateFace", at = @At("RETURN"))
	private VoxelShape nitrogenium$same(VoxelShape side) {
		return Pool.side(side);
	}
}
