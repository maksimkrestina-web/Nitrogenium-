package dev.nitrogenium.gen;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;

import java.util.ArrayList;
import java.util.List;

/** Puts whole sections into a chunk at once instead of a block at a time. */
final class Writer {
	private final int[] tally = new int[256];
	private final long[] id = new long[256];
	private final byte[] layer = new byte[4096];

	/** kinds: columns of a whole chunk, x before z; from: the lowest height of the section in them. False if there is nothing but air. */
	boolean section(LevelChunkSection section, byte[] kinds, int height, int from, Kinds all) {
		byte[] o = layer;
		for (int c = 0; c < 256; c++) {
			// x is the high half of a column's number and the low half of a block's
			int i = c * height + from, at = c >> 4 | (c & 15) << 4;
			for (int y = 0; y < 16; y++) o[y << 8 | at] = kinds[i + y];
		}
		int[] n = tally;
		int count = all.count();
		java.util.Arrays.fill(n, 0, count, 0);
		for (int i = 0; i < 4096; i++) n[o[i] & 255]++;
		if (n[0] == 4096) return false;
		int blocks = 0, ticking = 0, fluids = 0, flowing = 0;
		List<BlockState> palette = new ArrayList<>(8);
		for (int k = 0; k < count; k++) {
			if (n[k] == 0) continue;
			BlockState s = all.state[k];
			id[k] = palette.size();
			palette.add(s);
			if (!all.air[k]) {
				blocks += n[k];
				if (s.isRandomlyTicking()) ticking += n[k];
				if (all.fluid[k]) {
					fluids += n[k];
					if (s.getFluidState().isRandomlyTicking()) flowing += n[k];
				}
			}
		}
		PalettedContainer<BlockState> states = section.getStates();
		long[] raw = Palettes.renew(states, palette);
		if (raw != null) {
			int bits = states.data.storage().getBits(), each = 64 / bits, at = 0;
			for (int i = 0; i < raw.length; i++) {
				long v = 0;
				for (int b = 0; b < each * bits && at < 4096; b += bits) v |= id[o[at++] & 255] << b;
				raw[i] = v;
			}
		}
		section.nonEmptyBlockCount = (short) blocks;
		section.tickingBlockCount = (short) ticking;
		section.fluidCount = (short) fluids;
		section.tickingFluidCount = (short) flowing;
		return true;
	}
}
