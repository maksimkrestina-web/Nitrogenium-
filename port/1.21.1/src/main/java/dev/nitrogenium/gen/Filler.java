package dev.nitrogenium.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;

import java.util.Arrays;

/** Fills a chunk with rock, hollows, water and veins of ore. One per thread, so that nothing has to be made anew. */
public final class Filler {
	private static final BlockState AIR = Blocks.AIR.defaultBlockState();

	private final Engine engine;
	private final Corner[][] corners;
	private final Column column;
	private final Cell cell;
	private final double[] range = new double[2], values, veins, buried;
	private boolean exact, veined;
	/** the open water of every height, if it does not depend on the place */
	private final BlockState[] sea;
	/** what stands where: 0 is air, 1 the rock; the order of the game's sections */
	private final byte[] kinds;
	private BlockState[] states = new BlockState[16];
	private int count;

	private Water water;
	private Aquifer.FluidPicker open;
	private Beard beard;
	/** what of it reaches the cell */
	private DensityFunction near;
	private final Spot spot = new Spot();
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

	Filler(Engine e) {
		engine = e;
		column = new Column(e);
		int n = 16 / e.cellW + 1;
		corners = new Corner[n][n];
		for (Corner[] r : corners) for (int i = 0; i < n; i++) r[i] = new Corner(e, column);
		cell = new Cell(e.cellW, e.cellH);
		int size = e.cellW * e.cellW * e.cellH;
		values = new double[size];
		veins = new double[size];
		buried = new double[size];
		sea = new BlockState[e.height];
		kinds = new byte[e.height << 8];
	}

	/** null for the beard: no buildings near. */
	public void fill(ChunkAccess chunk, Water water, Aquifer.FluidPicker open, Beard beard) {
		Engine e = engine;
		int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ(), w = e.cellW, h = e.cellH, n = 16 / w;
		this.water = water;
		this.open = open;
		this.beard = beard;
		column.beard = e.bearded ? beard : null;
		cell.spot.areaX = spot.areaX = x0 >> 2;
		cell.spot.areaZ = spot.areaZ = z0 >> 2;
		cell.spot.wide = spot.wide = 5;
		for (int i = 0; i < sea.length; i++) sea[i] = open.computeFluid(x0, e.minY + i, z0).at(e.minY + i);
		Arrays.fill(kinds, (byte) 0);
		states[0] = AIR;
		states[1] = e.settings.defaultBlock();
		count = 2;
		for (int q = 0; q <= n; q++) for (int r = 0; r <= n; r++) corners[q][r].open(x0 + q * w, z0 + r * w, false);
		for (int q = 0; q < n; q++) {
			for (int r = 0; r < n; r++) {
				Cell c = cell;
				c.x = x0 + q * w;
				c.z = z0 + r * w;
				c.a = corners[q][r];
				c.b = corners[q + 1][r];
				c.c = corners[q][r + 1];
				c.d = corners[q + 1][r + 1];
				for (int t = e.cellsY - 1; t >= 0; t--) {
					c.level = t;
					c.y = e.minY + t * h;
					exact = veined = false;
					near = c.spot.near = beard == null ? null : beard.in(c);
					if (near != null) {
						mixed(chunk);
						continue;
					}
					e.density.range(c, range);
					if (range[1] < 0.0) hollow(chunk);
					else if (range[0] > 0.0) solid();
					else mixed(chunk);
				}
			}
		}
		this.water = null;
		this.open = null;
		this.beard = null;
		column.beard = null;
		near = cell.spot.near = null;
		Writer.write(chunk, e, kinds, states, count);
	}

	private int kind(BlockState s) {
		for (int i = 0; i < count; i++) if (states[i] == s) return i;
		if (count == states.length) states = Arrays.copyOf(states, count * 2);
		states[count] = s;
		return count++;
	}

	private int place(int x, int y, int z) {
		return y - engine.minY << 8 | (z & 15) << 4 | x & 15;
	}

	/** One layer of the cell in one block. */
	private void layer(int y, int kind) {
		int w = cell.w;
		for (int z = 0; z < w; z++) {
			int p = place(cell.x, y, cell.z + z);
			for (int x = 0; x < w; x++) kinds[p + x] = (byte) kind;
		}
	}

	/** Where in a layer of the cell a liquid may start to flow. */
	private void restless(ChunkAccess chunk, int y) {
		Cell c = cell;
		for (int x = c.x; x < c.x + c.w; x++) for (int z = c.z; z < c.z + c.w; z++) if (water.restless(x, y, z)) chunk.markPosForPostprocessing(pos.set(x, y, z));
	}

