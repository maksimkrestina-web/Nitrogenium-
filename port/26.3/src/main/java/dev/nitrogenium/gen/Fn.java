package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DistanceMetric;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

import java.util.Arrays;
import java.util.List;

/**
 * The game's density functions, asked for a whole column of heights at a time. A function that does not depend on the
 * height is worked out once per column, one that several others share once per row, and a branch that no height takes
 * is never looked at. The results are the game's to the last bit.
 */
abstract class Fn {
	/** does not depend on the height */
	boolean flat;
	/** asked alone or as part of a volume, the answer is the same */
	boolean pure = true;
	/** place in the atlas, among the values worked out once per column, among the rows kept per column; -1: none */
	int slot = -1, lazy = -1, share = -1;
	/** true limits of the value */
	float lo = Float.NEGATIVE_INFINITY, hi = Float.POSITIVE_INFINITY;
	Engine engine;

	/** The value at one point. */
	abstract float one(Spot s);

	/** The value at one point, from the atlas if it is there. */
	final float at(Spot s) {
		return slot >= 0 && slot < s.ready && (pure || s.volume) ? s.flat[slot] : one(s);
	}

	/** The value of a kept or constant function from the kept values of a column. */
	final float kept(float[] v) {
		return slot >= 0 ? v[slot] : ((Const) this).v;
	}

	/** The one value of a flat function in this column. */
	final float level(Column c) {
		if (slot >= 0) return c.spot.flat[slot];
		if (lazy < 0) return one(c.spot);
		if (!c.known[lazy]) {
			c.own[lazy] = one(c.spot);
			c.known[lazy] = true;
		}
		return c.own[lazy];
	}

