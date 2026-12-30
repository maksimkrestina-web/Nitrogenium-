package dev.nitrogenium.gen;

/**
 * What the game does with every block between the corners of the coarse grid. Limits over a whole cell come first: most
 * cells are rock or air from end to end and need no block looked at.
 */
abstract class CellFn {
	/** Limits over the cell. */
	abstract void range(Cell c, double[] r);

	/** All blocks of the cell: the top layer first, then along x, then along z. */
	abstract void values(Cell c, double[] o);

	/** One block, counted from the lowest, with the interpolation in the order the game uses outside the density. */
	abstract double one(Cell c, int x, int y, int z);

	/** {@link #one} for all blocks in the order of {@link #values}. */
	void all(Cell c, double[] o) {
		int i = 0;
		for (int y = c.h - 1; y >= 0; y--) for (int x = 0; x < c.w; x++) for (int z = 0; z < c.w; z++) o[i++] = one(c, x, y, z);
	}

	static final class Const extends CellFn {
		final double v;

		Const(double v) {
			this.v = v;
		}

		@Override
		void range(Cell c, double[] r) {
			r[0] = r[1] = v;
		}

		@Override
		void values(Cell c, double[] o) {
			java.util.Arrays.fill(o, v);
		}

		@Override
		double one(Cell c, int x, int y, int z) {
			return v;
		}
	}

	/** Between the corners. */
	static final class Mix extends CellFn {
		final int i;

		Mix(int i) {
			this.i = i;
		}

		@Override
		void range(Cell c, double[] r) {
			double l = Double.POSITIVE_INFINITY, h = Double.NEGATIVE_INFINITY;
			int t = c.level;
			for (int q = 0; q < 4; q++) {
				Corner e = q == 0 ? c.a : q == 1 ? c.b : q == 2 ? c.c : c.d;
				for (int k = t; k <= t + 1; k++) {
					if (i == 0 && k >= e.sky && e.unseen(0, k)) {
						l = Double.NEGATIVE_INFINITY;
						h = Math.max(h, Corner.BELOW);
					} else {
						double v = e.need(i, k, k + 1)[k];
						l = Math.min(l, v);
						h = Math.max(h, v);
					}
				}
			}
			double room = 1.0E-9 * (1.0 + Math.abs(h) + (l < -1.0E300 ? 0.0 : Math.abs(l)));
			r[0] = l - room;
			r[1] = h + room;
		}

		@Override
		void values(Cell c, double[] o) {
			int t = c.level, w = c.w, h = c.h;
			double[] a = c.a.need(i, t, t + 2), b = c.b.need(i, t, t + 2), d = c.c.need(i, t, t + 2), e = c.d.need(i, t, t + 2);
			double a0 = a[t], a1 = a[t + 1], b0 = b[t], b1 = b[t + 1], d0 = d[t], d1 = d[t + 1], e0 = e[t], e1 = e[t + 1];
			for (int x = 0; x < w; x++) {
				double u = (double) x / w;
				double p = Num.lerp(u, a0, b0), q = Num.lerp(u, a1, b1), r = Num.lerp(u, d0, e0), s = Num.lerp(u, d1, e1);
				for (int y = 0; y < h; y++) {
					double v = (double) y / h, m = Num.lerp(v, p, q), n = Num.lerp(v, r, s);
					int k = ((h - 1 - y) * w + x) * w;
					for (int z = 0; z < w; z++) o[k + z] = Num.lerp((double) z / w, m, n);
				}
			}
		}

		@Override
		double one(Cell c, int x, int y, int z) {
			int t = c.level;
			double[] a = c.a.need(i, t, t + 2), b = c.b.need(i, t, t + 2), d = c.c.need(i, t, t + 2), e = c.d.need(i, t, t + 2);
			double v = (double) y / c.h, u = (double) x / c.w;
			double m = Num.lerp(u, Num.lerp(v, a[t], a[t + 1]), Num.lerp(v, b[t], b[t + 1]));
			double n = Num.lerp(u, Num.lerp(v, d[t], d[t + 1]), Num.lerp(v, e[t], e[t + 1]));
			return Num.lerp((double) z / c.w, m, n);
		}

