package dev.nitrogenium.gen;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Noises;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.condition.AbovePreliminarySurfaceCondition;
import net.minecraft.world.level.levelgen.material.condition.BiomeCondition;
import net.minecraft.world.level.levelgen.material.condition.ConditionEvaluator;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;
import net.minecraft.world.level.levelgen.material.condition.NoiseThresholdCondition;
import net.minecraft.world.level.levelgen.material.condition.NotCondition;
import net.minecraft.world.level.levelgen.material.condition.StoneDepthCondition;
import net.minecraft.world.level.levelgen.material.condition.VerticalGradientCondition;
import net.minecraft.world.level.levelgen.material.condition.WaterCondition;
import net.minecraft.world.level.levelgen.material.condition.YCondition;
import net.minecraft.world.level.levelgen.material.rule.BandlandsRule;
import net.minecraft.world.level.levelgen.material.rule.BlockRule;
import net.minecraft.world.level.levelgen.material.rule.ConditionRule;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.OreVeinRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import net.minecraft.world.level.levelgen.material.rule.SequenceRule;
import net.minecraft.world.level.levelgen.placement.CaveSurface;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The rules that turn bare rock into grass, sand, deepslate and bedrock, looked through once before any chunk is made.
 * In one biome most of them have nothing to say, and far from the surface what is left mostly comes out the same for a
 * whole height ("stone", or "deepslate"); both can be known without asking block by block.
 */
final class Rules {
	/** in the tables: the rules have to be asked */
	static final short ASK = -1;
	private static final Object OPEN = new Object(), NEVER = new Object();
	/**
	 * What is known about a block, one table for every mix: it lies over the rough ground; there is more rock over it
	 * than any rule looks through; and under it; there is no water above.
	 */
	static final int OVER = 1, DEEP = 2, HIGH = 4, DRY = 8, MIXES = 16;

	/** What a cave or a river bed has to be away for a rule not to see it. */
	private static final class Reach {
		int plain = 1, covered = Integer.MIN_VALUE;

		void add(StoneDepthCondition d, float widest) {
			int r = d.secondaryDepthRange(), t = 1 + d.offset() + (r == 0 ? 0 : (int) (Math.abs(r) * (widest + 1.0F) / 2.0F) + 1);
			if (d.addSurfaceDepth()) covered = Math.max(covered, t);
			else plain = Math.max(plain, t);
		}

		int with(int cover) {
			return Math.max(plain, covered == Integer.MIN_VALUE ? plain : covered + cover);
		}
	}

	/** The rules of one biome. */
	final class Plan {
		final int index;
		final Holder<Biome> biome;
		/** without the veins of ore, and with them; null if no rule is left */
		final MaterialRule rule, whole;
		/** a kind of block for every mix and height, or {@link #ASK} */
		final short[][] table = new short[MIXES][height];
		private final Reach floor = new Reach(), ceiling = new Reach();

		private Plan(int index, Holder<Biome> biome) {
			this.index = index;
			this.biome = biome;
			rule = cut(source, biome, false);
			whole = veins.isEmpty() ? rule : cut(source, biome, true);
			for (int k = 0; k < MIXES; k++) {
				for (int i = 0; i < height; i++) {
					Object a = rule == null ? NEVER : at(rule, minY + i, k);
					int b = a == OPEN ? ASK : a == NEVER ? Versed.BARE : kinds.of((BlockState) a);
					// a liquid has to be looked at again later, which is not done in passing
					table[k][i] = b >= 0 && kinds.fluid[b] ? ASK : (short) b;
				}
			}
		}

		/** More rock above than this, and the block counts as {@link #DEEP}. */
		int floor(int cover) {
			return floor.with(cover);
		}

		int ceiling(int cover) {
			return ceiling.with(cover);
		}

		/** What the rules say at a height whatever else is the case: a block, {@link #NEVER}, or {@link #OPEN}. */
		private Object at(MaterialRule r, int y, int known) {
			if (r instanceof BlockRule b) return b.resultState();
			if (r instanceof SequenceRule s) {
				for (MaterialRule k : s.sequence()) {
					Object o = at(k, y, known);
					if (o != NEVER) return o;
				}
				return NEVER;
			}
			if (r instanceof ConditionRule t) {
				int c = test(t.ifTrue(), y, known);
				if (c < 0) return NEVER;
				Object o = at(t.thenRun(), y, known);
				return c > 0 || o == NEVER ? o : OPEN;
			}
			return OPEN;
		}

