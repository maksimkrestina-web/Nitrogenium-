package dev.nitrogenium.memory;

import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * All states of one block in a row. The game gives every state two maps: one with its own values, one that leads to
 * every state that differs in a single value. But the states stand in the order of their values, like the numbers on a
 * counter, so the state next door is found by adding: one table for the whole block is enough.
 */
public final class States {
	/** A state that knows its place in the row. */
	public interface Placed {
		Map<Property<?>, Comparable<?>> nitrogenium$first();

		void nitrogenium$place(States all, int at, Comparable<?>[] mine);
	}

	private static final Reference2ObjectArrayMap<Property<?>, Comparable<?>> NOTHING = new Reference2ObjectArrayMap<>(0);

	/** The last block whose states stand in another order: asked about once, not once for every state. */
	private static Object refused;

	private final Property<?>[] keys;
	private final Collection<Property<?>> names;
	private final int[] step;
	/** What stands at each place of a property; the places of a number or an enum are found without looking through them. */
	private final Comparable<?>[][] values;
	private final int[][] places;
	private final Object[] all;

	private States(Property<?>[] keys, int[] step, Comparable<?>[][] values, int[][] places, Object[] all) {
		this.keys = keys;
		this.names = Collections.unmodifiableList(java.util.Arrays.asList(keys));
		this.step = step;
		this.values = values;
		this.places = places;
		this.all = all;
	}

	/** Puts the states of a block in a row. False: they do not stand like the numbers on a counter, and the game keeps its maps. */
	public static boolean line(Map<?, ?> states) {
		if (states == refused) return false;
		if (line(states.values())) return true;
		refused = states;
		return false;
	}

	private static boolean line(Collection<?> states) {
		int n = states.size();
		Object[] all = states.toArray();
		if (n == 0 || !(all[0] instanceof Placed first)) return false;
		Map<Property<?>, Comparable<?>> example = first.nitrogenium$first();
		Property<?>[] keys = example.keySet().toArray(new Property<?>[0]);
		int[] step = new int[keys.length];
		Comparable<?>[][] values = new Comparable<?>[keys.length][];
		int[][] places = new int[keys.length][];
		int count = 1;
		for (int k = keys.length - 1; k >= 0; k--) {
			step[k] = count;
			values[k] = keys[k].getPossibleValues().toArray(new Comparable<?>[0]);
			places[k] = places(values[k]);
			count *= values[k].length;
		}
		if (count != n) return false;
		States row = new States(keys, step, values, places, all);
		Comparable<?>[][] mine = new Comparable<?>[n][keys.length];
		for (int i = 0; i < n; i++) {
			if (!(all[i] instanceof Placed p)) return false;
			Map<Property<?>, Comparable<?>> has = p.nitrogenium$first();
			if (has == null || has.size() != keys.length) return false;
			for (int k = 0; k < keys.length; k++) {
				Comparable<?> v = values[k][i / step[k] % values[k].length];
				if (!v.equals(has.get(keys[k]))) return false;
				mine[i][k] = v;
			}
		}
		for (int i = 0; i < n; i++) ((Placed) all[i]).nitrogenium$place(row, i, mine[i]);
		return true;
	}

	/** The place of a value by its number: the ordinal of an enum, the number itself, the truth. Null: look through them. */
	private static int @Nullable [] places(Comparable<?>[] values) {
		int most = -1;
		for (Comparable<?> v : values) {
			int id = id(v);
			if (id < 0 || id > 4096) return null;
			most = Math.max(most, id);
		}
		int[] to = new int[most + 1];
		java.util.Arrays.fill(to, -1);
		for (int i = 0; i < values.length; i++) {
			if (values[i].getClass() != values[0].getClass() && !(values[i] instanceof Enum<?>)) return null;
			to[id(values[i])] = i;
		}
		return to;
	}

	private static int id(Object v) {
		return v instanceof Enum<?> e ? e.ordinal() : v instanceof Integer i ? i : v instanceof Boolean b ? b ? 1 : 0 : -1;
	}

	/** Where a property stands; -1: this block does not have it. */
	public int find(Property<?> key) {
		Property<?>[] keys = this.keys;
		for (int i = 0; i < keys.length; i++) if (keys[i] == key) return i;
		return -1;
	}

	/** The state that differs from the one at this place only in one value; null: there is none with such a value. */
	public @Nullable Object with(int at, int key, Object value) {
		Comparable<?>[] v = values[key];
		int[] by = places[key];
		int to = -1;
		if (by != null) {
			int id = id(value);
			if (id >= 0 && id < by.length) to = by[id];
			if (to >= 0 && v[to] != value && !v[to].equals(value)) to = -1;
		} else {
			for (int i = 0; i < v.length && to < 0; i++) if (v[i].equals(value)) to = i;
		}
		if (to < 0) return null;
		int s = step[key];
		return all[at + (to - at / s % v.length) * s];
	}

	public Collection<Property<?>> names() {
		return names;
	}

	/** The values as the map the game gives out. */
	public Map<Property<?>, Comparable<?>> map(Comparable<?>[] mine) {
		return keys.length == 0 ? NOTHING : new Reference2ObjectArrayMap<>(keys, mine);
	}
}
