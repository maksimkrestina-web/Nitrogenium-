package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Roll;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The ticking chunks are listed once and used until chunks come or go; the game searches a map for each every tick. */
@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin implements Roll {
	@Shadow
	private volatile Long2ObjectLinkedOpenHashMap<ChunkHolder> visibleChunkMap;
	@Shadow
	@Final
	private ChunkMap.DistanceManager distanceManager;
	@Unique
	private LevelChunk[] nitrogenium$ticking;
	/** Those near enough to a player for monsters to appear. */
	@Unique
	private LevelChunk[] nitrogenium$spawning;
	@Unique
	private int nitrogenium$steps;
	@Unique
	private int nitrogenium$changes;

	@Shadow
	protected abstract boolean anyPlayerCloseEnoughForSpawningInternal(ChunkPos pos);

	@Override
	public void nitrogenium$stale() {
		nitrogenium$ticking = null;
		nitrogenium$spawning = null;
		nitrogenium$changes++;
	}

	@Override
	public int nitrogenium$changes() {
		return nitrogenium$changes;
	}

	/** Adds a ticking chunk to a list; false when it is still being made ready and will tick without further notice. */
	@Unique
	private boolean nitrogenium$add(long at, List<LevelChunk> list) {
		ChunkHolder h = visibleChunkMap.get(at);
		if (h == null) return true;
		LevelChunk c = h.getTickingChunk();
		if (c == null) return !ChunkLevel.isBlockTicking(h.getTicketLevel());
		list.add(c);
		return true;
	}

	@Inject(method = "forEachBlockTickingChunk", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$listed(Consumer<LevelChunk> to, CallbackInfo ci) {
		ci.cancel();
		LevelChunk[] all = nitrogenium$ticking;
		if (all == null) {
			List<LevelChunk> list = new ArrayList<>();
			boolean[] whole = {true};
			distanceManager.forEachEntityTickingChunk(l -> whole[0] &= nitrogenium$add(l, list));
			all = list.toArray(new LevelChunk[0]);
			if (whole[0]) nitrogenium$ticking = all;
		}
		for (LevelChunk c : all) to.accept(c);
	}

	@Inject(method = "collectSpawningChunks", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$near(List<LevelChunk> to, CallbackInfo ci) {
		ci.cancel();
		LevelChunk[] all = nitrogenium$spawning;
		int steps = ((Players) distanceManager).nitrogenium$steps();
		if (all == null || nitrogenium$steps != steps) {
			nitrogenium$steps = steps;
			nitrogenium$spawning = null;
			List<LevelChunk> list = new ArrayList<>();
			boolean whole = true;
			for (LongIterator i = distanceManager.getSpawnCandidateChunks(); i.hasNext(); ) whole &= nitrogenium$add(i.nextLong(), list);
			all = list.toArray(new LevelChunk[0]);
			if (whole) nitrogenium$spawning = all;
		}
		for (LevelChunk c : all) if (anyPlayerCloseEnoughForSpawningInternal(c.getPos())) to.add(c);
	}
}
