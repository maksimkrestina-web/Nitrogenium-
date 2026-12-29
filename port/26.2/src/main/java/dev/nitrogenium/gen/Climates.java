package dev.nitrogenium.gen;

import net.minecraft.core.QuartPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;

import java.util.ArrayList;
import java.util.List;

/**
 * Which biome belongs to a climate. The game keeps several thousand boxes in a tree of objects and walks through it for
 * every four blocks; here the same tree lies in two arrays, and a branch is left as soon as it is farther than the best
 * box so far. Boxes that are equally near are told apart as in the game: the one that was found last time stays.
 */
public final class Climates<T> {
	private static final int DIMS = 7;
	/** least and most of every dimension, node after node; the children of a node lie side by side */
	private final int[] box;
	/** first child and how many; none for a leaf */
	private final int[] first, count;
	private final Object[] value;
	private final ThreadLocal<Search> search = ThreadLocal.withInitial(Search::new);

	/** A list of climates that carries its flat copy. */
	public interface Holder<T> {
		Climates<T> nitrogenium$flat();
	}

	/** A biome source with such a list. */
	public interface Source {
		Climate.ParameterList<net.minecraft.core.Holder<Biome>> nitrogenium$parameters();
	}

	@SuppressWarnings("unchecked")
	public static <T> Climates<T> flat(Climate.ParameterList<T> l) {
		return ((Holder<T>) (Object) l).nitrogenium$flat();
	}

	/** What a thread remembers between two questions. */
	private static final class Search {
		final int[] at = new int[DIMS];
		/** node of the last answer; -1 before the first */
		int best = -1;
		long distance;
		Column column;
	}

	private Climates(List<Climate.RTree.Node<T>> nodes, int[] first, int[] count) {
		int n = nodes.size();
		box = new int[n * DIMS * 2];
		this.first = first;
		this.count = count;
		value = new Object[n];
		for (int i = 0; i < n; i++) {
			Climate.RTree.Node<T> d = nodes.get(i);
			for (int k = 0; k < DIMS; k++) {
				box[(i * DIMS + k) * 2] = Math.toIntExact(d.parameterSpace[k].min());
				box[(i * DIMS + k) * 2 + 1] = Math.toIntExact(d.parameterSpace[k].max());
			}
			if (d instanceof Climate.RTree.Leaf<T> l) value[i] = l.value;
		}
	}

	/** null if the tree holds numbers this cannot take. */
	public static <T> Climates<T> of(Climate.RTree<T> tree) {
		List<Climate.RTree.Node<T>> nodes = new ArrayList<>();
		nodes.add(tree.root);
		List<int[]> kids = new ArrayList<>();
		for (int i = 0; i < nodes.size(); i++) {
			if (nodes.get(i) instanceof Climate.RTree.SubTree<T> s) {
				kids.add(new int[] {nodes.size(), s.children.length});
				nodes.addAll(List.of(s.children));
			} else {
				kids.add(new int[] {0, 0});
			}
		}
		int[] first = new int[nodes.size()], count = new int[nodes.size()];
		for (int i = 0; i < first.length; i++) {
			first[i] = kids.get(i)[0];
			count[i] = kids.get(i)[1];
		}
		try {
			return new Climates<>(nodes, first, count);
		} catch (ArithmeticException e) {
			return null;
		}
	}

	/** How far a node is, or anything not less than the limit if it is farther. */
	private long distance(int node, int[] at, long limit) {
		int[] b = box;
		long sum = 0;
		for (int k = 0, i = node * DIMS * 2; k < DIMS; k++, i += 2) {
			int v = at[k], d = v - b[i + 1];
			if (d <= 0) {
				d = b[i] - v;
				if (d <= 0) continue;
			}
			sum += (long) d * d;
			if (sum >= limit) return sum;
		}
		return sum;
	}

