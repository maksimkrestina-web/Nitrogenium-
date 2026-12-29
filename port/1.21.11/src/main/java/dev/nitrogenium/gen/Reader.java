package dev.nitrogenium.gen;

import net.minecraft.util.CubicSpline;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Turns the game's trees of density functions, the ones of data packs included, into {@link Fn}s and {@link CellFn}s. */
final class Reader {
	/** A tree that means something else depending on who asks first. The game keeps such a world to itself. */
	static final class Unfit extends RuntimeException {
		Unfit(String why) {
			super(why, null, false, false);
		}
	}

	private final Engine engine;
	private final Map<DensityFunction, Fn> seen = new IdentityHashMap<>();
	private final Map<Object, Fn> equal = new HashMap<>();
	private final Map<NormalNoise, Normal> noises = new IdentityHashMap<>();
	private final Map<Fn, Integer> asked = new IdentityHashMap<>();
	final List<Fn> kept = new ArrayList<>(), corners = new ArrayList<>();
	int lazy, shares;

	Reader(Engine engine) {
		this.engine = engine;
	}

	private static int two(String name) {
		return switch (name) {
			case "add" -> Fn.ADD;
			case "mul" -> Fn.MUL;
			case "min" -> Fn.MIN;
			case "max" -> Fn.MAX;
			default -> throw new Unfit("an unknown function of two: " + name);
		};
	}

	private static int unary(String name) {
		return switch (name) {
			case "abs" -> Fn.ABS;
			case "square" -> Fn.SQUARE;
			case "cube" -> Fn.CUBE;
			case "half_negative" -> Fn.HALF;
			case "quarter_negative" -> Fn.QUARTER;
			case "invert" -> Fn.INVERT;
			case "squeeze" -> Fn.SQUEEZE;
			default -> throw new Unfit("an unknown function of one: " + name);
		};
	}

	private Normal noise(DensityFunction.NoiseHolder h) {
		return h.noise() == null ? null : noises.computeIfAbsent(h.noise(), Normal::new);
	}

	private Fn add(Fn f) {
		Fn old = equal.putIfAbsent(f.key(), f);
		if (old != null) return old;
		f.engine = engine;
		if (f.flat && !(f instanceof Fn.Const) && !(f instanceof Fn.Kept)) f.lazy = lazy++;
		return f;
	}

