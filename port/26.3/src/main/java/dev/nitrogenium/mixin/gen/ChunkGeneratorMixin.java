package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Climates;
import dev.nitrogenium.gen.Engine;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** All biomes of a new chunk at once. */
@Mixin(ChunkGenerator.class)
public abstract class ChunkGeneratorMixin {
	@Shadow
	@Final
	protected BiomeSource biomeSource;

	@Inject(method = "doCreateBiomes", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$biomes(Blender blender, RandomState random, ChunkAccess chunk, CallbackInfo ci) {
		if (!((Object) this instanceof NoiseBasedChunkGenerator g) || !(biomeSource instanceof MultiNoiseBiomeSource source) || !blender.isEmpty() || chunk.isUpgrading()) return;
		Engine e = Engine.of(random, g.generatorSettings().value(), g);
		if (e == null || !e.trusts(source)) return;
		BiomeResolver r = e.biomes(((Climates.Source) biomeSource).nitrogenium$parameters(), chunk.getPos().getMinBlockX() >> 2, chunk.getMinY() >> 2, chunk.getPos().getMinBlockZ() >> 2, chunk.getHeight() >> 2);
		if (r == null) return;
		chunk.fillBiomesFromNoise(r);
		ci.cancel();
	}
}
