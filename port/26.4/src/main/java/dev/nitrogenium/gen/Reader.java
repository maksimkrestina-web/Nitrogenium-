package dev.nitrogenium.gen;

import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.util.CubicSpline;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.densityfunction.TilingMode;
import net.minecraft.world.level.levelgen.densityfunction.generator.ConstantFunction;
import net.minecraft.world.level.levelgen.densityfunction.generator.DistanceToPointFunction;
import net.minecraft.world.level.levelgen.densityfunction.generator.EndIslandFunction;
import net.minecraft.world.level.levelgen.densityfunction.generator.GradientFunction;
import net.minecraft.world.level.levelgen.densityfunction.generator.NoiseFunction;
import net.minecraft.world.level.levelgen.densityfunction.generator.ShiftNoiseFunction;
import net.minecraft.world.level.levelgen.densityfunction.generator.SimpleDensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.BinaryFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.BlendDensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.CacheFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.ClampFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.FindTopSurfaceFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.IntervalSelectFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.LerpFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.RangeChoiceFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.SliceFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.SplineFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.UnaryFunction;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Turns the game's trees of density functions, the ones of data packs included, into {@link Fn}s and {@link CellFn}s. */
final class Reader {
	/** A tree this mod cannot follow to the end. The game keeps such a world to itself. */
	static final class Unfit extends RuntimeException {
		Unfit(String why) {
			super(why, null, false, false);
		}
	}

	private final Engine engine;
	/** what the game makes its noises with */
	private final DensityFunction.CompileContext game;
	private final Map<DensityFunction, Fn> seen = new IdentityHashMap<>();
	private final Map<Object, Fn> equal = new HashMap<>();
	private final Map<Holder<NormalNoise>, Stack> noises = new HashMap<>();
	private final Map<Fn, Integer> asked = new IdentityHashMap<>();
	final List<Fn> kept = new ArrayList<>(), corners = new ArrayList<>();
	/** the grid of each corner function: blocks from one level to the next */
	final List<Integer> steps = new ArrayList<>();
	int lazy, shares;
	private int plans;
	/** what has been read last depends on the buildings of a chunk, and everything that does */
	boolean built;
	private final Set<DensityFunction> bearded = Collections.newSetFromMap(new IdentityHashMap<>());

	Reader(Engine engine) {
		this.engine = engine;
		game = engine.random.densityFunctionCompiler.context;
	}

	private Stack noise(Holder<NormalNoise> h) {
		return noises.computeIfAbsent(h, k -> new Stack(game.createNoiseSampler(k)));
	}

	private Fn add(Fn f) {
		Fn old = equal.putIfAbsent(f.key(), f);
		if (old != null) return old;
		f.engine = engine;
		if (f.flat && !(f instanceof Fn.Const) && !(f instanceof Fn.Kept)) f.lazy = lazy++;
		return f;
	}

	private Fn number(float v) {
		return add(new Fn.Const(v));
	}

	/** Keeps a flat function in the atlas. */
	Fn keep(Fn f) {
		if (f instanceof Fn.Const || f instanceof Fn.Kept) return f;
		Fn k = add(new Fn.Kept(f));
		if (k.slot < 0) {
			k.slot = kept.size();
			kept.add(k);
		}
		return k;
	}

	/** A function that something else is made of. A row that is asked for twice is kept. */
	private Fn part(DensityFunction f) {
		Fn r = read(f);
		if (!r.flat && asked.merge(r, 1, Integer::sum) == 2 && r.share < 0 && !(r instanceof Fn.Ramp)) r.share = shares++;
		return r;
	}

	Fn read(DensityFunction f) {
		Fn r = seen.get(f);
		if (r == null) {
			boolean before = built;
			built = false;
			r = make(f);
			seen.put(f, r);
			if (built) bearded.add(f);
			built |= before;
		} else if (bearded.contains(f)) {
			built = true;
		}
		return r;
	}

	/** Names, and what only matters next to chunks of older versions, which the game makes itself. */
	static DensityFunction plain(DensityFunction f) {
		while (true) {
			if (f instanceof DensityFunctions.HolderHolder h) f = h.function().value();
			else if (f instanceof BlendDensityFunction b) f = b.input();
			else return f;
		}
	}

	private static int unary(UnaryFunction.Type t) {
		return switch (t) {
			case ABS -> Fn.ABS;
			case SQUARE -> Fn.SQUARE;
			case CUBE -> Fn.CUBE;
			case SQRT -> Fn.SQRT;
			case HALF_NEGATIVE -> Fn.HALF;
			case QUARTER_NEGATIVE -> Fn.QUARTER;
			case RECIPROCAL -> Fn.INVERT;
			case NEGATE -> Fn.NEGATE;
			case SQUEEZE -> Fn.SQUEEZE;
			case LOG -> Fn.LOG;
			case SIGN -> Fn.SIGN;
		};
	}

