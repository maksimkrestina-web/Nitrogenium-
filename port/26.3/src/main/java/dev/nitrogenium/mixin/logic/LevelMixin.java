package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Current;
import dev.nitrogenium.logic.Folk;
import dev.nitrogenium.logic.Kin;
import dev.nitrogenium.logic.Near;
import dev.nitrogenium.logic.Resident;
import dev.nitrogenium.logic.Walls;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.util.List;
import java.util.Optional;

/**
 * The height of a world is two numbers that never change; the game looks them up through three objects at every block.
 * Blocks are read without a detour, and what stands under a body is found by {@link Walls}.
 */
@Mixin(Level.class)
public abstract class LevelMixin implements LevelAccessor, Near {
	@Unique
	private int nitrogenium$bottom;
	/** 0: not asked yet */
	@Unique
	private int nitrogenium$height;
	@Unique
	private Walls nitrogenium$walls;
	@Unique
	private Current nitrogenium$current;

	@Shadow
	public abstract DimensionType dimensionType();

	@Shadow
	public abstract LevelChunk getChunk(int x, int z);

	@Unique
	private int nitrogenium$learn() {
		DimensionType d = dimensionType();
		nitrogenium$bottom = d.minY();
		return nitrogenium$height = d.height();
	}

	@Override
	public int getHeight() {
		int h = nitrogenium$height;
		return h != 0 ? h : nitrogenium$learn();
	}

	@Override
	public int getMinY() {
		if (nitrogenium$height == 0) nitrogenium$learn();
		return nitrogenium$bottom;
	}

	@Override
	public int getMaxY() {
		return getMinY() + getHeight() - 1;
	}

	@Override
	public boolean isOutsideBuildHeight(int y) {
		int h = getHeight();
		return y - nitrogenium$bottom < 0 || y - nitrogenium$bottom >= h;
	}

	@Override
	public boolean isOutsideBuildHeight(BlockPos pos) {
		return isOutsideBuildHeight(pos.getY());
	}

	@Override
	public int getSectionIndex(int y) {
		return (y >> 4) - (getMinY() >> 4);
	}

	@Override
	public LevelChunk nitrogenium$near(int x, int z) {
		return null;
	}

	@Override
	public Walls nitrogenium$walls() {
		Walls w = nitrogenium$walls;
		return w != null && w.mine() ? w : (nitrogenium$walls = new Walls((Level) (Object) this));
	}

	@Override
	public Current nitrogenium$current() {
		Current c = nitrogenium$current;
		return (c != null ? c : (nitrogenium$current = new Current((Level) (Object) this))).open();
	}

	/**
	 * @author Nitrogenium
	 * @reason one of the most called methods of the game
	 */
	@Overwrite
	public BlockState getBlockState(BlockPos pos) {
		int x = pos.getX(), z = pos.getZ();
		if (isOutsideBuildHeight(pos.getY()) || !ChunkPos.isValid(x >> 4, z >> 4)) return Blocks.VOID_AIR.defaultBlockState();
		return getChunk(x >> 4, z >> 4).getBlockState(pos);
	}

	/**
	 * @author Nitrogenium
	 * @reason one of the most called methods of the game
	 */
	@Overwrite
	public FluidState getFluidState(BlockPos pos) {
		int x = pos.getX(), z = pos.getZ();
		if (isOutsideBuildHeight(pos.getY()) || !ChunkPos.isValid(x >> 4, z >> 4)) return Fluids.EMPTY.defaultFluidState();
		return getChunk(x >> 4, z >> 4).getFluidState(pos);
	}

	@Override
	public Optional<BlockPos> findSupportingBlock(Entity e, AABB b) {
		Optional<BlockPos> o = nitrogenium$walls().support(e, b, e.mainSupportingBlockPos);
		return o != null ? o : LevelAccessor.super.findSupportingBlock(e, b);
	}

	@Override
	public boolean noBlockCollision(Entity e, AABB b, boolean liquids) {
		int r = liquids ? -1 : nitrogenium$walls().blocked(e, b);
		return r >= 0 ? r == 0 : LevelAccessor.super.noBlockCollision(e, b, liquids);
	}

	/** Boats and shulkers are rare; without one nearby there is nobody to run into. */
	@Override
	public List<VoxelShape> getEntityCollisions(Entity e, AABB b) {
		if ((e == null || (((Resident) e).nitrogenium$kin() & Kin.PICKY) == 0) && !Folk.hard((Level) (Object) this, b.minX - 1.0E-7, b.minY - 1.0E-7, b.minZ - 1.0E-7, b.maxX + 1.0E-7, b.maxY + 1.0E-7, b.maxZ + 1.0E-7)) return List.of();
		return LevelAccessor.super.getEntityCollisions(e, b);
	}
}
