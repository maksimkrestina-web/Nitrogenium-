package dev.nitrogenium.cpu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class CoresTest {
	@Test
	void slowGroup() {
		// Snapdragon 865: four small cores, three big ones, one bigger still
		assertEquals(0b11110000L, Cores.fastMask(new long[] {1804800, 1804800, 1804800, 1804800, 2419200, 2419200, 2419200, 2841600}));
		assertEquals(0, Cores.fastMask(new long[] {3000000, 3000000}));
		assertEquals(0, Cores.fastMask(new long[] {3000000, 2900000}));
		assertEquals(0, Cores.fastMask(new long[] {1800000, 0, 2800000}));
	}

	@Test
	void coreOfAThreadWhoseNameHasBrackets() {
		StringBuilder s = new StringBuilder("123 (Render (x) thread) R");
		for (int field = 4; field <= 52; field++) s.append(' ').append(field == 39 ? 5 : 1000 + field);
		assertEquals(5, Cores.core(s.append('\n').toString()));
	}

	@Test
	void thisThreadIsSomewhere() {
		Assumptions.assumeTrue(System.getProperty("os.name").contains("Linux"));
		int core = Cores.current();
		assertTrue(core >= 0 && core < 1024, "core " + core);
	}
}
