package dev.nitrogenium.light;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.ObjectCollection;

/**
 * The light of all sections that are loaded. After every walk of light the game copies the whole map, thousands of
 * entries, so that others can read it while it goes on. Here the world is cut into 64 pages of four by four chunks; a
 * copy shares them all, and only a page that is written to afterwards is copied.
 */
public final class Pages<V> extends Long2ObjectOpenHashMap<V> {
	private final Long2ObjectOpenHashMap<V>[] pages;
	/** a bit for every page that nobody else reads */
	private long mine;

	private Pages(Long2ObjectOpenHashMap<V>[] pages) {
		super(1);
		this.pages = pages;
	}

	@SuppressWarnings("unchecked")
	public static <V> Pages<V> of(Long2ObjectOpenHashMap<V> all) {
		Pages<V> p = new Pages<>(new Long2ObjectOpenHashMap[64]);
		for (Long2ObjectMap.Entry<V> e : all.long2ObjectEntrySet()) p.put(e.getLongKey(), e.getValue());
		return p;
	}

	private static int page(long section) {
		return (int) (section >>> 44) & 7 | (int) (section >>> 22 & 7) << 3;
	}

	private Long2ObjectOpenHashMap<V> own(long section) {
		int i = page(section);
		Long2ObjectOpenHashMap<V> p = pages[i];
		if ((mine >>> i & 1) == 0) {
			pages[i] = p = p == null ? new Long2ObjectOpenHashMap<>() : p.clone();
			mine |= 1L << i;
		}
		return p;
	}

	@Override
	public V get(long k) {
		Long2ObjectOpenHashMap<V> p = pages[page(k)];
		return p == null ? null : p.get(k);
	}

	@Override
	public V getOrDefault(long k, V other) {
		V v = get(k);
		return v != null ? v : other;
	}

	@Override
	public boolean containsKey(long k) {
		Long2ObjectOpenHashMap<V> p = pages[page(k)];
		return p != null && p.containsKey(k);
	}

	@Override
	public V put(long k, V v) {
		return own(k).put(k, v);
	}

	@Override
	public V remove(long k) {
		return containsKey(k) ? own(k).remove(k) : null;
	}

	@Override
	public Pages<V> clone() {
		mine = 0;
		return new Pages<>(pages.clone());
	}

	@Override
	public int size() {
		int n = 0;
		for (Long2ObjectOpenHashMap<V> p : pages) if (p != null) n += p.size();
		return n;
	}

	@Override
	public boolean isEmpty() {
		return size() == 0;
	}

	@Override
	public void clear() {
		java.util.Arrays.fill(pages, null);
		mine = 0;
	}

	/** Everything in one ordinary map, for those who want to go through it. */
	private Long2ObjectOpenHashMap<V> whole() {
		Long2ObjectOpenHashMap<V> all = new Long2ObjectOpenHashMap<>(Math.max(16, size()));
		for (Long2ObjectOpenHashMap<V> p : pages) if (p != null) all.putAll(p);
		return all;
	}

	@Override
	public boolean containsValue(Object v) {
		return whole().containsValue(v);
	}

	@Override
	public FastEntrySet<V> long2ObjectEntrySet() {
		return whole().long2ObjectEntrySet();
	}

	@Override
	public LongSet keySet() {
		return whole().keySet();
	}

	@Override
	public ObjectCollection<V> values() {
		return whole().values();
	}

	@Override
	public int hashCode() {
		return whole().hashCode();
	}

	@Override
	public boolean equals(Object o) {
		return o == this || whole().equals(o);
	}
}
