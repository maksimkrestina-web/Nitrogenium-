package dev.nitrogenium.logic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** The shape bodies run into, as plain numbers: grid lines on the three axes, the filled cells and the boxes. */
public final class Form {
	/** Nothing to run into. */
	public static final Form NONE = new Form();
	/** The whole block. */
	public static final Form FULL = new Form();
	/** Depends on who asks, where or on a block entity: the game answers. */
	public static final Form ASK = new Form();
	/** A liquid, solid only for those who can stand on it. */
	public static final Form LIQUID = new Form();

	private static final Map<VoxelShape, Form> SHARED = new IdentityHashMap<>();
	private static final double EDGE = 1.0E-7;

	final VoxelShape shape;
	final double[][] lines;
	/** six numbers per box */
	final double[] boxes;
	private final boolean[] cells;
	private final int nx;
	private final int ny;
	private final int nz;

	private Form() {
		shape = null;
		lines = null;
		boxes = null;
		cells = null;
		nx = ny = nz = 0;
	}

	private Form(VoxelShape s) {
		shape = s;
		lines = new double[][]{s.getCoords(Direction.Axis.X).toDoubleArray(), s.getCoords(Direction.Axis.Y).toDoubleArray(), s.getCoords(Direction.Axis.Z).toDoubleArray()};
		DiscreteVoxelShape d = s.shape;
		nx = d.getXSize();
		ny = d.getYSize();
		nz = d.getZSize();
		cells = new boolean[nx * ny * nz];
		for (int x = 0; x < nx; x++) for (int y = 0; y < ny; y++) for (int z = 0; z < nz; z++) cells[(x * ny + y) * nz + z] = d.isFull(x, y, z);
		List<AABB> list = s.toAabbs();
		boxes = new double[list.size() * 6];
		int p = 0;
		for (AABB b : list) {
			boxes[p++] = b.minX;
			boxes[p++] = b.minY;
			boxes[p++] = b.minZ;
			boxes[p++] = b.maxX;
			boxes[p++] = b.maxY;
			boxes[p++] = b.maxZ;
		}
	}

	/** Asks the block once, with a world, a place and a body that notice being looked at. */
	public static Form of(BlockState state) {
		if (Marks.liquid(state)) return LIQUID;
		if (state.getBlock().hasDynamicShape()) return ASK;
		try {
			Probe probe = new Probe();
			VoxelShape s = state.getCollisionShape(probe.world, probe.place, probe.body);
			if (probe.asked) return ASK;
			if (s.isEmpty()) return NONE;
			if (state.hasOffsetFunction()) return ASK;
			if (s == Shapes.block()) return FULL;
			synchronized (SHARED) {
				return SHARED.computeIfAbsent(s, Form::new);
			}
		} catch (Throwable t) {
			return ASK;
		}
	}

