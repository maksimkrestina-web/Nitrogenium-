package dev.nitrogenium.memory;

import it.unimi.dsi.fastutil.doubles.DoubleList;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Shapes of blocks, each kept once. The game works out the shape of every state and of its six sides on its own, so
 * that thousands of equal little shapes lie in memory; here the second one that looks like the first is dropped for it.
 * Besides the memory this helps everything that remembers something about a shape.
 */
public final class Pool {
	private static final Direction.Axis[] AXES = Direction.Axis.values();
	private static final Map<Key, VoxelShape> SHAPES = new HashMap<>();
	private static final Set<VoxelShape> KEPT = Collections.newSetFromMap(new IdentityHashMap<>());
	private static final Map<Row, VoxelShape[]> ROWS = new HashMap<>();
	private static final Map<Integer, boolean[]> SOLID = new HashMap<>();
	/** Only while the blocks are being set up: a shape made in the middle of the game is gone soon anyway. */
	private static volatile int open;

	private Pool() {
	}

	public static void open() {
		synchronized (SHAPES) {
			open++;
		}
	}

	public static void close() {
		synchronized (SHAPES) {
			open--;
		}
	}

	public static VoxelShape side(VoxelShape s) {
		return open > 0 ? same(s) : s;
	}

	/** The one that is kept of all shapes that look like this. */
	public static VoxelShape same(VoxelShape s) {
		if (s == null || s == Shapes.block() || s == Shapes.empty()) return s;
		synchronized (SHAPES) {
			if (KEPT.contains(s)) return s;
			VoxelShape k;
			try {
				k = SHAPES.putIfAbsent(new Key(s), s);
			} catch (IndexOutOfBoundsException e) {
				// the side of a shape that ends before it: older versions of the game cut a slice from beside it, which cannot be read
				return s;
			}
			if (k != null) return k;
			KEPT.add(s);
			return s;
		}
	}

	/** Six sides. */
	public static VoxelShape[] same(VoxelShape[] row) {
		if (row == null) return null;
		synchronized (SHAPES) {
			for (int i = 0; i < row.length; i++) row[i] = same(row[i]);
			VoxelShape[] k = ROWS.putIfAbsent(new Row(row), row);
			return k == null ? row : k;
		}
	}

	/** Which sides carry what. */
	public static boolean[] same(boolean[] a) {
		if (a == null || a.length > 30) return a;
		int bits = 1 << a.length;
		for (int i = 0; i < a.length; i++) if (a[i]) bits |= 1 << i;
		synchronized (SHAPES) {
			boolean[] k = SOLID.putIfAbsent(bits, a);
			return k == null ? a : k;
		}
	}

	private record Row(VoxelShape[] of) {
		@Override
		public int hashCode() {
			int h = 1;
			for (VoxelShape s : of) h = h * 31 + System.identityHashCode(s);
			return h;
		}

		@Override
		public boolean equals(Object o) {
			if (!(o instanceof Row r) || r.of.length != of.length) return false;
			for (int i = 0; i < of.length; i++) if (r.of[i] != of[i]) return false;
			return true;
		}
	}

	private static final class Key {
		private final Class<?> kind;
		private final double[][] lines = new double[3][];
		private final long[] full;
		private final int hash;

		Key(VoxelShape s) {
			kind = s.getClass();
			for (Direction.Axis a : AXES) {
				DoubleList c = s.getCoords(a);
				double[] to = lines[a.ordinal()] = new double[c.size()];
				for (int i = 0; i < to.length; i++) to[i] = c.getDouble(i);
			}
			DiscreteVoxelShape d = s.shape;
			int nx = d.getXSize(), ny = d.getYSize(), nz = d.getZSize();
			full = new long[(nx * ny * nz + 63) / 64 + 3];
			full[0] = (long) nx << 40 | (long) ny << 20 | nz;
			for (Direction.Axis a : AXES) {
				full[1] = full[1] * 4099 + d.firstFull(a);
				full[2] = full[2] * 4099 + d.lastFull(a);
			}
			for (int x = 0, i = 192; x < nx; x++) for (int y = 0; y < ny; y++) for (int z = 0; z < nz; z++, i++) if (d.isFull(x, y, z)) full[i >> 6] |= 1L << i;
			hash = (Arrays.deepHashCode(lines) * 31 + Arrays.hashCode(full)) * 31 + kind.hashCode();
		}

		@Override
		public int hashCode() {
			return hash;
		}

		@Override
		public boolean equals(Object o) {
			return o instanceof Key k && k.hash == hash && k.kind == kind && Arrays.equals(k.full, full) && Arrays.deepEquals(k.lines, lines);
		}
	}
}