		/** 1: yes, -1: no, 0: depends. */
		private int test(MaterialCondition c, int y, int known) {
			c = plain(c);
			if (c instanceof NotCondition n) return -test(n.target(), y, known);
			if (c == AbovePreliminarySurfaceCondition.INSTANCE) return (known & OVER) != 0 ? 1 : -1;
			if (c instanceof VerticalGradientCondition g) return y <= Versed.height(g.trueAtAndBelow(), engine) ? 1 : y >= Versed.height(g.falseAtAndAbove(), engine) ? -1 : 0;
			if (c instanceof YCondition k && k.surfaceDepthMultiplier() == 0 && !k.addStoneDepth()) return y >= Versed.height(k.anchor(), engine) ? 1 : -1;
			if (c instanceof WaterCondition) return (known & DRY) != 0 ? 1 : 0;
			if (c instanceof StoneDepthCondition d) {
				boolean up = d.surfaceType() == CaveSurface.CEILING;
				(up ? ceiling : floor).add(d, widest);
				return (known & (up ? HIGH : DEEP)) != 0 ? -1 : 0;
			}
			return 0;
		}
	}

	/** A vein of ore whose density comes from the mod's grid. */
	final class Vein implements MaterialRule {
		final OreVeinRule source;
		final CellFn density, richness;
		final Fn gap;
		/** the gap has been asked for the whole chunk because something else needs it so */
		final boolean broad;
		final int index;

		private Vein(OreVeinRule source, Reader read, int index, boolean broad) {
			this.source = source;
			this.index = index;
			this.broad = broad;
			density = read.cell(source.density());
			richness = read.cell(source.richness());
			gap = read.read(source.fillerGap());
		}

		@Override
		public RuleEvaluator compile(MaterialRuleContext context) {
			Ground ground = Ground.current();
			return (x, y, z) -> ground.vein(this, x, y, z);
		}

		@Override
		public MapCodec<? extends MaterialRule> codec() {
			throw new UnsupportedOperationException();
		}
	}

	/** The bands of the badlands; their shift is the same for a whole column. */
	private static final MaterialRule BANDS = new MaterialRule() {
		@Override
		public RuleEvaluator compile(MaterialRuleContext context) {
			Ground ground = Ground.current();
			return (x, y, z) -> ground.band(y);
		}

		@Override
		public MapCodec<? extends MaterialRule> codec() {
			throw new UnsupportedOperationException();
		}
	};

	/**
	 * A noise that some rule asks about block by block, as for the bands in the walls of sulfur and ice caves. A block's
	 * neighbours in the column are asked about right after it, so the column is worked out in pieces.
	 */
	static final class Wave {
		final int index;
		private final ResourceKey<NormalNoise> key;
		final Stack noise;
		final Stack.Rows rows;

		private Wave(int index, ResourceKey<NormalNoise> key, Stack noise, Stack.Rows rows) {
			this.index = index;
			this.key = key;
			this.noise = noise;
			this.rows = rows;
		}
	}

	private record Between(Wave wave, double least, double most) implements MaterialCondition {
		@Override
		public ConditionEvaluator compile(MaterialRuleContext context) {
			Ground ground = Ground.current();
			return () -> {
				double v = ground.wave(wave);
				return v >= least && v <= most;
			};
		}

		@Override
		public MapCodec<? extends MaterialCondition> codec() {
			throw new UnsupportedOperationException();
		}
	}

	final MaterialRule source;
	private final Engine engine;
	private final List<Wave> waves = new ArrayList<>();
	final int minY, height;
	final Kinds kinds;
	/** some rule asks whether the block lies over the rough ground */
	final boolean asksGround;
	final List<Vein> veins = new ArrayList<>();
	final PositionalRandomFactory ore;
	/** how far the second depth of the surface gets from zero */
	private final float widest;
	private final Map<Holder<Biome>, Plan> plans = new ConcurrentHashMap<>();

	Rules(Engine engine, Reader read, MaterialRule source) {
		this.source = source;
		this.engine = engine;
		minY = engine.minY;
		height = engine.height;
		kinds = engine.kinds;
		widest = new Stack(engine.random.getOrCreateNoise(Noises.SURFACE_SECONDARY)).max;
		asksGround = asks(source);
		List<OreVeinRule> found = new ArrayList<>();
		veins(source, found);
		for (OreVeinRule v : found) {
			boolean broad = false;
			for (OreVeinRule o : found) broad |= v.fillerGap().equals(o.density()) || v.fillerGap().equals(o.richness());
			veins.add(new Vein(v, read, veins.size(), broad));
		}
		ore = found.isEmpty() ? null : engine.random.getOrCreateRandomFactory(net.minecraft.resources.Identifier.withDefaultNamespace("ore"));
	}

