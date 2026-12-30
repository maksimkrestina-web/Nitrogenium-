package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.DensityFunction;

import java.util.Arrays;

/**
 * The game's density functions, asked for a whole column of heights at a time. A function that does not depend on the
 * height is worked out once per column, one that several others share once per row, and a branch that no height takes
 * is never looked at. The results are the game's to the last bit.
 */
abstract class Fn {
	/** does not depend on the height */
	boolean flat;
	/** place in the atlas, among the values worked out once per column, among the rows kept per column; -1: none */
	int slot = -1, lazy = -1, share = -1;
	/** the function rounds down to the grid of four blocks near the chunk that is being made */
	boolean rounds;
	/** true limits of the value, a little wide */
	double lo = Double.NEGATIVE_INFINITY, hi = Double.POSITIVE_INFINITY;
	Engine engine;

	/** The value at one point. */
	abstract double one(Spot s);

	/** The value at one point, from the atlas if it is there. */
	final double at(Spot s) {
		if (slot >= 0) {
			if (slot < s.ready) return s.flat[slot];
			if (rounds && s.wide > 0 && s.rounded()) return engine.atlas.at(s.x >> 2, s.z >> 2).v[slot];
		}
		return one(s);
	}

	/** The value of a kept or constant function from the kept values of a column. */
	final double kept(double[] v) {
		return slot >= 0 ? v[slot] : ((Const) this).v;
	}

	/** The one value of a flat function in this column. */
	final double level(Column c) {
		if (slot >= 0) return c.spot.flat[slot];
		if (lazy < 0) return one(c.spot);
		if (!c.known[lazy]) {
			c.own[lazy] = one(c.spot);
			c.known[lazy] = true;
		}
		return c.own[lazy];
	}

	/** o[a..b) for the heights of the column. */
	final void fill(Column c, double[] o, int a, int b) {
		if (a >= b) return;
		if (flat) {
			Arrays.fill(o, a, b, level(c));
			return;
		}
		if (share < 0) {
			row(c, o, a, b);
			return;
		}
		double[] s = c.shared[share];
		int f = c.from[share], t = c.to[share];
		if (f == t) {
			row(c, s, f = a, t = b);
		} else {
			if (a < f) {
				row(c, s, a, f);
				f = a;
			}
			if (b > t) {
				row(c, s, t, b);
				t = b;
			}
		}
		c.from[share] = f;
		c.to[share] = t;
		System.arraycopy(s, a, o, a, b - a);
	}

	void row(Column c, double[] o, int a, int b) {
		Spot s = c.spot;
		for (int k = a; k < b; k++) {
			s.y = engine.heights[k];
			o[k] = one(s);
		}
	}

	/** Limits of the value at every height that cost next to nothing: what is flat is exact, noise is as wide as it can be. */
	void range(Column c, double[] l, double[] h, int a, int b) {
		if (flat) {
			double v = level(c);
			Arrays.fill(l, a, b, v);
			Arrays.fill(h, a, b, v);
		} else {
			Arrays.fill(l, a, b, lo);
			Arrays.fill(h, a, b, hi);
		}
	}

	static double times(double a, double b) {
		return a == 0.0 || b == 0.0 ? 0.0 : a * b;
	}

	/** An equal function that has been made already is used again. */
	abstract Object key();

	static final class Const extends Fn {
		final double v;

		Const(double v) {
			this.v = v;
			flat = true;
			lo = hi = v;
		}

		@Override
		double one(Spot s) {
			return v;
		}

		@Override
		Object key() {
			return java.util.List.of("const", Double.doubleToRawLongBits(v));
		}
	}

	/** What buildings do to the ground around them, where some data pack has it interpolated with everything else. */
	static final class Buildings extends Fn {
		@Override
		double one(Spot s) {
			return s.near == null ? 0.0 : s.near.compute(s);
		}

		@Override
		void range(Column c, double[] l, double[] h, int a, int b) {
			row(c, l, a, b);
			System.arraycopy(l, a, h, a, b - a);
		}

		@Override
		Object key() {
			return "buildings";
		}
	}

