package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

import java.util.Arrays;

/**
 * What the game does with every block between the corners of the coarse grid. Limits over a whole cell come first: most
 * cells are rock or air from end to end and need no block looked at.
 */
abstract class CellFn {
	/** Limits over the cell. */
	abstract void range(Cell c, float[] r);

	/** All blocks of the cell: along x, then z, then upwards. */
	abstract void values(Cell c, float[] o);

	static final class Const extends CellFn {
		final float v;

		Const(float v) {
			this.v = v;
		}

		@Override
		void range(Cell c, float[] r) {
			r[0] = r[1] = v;
		}

		@Override
		void values(Cell c, float[] o) {
			Arrays.fill(o, v);
		}
	}

	/** Between the corners. */
	static final class Mix extends CellFn {
		private final int i;

		Mix(int i) {
			this.i = i;
		}

		@Override
		void range(Cell c, float[] r) {
			float l = Float.POSITIVE_INFINITY, h = Float.NEGATIVE_INFINITY;
			int t = c.level / c.a.grid(i).scale;
			for (int q = 0; q < 4; q++) {
				Corner e = q == 0 ? c.a : q == 1 ? c.b : q == 2 ? c.c : c.d;
				for (int k = t; k <= t + 1; k++) {
					if (i == 0 && k >= e.sky && e.unseen(0, k)) {
						l = Float.NEGATIVE_INFINITY;
						h = Math.max(h, Corner.BELOW);
					} else {
						float v = e.need(i, k, k + 1)[k];
						l = Math.min(l, v);
						h = Math.max(h, v);
					}
				}
			}
			if (l == Float.NEGATIVE_INFINITY) {
				// between corners that are all under zero nothing comes over it
				r[0] = l;
				r[1] = h < 0.0F ? h * 0.01F : h + 4.0E-6F * (1.0F + h);
				return;
			}
			float room = 4.0E-6F * Math.max(Math.abs(l), Math.abs(h));
			r[0] = l > 0.0F ? Math.max(l * 0.01F, l - room) : l - room;
			r[1] = h < 0.0F ? Math.min(h * 0.01F, h + room) : h + room;
		}

		@Override
		void values(Cell c, float[] o) {
			Grid g = c.a.grid(i);
			int t = c.level / g.scale;
			Blend.cell(c.a.need(i, t, t + 2), c.b.need(i, t, t + 2), c.c.need(i, t, t + 2), c.d.need(i, t, t + 2), t, c.w, g.step, (c.level - t * g.scale) * c.h, c.h, c.alone, o);
		}
	}

	/** A function that is not interpolated: asked at every block. */
	static final class At extends CellFn {
		private final Fn fn;

		At(Fn fn) {
			this.fn = fn;
		}

		@Override
		void range(Cell c, float[] r) {
			r[0] = fn.lo;
			r[1] = fn.hi;
		}

		@Override
		void values(Cell c, float[] o) {
			int i = 0;
			for (int x = 0; x < c.w; x++) for (int z = 0; z < c.w; z++) for (int y = 0; y < c.h; y++) o[i++] = fn.one(c.spot.to(c.x + x, c.y + y, c.z + z));
		}
	}

	/** Changes with the height alone, one step per block. */
	static final class Rise extends CellFn {
		private final Fn.Ramp ramp;

		Rise(Fn.Ramp ramp) {
			this.ramp = ramp;
		}

		@Override
		void range(Cell c, float[] r) {
			float a = ramp.at(c.y), b = ramp.at(c.y + c.h - 1);
			r[0] = Math.min(a, b);
			r[1] = Math.max(a, b);
		}

		@Override
		void values(Cell c, float[] o) {
			for (int y = 0; y < c.h; y++) o[y] = ramp.at(c.y + y);
			for (int i = c.h; i < o.length; i += c.h) System.arraycopy(o, 0, o, i, c.h);
		}
	}

	/** A function that is not interpolated and does not depend on the height. */
	static final class Level extends CellFn {
		private final Fn fn;
		private final int index;

		/** index: its number among the functions of this kind. */
		Level(Fn fn, int index) {
			this.fn = fn;
			this.index = index;
		}

		@Override
		void range(Cell c, float[] r) {
			Cell.Plan p = c.plan(index, fn);
			r[0] = p.lo;
			r[1] = p.hi;
		}

		@Override
		void values(Cell c, float[] o) {
			float[] v = c.plan(index, fn).v;
			for (int i = 0; i < v.length; i++) Arrays.fill(o, i * c.h, (i + 1) * c.h, v[i]);
		}
	}

	/** Hangs on the height alone. */
	static final class Tall extends CellFn {
		private final Fn.Height fn;

		Tall(Fn.Height fn) {
			this.fn = fn;
		}

		@Override
		void range(Cell c, float[] r) {
			float l = Float.POSITIVE_INFINITY, h = Float.NEGATIVE_INFINITY;
			for (int y = 0; y < c.h; y++) {
				float v = fn.at(c.y + y, true);
				l = Math.min(l, v);
				h = Math.max(h, v);
			}
			r[0] = l;
			r[1] = h;
		}

		@Override
		void values(Cell c, float[] o) {
			for (int y = 0; y < c.h; y++) o[y] = fn.at(c.y + y, c.spot.volume);
			for (int i = c.h; i < o.length; i += c.h) System.arraycopy(o, 0, o, i, c.h);
		}
	}

