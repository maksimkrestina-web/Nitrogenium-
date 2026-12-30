package dev.nitrogenium.render;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.Arrays;

/**
 * How bright it is at a place, remembered for a tick of the game. Ten thousand sparks ask for their light in every frame,
 * and most of them hang in the same few blocks as in the frame before. Render thread only.
 */
public final class LightMemo {
	private static final int PLACES = 1 << 13;
	private static final long[] KEY = new long[PLACES];
	private static final int[] VALUE = new int[PLACES], WHEN = new int[PLACES];
	private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();
	private static Object world;
	private static int now = 1;

	private LightMemo() {
	}

	/** The world has moved on: everything is asked anew. */
	public static void tick() {
		if (++now == 0) {
			Arrays.fill(WHEN, 0);
			now = 1;
		}
	}

	/** The world is gone. */
	public static void leave() {
		world = null;
	}

	/** Changes with every tick; what was asked at the same number still holds. Never 0. */
	public static int now() {
		return now;
	}

	/** Block light and sky light as the game packs them; nothing where there is no chunk. */
	public static int at(Level level, int x, int y, int z) {
		if (world != level) {
			world = level;
			tick();
		}
		long key = BlockPos.asLong(x, y, z);
		long h = key * 0x9E3779B97F4A7C15L;
		int i = (int) (h >>> 51);
		if (KEY[i] == key && WHEN[i] == now) return VALUE[i];
		POS.set(x, y, z);
		int light = level.hasChunkAt(POS) ? LevelRenderer.getLightCoords(level, POS) : 0;
		KEY[i] = key;
		WHEN[i] = now;
		return VALUE[i] = light;
	}
}
