package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Climates;
import dev.nitrogenium.gen.Engine;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The biome of a single place, asked for by buildings and caves, from the numbers that are kept per column. */
@Mixin(BiomeSource.class)
public abstract class BiomeSourceMixin {
	@Inject(method = {"createUncachedResolver", "createCachingResolver"}, at = @At("HEAD"), cancellable = true)
	private void nitrogenium$kept(RandomState random, CallbackInfoReturnable<NoiseBiomeResolver> cir) {
		if (!((Object) this instanceof MultiNoiseBiomeSource source)) return;
		Engine e = Engine.made(random);
		NoiseBiomeResolver r = e == null || !e.trusts(source) ? null : e.biomes(((Climates.Source) this).nitrogenium$parameters());
		if (r != null) cir.setReturnValue(r);
	}
}
