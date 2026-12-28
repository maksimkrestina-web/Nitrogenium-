package dev.nitrogenium.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.nitrogenium.bench.Tuning.Goal;
import dev.nitrogenium.bench.Tuning.Setup;
import dev.nitrogenium.config.NitrogeniumConfig.DrawWay;
import dev.nitrogenium.render.light.LightSettings.Preset;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Devices that do not exist: milliseconds of the processor, of the graphics chip for the plain picture, and what the levels cost. */
class TuningTest {
	private record Device(String name, boolean phone, int refresh, double cpu, double gpu, double[] levels, double engine, double far) {
		double fps(Setup s) {
			double k = s.scale() / 100.0, work = s.light() ? 0.7 : 1, points = gpu * k * k, still = cpu * work * (s.way() == DrawWay.SINGLE ? engine : 1);
			if (s.shaders() != Preset.OFF) {
				double m = levels[s.shaders().ordinal() - 1];
				points = gpu * m * k * k;
				still = cpu * 1.3 + gpu * m * 0.12; // shadow maps do not follow the size of the picture
			}
			return 1000 / (still + points * work + far * s.far() / 64);
		}
	}

	private static final double[] USUAL = {2.2, 4.5, 8, 13};
	private static final Device DESKTOP = new Device("RTX 2080 Ti", false, 144, 1.6, 0.6, USUAL, 1, 0.3), LAPTOP = new Device("office laptop", false, 60, 5, 4, USUAL, 1, 8),
			OLD = new Device("very old", false, 60, 14, 30, USUAL, 1, 25), PHONE = new Device("good phone", true, 120, 5, 4, USUAL, 0.8, 0), WEAK = new Device("weak phone", true, 60, 16, 14, USUAL, 1.3, 0);

	private static Tuning run(Device d, Goal goal, double noise) {
		Random r = new Random(7);
		Tuning t = new Tuning(goal, d.refresh, d.phone, true, true, d.phone ? List.of(DrawWay.GAME, DrawWay.SINGLE) : List.of(), d.phone ? 0 : 64);
		for (int i = 0; t.next() != null; i++) {
			assertTrue(i < 10, d.name + ": it never ends");
			t.measured(d.fps(t.next()) * (1 + noise * r.nextGaussian()));
		}
		assertNotNull(t.best());
		return t;
	}

	@Test
	void whatIsChosenIsAsFastAsItSays() {
		for (Device d : new Device[] {DESKTOP, LAPTOP, OLD, PHONE, WEAK}) for (Goal g : Goal.values()) for (double noise : new double[] {0, 0.03}) {
			Tuning t = run(d, g, noise);
			double real = d.fps(t.best());
			System.out.printf("%-14s %-8s %s x%d%s%s far %d: %.0f, says %.0f, aims at %d, %d tries%n", d.name, g, t.best().shaders(), t.best().scale(), t.best().light() ? " light" : "",
					t.best().way() == null ? "" : " " + t.best().way(), t.best().far(), real, t.expected(), t.target(), t.tries());
			assertTrue(Math.abs(real / t.expected() - 1) < 0.25, d.name + " " + g + ": " + real + " instead of " + t.expected());
			if (!t.best().light() && t.best().shaders() == Preset.OFF) assertTrue(real >= t.target() * 0.95, d.name + " " + g + " " + real);
			if (t.best().shaders() != Preset.OFF) assertTrue(real >= t.target() * 0.72, d.name + " " + g + " " + real);
			assertTrue(t.tries() <= 8, d.name + " " + g + " takes " + t.tries());
		}
	}

	@Test
	void strongDevicesGetBeautyAndWeakOnesSpeed() {
		assertEquals(Preset.ULTRA, run(DESKTOP, Goal.BEAUTY, 0).best().shaders());
		assertEquals(100, run(DESKTOP, Goal.BEAUTY, 0).best().scale());
		assertEquals(Preset.OFF, run(DESKTOP, Goal.SMOOTH, 0).best().shaders());
		assertEquals(Preset.OFF, run(OLD, Goal.BALANCED, 0).best().shaders());
		assertNotEquals(Preset.OFF, run(PHONE, Goal.BEAUTY, 0).best().shaders());
	}

	@Test
	void thePhoneKeepsTheFasterWayToDraw() {
		assertEquals(DrawWay.SINGLE, run(PHONE, Goal.SMOOTH, 0).best().way());
		assertEquals(DrawWay.GAME, run(WEAK, Goal.SMOOTH, 0).best().way());
	}

	@Test
	void theFarWorldGoesWhereItCostsTooMuch() {
		assertEquals(64, run(DESKTOP, Goal.SMOOTH, 0).best().far());
		assertEquals(32, run(LAPTOP, Goal.BALANCED, 0).best().far());
		assertEquals(0, run(OLD, Goal.SMOOTH, 0).best().far());
	}

	@Test
	void withoutShadersItStillAnswers() {
		Tuning t = new Tuning(Goal.BEAUTY, 60, false, true, true, List.of(), 0);
		t.measured(300);
		assertNotEquals(Preset.OFF, t.next().shaders());
		t.broken();
		assertEquals(Preset.OFF, t.best().shaders());
	}
}
