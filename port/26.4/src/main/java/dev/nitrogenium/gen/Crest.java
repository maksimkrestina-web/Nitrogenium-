package dev.nitrogenium.gen;

import java.util.Set;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The height maps of a chunk that has none yet: from the sections, and every kind of block is judged once.
 */
public final class Crest {
	/** For tests: the game's own way. */
	public static boolean off;

	private static final int THERE = 1 << 30;

	private Crest() {
	}

	public static void prime(ChunkAccess chunk, Set<Heightmap.Types> types) {
		int n = types.size(), i = 0;
		Heightmap.Types[] rule = types.toArray(new Heightmap.Types[0]);
		Peaks[] map = new Peaks[n];
		for (Heightmap.Types t : rule) map[i++] = (Peaks) chunk.getOrCreateHeightmapUnprimed(t);
		LevelChunkSection[] all = chunk.getSections();
		int top = all.length - 1, whole = (1 << n) - 1;
		while (top >= 0 && all[top].hasOnlyAir()) top--;
		// what the last few kinds of blocks count for
		BlockState[] kinds = new BlockState[16];
		int[] counts = new int[16];
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				int open = whole;
				column:
				for (int s = top; s >= 0; s--) {
					LevelChunkSection q = all[s];
					if (q.hasOnlyAir()) continue;
					for (int y = 15; y >= 0; y--) {
						BlockState b = q.getBlockState(x, y, z);
						int k = System.identityHashCode(b) & 15;
						if (kinds[k] != b) {
							int c = b.is(Blocks.AIR) ? 0 : THERE;
							if (c != 0) for (int t = 0; t < n; t++) if (rule[t].isOpaque().test(b)) c |= 1 << t;
							kinds[k] = b;
							counts[k] = c;
						}
						int c = counts[k];
						if (c == 0) continue;
						int height = (chunk.getSectionYFromSectionIndex(s) << 4) + y + 1;
						int hit = c & open;
						if (hit == 0) continue;
						for (int t = 0; t < n; t++) if ((hit >> t & 1) != 0) map[t].nitrogenium$set(x, z, height);
						if ((open &= ~hit) == 0) break column;
					}
				}
			}
		}
	}
}
