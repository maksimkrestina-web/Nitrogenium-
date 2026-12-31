package dev.nitrogenium.gen;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * Water and lava under the ground. Every sixteen by twelve by sixteen blocks have a middle with a level and a liquid of
 * its own; a hollow takes the ones of the nearest middle, and where two of them meet a wall may stand between.
 */
public final class Water implements Aquifer {
	/** liquid may start to flow where the second middle is hardly farther than the first */
	private static final double FLOWS = likeness(10 * 10, 12 * 12);
	/** where the ground is looked at before a middle gets its level, in chunks; the first is its own */
	private static final int[] AROUND = {0, 0, -2, -1, -1, -1, 0, -1, 1, -1, -3, 0, -2, 0, -1, 0, 1, 0, -2, 1, -1, 1, 0, 1, 1, 1};

	private final Engine engine;
	private final FluidPicker open;
	private final int gridX, gridY, gridZ, sizeX, sizeZ;
	/** above this height only the open water counts */
	final int calm;
	private final Wells.Column[] wells;
	/** what is known about the twelve middles around a place: 0 nothing yet, 1 they differ, 2 all are the same */
	private final byte[] alike;
	private final Spot spot = new Spot(), aside = new Spot();
	private boolean flows;
	private double wall;

	public Water(Engine engine, int chunkX, int chunkZ, int quarterX, int quarterZ, int quarters, FluidPicker open) {
		this.engine = engine;
		this.open = open;
		int x0 = chunkX << 4, z0 = chunkZ << 4;
		gridX = x0 - 5 >> 4;
		gridZ = z0 - 5 >> 4;
		int x1 = (x0 + 15 - 5 >> 4) + 1, z1 = (z0 + 15 - 5 >> 4) + 1;
		sizeX = x1 - gridX + 1;
		sizeZ = z1 - gridZ + 1;
		gridY = engine.wells.gridY;
		wells = new Wells.Column[sizeX * sizeZ];
		alike = new byte[(sizeX - 1) * (sizeZ - 1) * engine.wells.rows];
		spot.areaX = aside.areaX = quarterX;
		spot.areaZ = aside.areaZ = quarterZ;
		spot.wide = aside.wide = quarters;
		int top = Integer.MIN_VALUE;
		for (int z = gridZ << 4; z <= (z1 << 4) + 9; z += 4) for (int x = gridX << 4; x <= (x1 << 4) + 9; x += 4) top = Math.max(top, engine.ground(x >> 2, z >> 2));
		calm = (Math.floorDiv(top + 8 + 12, 12) + 1) * 12 + 11 - 1;
	}

	private Wells.Column well(int x, int z) {
		int i = z * sizeX + x;
		Wells.Column c = wells[i];
		if (c == null) wells[i] = c = engine.wells.at(x + gridX, z + gridZ);
		return c;
	}

	/**
	 * The one liquid of a place whose twelve middles all hold the same; null if they do not. Then walls do not count.
	 */
	private FluidStatus one(int gx, int gy, int gz) {
		int i = (gy * (sizeZ - 1) + gz) * (sizeX - 1) + gx;
		byte k = alike[i];
		if (k == 0) {
			FluidStatus s = status(well(gx, gz), gy);
			k = 2;
			search:
			for (int a = 0; a <= 1; a++) for (int c = 0; c <= 1; c++) for (int b = -1; b <= 1; b++) {
				if (!same(s, status(well(gx + a, gz + c), gy + b))) {
					k = 1;
					break search;
				}
			}
			alike[i] = k;
		}
		return k == 2 ? status(well(gx, gz), gy) : null;
	}

	/** The one liquid of all blocks between two corners, if there is one; null if every block has to be asked. */
	FluidStatus one(int x0, int y0, int z0, int x1, int y1, int z1) {
		FluidStatus s = null;
		for (int gy = Math.floorDiv(y0 + 1, 12); gy <= Math.floorDiv(y1 + 1, 12); gy++) {
			for (int gz = z0 - 5 >> 4; gz <= z1 - 5 >> 4; gz++) {
				for (int gx = x0 - 5 >> 4; gx <= x1 - 5 >> 4; gx++) {
					FluidStatus t = one(gx - gridX, gy - gridY, gz - gridZ);
					if (t == null || s != null && !same(s, t)) return null;
					s = t;
				}
			}
		}
		return s;
	}