		@Override
		void all(Cell c, double[] o) {
			int t = c.level, w = c.w, h = c.h, i0 = 0;
			double[] a = c.a.need(i, t, t + 2), b = c.b.need(i, t, t + 2), d = c.c.need(i, t, t + 2), e = c.d.need(i, t, t + 2);
			for (int y = h - 1; y >= 0; y--) {
				double v = (double) y / h;
				double p = Num.lerp(v, a[t], a[t + 1]), q = Num.lerp(v, b[t], b[t + 1]), r = Num.lerp(v, d[t], d[t + 1]), s = Num.lerp(v, e[t], e[t + 1]);
				for (int x = 0; x < w; x++) {
					double u = (double) x / w, m = Num.lerp(u, p, q), n = Num.lerp(u, r, s);
					for (int z = 0; z < w; z++) o[i0++] = Num.lerp((double) z / w, m, n);
				}
			}
		}
	}

	/** A function that is not interpolated: asked at every block. */
	static final class At extends CellFn {
		final Fn fn;

		At(Fn fn) {
			this.fn = fn;
		}

		@Override
		void range(Cell c, double[] r) {
			r[0] = fn.lo;
			r[1] = fn.hi;
		}

		@Override
		void values(Cell c, double[] o) {
			all(c, o);
		}

		@Override
		double one(Cell c, int x, int y, int z) {
			return fn.at(c.spot.to(c.x + x, c.y + y, c.z + z));
		}
	}

	/** A function that is not interpolated and does not depend on the height. */
	static final class Level extends CellFn {
		final Fn fn;
		private final int index;

		/** index: its number among the functions of this kind. */
		Level(Fn fn, int index) {
			this.fn = fn;
			this.index = index;
		}

		@Override
		void range(Cell c, double[] r) {
			Cell.Plan p = c.plan(index, fn);
			r[0] = p.lo;
			r[1] = p.hi;
		}

		@Override
		void values(Cell c, double[] o) {
			double[] v = c.plan(index, fn).v;
			for (int i = 0; i < o.length; i += v.length) System.arraycopy(v, 0, o, i, v.length);
		}

		@Override
		double one(Cell c, int x, int y, int z) {
			return c.plan(index, fn).v[x * c.w + z];
		}
	}

	/** What buildings do to the ground around them. */
	static final class Buildings extends CellFn {
		@Override
		void range(Cell c, double[] r) {
			boolean any = c.spot.near != null;
			r[0] = any ? Double.NEGATIVE_INFINITY : 0.0;
			r[1] = any ? Double.POSITIVE_INFINITY : 0.0;
		}

		@Override
		void values(Cell c, double[] o) {
			if (c.spot.near == null) java.util.Arrays.fill(o, 0.0);
			else all(c, o);
		}

		@Override
		double one(Cell c, int x, int y, int z) {
			return c.spot.near == null ? 0.0 : c.spot.near.compute(c.spot.to(c.x + x, c.y + y, c.z + z));
		}
	}

	static final class Unary extends CellFn {
		final int kind;
		final CellFn input;

		Unary(int kind, CellFn input) {
			this.kind = kind;
			this.input = input;
		}

		@Override
		void range(Cell c, double[] r) {
			input.range(c, r);
			Fn.unaryRange(kind, r[0], r[1], r);
		}

		@Override
		void values(Cell c, double[] o) {
			input.values(c, o);
			Fn.unary(kind, o, 0, o.length);
		}

		@Override
		double one(Cell c, int x, int y, int z) {
			return Fn.unary(kind, input.one(c, x, y, z));
		}
	}

	static final class Linear extends CellFn {
		final boolean times;
		final double k;
		final CellFn input;

		Linear(boolean times, double k, CellFn input) {
			this.times = times;
			this.k = k;
			this.input = input;
		}

		@Override
		void range(Cell c, double[] r) {
			input.range(c, r);
			double a = times ? Fn.times(r[0], k) : r[0] + k, b = times ? Fn.times(r[1], k) : r[1] + k;
			r[0] = Math.min(a, b);
			r[1] = Math.max(a, b);
		}

		@Override
		void values(Cell c, double[] o) {
			input.values(c, o);
			if (times) for (int i = 0; i < o.length; i++) o[i] = o[i] * k;
			else for (int i = 0; i < o.length; i++) o[i] = o[i] + k;
		}

		@Override
		double one(Cell c, int x, int y, int z) {
			double d = input.one(c, x, y, z);
			return times ? d * k : d + k;
		}
	}

	static final class Clamp extends CellFn {
		final double a, b;
		final CellFn input;

		Clamp(CellFn input, double a, double b) {
			this.input = input;
			this.a = a;
			this.b = b;
		}

		@Override
		void range(Cell c, double[] r) {
			input.range(c, r);
			r[0] = Num.clamp(r[0], a, b);
			r[1] = Num.clamp(r[1], a, b);
		}