	/** Keeps a flat function in the atlas. */
	Fn keep(Fn f, boolean rounds) {
		if (!f.flat) throw new Unfit("a flat cache over something that has a height");
		if (f instanceof Fn.Const || f instanceof Fn.Kept k && k.rounds == rounds) return f;
		Fn k = add(new Fn.Kept(f, rounds));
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
			r = make(f);
			seen.put(f, r);
		}
		return r;
	}

	private Fn make(DensityFunction f) {
		if (f instanceof DensityFunctions.HolderHolder h) return read(h.function().value());
		if (f instanceof DensityFunctions.MarkerOrMarked m) {
			Fn in = read(m.wrapped());
			return switch (m.type().getSerializedName()) {
				case "flat_cache" -> keep(in, true);
				case "cache_2d" -> {
					if (!in.flat) throw new Unfit("a cache by column over something that has a height");
					yield in;
				}
				default -> in;
			};
		}
		if (f instanceof DensityFunctions.BlendDensity b) return read(b.input());
		if (f == DensityFunctions.BlendAlpha.INSTANCE) return add(new Fn.Const(1.0));
		if (f == DensityFunctions.BlendOffset.INSTANCE || f == DensityFunctions.BeardifierMarker.INSTANCE) return add(new Fn.Const(0.0));
		if (f instanceof DensityFunctions.Constant c) return add(new Fn.Const(c.value()));
		if (f instanceof DensityFunctions.YClampedGradient g) return add(new Fn.Ramp(g.fromY(), g.toY(), g.fromValue(), g.toValue()));
		if (f instanceof DensityFunctions.MulOrAdd m) return add(new Fn.Linear(m.specificType() == DensityFunctions.MulOrAdd.Type.MUL, m.argument(), part(m.input())));
		if (f instanceof DensityFunctions.Ap2 a) return add(new Fn.Two(two(a.type().getSerializedName()), part(a.argument1()), part(a.argument2()), a.argument2().minValue(), a.argument2().maxValue()));
		if (f instanceof DensityFunctions.Mapped m) return add(new Fn.Unary(unary(m.type().getSerializedName()), part(m.input())));
		if (f instanceof DensityFunctions.Clamp c) return add(new Fn.Clamp(part(c.input()), c.minValue(), c.maxValue()));
		if (f instanceof DensityFunctions.RangeChoice c) return add(new Fn.Choice(part(c.input()), c.minInclusive(), c.maxExclusive(), part(c.whenInRange()), part(c.whenOutOfRange())));
		if (f instanceof DensityFunctions.Noise n) {
			Normal k = noise(n.noise());
			return add(k == null ? new Fn.Const(0.0) : new Fn.Noise(n.noise().noise(), k, n.xzScale(), n.yScale()));
		}
		if (f instanceof DensityFunctions.ShiftedNoise n) {
			Normal k = noise(n.noise());
			return add(k == null ? new Fn.Const(0.0) : new Fn.Shifted(n.noise().noise(), k, part(n.shiftX()), part(n.shiftY()), part(n.shiftZ()), n.xzScale(), n.yScale()));
		}
		if (f instanceof DensityFunctions.ShiftNoise n && (n instanceof DensityFunctions.Shift || n instanceof DensityFunctions.ShiftA || n instanceof DensityFunctions.ShiftB)) {
			Normal k = noise(n.offsetNoise());
			return add(k == null ? new Fn.Const(0.0) : new Fn.Shift(n.offsetNoise().noise(), k, n instanceof DensityFunctions.Shift ? 0 : n instanceof DensityFunctions.ShiftA ? 1 : 2));
		}
		if (f instanceof DensityFunctions.WeirdScaledSampler w) {
			Normal k = noise(w.noise());
			if (k == null) return add(new Fn.Foreign(f, false));
			return add(new Fn.Rare(w.noise().noise(), part(w.input()), k, w.rarityValueMapper() == DensityFunctions.WeirdScaledSampler.RarityValueMapper.TYPE2));
		}
		if (f instanceof DensityFunctions.Spline s) return curve(s.spline(), s.minValue(), s.maxValue());
		if (f instanceof BlendedNoise b) return add(new Fn.Terrain(b, new Smeared(b)));
		if (f instanceof DensityFunctions.EndIslandDensityFunction) return add(new Fn.Foreign(f, true));
		if (f instanceof DensityFunctions.FindTopSurface t) return add(new Fn.Top(part(t.density()), part(t.upperBound()), t.lowerBound(), t.cellHeight()));
		return add(new Fn.Foreign(f, false));
	}

	private Fn curve(CubicSpline<DensityFunctions.Spline.Point, DensityFunctions.Spline.Coordinate> s, double lo, double hi) {
		if (s instanceof CubicSpline.Constant<DensityFunctions.Spline.Point, DensityFunctions.Spline.Coordinate> c) return add(new Fn.Const(c.value()));
		if (!(s instanceof CubicSpline.Multipoint<DensityFunctions.Spline.Point, DensityFunctions.Spline.Coordinate> m)) throw new Unfit("an unknown spline");
		Fn[] v = new Fn[m.values().size()];
		for (int i = 0; i < v.length; i++) {
			CubicSpline<DensityFunctions.Spline.Point, DensityFunctions.Spline.Coordinate> k = m.values().get(i);
			v[i] = curve(k, k.minValue(), k.maxValue());
		}
		return add(new Fn.Curve(part(m.coordinate().function().value()), m.locations(), v, m.derivatives(), lo - 1.0E-3 * (1.0 + Math.abs(lo)), hi + 1.0E-3 * (1.0 + Math.abs(hi))));
	}

	/** The same tree seen from inside a cell: what is interpolated comes from its corners. */
	CellFn cell(DensityFunction f) {
		if (f instanceof DensityFunctions.HolderHolder h) return cell(h.function().value());
		if (f instanceof DensityFunctions.MarkerOrMarked m) {
			String type = m.type().getSerializedName();
			if (type.equals("interpolated")) {
				Fn in = read(m.wrapped());
				if (in instanceof Fn.Const c) return new CellFn.Const(c.v);
				int i = corners.indexOf(in);
				if (i < 0) {
					i = corners.size();
					corners.add(in);
				}
				return new CellFn.Mix(i);
			}
			if (type.equals("flat_cache") || type.equals("cache_2d")) return new CellFn.At(read(f));
			return cell(m.wrapped());
		}
		if (f instanceof DensityFunctions.BlendDensity b) return cell(b.input());
		if (f instanceof DensityFunctions.MulOrAdd m) return new CellFn.Linear(m.specificType() == DensityFunctions.MulOrAdd.Type.MUL, m.argument(), cell(m.input()));
		if (f instanceof DensityFunctions.Ap2 a) return new CellFn.Two(two(a.type().getSerializedName()), cell(a.argument1()), cell(a.argument2()), a.argument2().minValue(), a.argument2().maxValue());
		if (f instanceof DensityFunctions.Mapped m) return new CellFn.Unary(unary(m.type().getSerializedName()), cell(m.input()));
		if (f instanceof DensityFunctions.Clamp c) return new CellFn.Clamp(cell(c.input()), c.minValue(), c.maxValue());
		if (f instanceof DensityFunctions.RangeChoice c) return new CellFn.Choice(cell(c.input()), c.minInclusive(), c.maxExclusive(), cell(c.whenInRange()), cell(c.whenOutOfRange()));
		Fn r = read(f);
		return r instanceof Fn.Const c ? new CellFn.Const(c.v) : new CellFn.At(r);
	}
}
