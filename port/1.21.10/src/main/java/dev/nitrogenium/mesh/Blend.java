package dev.nitrogenium.mesh;

import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;

/**
 * The colour of grass, leaves or water at one place, for whoever asks the game for it: the map, the land in the distance, the game's own
 * chunk builder. The game rolls two hundred times six numbers for each to find out which biomes lie round it; nearly always it is one, and
 * then there is nothing to roll. Where there are more, every point is rolled for once. The colours are the game's. See {@link Tints}, which
 * does this for whole sections. Any thread.
 */
public final class Blend {
	private static final ThreadLocal<Blend> OWN = ThreadLocal.withInitial(Blend::new);
	private static final int LARGEST = 7, WIDE = (2 * LARGEST + 3 >> 2) + 3;

	private final Holder<?>[] cells = new Holder[WIDE * WIDE * 2];
	private final double[] moved = new double[cells.length * 3];

	private Blend() {
	}

	/** -1: the game has to say it. */
	public static int color(ClientLevel level, BlockPos pos, ColorResolver resolver) {
		int radius = Minecraft.getInstance().options.biomeBlendRadius().get();
		if (radius < 1 || radius > LARGEST) return -1;
		int x = pos.getX(), z = pos.getZ(), qx = x - radius - 2 >> 2, qz = z - radius - 2 >> 2, qy = pos.getY() - 2 >> 2;
		int ex = (x + radius - 2 >> 2) + 1, ez = (z + radius - 2 >> 2) + 1;
		Holder<Biome> one = one(level, qx, qy, qz, ex, ez);
		if (one != null && even(one.value(), resolver)) return opaque(resolver.getColor(one.value(), x, z));
		return OWN.get().average(level, one, x, pos.getY(), z, radius, qx, qy, qz, ex, ez, resolver);
	}

	/** As the game hands it out. */
	private static int opaque(int c) {
		return c & 0xFFFFFF;
	}

	/** Whether a biome gives the same colour everywhere. */
	private static boolean even(Biome b, ColorResolver r) {
		if (r == BiomeColors.WATER_COLOR_RESOLVER || r == BiomeColors.FOLIAGE_COLOR_RESOLVER || r == BiomeColors.DRY_FOLIAGE_COLOR_RESOLVER) return true;
		if (r != BiomeColors.GRASS_COLOR_RESOLVER) return false;
		BiomeSpecialEffects.GrassColorModifier m = b.getSpecialEffects().getGrassColorModifier();
		return m == BiomeSpecialEffects.GrassColorModifier.NONE || m == BiomeSpecialEffects.GrassColorModifier.DARK_FOREST;
	}

	/** The biome of all points in a box of two layers, null if there are several or a chunk is missing. */
	@SuppressWarnings("unchecked")
	private static Holder<Biome> one(ClientLevel level, int qx, int qy, int qz, int ex, int ez) {
		int low = level.getMinSectionY() << 2, high = (level.getMaxSectionY() << 2) + 3;
		int ya = Math.clamp(qy, low, high), yb = Math.clamp(qy + 1, low, high);
		Holder<Biome> b = null;
		for (int d = qz >> 2; d <= ez >> 2; d++) {
			for (int c = qx >> 2; c <= ex >> 2; c++) {
				LevelChunk chunk = level.getChunkSource().getChunk(c, d, false);
				if (chunk == null) return null;
				LevelChunkSection[] all = chunk.getSections();
				for (int s = ya >> 2; s <= yb >> 2; s++) {
					if (!(all[s - (low >> 2)].getBiomes() instanceof PalettedContainer<?> p)) return null;
					PalettedContainer.Data<Holder<Biome>> data = (PalettedContainer.Data<Holder<Biome>>) p.data;
					if (data.palette().getSize() == 1) {
						Holder<Biome> h = data.palette().valueFor(0);
						if (b == null) b = h;
						else if (b != h) return null;
						continue;
					}
					for (int y = Math.max(ya, s << 2), ey = Math.min(yb, (s << 2) + 3); y <= ey; y++) {
						for (int z = Math.max(qz, d << 2), lz = Math.min(ez, (d << 2) + 3); z <= lz; z++) {
							for (int x = Math.max(qx, c << 2), lx = Math.min(ex, (c << 2) + 3); x <= lx; x++) {
								Holder<Biome> h = (Holder<Biome>) p.get(x & 3, y & 3, z & 3);
								if (b == null) b = h;
								else if (b != h) return null;
							}
						}
					}
				}
			}
		}
		return b;
	}

	@SuppressWarnings("unchecked")
	private int average(ClientLevel level, Holder<Biome> one, int x, int y, int z, int radius, int qx, int qy, int qz, int ex, int ez, ColorResolver resolver) {
		int wide = ex - qx + 1, up = wide * (ez - qz + 1);
		if (one == null) {
			for (int j = 0; j < 2; j++) for (int k = qz; k <= ez; k++) for (int i = qx; i <= ex; i++) cells[(k - qz) * wide + i - qx + j * up] = level.getNoiseBiome(i, qy + j, k);
			Arrays.fill(moved, 0, up * 6, Double.NaN);
		}
		int r = 0, g = 0, b = 0;
		long seed = one == null ? level.getBiomeManager().biomeZoomSeed : 0;
		double e = (y - 2 & 3) / 4.0;
		for (int bz = z - radius; bz <= z + radius; bz++) {
			for (int bx = x - radius; bx <= x + radius; bx++) {
				Holder<Biome> h = one != null ? one : (Holder<Biome>) cells[find(bx - 2, bz - 2, e, wide, up, qx, qy, qz, seed)];
				int c = resolver.getColor(h.value(), bx, bz);
				r += c >> 16 & 255;
				g += c >> 8 & 255;
				b += c & 255;
			}
		}
		int n = (radius * 2 + 1) * (radius * 2 + 1);
		return opaque((r / n & 255) << 16 | (g / n & 255) << 8 | b / n & 255);
	}

	/** Which of the eight points around a block is the nearest, each moved a little by its place. */
	private int find(int i, int k, double e, int wide, int up, int qx, int qy, int qz, long seed) {
		int l = i >> 2, n = k >> 2, at = (n - qz) * wide + l - qx;
		Holder<?>[] c = cells;
		Holder<?> first = c[at];
		if (first == c[at + 1] && first == c[at + wide] && first == c[at + wide + 1] && first == c[at + up] && first == c[at + up + 1] && first == c[at + up + wide] && first == c[at + up + wide + 1]) return at;
		double d = (i & 3) / 4.0, f = (k & 3) / 4.0, least = Double.POSITIVE_INFINITY;
		int best = at;
		for (int p = 0; p < 8; p++) {
			int a = p >> 2, b = p >> 1 & 1, o = p & 1, cell = at + a + b * up + o * wide, t = cell * 3;
			if (Double.isNaN(moved[t])) Tints.move(moved, t, seed, l + a, qy + b, n + o);
			double u = f - o + moved[t + 2], v = e - b + moved[t + 1], w = d - a + moved[t], far = u * u + v * v + w * w;
			if (least > far) {
				least = far;
				best = cell;
			}
		}
		return best;
	}
}
