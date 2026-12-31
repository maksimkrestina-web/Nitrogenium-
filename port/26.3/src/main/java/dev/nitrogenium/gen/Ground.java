package dev.nitrogenium.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.BlockColumn;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.MaterialSystem;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;

import java.util.Arrays;
import java.util.BitSet;

/**
 * Grass, sand, deepslate, ore and the rest of what the rock is made of, caves cut out of it, and all of it put into the
 * chunk. The game's own rules decide, but they are only asked where the answer is open. One per thread.
 */
final class Ground implements BlockColumn {
	private static final BlockState AIR = Blocks.AIR.defaultBlockState(), OUTSIDE = Blocks.VOID_AIR.defaultBlockState();
	/** what is being compiled belongs to this one */
	private static final ThreadLocal<Ground> CURRENT = new ThreadLocal<>();

	static Ground current() {
		return CURRENT.get();
	}

	private final Engine engine;
	private final Rules rules;
	private final Kinds all;
	private final int minY, height, cellW, cellH;
	private final Writer writer = new Writer();
	private final Zoom zoom = new Zoom();
	private final MaterialRuleContext context;
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private final Spot spot = new Spot();
	private final float[] rough = new float[4];

	private Filler from;
	private byte[] kinds;
	/** the highest block of every column that is not air, as it is at the moment */
	private int[] high;
	private ChunkAccess chunk;
	private Water water;
	private int x0, z0, x, z, column;
	private Holder<Biome> biome;
	private int shift, shiftOf;

	/** the highest block whose biome can be asked for */
	private int roof;
	/** rules of the sections that lie in one biome, and of the others; both null: nobody has asked */
	private final Rules.Plan[] plain;
	private final Meeting[] meets;
	private RuleEvaluator[] ask = new RuleEvaluator[32], askWhole = new RuleEvaluator[32];

	/** kinds that caves are not cut out of, and that the lower height map counts: 0 not looked at in this chunk, 1 yes, 2 no */
	private final byte[] hard = new byte[256], firm = new byte[256];

	/** cells that have been looked through for ore, and a bit for every block of every column that may hold some */
	private final boolean[] looked;
	private final int[] ores;
	/** by vein and cell: which of the {@link #rows} holds how dense and how rich it is there; 0: it does not get there, or nobody asked */
	private final int[][] dense, rich;
	private float[][] rows = new float[16][];
	private int taken;
	private int[] used = new int[64];
	private int uses;
	private final int cells;
	private final float[] range = new float[2];
	/** a block is asked about on its own, not as a part of the chunk */
	private boolean alone;

	/** noises of the rules over the height of a column, sixteen blocks at a time, and for which column each piece was made */
	private float[][] wave = new float[4][];
	private long[][] waveOf = new long[4][];
	private long columns;

	/** The rules of the biomes that meet in one section. Deep in the rock they mostly say the same, and then it does not matter whose block it is. */
	private static final class Meeting {
		private final Rules.Plan[] plans;
		private final int low;
		/** rows in which all of them say the same without being asked, under dry ground and under water; -1: not looked at */
		private int dry = -1, wet = -1;

		Meeting(Rules.Plan[] plans, int low) {
			this.plans = plans;
			this.low = low;
		}

		int floor(int cover) {
			int m = 0;
			for (Rules.Plan p : plans) m = Math.max(m, p.floor(cover));
			return m;
		}

		int ceiling(int cover) {
			int m = 0;
			for (Rules.Plan p : plans) m = Math.max(m, p.ceiling(cover));
			return m;
		}

		int same(int mix) {
			boolean d = (mix & Rules.DRY) != 0;
			int r = d ? dry : wet;
			if (r >= 0) return r;
			r = 0;
			for (int i = 0; i < 16; i++) {
				short t = plans[0].table[mix][low + i];
				boolean all = t != Rules.ASK;
				for (int k = 1; k < plans.length && all; k++) all = plans[k].table[mix][low + i] == t;
				if (all) r |= 1 << i;
			}
			if (d) dry = r;
			else wet = r;
			return r;
		}
	}

