package dev.nitrogenium.render.light;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ConstellationsTest {
	@Test
	void everyLineEndsOnTheSphere() {
		Constellations c = Constellations.make(true);
		float[] p = c.picture();
		assertEquals(Constellations.WIDTH * Constellations.HEIGHT * 4, p.length);
		assertTrue(c.lineCount() > 5 && c.lineCount() * 2 <= Constellations.WIDTH * 3);
		for (int i = 0; i < c.lineCount() * 2; i++) {
			int o = (Constellations.CELLS * Constellations.WIDTH + i) * 4;
			assertEquals(1.0, Math.sqrt(p[o] * p[o] + p[o + 1] * p[o + 1] + p[o + 2] * p[o + 2]), 1e-3);
		}
	}

	@Test
	void oneFigureIsKnownToOneStyleOnly() {
		assertTrue(Constellations.make(true).lineCount() > 0);
		assertEquals(0, Constellations.make(false).lineCount());
	}

	@Test
	void starsStayNearTheirCell() {
		float[] p = Constellations.make(false).picture();
		int stars = 0;
		for (int i = 0; i < Constellations.CELLS * Constellations.WIDTH; i++) {
			if (p[i * 4 + 2] <= 0) continue;
			stars++;
			for (int k = 0; k < 2; k++) assertTrue(p[i * 4 + k] >= -0.51f && p[i * 4 + k] <= 1.51f);
			assertTrue(p[i * 4 + 3] >= 0 && p[i * 4 + 3] <= 1);
		}
		assertTrue(stars > 300, "only " + stars);
	}
}
