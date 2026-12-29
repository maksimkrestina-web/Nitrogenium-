package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Loaded;
import dev.nitrogenium.logic.Kept;
import dev.nitrogenium.logic.Near;
import dev.nitrogenium.logic.Roll;
import dev.nitrogenium.logic.Soil;
import dev.nitrogenium.logic.Ticking;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Loaded chunks come from a table, and random ticks look at one bit before they look at a block, see {@link Soil}. */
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
		if (all.length > 64) return all;
		Soil soil = ((Soil.Holder) chunk).nitrogenium$soil();
		if ((getGameTime() + chunk.getPos().x & 31) == 0) soil.check();
		int at = randValue;
		for (int m = soil.next(0); m < 64; m = soil.next(m + 1)) {
			for (int n = 0; n < speed; n++) {
				at = at * 3 + 1013904223;
				int r = at >> 2, x = r & 15, y = r >> 16 & 15, z = r >> 8 & 15;
				if ((soil.cubes(m) >>> Soil.cube(x, y, z) & 1L) == 0L) continue;
				randValue = at;
				nitrogenium$randomTick(chunk, all[m], m, x, y, z);
				at = randValue;
			}
		}
		randValue = at;
		return nitrogenium$done;
	}

	@Override
	public boolean hasNeighborSignal(BlockPos pos) {
		return getServer().isSameThread() ? nitrogenium$current().any(pos) : super.hasNeighborSignal(pos);
	}

	@Override
	public int getBestNeighborSignal(BlockPos pos) {
		return getServer().isSameThread() ? nitrogenium$current().best(pos) : super.getBestNeighborSignal(pos);
	}

	@Unique
	private void nitrogenium$randomTick(LevelChunk chunk, LevelChunkSection s, int m, int x, int y, int z) {
		int i = y << 8 | z << 4 | x;
		long[] ticks = ((Ticking) s).nitrogenium$ticks();
		if (ticks != null && (ticks[i >> 6] >>> i & 1L) == 0L) return;
		BlockState state = s.getBlockState(x, y, z);
		boolean block = state.isRandomlyTicking();
		FluidState fluid = state.getFluidState();
		boolean liquid = fluid.isRandomlyTicking();
		if (!block && !liquid) return;
		BlockPos p = new BlockPos(chunk.getPos().getMinBlockX() + x, (chunk.getSectionYFromSectionIndex(m) << 4) + y, chunk.getPos().getMinBlockZ() + z);
		if (block) state.randomTick((ServerLevel) (Object) this, p, random);
		if (liquid) fluid.randomTick((ServerLevel) (Object) this, p, random);
	}

	/** Block entities of one chunk come one after another. */
	@Unique
	private long nitrogenium$chunk;
	@Unique
	private int nitrogenium$chunkThen = -1;
	@Unique
	private boolean nitrogenium$chunkTicks;

	@WrapMethod(method = "shouldTickBlocksAt(J)Z")
	private boolean nitrogenium$ticks(long chunk, Operation<Boolean> original) {
		int now = ((Roll) chunkSource.chunkMap).nitrogenium$changes();
		if (chunk == nitrogenium$chunk && now == nitrogenium$chunkThen) return nitrogenium$chunkTicks;
		boolean r = original.call(chunk);
		nitrogenium$chunk = chunk;
		nitrogenium$chunkThen = now;
		return nitrogenium$chunkTicks = r;
	}

	@Unique
	private DimensionDataStorage nitrogenium$borderIn;
	@Unique
	private WorldBorder nitrogenium$border;
	@Unique
	private int nitrogenium$borderThen;

	/** The border is asked for at every move; the game searches the saved data of the world for it. */
	@WrapMethod(method = "getWorldBorder")
	private WorldBorder nitrogenium$border(Operation<WorldBorder> original) {
		DimensionDataStorage s = getDataStorage();
		if (nitrogenium$border != null && s == nitrogenium$borderIn && nitrogenium$borderThen == Kept.changes) return nitrogenium$border;
		WorldBorder b = original.call();
		nitrogenium$borderIn = s;
		nitrogenium$borderThen = Kept.changes;
		return nitrogenium$border = b;
	}

	@Shadow
	public abstract DimensionDataStorage getDataStorage();
}
