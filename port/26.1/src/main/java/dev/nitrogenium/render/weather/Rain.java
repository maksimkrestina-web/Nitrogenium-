package dev.nitrogenium.render.weather;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Arrays;

/**
 * The columns of rain and snow around the camera. For every one of the 441 columns the game asks in every frame which
 * biome it stands in, how high the ground is and how bright it is there, which costs more than drawing the rest of the
 * world. The biome of a place does not change from frame to frame, and the ground and the light only at a tick of the
 * game: here each column remembers what it was told, and a frame only moves the drops.
 */
public final class Rain {
	/** Which weather a place has: the game's own answer. */
	public interface Sky {
		Biome.Precipitation at(Level level, BlockPos pos);
	}

	/** Takes one column. */
	public interface Taker {
		void column(boolean snow, int x, int z, int bottom, int top, float u, float v, int light);
	}

	private static final int SIDE = 32;
	private final int[] atX = new int[SIDE * SIDE], atY = new int[SIDE * SIDE], atZ = new int[SIDE * SIDE];
	private final int[] ground = new int[SIDE * SIDE], light = new int[SIDE * SIDE];
	private final byte[] kind = new byte[SIDE * SIDE];
	private final float[] speed = new float[SIDE * SIDE];
	private final double[] startU = new double[SIDE * SIDE], startV = new double[SIDE * SIDE];
	private final float[] driftU = new float[SIDE * SIDE], driftV = new float[SIDE * SIDE];
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private Object world;
	private long tick = Long.MIN_VALUE;

	/**
	 * @param ticks the clock that moves the drops
	 * @param drift the clock that moves the flakes sideways, with the part of the tick in it
	 */
	public void columns(Level level, long ticks, float part, float drift, int cx, int cy, int cz, int radius, Sky sky, Taker to) {
		if (radius > SIDE / 2 - 1) radius = SIDE / 2 - 1;
		if (world != level) {
			world = level;
			Arrays.fill(atY, Integer.MIN_VALUE);
		}
		boolean fresh = tick != ticks;
		tick = ticks;
		int fall = (int) (ticks & 131071L);
		float sink = -((float) (ticks & 511L) + part) / 512.0F;
		for (int z = cz - radius; z <= cz + radius; z++) {
			for (int x = cx - radius; x <= cx + radius; x++) {
				int i = (z & SIDE - 1) * SIDE + (x & SIDE - 1);
				boolean known = atX[i] == x && atZ[i] == z && atY[i] == cy;
				if (!known || fresh) look(level, i, x, cy, z, known && (ticks + i) % 20 != 0, sky);
				int k = kind[i];
				if (k == 0) continue;
				int bottom = Math.max(cy - radius, ground[i]), top = Math.max(cy + radius, ground[i]);
				if (bottom == top) continue;
				if (k == 1) {
					float v = -(fall + (x * x * 3121 + x * 45238971 + z * z * 418711 + z * 13761 & 0xFF) + part) / 32.0F * speed[i];
					to.column(false, x, z, bottom, top, 0.0F, v - 32.0F * (int) (v / 32.0F), light[i]);
				} else {
					float u = (float) (startU[i] + drift * 0.01F * driftU[i]);
					float v = (float) (startV[i] + drift * driftV[i] * 0.001F);
					int block = light[i] >> 4 & 15, above = light[i] >> 20 & 15;
					to.column(true, x, z, bottom, top, u, sink + v, (block * 3 + 15) / 4 << 4 | (above * 3 + 15) / 4 << 20);
				}
			}
		}
	}

	private void look(Level level, int i, int x, int y, int z, boolean sameSky, Sky sky) {
		int g = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
		ground[i] = g;
		if (!sameSky) {
			if (atX[i] != x || atZ[i] != z || atY[i] == Integer.MIN_VALUE) {
				RandomSource r = RandomSource.create(x * x * 3121 + x * 45238971 ^ z * z * 418711 + z * 13761);
				double first = r.nextDouble();
				startU[i] = first;
				driftU[i] = (float) r.nextGaussian();
				startV[i] = r.nextDouble();
				driftV[i] = (float) r.nextGaussian();
				speed[i] = 3.0F + RandomSource.create(x * x * 3121 + x * 45238971 ^ z * z * 418711 + z * 13761).nextFloat();
			}
			Biome.Precipitation p = sky.at(level, pos.set(x, y, z));
			kind[i] = (byte) (p == Biome.Precipitation.RAIN ? 1 : p == Biome.Precipitation.SNOW ? 2 : 0);
			atX[i] = x;
			atY[i] = y;
			atZ[i] = z;
		}
		if (kind[i] != 0) light[i] = LevelRenderer.getLightCoords(level, pos.set(x, Math.max(y, g), z));
	}
}