	/** o[a..b) for the heights of the column. */
	final void fill(Column c, float[] o, int a, int b) {
		if (a >= b) return;
		if (flat) {
			Arrays.fill(o, a, b, level(c));
			return;
		}
		if (share < 0) {
			row(c, o, a, b);
			return;
		}
		float[] s = c.shared[share];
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

	void row(Column c, float[] o, int a, int b) {
		Spot s = c.spot;
		for (int k = a; k < b; k++) {
			s.y = c.grid.heights[k];
			o[k] = one(s);
		}
	}

	/** Limits of the value at every height that cost next to nothing: what is flat is exact, noise is as wide as it can be. */
	void range(Column c, float[] l, float[] h, int a, int b) {
		if (flat) {
			float v = level(c);
			Arrays.fill(l, a, b, v);
			Arrays.fill(h, a, b, v);
		} else {
			Arrays.fill(l, a, b, lo);
			Arrays.fill(h, a, b, hi);
		}
	}

	static float times(float a, float b) {
		return a == 0.0F || b == 0.0F ? 0.0F : a * b;
	}

	/** Room for what rounding can do to a sum of two products. */
	static float room(float l, float h) {
		float m = Math.max(Math.abs(l), Math.abs(h));
		return m < 1.0E30F ? 4.0E-7F * (1.0F + m) : 0.0F;
	}

	/** An equal function that has been made already is used again. */
	abstract Object key();

	static final class Const extends Fn {
		final float v;

		Const(float v) {
			this.v = v;
			flat = true;
			lo = hi = v;
		}

		@Override
		float one(Spot s) {
			return v;
		}

		@Override
		Object key() {
			return List.of("const", Float.floatToRawIntBits(v));
		}
	}

	/** What buildings do to the ground around them, where some data pack has it interpolated with everything else. */
	static final class Buildings extends Fn {
		@Override
		float one(Spot s) {
			return s.near == null ? 0.0F : s.near.sampleValue(SamplerContext.EMPTY_UNCACHED, s.x, s.y, s.z);
		}

		@Override
		void range(Column c, float[] l, float[] h, int a, int b) {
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
		private final int from, low, high;
		private final float start, step;
		private record Table(float[] v) {
		}

		/** by grid */
		private volatile Table[] tables;

		Ramp(int from, int to, float a, float b) {
			if (from == to) to = from + 1;
			this.from = from;
			low = Math.min(from, to);
			high = Math.max(from, to);
			start = a;
			step = (b - a) / (to - from);
			float p = at(low), q = at(high);
			lo = Math.min(p, q);
			hi = Math.max(p, q);
		}

		float at(int y) {
			return start + (Math.min(high, Math.max(y, low)) - from) * step;
		}

		@Override
		float one(Spot s) {
			return at(s.y);
		}

		private float[] table(Grid g) {
			Table[] all = tables;
			if (all == null) tables = all = new Table[engine.grids.length];
			Table t = all[g.index];
			if (t == null) {
				float[] v = new float[g.heights.length];
				for (int i = 0; i < v.length; i++) v[i] = at(g.heights[i]);
				all[g.index] = t = new Table(v);
			}
			return t.v;
		}

		@Override
		void row(Column c, float[] o, int f, int t) {
			System.arraycopy(table(c.grid), f, o, f, t - f);
		}

		@Override
		void range(Column c, float[] l, float[] h, int f, int t) {
			System.arraycopy(table(c.grid), f, l, f, t - f);
			System.arraycopy(table(c.grid), f, h, f, t - f);
		}

		@Override
		Object key() {
			return List.of("ramp", from, low, high, start, step);
		}
	}

	private static boolean power(double d) {
		return Math.getExponent(d) < 1000 && Math.scalb(1.0, Math.getExponent(d)) == Math.abs(d);
	}

	static final class Noise extends Fn {
		private final Object source;
		private final Stack noise;
		private final double xz, y;
		/** by grid */
		private volatile Stack.Rows[] rows;

		Noise(Object source, Stack noise, double xz, double y) {
			this.source = source;
			this.noise = noise;
			this.xz = xz;
			this.y = y;
			flat = y == 0.0;
			// a power of two moves nothing but the exponent, whichever product comes first
			pure = (xz == 0.0 || power(xz)) && (y == 0.0 || power(y));
			lo = -noise.max;
			hi = noise.max;
		}

		@Override
		float one(Spot s) {
			return s.volume ? noise.volume(s.x, s.y, s.z, xz, y) : noise.at(s.x * xz, s.y * y, s.z * xz);
		}

		@Override
		void row(Column c, float[] o, int a, int b) {
			Stack.Rows[] all = rows;
			if (all == null) rows = all = new Stack.Rows[engine.grids.length];
			Stack.Rows r = all[c.grid.index];
			if (r == null) all[c.grid.index] = r = noise.rows(c.grid.heights, xz, y);
			noise.column(c.spot.x, c.spot.z, r, o, a, b);
		}

		@Override
		Object key() {
			return List.of("noise", System.identityHashCode(source), xz, y);
		}
	}

	/** Noise whose coordinates are pushed about by other functions; the game asks for its points one by one. */
	static final class Shifted extends Fn {
		private final Object source;
		private final Stack noise;
		private final Fn sx, sy, sz;
		private final double xz, y;

		Shifted(Object source, Stack noise, Fn sx, Fn sy, Fn sz, double xz, double y) {
			this.source = source;
			this.noise = noise;
			this.sx = sx;
			this.sy = sy;
			this.sz = sz;
			this.xz = xz;
			this.y = y;
			flat = sx.flat && sy.flat && sz.flat && y == 0.0;
			pure = sx.pure && sy.pure && sz.pure;
			lo = -noise.max;
			hi = noise.max;
		}

		@Override
		float one(Spot s) {
			return noise.at(s.x * xz + sx.at(s), s.y * y + sy.at(s), s.z * xz + sz.at(s));
		}

		@Override
		Object key() {
			return List.of("shifted", System.identityHashCode(source), sx, sy, sz, xz, y);
		}
	}

	/** The pushing itself; kind 0: x, y, z; 1: x, 0, z; 2: z, x, 0. */
	static final class Shift extends Fn {
		private final Object source;
		private final Stack noise;
		private final int kind;

		Shift(Object source, Stack noise, int kind) {
			this.source = source;
			this.noise = noise;
			this.kind = kind;
			flat = kind != 0;
			lo = -noise.max * 4.0F;
			hi = noise.max * 4.0F;
		}

		@Override
		float one(Spot s) {
			return switch (kind) {
				case 0 -> noise.at(s.x * 0.25, s.y * 0.25, s.z * 0.25);
				case 1 -> noise.at(s.x * 0.25, 0.0, s.z * 0.25);
				default -> noise.at(s.z * 0.25, s.x * 0.25, 0.0);
			} * 4.0F;
		}

		@Override
		Object key() {
			return List.of("shift", System.identityHashCode(source), kind);
		}
	}

	static final class Terrain extends Fn {
		private final DensityFunction source;
		private final Smeared noise;
		/** by grid */
		private volatile Smeared.Rows[] rows;

		Terrain(DensityFunction source, Smeared noise) {
			this.source = source;
			this.noise = noise;
			lo = -noise.max;
			hi = noise.max;
		}

		@Override
		float one(Spot s) {
			return noise.at(s.x, s.y, s.z);
		}

		@Override
		void row(Column c, float[] o, int a, int b) {
			Smeared.Rows[] all = rows;
			if (all == null) rows = all = new Smeared.Rows[engine.grids.length];
			Smeared.Rows r = all[c.grid.index];
			if (r == null) all[c.grid.index] = r = noise.rows(c.grid.heights);
			noise.column(c.spot.x, c.spot.z, r, o, a, b, c.take(), c.take());
			c.give(2);
		}

		@Override
		Object key() {
			return List.of("terrain", source);
		}
	}

	/** The outer islands of the End. */
	static final class Islands extends Fn {
		private final Isles isles;

		Islands(Isles isles) {
			this.isles = isles;
			flat = true;
			lo = -0.84375F;
			hi = 0.5625F;
		}

		@Override
		float one(Spot s) {
			return (isles.height(s.x / 8, s.z / 8) - 8.0F) / 128.0F;
		}

		@Override
		Object key() {
			return "islands";
		}
	}

	static final class Far extends Fn {
		private final int x, y, z;
		private final DistanceMetric metric;

		Far(int x, int y, int z, DistanceMetric metric) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.metric = metric;
			lo = 0.0F;
		}

		@Override
		float one(Spot s) {
			return metric.compute(x - s.x, y - s.y, z - s.z);
		}

		@Override
		Object key() {
			return List.of("far", x, y, z, metric);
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
			pure = input.pure;
			lo = input.lo;
			hi = input.hi;
		}

		@Override
		float one(Spot s) {
			int was = s.y;
			s.y = y;
			float v = input.at(s);
			s.y = was;
			return v;
		}

		@Override
		Object key() {
			return List.of("slice", input, y);
		}
	}

	/** Depends on nothing but the height, so it is worked out once for the whole world. */
	static final class Height extends Fn {
		private record Table(float[] v) {
		}

		private final Fn input;
		/** as part of a volume, and asked alone */
		private volatile Table part, single;

		Height(Fn input) {
			this.input = input;
			pure = input.pure;
			lo = input.lo;
			hi = input.hi;
		}

		private Table table(boolean volume) {
			Table t = volume ? part : single;
			if (t != null) return t;
			Spot s = new Spot();
			s.volume = volume;
			float[] v = new float[engine.height + 1];
			for (int i = 0; i < v.length; i++) v[i] = input.one(s.to(0, engine.minY + i, 0));
			t = new Table(v);
			if (volume) part = t;
			else single = t;
			return t;
		}

		float at(int y, boolean volume) {
			int i = y - engine.minY;
			if (i >= 0 && i <= engine.height) return table(volume).v[i];
			Spot s = new Spot();
			s.volume = volume;
			return input.one(s.to(0, y, 0));
		}

		@Override
		float one(Spot s) {
			return at(s.y, s.volume);
		}

		@Override
		void range(Column c, float[] l, float[] h, int a, int b) {
			row(c, l, a, b);
			System.arraycopy(l, a, h, a, b - a);
		}

		@Override
		Object key() {
			return List.of("height", input);
		}
	}

	/** A function this mod does not know: the game answers, in the way it would have been asked. */
	static final class Foreign extends Fn {
		private final DensityFunction source;
		private final DensitySampler sampler;

		Foreign(DensityFunction source, DensitySampler sampler, boolean flat) {
			this.source = source;
			this.sampler = sampler;
			this.flat = flat;
			pure = false;
		}

		@Override
		float one(Spot s) {
			if (!s.volume) return sampler.sampleValue(SamplerContext.EMPTY_UNCACHED, s.x, s.y, s.z);
			DensityBuffer b = DensityBuffer.createUnpooled(1);
			sampler.sampleVolume(SamplerContext.EMPTY_UNCACHED, b, new DensityVolume(1, 1, 1, s.x, s.y, s.z));
			return b.get(0);
		}

		@Override
		void row(Column c, float[] o, int a, int b) {
			DensityBuffer r = DensityBuffer.createUnpooled(b - a);
			sampler.sampleVolume(SamplerContext.EMPTY_UNCACHED, r, new DensityVolume(1, b - a, 1, c.spot.x, c.grid.heights[a], c.spot.z, engine.cellW, c.grid.step, engine.cellW));
			for (int i = a; i < b; i++) o[i] = r.get(i - a);
		}

		@Override
		Object key() {
			return List.of("foreign", source);
		}
	}

	static final int ABS = 0, SQUARE = 1, CUBE = 2, SQRT = 3, HALF = 4, QUARTER = 5, INVERT = 6, NEGATE = 7, SQUEEZE = 8, LOG = 9, SIGN = 10;

	static float unary(int kind, float d) {
		return switch (kind) {
			case ABS -> Math.abs(d);
			case SQUARE -> d * d;
			case CUBE -> d * d * d;
			case SQRT -> (float) Math.sqrt(d);
			case HALF -> d > 0.0F ? d : d * 0.5F;
			case QUARTER -> d > 0.0F ? d : d * 0.25F;
			case INVERT -> 1.0F / d;
			case NEGATE -> -d;
			case LOG -> (float) Math.log(d);
			case SIGN -> Math.signum(d);
			default -> {
				float e = Num.clamp(d, -1.0F, 1.0F);
				yield e / 2.0F - e * e * e / 24.0F;
			}
		};
	}

	static void unary(int kind, float[] o, int a, int b) {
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
			case SQUEEZE -> {
				for (int i = a; i < b; i++) {
					float e = Num.clamp(o[i], -1.0F, 1.0F);
					o[i] = e / 2.0F - e * e * e / 24.0F;
				}
			}
			default -> {
				for (int i = a; i < b; i++) o[i] = unary(kind, o[i]);
			}
		}
	}