	/** The game's liquids of that time cannot be compared by themselves. */
	private static boolean same(FluidStatus a, FluidStatus b) {
		return a == b || a.fluidLevel == b.fluidLevel && a.fluidType == b.fluidType;
	}

	/** This version of the game lets a liquid start to flow wherever two middles are about as far, even if both hold the same. */
	boolean restless(int x, int y, int z) {
		int gx = (x - 5 >> 4) - gridX, gy = Math.floorDiv(y + 1, 12) - gridY, gz = (z - 5 >> 4) - gridZ, d0 = Integer.MAX_VALUE, d1 = d0;
		for (int a = 0; a <= 1; a++) {
			for (int c = 0; c <= 1; c++) {
				Wells.Column w = well(gx + a, gz + c);
				for (int k = gy - 1; k <= gy + 1; k++) {
					int dx = w.x[k] - x, dy = w.y[k] - y, dz = w.z[k] - z, d = dx * dx + dy * dy + dz * dz;
					if (d0 >= d) {
						d1 = d0;
						d0 = d;
					} else if (d1 >= d) {
						d1 = d;
					}
				}
			}
		}
		return likeness(d0, d1) >= FLOWS;
	}

	private static double likeness(int near, int far) {
		return 1.0 - (far - near) / 25.0;
	}

	@Override
	public BlockState computeSubstance(DensityFunction.FunctionContext at, double density) {
		return at(at.blockX(), at.blockY(), at.blockZ(), density, null, 0);
	}

	@Override
	public boolean shouldScheduleFluidUpdate() {
		return flows;
	}

	/** null: rock. A cell that is known to be hollow gives its density only when a wall has to be weighed against it. */
	BlockState at(int x, int y, int z, double density, Filler cell, int index) {
		flows = false;
		if (density > 0.0) return null;
		FluidStatus sea = open.computeFluid(x, y, z);
		if (sea.at(y).is(Blocks.LAVA)) return Blocks.LAVA.defaultBlockState();
		if (y > calm) {
			BlockState r = sea.at(y);
			flows = !r.getFluidState().isEmpty() && restless(x, y, z);
			return r;
		}
		int gx = (x - 5 >> 4) - gridX, gy = Math.floorDiv(y + 1, 12) - gridY, gz = (z - 5 >> 4) - gridZ;
		int d0 = Integer.MAX_VALUE, d1 = d0, d2 = d0, d3 = d0, i0 = 0, i1 = 0, i2 = 0, i3 = 0;
		for (int a = 0; a <= 1; a++) {
			Wells.Column p = well(gx + a, gz), q = well(gx + a, gz + 1);
			for (int b = -1; b <= 1; b++) {
				int k = gy + b;
				for (int c = 0; c <= 1; c++) {
					Wells.Column w = c == 0 ? p : q;
					int i = k << 2 | a << 1 | c, dx = w.x[k] - x, dy = w.y[k] - y, dz = w.z[k] - z, d = dx * dx + dy * dy + dz * dz;
					if (d0 >= d) {
						i3 = i2;
						i2 = i1;
						i1 = i0;
						i0 = i;
						d3 = d2;
						d2 = d1;
						d1 = d0;
						d0 = d;
					} else if (d1 >= d) {
						i3 = i2;
						i2 = i1;
						i1 = i;
						d3 = d2;
						d2 = d1;
						d1 = d;
					} else if (d2 >= d) {
						i3 = i2;
						i2 = i;
						d3 = d2;
						d2 = d;
					} else if (d3 >= d) {
						i3 = i;
						d3 = d;
					}
				}
			}
		}
		FluidStatus s0 = status(gx, gz, i0);
		double like = likeness(d0, d1);
		BlockState r = s0.at(y);
		if (like <= 0.0) {
			flows = like >= FLOWS;
			return r;
		}
		if (r.is(Blocks.WATER) && open.computeFluid(x, y - 1, z).at(y - 1).is(Blocks.LAVA)) {
			flows = true;
			return r;
		}
		if (cell != null) density = cell.density(index);
		wall = Double.NaN;
		Spot at = spot.to(x, y, z);
		FluidStatus s1 = status(gx, gz, i1);
		if (density + like * pressure(at, s0, s1) > 0.0) return null;
		FluidStatus s2 = status(gx, gz, i2);
		double far = likeness(d0, d2);
		if (far > 0.0 && density + like * far * pressure(at, s0, s2) > 0.0) return null;
		double second = likeness(d1, d2);
		if (second > 0.0 && density + like * second * pressure(at, s1, s2) > 0.0) return null;
		flows = true;
		return r;
	}