	/** From one value at the bottom to another at the top. */
	static final class Ramp extends Fn {
		final double from, to, a, b;
		private volatile double[] table;

		Ramp(int from, int to, double a, double b) {
			this.from = from;
			this.to = to;
			this.a = a;
			this.b = b;
			lo = Math.min(a, b);
			hi = Math.max(a, b);
		}

		@Override
		double one(Spot s) {
			return Num.clampedMap(s.y, from, to, a, b);
		}

		private double[] table() {
			double[] t = table;
			if (t == null) {
				t = new double[engine.levels];
				for (int i = 0; i < t.length; i++) t[i] = Num.clampedMap(engine.heights[i], from, to, a, b);
				table = t;
			}
			return t;
		}

		@Override
		void row(Column c, double[] o, int f, int t) {
			System.arraycopy(table(), f, o, f, t - f);
		}

		@Override
		void range(Column c, double[] l, double[] h, int f, int t) {
			System.arraycopy(table(), f, l, f, t - f);
			System.arraycopy(table(), f, h, f, t - f);
		}

		@Override
		Object key() {
			return java.util.List.of("ramp", from, to, a, b);
		}
	}

	static final class Noise extends Fn {
		final Object source;
		final Normal noise;
		final double xz, y;
		private Normal.Rows rows;

		Noise(Object source, Normal noise, double xz, double y) {
			this.source = source;
			this.noise = noise;
			this.xz = xz;
			this.y = y;
			flat = y == 0.0;
			lo = -noise.max;
			hi = noise.max;
		}

		@Override
		double one(Spot s) {
			return noise.at(s.x * xz, s.y * y, s.z * xz);
		}

		@Override
		void row(Column c, double[] o, int a, int b) {
			Normal.Rows r = rows;
			if (r == null) rows = r = noise.rows(engine.scaled(y, 0.0));
			noise.column(c.spot.x * xz, c.spot.z * xz, r, o, a, b, c.take());
			c.give(1);
		}

		@Override
		Object key() {
			return java.util.List.of("noise", System.identityHashCode(source), xz, y);
		}
	}

	/** Noise whose coordinates are pushed about by other functions. */
	static final class Shifted extends Fn {
		final Object source;
		final Normal noise;
		final Fn sx, sy, sz;
		final double xz, y;
		private Normal.Rows rows;

		Shifted(Object source, Normal noise, Fn sx, Fn sy, Fn sz, double xz, double y) {
			this.source = source;
			this.noise = noise;
			this.sx = sx;
			this.sy = sy;
			this.sz = sz;
			this.xz = xz;
			this.y = y;
			flat = sx.flat && sy.flat && sz.flat && y == 0.0;
			lo = -noise.max;
			hi = noise.max;
		}

		@Override
		double one(Spot s) {
			return noise.at(s.x * xz + sx.at(s), s.y * y + sy.at(s), s.z * xz + sz.at(s));
		}

		@Override
		void row(Column c, double[] o, int a, int b) {
			if (!sx.flat || !sz.flat || !(sy instanceof Const k)) {
				super.row(c, o, a, b);
				return;
			}
			Normal.Rows r = rows;
			if (r == null) rows = r = noise.rows(engine.scaled(y, k.v));
			noise.column(c.spot.x * xz + sx.level(c), c.spot.z * xz + sz.level(c), r, o, a, b, c.take());
			c.give(1);
		}

		@Override
		Object key() {
			return java.util.List.of("shifted", System.identityHashCode(source), sx, sy, sz, xz, y);
		}
	}

	/** The pushing itself; kind 0: x, y, z; 1: x, 0, z; 2: z, x, 0. */
	static final class Shift extends Fn {
		final Object source;
		final Normal noise;
		final int kind;

		Shift(Object source, Normal noise, int kind) {
			this.source = source;
			this.noise = noise;
			this.kind = kind;
			flat = kind != 0;
			lo = -noise.max * 4.0;
			hi = noise.max * 4.0;
		}