	/** Limits after the function; r holds the lower and the upper one. */
	static void unaryRange(int kind, float l, float h, float[] r) {
		float x = unary(kind, l), y = unary(kind, h);
		boolean through = l <= 0.0F && h >= 0.0F;
		switch (kind) {
			case ABS, SQUARE -> {
				r[0] = through ? 0.0F : Math.min(x, y);
				r[1] = Math.max(x, y);
			}
			case INVERT, SQRT, LOG -> {
				boolean open = kind == INVERT ? through : l <= 0.0F;
				r[0] = open ? Float.NEGATIVE_INFINITY : Math.min(x, y);
				r[1] = open ? Float.POSITIVE_INFINITY : Math.max(x, y);
			}
			case NEGATE -> {
				r[0] = y;
				r[1] = x;
			}
			case SQUEEZE -> { // rises all the way, but for the last bit
				r[0] = x - 1.0E-6F;
				r[1] = y + 1.0E-6F;
				if (h < 0.0F) r[1] = Math.min(r[1], Math.max(h, -1.0F) * 0.25F);
				if (l > 0.0F) r[0] = Math.max(r[0], Math.min(l, 1.0F) * 0.25F);
			}
			default -> {
				r[0] = x;
				r[1] = y;
			}
		}
	}

	static final class Unary extends Fn {
		final int kind;
		final Fn input;

