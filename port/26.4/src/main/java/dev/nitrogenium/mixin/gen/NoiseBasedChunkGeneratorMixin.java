package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Engine;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;
import java.util.function.Supplier;

/** Rock, hollows, water, ore, caves and what lies on top of a chunk, and the height of the ground for buildings, from the mod's generator. */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseBasedChunkGeneratorMixin {
	@Shadow
	@Final
	private Holder<NoiseGeneratorSettings> settings;
	@Shadow
	@Final
	private Supplier<Aquifer.FluidPicker> globalFluidPicker;

	@Shadow
	private CarvingMask generateCarvingMask(ChunkAccess chunk, Blender blender, RandomState random, WorldGenRegion region, NoiseBiomeResolver biomes, LevelHeightAccessor level, VerticalAnchor.Context anchors) {
		throw new AssertionError();
	}

	/** The open water of the game itself depends on the height alone. */
	@Unique
	private static boolean nitrogenium$plain(Aquifer.FluidPicker p) {
		return p.getClass().getName().startsWith(NoiseBasedChunkGenerator.class.getName());
	}

	/** 1: some biome of this world has caves of the old kind, 2: none has */
	@Unique
	private volatile int nitrogenium$caves;

	@Unique
	private boolean nitrogenium$carved() {
		int k = nitrogenium$caves;
		if (k == 0) {
			NoiseBasedChunkGenerator g = (NoiseBasedChunkGenerator) (Object) this;
			k = 2;
			for (Holder<Biome> b : g.getBiomeSource().possibleBiomes()) if (g.getBiomeGenerationSettings(b).getCarvers().iterator().hasNext()) k = 1;
			nitrogenium$caves = k;
		}
		return k == 1;
	}

	@Inject(method = "buildTerrain(Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/blending/Blender;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/server/level/WorldGenRegion;Ljava/util/Set;Lnet/minecraft/world/level/levelgen/NoiseSettings;)Lnet/minecraft/world/level/chunk/ChunkAccess;", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$build(ChunkAccess chunk, Blender blender, RandomState random, StructureManager structures, WorldGenRegion region, Set<Holder<Biome>> possible, NoiseSettings noise, CallbackInfoReturnable<ChunkAccess> cir) {
		Aquifer.FluidPicker open = globalFluidPicker.get();
		if (!blender.isEmpty() || !nitrogenium$plain(open)) return;
		Engine e = Engine.of(random, settings.value());
		if (e == null || !e.covers(noise) || !e.fits(chunk)) return;
		NoiseBiomeResolver biomes = ((NoiseBasedChunkGenerator) (Object) this).getBiomeSource().createUncachedResolver(random);
		CarvingMask caves = !nitrogenium$carved() ? null : generateCarvingMask(chunk, blender, random, region, biomes, chunk.getHeightAccessorForGeneration(), random.verticalAnchors());
		if (e.build(chunk, Beardifier.forStructuresInChunk(structures, chunk.getPos()), open, caves)) cir.setReturnValue(chunk);
	}

	@Inject(method = "getBaseColumn", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$column(int x, int z, LevelHeightAccessor level, RandomState random, CallbackInfoReturnable<NoiseColumn> cir) {
		Aquifer.FluidPicker open = globalFluidPicker.get();
		if (!nitrogenium$plain(open)) return;
		Engine e = Engine.of(random, settings.value());
		if (e != null && e.covers(settings.value().noiseSettings().clampToHeightAccessor(level))) cir.setReturnValue(e.column(x, z, open));
	}
}
