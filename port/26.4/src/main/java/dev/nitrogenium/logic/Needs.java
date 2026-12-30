package dev.nitrogenium.logic;

import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;

import java.util.List;
import java.util.Map;

/**
 * The memories a behaviour needs before it can begin. A villager has some eighty behaviours and tries all of them every
 * tick; nearly every one stops at the same missing memory as the tick before, so that one is asked for first.
 */
public final class Needs {
	private final MemoryModuleType<?>[] kinds;
	private final MemoryStatus[] states;
	private int last;

	private Needs(MemoryModuleType<?>[] kinds, MemoryStatus[] states) {
		this.kinds = kinds;
		this.states = states;
	}

	public static Needs of(Map<MemoryModuleType<?>, MemoryStatus> map) {
		MemoryModuleType<?>[] k = new MemoryModuleType<?>[map.size()];
		MemoryStatus[] s = new MemoryStatus[k.length];
		int i = 0;
		for (Map.Entry<MemoryModuleType<?>, MemoryStatus> e : map.entrySet()) {
			k[i] = e.getKey();
			s[i++] = e.getValue();
		}
		return new Needs(k, s);
	}

	public static Needs of(List<MemoryModuleType<?>> kinds, List<MemoryStatus> states) {
		return new Needs(kinds.toArray(new MemoryModuleType<?>[0]), states.toArray(new MemoryStatus[0]));
	}

	public int size() {
		return kinds.length;
	}

	public boolean met(Brain<?> brain) {
		int n = kinds.length;
		if (n == 0) return true;
		if (!brain.checkMemory(kinds[last], states[last])) return false;
		for (int i = 0; i < n; i++) {
			if (i != last && !brain.checkMemory(kinds[i], states[i])) {
				last = i;
				return false;
			}
		}
		return true;
	}

	/** Implemented by behaviours that were put together from conditions: what they need, if nothing else comes before it. */
	public interface Told {
		void nitrogenium$needs(Needs needs);
	}

	/** Implemented by the game's builder of such behaviours: what was asked of it so far. */
	public interface Teller {
		Needs nitrogenium$told();
	}
}