		Unary(int kind, Fn input) {
			this.kind = kind;
			this.input = input;
			flat = input.flat;
			pure = input.pure;
			float[] r = new float[2];
			unaryRange(kind, input.lo, input.hi, r);
			lo = r[0];
			hi = r[1];
		}

		@Override
		float one(Spot s) {
			return unary(kind, input.at(s));
		}

		@Override
		void row(Column c, float[] o, int a, int b) {
			input.fill(c, o, a, b);
			unary(kind, o, a, b);
		}

		@Override
		void range(Column c, float[] l, float[] h, int a, int b) {
			input.range(c, l, h, a, b);
			float[] r = c.pair;
			for (int i = a; i < b; i++) {
				unaryRange(kind, l[i], h[i], r);
				l[i] = r[0];
				h[i] = r[1];
			}
		}

		@Override
		Object key() {
			return List.of("unary", kind, input);
		}
	}

	static final int PLUS = 0, TIMES = 1, FROM = 2, OVER = 3;

	static float linear(int kind, float d, float k) {
		return switch (kind) {
			case PLUS -> d + k;
			case TIMES -> d * k;
			case FROM -> k - d;
			default -> k / d;
		};
	}

	static void linear(int kind, float[] o, int a, int b, float k) {
		switch (kind) {
			case PLUS -> {
				for (int i = a; i < b; i++) o[i] = o[i] + k;
			}
			case TIMES -> {
				for (int i = a; i < b; i++) o[i] = o[i] * k;
			}
			default -> {
				for (int i = a; i < b; i++) o[i] = linear(kind, o[i], k);
			}
		}
	}

