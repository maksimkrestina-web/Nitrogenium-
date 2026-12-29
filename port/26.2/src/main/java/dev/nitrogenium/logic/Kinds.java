package dev.nitrogenium.logic;

import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The classes of bodies somebody looks for, numbered as they come up. Every section and the whole world know which of
 * them they have, so a zombie in a world without villagers finds that out with one look.
 */
public final class Kinds {
	private static final int MOST = 62;
	private static volatile Class<?>[] asked = {};
	/** Goes up with every class that is asked for the first time; counts made before are not complete then. */
	public static volatile int version;

	private static final ClassValue<Integer> NUMBER = new ClassValue<>() {
		@Override
		protected Integer computeValue(Class<?> type) {
			return enter(type);
		}
	};
	private static final ConcurrentHashMap<Class<?>, long[]> MASKS = new ConcurrentHashMap<>();

	private Kinds() {
	}

	private static synchronized int enter(Class<?> type) {
		int n = asked.length;
		if (n >= MOST) return -1;
		Class<?>[] more = Arrays.copyOf(asked, n + 1);
		more[n] = type;
		asked = more;
		version++;
		return n;
	}

	/** The number of a class, -1 when there are too many of them. */
	public static int of(Class<?> type) {
		return NUMBER.get(type);
	}

	/** A bit for every numbered class a body belongs to. */
	public static long mask(Class<?> body) {
		long[] m = MASKS.get(body);
		int v = version;
		if (m != null && m[0] == v) return m[1];
		Class<?>[] all = asked;
		long bits = 0;
		for (int i = 0; i < all.length; i++) if (all[i].isAssignableFrom(body)) bits |= 1L << i;
		// an older version stored here is made again on the next question
		MASKS.put(body, new long[]{v, bits});
		return bits;
	}
}
