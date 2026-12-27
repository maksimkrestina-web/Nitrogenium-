package dev.nitrogenium.bench;

import dev.nitrogenium.config.NitrogeniumConfig.DrawWay;
import dev.nitrogenium.render.light.LightSettings.Preset;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds settings that hold a frame rate on this device in a handful of measurements: says what to try next, is told how fast it was,
 * and stops when it knows enough. What is not measured is reckoned from what is: a part of a frame stays the same whatever the size
 * of the picture, the rest grows with the number of its points. Numbers only, nothing of the game.
 */
public final class Tuning {
	public enum Goal { SMOOTH, BALANCED, BEAUTY }

	/** @param scale of the world's resolution in percent; @param light fewer chunks and particles; @param way null: as it is;
	 *  @param far chunks of the far world */
	public record Setup(Preset shaders, int scale, boolean light, DrawWay way, int far) {
	}

	private record Seen(Setup setup, double fps) {
	}

	private static final int MOST = 7, PROBE = 60;
	private static final Preset[] LEVELS = {Preset.LOW, Preset.MEDIUM, Preset.HIGH, Preset.ULTRA};
	/** How many times faster than needed the plain game has to be for a level to be tried at once in full. */
	private static final double[] WORTH = {0, 2.2, 3.6, 7};

	private final Goal goal;
	private final boolean shaders, scales;
	private final int floor, plainFloor, top;
	private final double margin;
	private final List<DrawWay> ways;
	private final List<Seen> seen = new ArrayList<>();

	private double target;
	private DrawWay way;
	private Setup now;
	private Setup best;
	private double expected;
	/** Milliseconds of a frame of the plain game in full. */
	private double plain;
	private int level = -1;
	/** Chunks of the far world that are left; and a frame without it, 0: not asked. */
	private int land;
	private double bare;

	/**
	 * @param refresh of the screen
	 * @param phone   it gets warm, so more is kept in reserve, and a small screen forgives a lower resolution
	 * @param shaders whether they can run here at all; @param scales the same for the resolution
	 * @param ways    how the world can be drawn, the usual one first; empty: no question
	 * @param far     chunks of the far world as the player has it, 0: none
	 */
	public Tuning(Goal goal, int refresh, boolean phone, boolean shaders, boolean scales, List<DrawWay> ways, int far) {
		land = far;
		this.goal = goal;
		this.shaders = shaders && goal != Goal.SMOOTH;
		this.scales = scales;
		this.ways = ways;
		margin = phone ? 1.25 : 1.12;
		floor = !scales ? 100 : goal == Goal.BEAUTY ? phone ? 40 : 50 : phone ? 45 : 60;
		plainFloor = !scales ? 100 : phone ? 50 : 60;
		top = goal == Goal.BEAUTY ? 3 : 2;
		target = goal == Goal.BEAUTY ? 40 : goal == Goal.BALANCED ? 60 : Math.max(60, Math.min(120, refresh));
		now = new Setup(Preset.OFF, 100, false, ways.isEmpty() ? null : ways.get(0), land);
	}

	/** What to measure; null when it is done. */
	public Setup next() {
		return now;
	}

	public int tries() {
		return seen.size();
	}

	/** The answer, and how fast it should be. */
	public Setup best() {
		return best;
	}

	public double expected() {
		return expected;
	}

	/** Frames per second it aims at. */
	public int target() {
		return (int) Math.round(target);
	}

	/** The shaders do not work here after all. */
	public void broken() {
		now = null;
		plainly();
	}

	public void measured(double fps) {
		Setup s = now;
		now = null;
		fps = Math.max(0.5, fps);
		seen.add(new Seen(s, fps));
		if (s.shaders != Preset.OFF) {
			shaded(s, fps);
			return;
		}
		if (s.scale == 100 && !s.light) {
			if (plain == 0) {
				if (seen.size() < ways.size()) { // who draws the world is found out first
					now = new Setup(Preset.OFF, 100, false, ways.get(seen.size()), land);
					return;
				}
				Seen fast = null;
				// the usual way stays unless another is clearly faster
				for (Seen x : seen) if (fast == null || x.fps > fast.fps * 1.04) fast = x;
				way = fast.setup.way;
				plain = 1000 / fast.fps;
				if (land > 0 && plain > wanted()) now = new Setup(Preset.OFF, 100, false, way, 0);
				else onward();
				return;
			}
			land(s, 1000 / fps);
			return;
		}
		if (s.light) {
			settle(s, fps);
			return;
		}
		plainly();
	}

	private void onward() {
		if (shaders) begin(1000 / plain);
		else plainly();
	}

	/** Too slow with the far world: what it costs, and whether half of it would do. */
	private void land(Setup s, double ms) {
		if (bare == 0) {
			bare = ms;
			if (plain - bare < plain * 0.08) { // it is not the far world
				onward();
				return;
			}
			if (land >= 32 && bare + (plain - bare) * 0.5 <= wanted()) {
				now = new Setup(Preset.OFF, 100, false, way, land / 2);
				return;
			}
		} else if (ms <= wanted()) {
			land = s.far;
			plain = ms;
			onward();
			return;
		}
		land = 0;
		plain = bare;
		onward();
	}

