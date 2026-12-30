package dev.nitrogenium.logic;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;

import java.util.Arrays;
import java.util.Optional;

/**
 * Where moving bodies stop at blocks. The numbers are the game's own to the last bit; saved is everything around
 * them: shapes are not moved, merged or listed, blocks that cannot be in the way are not read, and a section without
 * anything solid is not entered at all. Whatever only the game can answer (boats, shulkers, the world border, shapes
 * that depend on the asker) is left to it. One per world and thread.
 */
public final class Walls {
	private static final double EDGE = 1.0E-7;
	/** An overlap below this is judged by the game. */
	private static final double DOUBT = 1.0E-6;

	private final Level level;
	private final Near near;
	private final Thread owner = Thread.currentThread();
	private final int bottom;
	private final int floors;
	private final boolean debug;

	private int count;
	private int[] places = new int[3 * 64];
	private Form[] forms = new Form[64];

	private LevelChunkSection[] sections = new LevelChunkSection[16];
	private int sx;
	private int sy;
	private int sz;
	private int wide;
	private int high;
	private int marks;

	private double x0;
	private double y0;
	private double z0;
	private double x1;
	private double y1;
	private double z1;
	/** For whom and in what box the list was made, and {@link Circuit#structure} then. */
	private Entity heldBy;
	private int heldAt;
	private double hx0;
	private double hy0;
	private double hz0;
	private double hx1;
	private double hy1;
	private double hz1;
	private final float[] steps = new float[64];
	private int stepCount;

	public Walls(Level level) {
		this.level = level;
		this.near = (Near) level;
		this.bottom = level.getMinY() >> 4;
		this.floors = level.getHeight() >> 4;
		this.debug = level.isDebug();
	}

	public static Walls of(Level level) {
		return ((Near) level).nitrogenium$walls();
	}

	public boolean mine() {
		return owner == Thread.currentThread();
	}

	private LevelChunk chunk(int cx, int cz) {
		LevelChunk c = near.nitrogenium$near(cx, cz);
		if (c != null) return c;
		return level.getChunkForCollisions(cx, cz) instanceof ChunkAccess a && a instanceof LevelChunk l ? l : null;
	}

	/** The sections a box of blocks reaches, and the union of what they hold. */
	private void enter(int bx0, int by0, int bz0, int bx1, int by1, int bz1) {
		sx = bx0 >> 4;
		sz = bz0 >> 4;
		int ex = bx1 >> 4, ez = bz1 >> 4;
		sy = Math.max((by0 >> 4) - bottom, 0);
		int ey = Math.min((by1 >> 4) - bottom, floors - 1);
		wide = ex - sx + 1;
		high = Math.max(ey - sy + 1, 0);
		marks = 0;
		if (high == 0) return;
		int need = wide * high * (ez - sz + 1);
		if (need > sections.length) sections = new LevelChunkSection[need * 2];
		int p = 0;
		for (int cz = sz; cz <= ez; cz++) {
			for (int cx = sx; cx <= ex; cx++) {
				LevelChunk c = chunk(cx, cz);
				for (int s = sy; s <= ey; s++) {
					LevelChunkSection section = c == null ? null : c.getSection(s);
					if (section != null && section.hasOnlyAir()) section = null;
					sections[p++] = section;
					if (section != null) marks |= ((Marks.Of) section).nitrogenium$marks();
				}
			}
		}
	}

	private void leave() {
		// chunks may go; nothing here keeps them
		if (sections.length > 64) sections = new LevelChunkSection[16];
		else Arrays.fill(sections, null);
	}

