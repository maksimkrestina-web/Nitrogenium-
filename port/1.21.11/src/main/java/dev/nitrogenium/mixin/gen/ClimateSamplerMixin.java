package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Climates;
import dev.nitrogenium.gen.Engine;
import net.minecraft.world.level.biome.Climate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The climate of a place for everyone else who asks: mods with biomes of their own, the search for a biome or a place to start. */
@Mixin(Climate.Sampler.class)
public abstract class ClimateSamplerMixin {
	@Inject(method = "sample", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$kept(int x, int y, int z, CallbackInfoReturnable<Climate.TargetPoint> cir) {
		Engine e = Engine.of((Climate.Sampler) (Object) this);
		if (e != null) cir.setReturnValue(Climates.climate(e, x, y, z));
	}
}