	// ---------------------------------------------------------------- without shaders

	private double wanted() {
		return 1000 / (target * margin);
	}

	private double ms(int scale) {
		for (Seen x : seen) if (x.setup.shaders == Preset.OFF && !x.setup.light && x.setup.scale == scale && x.setup.way == way && x.setup.far == land) return 1000 / x.fps;
		return 0;
	}

	private void plainly() {
		if (plain <= wanted()) {
			settle(new Setup(Preset.OFF, 100, false, way, land), 1000 / plain);
			return;
		}
		if (scales) {
			double small = ms(PROBE);
			if (small == 0) {
				now = new Setup(Preset.OFF, PROBE, false, way, land);
				return;
			}
			double k = PROBE / 100.0, points = Math.max(0, plain - small) / (1 - k * k), rest = plain - points;
			int s = fits(wanted(), rest, points);
			if (s < plainFloor && target > 60) { // a fast screen is no reason for a coarse picture: smooth is smooth at 60 too
				target = 60;
				plainly();
				return;
			}
			if (s >= plainFloor) {
				settle(new Setup(Preset.OFF, s, false, way, land), 1000 / (rest + points * s * s / 1e4));
				return;
			}
			// the resolution hardly matters: what is left are fewer chunks
			now = new Setup(Preset.OFF, points > plain * 0.25 ? plainFloor : 100, true, way, land);
			return;
		}
		if (target > 60) {
			target = 60;
			plainly();
			return;
		}
		now = new Setup(Preset.OFF, 100, true, way, land);
	}

	/** Largest scale in steps of five whose frame is not longer than {@code want}. */
	private static int fits(double want, double rest, double points) {
		if (want <= rest) return 0;
		if (points < 1e-6) return 100;
		return Math.min(100, (int) (Math.sqrt((want - rest) / points) * 20 + 1e-6) * 5);
	}

	// ---------------------------------------------------------------- with shaders

	private void begin(double fps) {
		double spare = fps / (target * margin);
		level = 0;
		while (level < top && spare >= WORTH[level + 1]) level++;
		// a short way below full is reached by a smaller picture, so one level more is worth a look where beauty is asked for
		if (goal == Goal.BEAUTY && scales && level < top && spare >= WORTH[level + 1] * 0.6) level++;
		if (spare < 1 && goal == Goal.BALANCED) { // not even the plain game is fast enough
			plainly();
			return;
		}
		now = new Setup(LEVELS[level], scales && spare < WORTH[Math.min(3, level + 1)] * 0.8 ? 70 : 100, false, way, land);
	}

	private Seen seen(Preset p) {
		Seen last = null;
		for (Seen x : seen) if (x.setup.shaders == p) last = x;
		return last;
	}

	private void shaded(Setup s, double fps) {
		double t = 1000 / fps, k = s.scale / 100.0, rest = Math.min(t * 0.5, plain * 0.5);
		Seen other = null;
		for (Seen x : seen) if (x.setup.shaders == s.shaders && Math.abs(x.setup.scale - s.scale) >= 10) other = x;
		double points = (t - rest) / (k * k);
		if (other != null) { // two sizes say what does not depend on the size
			double o = other.setup.scale / 100.0, slope = (1000 / other.fps - t) / (o * o - k * k);
			if (slope > 0 && t - slope * k * k > 0) {
				points = slope;
				rest = t - slope * k * k;
			}
		}
		boolean more = seen.size() < MOST;
		int fit = fits(wanted(), rest, points);
		if (more && level < top && fit >= 100 && 1000 / (rest + points) >= target * margin * 1.6 && seen(LEVELS[level + 1]) == null) {
			level++;
			now = new Setup(LEVELS[level], 100, false, way, land);
			return;
		}
		int size = scales ? fit : fit >= 100 ? 100 : 0;
		if (size >= floor) {
			double will = 1000 / (rest + points * size * size / 1e4);
			// close to what was measured, or known from two sides
			if (!more || Math.abs(size - s.scale) <= 5 || other != null || size == 100 && s.scale >= 85) settle(new Setup(s.shaders, size, false, way, land), will);
			else now = new Setup(s.shaders, size, false, way, land);
			return;
		}
		if (level > 0) {
			level--;
			Seen before = seen(LEVELS[level]);
			if (before != null) shaded(before.setup, before.fps, true);
			else if (more) now = new Setup(LEVELS[level], scales ? 70 : 100, false, way, land);
			else plainly();
			return;
		}
		double least = 1000 / (rest + points * floor * floor / 1e4);
		if (goal == Goal.BEAUTY && more && s.scale - floor > 5 && least >= target * 0.7) { // far from what was measured: better look
			now = new Setup(s.shaders, floor, false, way, land);
			return;
		}
		// where beauty was asked for, a little slower than wished is still an answer
		if (goal == Goal.BEAUTY && least >= target * 0.75) settle(new Setup(s.shaders, floor, false, way, land), least);
		else plainly();
	}

	/** Back to a level that was good enough before the next one was tried. */
	private void shaded(Setup s, double fps, boolean known) {
		if (known) settle(s, fps);
	}

	private void settle(Setup s, double fps) {
		now = null;
		best = s;
		expected = fps;
	}
}