	/** The union of the marks around a box, -1 when a chunk is missing. Nothing is loaded for the question. */
	public int marks(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		int cx0 = Mth.floor(minX) >> 4, cx1 = Mth.floor(maxX) >> 4, cz0 = Mth.floor(minZ) >> 4, cz1 = Mth.floor(maxZ) >> 4;
		int s0 = Math.max((Mth.floor(minY) >> 4) - bottom, 0), s1 = Math.min((Mth.floor(maxY) >> 4) - bottom, floors - 1);
		if (debug || (long) (cx1 - cx0 + 1) * (cz1 - cz0 + 1) > 16) return -1;
		int m = 0;
		for (int cz = cz0; cz <= cz1; cz++) {
			for (int cx = cx0; cx <= cx1; cx++) {
				LevelChunk c = near.nitrogenium$near(cx, cz);
				if (c == null) return -1;
				for (int s = s0; s <= s1; s++) {
					LevelChunkSection section = c.getSection(s);
					if (!section.hasOnlyAir()) m |= ((Marks.Of) section).nitrogenium$marks();
				}
			}
		}
		return m;
	}

	/** The union of the marks of the single blocks a small box reaches, -1 when it is not small or a chunk is missing. */
	public int marksIn(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		int ax = Mth.floor(minX), ay = Mth.floor(minY), az = Mth.floor(minZ), bx = Mth.floor(maxX), by = Mth.floor(maxY), bz = Mth.floor(maxZ);
		if (debug || bx - ax > 7 || by - ay > 7 || bz - az > 7) return -1;
		int m = 0;
		for (int cz = az >> 4; cz <= bz >> 4; cz++) {
			for (int cx = ax >> 4; cx <= bx >> 4; cx++) {
				LevelChunk c = near.nitrogenium$near(cx, cz);
				if (c == null) return -1;
				int xa = Math.max(ax, cx << 4), xb = Math.min(bx, (cx << 4) + 15), za = Math.max(az, cz << 4), zb = Math.min(bz, (cz << 4) + 15);
				for (int y = ay; y <= by; y++) {
					int s = (y >> 4) - bottom;
					if (s < 0 || s >= floors) continue;
					LevelChunkSection section = c.getSection(s);
					if (section.hasOnlyAir()) continue;
					for (int z = za; z <= zb; z++) for (int x = xa; x <= xb; x++) m |= Marks.of(section.getBlockState(x & 15, y & 15, z & 15));
				}
			}
		}
		return m;
	}

	/** Lists the blocks a box reaches in the game's order. False: only the game can tell. */
	private boolean gather(boolean floats, double ax, double ay, double az, double bx, double by, double bz) {
		count = 0;
		heldBy = null;
		int i = Mth.floor(ax - EDGE), j = Mth.floor(bx + EDGE);
		int k = Mth.floor(ay - EDGE), l = Mth.floor(by + EDGE);
		int m = Mth.floor(az - EDGE), n = Mth.floor(bz + EDGE);
		if (debug || (long) (j - i + 3) * (l - k + 3) * (n - m + 3) > 1 << 20) return false;
		enter(i - 1, k - 1, m - 1, j + 1, l + 1, n + 1);
		if ((marks & (floats ? Marks.SOLID | Marks.LIQUID : Marks.SOLID)) == 0) {
			leave();
			return true;
		}
		int rim = (marks & Marks.LARGE) != 0 ? 1 : 0;
		boolean sure = true;
		search:
		for (int z = m - rim; z <= n + rim; z++) {
			int tz = z < m || z > n ? 1 : 0;
			int pz = ((z >> 4) - sz) * wide;
			for (int y = k - rim; y <= l + rim; y++) {
				int s = (y >> 4) - bottom - sy;
				if (s < 0 || s >= high) continue;
				int ty = tz + (y < k || y > l ? 1 : 0);
				for (int x = i - rim; x <= j + rim; x++) {
					LevelChunkSection section = sections[(pz + (x >> 4) - sx) * high + s];
					if (section == null) continue;
					int type = ty + (x < i || x > j ? 1 : 0);
					if (type == 3) continue;
					BlockState state = section.getBlockState(x & 15, y & 15, z & 15);
					Form f = ((Marks.Holder) (Object) state).nitrogenium$form();
					if (f == Form.NONE || f == Form.LIQUID && !floats) continue;
					if (type == 1 && !state.hasLargeCollisionShape() || type == 2 && !state.is(Blocks.MOVING_PISTON)) continue;
					if (f == Form.FULL) {
						if (ax < x + 1.0 && bx > x && ay < y + 1.0 && by > y && az < z + 1.0 && bz > z) add(f, x, y, z);
					} else if (f == Form.ASK || f == Form.LIQUID) {
						sure = false;
						break search;
					} else if (meets(f, x, y, z, ax, ay, az, bx, by, bz)) {
						add(f, x, y, z);
					}
				}
			}
		}
		leave();
		return sure;
	}