	/** What buildings do to the ground around them. */
	static final class Buildings extends CellFn {
		@Override
		void range(Cell c, float[] r) {
			boolean any = c.spot.near != null;
			r[0] = any ? Float.NEGATIVE_INFINITY : 0.0F;
			r[1] = any ? Float.POSITIVE_INFINITY : 0.0F;
		}

		@Override
		void values(Cell c, float[] o) {
			Beardifier near = c.spot.near;
			if (near == null) {
				Arrays.fill(o, 0.0F);
				return;
			}
			int i = 0;
			for (int x = 0; x < c.w; x++) for (int z = 0; z < c.w; z++) for (int y = 0; y < c.h; y++) o[i++] = near.sampleValue(SamplerContext.EMPTY_UNCACHED, c.x + x, c.y + y, c.z + z);
		}
	}

	static final class Unary extends CellFn {
		private final int kind;
		private final CellFn input;

		Unary(int kind, CellFn input) {
			this.kind = kind;
			this.input = input;
		}

		@Override
		void range(Cell c, float[] r) {
			input.range(c, r);
			Fn.unaryRange(kind, r[0], r[1], r);
		}

		@Override
		void values(Cell c, float[] o) {
			input.values(c, o);
			Fn.unary(kind, o, 0, o.length);
		}
	}

	static final class Linear extends CellFn {
		private final int kind;
		private final float k;
		private final CellFn input;

		Linear(int kind, float k, CellFn input) {
			this.kind = kind;
			this.k = k;
			this.input = input;
		}

		@Override
		void range(Cell c, float[] r) {
			input.range(c, r);
			Fn.linearRange(kind, r[0], r[1], k, r);
		}

		@Override
		void values(Cell c, float[] o) {
			input.values(c, o);
			Fn.linear(kind, o, 0, o.length, k);
		}
	}

	static final class Clamp extends CellFn {
		private final float a, b;
		private final CellFn input;

		Clamp(CellFn input, float a, float b) {
			this.input = input;
			this.a = a;
			this.b = b;
		}

		@Override
		void range(Cell c, float[] r) {
			input.range(c, r);
			r[0] = Num.clamp(r[0], a, b);
			r[1] = Num.clamp(r[1], a, b);
		}

		@Override
		void values(Cell c, float[] o) {
			input.values(c, o);
			for (int i = 0; i < o.length; i++) o[i] = Num.clamp(o[i], a, b);
		}
	}

	static final class Two extends CellFn {
		private final int kind;
		private final CellFn a, b;

		Two(int kind, CellFn a, CellFn b) {
			this.kind = kind;
			this.a = a;
			this.b = b;
		}

		@Override
		void range(Cell c, float[] r) {
			a.range(c, r);
			float l = r[0], h = r[1];
			if (kind == Fn.MIN && h < 0.0F) {
				r[0] = Float.NEGATIVE_INFINITY;
				return;
			}
			b.range(c, r);
			float m = r[0], n = r[1];
			r[0] = l;
			r[1] = h;
			Fn.twoRange(kind, r, m, n);
		}

		@Override
		void values(Cell c, float[] o) {
			a.values(c, o);
			if (kind == Fn.MIN || kind == Fn.MAX) { // often the second one is out of reach in the whole cell
				float[] r = c.pair;
				b.range(c, r);
				float k = kind == Fn.MIN ? r[0] : r[1];
				boolean any = false;
				if (kind == Fn.MIN) for (int i = 0; i < o.length && !any; i++) any = o[i] > k;
				else for (int i = 0; i < o.length && !any; i++) any = o[i] < k;
				if (!any) return;
			}
			float[] e = c.take();
			b.values(c, e);
			switch (kind) {
				case Fn.ADD -> {
					for (int i = 0; i < o.length; i++) o[i] = o[i] + e[i];
				}
				case Fn.MUL -> {
					for (int i = 0; i < o.length; i++) o[i] = o[i] * e[i];
				}
				case Fn.MIN -> {
					for (int i = 0; i < o.length; i++) o[i] = Math.min(o[i], e[i]);
				}
				case Fn.MAX -> {
					for (int i = 0; i < o.length; i++) o[i] = Math.max(o[i], e[i]);
				}
				default -> {
					for (int i = 0; i < o.length; i++) o[i] = Fn.two(kind, o[i], e[i]);
				}
			}
			c.give(1);
		}
	}

	static final class Choice extends CellFn {
		private final CellFn input, in, out;
		private final float from, to;

		Choice(CellFn input, float from, float to, CellFn in, CellFn out) {
			this.input = input;
			this.from = from;
			this.to = to;
			this.in = in;
			this.out = out;
		}

		private boolean inside(float d) {
			return d >= from && d < to;
		}

		@Override
		void range(Cell c, float[] r) {
			input.range(c, r);
			float l = r[0], h = r[1];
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
		void values(Cell c, float[] o) {
			float[] v = c.take();
			input.values(c, v);
			int n = 0;
			for (float d : v) if (inside(d)) n++;
			if (n == v.length) {
				in.values(c, o);
			} else {
				out.values(c, o);
				if (n > 0) {
					float[] e = c.take();
					in.values(c, e);
					for (int i = 0; i < o.length; i++) if (inside(v[i])) o[i] = e[i];
					c.give(1);
				}
			}
			c.give(1);
		}
	}
}
