package dev.nitrogenium.logic;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Whether anything solid is between two points: the game's own walk along the ray and the game's own arithmetic, with
 * a yes or no at the end instead of a description of what was hit. Mobs look at each other and explosions look at
 * mobs dozens of times.
 */
public final class Sight {
	private Sight() {
	}

	/** {@code Level.clip} with colliders and without liquids, seen by a body, ends in a miss. */
	public static boolean clear(Level level, Current near, Entity eye, double fx, double fy, double fz, double tx, double ty, double tz) {
		if (fx == tx && fy == ty && fz == tz) return true;
		boolean floats = (((Resident) eye).nitrogenium$kin() & (Kin.FLOATS | Kin.PICKY)) != 0;
		double d = Mth.lerp(-1.0E-7, tx, fx), e = Mth.lerp(-1.0E-7, ty, fy), f = Mth.lerp(-1.0E-7, tz, fz);
		double g = Mth.lerp(-1.0E-7, fx, tx), h = Mth.lerp(-1.0E-7, fy, ty), i = Mth.lerp(-1.0E-7, fz, tz);
		int j = Mth.floor(g), k = Mth.floor(h), l = Mth.floor(i);
		if (hit(level, near, eye, floats, j, k, l, fx, fy, fz, tx, ty, tz)) return false;
		double m = d - g, n = e - h, o = f - i;
		int p = Mth.sign(m), q = Mth.sign(n), r = Mth.sign(o);
		double s = p == 0 ? Double.MAX_VALUE : p / m, t = q == 0 ? Double.MAX_VALUE : q / n, u = r == 0 ? Double.MAX_VALUE : r / o;
		double v = s * (p > 0 ? 1.0 - Mth.frac(g) : Mth.frac(g));
		double w = t * (q > 0 ? 1.0 - Mth.frac(h) : Mth.frac(h));
		double x = u * (r > 0 ? 1.0 - Mth.frac(i) : Mth.frac(i));
		while (v <= 1.0 || w <= 1.0 || x <= 1.0) {
			if (v < w) {
				if (v < x) {
					j += p;
					v += s;
				} else {
					l += r;
					x += u;
				}
			} else if (w < x) {
				k += q;
				w += t;
			} else {
				l += r;
				x += u;
			}
			if (hit(level, near, eye, floats, j, k, l, fx, fy, fz, tx, ty, tz)) return false;
		}
		return true;
	}

	private static boolean hit(Level level, Current near, Entity eye, boolean floats, int bx, int by, int bz, double fx, double fy, double fz, double tx, double ty, double tz) {
		BlockState s = near.at(bx, by, bz);
		Form form = ((Marks.Holder) (Object) s).nitrogenium$form();
		if (form == Form.NONE || form == Form.LIQUID && !floats) return false;
		if (form == Form.FULL) return cube(bx, by, bz, fx, fy, fz, tx, ty, tz);
		BlockPos p = new BlockPos(bx, by, bz);
		VoxelShape shape = form == Form.ASK || form == Form.LIQUID ? s.getCollisionShape(level, p, CollisionContext.of(eye)) : form.shape;
		return shape.clip(new Vec3(fx, fy, fz), new Vec3(tx, ty, tz), p) != null;
	}

	/** {@code VoxelShape.clip} of a whole block finds something. */
	private static boolean cube(int bx, int by, int bz, double fx, double fy, double fz, double tx, double ty, double tz) {
		double dx = tx - fx, dy = ty - fy, dz = tz - fz;
		if (dx * dx + dy * dy + dz * dz < 1.0E-7) return false;
		double sx = fx + dx * 0.001 - bx, sy = fy + dy * 0.001 - by, sz = fz + dz * 0.001 - bz;
		if (sx >= 0.0 && sx < 1.0 && sy >= 0.0 && sy < 1.0 && sz >= 0.0 && sz < 1.0) return true;
		double x0 = bx, y0 = by, z0 = bz, x1 = 1.0 + bx, y1 = 1.0 + by, z1 = 1.0 + bz;
		if (dx > 1.0E-7 ? face(dx, dy, dz, x0, y0, y1, z0, z1, fx, fy, fz) : dx < -1.0E-7 && face(dx, dy, dz, x1, y0, y1, z0, z1, fx, fy, fz)) return true;
		if (dy > 1.0E-7 ? face(dy, dz, dx, y0, z0, z1, x0, x1, fy, fz, fx) : dy < -1.0E-7 && face(dy, dz, dx, y1, z0, z1, x0, x1, fy, fz, fx)) return true;
		return dz > 1.0E-7 ? face(dz, dx, dy, z0, x0, x1, y0, y1, fz, fx, fy) : dz < -1.0E-7 && face(dz, dx, dy, z1, x0, x1, y0, y1, fz, fx, fy);
	}

	private static boolean face(double d, double e, double f, double g, double h, double i, double j, double k, double l, double m, double n) {
		double o = (g - l) / d, p = m + o * e, q = n + o * f;
		return 0.0 < o && o < 1.0 && h - 1.0E-7 < p && p < i + 1.0E-7 && j - 1.0E-7 < q && q < k + 1.0E-7;
	}

	/** {@code ServerExplosion.getSeenPercent}. */
	public static float seen(Level level, Current near, Vec3 from, Entity body) {
		AABB b = body.getBoundingBox();
		double d = 1.0 / ((b.maxX - b.minX) * 2.0 + 1.0), e = 1.0 / ((b.maxY - b.minY) * 2.0 + 1.0), f = 1.0 / ((b.maxZ - b.minZ) * 2.0 + 1.0);
		double g = (1.0 - Math.floor(1.0 / d) * d) / 2.0, h = (1.0 - Math.floor(1.0 / f) * f) / 2.0;
		if (d < 0.0 || e < 0.0 || f < 0.0) return 0.0F;
		int i = 0, j = 0;
		for (double k = 0.0; k <= 1.0; k += d) {
			double n = Mth.lerp(k, b.minX, b.maxX);
			for (double l = 0.0; l <= 1.0; l += e) {
				double o = Mth.lerp(l, b.minY, b.maxY);
				for (double m = 0.0; m <= 1.0; m += f) {
					double p = Mth.lerp(m, b.minZ, b.maxZ);
					if (clear(level, near, body, n + g, o, p + h, from.x, from.y, from.z)) i++;
					j++;
				}
			}
		}
		return (float) i / j;
	}
}