	private void add(Form f, int x, int y, int z) {
		if (count == forms.length) {
			forms = Arrays.copyOf(forms, count * 2);
			places = Arrays.copyOf(places, count * 6);
		}
		forms[count] = f;
		int p = count++ * 3;
		places[p] = x;
		places[p + 1] = y;
		places[p + 2] = z;
	}

	/** Whether the shape and the box share some room; a hair's breadth is left to the game's own test. */
	private static boolean meets(Form f, int x, int y, int z, double ax, double ay, double az, double bx, double by, double bz) {
		double[] b = f.boxes;
		boolean doubt = false;
		for (int p = 0; p < b.length; p += 6) {
			double ox = Math.min(b[p + 3] + x, bx) - Math.max(b[p] + x, ax);
			if (ox <= 0.0) continue;
			double oy = Math.min(b[p + 4] + y, by) - Math.max(b[p + 1] + y, ay);
			if (oy <= 0.0) continue;
			double oz = Math.min(b[p + 5] + z, bz) - Math.max(b[p + 2] + z, az);
			if (oz <= 0.0) continue;
			if (ox >= DOUBT && oy >= DOUBT && oz >= DOUBT) return true;
			doubt = true;
		}
		return doubt && Shapes.joinIsNotEmpty(f.shape.move(new BlockPos(x, y, z)), Shapes.create(new AABB(ax, ay, az, bx, by, bz)), BooleanOp.AND);
	}

	/** {@code Shapes.collide} over the list for the current box. */
	private double stop(int axis, double d) {
		for (int a = 0; a < count; a++) {
			if (Math.abs(d) < EDGE) return 0.0;
			Form f = forms[a];
			int p = a * 3;
			double x = places[p], y = places[p + 1], z = places[p + 2];
			if (f != Form.FULL) {
				d = f.stop(axis, x, y, z, x0, y0, z0, x1, y1, z1, d);
				continue;
			}
			if (axis != 0 && !(x0 + EDGE < x + 1.0 && x1 - EDGE >= x)) continue;
			if (axis != 1 && !(y0 + EDGE < y + 1.0 && y1 - EDGE >= y)) continue;
			if (axis != 2 && !(z0 + EDGE < z + 1.0 && z1 - EDGE >= z)) continue;
			double at = axis == 0 ? x : axis == 1 ? y : z;
			if (d > 0.0) {
				double front = axis == 0 ? x1 : axis == 1 ? y1 : z1;
				if (front - EDGE < at) {
					double g = at - front;
					if (g >= -EDGE) d = Math.min(d, g);
				}
			} else {
				double back = axis == 0 ? x0 : axis == 1 ? y0 : z0;
				if (back + EDGE >= at + 1.0) {
					double g = at + 1.0 - back;
					if (g <= EDGE) d = Math.max(d, g);
				}
			}
		}
		return d;
	}

	private void box(double ax, double ay, double az, double bx, double by, double bz) {
		x0 = ax;
		y0 = ay;
		z0 = az;
		x1 = bx;
		y1 = by;
		z1 = bz;
	}