		@Override
		void values(Cell c, double[] o) {
			input.values(c, o);
			for (int i = 0; i < o.length; i++) o[i] = Num.clamp(o[i], a, b);
		}

		@Override
		double one(Cell c, int x, int y, int z) {
			return Num.clamp(input.one(c, x, y, z), a, b);
		}
	}

	static final class Two extends CellFn {
		final int kind;
		final CellFn a, b;
		final double least, most;

		Two(int kind, CellFn a, CellFn b, double least, double most) {
			this.kind = kind;
			this.a = a;
			this.b = b;
			this.least = least;
			this.most = most;
		}

		private boolean second(double d) {
			return switch (kind) {
				case Fn.MUL -> d != 0.0;
				case Fn.MIN -> !(d < least);
				case Fn.MAX -> !(d > most);
				default -> true;
			};
		}

		private double both(double d, double e) {
			return switch (kind) {
				case Fn.ADD -> d + e;
				case Fn.MUL -> d * e;
				case Fn.MIN -> Math.min(d, e);
				default -> Math.max(d, e);
			};
		}

		@Override
		void range(Cell c, double[] r) {
			a.range(c, r);
			double l = r[0], h = r[1];
			if (kind == Fn.MIN && h < 0.0) {
				r[0] = Double.NEGATIVE_INFINITY;
				return;
			}
			b.range(c, r);
			switch (kind) {
				case Fn.ADD -> {
					r[0] += l;
					r[1] += h;
				}
				case Fn.MUL -> {
					double p = Fn.times(l, r[0]), q = Fn.times(l, r[1]), s = Fn.times(h, r[0]), t = Fn.times(h, r[1]);
					r[0] = Math.min(Math.min(p, q), Math.min(s, t));
					r[1] = Math.max(Math.max(p, q), Math.max(s, t));
				}
				case Fn.MIN -> {
					r[0] = Math.min(l, r[0]);
					r[1] = Math.min(h, r[1]);
				}
				default -> {
					r[0] = Math.max(l, r[0]);
					r[1] = Math.max(h, r[1]);
				}
			}
		}

		@Override
		void values(Cell c, double[] o) {
			a.values(c, o);
			boolean any = false;
			for (int i = 0; i < o.length && !any; i++) any = second(o[i]);
			if (!any) {
				if (kind == Fn.MUL) java.util.Arrays.fill(o, 0.0);
				return;
			}
			double[] e = c.take();
			b.values(c, e);
			for (int i = 0; i < o.length; i++) {
				if (second(o[i])) o[i] = both(o[i], e[i]);
				else if (kind == Fn.MUL) o[i] = 0.0;
			}
			c.give(1);
		}

		@Override
		double one(Cell c, int x, int y, int z) {
			double d = a.one(c, x, y, z);
			if (!second(d)) return kind == Fn.MUL ? 0.0 : d;
			return both(d, b.one(c, x, y, z));
		}
	}

	static final class Choice extends CellFn {
		final CellFn input, in, out;
		final double from, to;

		Choice(CellFn input, double from, double to, CellFn in, CellFn out) {
			this.input = input;
			this.from = from;
			this.to = to;
			this.in = in;
			this.out = out;
		}

		private boolean inside(double d) {
			return d >= from && d < to;
		}

		@Override
		void range(Cell c, double[] r) {
			input.range(c, r);
			double l = r[0], h = r[1];
			if (l >= from && h < to) {
				in.range(c, r);
			} else if (h < from || l >= to) {
				out.range(c, r);
			} else {
				in.range(c, r);
				l = r[0];
				h = r[1];
				out.range(c, r);
				r[0] = Math.min(l, r[0]);
				r[1] = Math.max(h, r[1]);
			}
		}

		@Override
		void values(Cell c, double[] o) {
			double[] v = c.take();
			input.values(c, v);
			int n = 0;
			for (double d : v) if (inside(d)) n++;
			if (n == v.length) {
				in.values(c, o);
			} else {
				out.values(c, o);
				if (n > 0) {
					double[] e = c.take();
					in.values(c, e);
					for (int i = 0; i < o.length; i++) if (inside(v[i])) o[i] = e[i];
					c.give(1);
				}
			}
			c.give(1);
		}

		@Override
		double one(Cell c, int x, int y, int z) {
			return (inside(input.one(c, x, y, z)) ? in : out).one(c, x, y, z);
		}
	}
}
