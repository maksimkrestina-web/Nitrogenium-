package dev.nitrogenium.gen;

import net.minecraft.util.SimpleBitStorage;
import net.minecraft.util.ZeroBitStorage;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.Configuration;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;

import java.util.List;

/** The part of writing sections that every version of the game does in its own way. */
final class Palettes {
	private Palettes() {
	}

	/** Gives a section a new palette and room for its blocks, everything at the first entry. The storage is returned; null if all is one block. */
	static long[] renew(PalettedContainer<BlockState> c, List<BlockState> palette) {
		Strategy<BlockState> s = c.strategy;
		Configuration k = s.getConfigurationForPaletteSize(palette.size());
		if (k.bitsInMemory() == 0) {
			c.data = new PalettedContainer.Data<>(k, new ZeroBitStorage(4096), k.createPalette(s, palette));
			return null;
		}
		SimpleBitStorage storage = new SimpleBitStorage(k.bitsInMemory(), 4096);
		c.data = new PalettedContainer.Data<>(k, storage, k.createPalette(s, palette));
		return storage.getRaw();
	}
}
