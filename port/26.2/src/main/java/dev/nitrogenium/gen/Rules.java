package dev.nitrogenium.gen;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.WorldGenerationContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The rules that turn bare rock into grass, sand, deepslate and bedrock, looked through once before any chunk is made.
 * Far under the ground they mostly come out the same for a whole height ("nothing", or "deepslate"), and near the
 * surface nearly all of them ask about biomes that are not there; both can be known without asking block by block.
 */
final class Rules {
	/** in the tables: the rules have to be asked */
	static final Object ASK = new Object();
	private static final Object NEVER = new Object();

	final SurfaceRules.RuleSource source;
	private final WorldGenerationContext heights;
	final int minY;
	/**
	 * By height: null for "leaves the rock", a block, or {@link #ASK}. One table for every mix of what is known about a
	 * block: {@link #OVER} the rough ground, {@link #INSIDE} the rock and far from any hollow, {@link #DRY} with no water above.
	 */
	final Object[][] table = new Object[8][];
	static final int OVER = 1, INSIDE = 2, DRY = 4;
	/** rock on all sides is this thick for {@link #INSIDE}, and with the depth of the cover added */
	private int thick = 1, thickWithCover = Integer.MIN_VALUE;
	/** some rule asks whether the block lies over the rough ground */
	final boolean asksGround;
	private final Map<Holder<Biome>, Optional<SurfaceRules.RuleSource>> byBiome = new ConcurrentHashMap<>();

	Rules(SurfaceRules.RuleSource source, WorldGenerationContext heights, int minY, int height) {
		this.source = source;
		this.heights = heights;
		this.minY = minY;
		asksGround = asks(source);
		for (int k = 0; k < table.length; k++) {
			Object[] t = table[k] = new Object[height];
			for (int i = 0; i < height; i++) {
				Object a = at(source, minY + i, k);
				t[i] = a == NEVER ? null : a;
			}
		}
	}

	/** A block is {@link #INSIDE} if there is more rock than this both over and under it. */
	int thick(int cover) {
		return Math.max(thick, thickWithCover == Integer.MIN_VALUE ? thick : thickWithCover + cover);
	}

	private static boolean asks(SurfaceRules.RuleSource r) {
		if (r instanceof SurfaceRules.SequenceRuleSource s) {
			for (SurfaceRules.RuleSource k : s.sequence()) if (asks(k)) return true;
			return false;
		}
		if (r instanceof SurfaceRules.TestRuleSource t) return asks(t.ifTrue()) || asks(t.thenRun());
		Mixed<SurfaceRules.RuleSource> m = Mixed.of(r);
		if (m == null) return false;
		for (SurfaceRules.RuleSource k : m.others.values()) if (asks(k)) return true;
		return asks(m.base);
	}

	private static boolean asks(SurfaceRules.ConditionSource c) {
		return c instanceof SurfaceRules.NotConditionSource n ? asks(n.target()) : c == SurfaceRules.AbovePreliminarySurface.INSTANCE;
	}

	/** What the rules say at a height whatever else is the case: a block, {@link #NEVER}, or {@link #ASK}. */
	private Object at(SurfaceRules.RuleSource r, int y, int known) {
		if (r instanceof SurfaceRules.BlockRuleSource b) return b.resultState();
		if (r instanceof SurfaceRules.SequenceRuleSource s) {
			for (SurfaceRules.RuleSource k : s.sequence()) {
				Object o = at(k, y, known);
				if (o != NEVER) return o;
			}
			return NEVER;
		}
		if (r instanceof SurfaceRules.TestRuleSource t) {
			int c = test(t.ifTrue(), y, known);
			if (c < 0) return NEVER;
			Object o = at(t.thenRun(), y, known);
			return c > 0 || o == NEVER ? o : ASK;
		}
		Mixed<SurfaceRules.RuleSource> m = Mixed.of(r);
		if (m == null) return ASK;
		// it has to be the same in the biomes of every mod
		Object usual = at(m.base, y, known);
		for (SurfaceRules.RuleSource k : m.others.values()) {
			Object o = at(k, y, known);
			if (o != NEVER && o != usual) return ASK;
		}
		return usual;
	}

	/** 1: yes, -1: no, 0: depends. */
	private int test(SurfaceRules.ConditionSource c, int y, int known) {
		if (c instanceof SurfaceRules.NotConditionSource n) return -test(n.target(), y, known);
		if (c == SurfaceRules.AbovePreliminarySurface.INSTANCE) return (known & OVER) != 0 ? 1 : -1;
		if (c instanceof SurfaceRules.VerticalGradientConditionSource g) return y <= g.trueAtAndBelow().resolveY(heights) ? 1 : y >= g.falseAtAndAbove().resolveY(heights) ? -1 : 0;
		if (c instanceof SurfaceRules.YConditionSource k && k.surfaceDepthMultiplier() == 0 && !k.addStoneDepth()) return y >= k.anchor().resolveY(heights) ? 1 : -1;
		if (c instanceof SurfaceRules.WaterConditionSource) return (known & DRY) != 0 ? 1 : 0;
		if (c instanceof SurfaceRules.StoneDepthCheck d) {
			int t = 1 + d.offset() + (d.secondaryDepthRange() == 0 ? 0 : 2 * d.secondaryDepthRange() + 1);
			if (d.addSurfaceDepth()) thickWithCover = Math.max(thickWithCover, t);
			else thick = Math.max(thick, t);
			return (known & INSIDE) != 0 ? -1 : 0;
		}
		return 0;
	}

	/** The rules that are left for one biome; null if none are. */
	SurfaceRules.RuleSource of(Holder<Biome> biome) {
		Optional<SurfaceRules.RuleSource> r = byBiome.get(biome);
		if (r == null) byBiome.put(biome, r = Optional.ofNullable(cut(source, biome)));
		return r.orElse(null);
	}

	private static SurfaceRules.RuleSource cut(SurfaceRules.RuleSource r, Holder<Biome> biome) {
		if (r instanceof SurfaceRules.SequenceRuleSource s) {
			List<SurfaceRules.RuleSource> left = new ArrayList<>();
			for (SurfaceRules.RuleSource k : s.sequence()) {
				SurfaceRules.RuleSource c = cut(k, biome);
				if (c instanceof SurfaceRules.SequenceRuleSource q) left.addAll(q.sequence());
				else if (c != null) left.add(c);
				if (c instanceof SurfaceRules.BlockRuleSource) break;
			}
			return left.isEmpty() ? null : left.size() == 1 ? left.get(0) : new SurfaceRules.SequenceRuleSource(left);
		}
		if (r instanceof SurfaceRules.TestRuleSource t) {
			int c = test(t.ifTrue(), biome);
			SurfaceRules.RuleSource then = c < 0 ? null : cut(t.thenRun(), biome);
			return then == null || c > 0 ? then : new SurfaceRules.TestRuleSource(t.ifTrue(), then);
		}
		Mixed<SurfaceRules.RuleSource> m = Mixed.of(r);
		if (m != null) {
			SurfaceRules.RuleSource own = m.own(biome);
			return cut(own == null ? m.base : new SurfaceRules.SequenceRuleSource(List.of(own, m.base)), biome);
		}
		return r;
	}

	private static int test(SurfaceRules.ConditionSource c, Holder<Biome> biome) {
		if (c instanceof SurfaceRules.NotConditionSource n) return -test(n.target(), biome);
		return c instanceof SurfaceRules.BiomeConditionSource b ? b.biomes().contains(biome) ? 1 : -1 : 0;
	}
}
