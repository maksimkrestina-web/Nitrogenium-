package dev.nitrogenium.mixin.util;

import dev.nitrogenium.render.light.Lighting;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The weather of a style takes the place of the game's: its lightning is seen, its splashes are ours, and a sandstorm does not sound like rain. */
@Mixin(ClientLevel.class)
public abstract class StyleWeatherMixin {
	@Inject(method = "setSkyFlashTime", at = @At("HEAD"), require = 0)
	private void nitrogenium$struck(int time, CallbackInfo ci) {
		if (time >= 2) Lighting.struck();
	}

	@Inject(method = "addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void nitrogenium$ownSplashes(ParticleOptions particle, double x, double y, double z, double vx, double vy, double vz, CallbackInfo ci) {
		if (particle == ParticleTypes.RAIN && Lighting.ownDrops()) ci.cancel();
	}

	@Inject(method = "playLocalSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void nitrogenium$noRainSound(double x, double y, double z, SoundEvent sound, SoundSource source, float volume, float pitch, boolean delayed, CallbackInfo ci) {
		if ((sound == SoundEvents.WEATHER_RAIN || sound == SoundEvents.WEATHER_RAIN_ABOVE) && Lighting.silent()) ci.cancel();
	}
}
