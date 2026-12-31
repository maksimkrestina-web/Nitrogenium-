package dev.nitrogenium.far;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Which of a server's worlds it is, from what is known of them. */
class PlacesTest {
	private static int pick(boolean varied, int... knownSameOwn) {
		int n = knownSameOwn.length / 3;
		int[] known = new int[n], same = new int[n];
		boolean[] own = new boolean[n];
		for (int i = 0; i < n; i++) {
			known[i] = knownSameOwn[i * 3];
			same[i] = knownSameOwn[i * 3 + 1];
			own[i] = knownSameOwn[i * 3 + 2] == 1;
		}
		return Places.choose(known, same, own, varied);
	}

	@Test
	void theSameLandIsTheSameWorld() {
		assertEquals(0, pick(true, 100, 95, 1));
		assertEquals(1, pick(true, 100, 5, 1, 80, 78, 1));
		assertEquals(0, pick(true, 60, 40, 1)); // somebody has built a lot
	}

	@Test
	void anotherPartOfTheWorldIsStillTheWorld() {
		assertEquals(0, pick(true, 0, 0, 1));
		assertEquals(1, pick(true, 100, 3, 1, 0, 0, 1));
	}

	@Test
	void anotherLandWithTheSameNumberIsANewWorld() {
		assertEquals(-1, pick(true, 100, 5, 1));
		assertEquals(-1, pick(true));
	}

	@Test
	void aNumberThatChangesEveryTimeIsSeenThrough() {
		assertEquals(0, pick(true, 100, 97, 0));
		assertEquals(-1, pick(true, 100, 70, 0));
		assertEquals(-1, pick(false, 100, 100, 0)); // flat land looks the same everywhere
		assertEquals(-1, pick(true, 5, 5, 0));
	}
}