	private static int two(BinaryFunction.Type t) {
		return switch (t) {
			case ADD -> Fn.ADD;
			case SUB -> Fn.SUB;
			case MUL -> Fn.MUL;
			case DIV -> Fn.DIV;
			case MIN -> Fn.MIN;
			case MAX -> Fn.MAX;
		};
	}

	/** The one of two that is always the lower or the higher, if their ranges do not meet: the game leaves the other out. */
	private static DensityFunction only(BinaryFunction b) {
		if (b.type() != BinaryFunction.Type.MIN && b.type() != BinaryFunction.Type.MAX) return null;
		Interval l = b.left().range(), r = b.right().range();
		boolean min = b.type() == BinaryFunction.Type.MIN;
		if (l.max() < r.min()) return min ? b.left() : b.right();
		if (r.max() < l.min()) return min ? b.right() : b.left();
		return null;
	}

	/** What the game makes of a number on one side; -1: nothing special. */
	private static int linear(BinaryFunction.Type t, boolean left) {
		return switch (t) {
			case ADD -> Fn.PLUS;
			case SUB -> left ? Fn.FROM : Fn.PLUS;
			case MUL -> Fn.TIMES;
			case DIV -> left ? Fn.OVER : Fn.TIMES;
			default -> -1;
		};
	}

	private static float linear(BinaryFunction.Type t, boolean left, float k) {
		return left ? k : t == BinaryFunction.Type.SUB ? -k : t == BinaryFunction.Type.DIV ? 1.0F / k : k;
	}

	private Fn make(DensityFunction f) {
		DensityFunction g = plain(f);
		if (g != f) return read(g);
		if (f instanceof CacheFunction c) {
			Fn in = read(c.input());
			return in.flat ? keep(in) : in;
		}
		if (f instanceof ConstantFunction c) return number(c.value());
		if (f instanceof SimpleDensityFunction s) {
			if (s == SimpleDensityFunction.BEARDIFIER) {
				built = true;
				return add(new Fn.Buildings());
			}
			return number(s == SimpleDensityFunction.BLEND_ALPHA ? 1.0F : 0.0F);
		}
		if (f instanceof GradientFunction g2 && g2.axis() == Direction.Axis.Y && g2.tiling() == TilingMode.CLAMP_TO_EDGE) return add(Versed.ramp(g2, game));
		if (f instanceof NoiseFunction n) {
			Stack k = noise(n.noise());
			Fn x = part(n.shiftX()), y = part(n.shiftY()), z = part(n.shiftZ());
			boolean still = n.shiftX().equals(DensityFunctions.zero()) && n.shiftY().equals(DensityFunctions.zero()) && n.shiftZ().equals(DensityFunctions.zero());
			return add(still ? new Fn.Noise(k, k, n.xzScale(), n.yScale()) : new Fn.Shifted(k, k, x, y, z, n.xzScale(), n.yScale()));
		}
		if (f instanceof ShiftNoiseFunction n && (n instanceof ShiftNoiseFunction.Shift || n instanceof ShiftNoiseFunction.ShiftA || n instanceof ShiftNoiseFunction.ShiftB)) {
			Stack k = noise(n.offsetNoise());
			return add(new Fn.Shift(k, k, n instanceof ShiftNoiseFunction.Shift ? 0 : n instanceof ShiftNoiseFunction.ShiftA ? 1 : 2));
		}
		if (f instanceof UnaryFunction u) return add(new Fn.Unary(unary(u.type()), part(u.input())));
		if (f instanceof BinaryFunction b) {
			DensityFunction o = only(b);
			if (o != null) return read(o);
			Fn x = part(b.left()), y = part(b.right());
			boolean left = x instanceof Fn.Const;
			if (left || y instanceof Fn.Const) {
				float k = left ? ((Fn.Const) x).v : ((Fn.Const) y).v;
				Fn in = left ? y : x;
				int kind = linear(b.type(), left);
				if (kind >= 0) return add(new Fn.Linear(kind, linear(b.type(), left, k), in));
				boolean min = b.type() == BinaryFunction.Type.MIN;
				return add(new Fn.Clamp(in, min ? Float.NEGATIVE_INFINITY : k, min ? k : Float.POSITIVE_INFINITY));
			}
			return add(new Fn.Two(two(b.type()), x, y));
		}
		if (f instanceof LerpFunction l) {
			Fn by = part(l.alpha());
			if (by instanceof Fn.Const c && (c.v == 0.0F || c.v == 1.0F)) return read(c.v == 0.0F ? l.first() : l.second());
			return add(new Fn.Lerp(by, part(l.first()), part(l.second())));
		}
		if (f instanceof ClampFunction c) return add(new Fn.Clamp(part(c.input()), c.min(), c.max()));
		if (f instanceof RangeChoiceFunction c) return add(new Fn.Choice(part(c.input()), c.minInclusive(), c.maxExclusive(), part(c.whenInRange()), part(c.whenOutOfRange())));
		if (f instanceof IntervalSelectFunction s) {
			Fn[] of = new Fn[s.functions().size()];
			for (int i = 0; i < of.length; i++) of[i] = part(s.functions().get(i));
			return add(new Fn.Pick(part(s.input()), s.thresholds().toFloatArray(), of));
		}
		if (f instanceof SplineFunction s) return curve(s.spline());
		if (f instanceof BlendedNoise b) return add(new Fn.Terrain(b, new Smeared(b, b.createFbmSet(game.createRandom(BlendedNoise.NOISE_SEED)))));
		if (f instanceof EndIslandFunction) {
			RandomSource r = game.createEndIslandRandom();
			r.consumeCount(17292);
			return add(new Fn.Islands(new Isles(new SimplexNoise(r, true))));
		}
		if (f instanceof DistanceToPointFunction d) return add(new Fn.Far(d.point().getX(), d.point().getY(), d.point().getZ(), d.metric()));
		if (f instanceof FindTopSurfaceFunction t) return flat(new Fn.Top(part(t.density()), part(t.upperBound()), t.lowerBound(), t.cellHeight()));
		if (f instanceof SliceFunction s && s.axis() == Direction.Axis.Y) return flat(new Fn.Slice(read(s.input()), s.coordinate()));
		Interval r = f.range();
		if (r.min() == r.max()) return number(r.min());
		// asked block by block it would take longer than in the game's own way, unless it is the same all over the world
		if (f.domainAxes() == DensityFunction.AXIS_Y) return add(new Fn.Height(add(new Fn.Foreign(f, engine.random.getSampler(f)))));
		throw new Unfit("an unknown function: " + f.getClass().getName());
	}

