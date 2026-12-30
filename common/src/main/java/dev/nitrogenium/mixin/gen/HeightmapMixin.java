package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Crest;
import dev.nitrogenium.gen.Peaks;
import java.util.Set;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Remembers the highest column until the map changes: ores high in the air are dismissed with one look. */
@Mixin(Heightmap.class)
public abstract class HeightmapMixin implements Peaks {
	@Unique
	private int nitrogenium$peak;
	@Unique
	private boolean nitrogenium$known;

	@Shadow
	public abstract int getFirstAvailable(int x, int z);

	@Override
	public int nitrogenium$peak() {
		if (nitrogenium$known) return nitrogenium$peak;
		int p = Integer.MIN_VALUE;
		nitrogenium$known = true;
		for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) p = Math.max(p, getFirstAvailable(x, z));
		return nitrogenium$peak = p;
	}

	@Inject(method = "setHeight", at = @At("HEAD"))
	private void nitrogenium$set(int x, int z, int y, CallbackInfo ci) {
		nitrogenium$known = false;
	}

	@Inject(method = "setRawData", at = @At("HEAD"))
	private void nitrogenium$raw(ChunkAccess chunk, Heightmap.Types type, long[] data, CallbackInfo ci) {
		nitrogenium$known = false;
	}

	@Shadow
	private void setHeight(int x, int z, int y) {
	}

	@Override
	public void nitrogenium$set(int x, int z, int y) {
		setHeight(x, z, y);
	}

	/** The game asks the chunk for every block from the top down and four rules about each of them. */
	@Inject(method = "primeHeightmaps", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$prime(ChunkAccess chunk, Set<Heightmap.Types> types, CallbackInfo ci) {
		if (Crest.off || chunk.getClass() != ProtoChunk.class) return;
		Crest.prime(chunk, types);
		ci.cancel();
	}
}
