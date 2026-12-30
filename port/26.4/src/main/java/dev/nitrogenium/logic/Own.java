package dev.nitrogenium.logic;

import java.lang.reflect.Method;

/**
 * Whether a class answers a method of the game in its own way. A block that does nothing when it is touched does not
 * have to be asked at every step of every mob. The method is found through a sample class that overrides it, so its
 * name is right in every version and mapping.
 */
public final class Own {
	private final Class<?> base;
	private final String name;
	private final Class<?>[] takes;
	private final ClassValue<Boolean> known = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return look(type);
		}
	};

	/** @param sample a class that overrides just one method; {@code base} is the class of the game that has it first */
	public Own(Class<?> sample, Class<?> base) {
		this.base = base;
		String name = null;
		Class<?>[] takes = null;
		try {
			for (Method m : sample.getDeclaredMethods()) {
				if (m.isSynthetic()) continue;
				name = m.getName();
				takes = m.getParameterTypes();
				break;
			}
		} catch (Throwable t) {
			// nothing is known then, and every class counts as special
		}
		this.name = name;
		this.takes = takes;
	}

	/** True when the class or a parent below the base has the method; true as well when that cannot be found out. */
	public boolean in(Class<?> type) {
		return known.get(type);
	}

	private boolean look(Class<?> type) {
		if (name == null) return true;
		try {
			for (Class<?> c = type; c != null && c != base; c = c.getSuperclass()) {
				for (Method m : c.getDeclaredMethods()) {
					if (m.getName().equals(name) && java.util.Arrays.equals(m.getParameterTypes(), takes)) return true;
				}
			}
			return false;
		} catch (Throwable t) {
			return true;
		}
	}
}
