package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Climates;
import dev.nitrogenium.gen.Engine;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** All biomes of a new chunk at once. */
@Mixin(ChunkAccess.class)
public abstract class ChunkAccessMixin {
	@Inject(method = "fillBiomesFromNoise", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$biomes(BiomeResolver from, Climate.Sampler sampler, CallbackInfo ci) {
		if (!(from instanceof MultiNoiseBiomeSource source)) return;
		Engine e = Engine.of(sampler);
		Climates<Holder<Biome>> c = e == null || !e.trusts(source) ? null : Climates.flat(((Climates.Source) from).nitrogenium$parameters());
		if (c == null) return;
		Climates.fill(c, e, (ChunkAccess) (Object) this);
		ci.cancel();
	}
}