	private void walk(int node, Search s) {
		int f = first[node], n = count[node];
		for (int i = f; i < f + n; i++) {
			long d = distance(i, s.at, s.distance);
			if (s.distance <= d) continue;
			if (count[i] == 0) {
				s.best = i;
				s.distance = d;
			} else {
				walk(i, s);
			}
		}
	}

	private int find(Search s) {
		if (count[0] == 0) return s.best = 0;
		s.distance = s.best < 0 ? Long.MAX_VALUE : distance(s.best, s.at, Long.MAX_VALUE);
		if (s.distance != 0L) walk(0, s);
		return s.best;
	}

	/** least depth of any box; over it, the box that is nearest once stays the nearest */
	private int least = Integer.MIN_VALUE;

	private int least() {
		if (least == Integer.MIN_VALUE) {
			int l = Integer.MAX_VALUE;
			for (int i = 0; i < count.length; i++) if (count[i] == 0) l = Math.min(l, box[(i * DIMS + 4) * 2]);
			least = l;
		}
		return least;
	}

	/** What has been found out about the climate of one column, its depth left out. */
	private static final class Column {
		/** distance of the nodes as far as they have been looked at */
		final long[] far;
		final int[] stamp;
		int now;

		Column(int nodes) {
			far = new long[nodes];
			stamp = new int[nodes];
		}
	}

	private long flat(int node, int[] at, Column c) {
		if (c.stamp[node] == c.now) return c.far[node];
		int[] b = box;
		long sum = 0;
		for (int k = 0, i = node * DIMS * 2; k < DIMS; k++, i += 2) {
			if (k == 4) continue;
			int v = at[k], d = v - b[i + 1];
			if (d <= 0) {
				d = b[i] - v;
				if (d <= 0) continue;
			}
			sum += (long) d * d;
		}
		c.stamp[node] = c.now;
		return c.far[node] = sum;
	}

	private long deep(int node, int depth) {
		int i = (node * DIMS + 4) * 2, d = depth - box[i + 1];
		if (d <= 0) {
			d = box[i] - depth;
			if (d <= 0) return 0;
		}
		return (long) d * d;
	}

	/** {@link #walk} for one depth of a column; true if another box is as near as the best. */
	private boolean walk(int node, Search s, Column c, int depth, boolean tie) {
		int f = first[node], n = count[node];
		for (int i = f; i < f + n; i++) {
			long d = deep(i, depth);
			if (d > s.distance) continue;
			d += flat(i, s.at, c);
			if (d > s.distance) continue;
			if (count[i] != 0) {
				tie = walk(i, s, c, depth, tie);
			} else if (d < s.distance) {
				s.best = i;
				s.distance = d;
				tie = false;
			} else if (i != s.best) {
				tie = true;
			}
		}
		return tie;
	}

	private static int whole(float f) {
		return (int) (long) (f * 10000.0F);
	}

	@SuppressWarnings("unchecked")
	public T find(Climate.TargetPoint t) {
		Search s = search.get();
		int[] a = s.at;
		a[0] = (int) t.temperature();
		a[1] = (int) t.humidity();
		a[2] = (int) t.continentalness();
		a[3] = (int) t.erosion();
		a[4] = (int) t.depth();
		a[5] = (int) t.weirdness();
		return (T) value[find(s)];
	}

	/** Quarter coordinates, as the game asks. */
	@SuppressWarnings("unchecked")
	public T find(Engine e, int x, int y, int z) {
		Search s = search.get();
		climate(e, x, z, s.at);
		Spot p = e.spot(x, z);
		p.y = y << 2;
		s.at[4] = whole((float) e.depth.at(p));
		if (!e.flatClimate) steep(e, p, s.at);
		return (T) value[find(s)];
	}

	private static void climate(Engine e, int x, int z, int[] a) {
		if (!e.flatClimate) return;
		double[] v = e.atlas.at(x, z).v;
		a[0] = whole((float) e.temperature.kept(v));
		a[1] = whole((float) e.humidity.kept(v));
		a[2] = whole((float) e.continents.kept(v));
		a[3] = whole((float) e.erosion.kept(v));
		a[5] = whole((float) e.weirdness.kept(v));
	}

