package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Engine;
import dev.nitrogenium.gen.Ground;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.BlockColumn;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

/** The cover of the rock from the mod's generator, with the game's own rules, pillars and icebergs. */
@Mixin(SurfaceSystem.class)
public abstract class SurfaceSystemMixin implements Ground.Shapes {
	@Shadow
	@Final
	private BlockState defaultBlock;

	@Shadow
	protected abstract void erodedBadlandsExtension(BlockColumn c, int x, int z, int height, LevelHeightAccessor level);

	@Shadow
	protected abstract void frozenOceanExtension(int least, Biome biome, BlockColumn c, BlockPos.MutableBlockPos pos, int x, int z, int height);

	@Override
	public void nitrogenium$pillars(BlockColumn c, int x, int z, int height, ChunkAccess chunk) {
		erodedBadlandsExtension(c, x, z, height, chunk);
	}

	@Override
	public void nitrogenium$icebergs(int least, Biome biome, BlockColumn c, BlockPos.MutableBlockPos pos, int x, int z, int height) {
		frozenOceanExtension(least, biome, c, pos, x, z, height);
	}

	@Override
	public BlockState nitrogenium$rock() {
		return defaultBlock;
	}

	@Inject(method = "buildSurface", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$cover(RandomState random, BiomeManager biomes, boolean legacy, WorldGenerationContext heights, ChunkAccess chunk, NoiseChunk noise, SurfaceRules.RuleSource rules, Set<Holder<Biome>> possible, CallbackInfo ci) {
		Engine e = Engine.made(random);
		if (e != null && e.cover((SurfaceSystem) (Object) this, biomes, legacy, heights, chunk, noise, rules)) ci.cancel();
	}
}
