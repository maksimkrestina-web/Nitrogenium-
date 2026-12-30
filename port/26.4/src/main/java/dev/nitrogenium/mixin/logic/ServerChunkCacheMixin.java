package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Loaded;
import dev.nitrogenium.logic.Roll;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Arrays;

/**
 * The game remembers the last four chunks it was asked for and searches again for the fifth. Here a square of 32×32
 * chunks is remembered, each in its own place, and forgotten at the same moments as the game's four.
 */
@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCacheMixin implements Loaded {
	@Unique
	private final LevelChunk[] nitrogenium$near = new LevelChunk[1024];
	@Unique
	private boolean nitrogenium$any;
	@Shadow
	@Final
	private Thread mainThread;
	@Shadow
	@Final
	public ChunkMap chunkMap;

	@Override
	public LevelChunk nitrogenium$loaded(int x, int z) {
		LevelChunk c = nitrogenium$near[x & 31 | (z & 31) << 5];
		if (c == null || Thread.currentThread() != mainThread) return null;
		ChunkPos p = c.getPos();
		return p.x() == x && p.z() == z ? c : null;
	}

	@Inject(method = "clearCache", at = @At("HEAD"))
	private void nitrogenium$forget(CallbackInfo ci) {
		if (!nitrogenium$any) return;
		nitrogenium$any = false;
		Arrays.fill(nitrogenium$near, null);
	}

	@Inject(method = "storeInCache", at = @At("HEAD"))
	private void nitrogenium$remember(long at, ChunkAccess chunk, ChunkStatus status, CallbackInfo ci) {
		if (status == ChunkStatus.FULL && chunk instanceof LevelChunk c) {
			ChunkPos p = c.getPos();
			nitrogenium$near[p.x() & 31 | (p.z() & 31) << 5] = c;
			nitrogenium$any = true;
		}
	}

	@Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$known(int x, int z, ChunkStatus status, boolean load, CallbackInfoReturnable<ChunkAccess> cir) {
		// biomes of a finished chunk are asked for by that name
		if (status != ChunkStatus.FULL && status != ChunkStatus.BIOMES) return;
		LevelChunk c = nitrogenium$loaded(x, z);
		if (c != null) cir.setReturnValue(c);
	}

	@Inject(method = "getChunkNow", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$now(int x, int z, CallbackInfoReturnable<LevelChunk> cir) {
		LevelChunk c = nitrogenium$loaded(x, z);
		if (c != null) cir.setReturnValue(c);
	}

	@Inject(method = "runDistanceManagerUpdates", at = @At("RETURN"))
	private void nitrogenium$moved(CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ()) ((Roll) chunkMap).nitrogenium$stale();
	}
}
