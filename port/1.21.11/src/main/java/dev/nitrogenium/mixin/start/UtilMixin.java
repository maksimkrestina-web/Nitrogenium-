package dev.nitrogenium.mixin.start;

import com.mojang.datafixers.DSL;
import com.mojang.datafixers.types.Type;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * For every kind of body the game looks whether worlds of older versions know it, writes a line to the log if they do
 * not, and throws the answer away. That alone would set up everything {@link dev.nitrogenium.start.LazyFixer} puts off.
 */
@Mixin(Util.class)
public abstract class UtilMixin {
	@Inject(method = "fetchChoiceType", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$unasked(DSL.TypeReference kind, String name, CallbackInfoReturnable<Type<?>> cir) {
		cir.setReturnValue(null);
	}
}
