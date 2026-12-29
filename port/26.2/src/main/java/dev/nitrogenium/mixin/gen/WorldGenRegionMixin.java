package dev.nitrogenium.mixin.gen;

import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * Trees and ores read the chunks around the one being made block by block; each block cost a walk through the state
 * of the neighbour's making. The neighbours cannot change under the region, so each is asked for once.
 */
@Mixin(WorldGenRegion.class)
public abstract class WorldGenRegionMixin {
	@Unique
	private final ChunkAccess[] nitrogenium$near = new ChunkAccess[25];
	@Shadow
	@Final
	private ChunkAccess center;

	@Shadow
	public abstract ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean load);

	/**
	 * @author Nitrogenium
	 * @reason asked for every block that is made or read
	 */
	@Overwrite
	public ChunkAccess getChunk(int x, int z) {
		ChunkPos c = center.getPos();
		int i = x - c.x() + 2, j = z - c.z() + 2;
		if (i < 0 || j < 0 || i > 4 || j > 4) return getChunk(x, z, ChunkStatus.EMPTY, true);
		ChunkAccess a = nitrogenium$near[i * 5 + j];
		return a != null ? a : (nitrogenium$near[i * 5 + j] = getChunk(x, z, ChunkStatus.EMPTY, true));
	}
}
