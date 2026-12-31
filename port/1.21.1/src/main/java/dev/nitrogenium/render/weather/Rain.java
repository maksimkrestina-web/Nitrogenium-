package dev.nitrogenium.render.weather;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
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
	private static final int SIDE = 32;
	private final int[] atX = new int[SIDE * SIDE], atY = new int[SIDE * SIDE], atZ = new int[SIDE * SIDE], seen = new int[SIDE * SIDE];
	private final int[] ground = new int[SIDE * SIDE], grounded = new int[SIDE * SIDE], light = new int[SIDE * SIDE], lit = new int[SIDE * SIDE], litY = new int[SIDE * SIDE];
	@SuppressWarnings("unchecked")
	private final Holder<Biome>[] biome = new Holder[SIDE * SIDE];
	private Object world;
	private int tick;

	/** Start of a frame; {@code ticks} moves on with the game. */
	public void frame(Level level, int ticks) {
		tick = ticks;
		if (world == level) return;
		world = level;
		Arrays.fill(atY, Integer.MIN_VALUE);
		Arrays.fill(grounded, Integer.MIN_VALUE);
		Arrays.fill(lit, Integer.MIN_VALUE);
		Arrays.fill(biome, null);
	}

	private static int at(int x, int z) {
		return (z & SIDE - 1) * SIDE + (x & SIDE - 1);
	}

	/** The biome above a place: asked again when the camera rises or sinks, and once a second. */
	public Holder<Biome> biome(Level level, BlockPos pos, Operation<Holder<Biome>> ask) {
		int x = pos.getX(), y = pos.getY(), z = pos.getZ(), i = at(x, z);
		if (atX[i] == x && atZ[i] == z && atY[i] == y && biome[i] != null && tick - seen[i] >= 0 && tick - seen[i] < 20) return biome[i];
		if (atX[i] != x || atZ[i] != z) grounded[i] = lit[i] = Integer.MIN_VALUE;
		atX[i] = x;
		atY[i] = y;
		atZ[i] = z;
		seen[i] = tick - (i % 20);
		return biome[i] = ask.call(level, pos);
	}

	/** The ground at a place, asked once per tick. */
	public int ground(Level level, Heightmap.Types type, int x, int z, Operation<Integer> ask) {
		int i = at(x, z);
		if (grounded[i] == tick && atX[i] == x && atZ[i] == z) return ground[i];
		int g = ask.call(level, type, x, z);
		if (atX[i] == x && atZ[i] == z) {
			grounded[i] = tick;
			ground[i] = g;
		}
		return g;
	}

	/** The light at a place, asked once per tick. */
	public int light(net.minecraft.world.level.BlockAndTintGetter level, BlockPos pos, Operation<Integer> ask) {
		int x = pos.getX(), z = pos.getZ(), i = at(x, z);
		if (lit[i] == tick && atX[i] == x && atZ[i] == z && litY[i] == pos.getY()) return light[i];
		int l = ask.call(level, pos);
		if (atX[i] == x && atZ[i] == z) {
			lit[i] = tick;
			litY[i] = pos.getY();
			light[i] = l;
		}
		return l;
	}
}
