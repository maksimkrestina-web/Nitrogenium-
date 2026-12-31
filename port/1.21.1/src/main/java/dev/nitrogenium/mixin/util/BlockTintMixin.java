package dev.nitrogenium.mixin.util;

import dev.nitrogenium.mesh.Blend;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ColorResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** See {@link Blend}. */
@Mixin(ClientLevel.class)
public abstract class BlockTintMixin {
	@Inject(method = "calculateBlockTint", at = @At("HEAD"), cancellable = true, require = 0)
	private void nitrogenium$quick(BlockPos pos, ColorResolver resolver, CallbackInfoReturnable<Integer> cir) {
		int c = Blend.color((ClientLevel) (Object) this, pos, resolver);
		if (c != -1) cir.setReturnValue(c);
	}
}
