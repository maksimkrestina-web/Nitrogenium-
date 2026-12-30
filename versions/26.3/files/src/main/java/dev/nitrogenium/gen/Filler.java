package dev.nitrogenium.gen;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

import java.util.Arrays;
import java.util.function.Predicate;

/** Decides what is rock, what is hollow and what holds water. One per thread, so that nothing has to be made anew. */
final class Filler {
	private static final BlockState AIR = Blocks.AIR.defaultBlockState();

	private final Engine engine;
	private final Kinds all;
	private final Corner[][] corners;
	/** room for a column of each grid */
	private final Column[] columns;
	final Cell cell;
	private final float[] range = new float[2], values;
	private boolean exact;
	/** the open water of every height; it does not depend on the place */
	private final BlockState[] sea;
	private final byte[] seas;
	private Aquifer.FluidPicker known;
	/** the blocks of the chunk: columns from below, x before z */
	final byte[] kinds;
	/** the highest block of every column that is not air, counted from the lowest; -1: there is none */
	final int[] high = new int[256];
	/** the layers of the cell that hold the same all over, or -1 */
	private final int[] layer;
	private int x0, z0;

	private Water water;
	/** what the buildings near do to the cell */
	private Beardifier near;
	private BlockState last;
	private int lastKind;
	/** some liquid of this chunk has to be looked at again */
	boolean moving;

	Filler(Engine e) {
		engine = e;
		all = e.kinds;
		columns = new Column[e.grids.length];
		for (int i = 0; i < columns.length; i++) columns[i] = new Column(e, e.grids[i]);
		int n = 16 / e.cellW + 1;
		corners = new Corner[n][n];
		for (Corner[] r : corners) for (int i = 0; i < n; i++) r[i] = new Corner(e, columns);
		cell = new Cell(e.cellW, e.cellH);
		values = new float[e.cellW * e.cellW * e.cellH];
		sea = new BlockState[e.height];
		seas = new byte[e.height];
		kinds = new byte[e.height << 8];
		layer = new int[e.cellH];
	}

	private void open(Aquifer.FluidPicker open) {
		if (known == open) return;
		for (int i = 0; i < sea.length; i++) {
			sea[i] = open.computeFluid(0, engine.minY + i, 0).at(engine.minY + i);
			seas[i] = (byte) all.of(sea[i]);
		}
		known = open;
	}

	/** null for the water: only the open one; null for the beard: no buildings near. */
	void fill(int x0, int z0, Water water, Aquifer.FluidPicker open, Beard beard) {
		Engine e = engine;
		int w = e.cellW, h = e.cellH, n = 16 / w;
		this.x0 = x0;
		this.z0 = z0;
		this.water = water;
		open(open);
		Arrays.fill(kinds, (byte) Kinds.AIR);
		Arrays.fill(high, -1);
		moving = false;
		for (Column k : columns) k.beard = e.built ? beard : null;
		for (int q = 0; q <= n; q++) for (int r = 0; r <= n; r++) corners[q][r].open(x0 + q * w, z0 + r * w, false);
		Cell c = cell;
		for (int q = 0; q < n; q++) {
			for (int r = 0; r < n; r++) {
				at(q, r);
				int rock = -1; // top of the solid cells that have not been written yet
				for (int t = e.cellsY - 1; t >= 0; t--) {
					c.level = t;
					c.y = e.minY + t * h;
					exact = false;
					Beardifier around = beard == null || !e.bearded && !e.built ? null : beard.in(c);
					near = e.bearded ? around : null;
					c.spot.near = around;
					boolean solid = false, hollow = false;
					if (near == null) {
						e.density.range(c, range);
						solid = range[0] > 0.0F;
						hollow = range[1] < 0.0F;
					}
					if (solid) {
						if (rock < 0) rock = t + 1;
						continue;
					}
					if (rock >= 0) {
						rock((t + 1) * h, rock * h);
						rock = -1;
					}
					if (hollow) hollow();
					else mixed();
				}
				if (rock >= 0) rock(0, rock * h);
			}
		}
		this.water = null;
		forget();
	}

	/** No buildings from here on. */
	private void forget() {
		near = cell.spot.near = null;
		for (Column k : columns) k.beard = null;
	}

	/** Moves the cell to a column of the grid. */
	private void at(int q, int r) {
		Cell c = cell;
		c.x = x0 + q * c.w;
		c.z = z0 + r * c.w;
		c.a = corners[q][r];
		c.b = corners[q + 1][r];
		c.c = corners[q][r + 1];
		c.d = corners[q + 1][r + 1];
	}

	/** For the cell that holds a block of the chunk that was filled last; heights counted from the lowest. */
	Cell at(int x, int y, int z) {
		Cell c = cell;
		at(x / c.w, z / c.w);
		c.level = y / c.h;
		c.y = engine.minY + c.level * c.h;
		return c;
	}

	private int kind(BlockState s) {
		if (s == last) return lastKind;
		lastKind = all.of(s);
		last = s;
		return lastKind;
	}

	/** What stands in the open at a height counted from the lowest. */
	BlockState open(int y) {
		return sea[y];
	}

	/** Every column of the cell, from one height up to another. */
	private void rock(int from, int to) {
		Cell c = cell;
		for (int x = c.x - x0, xe = x + c.w; x < xe; x++) {
			for (int z = c.z - z0, ze = z + c.w; z < ze; z++) {
				int k = x << 4 | z, i = k * engine.height;
				Arrays.fill(kinds, i + from, i + to, (byte) Kinds.ROCK);
				if (high[k] < to - 1) high[k] = to - 1;
			}
		}
	}