	/** Climates of data packs that change with the height. */
	private static void steep(Engine e, Spot p, int[] a) {
		a[0] = whole((float) e.temperature.at(p));
		a[1] = whole((float) e.humidity.at(p));
		a[2] = whole((float) e.continents.at(p));
		a[3] = whole((float) e.erosion.at(p));
		a[5] = whole((float) e.weirdness.at(p));
	}

	/** All biomes of a chunk: found column by column, written in the order of the game. */
	@SuppressWarnings("unchecked")
	public static void fill(Climates<net.minecraft.core.Holder<Biome>> c, Engine e, ChunkAccess chunk) {
		Search s = c.search.get();
		int x0 = QuartPos.fromBlock(chunk.getPos().getMinBlockX()), z0 = QuartPos.fromBlock(chunk.getPos().getMinBlockZ());
		LevelHeightAccessor h = chunk.getHeightAccessorForGeneration();
		int from = h.getMinSectionY(), rows = (h.getMaxSectionY() - from + 1) * 4;
		if (!e.flatClimate || c.count[0] == 0) {
			for (int k = 0; k < rows / 4; k++) {
				LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(from + k));
				PalettedContainer<net.minecraft.core.Holder<Biome>> to = section.getBiomes().recreate();
				for (int x = 0; x < 4; x++) for (int y = 0; y < 4; y++) for (int z = 0; z < 4; z++) to.getAndSetUnchecked(x, y, z, c.find(e, x0 + x, (from + k) * 4 + y, z0 + z));
				section.biomes = to;
			}
			return;
		}
		if (s.column == null) s.column = new Column(c.count.length);
		int[] found = new int[rows * 16];
		int[][] at = new int[16][DIMS];
		int[] depth = new int[rows * 16];
		int least = c.least(), last = s.best;
		for (int i = 0; i < 16; i++) {
			int x = x0 + (i >> 2), z = z0 + (i & 3);
			climate(e, x, z, at[i]);
			System.arraycopy(at[i], 0, s.at, 0, DIMS);
			Column m = s.column;
			m.now++;
			Spot p = e.spot(x, z);
			boolean falls = true;
			for (int y = 0; y < rows; y++) {
				p.y = from * 4 + y << 2;
				depth[y << 4 | i] = whole((float) e.depth.at(p));
				falls &= y == 0 || depth[y << 4 | i] <= depth[y - 1 << 4 | i];
			}
			int best = -1;
			for (int y = 0; y < rows; y++) {
				int d = depth[y << 4 | i];
				s.best = best;
				s.distance = best < 0 ? Long.MAX_VALUE : c.deep(best, d) + c.flat(best, s.at, m);
				boolean tie = c.walk(0, s, m, d, false);
				best = s.best;
				found[y << 4 | i] = tie ? ~best : best;
				if (falls && d <= least && c.box[(best * DIMS + 4) * 2] == least) { // open sky: nothing changes any more
					for (y++; y < rows; y++) found[y << 4 | i] = tie ? ~best : best;
				}
			}
		}
		s.best = last;
		for (int k = 0; k < rows / 4; k++) {
			LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(from + k));
			PalettedContainer<net.minecraft.core.Holder<Biome>> to = section.getBiomes().recreate();
			for (int x = 0; x < 4; x++) {
				for (int y = 0; y < 4; y++) {
					for (int z = 0; z < 4; z++) {
						int i = x << 2 | z, n = found[(k * 4 + y) << 4 | i];
						if (n < 0) { // between two biomes the one before it counts
							System.arraycopy(at[i], 0, s.at, 0, DIMS);
							s.at[4] = depth[(k * 4 + y) << 4 | i];
							n = c.find(s);
						}
						s.best = n;
						to.getAndSetUnchecked(x, y, z, (net.minecraft.core.Holder<Biome>) c.value[n]);
					}
				}
			}
			section.biomes = to;
		}
	}
}