	static void linearRange(int kind, float l, float h, float k, float[] r) {
		if (kind == OVER && l <= 0.0F && h >= 0.0F) {
			r[0] = Float.NEGATIVE_INFINITY;
			r[1] = Float.POSITIVE_INFINITY;
			return;
		}
		float x = kind == TIMES ? times(l, k) : linear(kind, l, k), y = kind == TIMES ? times(h, k) : linear(kind, h, k);
		r[0] = Math.min(x, y);
		r[1] = Math.max(x, y);
	}

	/** Plus or times a number, or a number less or over something. */
	static final class Linear extends Fn {
		final int kind;
		final float k;
		final Fn input;

		Linear(int kind, float k, Fn input) {
			this.kind = kind;
			this.k = k;
			this.input = input;
			flat = input.flat;
			pure = input.pure;
			float[] r = new float[2];
			linearRange(kind, input.lo, input.hi, k, r);
			lo = r[0];
			hi = r[1];
		}

		@Override
		float one(Spot s) {
			return linear(kind, input.at(s), k);
		}

		@Override
		void row(Column c, float[] o, int a, int b) {
			input.fill(c, o, a, b);
			linear(kind, o, a, b, k);
		}

		@Override
		void range(Column c, float[] l, float[] h, int a, int b) {
			input.range(c, l, h, a, b);
			float[] r = c.pair;
			for (int i = a; i < b; i++) {
				linearRange(kind, l[i], h[i], k, r);
				l[i] = r[0];
				h[i] = r[1];
			}
		}

		@Override
		Object key() {
			return List.of("linear", kind, Float.floatToRawIntBits(k), input);
		}
	}

	/** Not under one number and not over another; either may be infinite. */
	static final class Clamp extends Fn {
		private final float a, b;
		private final Fn input;

		Clamp(Fn input, float a, float b) {
			this.input = input;
			this.a = a;
			this.b = b;
			flat = input.flat;
			pure = input.pure;
			lo = Num.clamp(input.lo, a, b);
			hi = Num.clamp(input.hi, a, b);
		}

		@Override
		float one(Spot s) {
			return Num.clamp(input.at(s), a, b);
		}

		@Override
		void row(Column c, float[] o, int f, int t) {
			input.fill(c, o, f, t);
			for (int i = f; i < t; i++) o[i] = Num.clamp(o[i], a, b);
		}

		@Override
		void range(Column c, float[] l, float[] h, int f, int t) {
			input.range(c, l, h, f, t);
			for (int i = f; i < t; i++) {
				l[i] = Num.clamp(l[i], a, b);
				h[i] = Num.clamp(h[i], a, b);
			}
		}

		@Override
		Object key() {
			return List.of("clamp", input, a, b);
		}
	}

	static final int ADD = 0, SUB = 1, MUL = 2, DIV = 3, MIN = 4, MAX = 5;

	static float two(int kind, float a, float b) {
		return switch (kind) {
			case ADD -> a + b;
			case SUB -> a - b;
			case MUL -> a * b;
			case DIV -> a / b;
			case MIN -> Math.min(a, b);
			default -> Math.max(a, b);
		};
	}

	/** r holds the limits of the first and gets those of both. */
	static void twoRange(int kind, float[] r, float m, float n) {
		float l = r[0], h = r[1];
		switch (kind) {
			case ADD -> {
				r[0] = l + m;
				r[1] = h + n;
			}
			case SUB -> {
				r[0] = l - n;
				r[1] = h - m;
			}
			case DIV -> {
				boolean through = m <= 0.0F && n >= 0.0F;
				float p = l / m, q = l / n, s = h / m, t = h / n;
				r[0] = through ? Float.NEGATIVE_INFINITY : Math.min(Math.min(p, q), Math.min(s, t));
				r[1] = through ? Float.POSITIVE_INFINITY : Math.max(Math.max(p, q), Math.max(s, t));
			}
			case MUL -> {
				float p = times(l, m), q = times(l, n), s = times(h, m), t = times(h, n);
				r[0] = Math.min(Math.min(p, q), Math.min(s, t));
				r[1] = Math.max(Math.max(p, q), Math.max(s, t));
			}
			case MIN -> {
				r[0] = Math.min(l, m);
				r[1] = Math.min(h, n);
			}
			default -> {
				r[0] = Math.max(l, m);
				r[1] = Math.max(h, n);
			}
		}
		if (Float.isNaN(r[0])) r[0] = Float.NEGATIVE_INFINITY;
		if (Float.isNaN(r[1])) r[1] = Float.POSITIVE_INFINITY;
	}

