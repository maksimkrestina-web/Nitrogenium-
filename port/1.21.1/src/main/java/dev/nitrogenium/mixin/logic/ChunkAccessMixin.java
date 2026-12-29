package dev.nitrogenium.mixin.logic;

import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** The height of a chunk as two numbers. */
@Mixin(ChunkAccess.class)
public abstract class ChunkAccessMixin implements LevelHeightAccessor {
	@Shadow
	@Final
	protected LevelHeightAccessor levelHeightAccessor;
	@Unique
	private int nitrogenium$bottom;
	/** 0: not asked yet */
	@Unique
	private int nitrogenium$height;

	@Unique
	private int nitrogenium$learn() {
		nitrogenium$bottom = levelHeightAccessor.getMinBuildHeight();
		return nitrogenium$height = levelHeightAccessor.getHeight();
	}

	/**
	 * @author Nitrogenium
	 * @reason asked for every block
	 */
	@Overwrite
	public int getMinBuildHeight() {
		if (nitrogenium$height == 0) nitrogenium$learn();
		return nitrogenium$bottom;
	}

	/**
	 * @author Nitrogenium
	 * @reason asked for every block
	 */
	@Overwrite
	public int getHeight() {
		int h = nitrogenium$height;
		return h != 0 ? h : nitrogenium$learn();
	}

	@Override
	public boolean isOutsideBuildHeight(int y) {
		int h = getHeight();
		return y - nitrogenium$bottom < 0 || y - nitrogenium$bottom >= h;
	}

	@Override
	public int getSectionIndex(int y) {
		return (y >> 4) - (getMinBuildHeight() >> 4);
	}
}
