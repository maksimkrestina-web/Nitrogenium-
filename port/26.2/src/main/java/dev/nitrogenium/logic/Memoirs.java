package dev.nitrogenium.logic;

import net.minecraft.world.entity.ai.memory.MemoryModuleType;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Arrays;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The memories of a mob in a row. Villagers ask for them a few hundred times a tick; here the answer is one read of an
 * array, because every kind of memory knows its number.
 */
public final class Memoirs<V> extends AbstractMap<MemoryModuleType<?>, V> {
	private static final AtomicInteger NUMBERS = new AtomicInteger();

	/** Implemented by the game's kinds of memory. */
	public interface Numbered {
		int nitrogenium$number();
	}

	public static int next() {
		return NUMBERS.getAndIncrement();
	}

	/** Place + 1 of a kind by its number. */
	private short[] places = new short[NUMBERS.get() + 8];
	private MemoryModuleType<?>[] kinds = new MemoryModuleType<?>[8];
	private Object[] values = new Object[8];
	private int size;

	public Memoirs(Map<MemoryModuleType<?>, V> from) {
		int n = Math.max(8, from.size());
		kinds = new MemoryModuleType<?>[n];
		values = new Object[n];
		from.forEach(this::put);
	}

	private int place(Object kind) {
		int n = ((Numbered) kind).nitrogenium$number();
		return n < places.length ? places[n] - 1 : -1;
	}

	@SuppressWarnings("unchecked")
	@Override
	public V get(Object kind) {
		int i = kind instanceof MemoryModuleType<?> ? place(kind) : -1;
		return i < 0 ? null : (V) values[i];
	}

	@Override
	public boolean containsKey(Object kind) {
		return kind instanceof MemoryModuleType<?> && place(kind) >= 0;
	}

	@SuppressWarnings("unchecked")
	@Override
	public V put(MemoryModuleType<?> kind, V value) {
		int i = place(kind);
		if (i >= 0) {
			V old = (V) values[i];
			values[i] = value;
			return old;
		}
		int n = ((Numbered) kind).nitrogenium$number();
		if (n >= places.length) places = Arrays.copyOf(places, n + 8);
		if (size == kinds.length) {
			kinds = Arrays.copyOf(kinds, size * 2);
			values = Arrays.copyOf(values, size * 2);
		}
		kinds[size] = kind;
		values[size] = value;
		places[n] = (short) ++size;
		return null;
	}

	@Override
	public int size() {
		return size;
	}

	/** Kinds and values by place, for loops without a cursor. */
	public MemoryModuleType<?> kind(int i) {
		return kinds[i];
	}

	@SuppressWarnings("unchecked")
	public V value(int i) {
		return (V) values[i];
	}

	@Override
	public void clear() {
		Arrays.fill(places, (short) 0);
		Arrays.fill(kinds, null);
		Arrays.fill(values, null);
		size = 0;
	}

	@Override
	public Set<Entry<MemoryModuleType<?>, V>> entrySet() {
		return new AbstractSet<>() {
			@Override
			public Iterator<Entry<MemoryModuleType<?>, V>> iterator() {
				return new Iterator<>() {
					private int i;

					@Override
					public boolean hasNext() {
						return i < size;
					}

					@Override
					public Entry<MemoryModuleType<?>, V> next() {
						if (i >= size) throw new NoSuchElementException();
						int at = i++;
						return new SimpleEntry<>(kinds[at], value(at)) {
							@Override
							public V setValue(V v) {
								values[at] = v;
								return super.setValue(v);
							}
						};
					}
				};
			}

			@Override
			public int size() {
				return size;
			}
		};
	}
}