		@Override
		double one(Spot s) {
			return switch (kind) {
				case 0 -> noise.at(s.x * 0.25, s.y * 0.25, s.z * 0.25);
				case 1 -> noise.at(s.x * 0.25, 0.0 * 0.25, s.z * 0.25);
				default -> noise.at(s.z * 0.25, s.x * 0.25, 0.0 * 0.25);
			} * 4.0;
		}

		@Override
		Object key() {
			return java.util.List.of("shift", System.identityHashCode(source), kind);
		}
	}

	static final class Terrain extends Fn {
		final DensityFunction source;
		final Smeared noise;
		private Smeared.Rows rows;

		Terrain(DensityFunction source, Smeared noise) {
			this.source = source;
			this.noise = noise;
			lo = -Smeared.MAX;
			hi = Smeared.MAX;
		}

		@Override
		double one(Spot s) {
			return source.compute(s);
		}

		@Override
		void row(Column c, double[] o, int a, int b) {
			Smeared.Rows r = rows;
			if (r == null) rows = r = noise.rows(engine.scaled(1.0, 0.0));
			noise.column(c.spot.x, c.spot.z, r, o, a, b, c.take(), c.take(), c.take());
			c.give(3);
		}

		@Override
		Object key() {
			return java.util.List.of("terrain", System.identityHashCode(source));
		}
	}

	/** A function this mod does not know: asked point by point, as the game does. */
	static final class Foreign extends Fn {
		final DensityFunction source;

		Foreign(DensityFunction source, boolean flat) {
			this.source = source;
			this.flat = flat;
		}

		@Override
		double one(Spot s) {
			return source.compute(s);
		}

		@Override
		Object key() {
			return java.util.List.of("foreign", System.identityHashCode(source));
		}
	}

	/** A function of another mod that makes one number out of another and does not look at the place. */
	static final class Through extends Fn {
		/** stands in the function instead of what it was made around */
		static final DensityFunction CARRIED = new DensityFunction.SimpleFunction() {
			@Override
			public double compute(DensityFunction.FunctionContext c) {
				return ((Spot) c).carried;
			}

			@Override
			public double minValue() {
				return Double.NEGATIVE_INFINITY;
			}

			@Override
			public double maxValue() {
				return Double.POSITIVE_INFINITY;
			}

			@Override
			public net.minecraft.util.KeyDispatchDataCodec<? extends DensityFunction> codec() {
				throw new UnsupportedOperationException();
			}
		};
		final DensityFunction source, of;
		final Fn input;

		Through(DensityFunction source, DensityFunction of, Fn input) {
			this.source = source;
			this.of = of;
			this.input = input;
			flat = input.flat;
		}

		@Override
		double one(Spot s) {
			s.carried = input.at(s);
			return of.compute(s);
		}

		@Override
		Object key() {
			return java.util.List.of("through", System.identityHashCode(source));
		}
	}

	/** Noise that is stretched where another function says the caves are rare. */
	static final class Rare extends Fn {
		private static final double[] CAVE = {0.75, 1.0, 1.5, 2.0}, TUNNEL = {0.5, 0.75, 1.0, 2.0, 3.0};
		final Object source;
		final Fn input;
		final Normal noise;
		final boolean tunnel;
		private final Normal.Rows[] rows = new Normal.Rows[5];

		Rare(Object source, Fn input, Normal noise, boolean tunnel) {
			this.source = source;
			this.input = input;
			this.noise = noise;
			this.tunnel = tunnel;
			lo = 0.0;
			hi = noise.max * (tunnel ? 3.0 : 2.0);
		}

		private int kind(double d) {
			if (tunnel) return d < -0.75 ? 0 : d < -0.5 ? 1 : d < 0.5 ? 2 : d < 0.75 ? 3 : 4;
			return d < -0.5 ? 0 : d < 0.0 ? 1 : d < 0.5 ? 2 : 3;
		}

		@Override
		double one(Spot s) {
			double e = (tunnel ? TUNNEL : CAVE)[kind(input.at(s))];
			return e * Math.abs(noise.at(s.x / e, s.y / e, s.z / e));
		}

