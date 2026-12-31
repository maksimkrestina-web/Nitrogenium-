package dev.nitrogenium.gen;

import java.lang.ref.SoftReference;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;

/**
 * The course of a cave tunnel. Every chunk digs the tunnels that begin in any of the 289 chunks around it, and the game
 * rolls the dice for each of them from the start: the same tunnel is made up to 289 times. Its course does not hang on the
 * chunk that asks, so it is worked out once and kept for the others.
 */
public final class Burrow {
	/** For tests: the game's own way. */
	public static boolean off;

	private static final int KEPT = 1024;
	/** given back when memory runs short */
	private static volatile SoftReference<AtomicReferenceArray<Burrow>> kept = new SoftReference<>(null);

	private final long seed;
	private final double x, y, z;
	private final float turn, lean;
	/** how wide it is at most, and how many steps it would have */
	public final float wide;
	public final int steps;
	/** the steps that dig: place and half the width, and their numbers */
	public final double[] at;
	public final int[] step;
	/** the two tunnels it splits into, or null */
	public final Burrow left, right;

	/** Tunnel of a cave that starts at the first step. */
	public static Burrow of(long seed, double x, double y, double z, float wide, float turn, float lean, int steps) {
		AtomicReferenceArray<Burrow> all = kept.get();
		if (all == null) kept = new SoftReference<>(all = new AtomicReferenceArray<>(KEPT));
		int i = (int) (seed ^ seed >>> 32) * 0x9E3779B1 >>> 22;
		Burrow b = all.get(i);
		if (b != null && b.seed == seed && b.x == x && b.y == y && b.z == z && b.wide == wide && b.turn == turn && b.lean == lean && b.steps == steps) return b;
		all.set(i, b = new Burrow(seed, x, y, z, wide, turn, lean, 0, steps));
		return b;
	}

	private Burrow(long seed, double x, double y, double z, float wide, float turn, float lean, int from, int steps) {
		this.seed = seed;
		this.x = x;
		this.y = y;
		this.z = z;
		this.wide = wide;
		this.turn = turn;
		this.lean = lean;
		this.steps = steps;
		SingleThreadedRandomSource random = new SingleThreadedRandomSource(seed);
		int split = random.nextInt(steps / 2) + steps / 4;
		boolean steep = random.nextInt(6) == 0;
		float turning = 0.0F, leaning = 0.0F;
		double[] at = new double[Math.max(0, steps - from) * 4];
		int[] step = new int[Math.max(0, steps - from)];
		int n = 0;
		Burrow left = null, right = null;
		for (int s = from; s < steps; s++) {
			double half = 1.5 + Mth.sin((float) Math.PI * s / steps) * wide;
			float flat = Mth.cos(lean);
			x += Mth.cos(turn) * flat;
			y += Mth.sin(lean);
			z += Mth.sin(turn) * flat;
			lean *= steep ? 0.92F : 0.7F;
			lean += leaning * 0.1F;
			turn += turning * 0.1F;
			leaning *= 0.9F;
			turning *= 0.75F;
			leaning += (random.nextFloat() - random.nextFloat()) * random.nextFloat() * 2.0F;
			turning += (random.nextFloat() - random.nextFloat()) * random.nextFloat() * 4.0F;
			if (s == split && wide > 1.0F) {
				left = new Burrow(random.nextLong(), x, y, z, random.nextFloat() * 0.5F + 0.5F, turn - (float) (Math.PI / 2), lean / 3.0F, s, steps);
				right = new Burrow(random.nextLong(), x, y, z, random.nextFloat() * 0.5F + 0.5F, turn + (float) (Math.PI / 2), lean / 3.0F, s, steps);
				break;
			}
			if (random.nextInt(4) != 0) {
				at[n * 4] = x;
				at[n * 4 + 1] = y;
				at[n * 4 + 2] = z;
				at[n * 4 + 3] = half;
				step[n++] = s;
			}
		}
		this.at = java.util.Arrays.copyOf(at, n * 4);
		this.step = java.util.Arrays.copyOf(step, n);
		this.left = left;
		this.right = right;
	}
}