	/** {@code Entity.collideWithShapes} for the listed blocks. */
	private Vec3 slide(Vec3 v, double ax, double ay, double az, double bx, double by, double bz) {
		if (count == 0) return v;
		double rx = 0.0, ry = 0.0, rz = 0.0;
		if (v.y != 0.0) {
			box(ax, ay, az, bx, by, bz);
			ry = stop(1, v.y);
		}
		if (Math.abs(v.x) < Math.abs(v.z)) {
			if (v.z != 0.0) {
				box(ax, ay + ry, az, bx, by + ry, bz);
				rz = stop(2, v.z);
			}
			if (v.x != 0.0) {
				box(ax, ay + ry, az + rz, bx, by + ry, bz + rz);
				rx = stop(0, v.x);
			}
		} else {
			if (v.x != 0.0) {
				box(ax, ay + ry, az, bx, by + ry, bz);
				rx = stop(0, v.x);
			}
			if (v.z != 0.0) {
				box(ax + rx, ay + ry, az, bx + rx, by + ry, bz);
				rz = stop(2, v.z);
			}
		}
		return new Vec3(rx, ry, rz);
	}

	private void hold(Entity e, double ax, double ay, double az, double bx, double by, double bz) {
		heldBy = e;
		heldAt = Circuit.structure;
		hx0 = ax;
		hy0 = ay;
		hz0 = az;
		hx1 = bx;
		hy1 = by;
		hz1 = bz;
	}