		@Override
		void row(Column c, double[] o, int a, int b) {
			double[] in = c.take(), spare = c.take(), by = tunnel ? TUNNEL : CAVE;
			input.fill(c, in, a, b);
			for (int i = a; i < b; ) {
				int k = kind(in[i]), j = i + 1;
				while (j < b && kind(in[j]) == k) j++;
				double e = by[k];
				Normal.Rows r = rows[k];
				if (r == null) {
					double[] y = new double[engine.levels];
					for (int q = 0; q < y.length; q++) y[q] = engine.heights[q] / e;
					rows[k] = r = noise.rows(y);
				}
				noise.column(c.spot.x / e, c.spot.z / e, r, o, i, j, spare);
				for (; i < j; i++) o[i] = e * Math.abs(o[i]);
			}
			c.give(2);
		}

		@Override
		Object key() {
			return java.util.List.of("rare", System.identityHashCode(source), input, tunnel);
		}
	}

	static final int ABS = 0, SQUARE = 1, CUBE = 2, HALF = 3, QUARTER = 4, INVERT = 5, SQUEEZE = 6;

	static double unary(int kind, double d) {
		return switch (kind) {
			case ABS -> Math.abs(d);
			case SQUARE -> d * d;
			case CUBE -> d * d * d;
			case HALF -> d > 0.0 ? d : d * 0.5;
			case QUARTER -> d > 0.0 ? d : d * 0.25;
			case INVERT -> 1.0 / d;
			default -> {
				double e = Num.clamp(d, -1.0, 1.0);
				yield e / 2.0 - e * e * e / 24.0;
			}
		};
	}

	static void unary(int kind, double[] o, int a, int b) {
		switch (kind) {
			case ABS -> {
				for (int i = a; i < b; i++) o[i] = Math.abs(o[i]);
			}
			case SQUARE -> {
				for (int i = a; i < b; i++) o[i] = o[i] * o[i];
			}
			case CUBE -> {
				for (int i = a; i < b; i++) o[i] = o[i] * o[i] * o[i];
			}
			default -> {
				for (int i = a; i < b; i++) o[i] = unary(kind, o[i]);
			}
		}
	}

	/** Limits after the function; r holds the lower and the upper one. */
	static void unaryRange(int kind, double l, double h, double[] r) {
		double x = unary(kind, l), y = unary(kind, h);
		if (kind == ABS || kind == SQUARE) {
			r[0] = l <= 0.0 && h >= 0.0 ? 0.0 : Math.min(x, y);
			r[1] = Math.max(x, y);
		} else if (kind == INVERT) {
			boolean through = l <= 0.0 && h >= 0.0;
			r[0] = through ? Double.NEGATIVE_INFINITY : y;
			r[1] = through ? Double.POSITIVE_INFINITY : x;
		} else {
			r[0] = x;
			r[1] = y;
		}
	}

	static final class Unary extends Fn {
		final int kind;
		final Fn input;

		Unary(int kind, Fn input) {
			this.kind = kind;
			this.input = input;
			flat = input.flat;
			double[] r = new double[2];
			unaryRange(kind, input.lo, input.hi, r);
			lo = r[0];
			hi = r[1];
		}

		@Override
		double one(Spot s) {
			return unary(kind, input.at(s));
		}

		@Override
		void row(Column c, double[] o, int a, int b) {
			input.fill(c, o, a, b);
			unary(kind, o, a, b);
		}

		@Override
		void range(Column c, double[] l, double[] h, int a, int b) {
			input.range(c, l, h, a, b);
			double[] r = c.take();
			for (int i = a; i < b; i++) {
				unaryRange(kind, l[i], h[i], r);
				l[i] = r[0];
				h[i] = r[1];
			}
			c.give(1);
		}

		@Override
		Object key() {
			return java.util.List.of("unary", kind, input);
		}
	}

	/** Times or plus a number. */
	static final class Linear extends Fn {
		final boolean times;
		final double k;
		final Fn input;