	/** How firmly a wall stands between two liquids. */
	private double pressure(Spot at, FluidStatus a, FluidStatus b) {
		int y = at.y;
		BlockState p = a.at(y), q = b.at(y);
		if (p.is(Blocks.LAVA) && q.is(Blocks.WATER) || p.is(Blocks.WATER) && q.is(Blocks.LAVA)) return 2.0;
		int gap = Math.abs(a.fluidLevel - b.fluidLevel);
		if (gap == 0) return 0.0;
		double middle = 0.5 * (a.fluidLevel + b.fluidLevel), up = y + 0.5 - middle, in = gap / 2.0 - Math.abs(up), w;
		if (up > 0.0) {
			double v = 0.0 + in;
			w = v > 0.0 ? v / 1.5 : v / 2.5;
		} else {
			double v = 3.0 + in;
			w = v > 0.0 ? v / 3.0 : v / 10.0;
		}
		double n = 0.0;
		if (!(w < -2.0) && !(w > 2.0)) {
			if (Double.isNaN(wall)) wall = engine.barrier.at(at);
			n = wall;
		}
		return 2.0 * (n + w);
	}

	/** i: row, then the step in x and in z. */
	private FluidStatus status(int gx, int gz, int i) {
		return status(well(gx + (i >> 1 & 1), gz + (i & 1)), i >> 2);
	}

	private FluidStatus status(Wells.Column w, int k) {
		int x = w.x[k], z = w.z[k];
		FluidStatus[] all = aside.to(x, 0, z).rounded() ? w.rounded : w.plain;
		FluidStatus s = all[k];
		if (s == null) all[k] = s = level(x, w.y[k], z);
		return s;
	}

	private FluidStatus level(int x, int y, int z) {
		FluidStatus sea = open.computeFluid(x, y, z);
		int least = Integer.MAX_VALUE, above = y + 12, below = y - 12;
		boolean under = false;
		for (int k = 0; k < AROUND.length; k += 2) {
			int px = x + (AROUND[k] << 4), pz = z + (AROUND[k + 1] << 4), g = engine.ground(px >> 2, pz >> 2), top = g + 8;
			boolean own = k == 0;
			if (own && below > top) return sea;
			boolean reaches = above > top;
			if (reaches || own) {
				FluidStatus s = open.computeFluid(px, top, pz);
				if (!s.at(top).isAir()) {
					if (own) under = true;
					if (reaches) return s;
				}
			}
			least = Math.min(least, g);
		}
		int level = level(x, y, z, sea, least, under);
		return new FluidStatus(level, liquid(x, y, z, sea, level));
	}

	private int level(int x, int y, int z, FluidStatus sea, int least, boolean under) {
		Spot at = aside.to(x, y, z);
		double some, full;
		if (engine.erosion.at(at) < -0.225F && engine.depth.at(at) > 0.9F) { // the deep dark is dry
			some = full = -1.0;
		} else {
			double close = under ? Num.clampedMap(least + 8 - y, 0.0, 64.0, 1.0, 0.0) : 0.0;
			double v = Num.clamp(engine.flooded.at(at), -1.0, 1.0);
			full = v - Num.map(close, 1.0, 0.0, -0.3, 0.8);
			some = v - Num.map(close, 1.0, 0.0, -0.8, 0.4);
		}
		if (full > 0.0) return sea.fluidLevel;
		if (!(some > 0.0)) return DimensionType.WAY_BELOW_MIN_Y;
		int floor = Math.floorDiv(y, 40);
		double d = engine.spread.at(aside.to(Math.floorDiv(x, 16), floor, Math.floorDiv(z, 16))) * 10.0;
		return Math.min(least, floor * 40 + 20 + Num.floor(d / 3) * 3);
	}

	private BlockState liquid(int x, int y, int z, FluidStatus sea, int level) {
		BlockState s = sea.fluidType;
		if (level <= -10 && level != DimensionType.WAY_BELOW_MIN_Y && s != Blocks.LAVA.defaultBlockState()) {
			double d = engine.lava.at(aside.to(Math.floorDiv(x, 64), Math.floorDiv(y, 40), Math.floorDiv(z, 64)));
			if (Math.abs(d) > 0.3) return Blocks.LAVA.defaultBlockState();
		}
		return s;
	}
}