	/** One number for a whole column that is made of others; buildings would make it a different one in every chunk. */
	private Fn flat(Fn f) {
		if (built) throw new Unfit("buildings in an unusual place");
		return add(f);
	}

	private Fn curve(CubicSpline<SplineFunction.Coordinate> s) {
		if (s instanceof CubicSpline.Constant<SplineFunction.Coordinate> c) return number(c.value());
		if (!(s instanceof CubicSpline.Multipoint<SplineFunction.Coordinate> m)) throw new Unfit("an unknown spline");
		Fn[] v = new Fn[m.values().size()];
		for (int i = 0; i < v.length; i++) v[i] = curve(m.values().get(i));
		Interval r = s.range();
		float room = 1.0E-3F * (1.0F + Math.max(Math.abs(r.min()), Math.abs(r.max())));
		return add(new Fn.Curve(part(m.coordinate().function()), m.locations(), v, m.derivatives(), r.min() - room, r.max() + room));
	}

	/** The same tree seen from inside a cell: what is interpolated comes from its corners. */
	CellFn cell(DensityFunction f) {
		f = plain(f);
		if (f instanceof CacheFunction c) return cell(c.input());
		DensityFunction inner = Versed.between(f, engine);
		if (inner != null) {
			int step = engine.step, i = 0;
			Fn in = read(inner);
			if (in instanceof Fn.Const c) return new CellFn.Const(c.v);
			while (i < corners.size() && (corners.get(i) != in || steps.get(i) != step)) i++;
			if (i == corners.size()) {
				corners.add(in);
				steps.add(step);
			}
			return new CellFn.Mix(i);
		}
		if (f instanceof UnaryFunction u) return new CellFn.Unary(unary(u.type()), cell(u.input()));
		if (f instanceof BinaryFunction b) {
			DensityFunction o = only(b);
			if (o != null) return cell(o);
			CellFn x = cell(b.left()), y = cell(b.right());
			boolean left = x instanceof CellFn.Const;
			if (left || y instanceof CellFn.Const) {
				float k = left ? ((CellFn.Const) x).v : ((CellFn.Const) y).v;
				CellFn in = left ? y : x;
				int kind = linear(b.type(), left);
				if (kind == Fn.PLUS && k == 0.0F) return in;
				if (kind >= 0) return new CellFn.Linear(kind, linear(b.type(), left, k), in);
				boolean min = b.type() == BinaryFunction.Type.MIN;
				return new CellFn.Clamp(in, min ? Float.NEGATIVE_INFINITY : k, min ? k : Float.POSITIVE_INFINITY);
			}
			return new CellFn.Two(two(b.type()), x, y);
		}
		if (f == SimpleDensityFunction.BEARDIFIER) {
			built = true;
			return new CellFn.Buildings();
		}
		if (f instanceof ClampFunction c) return new CellFn.Clamp(cell(c.input()), c.min(), c.max());
		if (f instanceof RangeChoiceFunction c) return new CellFn.Choice(cell(c.input()), c.minInclusive(), c.maxExclusive(), cell(c.whenInRange()), cell(c.whenOutOfRange()));
		Fn r = read(f);
		if (r instanceof Fn.Const c) return new CellFn.Const(c.v);
		return r instanceof Fn.Ramp p ? new CellFn.Rise(p) : r instanceof Fn.Height h ? new CellFn.Tall(h) : r.flat ? new CellFn.Level(r, plans++) : new CellFn.At(r);
	}
}