		Linear(boolean times, double k, Fn input) {
			this.times = times;
			this.k = k;
			this.input = input;
			flat = input.flat;
			double a = times ? times(input.lo, k) : input.lo + k, b = times ? times(input.hi, k) : input.hi + k;
			lo = Math.min(a, b);
			hi = Math.max(a, b);
		}

		@Override
		double one(Spot s) {
			double d = input.at(s);
			return times ? d * k : d + k;
		}

		@Override
		void row(Column c, double[] o, int a, int b) {
			input.fill(c, o, a, b);
			if (times) for (int i = a; i < b; i++) o[i] = o[i] * k;
			else for (int i = a; i < b; i++) o[i] = o[i] + k;
		}

		@Override
		void range(Column c, double[] l, double[] h, int a, int b) {
			input.range(c, l, h, a, b);
			for (int i = a; i < b; i++) {
				double x = times ? times(l[i], k) : l[i] + k, y = times ? times(h[i], k) : h[i] + k;
				l[i] = Math.min(x, y);
				h[i] = Math.max(x, y);
			}
		}

		@Override
		Object key() {
			return java.util.List.of("linear", times, Double.doubleToRawLongBits(k), input);
		}
	}

	static final class Clamp extends Fn {
		final double a, b;
		final Fn input;

		Clamp(Fn input, double a, double b) {
			this.input = input;
			this.a = a;
			this.b = b;
			flat = input.flat;
			lo = Num.clamp(input.lo, a, b);
			hi = Num.clamp(input.hi, a, b);
		}

		@Override
		double one(Spot s) {
			return Num.clamp(input.at(s), a, b);
		}

		@Override
		void row(Column c, double[] o, int f, int t) {
			input.fill(c, o, f, t);
			for (int i = f; i < t; i++) o[i] = Num.clamp(o[i], a, b);
		}

		@Override
		void range(Column c, double[] l, double[] h, int f, int t) {
			input.range(c, l, h, f, t);
			for (int i = f; i < t; i++) {
				l[i] = Num.clamp(l[i], a, b);
				h[i] = Num.clamp(h[i], a, b);
			}
		}

		@Override
		Object key() {
			return java.util.List.of("clamp", input, a, b);
		}
	}

	static final int ADD = 0, MUL = 1, MIN = 2, MAX = 3;

	static final class Two extends Fn {
		final int kind;
		final Fn a, b;
		/** the game does not look at the second function when the first is beyond the second's own limit */
		final double least, most;

		Two(int kind, Fn a, Fn b, double least, double most) {
			this.kind = kind;
			this.a = a;
			this.b = b;
			this.least = least;
			this.most = most;
			flat = a.flat && b.flat;
			switch (kind) {
				case ADD -> {
					lo = a.lo + b.lo;
					hi = a.hi + b.hi;
				}
				case MUL -> {
					double p = times(a.lo, b.lo), q = times(a.lo, b.hi), r = times(a.hi, b.lo), s = times(a.hi, b.hi);
					lo = Math.min(Math.min(p, q), Math.min(r, s));
					hi = Math.max(Math.max(p, q), Math.max(r, s));
				}
				case MIN -> {
					lo = Math.min(a.lo, b.lo);
					hi = Math.min(a.hi, b.hi);
				}
				default -> {
					lo = Math.max(a.lo, b.lo);
					hi = Math.max(a.hi, b.hi);
				}
			}
		}

		private boolean second(double d) {
			return switch (kind) {
				case MUL -> d != 0.0;
				case MIN -> !(d < least);
				case MAX -> !(d > most);
				default -> true;
			};
		}

		@Override
		double one(Spot s) {
			double d = a.at(s);
			if (!second(d)) return kind == MUL ? 0.0 : d;
			double e = b.at(s);
			return switch (kind) {
				case ADD -> d + e;
				case MUL -> d * e;
				case MIN -> Math.min(d, e);
				default -> Math.max(d, e);
			};
		}