	Plan of(Holder<Biome> biome) {
		Plan p = plans.get(biome);
		if (p != null) return p;
		synchronized (this) {
			p = plans.get(biome);
			if (p == null) plans.put(biome, p = new Plan(plans.size(), biome));
			return p;
		}
	}

	private static MaterialRule plain(MaterialRule r) {
		while (r instanceof MaterialRule.HolderHolder h) r = h.holder().value();
		return r;
	}

	private static MaterialCondition plain(MaterialCondition c) {
		while (c instanceof MaterialCondition.HolderHolder h) c = h.holder().value();
		return c;
	}

	private static void veins(MaterialRule r, List<OreVeinRule> to) {
		r = plain(r);
		if (r instanceof SequenceRule s) for (MaterialRule k : s.sequence()) veins(k, to);
		else if (r instanceof ConditionRule t) veins(t.thenRun(), to);
		else if (r instanceof OreVeinRule v) {
			if (!to.contains(v)) to.add(v);
		} else {
			Mixed<MaterialRule> m = Mixed.of(r);
			if (m == null) return;
			for (MaterialRule k : m.others.values()) veins(k, to);
			veins(m.base, to);
		}
	}

	private static boolean asks(MaterialRule r) {
		r = plain(r);
		if (r instanceof SequenceRule s) {
			for (MaterialRule k : s.sequence()) if (asks(k)) return true;
			return false;
		}
		if (r instanceof ConditionRule t) return asks(t.ifTrue()) || asks(t.thenRun());
		Mixed<MaterialRule> m = Mixed.of(r);
		if (m == null) return false;
		for (MaterialRule k : m.others.values()) if (asks(k)) return true;
		return asks(m.base);
	}

	private static boolean asks(MaterialCondition c) {
		c = plain(c);
		return c instanceof NotCondition n ? asks(n.target()) : c == AbovePreliminarySurfaceCondition.INSTANCE;
	}

	/** The rules that are left for one biome; null if none are. */
	private MaterialRule cut(MaterialRule r, Holder<Biome> biome, boolean veined) {
		r = plain(r);
		if (r instanceof SequenceRule s) {
			List<MaterialRule> left = new ArrayList<>();
			for (MaterialRule k : s.sequence()) {
				MaterialRule c = cut(k, biome, veined);
				if (c instanceof SequenceRule q) left.addAll(q.sequence());
				else if (c != null) left.add(c);
				if (!left.isEmpty() && left.getLast() instanceof BlockRule) break;
			}
			return left.isEmpty() ? null : left.size() == 1 ? left.getFirst() : new SequenceRule(left);
		}
		if (r instanceof ConditionRule t) {
			int c = test(t.ifTrue(), biome);
			MaterialRule then = c < 0 ? null : cut(t.thenRun(), biome, veined);
			return then == null || c > 0 ? then : new ConditionRule(own(t.ifTrue()), then);
		}
		if (r instanceof OreVeinRule v) {
			if (veined) for (Vein k : veins) if (k.source.equals(v)) return k;
			return null;
		}
		Mixed<MaterialRule> m = Mixed.of(r);
		if (m != null) {
			MaterialRule own = m.own(biome);
			return cut(own == null ? m.base : new SequenceRule(List.of(own, m.base)), biome, veined);
		}
		return r == BandlandsRule.INSTANCE ? BANDS : r;
	}

	private MaterialCondition own(MaterialCondition c) {
		c = plain(c);
		if (c instanceof NotCondition n) {
			MaterialCondition t = own(n.target());
			return t == n.target() ? c : new NotCondition(t);
		}
		if (c instanceof NoiseThresholdCondition t && t.is3d()) {
			Wave w = wave(t.noise());
			if (w != null) return new Between(w, t.minThreshold(), t.maxThreshold());
		}
		return c;
	}

	private Wave wave(ResourceKey<NormalNoise> key) {
		for (Wave w : waves) if (w.key == key) return w;
		try {
			Stack n = new Stack(engine.random.getOrCreateNoise(key));
			int[] y = new int[height];
			for (int i = 0; i < height; i++) y[i] = minY + i;
			Wave w = new Wave(waves.size(), key, n, n.rows(y, 1.0, 1.0));
			waves.add(w);
			return w;
		} catch (Reader.Unfit e) {
			return null;
		}
	}

	private static int test(MaterialCondition c, Holder<Biome> biome) {
		c = plain(c);
		if (c instanceof NotCondition n) return -test(n.target(), biome);
		return c instanceof BiomeCondition b ? b.biomes().contains(biome) ? 1 : -1 : 0;
	}
}
