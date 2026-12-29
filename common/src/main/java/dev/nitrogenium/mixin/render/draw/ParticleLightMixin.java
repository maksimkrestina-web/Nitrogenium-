package dev.nitrogenium.mixin.render.draw;

import dev.nitrogenium.render.LightMemo;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The light on a particle is looked up once per place and tick, see {@link LightMemo}. */
@Mixin(Particle.class)
public abstract class ParticleLightMixin {
	@Shadow
	@Final
	protected ClientLevel level;
	@Shadow
	protected double x;
	@Shadow
	protected double y;
	@Shadow
	protected double z;

	@Inject(method = "getLightColor", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$light(float part, CallbackInfoReturnable<Integer> cir) {
		cir.setReturnValue(LightMemo.at(level, Mth.floor(x), Mth.floor(y), Mth.floor(z)));
	}
}
