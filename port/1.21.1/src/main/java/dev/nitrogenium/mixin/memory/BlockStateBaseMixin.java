package dev.nitrogenium.mixin.memory;

import dev.nitrogenium.memory.Pool;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Equal shapes are kept once, see {@link Pool}. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {
	@Inject(method = "initCache", at = @At("HEAD"))
	private void nitrogenium$open(CallbackInfo ci) {
		Pool.open();
	}

	@Inject(method = "initCache", at = @At("RETURN"))
	private void nitrogenium$same(CallbackInfo ci) {
		Pool.close();
	}
}
