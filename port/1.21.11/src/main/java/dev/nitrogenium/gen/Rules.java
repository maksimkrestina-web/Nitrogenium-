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
	private final int minY;
	/** by height: null for "leaves the rock", a block, or {@link #ASK}; under and over the rough ground */
	final Object[] deep, near;
	/** some rule asks whether the block lies over the rough ground */
	final boolean asksGround;
	private final Map<Holder<Biome>, Optional<SurfaceRules.RuleSource>> byBiome = new ConcurrentHashMap<>();

	Rules(SurfaceRules.RuleSource source, WorldGenerationContext heights, int minY, int height) {
		this.source = source;
		this.heights = heights;
		this.minY = minY;
		deep = new Object[height];
		near = new Object[height];
		asksGround = asks(source);
		for (int i = 0; i < height; i++) {
			Object a = at(source, minY + i, false), b = at(source, minY + i, true);
			deep[i] = a == NEVER ? null : a;
			near[i] = b == NEVER ? null : b;
		}
	}

	private static boolean asks(SurfaceRules.RuleSource r) {
		if (r instanceof SurfaceRules.SequenceRuleSource s) {
			for (SurfaceRules.RuleSource k : s.sequence()) if (asks(k)) return true;
			return false;
		}
		return r instanceof SurfaceRules.TestRuleSource t && (asks(t.ifTrue()) || asks(t.thenRun()));
	}

	private static boolean asks(SurfaceRules.ConditionSource c) {
		return c instanceof SurfaceRules.NotConditionSource n ? asks(n.target()) : c == SurfaceRules.AbovePreliminarySurface.INSTANCE;
	}

	/** What the rules say at a height whatever else is the case: a block, {@link #NEVER}, or {@link #ASK}. */
	private Object at(SurfaceRules.RuleSource r, int y, boolean over) {
		if (r instanceof SurfaceRules.BlockRuleSource b) return b.resultState();
		if (r instanceof SurfaceRules.SequenceRuleSource s) {
			for (SurfaceRules.RuleSource k : s.sequence()) {
				Object o = at(k, y, over);
				if (o != NEVER) return o;
			}
			return NEVER;
		}
		if (r instanceof SurfaceRules.TestRuleSource t) {
			int c = test(t.ifTrue(), y, over);
			if (c < 0) return NEVER;
			Object o = at(t.thenRun(), y, over);
			return c > 0 || o == NEVER ? o : ASK;
		}
		return ASK;
	}

	/** 1: yes, -1: no, 0: depends. */
	private int test(SurfaceRules.ConditionSource c, int y, boolean over) {
		if (c instanceof SurfaceRules.NotConditionSource n) return -test(n.target(), y, over);
		if (c == SurfaceRules.AbovePreliminarySurface.INSTANCE) return over ? 1 : -1;
		if (c instanceof SurfaceRules.VerticalGradientConditionSource g) return y <= g.trueAtAndBelow().resolveY(heights) ? 1 : y >= g.falseAtAndAbove().resolveY(heights) ? -1 : 0;
		if (c instanceof SurfaceRules.YConditionSource k && k.surfaceDepthMultiplier() == 0 && !k.addStoneDepth()) return y >= k.anchor().resolveY(heights) ? 1 : -1;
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
		return r;
	}

	private static int test(SurfaceRules.ConditionSource c, Holder<Biome> biome) {
		if (c instanceof SurfaceRules.NotConditionSource n) return -test(n.target(), biome);
		return c instanceof SurfaceRules.BiomeConditionSource b ? biome.is(b.biomeNameTest) ? 1 : -1 : 0;
	}
}