	/** What a hollow holds in every layer of the cell; false if some layer has to be asked block by block. */
	private boolean layers() {
		Cell c = cell;
		int low = c.y - engine.minY, w = c.w;
		boolean whole = true;
		Aquifer.FluidStatus one = null;
		if (water != null && c.y <= water.calm && !sea[low + c.h - 1].is(Blocks.LAVA)) one = water.one(c.x, c.y, c.z, c.x + w - 1, c.y + c.h - 1, c.z + w - 1);
		for (int k = c.h - 1; k >= 0; k--) {
			int i = low + k, y = c.y + k;
			if (water == null || y > water.calm || sea[i].is(Blocks.LAVA)) {
				layer[k] = seas[i] & 255;
				continue;
			}
			layer[k] = -1;
			if (one != null) {
				BlockState s = one.at(y);
				if (!s.is(Blocks.WATER) || i > 0 && !sea[i - 1].is(Blocks.LAVA)) layer[k] = kind(s);
			}
			whole &= layer[k] >= 0;
		}
		return whole;
	}

	/** No rock in the whole cell. */
	private void hollow() {
		Cell c = cell;
		int low = c.y - engine.minY, h = c.h;
		boolean whole = layers();
		if (whole) {
			boolean any = false;
			for (int k = 0; k < h && !any; k++) any = layer[k] != Kinds.AIR;
			if (!any) return;
		}
		int n = 0;
		for (int x = 0; x < c.w; x++) {
			for (int z = 0; z < c.w; z++, n += h) {
				int q = c.x - x0 + x << 4 | c.z - z0 + z, i = q * engine.height + low;
				for (int k = h - 1; k >= 0; k--) {
					int s = layer[k];
					if (s < 0) s = ask(c.x + x, c.y + k, c.z + z, -1.0, this, n + k);
					if (s == Kinds.AIR) continue;
					kinds[i + k] = (byte) s;
					if (high[q] < low + k) high[q] = low + k;
				}
			}
		}
	}

	private int ask(int x, int y, int z, double density, Filler cell, int index) {
		BlockState s = water.at(x, y, z, density, cell, index);
		if (s == null) return Kinds.ROCK;
		if (s == AIR) return Kinds.AIR;
		int k = kind(s);
		if (!water.flows() || !all.fluid[k]) return k;
		moving = true;
		return k + 1;
	}

	/** Rock and hollows: every block on its own. */
	private void mixed() {
		Cell c = cell;
		int low = c.y - engine.minY, h = c.h, n = 0;
		density(0);
		layers();
		for (int x = 0; x < c.w; x++) {
			for (int z = 0; z < c.w; z++, n += h) {
				int q = c.x - x0 + x << 4 | c.z - z0 + z, i = q * engine.height + low;
				for (int k = h - 1; k >= 0; k--) {
					float d = values[n + k];
					int s;
					if (d > 0.0F) s = Kinds.ROCK;
					else if ((s = layer[k]) < 0) s = ask(c.x + x, c.y + k, c.z + z, d, null, 0);
					if (s == Kinds.AIR) continue;
					kinds[i + k] = (byte) s;
					if (high[q] < low + k) high[q] = low + k;
				}
			}
		}
	}

	/** The density of one block of the cell, exact; the whole cell is worked out at the first question. */
	double density(int i) {
		if (!exact) {
			engine.density.values(cell, values);
			if (near != null) {
				Cell c = cell;
				int k = 0;
				for (int x = 0; x < c.w; x++) for (int z = 0; z < c.w; z++) for (int y = 0; y < c.h; y++) values[k++] += near.sampleValue(SamplerContext.EMPTY_UNCACHED, c.x + x, c.y + y, c.z + z);
			}
			exact = true;
		}
		return values[i];
	}

	/**
	 * One column of the world without a chunk, for buildings that are being planned; from the lowest block up. The number
	 * of the highest block that is wanted is returned, or -1; without a place for the others nothing under it is looked at.
	 * wanted: null for everything but air.
	 */
	int column(int x, int z, Aquifer.FluidPicker open, BlockState rock, BlockState[] out, Predicate<BlockState> wanted) {
		Engine e = engine;
		int w = e.cellW, h = e.cellH, cx = Math.floorDiv(x, w) * w, cz = Math.floorDiv(z, w) * w, dx = x - cx, dz = z - cz, top = -1;
		open(open);
		Cell c = cell;
		c.x = cx;
		c.z = cz;
		forget();
		c.a = corners[0][0].open(cx, cz, false);
		c.b = corners[1][0].open(cx + w, cz, false);
		c.c = corners[0][1].open(cx, cz + w, false);
		c.d = corners[1][1].open(cx + w, cz + w, false);
		water = null;
		for (int t = e.cellsY - 1; t >= 0; t--) {
			c.level = t;
			c.y = e.minY + t * h;
			exact = false;
			e.density.range(c, range);
			boolean hollow = range[1] < 0.0F, solid = range[0] > 0.0F;
			for (int k = h - 1; k >= 0; k--) {
				int i = t * h + k, n = (dx * w + dz) * h + k;
				BlockState s = rock;
				if (!solid) {
					double d = hollow ? -1.0 : density(n);
					if (!(d > 0.0)) {
						if (e.wells == null) {
							s = sea[i];
						} else {
							if (water == null) water = new Water(e, x, z, x, z, open);
							BlockState a = water.at(x, c.y + k, z, d, hollow ? this : null, n);
							if (a != null) s = a;
						}
					}
				}
				if (out != null) out[i] = s;
				if (top < 0 && (wanted == null ? s != AIR : wanted.test(s))) {
					top = i;
					if (out == null) {
						water = null;
						return top;
					}
				}
			}
		}
		water = null;
		return top;
	}
}
