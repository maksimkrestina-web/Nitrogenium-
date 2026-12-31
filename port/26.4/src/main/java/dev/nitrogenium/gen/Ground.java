package dev.nitrogenium.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.BlockColumn;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.SurfaceExtensions;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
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
	private final MaterialRuleContext context;
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private final Spot spot = new Spot();
	private final float[] rough = new float[4];

	private Filler from;
	private byte[] kinds;
	private ChunkAccess chunk;
	private Water water;
	private int x0, z0, x, z, column;
	private Holder<Biome> biome;
	private int shift, shiftOf;

	/** rules of the sections that lie in one biome; the others by the numbers of their own list */
	private final Rules.Plan[] plain;
	private final Rules.Plan[][] mixed;
	private final int[][] numbers;
	private RuleEvaluator[] ask = new RuleEvaluator[32], askWhole = new RuleEvaluator[32];

	/** caves of this chunk: a bit per block, columns one after another; null: none */
	private BitSet caves;
	private int cavesFrom, cavesHeight;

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

	/** noises of the rules over the height of a column, sixteen blocks at a time, and for which column each piece was made */
	private float[][] wave = new float[4][];
	private long[][] waveOf = new long[4][];
	private long columns;

	Ground(Engine e) {
		engine = e;
		rules = e.rules;
		all = e.kinds;
		minY = e.minY;
		height = e.height;
		cellW = e.cellW;
		cellH = e.cellH;
		int s = height >> 4;
		plain = new Rules.Plan[s];
		mixed = new Rules.Plan[s][];
		numbers = new int[s][];
		cells = e.cellsY;
		int n = 16 / cellW, c = n * n * cells;
		boolean veins = !rules.veins.isEmpty();
		looked = new boolean[veins ? c : 0];
		ores = new int[veins ? cells << 8 : 0];
		dense = new int[rules.veins.size()][c];
		rich = new int[rules.veins.size()][c];
		context = new MaterialRuleContext(e.random.materialSystem(), e.random, new DensityVolume(1, 1, 1, 0, 0, 0), e.random.samplersWithContext(SamplerContext.EMPTY_UNCACHED), (bx, by, bz) -> biome, null);
	}

	/** from: what is rock and what is not; caves: null if there are none. */
	void build(ChunkAccess chunk, Filler from, CarvingMask caves, Water water, SurfaceExtensions shapes) {
		this.chunk = chunk;
		this.from = from;
		this.water = water;
		kinds = from.kinds;
		x0 = chunk.getPos().getMinBlockX();
		z0 = chunk.getPos().getMinBlockZ();
		this.caves = caves == null ? null : caves.mask;
		if (caves != null) {
			cavesFrom = caves.minY - minY;
			cavesHeight = caves.height;
		}
		biomes();
		if (rules.asksGround) engine.rough(x0, z0, rough);
		int[] high = from.high;
		int most = -1;
		for (int k = 0; k < 16; k++) {
			for (int l = 0; l < 16; l++) {
				int c = column = k << 4 | l, top = high[c];
				x = x0 + k;
				z = z0 + l;
				Holder<Biome> over = chunk.getBiome(x, minY + top + 1, z);
				if (over.is(Biomes.ERODED_BADLANDS)) top = pillars(shapes, top);
				most = Math.max(most, top);
				context.updateXZ(x, z, high[Math.min(k + 1, 15) << 4 | l] - high[Math.max(k - 1, 0) << 4 | l], high[k << 4 | Math.min(l + 1, 15)] - high[k << 4 | Math.max(l - 1, 0)]);
				shiftOf = Integer.MIN_VALUE;
				columns++;
				if (rules.asksGround) least(k, l);
				int cut = cut(c);
				if (cut < 0) cover(c * height, top);
				else carve(c * height, top, cut);
				if (over.is(Biomes.FROZEN_OCEAN) || over.is(Biomes.DEEP_FROZEN_OCEAN)) {
					if (!rules.asksGround) {
						engine.rough(x0, z0, rough);
						least(k, l);
					}
					shapes.extendFrozenOcean(context.getMinSurfaceLevel(), over.value(), this, x, z, minY + high[c] + 1);
					most = height;
				}
			}
		}
		for (int s = 0; s < height >> 4 && s << 4 <= most; s++) writer.section(chunk.getSection(chunk.getSectionIndex(minY + (s << 4))), kinds, height, s << 4, all);
		close();
	}

	private void close() {
		chunk = null;
		from = null;
		water = null;
		caves = null;
		biome = null;
		for (int i = 0; i < uses; i++) {
			looked[used[i]] = false;
			for (int v = 0; v < dense.length; v++) dense[v][used[i]] = rich[v][used[i]] = 0;
		}
		uses = 0;
		taken = 0;
	}

	/** The rough height of the ground over this column, less what the cover may take. */
	private void least(int k, int l) {
		context.minSurfaceLevel = Num.floor(Blend.plane(rough[0], rough[1], rough[2], rough[3], 16, k, l)) + context.surfaceDepth() - 8;
		context.lastMinSurfaceLevelUpdate = context.lastUpdateXZ;
	}

	private void biomes() {
		for (int s = 0; s < plain.length; s++) {
			LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(minY + (s << 4)));
			if (!(section.getBiomes() instanceof PalettedContainer<Holder<Biome>> p)) throw new IllegalStateException("unknown biomes");
			var data = p.data;
			int n = data.palette().getSize();
			if (n == 1) {
				plain[s] = rules.of(data.palette().valueFor(0));
				continue;
			}
			plain[s] = null;
			if (mixed[s] == null || mixed[s].length < n) mixed[s] = new Rules.Plan[n];
			for (int i = 0; i < n; i++) mixed[s][i] = null;
			if (numbers[s] == null) numbers[s] = new int[4096];
			data.storage().unpack(numbers[s]);
		}
	}

	/** The rules of a block in a section with several biomes. */
	private Rules.Plan plan(int s, int y) {
		int n = numbers[s][(y & 15) << 8 | (column & 15) << 4 | column >> 4];
		if (n >= mixed[s].length) mixed[s] = Arrays.copyOf(mixed[s], n + 1);
		Rules.Plan p = mixed[s][n];
		if (p == null) mixed[s][n] = p = rules.of(((PalettedContainer<Holder<Biome>>) chunk.getSection(chunk.getSectionIndex(minY + (s << 4))).getBiomes()).data.palette().valueFor(n));
		return p;
	}

	/** Where the bits of a column's caves begin; -1: it has none. */
	private int cut(int c) {
		if (caves == null) return -1;
		int from = c * cavesHeight, first = caves.nextSetBit(from);
		return first < 0 || first >= from + cavesHeight ? -1 : from;
	}

	/** Pillars of the eroded badlands; the new top is returned. */
	private int pillars(SurfaceExtensions shapes, int top) {
		NoiseColumn c = new NoiseColumn(minY, height);
		int base = column * height;
		for (int y = 0; y <= top; y++) {
			int k = kinds[base + y] & 255;
			if (k == Kinds.ROCK) c.setSolid(minY + y);
			else if (k != Kinds.AIR) c.setFluid(minY + y, all.state[k]);
		}
		shapes.extendErodedBadlands(c, x, z);
		int now = c.topBlockY() - minY;
		for (int y = 0; y <= now; y++) if (kinds[base + y] == Kinds.AIR && c.isSolid(minY + y)) kinds[base + y] = Kinds.ROCK;
		return now;
	}

	/** A column without caves. */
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
				if (all.flows[k]) {
					kinds[base + y] = all.still[k];
					chunk.markPosForPostProcessing(pos.set(x, minY + y, z));
				}
				y--;
				continue;
			}
			int low = y;
			while (low > 0 && kinds[base + low - 1] == Kinds.ROCK) low--;
			// rock that goes on under the world has no underside
			int floor = low == 0 ? DimensionType.WAY_BELOW_MIN_Y : low, dry = water == Integer.MIN_VALUE ? Rules.DRY : 0;
			while (y >= low) {
				int s = y >> 4, until = Math.max(low, s << 4);
				Rules.Plan p = plain[s];
				if (p == null) { // block by block where biomes meet
					p = plan(s, y);
					until = y;
				}
				int cell = y / cellH, ore = ores(cell);
				if (looked.length != 0) until = Math.max(until, cell * cellH);
				int deep = p.floor(cover), high = floor + p.ceiling(cover) - 1;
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
							t = ask(p, rich, above, y - floor + 1, water, y);
							if (all.fluid[t]) chunk.markPosForPostProcessing(pos.set(x, minY + y, z));
						}
						kinds[base + y] = (byte) t;
					}
				}
			}
		}
	}

	/** A column with caves in it: whether the rock is cut out is decided once it is known what it is. */
	private void carve(int base, int top, int cut) {
		byte[] kinds = this.kinds;
		int cover = context.surfaceDepth(), rough = rules.asksGround ? context.getMinSurfaceLevel() - minY : Integer.MAX_VALUE;
		int above = 0, water = Integer.MIN_VALUE, floor = Integer.MAX_VALUE;
		boolean opened = false;
		for (int y = top; y >= 0; y--) {
			int k = kinds[base + y] & 255, c = y - cavesFrom;
			boolean cave = c >= 0 && c < cavesHeight && caves.get(cut + c);
			if (k == Kinds.AIR) {
				above = 0;
				water = Integer.MIN_VALUE;
				opened &= cave;
				continue;
			}
			if (k != Kinds.ROCK) {
				if (water == Integer.MIN_VALUE) water = minY + y + 1;
				if (all.flows[k]) {
					kinds[base + y] = all.still[k];
					chunk.markPosForPostProcessing(pos.set(x, minY + y, z));
				}
				opened &= cave;
				continue;
			}
			if (y <= floor) {
				int low = y;
				while (low > 0 && kinds[base + low - 1] == Kinds.ROCK) low--;
				floor = low == 0 ? DimensionType.WAY_BELOW_MIN_Y : low;
			}
			above++;
			int s = y >> 4;
			Rules.Plan p = plain[s] != null ? plain[s] : plan(s, y);
			int t = p.table[(y >= rough ? Rules.OVER : 0) | (above > p.floor(cover) ? Rules.DEEP : 0) | (y - floor + 1 > p.ceiling(cover) ? Rules.HIGH : 0) | (water == Integer.MIN_VALUE ? Rules.DRY : 0)][y];
			boolean ore = (ores(y / cellH) >> y % cellH & 1) != 0;
			if (ore || t == Rules.ASK) t = ask(p, ore, above, y - floor + 1, water, y);
			if (cave && (t == Kinds.AIR || !all.state[t].is(BlockTags.UNCARVABLE))) {
				BlockState a = this.water == null ? from.open(y) : this.water.at(x, minY + y, z, 0.0, null, 0);
				if (a == AIR) {
					opened |= above == 1;
					kinds[base + y] = Kinds.AIR;
					continue;
				}
				if (a != null) {
					opened |= above == 1;
					kinds[base + y] = (byte) all.of(a);
					if (this.water != null && this.water.flows()) chunk.markPosForPostProcessing(pos.set(x, minY + y, z));
					continue;
				}
			}
			if (opened) {
				if (t != Kinds.AIR && all.state[t].is(Blocks.DIRT)) t = ask(p, ore, 1, y - floor + 1, water, y);
				opened = false;
			}
			kinds[base + y] = (byte) t;
			if (all.fluid[t]) chunk.markPosForPostProcessing(pos.set(x, minY + y, z));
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

	/** What a vein of ore says about a block, in the game's words and with its dice. */
	BlockState vein(Rules.Vein vein, int x, int y, int z) {
		int k = x - x0, l = z - z0, i = y - minY, t = i / cellH, w = cellW, c = ((k / w) * (16 / w) + l / w) * cells + t, n = ((k % w) * w + l % w) * cellH + i - t * cellH;
		int d = dense[vein.index][c];
		if (d == 0) return null;
		float density = rows[d][n];
		if (density <= 0.0F) return null;
		RandomSource random = rules.ore.at(x, y, z);
		if (random.nextFloat() > density) return null;
		int r = rich[vein.index][c];
		if (r == 0) {
			rich[vein.index][c] = r = take();
			vein.richness.values(from.at(k, i, l), rows[r]);
		}
		if (random.nextFloat() < rows[r][n]) {
			spot.volume = vein.broad;
			if (vein.gap.at(spot.to(x, y, z)) < 0.0F) return random.nextFloat() < vein.source.rawOreChance() ? vein.source.rawOreBlock() : vein.source.oreBlock();
		}
		return vein.source.fillerBlock();
	}

	@Override
	public BlockState getBlock(int y) {
		return y < minY || y >= minY + height ? OUTSIDE : all.state[kinds[column * height + y - minY] & 255];
	}

	@Override
	public void setBlock(int y, BlockState s) {
		if (y < minY || y >= minY + height) return;
		if (caves != null) {
			int c = y - minY - cavesFrom;
			if (c >= 0 && c < cavesHeight && caves.get(column * cavesHeight + c)) return;
		}
		kinds[column * height + y - minY] = (byte) all.of(s);
		if (!s.getFluidState().isEmpty()) chunk.markPosForPostProcessing(pos.set(x, y, z));
	}
}
