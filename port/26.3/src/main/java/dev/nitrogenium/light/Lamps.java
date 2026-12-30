package dev.nitrogenium.light;

import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.HashMapPalette;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.LinearPalette;
import net.minecraft.world.level.chunk.Palette;

/** Lava, torches and everything else that shines in a chunk, from the numbers the blocks are kept as. */
public final class Lamps {
	private Lamps() {
	}

	public static void find(ChunkAccess chunk, BiConsumer<BlockPos, BlockState> to) {
		LevelChunkSection[] all = chunk.getSections();
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
		for (int n = 0; n < all.length; n++) {
			LevelChunkSection s = all[n];
			if (!s.maybeHas(b -> b.getLightEmission() != 0)) continue;
			int y0 = chunk.getSectionYFromSectionIndex(n) << 4;
			var d = s.getStates().data;
			Palette<BlockState> p = d.palette();
			if ((p instanceof LinearPalette || p instanceof HashMapPalette) && d.storage() instanceof SimpleBitStorage b && b.getBits() <= 8) {
				int bits = b.getBits(), each = 64 / bits, mask = (1 << bits) - 1, size = p.getSize(), i = 0;
				BlockState[] lit = new BlockState[mask + 1];
				for (int k = 0; k < size; k++) {
					BlockState v = p.valueFor(k);
					if (v.getLightEmission() != 0) lit[k] = v;
				}
				for (long v : b.getRaw()) {
					for (int k = 0; k < each && i < 4096; k++, i++, v >>>= bits) {
						BlockState l = lit[(int) v & mask];
						if (l != null) to.accept(at.set(x0 + (i & 15), y0 + (i >> 8), z0 + (i >> 4 & 15)), l);
					}
				}
			} else {
				for (int i = 0; i < 4096; i++) {
					BlockState l = s.getBlockState(i & 15, i >> 8, i >> 4 & 15);
					if (l.getLightEmission() != 0) to.accept(at.set(x0 + (i & 15), y0 + (i >> 8), z0 + (i >> 4 & 15)), l);
				}
			}
		}
	}
}
