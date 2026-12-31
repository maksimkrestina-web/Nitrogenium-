package dev.nitrogenium.mixin.render.draw;

import dev.nitrogenium.render.LightMemo;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The light on a particle is looked up once in a tick, and not in every frame: between ticks it does not move. Many hang in
 * the same block, see {@link LightMemo}.
 */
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
	@Unique
	private int nitrogenium$light, nitrogenium$when;

	@Inject(method = "getLightCoords", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$light(float part, CallbackInfoReturnable<Integer> cir) {
		int now = LightMemo.now();
		if (nitrogenium$when != now) {
			nitrogenium$light = LightMemo.at(level, Mth.floor(x), Mth.floor(y), Mth.floor(z));
			nitrogenium$when = LightMemo.now();
		}
		cir.setReturnValue(nitrogenium$light);
	}
}
