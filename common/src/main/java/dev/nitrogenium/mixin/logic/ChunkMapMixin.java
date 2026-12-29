package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Roll;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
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

	@Override
	public void nitrogenium$stale() {
		nitrogenium$ticking = null;
	}

	@Inject(method = "forEachBlockTickingChunk", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$listed(Consumer<LevelChunk> to, CallbackInfo ci) {
		ci.cancel();
		LevelChunk[] all = nitrogenium$ticking;
		if (all == null) {
			List<LevelChunk> list = new ArrayList<>();
			boolean[] missing = {false};
			distanceManager.forEachEntityTickingChunk(l -> {
				ChunkHolder h = visibleChunkMap.get(l);
				LevelChunk c = h == null ? null : h.getTickingChunk();
				if (c == null) missing[0] = true;
				else list.add(c);
			});
			all = list.toArray(new LevelChunk[0]);
			// those that are still being made ready would be left out for good
			if (!missing[0]) nitrogenium$ticking = all;
		}
		for (LevelChunk c : all) to.accept(c);
	}
}