	Ground(Engine e) {
		engine = e;
		rules = e.rules;
		all = e.kinds;
		minY = e.minY;
		height = e.height;
		cellW = e.cellW;
		cellH = e.cellH;
		plain = new Rules.Plan[height >> 4];
		meets = new Meeting[height >> 4];
		cells = e.cellsY;
		int n = 16 / cellW, c = n * n * cells;
		boolean veins = !rules.veins.isEmpty();
		looked = new boolean[veins ? c : 0];
		ores = new int[veins ? cells << 8 : 0];
		dense = new int[rules.veins.size()][c];
		rich = new int[rules.veins.size()][c];
		context = new MaterialRuleContext(e.random.surfaceSystem(), e.random, new DensityVolume(1, 1, 1, 0, 0, 0), e.random.samplersWithContext(SamplerContext.EMPTY_UNCACHED), p -> biome, e.span, null);
	}

	/** from: what is rock and what is not; caves: null if there are none; biomes: as the chunks have them; apart: as they come from the climate. */
	void build(ChunkAccess chunk, Filler from, CarvingMask caves, Water water, BiomeManager biomes, BiomeManager apart) {
		this.chunk = chunk;
		this.from = from;
		this.water = water;
		kinds = from.kinds;
		high = from.high;
		x0 = chunk.getPos().getMinBlockX();
		z0 = chunk.getPos().getMinBlockZ();
		Arrays.fill(hard, (byte) 0);
		Arrays.fill(firm, (byte) 0);
		if (from.moving) flow();
		int most = -1;
		for (int h : high) most = Math.max(most, h);
		open(biomes, most + 1);
		if (rules.asksGround) engine.rough(x0, z0, rough);
		MaterialSystem system = engine.random.surfaceSystem();
		for (int k = 0; k < 16; k++) {
			for (int l = 0; l < 16; l++) {
				int c = column = k << 4 | l, top = high[c];
				x = x0 + k;
				z = z0 + l;
				Holder<Biome> over = zoom.biome(zoom.at(x, minY + top + 1, z));
				if (over.is(Biomes.ERODED_BADLANDS)) {
					system.erodedBadlandsExtension(this, x, z, minY + top + 1, chunk);
					if (high[c] > roof) open(biomes, high[c] + 16);
				}
				begin(k, l);
				cover(c * height, high[c]);
				while (high[c] >= 0 && kinds[c * height + high[c]] == Kinds.AIR) high[c]--;
				if (over.is(Biomes.FROZEN_OCEAN) || over.is(Biomes.DEEP_FROZEN_OCEAN)) {
					if (!rules.asksGround) {
						engine.rough(x0, z0, rough);
						least(k, l);
					}
					system.frozenOceanExtension(context.getMinSurfaceLevel(), over.value(), this, new BlockPos.MutableBlockPos(), x, z, minY + top + 1);
				}
			}
		}
		if (caves != null) carve(caves, apart);
		write();
		close();
	}

	private void close() {
		zoom.close();
		chunk = null;
		from = null;
		water = null;
		biome = null;
		Arrays.fill(plain, null);
		Arrays.fill(meets, null);
		for (int i = 0; i < uses; i++) {
			looked[used[i]] = false;
			for (int v = 0; v < dense.length; v++) dense[v][used[i]] = rich[v][used[i]] = 0;
		}
		uses = 0;
		taken = 0;
	}