		@Override
		void row(Column c, double[] o, int f, int t) {
			a.fill(c, o, f, t);
			double[] e = c.take();
			if (kind == ADD) {
				b.fill(c, e, f, t);
				for (int i = f; i < t; i++) o[i] += e[i];
			} else {
				int i = f;
				while (i < t) {
					if (!second(o[i])) {
						if (kind == MUL) o[i] = 0.0;
						i++;
						continue;
					}
					int j = i + 1;
					while (j < t && second(o[j])) j++;
					b.fill(c, e, i, j);
					if (kind == MUL) for (; i < j; i++) o[i] = o[i] * e[i];
					else if (kind == MIN) for (; i < j; i++) o[i] = Math.min(o[i], e[i]);
					else for (; i < j; i++) o[i] = Math.max(o[i], e[i]);
				}
			}
			c.give(1);
		}

		@Override
		void range(Column c, double[] l, double[] h, int f, int t) {
			a.range(c, l, h, f, t);
			if (kind == MIN) {
				boolean below = true;
				for (int i = f; i < t && below; i++) below = h[i] < 0.0;
				if (below) { // under zero already: that is all anybody wants to know
					Arrays.fill(l, f, t, Double.NEGATIVE_INFINITY);
					return;
				}
			}
			double[] m = c.take(), n = c.take();
			b.range(c, m, n, f, t);
			for (int i = f; i < t; i++) {
				switch (kind) {
					case ADD -> {
						l[i] += m[i];
						h[i] += n[i];
					}
					case MUL -> {
						double p = times(l[i], m[i]), q = times(l[i], n[i]), r = times(h[i], m[i]), s = times(h[i], n[i]);
						l[i] = Math.min(Math.min(p, q), Math.min(r, s));
						h[i] = Math.max(Math.max(p, q), Math.max(r, s));
					}
					case MIN -> {
						l[i] = Math.min(l[i], m[i]);
						h[i] = Math.min(h[i], n[i]);
					}
					default -> {
						l[i] = Math.max(l[i], m[i]);
						h[i] = Math.max(h[i], n[i]);
					}
				}
			}
			c.give(2);
		}

		@Override
		Object key() {
			return java.util.List.of("two", kind, a, b, least, most);
		}
	}

	/** One function where a third is within limits, another elsewhere. */
	static final class Choice extends Fn {
		final Fn input, in, out;
		final double from, to;

		Choice(Fn input, double from, double to, Fn in, Fn out) {
			this.input = input;
			this.from = from;
			this.to = to;
			this.in = in;
			this.out = out;
			flat = input.flat && in.flat && out.flat;
			lo = Math.min(in.lo, out.lo);
			hi = Math.max(in.hi, out.hi);
		}

		private boolean inside(double d) {
			return d >= from && d < to;
		}

		@Override
		double one(Spot s) {
			return inside(input.at(s)) ? in.at(s) : out.at(s);
		}

		@Override
		void row(Column c, double[] o, int a, int b) {
			double[] v = c.take();
			input.fill(c, v, a, b);
			for (int i = a; i < b; ) {
				boolean w = inside(v[i]);
				int j = i + 1;
				while (j < b && inside(v[j]) == w) j++;
				(w ? in : out).fill(c, o, i, j);
				i = j;
			}
			c.give(1);
		}

		@Override
		void range(Column c, double[] l, double[] h, int a, int b) {
			double[] m = c.take(), n = c.take();
			input.range(c, m, n, a, b);
			for (int i = a; i < b; ) {
				int k = side(m[i], n[i]), j = i + 1;
				while (j < b && side(m[j], n[j]) == k) j++;
				if (k != 0) {
					(k > 0 ? in : out).range(c, l, h, i, j);
				} else {
					in.range(c, l, h, i, j);
					double[] p = c.take(), q = c.take();
					out.range(c, p, q, i, j);
					for (int x = i; x < j; x++) {
						l[x] = Math.min(l[x], p[x]);
						h[x] = Math.max(h[x], q[x]);
					}
					c.give(2);
				}
				i = j;
			}
			c.give(2);
		}

		private int side(double l, double h) {
			return l >= from && h < to ? 1 : h < from || l >= to ? -1 : 0;
		}

