package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Climates;
import dev.nitrogenium.gen.Engine;
import dev.nitrogenium.gen.Zoom;
import net.minecraft.util.Util;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.CachedChunkBiomeResolver;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

/** All biomes of a new chunk at once. */
@Mixin(ChunkGenerator.class)
public abstract class ChunkGeneratorMixin {
	@Shadow
	@Final
	protected BiomeSource biomeSource;

	@Inject(method = "doCreateNoiseBiomes", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$biomes(Blender blender, RandomState random, ProtoChunk chunk, PalettedContainerFactory factory, CallbackInfo ci) {
		if (!((Object) this instanceof NoiseBasedChunkGenerator g) || !(biomeSource instanceof MultiNoiseBiomeSource source) || !blender.isEmpty() || chunk.isUpgrading()) return;
		Engine e = Engine.of(random, g.generatorSettings().value());
		if (e == null || !e.trusts(source)) return;
		NoiseBiomeResolver r = e.biomes(((Climates.Source) biomeSource).nitrogenium$parameters(), chunk.getPos().getMinBlockX() >> 2, chunk.getMinY() >> 2, chunk.getPos().getMinBlockZ() >> 2, chunk.getHeight() >> 2);
		if (r == null) return;
		chunk.fillNoiseBiomesFromNoise(factory, r);
		ci.cancel();
	}

	@Inject(method = "createBiomes", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$blocks(NoiseBiomeResolver from, RandomState random, ChunkAccess chunk, CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
		if (Engine.off) return;
		cir.setReturnValue(CompletableFuture.supplyAsync(() -> {
			long seed = BiomeManager.obfuscateSeed(random.seed());
			if (!Zoom.fill(chunk, from, seed)) chunk.fillBiomes(new CachedChunkBiomeResolver(chunk, from, seed));
			return chunk;
		}, Util.backgroundExecutor().forName("createBiomes")));
	}
}
