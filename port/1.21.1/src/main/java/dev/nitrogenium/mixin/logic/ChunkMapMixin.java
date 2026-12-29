package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Roll;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Counts the changes among ticking chunks, see {@link Roll}. */
@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin implements Roll {
	@Unique
	private int nitrogenium$changes;

	@Override
	public void nitrogenium$stale() {
		nitrogenium$changes++;
	}

	@Override
	public int nitrogenium$changes() {
		return nitrogenium$changes;
	}
}
