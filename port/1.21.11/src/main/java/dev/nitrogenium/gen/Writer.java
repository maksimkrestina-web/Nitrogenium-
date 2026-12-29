package dev.nitrogenium.gen;

import net.minecraft.util.BitStorage;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;

/** Puts whole sections into a chunk at once instead of a block at a time. */
final class Writer {
	private Writer() {
	}

	/** kinds: the blocks of the chunk from the lowest layer up, z before x; kind 0 is air and stands for "nothing there". */
	static void write(ChunkAccess chunk, Engine e, byte[] kinds, BlockState[] states, int count) {
		int[] n = new int[count];
		int top = -1;
		for (int s = 0; s < e.height >> 4; s++) {
			java.util.Arrays.fill(n, 0);
			int from = s << 12;
			for (int i = from; i < from + 4096; i++) n[kinds[i]]++;
			if (n[0] == 4096) continue;
			top = s;
			section(chunk.getSection(chunk.getSectionIndex(e.minY + (s << 4))), kinds, from, states, n, count);
		}
		heights(chunk, e, kinds, states, count, top);
	}

	/** n: how often each kind is in the section. */
	static void section(LevelChunkSection section, byte[] kinds, int from, BlockState[] states, int[] n, int count) {
		PalettedContainer<BlockState> all = section.getStates();
		int blocks = 0, ticking = 0, fluids = 0;
		for (int k = 0; k < count; k++) {
			if (n[k] == 0) continue;
			BlockState s = states[k];
			all.getAndSetUnchecked(0, 0, 0, s); // makes room for it in the palette
			if (!s.isAir()) {
				blocks += n[k];
				if (s.isRandomlyTicking()) ticking += n[k];
			}
			if (!s.getFluidState().isEmpty()) fluids += n[k];
		}
		Palette<BlockState> palette = all.data.palette();
		long[] id = new long[count];
		for (int k = 0; k < count; k++) {
			if (n[k] == 0) continue;
			int i = 0;
			while (palette.valueFor(i) != states[k]) i++;
			id[k] = i;
		}
		BitStorage storage = all.data.storage();
		long[] raw = storage.getRaw();
		int bits = storage.getBits(), each = 64 / bits, at = from, end = from + 4096;
		for (int i = 0; i < raw.length; i++) {
			long v = 0;
			for (int b = 0; b < each * bits && at < end; b += bits) v |= id[kinds[at++]] << b;
			raw[i] = v;
		}
		section.nonEmptyBlockCount = (short) blocks;
		section.tickingBlockCount = (short) ticking;
		section.tickingFluidCount = (short) fluids;
	}

	private static void heights(ChunkAccess chunk, Engine e, byte[] kinds, BlockState[] states, int count, int top) {
		Heightmap floor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG), surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
		boolean[] hard = new boolean[count], any = new boolean[count];
		for (int i = 1; i < count; i++) {
			hard[i] = Heightmap.Types.OCEAN_FLOOR_WG.isOpaque().test(states[i]);
			any[i] = Heightmap.Types.WORLD_SURFACE_WG.isOpaque().test(states[i]);
		}
		for (int c = 0; c < 256; c++) {
			boolean f = false, s = false;
			for (int y = (top + 1 << 4) - 1; y >= 0 && !(f && s); y--) {
				int k = kinds[y << 8 | c];
				if (k == 0) continue;
				if (!s && any[k]) {
					surface.update(c & 15, e.minY + y, c >> 4, states[k]);
					s = true;
				}
				if (!f && hard[k]) {
					floor.update(c & 15, e.minY + y, c >> 4, states[k]);
					f = true;
				}
			}
		}
	}
}