	/** No rock in the whole cell. */
	private void hollow(ChunkAccess chunk) {
		Cell c = cell;
		int w = c.w;
		Aquifer.FluidStatus one = null;
		if (water != null && c.y <= water.calm && !sea[c.y + c.h - 1 - engine.minY].is(Blocks.LAVA)) one = water.one(c.x, c.y, c.z, c.x + w - 1, c.y + c.h - 1, c.z + w - 1);
		for (int y = c.y + c.h - 1; y >= c.y; y--) {
			BlockState s = sea[y - engine.minY];
			if (water == null || y > water.calm || s.is(Blocks.LAVA)) {
				if (s != AIR) {
					layer(y, kind(s));
					if (water != null && !s.is(Blocks.LAVA) && !s.getFluidState().isEmpty()) restless(chunk, y);
				}
				continue;
			}
			if (one != null) {
				s = one.at(y);
				if (!s.is(Blocks.WATER) || y > engine.minY && !sea[y - 1 - engine.minY].is(Blocks.LAVA)) {
					if (s != AIR) {
						layer(y, kind(s));
						if (!s.getFluidState().isEmpty()) restless(chunk, y);
					}
					continue;
				}
			}
			int i = (c.y + c.h - 1 - y) * w * w;
			for (int x = c.x; x < c.x + w; x++) for (int z = c.z; z < c.z + w; z++) put(chunk, x, y, z, water.at(x, y, z, -1.0, this, i), i++);
		}
	}

	/** Nothing but rock, perhaps with a vein in it. */
	private void solid() {
		Cell c = cell;
		for (int y = c.y + c.h - 1; y >= c.y; y--) layer(y, 1);
		if (engine.toggle == null || c.y > Veins.TOP || c.y + c.h <= Veins.BOTTOM) return;
		engine.toggle.range(c, range);
		if (Math.max(Math.abs(range[0]), Math.abs(range[1])) < Veins.LEAST - 1.0E-6) return;
		int w = c.w, i = 0;
		for (int y = c.y + c.h - 1; y >= c.y; y--) {
			for (int x = c.x; x < c.x + w; x++) {
				for (int z = c.z; z < c.z + w; z++) {
					BlockState s = vein(x, y, z, i++);
					if (s != null) kinds[place(x, y, z)] = (byte) kind(s);
				}
			}
		}
	}

	/** Rock and hollows: every block on its own. */
	private void mixed(ChunkAccess chunk) {
		Cell c = cell;
		int w = c.w, i = 0;
		density(0);
		Aquifer.FluidStatus one = water == null || c.y > water.calm ? null : water.one(c.x, c.y, c.z, c.x + w - 1, c.y + c.h - 1, c.z + w - 1);
		for (int y = c.y + c.h - 1; y >= c.y; y--) {
			BlockState open = sea[y - engine.minY], plain = null;
			if (water == null || y > water.calm || open.is(Blocks.LAVA)) {
				plain = open;
			} else if (one != null) {
				plain = one.at(y);
				if (plain.is(Blocks.WATER) && (y == engine.minY || sea[y - 1 - engine.minY].is(Blocks.LAVA))) plain = null;
			}
			boolean wet = water != null && !open.is(Blocks.LAVA) && plain != null && !plain.getFluidState().isEmpty();
			for (int x = c.x; x < c.x + w; x++) {
				for (int z = c.z; z < c.z + w; z++, i++) {
					double d = values[i];
					if (!(d > 0.0) && plain != null) {
						if (plain != AIR) kinds[place(x, y, z)] = (byte) kind(plain);
						if (wet && water.restless(x, y, z)) chunk.markPosForPostprocessing(pos.set(x, y, z));
					} else {
						put(chunk, x, y, z, d > 0.0 ? null : water.at(x, y, z, d, null, 0), i);
					}
				}
			}
		}
	}

	private void put(ChunkAccess chunk, int x, int y, int z, BlockState s, int i) {
		if (s == null) {
			s = vein(x, y, z, i);
			kinds[place(x, y, z)] = s == null ? 1 : (byte) kind(s);
			return;
		}
		if (s == AIR) return;
		kinds[place(x, y, z)] = (byte) kind(s);
		if (water != null && water.shouldScheduleFluidUpdate() && !s.getFluidState().isEmpty()) chunk.markPosForPostprocessing(pos.set(x, y, z));
	}