		@Override
		Object key() {
			return java.util.List.of("choice", input, from, to, in, out);
		}
	}

	/** A curve through points whose heights may be curves of other functions; all of it in the game's single precision. */
	static final class Curve extends Fn {
		final Fn input;
		final float[] at, slope;
		final Fn[] value;
		/** some data pack has the points of a curve in disorder, and then it matters how they are looked through */
		private final boolean sorted;

		Curve(Fn input, float[] at, Fn[] value, float[] slope, double lo, double hi) {
			this.input = input;
			this.at = at;
			this.value = value;
			this.slope = slope;
			flat = input.flat;
			for (Fn v : value) flat &= v.flat;
			boolean up = true;
			for (int i = 1; i < at.length; i++) up &= at[i - 1] <= at[i];
			sorted = up;
			this.lo = lo;
			this.hi = hi;
		}

		/** The last point that is not beyond f; -1: all of them are. */
		private int before(float f) {
			int i = 0, k = at.length;
			if (sorted) {
				while (i < k && f >= at[i]) i++;
				return i - 1;
			}
			while (k > 0) {
				int half = k / 2;
				if (f < at[i + half]) {
					k = half;
				} else {
					i += half + 1;
					k -= half + 1;
				}
			}
			return i - 1;
		}

		@Override
		double one(Spot s) {
			return get(s);
		}

		private static float value(Fn f, Spot s) {
			return f instanceof Curve c ? c.get(s) : (float) ((Const) f).v;
		}

		private float get(Spot s) {
			float f = (float) input.at(s);
			int n = at.length - 1, i = before(f);
			if (i < 0) return end(f, value(value[0], s), 0);
			if (i == n) return end(f, value(value[n], s), n);
			float g = at[i], h = at[i + 1], k = (f - g) / (h - g), a = value(value[i], s), b = value(value[i + 1], s);
			float p = slope[i] * (h - g) - (b - a), q = -slope[i + 1] * (h - g) + (b - a);
			return Num.lerp(k, a, b) + k * (1.0F - k) * Num.lerp(k, p, q);
		}

		private float end(float f, float v, int i) {
			return slope[i] == 0.0F ? v : v + slope[i] * (f - at[i]);
		}

		@Override
		Object key() {
			return java.util.List.of("curve", input, Arrays.hashCode(at), Arrays.asList(value), Arrays.hashCode(slope));
		}
	}

	/** Another function at one height for all of them. */
	static final class Slice extends Fn {
		private final Fn input;
		private final int y;

		Slice(Fn input, int y) {
			this.input = input;
			this.y = y;
			flat = true;
			lo = input.lo;
			hi = input.hi;
		}

		@Override
		double one(Spot s) {
			int was = s.y;
			s.y = y;
			double v = input.at(s);
			s.y = was;
			return v;
		}

		@Override
		Object key() {
			return java.util.List.of("slice", input, y);
		}
	}

	/** A function kept in the atlas. */
	static final class Kept extends Fn {
		final Fn input;

		Kept(Fn input, boolean rounds) {
			this.input = input;
			this.rounds = rounds;
			flat = true;
			lo = input.lo;
			hi = input.hi;
		}

		@Override
		double one(Spot s) {
			return input.at(s);
		}

		@Override
		Object key() {
			return java.util.List.of("kept", input, rounds);
		}
	}

	/** The first height from above at which another function is over zero. */
	static final class Top extends Fn {
		final Fn density, upper;
		final int lower, step;

		Top(Fn density, Fn upper, int lower, int step) {
			this.density = density;
			this.upper = upper;
			this.lower = lower;
			this.step = step;
			flat = upper.flat;
		}

		@Override
		double one(Spot s) {
			int y = s.y, i = Num.floor(upper.at(s) / step) * step;
			double r = lower;
			for (int j = i; i > lower && j >= lower; j -= step) {
				s.y = j;
				if (density.at(s) > 0.0) {
					r = j;
					break;
				}
			}
			s.y = y;
			return r;
		}

		@Override
		Object key() {
			return java.util.List.of("top", density, upper, lower, step);
		}
	}
}
