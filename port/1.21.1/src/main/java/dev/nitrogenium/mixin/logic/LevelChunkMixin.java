package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Soil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.blending.BlendingData;
import net.minecraft.world.level.levelgen.DebugLevelSource;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Blocks of a chunk without a detour. */
@Mixin(LevelChunk.class)
public abstract class LevelChunkMixin extends ChunkAccess implements Soil.Holder {
	@Unique
	private Soil nitrogenium$soil;
	@Shadow
	@Final
	Level level;

	private LevelChunkMixin(ChunkPos pos, UpgradeData upgrade, LevelHeightAccessor height, Registry<Biome> biomes, long time, LevelChunkSection[] sections, BlendingData blending) {
		super(pos, upgrade, height, biomes, time, sections, blending);
	}

	@Override
	public Soil nitrogenium$soil() {
		Soil s = nitrogenium$soil;
		return s != null ? s : (nitrogenium$soil = new Soil(sections));
	}

	/**
	 * @author Nitrogenium
	 * @reason one of the most called methods of the game
	 */
	@Overwrite
	public BlockState getBlockState(BlockPos pos) {
		int x = pos.getX(), y = pos.getY(), z = pos.getZ();
		if (level.isDebug()) {
			BlockState s = y == 60 ? Blocks.BARRIER.defaultBlockState() : y == 70 ? DebugLevelSource.getBlockStateFor(x, z) : null;
			return s == null ? Blocks.AIR.defaultBlockState() : s;
		}
		int i = getSectionIndex(y);
		LevelChunkSection[] all = sections;
		if (i >= 0 && i < all.length) {
			LevelChunkSection s = all[i];
			if (!s.hasOnlyAir()) return s.getBlockState(x & 15, y & 15, z & 15);
		}
		return Blocks.AIR.defaultBlockState();
	}

	/**
	 * @author Nitrogenium
	 * @reason one of the most called methods of the game
	 */
	@Overwrite
	public FluidState getFluidState(int x, int y, int z) {
		int i = getSectionIndex(y);
		LevelChunkSection[] all = sections;
		if (i >= 0 && i < all.length) {
			LevelChunkSection s = all[i];
			if (!s.hasOnlyAir()) return s.getFluidState(x & 15, y & 15, z & 15);
		}
		return Fluids.EMPTY.defaultFluidState();
	}
}
