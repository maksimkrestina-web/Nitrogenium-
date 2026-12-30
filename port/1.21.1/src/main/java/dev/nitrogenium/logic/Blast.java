package dev.nitrogenium.logic;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * What an explosion breaks. The game sends out 1352 rays and asks for the same blocks around the middle again and
 * again; here every block is asked once and its answer kept in a cube of numbers. The rays, their random strength and
 * the order of the result are the game's.
 */
public final class Blast {
	/** Nothing in the way costs nothing; {@code NaN} not asked yet, infinite: outside the world. */
	private float[] cost = new float[0];
	private boolean[] added = new boolean[0];
	private static final Blast OWN = new Blast();

	private Blast() {
	}

	/** Null when the calculator is one this has not been written for. */
	public static List<BlockPos> positions(Explosion explosion, Level level, Current near, ExplosionDamageCalculator rules, Vec3 center, float radius, RandomSource random) {
		if (!rules.getClass().getName().startsWith("net.minecraft.") || !(radius > 0.0F) || radius > 24.0F) return null;
		return OWN.cast(explosion, level, near, rules, center, radius, random);
	}

	private List<BlockPos> cast(Explosion explosion, Level level, Current near, ExplosionDamageCalculator rules, Vec3 center, float radius, RandomSource random) {
		// the strongest ray goes radius * 1.3 / 0.225 steps of 0.3 blocks
		int r = Mth.ceil(radius * 1.74F) + 2, w = 2 * r + 1, cells = w * w * w;
		if (cost.length < cells) {
			cost = new float[cells];
			added = new boolean[cells];
		}
		float[] cost = this.cost;
		boolean[] added = this.added;
		Arrays.fill(cost, 0, cells, Float.NaN);
		Arrays.fill(added, 0, cells, false);
		int bx = Mth.floor(center.x) - r, by = Mth.floor(center.y) - r, bz = Mth.floor(center.z) - r;
		boolean always = rules.getClass() == ExplosionDamageCalculator.class;
		Set<BlockPos> set = new HashSet<>();
		for (int j = 0; j < 16; j++) {
			for (int k = 0; k < 16; k++) {
				boolean edge = j == 0 || j == 15 || k == 0 || k == 15;
				for (int l = 0; l < 16; l += edge ? 1 : 15) {
					double d = j / 15.0F * 2.0F - 1.0F, e = k / 15.0F * 2.0F - 1.0F, f = l / 15.0F * 2.0F - 1.0F;
					double g = Math.sqrt(d * d + e * e + f * f);
					d /= g;
					e /= g;
					f /= g;
					float h = radius * (0.7F + random.nextFloat() * 0.6F);
					double m = center.x, n = center.y, o = center.z;
					for (; h > 0.0F; h -= 0.22500001F) {
						int x = Mth.floor(m), y = Mth.floor(n), z = Mth.floor(o);
						int c = ((y - by) * w + z - bz) * w + x - bx;
						float q = cost[c];
						if (q != q) cost[c] = q = ask(explosion, level, near, rules, x, y, z);
						if (q == Float.POSITIVE_INFINITY) break;
						h -= q;
						if (h > 0.0F && !added[c]) {
							if (always || rules.shouldBlockExplode(explosion, level, new BlockPos(x, y, z), near.at(x, y, z), h)) {
								added[c] = true;
								set.add(new BlockPos(x, y, z));
							}
						}
						m += d * 0.3F;
						n += e * 0.3F;
						o += f * 0.3F;
					}
				}
			}
		}
		return new ObjectArrayList<>(set);
	}

	private static float ask(Explosion explosion, Level level, Current near, ExplosionDamageCalculator rules, int x, int y, int z) {
		BlockPos p = new BlockPos(x, y, z);
		BlockState s = near.at(x, y, z);
		if (!level.isInWorldBounds(p)) return Float.POSITIVE_INFINITY;
		Optional<Float> o = rules.getBlockExplosionResistance(explosion, level, p, s, s.getFluidState());
		return o.isPresent() ? (o.get() + 0.3F) * 0.3F : 0.0F;
	}
}
