package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Grove;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A block in a chunk that has no light yet: the height maps are found once and only told what is new. */
@Mixin(ProtoChunk.class)
public abstract class ProtoChunkMixin {
	@Shadow
	private volatile ChunkStatus status;
	@Unique
	private Heightmap[] nitrogenium$maps;
	@Unique
	private ChunkStatus nitrogenium$mapsOf;

	@Unique
	private boolean nitrogenium$find(ChunkStatus now) {
		nitrogenium$mapsOf = null;
		if (now.isOrAfter(ChunkStatus.INITIALIZE_LIGHT)) return false;
		ChunkAccess me = (ChunkAccess) (Object) this;
		Set<Heightmap.Types> types = now.heightmapsAfter();
		Heightmap[] m = new Heightmap[types.size()];
		int i = 0;
		for (Heightmap.Types t : types) {
			if (!me.hasPrimedHeightmap(t)) return false;
			m[i++] = me.getOrCreateHeightmapUnprimed(t);
		}
		nitrogenium$maps = m;
		nitrogenium$mapsOf = now;
		return true;
	}

	@Inject(method = "setBlockState", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$put(BlockPos at, BlockState state, boolean moved, CallbackInfoReturnable<BlockState> cir) {
		ChunkStatus now = status;
		if (Grove.off || nitrogenium$mapsOf != now && !nitrogenium$find(now)) return;
		ChunkAccess me = (ChunkAccess) (Object) this;
		LevelChunkSection[] all = me.getSections();
		int y = at.getY(), i = me.getSectionIndex(y);
		if (i < 0 || i >= all.length) return;
		LevelChunkSection s = all[i];
		if (state.is(Blocks.AIR) && s.hasOnlyAir()) {
			cir.setReturnValue(state);
			return;
		}
		int x = at.getX() & 15, z = at.getZ() & 15;
		BlockState old = s.setBlockState(x, y & 15, z, state);
		if (old != state) for (Heightmap m : nitrogenium$maps) if (y > m.getFirstAvailable(x, z) - 2) m.update(x, y, z, state);
		cir.setReturnValue(old);
	}
}