	static final class Two extends Fn {
		final int kind;
		final Fn a, b;

		Two(int kind, Fn a, Fn b) {
			this.kind = kind;
			this.a = a;
			this.b = b;
			flat = a.flat && b.flat;
			pure = a.pure && b.pure;
			float[] r = {a.lo, a.hi};
			twoRange(kind, r, b.lo, b.hi);
			lo = r[0];
			hi = r[1];
		}

		/** Whether the second function can make a difference. */
		private boolean second(float d) {
			return switch (kind) {
				case MUL, DIV -> d != 0.0F;
				case MIN -> d > b.lo;
				case MAX -> d < b.hi;
				default -> true;
			};
		}

		@Override
		float one(Spot s) {
			float d = a.at(s);
			if (!second(d)) return d;
			return two(kind, d, b.at(s));
		}

		@Override
		void row(Column c, float[] o, int f, int t) {
			a.fill(c, o, f, t);
			if (b.flat && (kind == ADD || kind == MUL)) {
				float e = b.level(c);
				if (kind == ADD) for (int i = f; i < t; i++) o[i] = o[i] + e;
				else for (int i = f; i < t; i++) o[i] = o[i] * e;
				return;
			}
			float[] e = c.take();
			for (int i = f; i < t; ) {
				if (!second(o[i])) {
					i++;
					continue;
				}
				int j = i + 1;
				while (j < t && second(o[j])) j++;
				b.fill(c, e, i, j);
				switch (kind) {
					case ADD -> {
						for (; i < j; i++) o[i] = o[i] + e[i];
					}
					case MUL -> {
						for (; i < j; i++) o[i] = o[i] * e[i];
					}
					case MIN -> {
						for (; i < j; i++) o[i] = Math.min(o[i], e[i]);
					}
					case MAX -> {
						for (; i < j; i++) o[i] = Math.max(o[i], e[i]);
					}
					default -> {
						for (; i < j; i++) o[i] = two(kind, o[i], e[i]);
					}
				}
			}
			c.give(1);
		}

		@Override
		void range(Column c, float[] l, float[] h, int f, int t) {
			a.range(c, l, h, f, t);
			if (kind == MIN) {
				boolean below = true;
				for (int i = f; i < t && below; i++) below = h[i] < 0.0F;
				if (below) { // under zero already: that is all anybody wants to know
					Arrays.fill(l, f, t, Float.NEGATIVE_INFINITY);
					return;
				}
			}
			float[] m = c.take(), n = c.take(), r = c.pair;
			b.range(c, m, n, f, t);
			for (int i = f; i < t; i++) {
				r[0] = l[i];
				r[1] = h[i];
				twoRange(kind, r, m[i], n[i]);
				l[i] = r[0];
				h[i] = r[1];
			}
			c.give(2);
		}

		@Override
		Object key() {
			return List.of("two", kind, a, b);
		}
	}

	/** From one function to another as a third goes from 0 to 1. */
	static final class Lerp extends Fn {
		private final Fn by, a, b;

		Lerp(Fn by, Fn a, Fn b) {
			this.by = by;
			this.a = a;
			this.b = b;
			flat = by.flat && a.flat && b.flat;
			pure = by.pure && a.pure && b.pure;
			float[] r = new float[2];
			range(by.lo, by.hi, a.lo, a.hi, b.lo, b.hi, r);
			lo = r[0];
			hi = r[1];
		}

		private static void range(float tl, float th, float al, float ah, float bl, float bh, float[] r) {
			if (tl == th && (tl == 0.0F || tl == 1.0F)) {
				r[0] = tl == 0.0F ? al : bl;
				r[1] = tl == 0.0F ? ah : bh;
				return;
			}
			float l = Math.min(al, bl), h = Math.max(ah, bh);
			if (tl == th && tl > 0.0F && tl < 1.0F) {
				l = al + tl * (bl - al);
				h = ah + tl * (bh - ah);
			} else if (tl < 0.0F || th > 1.0F) {
				l = Float.NEGATIVE_INFINITY;
				h = Float.POSITIVE_INFINITY;
			}
			float room = 4.0E-7F * (1.0F + big(al) + big(ah) + big(bl) + big(bh));
			r[0] = Float.isNaN(l) ? Float.NEGATIVE_INFINITY : l - room;
			r[1] = Float.isNaN(h) ? Float.POSITIVE_INFINITY : h + room;
		}

