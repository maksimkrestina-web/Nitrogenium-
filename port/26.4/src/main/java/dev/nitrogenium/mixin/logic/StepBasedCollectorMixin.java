package dev.nitrogenium.mixin.logic;

import net.minecraft.world.entity.InsideBlockEffectApplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ten empty lists were copied for every mob at every tick; now only after something was put into them. */
@Mixin(InsideBlockEffectApplier.StepBasedCollector.class)
public abstract class StepBasedCollectorMixin {
	@Unique
	private boolean nitrogenium$any;

	@Inject(method = {"apply", "runBefore", "runAfter"}, at = @At("HEAD"))
	private void nitrogenium$something(CallbackInfo ci) {
		nitrogenium$any = true;
	}

	@Inject(method = "flushStep", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$nothing(CallbackInfo ci) {
		if (!nitrogenium$any) ci.cancel();
		nitrogenium$any = false;
	}
}
