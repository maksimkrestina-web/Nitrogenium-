package dev.nitrogenium.logic;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** Whether a kind of block can be anywhere around, by the palettes of the sections. */
public final class Seek {
	private Seek() {
	}

	/** False only when there is certainly none. */
	public static boolean near(Level level, BlockPos p, int around, int up, Block block) {
		int bottom = level.getMinBuildHeight() >> 4, top = bottom + (level.getHeight() >> 4) - 1;
		int s0 = Math.max(p.getY() - up >> 4, bottom), s1 = Math.min(p.getY() + up >> 4, top);
		for (int x = p.getX() - around >> 4; x <= p.getX() + around >> 4; x++) {
			for (int z = p.getZ() - around >> 4; z <= p.getZ() + around >> 4; z++) {
				LevelChunk c = ((Near) level).nitrogenium$near(x, z);
				if (c == null) return true;
				for (int s = s0; s <= s1; s++) {
					LevelChunkSection q = c.getSection(s - bottom);
					if (!q.hasOnlyAir() && q.maybeHas(b -> b.is(block))) return true;
				}
			}
		}
		return false;
	}
}
