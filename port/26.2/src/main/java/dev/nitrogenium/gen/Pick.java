package dev.nitrogenium.gen;

import java.util.Arrays;

/** One of several functions, by the place of a value among thresholds: caves are wide here and narrow there. */
final class Pick extends Fn {
	private final Fn input;
	private final double[] at;
	private final Fn[] of;

	Pick(Fn input, double[] at, Fn[] of) {
		this.input = input;
		this.at = at;
		this.of = of;
		flat = input.flat;
		lo = Double.POSITIVE_INFINITY;
		hi = Double.NEGATIVE_INFINITY;
		for (Fn f : of) {
			flat &= f.flat;
			lo = Math.min(lo, f.lo);
			hi = Math.max(hi, f.hi);
		}
	}

	private int kind(double d) {
		for (int i = 0; i < at.length; i++) if (d < at[i]) return i;
		return at.length;
	}

	@Override
	double one(Spot s) {
		return of[kind(input.at(s))].at(s);
	}

	@Override
	void row(Column c, double[] o, int a, int b) {
		double[] in = c.take();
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
	void range(Column c, double[] l, double[] h, int a, int b) {
		double[] m = c.take(), n = c.take();
		input.range(c, m, n, a, b);
		for (int i = a; i < b; ) {
			int k = kind(m[i]), t = kind(n[i]), j = i + 1;
			while (j < b && kind(m[j]) == k && kind(n[j]) == t) j++;
			of[k].range(c, l, h, i, j);
			if (t > k) {
				double[] p = c.take(), q = c.take();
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
		return java.util.List.of("pick", input, Arrays.toString(at), java.util.List.of(of));
	}
}
