package dev.nitrogenium.util.preset;

import dev.nitrogenium.render.light.LightSettings;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class PresetTest {
	@Test
	void aCodeBringsTheSameLook() {
		Random luck = new Random(3);
		for (int i = 0; i < 200; i++) {
			LightSettings a = new LightSettings();
			a.applyLook(LightSettings.Look.values()[luck.nextInt(LightSettings.Look.values().length - 1)]);
			if (luck.nextBoolean()) Preset.surprise(a, luck);
			a.haze = luck.nextInt(31) / 10.0;
			a.exposure = (luck.nextInt(41) - 20) / 10.0;
			String code = Preset.write(a);
			assertTrue(code.length() < 160, code);
			LightSettings b = new LightSettings();
			b.shadows = LightSettings.Shadows.LOW;
			assertTrue(Preset.read("look at this: " + code + " , nice?", b));
			assertEquals(a.mood, b.mood);
			assertEquals(a.own.on, b.own.on);
			if (a.own.on) assertArrayEquals(a.own.all, b.own.all);
			assertEquals(a.haze, b.haze, 0.013);
			assertEquals(a.exposure, b.exposure, 0.017);
			assertEquals(LightSettings.Shadows.LOW, b.shadows, "what costs frames stays");
			assertEquals(code, Preset.write(b));
		}
	}

	@Test
	void nonsenseChangesNothing() {
		LightSettings s = new LightSettings();
		s.haze = 2;
		Random luck = new Random(5);
		String good = Preset.write(s);
		for (String bad : new String[]{null, "", "NITRO1-", "NITRO1-AAAA", good.substring(0, good.length() - 1), good.replace("NITRO1", "NITRO2")}) assertFalse(Preset.read(bad, s));
		for (int i = 0; i < 2000; i++) {
			char[] c = good.toCharArray();
			c[7 + luck.nextInt(c.length - 7)] = (char) ('A' + luck.nextInt(26));
			LightSettings t = new LightSettings();
			if (Preset.read(new String(c), t)) assertEquals(good, Preset.write(t));
		}
		assertEquals(2, s.haze);
	}

	@Test
	void coloursGoBothWays() {
		Random luck = new Random(7);
		for (int i = 0; i < 1000; i++) {
			int c = luck.nextInt(1 << 24);
			float[] h = Preset.hsb(c);
			assertEquals(c, Preset.hsb(h[0], h[1], h[2]));
		}
		assertEquals(0xFF0000, Preset.hsb(1f, 1f, 1f));
		assertEquals(0x00FF00, Preset.hsb(1 / 3f, 1f, 1f));
	}
}