	/** Puts the blocks into the chunk, and the two heights that the steps after this one ask for. */
	private void write() {
		Heightmap floor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG), roof = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
		int most = -1;
		for (int c = 0; c < 256; c++) {
			int h = high[c], base = c * height;
			most = Math.max(most, h);
			roof.setHeight(c >> 4, c & 15, minY + h + 1);
			while (h >= 0 && !firm(kinds[base + h] & 255)) h--;
			floor.setHeight(c >> 4, c & 15, minY + h + 1);
		}
		for (int s = 0; s < height >> 4 && s << 4 <= most; s++) writer.section(chunk.getSection(chunk.getSectionIndex(minY + (s << 4))), kinds, height, s << 4, all);
	}

	private boolean firm(int k) {
		if (firm[k] == 0) firm[k] = (byte) (Heightmap.Types.OCEAN_FLOOR_WG.isOpaque().test(all.state[k]) ? 1 : 2);
		return firm[k] == 1;
	}

	private void mark(int y) {
		chunk.markPosForPostProcessing(pos.set(x, minY + y, z));
	}

	/** Liquids that may start to flow are looked at again when the chunk is done; the game notes them row after row along x. */
	private void flow() {
		for (int l = 0; l < 16; l++) {
			for (int k = 0; k < 16; k++) {
				int c = k << 4 | l, base = c * height;
				x = x0 + k;
				z = z0 + l;
				for (int y = high[c]; y >= 0; y--) {
					int n = kinds[base + y] & 255;
					if (!all.flows[n]) continue;
					kinds[base + y] = all.still[n];
					mark(y);
				}
			}
		}
	}

	private void open(BiomeManager biomes, int top) {
		roof = Math.min(top, height);
		zoom.open(biomes, x0, minY, z0, minY + roof);
		Arrays.fill(plain, null);
		Arrays.fill(meets, null);
	}

	/** Turns to the column at x and z. */
	private void begin(int k, int l) {
		context.updateXZ(x, z, high[Math.min(k + 1, 15) << 4 | l] - high[Math.max(k - 1, 0) << 4 | l], high[k << 4 | Math.min(l + 1, 15)] - high[k << 4 | Math.max(l - 1, 0)]);
		columns++;
		shiftOf = Integer.MIN_VALUE;
		if (rules.asksGround) least(k, l);
	}

	/** The rough height of the ground over this column, less what the cover may take. */
	private void least(int k, int l) {
		context.minSurfaceLevel = Num.floor(Blend.plane(rough[0], rough[1], rough[2], rough[3], 16, k, l)) + context.surfaceDepth() - 8;
		context.lastMinSurfaceLevelUpdate = context.lastUpdateXZ;
	}

	private void section(int s) {
		long m = zoom.of(s);
		if (m > 0 && (m & m - 1) == 0) {
			plain[s] = rules.of(zoom.biome(Long.numberOfTrailingZeros(m)));
			return;
		}
		int n = 0;
		Rules.Plan[] p = new Rules.Plan[zoom.kinds()];
		for (int i = 0; i < p.length; i++) if ((m >> Math.min(i, 63) & 1) != 0) p[n++] = rules.of(zoom.biome(i));
		meets[s] = new Meeting(Arrays.copyOf(p, n), s << 4);
	}

	/** Lays the cover on a column. */
	private void cover(int base, int top) {
		byte[] kinds = this.kinds;
		int cover = context.surfaceDepth(), rough = rules.asksGround ? context.getMinSurfaceLevel() - minY : Integer.MAX_VALUE;
		int above = 0, water = Integer.MIN_VALUE;
		for (int y = top; y >= 0; ) {
			int k = kinds[base + y] & 255;
			if (k == Kinds.AIR) {
				above = 0;
				water = Integer.MIN_VALUE;
				y--;
				continue;
			}
			if (k != Kinds.ROCK) {
				if (water == Integer.MIN_VALUE) water = minY + y + 1;
				y--;
				continue;
			}
			int low = y;
			while (low > 0 && kinds[base + low - 1] == Kinds.ROCK) low--;
			int dry = water == Integer.MIN_VALUE ? Rules.DRY : 0;
			while (y >= low) {
				int s = y >> 4, until = Math.max(low, s << 4), cell = y / cellH, ore = ores(cell);
				if (looked.length != 0) until = Math.max(until, cell * cellH);
				if (plain[s] == null && meets[s] == null) section(s);
				Rules.Plan p = plain[s];
				if (p == null) {
					Meeting m = meets[s];
					int end = Math.max(until, low + m.ceiling(cover));
					if (y < rough && y >= end && above >= m.floor(cover)) {
						int mix = dry | Rules.DEEP | Rules.HIGH, rows = m.same(mix), start = y;
						short[] table = m.plans[0].table[mix];
						for (; y >= end && (rows >> (y & 15) & 1) != 0; y--) {
							above++;
							int t = table[y];
							if (ore != 0 && (ore >> y - cell * cellH & 1) != 0) {
								t = ask(rules.of(zoom.biome(zoom.at(x, minY + y, z))), true, above, y - low + 1, water, y);
								if (all.fluid[t]) mark(y);
							}
							kinds[base + y] = (byte) t;
						}
						if (y != start) continue;
					}
					// block by block where biomes meet
					p = rules.of(zoom.biome(zoom.at(x, minY + y, z)));
					until = y;
				}
				int deep = p.floor(cover), high = low + p.ceiling(cover) - 1;
				while (y >= until) {
					// what is known about a block changes three times at most on the way down
					int bits = dry, end = until;
					if (y >= rough) {
						bits |= Rules.OVER;
						end = Math.max(end, rough);
					}
					if (above >= deep) bits |= Rules.DEEP;
					else end = Math.max(end, y - (deep - above) + 1);
					if (y > high) {
						bits |= Rules.HIGH;
						end = Math.max(end, high + 1);
					}
					short[] table = p.table[bits];
					for (; y >= end; y--) {
						above++;
						int t = table[y];
						boolean rich = ore != 0 && (ore >> y - cell * cellH & 1) != 0;
						if (rich || t == Rules.ASK) {
							t = ask(p, rich, above, y - low + 1, water, y);
							if (all.fluid[t]) mark(y);
						}
						kinds[base + y] = (byte) t;
					}
				}
			}
		}
	}

	/** Cuts caves out of the finished ground, column after column from above. */
	private void carve(CarvingMask caves, BiomeManager apart) {
		BitSet b = caves.mask;
		int h = caves.height, low = caves.minY - minY;
		for (int from = b.nextSetBit(0); from >= 0; ) {
			int to = b.nextClearBit(from) - 1;
			for (int c = from / h; c <= to / h; c++) cut(c, Math.max(from - c * h, 0) + low, Math.min(to - c * h, h - 1) + low, apart);
			from = b.nextSetBit(to + 1);
		}
	}

	private boolean hard(int k) {
		if (hard[k] == 0) hard[k] = (byte) (all.state[k].is(BlockTags.UNCARVABLE) ? 1 : 2);
		return hard[k] == 1;
	}

	private void cut(int c, int bottom, int top, BiomeManager apart) {
		column = c;
		x = x0 + (c >> 4);
		z = z0 + (c & 15);
		int base = c * height;
		boolean grass = false;
		for (int y = top; y >= bottom; y--) {
			int k = kinds[base + y] & 255;
			if (hard(k)) continue;
			if (k > Kinds.ROCK && (all.state[k].is(Blocks.GRASS_BLOCK) || all.state[k].is(Blocks.MYCELIUM))) grass = true;
			BlockState a = water == null ? from.open(y) : water.at(x, minY + y, z, 0.0, null, 0);
			if (a == null) continue;
			put(y, a);
			boolean wet = !a.getFluidState().isEmpty();
			if (wet && water != null && water.flows()) mark(y);
			if (!grass || y == 0 || !all.state[kinds[base + y - 1] & 255].is(Blocks.DIRT)) continue;
			BlockState t = bare(y - 1, wet, apart);
			if (t == null) continue;
			put(y - 1, t);
			if (!t.getFluidState().isEmpty()) mark(y - 1);
		}
	}

	/** What grows on dirt that a cave has laid bare; null: nothing. */
	private BlockState bare(int y, boolean wet, BiomeManager apart) {
		begin(x - x0, z - z0);
		Holder<Biome> b = apart.getBiome(new BlockPos(x, minY + y, z));
		RuleEvaluator r = evaluator(rules.of(b), true);
		if (r == null) return null;
		biome = b;
		context.updateY(1, 1, wet ? minY + y + 1 : Integer.MIN_VALUE, minY + y);
		alone = true;
		try {
			return r.tryApply(x, minY + y, z);
		} finally {
			alone = false;
		}
	}

	private int ask(Rules.Plan p, boolean whole, int above, int below, int water, int y) {
		RuleEvaluator r = evaluator(p, whole);
		if (r == null) return Versed.BARE;
		biome = p.biome;
		context.updateY(above, below, water, minY + y);
		BlockState s = r.tryApply(x, minY + y, z);
		return s == null ? Versed.BARE : all.of(s);
	}

	private RuleEvaluator evaluator(Rules.Plan p, boolean whole) {
		if (p.index >= ask.length) {
			ask = Arrays.copyOf(ask, p.index + 32);
			askWhole = Arrays.copyOf(askWhole, p.index + 32);
		}
		RuleEvaluator[] of = whole ? askWhole : ask;
		RuleEvaluator r = of[p.index];
		if (r == null) {
			MaterialRule m = whole ? p.whole : p.rule;
			if (m == null) return null;
			CURRENT.set(this);
			try {
				of[p.index] = r = m.compile(context);
			} finally {
				CURRENT.remove();
			}
		}
		return r;
	}

	/** A noise at the block that is being asked about. */
	float wave(Rules.Wave w) {
		int n = w.index, y = context.blockY() - minY, s = y >> 4;
		if (n >= wave.length) {
			wave = Arrays.copyOf(wave, n + 4);
			waveOf = Arrays.copyOf(waveOf, n + 4);
		}
		if (wave[n] == null) {
			wave[n] = new float[height];
			waveOf[n] = new long[height >> 4];
		}
		if (waveOf[n][s] != columns) {
			waveOf[n][s] = columns;
			w.noise.column(x, z, w.rows, wave[n], s << 4, (s << 4) + 16);
		}
		return wave[n][y];
	}

	/** The badlands' band at a height of this column. */
	BlockState band(int y) {
		if (shiftOf != column) {
			shift = engine.bandShift(x, z);
			shiftOf = column;
		}
		return engine.band(y + shift);
	}

	/** The blocks of this column in one row of cells that may hold ore, a bit for each from below. */
	private int ores(int t) {
		if (looked.length == 0) return 0;
		int k = column >> 4, l = column & 15, c = ((k / cellW) * (16 / cellW) + l / cellW) * cells + t;
		if (!looked[c]) look(c, k, t * cellH, l);
		return ores[column * cells + t];
	}

	private int take() {
		if (++taken == rows.length) rows = Arrays.copyOf(rows, taken * 2);
		if (rows[taken] == null) rows[taken] = new float[cellW * cellW * cellH];
		return taken;
	}

	private void look(int c, int k, int y, int l) {
		looked[c] = true;
		if (uses == used.length) used = Arrays.copyOf(used, uses * 2);
		used[uses++] = c;
		Cell cell = from.at(k, y, l);
		int w = cell.w, h = cell.h, a = k / w * w, b = l / w * w;
		for (int i = 0; i < w; i++) for (int j = 0; j < w; j++) ores[(a + i << 4 | b + j) * cells + cell.level] = 0;
		for (int v = 0; v < dense.length; v++) {
			Rules.Vein vein = rules.veins.get(v);
			vein.density.range(cell, range);
			if (!(range[1] > 0.0F)) continue;
			int r = dense[v][c] = take(); // first: it may put a longer list in the place of the rows
			float[] d = rows[r];
			vein.density.values(cell, d);
			int n = 0;
			for (int i = 0; i < w; i++) {
				for (int j = 0; j < w; j++) {
					int bits = 0;
					for (int q = 0; q < h; q++) if (d[n++] > 0.0F) bits |= 1 << q;
					ores[(a + i << 4 | b + j) * cells + cell.level] |= bits;
				}
			}
		}
	}

	/** A function of the grid at a single block, as the game has it when nobody asks about its neighbours. */
	private float lone(CellFn f, int k, int i, int l) {
		Cell c = from.at(k, i, l);
		float[] o = new float[cellW * cellW * cellH];
		c.alone = true;
		f.values(c, o);
		c.alone = false;
		return o[((k % cellW) * cellW + l % cellW) * cellH + i % cellH];
	}

	/** What a vein of ore says about a block, in the game's words and with its dice. */
	BlockState vein(Rules.Vein vein, int x, int y, int z) {
		int k = x - x0, l = z - z0, i = y - minY, t = i / cellH, w = cellW, c = ((k / w) * (16 / w) + l / w) * cells + t, n = ((k % w) * w + l % w) * cellH + i - t * cellH;
		float density;
		if (alone) {
			density = lone(vein.density, k, i, l);
		} else {
			int d = dense[vein.index][c];
			if (d == 0) return null;
			density = rows[d][n];
		}
		if (density <= 0.0F) return null;
		RandomSource random = rules.ore.at(x, y, z);
		if (random.nextFloat() > density) return null;
		float richness;
		if (alone) {
			richness = lone(vein.richness, k, i, l);
		} else {
			int r = rich[vein.index][c];
			if (r == 0) {
				rich[vein.index][c] = r = take();
				vein.richness.values(from.at(k, i, l), rows[r]);
			}
			richness = rows[r][n];
		}
		if (random.nextFloat() < richness) {
			spot.volume = false;
			if (vein.gap.at(spot.to(x, y, z)) < 0.0F) return random.nextFloat() < vein.source.rawOreChance() ? vein.source.rawOreBlock() : vein.source.oreBlock();
		}
		return vein.source.fillerBlock();
	}

	private void put(int y, BlockState s) {
		int c = column, base = c * height;
		kinds[base + y] = (byte) all.of(s);
		if (!s.isAir()) {
			if (y > high[c]) high[c] = y;
		} else if (y == high[c]) {
			int h = y - 1;
			while (h >= 0 && all.air[kinds[base + h] & 255]) h--;
			high[c] = h;
		}
	}

	@Override
	public BlockState getBlock(int y) {
		return y < minY || y >= minY + height ? OUTSIDE : all.state[kinds[column * height + y - minY] & 255];
	}

	@Override
	public void setBlock(int y, BlockState s) {
		if (y < minY || y >= minY + height) return;
		put(y - minY, s);
		if (!s.getFluidState().isEmpty()) mark(y - minY);
	}
}