		private static float big(float f) {
			return Float.isInfinite(f) ? 0.0F : Math.abs(f);
		}

		@Override
		float one(Spot s) {
			float t = by.at(s);
			return t == 0.0F ? a.at(s) : t == 1.0F ? b.at(s) : Num.lerp(t, a.at(s), b.at(s));
		}

		@Override
		void row(Column c, float[] o, int f, int e) {
			float[] t = c.take();
			by.fill(c, t, f, e);
			for (int i = f; i < e; ) {
				int k = kind(t[i]), j = i + 1;
				while (j < e && kind(t[j]) == k) j++;
				if (k == 0) {
					a.fill(c, o, i, j);
				} else {
					b.fill(c, o, i, j);
					if (k == 2) {
						float[] m = c.take();
						a.fill(c, m, i, j);
						for (int q = i; q < j; q++) o[q] = Num.lerp(t[q], m[q], o[q]);
						c.give(1);
					}
				}
				i = j;
			}
			c.give(1);
		}

		private static int kind(float t) {
			return t == 0.0F ? 0 : t == 1.0F ? 1 : 2;
		}

		@Override
		void range(Column c, float[] l, float[] h, int f, int e) {
			float[] tl = c.take(), th = c.take(), m = c.take(), n = c.take(), r = c.pair;
			by.range(c, tl, th, f, e);
			b.range(c, l, h, f, e);
			a.range(c, m, n, f, e);
			for (int i = f; i < e; i++) {
				range(tl[i], th[i], m[i], n[i], l[i], h[i], r);
				l[i] = r[0];
				h[i] = r[1];
			}
			c.give(4);
		}

		@Override
		Object key() {
			return List.of("lerp", by, a, b);
		}
	}

	/** One function where a third is within limits, another elsewhere. */
	static final class Choice extends Fn {
		private final Fn input, in, out;
		private final float from, to;

		Choice(Fn input, float from, float to, Fn in, Fn out) {
			this.input = input;
			this.from = from;
			this.to = to;
			this.in = in;
			this.out = out;
			flat = input.flat && in.flat && out.flat;
			pure = input.pure && in.pure && out.pure;
			lo = Math.min(in.lo, out.lo);
			hi = Math.max(in.hi, out.hi);
		}

		private boolean inside(float d) {
			return d >= from && d < to;
		}

		@Override
		float one(Spot s) {
			return inside(input.at(s)) ? in.at(s) : out.at(s);
		}

