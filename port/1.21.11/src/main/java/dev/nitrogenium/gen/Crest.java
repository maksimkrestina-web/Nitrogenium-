package dev.nitrogenium.gen;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.Set;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The height maps of a chunk that has none yet: from the sections, and every kind of block is judged once.
 *
 * <p>The game crosses maps off a list, column by column. Below a column without ground some stay on the list, and then
 * the next one may be judged a block or more too low; in the End that shows. The same happens here.
 */
public final class Crest {
	/** For tests: the game's own way. */
	public static boolean off;

	private static final int THERE = 1 << 30;

	/** Lists of the library the game comes with go back as far as they are told; those of 1.21.1 always to the start. */
	private static final boolean STEPS = steps();

	private Crest() {
	}

	private static boolean steps() {
		var i = new ObjectArrayList<>(new Integer[] {0, 1, 2, 3, 4, 5, 6, 7}).iterator();
		while (i.hasNext()) i.next();
		i.back(4);
		return i.nextIndex() == 4;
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
		int[] list = new int[n * 2];
		int size = 0, pos = 0;
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				boolean fresh = size == 0;
				int open = whole;
				if (!fresh) {
					if (list.length < size + n) list = java.util.Arrays.copyOf(list, (size + n) * 2);
					for (int t = 0; t < n; t++) list[size++] = t;
				}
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
						if (fresh) {
							int hit = c & open;
							if (hit == 0) continue;
							for (int t = 0; t < n; t++) if ((hit >> t & 1) != 0) map[t].nitrogenium$set(x, z, height);
							if ((open &= ~hit) == 0) break column;
						} else {
							while (pos < size) {
								int t = list[pos];
								if ((c >> t & 1) != 0) {
									map[t].nitrogenium$set(x, z, height);
									System.arraycopy(list, pos + 1, list, pos, --size - pos);
								} else {
									pos++;
								}
							}
							if (size == 0) break column;
							pos = STEPS ? Math.max(0, pos - n) : 0;
						}
					}
				}
				if (fresh) for (int t = 0; t < n; t++) if ((open >> t & 1) != 0) list[size++] = t;
			}
		}
	}
}