	/** The density of one block of the cell, exact; the whole cell is worked out at the first question. */
	double density(int i) {
		if (!exact) {
			engine.density.values(cell, values);
			if (near != null) {
				Cell c = cell;
				int k = 0;
				for (int y = c.y + c.h - 1; y >= c.y; y--) for (int x = 0; x < c.w; x++) for (int z = 0; z < c.w; z++) values[k++] += near.compute(spot.to(c.x + x, y, c.z + z));
			}
			exact = true;
		}
		return values[i];
	}

	private BlockState vein(int x, int y, int z, int i) {
		if (engine.toggle == null || y > Veins.TOP || y < Veins.BOTTOM) return null;
		if (!veined) {
			engine.toggle.all(cell, veins);
			veined = true;
		}
		double d = veins[i], e = Math.abs(d);
		boolean copper = d > 0.0;
		int up = (copper ? Veins.COPPER_TOP : Veins.IRON_TOP) - y, down = y - (copper ? Veins.COPPER_BOTTOM : Veins.IRON_BOTTOM);
		if (up < 0 || down < 0 || e + Num.clampedMap(Math.min(up, down), 0.0, 20.0, -0.2, 0.0) < Veins.LEAST) return null;
		RandomSource r = engine.random.oreRandom().at(x, y, z);
		Cell c = cell;
		int cx = x - c.x, cy = y - c.y, cz = z - c.z;
		if (r.nextFloat() > 0.7F || engine.ridged.one(c, cx, cy, cz) >= 0.0) return null;
		double rich = Num.clampedMap(e, 0.4F, 0.6F, 0.1F, 0.3F);
		if (r.nextFloat() < rich && engine.gap.one(c, cx, cy, cz) > -0.3F) return r.nextFloat() < 0.02F ? Veins.raw(copper) : Veins.ore(copper);
		return Veins.filler(copper);
	}

	/**
	 * One column of blocks from above, without a chunk: the height of the ground for buildings that are being planned.
	 * With a predicate the search ends at the first block that fits; its height above is returned, or least if none does.
	 */
	public int column(int x, int z, Aquifer.FluidPicker open, BlockState[] all, java.util.function.Predicate<BlockState> wanted, int least) {
		Engine e = engine;
		int w = e.cellW, h = e.cellH, x0 = Math.floorDiv(x, w) * w, z0 = Math.floorDiv(z, w) * w;
		Cell c = cell;
		c.x = x0;
		c.z = z0;
		cell.spot.areaX = spot.areaX = x0 >> 2;
		cell.spot.areaZ = spot.areaZ = z0 >> 2;
		cell.spot.wide = spot.wide = (w >> 2) + 1;
		// nothing is known of buildings yet
		beard = null;
		column.beard = null;
		near = c.spot.near = null;
		c.a = corners[0][0].open(x0, z0, true);
		c.b = corners[1][0].open(x0 + w, z0, true);
		c.c = corners[0][1].open(x0, z0 + w, true);
		c.d = corners[1][1].open(x0 + w, z0 + w, true);
		water = null;
		BlockState rock = e.settings.defaultBlock();
		int dx = x - x0, dz = z - z0;
		for (int t = e.cellsY - 1; t >= 0; t--) {
			c.level = t;
			c.y = e.minY + t * h;
			exact = veined = false;
			e.density.range(c, range);
			boolean hollow = range[1] < 0.0, solid = range[0] > 0.0;
			for (int k = h - 1; k >= 0; k--) {
				int y = c.y + k, i = ((h - 1 - k) * w + dx) * w + dz;
				BlockState s = null;
				if (!solid) {
					double d = hollow ? -1.0 : density(i);
					if (!(d > 0.0)) {
						if (e.barrier == null) {
							s = open.computeFluid(x, y, z).at(y);
						} else {
							if (water == null) water = new Water(e, x0 >> 4, z0 >> 4, x0 >> 2, z0 >> 2, (w >> 2) + 1, open);
							s = water.at(x, y, z, d, hollow ? this : null, i);
						}
					}
				}
				if (s == null) s = vein(x, y, z, i);
				if (s == null) s = rock;
				if (all != null) all[y - e.minY] = s;
				if (wanted != null && wanted.test(s)) {
					water = null;
					return y + 1;
				}
			}
		}
		water = null;
		return least;
	}
}