		@Override
		void row(Column c, float[] o, int a, int b) {
			float[] v = c.take();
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
		void range(Column c, float[] l, float[] h, int a, int b) {
			float[] m = c.take(), n = c.take();
			input.range(c, m, n, a, b);
			for (int i = a; i < b; ) {
				int k = side(m[i], n[i]), j = i + 1;
				while (j < b && side(m[j], n[j]) == k) j++;
				if (k != 0) {
					(k > 0 ? in : out).range(c, l, h, i, j);
				} else {
					in.range(c, l, h, i, j);
					float[] p = c.take(), q = c.take();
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

		private int side(float l, float h) {
			return l >= from && h < to ? 1 : h < from || l >= to ? -1 : 0;
		}

		@Override
		Object key() {
			return List.of("choice", input, from, to, in, out);
		}
	}

	/** One of several functions, by the place of a value among thresholds: caves are wide here and narrow there. */
	static final class Pick extends Fn {
		private final Fn input;
		private final float[] at;
		private final Fn[] of;

		Pick(Fn input, float[] at, Fn[] of) {
			this.input = input;
			this.at = at;
			this.of = of;
			flat = input.flat;
			pure = input.pure;
			lo = Float.POSITIVE_INFINITY;
			hi = Float.NEGATIVE_INFINITY;
			for (Fn f : of) {
				flat &= f.flat;
				pure &= f.pure;
				lo = Math.min(lo, f.lo);
				hi = Math.max(hi, f.hi);
			}
		}

		private int kind(float d) {
			for (int i = 0; i < at.length; i++) if (d < at[i]) return i;
			return at.length;
		}

		@Override
		float one(Spot s) {
			return of[kind(input.at(s))].at(s);
		}

		@Override
		void row(Column c, float[] o, int a, int b) {
			float[] in = c.take();
			input.fill(c, in, a, b);
			for (int i = a; i < b; ) {
				int k = kind(in[i]), j = i + 1;
				while (j < b && kind(in[j]) == k) j++;
				of[k].fill(c, o, i, j);
				i = j;
			}
			c.give(1);
		}

		@Override
		void range(Column c, float[] l, float[] h, int a, int b) {
			float[] m = c.take(), n = c.take();
			input.range(c, m, n, a, b);
			for (int i = a; i < b; ) {
				int k = kind(m[i]), t = kind(n[i]), j = i + 1;
				while (j < b && kind(m[j]) == k && kind(n[j]) == t) j++;
				of[k].range(c, l, h, i, j);
				if (t > k) {
					float[] p = c.take(), q = c.take();
					for (int f = k + 1; f <= t; f++) {
						of[f].range(c, p, q, i, j);
						for (int x = i; x < j; x++) {
							l[x] = Math.min(l[x], p[x]);
							h[x] = Math.max(h[x], q[x]);
						}
					}
					c.give(2);
				}
				i = j;
			}
			c.give(2);
		}

		@Override
		Object key() {
			return List.of("pick", input, Arrays.toString(at), List.of(of));
		}
	}

	/** A curve through points whose heights may be curves of other functions. */
	static final class Curve extends Fn {
		private final Fn input;
		private final float[] at, slope;
		private final Fn[] value;

		Curve(Fn input, float[] at, Fn[] value, float[] slope, float lo, float hi) {
			this.input = input;
			this.at = at;
			this.value = value;
			this.slope = slope;
			flat = input.flat;
			pure = input.pure;
			for (Fn v : value) {
				flat &= v.flat;
				pure &= v.pure;
			}
			this.lo = lo;
			this.hi = hi;
		}

		@Override
		float one(Spot s) {
			float f = input.at(s);
			int n = at.length - 1;
			if (f <= at[0]) return end(f, value[0].one(s), 0);
			if (f >= at[n]) return end(f, value[n].one(s), n);
			int j = 1;
			while (j < n && !(f < at[j])) j++;
			int i = j - 1;
			float g = at[i], a = value[i].one(s), b = value[j].one(s), d = at[j] - g, e = b - a, t = (f - g) / d;
			float p = slope[i] * d - e, q = -slope[j] * d + e;
			return Num.lerp(t, a, b) + t * (1.0F - t) * Num.lerp(t, p, q);
		}

		private float end(float f, float v, int i) {
			return slope[i] == 0.0F ? v : v + slope[i] * (f - at[i]);
		}

		@Override
		Object key() {
			return List.of("curve", input, Arrays.toString(at), Arrays.asList(value), Arrays.toString(slope));
		}
	}

	/** A function kept in the atlas. */
	static final class Kept extends Fn {
		private final Fn input;

		Kept(Fn input) {
			this.input = input;
			flat = true;
			pure = input.pure;
			lo = input.lo;
			hi = input.hi;
		}

		@Override
		float one(Spot s) {
			return input.at(s);
		}

		@Override
		Object key() {
			return List.of("kept", input);
		}
	}

	/** The first height from above at which another function is over zero. */
	static final class Top extends Fn {
		private final Fn density, upper;
		private final int lower, step;

		Top(Fn density, Fn upper, int lower, int step) {
			this.density = density;
			this.upper = upper;
			this.lower = lower;
			this.step = step;
			flat = upper.flat;
			pure = upper.pure;
			lo = lower;
			hi = Math.max(lower, upper.hi);
		}

		@Override
		float one(Spot s) {
			int y = s.y, i = Num.floor(upper.at(s) / step) * step, r = lower;
			boolean was = s.volume;
			s.volume = false; // these are always asked one by one
			for (int j = i; i > lower && j >= lower; j -= step) {
				s.y = j;
				if (density.at(s) > 0.0F) {
					r = j;
					break;
				}
			}
			s.y = y;
			s.volume = was;
			return r;
		}

		@Override
		Object key() {
			return List.of("top", density, upper, lower, step);
		}
	}
}
