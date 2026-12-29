package dev.nitrogenium.mixin.logic;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Whether a chest still stands on a chest is looked up again only after the block has changed. */
@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$BoundTickingBlockEntity")
public abstract class BoundTickingBlockEntityMixin {
	@Unique
	private BlockState nitrogenium$right;

	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/BlockEntityType;isValid(Lnet/minecraft/world/level/block/state/BlockState;)Z"))
	private boolean nitrogenium$valid(BlockEntityType<?> type, BlockState state, Operation<Boolean> original) {
		if (state == nitrogenium$right) return true;
		boolean ok = original.call(type, state);
		if (ok) nitrogenium$right = state;
		return ok;
	}
}