	/** After a move the ground is looked for under the new place: mostly among the blocks that were just gathered. */
	private boolean thin(Entity e, AABB b) {
		if (heldBy != e || heldAt != Circuit.structure || b.minX < hx0 || b.minY < hy0 || b.minZ < hz0 || b.maxX > hx1 || b.maxY > hy1 || b.maxZ > hz1) return false;
		int n = 0;
		for (int a = 0; a < count; a++) {
			Form f = forms[a];
			int x = places[a * 3], y = places[a * 3 + 1], z = places[a * 3 + 2];
			boolean in = f == Form.FULL ? b.minX < x + 1.0 && b.maxX > x && b.minY < y + 1.0 && b.maxY > y && b.minZ < z + 1.0 && b.maxZ > z
					: meets(f, x, y, z, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
			if (!in) continue;
			forms[n] = f;
			places[n * 3] = x;
			places[n * 3 + 1] = y;
			places[n * 3 + 2] = z;
			n++;
		}
		count = n;
		heldBy = null;
		return true;
	}

	/** {@code Entity.collide}; null when the game has to do it. */
	public Vec3 collide(Entity e, Vec3 v) {
		if (v.lengthSqr() == 0.0) return v;
		int kin = ((Resident) e).nitrogenium$kin();
		if ((kin & Kin.PICKY) != 0) return null;
		AABB b = e.getBoundingBox();
		double ax = b.minX, ay = b.minY, az = b.minZ, bx = b.maxX, by = b.maxY, bz = b.maxZ;
		double qx = v.x < 0.0 ? ax + v.x : ax, qX = v.x > 0.0 ? bx + v.x : bx;
		double qy = v.y < 0.0 ? ay + v.y : ay, qY = v.y > 0.0 ? by + v.y : by;
		double qz = v.z < 0.0 ? az + v.z : az, qZ = v.z > 0.0 ? bz + v.z : bz;
		if (Folk.hard(level, qx - EDGE, qy - EDGE, qz - EDGE, qX + EDGE, qY + EDGE, qZ + EDGE)) return null;
		if (border(e, qX - qx, qZ - qz)) return null;
		boolean floats = (kin & Kin.FLOATS) != 0;
		if (!gather(floats, qx, qy, qz, qX, qY, qZ)) return null;
		hold(e, qx, qy, qz, qX, qY, qZ);
		Vec3 r = slide(v, ax, ay, az, bx, by, bz);
		boolean hitX = v.x != r.x, hitY = v.y != r.y, hitZ = v.z != r.z;
		boolean landed = hitY && v.y < 0.0;
		if (!(hitX || hitZ) || !(landed || e.onGround())) return r;
		float up = e.maxUpStep();
		if (!(up > 0.0F)) return r;
		// a step up: what stands in the way decides the heights to try
		double cy = landed ? ay + r.y : ay, cY = landed ? by + r.y : by;
		double ux = v.x < 0.0 ? ax + v.x : ax, uX = v.x > 0.0 ? bx + v.x : bx;
		double uz = v.z < 0.0 ? az + v.z : az, uZ = v.z > 0.0 ? bz + v.z : bz;
		double uy = cy, uY = cY + up;
		if (!landed) uy += -1.0E-5F;
		if (border(e, uX - ux, uZ - uz)) return null;
		if (!gather(floats, ux, uy, uz, uX, uY, uZ)) return null;
		hold(e, ux, uy, uz, uX, uY, uZ);
		heights(cy, up, (float) r.y);
		for (int i = 0; i < stepCount; i++) {
			Vec3 t = slide(new Vec3(v.x, steps[i], v.z), ax, cy, az, bx, cY, bz);
			if (t.horizontalDistanceSqr() > r.horizontalDistanceSqr()) return t.subtract(0.0, ay - cy, 0.0);
		}
		return r;
	}

	/** {@code Entity.collectCandidateStepUpHeights}. */
	private void heights(double from, float up, float not) {
		stepCount = 0;
		for (int a = 0; a < count; a++) {
			Form f = forms[a];
			double y = places[a * 3 + 1];
			double[] lines = f == Form.FULL ? null : f.lines[1];
			int n = lines == null ? 2 : lines.length;
			for (int i = 0; i < n; i++) {
				float h = (float) ((lines == null ? i + y : lines[i] + y) - from);
				if (h < 0.0F || h == not) continue;
				if (h > up) break;
				insert(h);
			}
		}
	}

	private void insert(float h) {
		int i = 0;
		while (i < stepCount && steps[i] < h) i++;
		if (i < stepCount && steps[i] == h || stepCount == steps.length) return;
		System.arraycopy(steps, i, steps, i + 1, stepCount - i);
		steps[i] = h;
		stepCount++;
	}

	/** {@code WorldBorder.isInsideCloseToBorder} for a box of this size. */
	private boolean border(Entity e, double w, double d) {
		WorldBorder border = level.getWorldBorder();
		double r = Math.max(Mth.absMax(w, d), 1.0);
		return border.getDistanceToBorder(e) < r * 2.0 && border.isWithinBounds(e.getX(), e.getZ(), r);
	}

	/** {@code CollisionGetter.findSupportingBlock}; null when the game has to do it. */
	public Optional<BlockPos> support(Entity e, AABB b, Optional<BlockPos> before) {
		int kin = ((Resident) e).nitrogenium$kin();
		if ((kin & Kin.PICKY) != 0) return null;
		if (!thin(e, b) && !gather((kin & Kin.FLOATS) != 0, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ)) return null;
		if (count == 0) return Optional.empty();
		int best = -1;
		double least = Double.MAX_VALUE;
		double px = e.getX(), py = e.getY(), pz = e.getZ();
		for (int a = 0; a < count; a++) {
			int p = a * 3;
			double dx = places[p] + 0.5 - px, dy = places[p + 1] + 0.5 - py, dz = places[p + 2] + 0.5 - pz;
			double d = dx * dx + dy * dy + dz * dz;
			if (d < least || d == least && (best < 0 || order(best, p) < 0)) {
				best = p;
				least = d;
			}
		}
		if (best < 0) return Optional.empty();
		if (before != null && before.isPresent()) {
			BlockPos o = before.get();
			if (o.getX() == places[best] && o.getY() == places[best + 1] && o.getZ() == places[best + 2]) return before;
		}
		return Optional.of(new BlockPos(places[best], places[best + 1], places[best + 2]));
	}

	/** {@code Vec3i.compareTo}. */
	private int order(int p, int q) {
		if (places[p + 1] != places[q + 1]) return places[p + 1] - places[q + 1];
		return places[p + 2] != places[q + 2] ? places[p + 2] - places[q + 2] : places[p] - places[q];
	}

	/** Whether any block is in a box: 1 yes, 0 no, -1 the game has to look. */
	public int blocked(Entity e, AABB b) {
		int kin = e == null ? 0 : ((Resident) e).nitrogenium$kin();
		if ((kin & Kin.PICKY) != 0) return -1;
		if (!gather((kin & Kin.FLOATS) != 0, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ)) return -1;
		return count > 0 ? 1 : 0;
	}
}