	/** {@code VoxelShape.collide} of this shape moved to a block, for a box given by its limits. */
	double stop(int axis, double ox, double oy, double oz, double x0, double y0, double z0, double x1, double y1, double z1, double d) {
		if (Math.abs(d) < EDGE) return 0.0;
		double[] a;
		double oa, lo, hi;
		int k, l, m, n;
		if (axis == 0) {
			a = lines[0];
			oa = ox;
			lo = x0;
			hi = x1;
			k = Math.max(0, find(lines[1], oy, y0 + EDGE));
			l = Math.min(ny, find(lines[1], oy, y1 - EDGE) + 1);
			m = Math.max(0, find(lines[2], oz, z0 + EDGE));
			n = Math.min(nz, find(lines[2], oz, z1 - EDGE) + 1);
		} else if (axis == 1) {
			a = lines[1];
			oa = oy;
			lo = y0;
			hi = y1;
			k = Math.max(0, find(lines[0], ox, x0 + EDGE));
			l = Math.min(nx, find(lines[0], ox, x1 - EDGE) + 1);
			m = Math.max(0, find(lines[2], oz, z0 + EDGE));
			n = Math.min(nz, find(lines[2], oz, z1 - EDGE) + 1);
		} else {
			a = lines[2];
			oa = oz;
			lo = z0;
			hi = z1;
			k = Math.max(0, find(lines[0], ox, x0 + EDGE));
			l = Math.min(nx, find(lines[0], ox, x1 - EDGE) + 1);
			m = Math.max(0, find(lines[1], oy, y0 + EDGE));
			n = Math.min(ny, find(lines[1], oy, y1 - EDGE) + 1);
		}
		if (k >= l || m >= n) return d;
		if (d > 0.0) {
			int size = a.length - 1;
			for (int p = find(a, oa, hi - EDGE) + 1; p < size; p++) {
				if (layer(axis, p, k, l, m, n)) {
					double g = a[p] + oa - hi;
					if (g >= -EDGE) d = Math.min(d, g);
					return d;
				}
			}
		} else {
			for (int p = find(a, oa, lo + EDGE) - 1; p >= 0; p--) {
				if (layer(axis, p, k, l, m, n)) {
					double g = a[p + 1] + oa - lo;
					if (g <= EDGE) d = Math.max(d, g);
					return d;
				}
			}
		}
		return d;
	}

	private boolean layer(int axis, int p, int k, int l, int m, int n) {
		for (int q = k; q < l; q++) {
			for (int r = m; r < n; r++) {
				int c = axis == 0 ? (p * ny + q) * nz + r : axis == 1 ? (q * ny + p) * nz + r : (q * ny + r) * nz + p;
				if (cells[c]) return true;
			}
		}
		return false;
	}

	/** Number of grid lines at or below the value, less one. */
	private static int find(double[] a, double o, double v) {
		int i = 0;
		while (i < a.length && !(v < a[i] + o)) i++;
		return i - 1;
	}

	/** Records whether an answer depended on anything but the state. */
	static final class Probe {
		boolean asked;
		final BlockPos place = new Place();
		final BlockGetter world = new World();
		final EntityCollisionContext body = new Body();

		Probe() {
			asked = false;
		}

		private final class Place extends BlockPos {
			Place() {
				super(0, 0, 0);
			}

			@Override
			public int getX() {
				asked = true;
				return 0;
			}

			@Override
			public int getY() {
				asked = true;
				return 0;
			}

			@Override
			public int getZ() {
				asked = true;
				return 0;
			}
		}

		private final class World implements BlockGetter {
			@Override
			public BlockEntity getBlockEntity(BlockPos pos) {
				asked = true;
				return null;
			}

			@Override
			public BlockState getBlockState(BlockPos pos) {
				asked = true;
				return Blocks.AIR.defaultBlockState();
			}

			@Override
			public FluidState getFluidState(BlockPos pos) {
				asked = true;
				return Fluids.EMPTY.defaultFluidState();
			}

			@Override
			public int getHeight() {
				asked = true;
				return 256;
			}

			@Override
			public int getMinY() {
				asked = true;
				return 0;
			}
		}

		private final class Body extends EntityCollisionContext {
			Body() {
				super(false, false, -Double.MAX_VALUE, ItemStack.EMPTY, false, null);
			}

			@Override
			public boolean isHoldingItem(Item item) {
				asked = true;
				return false;
			}

			@Override
			public boolean alwaysCollideWithFluid() {
				asked = true;
				return false;
			}

			@Override
			public boolean canStandOnFluid(FluidState above, FluidState fluid) {
				asked = true;
				return false;
			}

			@Override
			public boolean isDescending() {
				asked = true;
				return false;
			}

			@Override
			public boolean isAbove(VoxelShape shape, BlockPos pos, boolean otherwise) {
				asked = true;
				return otherwise;
			}

			@Override
			public Entity getEntity() {
				asked = true;
				return null;
			}

			@Override
			public boolean isPlacement() {
				asked = true;
				return false;
			}
		}
	}
}
