package dev.nitrogenium.gen;

import net.minecraft.util.CubicSpline;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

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
	private int plans;
	/**
	 * What a function depends on besides the place: the buildings of the chunk; who asked about the same column before; that
	 * the place lies in the chunk that is being made; which block of a cell was asked about first.
	 */
	static final int BUILDINGS = 1, ORDER = 2, INSIDE = 4, FIRST = 8;
	/** what holds for something that has been read since this was last cleared, and for every single function */
	int needs;
	private final Map<DensityFunction, Integer> needed = new IdentityHashMap<>();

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
			int before = needs;
			needs = 0;
			r = make(f);
			seen.put(f, r);
			if (needs != 0) needed.put(f, needs);
			needs |= before;
		} else {
			needs |= needed.getOrDefault(f, 0);
		}
		return r;
	}

	private Fn make(DensityFunction f) {
		if (f instanceof DensityFunctions.HolderHolder h) return read(h.function().value());
		if (f instanceof DensityFunctions.MarkerOrMarked m) {
			Fn in = read(m.wrapped());
			return switch (m.type().getSerializedName()) {
				case "flat_cache" -> {
					needs &= ~FIRST;
					if (in.flat) yield keep(in, true);
					// in the chunk itself the game asks at height zero, once for every four by four blocks
					needs = needs & ~(ORDER | FIRST) | INSIDE;
					yield keep(level(new Fn.Slice(in, 0)), true);
				}
				case "cache_2d" -> {
					if (!in.flat) needs |= ORDER;
					yield in;
				}
				case "cache_once" -> {
					if (!steady(in)) needs |= FIRST;
					yield in;
				}
				default -> in;
			};
		}
		if (f instanceof DensityFunctions.BlendDensity b) return read(b.input());
		if (f == DensityFunctions.BlendAlpha.INSTANCE) return add(new Fn.Const(1.0));
		if (f == DensityFunctions.BlendOffset.INSTANCE) return add(new Fn.Const(0.0));
		if (f == DensityFunctions.BeardifierMarker.INSTANCE) {
			needs |= BUILDINGS;
			return add(new Fn.Buildings());
		}
		if (f instanceof DensityFunctions.Constant c) return add(new Fn.Const(c.value()));
		if (f instanceof DensityFunctions.YClampedGradient g) return add(new Fn.Ramp(g.fromY(), g.toY(), g.fromValue(), g.toValue()));
		if (f instanceof DensityFunctions.MulOrAdd m) return add(new Fn.Linear(m.specificType() == DensityFunctions.MulOrAdd.Type.MUL, m.argument(), part(m.input())));
		if (f instanceof DensityFunctions.Ap2 a) {
			Fn x = part(a.argument1());
			int before = needs;
			needs = 0;
			Fn y = part(a.argument2());
			boolean open = (needs & BUILDINGS) != 0; // they know no limits
			needs |= before;
			return add(new Fn.Two(two(a.type().getSerializedName()), x, y, open ? Double.NEGATIVE_INFINITY : a.argument2().minValue(), open ? Double.POSITIVE_INFINITY : a.argument2().maxValue()));
		}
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
		if (f instanceof DensityFunctions.FindTopSurface t) return level(new Fn.Top(part(t.density()), part(t.upperBound()), t.lowerBound(), t.cellHeight()));
		if (f.minValue() == f.maxValue()) return add(new Fn.Const(f.minValue()));
		if (fixed(f)) return add(new Fn.Const(f.compute(new DensityFunction.SinglePointContext(0, 0, 0))));
		Fn through = through(f);
		if (through != null) return through;
		// for every chunk the game makes copies of all functions that know what has been interpolated there; none of that is here
		throw new Unfit("an unknown function: " + f.getClass().getName());
	}

	/** Whether an unknown function of other functions comes out the same everywhere because all of those do. */
	private boolean fixed(DensityFunction f) {
		if (!f.getClass().isRecord()) return false;
		try {
			for (RecordComponent c : f.getClass().getRecordComponents()) {
				if (c.getType().isPrimitive()) continue;
				if (!DensityFunction.class.isAssignableFrom(c.getType())) return false;
				Method m = c.getAccessor();
				m.setAccessible(true);
				if (!(read((DensityFunction) m.invoke(f)) instanceof Fn.Const)) return false;
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			return false;
		}
		Random r = new Random(1);
		double v = f.compute(new DensityFunction.SinglePointContext(0, 0, 0));
		for (int i = 0; i < 500; i++) {
			if (f.compute(new DensityFunction.SinglePointContext(r.nextInt(200000) - 100000, engine.minY + r.nextInt(engine.height), r.nextInt(200000) - 100000)) != v) return false;
		}
		return true;
	}

	/**
	 * An unknown function that only does something with the number another one gives it: the same function is made once
	 * more around a place holder, and has to give the same as the first at places picked at random.
	 */
	private Fn through(DensityFunction f) {
		if (!f.getClass().isRecord()) return null;
		try {
			RecordComponent[] parts = f.getClass().getRecordComponents();
			Object[] v = new Object[parts.length];
			Class<?>[] types = new Class<?>[parts.length];
			DensityFunction input = null;
			for (int i = 0; i < parts.length; i++) {
				Method m = parts[i].getAccessor();
				m.setAccessible(true);
				v[i] = m.invoke(f);
				types[i] = parts[i].getType();
				if (types[i].isPrimitive()) continue;
				if (types[i] != DensityFunction.class || input != null) return null;
				input = (DensityFunction) v[i];
				v[i] = Fn.Through.CARRIED;
			}
			if (input == null) return null;
			var made = f.getClass().getDeclaredConstructor(types);
			made.setAccessible(true);
			DensityFunction of = (DensityFunction) made.newInstance(v);
			Random r = new Random(1);
			Spot s = new Spot();
			for (int i = 0; i < 500; i++) {
				s.to(r.nextInt(200000) - 100000, engine.minY + r.nextInt(engine.height), r.nextInt(200000) - 100000);
				double game = f.compute(s);
				s.carried = input.compute(s);
				s.to(r.nextInt(2000) - 1000, engine.minY + r.nextInt(engine.height), r.nextInt(2000) - 1000);
				if (Double.doubleToLongBits(of.compute(s)) != Double.doubleToLongBits(game)) return null;
			}
			return add(new Fn.Through(f, of, part(input)));
		} catch (ReflectiveOperationException | RuntimeException e) {
			if (e instanceof Unfit u) throw u;
			return null;
		}
	}

	/** One number for a whole column that is made of others; buildings would make it a different one in every chunk. */
	private Fn level(Fn f) {
		if ((needs & BUILDINGS) != 0) throw new Unfit("buildings in an unusual place");
		return add(f);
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

	/** Whether a function is the same at all blocks of a cell. */
	private boolean steady(Fn f) {
		return f instanceof Fn.Const || engine.cellW == 4 && f instanceof Fn.Kept k && k.rounds;
	}

	/** The same tree seen from inside a cell: what is interpolated comes from its corners. */
	CellFn cell(DensityFunction f) {
		return cell(f, false);
	}

	/**
	 * single: the game asks for one block after another instead of the whole cell. A value that is only to be worked out
	 * once is then that of the first block it was asked for, all through the cell.
	 */
	private CellFn cell(DensityFunction f, boolean single) {
		if (f instanceof DensityFunctions.HolderHolder h) return cell(h.function().value(), single);
		if (f instanceof DensityFunctions.MarkerOrMarked m) {
			String type = m.type().getSerializedName();
			if (type.equals("interpolated")) {
				int before = needs;
				needs = 0;
				Fn in = read(m.wrapped());
				needs = needs & ~FIRST | before;
				if (in instanceof Fn.Const c) return new CellFn.Const(c.v);
				int i = corners.indexOf(in);
				if (i < 0) {
					i = corners.size();
					corners.add(in);
				}
				return new CellFn.Mix(i);
			}
			if (type.equals("flat_cache") || type.equals("cache_2d")) return plain(read(f));
			CellFn in = cell(m.wrapped(), single);
			if (single && type.equals("cache_once") && !(in instanceof CellFn.Const) && !(in instanceof CellFn.Level l && steady(l.fn))) needs |= FIRST;
			return in;
		}
		if (f instanceof DensityFunctions.BlendDensity b) return cell(b.input(), single);
		if (f instanceof DensityFunctions.MulOrAdd m) return new CellFn.Linear(m.specificType() == DensityFunctions.MulOrAdd.Type.MUL, m.argument(), cell(m.input(), single));
		if (f instanceof DensityFunctions.Ap2 a) {
			CellFn x = cell(a.argument1(), single);
			int before = needs;
			needs = 0;
			CellFn y = cell(a.argument2(), single || a.type() != DensityFunctions.TwoArgumentSimpleFunction.Type.ADD);
			boolean open = (needs & BUILDINGS) != 0;
			needs |= before;
			return new CellFn.Two(two(a.type().getSerializedName()), x, y, open ? Double.NEGATIVE_INFINITY : a.argument2().minValue(), open ? Double.POSITIVE_INFINITY : a.argument2().maxValue());
		}
		if (f == DensityFunctions.BeardifierMarker.INSTANCE) {
			needs |= BUILDINGS;
			return new CellFn.Buildings();
		}
		if (f instanceof DensityFunctions.Mapped m) return new CellFn.Unary(unary(m.type().getSerializedName()), cell(m.input(), single));
		if (f instanceof DensityFunctions.Clamp c) return new CellFn.Clamp(cell(c.input(), single), c.minValue(), c.maxValue());
		if (f instanceof DensityFunctions.RangeChoice c) return new CellFn.Choice(cell(c.input(), single), c.minInclusive(), c.maxExclusive(), cell(c.whenInRange(), true), cell(c.whenOutOfRange(), true));
		return plain(read(f));
	}

	/** A function that every block asks for itself. */
	private CellFn plain(Fn f) {
		return f instanceof Fn.Const c ? new CellFn.Const(c.v) : f.flat ? new CellFn.Level(f, plans++) : new CellFn.At(f);
	}
}
