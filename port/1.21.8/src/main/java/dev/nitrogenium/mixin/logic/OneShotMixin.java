package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Needs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.OneShot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Looks at the needed memories before the chain of conditions is taken apart. */
@Mixin(OneShot.class)
public abstract class OneShotMixin<E extends LivingEntity> implements Needs.Told {
	@Unique
	private Needs nitrogenium$needs;

	@Override
	public void nitrogenium$needs(Needs needs) {
		nitrogenium$needs = needs;
	}

	@Inject(method = "tryStart", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$try(ServerLevel level, E body, long now, CallbackInfoReturnable<Boolean> cir) {
		if (nitrogenium$needs != null && !nitrogenium$needs.met(body.getBrain())) cir.setReturnValue(false);
	}
}
