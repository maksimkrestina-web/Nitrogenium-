package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Loaded;
import dev.nitrogenium.logic.Near;
import dev.nitrogenium.logic.Ticking;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Loaded chunks come from a table, and random ticks look at one bit before they look at a block. */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin extends Level implements Near {
	@Unique
	private static final LevelChunkSection[] nitrogenium$done = {};
	@Shadow
	@Final
	private ServerChunkCache chunkSource;

	private ServerLevelMixin() {
		super(null, null, null, null, false, false, 0L, 0);
	}

	@Override
	public LevelChunk getChunk(int x, int z) {
		LevelChunk c = nitrogenium$near(x, z);
		return c != null ? c : super.getChunk(x, z);
	}

	@Override
	public LevelChunk nitrogenium$near(int x, int z) {
		LevelChunk c = ((Loaded) chunkSource).nitrogenium$loaded(x, z);
		return c != null ? c : chunkSource.getChunkNow(x, z);
	}

	/** The same random places in the same order; the game's own loop finds nothing left to do. */
	@WrapOperation(method = "tickChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunk;getSections()[Lnet/minecraft/world/level/chunk/LevelChunkSection;"))
	private LevelChunkSection[] nitrogenium$randomTicks(LevelChunk chunk, Operation<LevelChunkSection[]> original, LevelChunk same, int speed) {
		LevelChunkSection[] all = original.call(chunk);
		int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
		for (int m = 0; m < all.length; m++) {
			LevelChunkSection s = all[m];
			if (!s.isRandomlyTicking()) continue;
			int y0 = chunk.getSectionYFromSectionIndex(m) << 4;
			for (int n = 0; n < speed; n++) {
				randValue = randValue * 3 + 1013904223;
				int r = randValue >> 2, x = r & 15, y = r >> 16 & 15, z = r >> 8 & 15, i = y << 8 | z << 4 | x;
				long[] ticks = ((Ticking) s).nitrogenium$ticks();
				if (ticks != null && (ticks[i >> 6] >>> i & 1L) == 0L) continue;
				BlockState state = s.getBlockState(x, y, z);
				if (state.isRandomlyTicking()) state.randomTick((ServerLevel) (Object) this, new BlockPos(x0 + x, y0 + y, z0 + z), random);
				FluidState fluid = state.getFluidState();
				if (fluid.isRandomlyTicking()) fluid.randomTick((ServerLevel) (Object) this, new BlockPos(x0 + x, y0 + y, z0 + z), random);
			}
		}
		return nitrogenium$done;
	}

	@Override
	public boolean hasNeighborSignal(BlockPos pos) {
		return getServer().isSameThread() ? nitrogenium$current().any(pos) : super.hasNeighborSignal(pos);
	}

	@Override
	public int getBestNeighborSignal(BlockPos pos) {
		return getServer().isSameThread() ? nitrogenium$current().best(pos, true) : super.getBestNeighborSignal(pos);
	}
}
