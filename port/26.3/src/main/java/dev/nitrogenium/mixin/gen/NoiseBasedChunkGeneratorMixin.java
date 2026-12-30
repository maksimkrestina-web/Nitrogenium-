package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Engine;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import org.apache.commons.lang3.mutable.MutableObject;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** New ground comes from the mod's own generator, block for block the same. Next to chunks of older versions the game does it. */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseBasedChunkGeneratorMixin {
	@Shadow
	@Final
	private Holder<NoiseGeneratorSettings> settings;
	@Shadow
	@Final
	private Supplier<Aquifer.FluidPicker> globalFluidPicker;

	@Shadow
	private BiomeGenerationSettings getBiomeGenerationSettingsForCarver(BiomeResolver biomes, ChunkPos source) {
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

	/** The long caves and canyons that start in this chunk or near it, as the game draws them. */
	@Unique
	private CarvingMask nitrogenium$draw(ChunkAccess chunk, RandomState random, WorldGenRegion region, BiomeResolver climate) {
		WorldgenRandom dice = new WorldgenRandom(new LegacyRandomSource(0L));
		ChunkPos pos = chunk.getPos();
		WorldGenerationContext heights = new WorldGenerationContext((NoiseBasedChunkGenerator) (Object) this, chunk.getHeightAccessorForGeneration());
		CarvingMask mask = new CarvingMask(heights.getMinGenY() + 1, heights.getMinGenY() + heights.getGenDepth() - 1 - 7);
		for (int x = -8; x <= 8; x++) {
			for (int z = -8; z <= 8; z++) {
				ChunkPos source = new ChunkPos(pos.x() + x, pos.z() + z);
				BiomeGenerationSettings s = region == null ? getBiomeGenerationSettingsForCarver(climate, source) : region.getChunk(source.x(), source.z()).carverBiome(() -> getBiomeGenerationSettingsForCarver(climate, source));
				int i = 0;
				for (Holder<WorldCarver> h : s.getCarvers()) {
					WorldCarver c = h.value();
					dice.setLargeFeatureSeed(random.seed() + i++, source.x(), source.z());
					if (c.isStartChunk(dice)) c.carve(heights, dice, pos, source, mask);
				}
			}
		}
		return mask.isEmpty() ? null : mask;
	}

	@Inject(method = "buildTerrain", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$build(ChunkAccess chunk, Blender blender, RandomState random, StructureManager structures, BiomeManager biomes, WorldGenRegion region, Set<Holder<Biome>> possible, CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
		Aquifer.FluidPicker open = globalFluidPicker.get();
		if (!blender.isEmpty() || !nitrogenium$plain(open) || SharedConstants.debugVoidTerrain(chunk.getPos())) return;
		NoiseBasedChunkGenerator self = (NoiseBasedChunkGenerator) (Object) this;
		Engine e = Engine.of(random, settings.value(), self);
		if (e == null || !e.covers(settings.value().noiseSettings().clampToHeightAccessor(chunk.getHeightAccessorForGeneration())) || !e.fits(chunk)) return;
		cir.setReturnValue(CompletableFuture.supplyAsync(() -> {
			BiomeResolver climate = self.getBiomeSource().createUncachedResolver(random);
			CarvingMask caves = nitrogenium$carved() ? nitrogenium$draw(chunk, random, region, climate) : null;
			return e.build(chunk, Beardifier.forStructuresInChunk(structures, chunk.getPos()), open, caves, biomes, biomes.withDifferentSource(climate));
		}, Util.backgroundExecutor().forName("buildTerrain")).thenCompose(done -> done ? CompletableFuture.completedFuture(chunk) : self.buildTerrain(chunk, blender, random, structures, biomes, region, possible)));
	}

	@Inject(method = "iterateNoiseColumn", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$column(LevelHeightAccessor level, RandomState random, int x, int z, MutableObject<NoiseColumn> column, Predicate<BlockState> wanted, CallbackInfoReturnable<OptionalInt> cir) {
		Aquifer.FluidPicker open = globalFluidPicker.get();
		if (!nitrogenium$plain(open)) return;
		Engine e = Engine.of(random, settings.value(), (NoiseBasedChunkGenerator) (Object) this);
		if (e == null || !e.covers(settings.value().noiseSettings().clampToHeightAccessor(level))) return;
		if (column != null) column.setValue(e.column(x, z, open));
		int y = wanted == null ? Integer.MIN_VALUE : e.column(x, z, open, wanted);
		cir.setReturnValue(y == Integer.MIN_VALUE ? OptionalInt.empty() : OptionalInt.of(y));
	}
}
