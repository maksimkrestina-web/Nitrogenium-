package dev.nitrogenium.gen;

import net.minecraft.util.Mth;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.util.ZeroBitStorage;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;

import java.util.List;

/** The part of writing sections that every version of the game does in its own way. */
final class Palettes {
	private Palettes() {
	}

	/** Gives a section a new palette and room for its blocks, everything at the first entry. The storage is returned; null if all is one block. */
	static long[] renew(PalettedContainer<BlockState> c, List<BlockState> palette) {
		PalettedContainer.Configuration<BlockState> k = c.strategy.getConfiguration(c.registry, Mth.ceillog2(palette.size()));
		if (k.bits() == 0) {
			c.data = new PalettedContainer.Data<>(k, new ZeroBitStorage(4096), k.factory().create(0, c.registry, c, palette));
			return null;
		}
		SimpleBitStorage storage = new SimpleBitStorage(k.bits(), 4096);
		c.data = new PalettedContainer.Data<>(k, storage, k.factory().create(k.bits(), c.registry, c, palette));
		return storage.getRaw();
	}
}
