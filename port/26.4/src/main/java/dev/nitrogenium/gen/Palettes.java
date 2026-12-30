package dev.nitrogenium.gen;

import net.minecraft.util.SimpleBitStorage;
import net.minecraft.util.ZeroBitStorage;
import net.minecraft.world.level.chunk.Configuration;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;

import java.util.List;

/** The part of writing sections that every version of the game does in its own way. */
final class Palettes {
	private Palettes() {
	}

	/** Gives a section a new palette and room for its entries, everything at the first one. The storage is returned; null if all is one. */
	static <T> long[] renew(PalettedContainer<T> c, List<T> palette) {
		Strategy<T> s = c.strategy;
		Configuration k = s.getConfigurationForPaletteSize(palette.size());
		if (k.bitsInMemory() == 0) {
			c.data = new PalettedContainer.Data<>(k, new ZeroBitStorage(s.entryCount()), k.createPalette(s, palette));
			return null;
		}
		SimpleBitStorage storage = new SimpleBitStorage(k.bitsInMemory(), s.entryCount());
		c.data = new PalettedContainer.Data<>(k, storage, k.createPalette(s, palette));
		return storage.getRaw();
	}
}
