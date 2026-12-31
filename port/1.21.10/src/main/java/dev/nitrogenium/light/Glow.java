package dev.nitrogenium.light;

import java.util.Arrays;
import java.util.concurrent.ArrayBlockingQueue;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.HashMapPalette;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LinearPalette;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import net.minecraft.world.level.lighting.LightEngine;

/**
 * Light walks from block to block. The game keeps two long queues of places and looks up the sections of each place and
 * of its six neighbours in hash maps, several times over. Here a section is found once per walk and knows the sections
 * next to it, a place is one number, and how much a block dims is remembered for as long as the walk lasts. The order of
 * the steps is that of the game, so every block gets the same light.
 */
public final class Glow {
	/** For tests: the game's own way. */
	public static boolean off;

	/** What the walk needs from a light engine. */
	public interface Walker {
		boolean nitrogenium$blocks(BlockState from, long a, BlockState to, long b, Direction d);

		int nitrogenium$dims(BlockState s, long at);

		LightChunk nitrogenium$chunk(int x, int z);

		/** Whether a block dims light the same wherever it is. */
		boolean nitrogenium$same(BlockState s);
	}

	/** Bits of a step, as in the game: the light it carries, where it may go, and two marks. */
	private static final int ALL = 1008, FLAT = 1024, SOURCE = 2048;
	private static final int DIMS = 31, OPEN = 32;
	private static final Direction[] WAYS = Direction.values();
	private static final ArrayBlockingQueue<Glow> IDLE = new ArrayBlockingQueue<>(3);

	private LightEngine<?, ?> engine;
	private Walker walker;
	private LayerLightSectionStorage<?> storage;
	private boolean sky;
	private int lowest;

	private Part[] parts = new Part[64];
	private int used;
	private long[] keys = new long[256];
	private Part[] table = new Part[256];
	private final Queue more = new Queue(), less = new Queue();

	private Glow() {
	}

	/** Steps in the order they were put in. */
	private static final class Queue {
		private long[] a = new long[4096];
		private int head, tail;

		void add(long v) {
			a[tail] = v;
			tail = tail + 1 & a.length - 1;
			if (tail == head) {
				long[] b = new long[a.length * 2];
				System.arraycopy(a, head, b, 0, a.length - head);
				System.arraycopy(a, 0, b, a.length - head, head);
				head = 0;
				tail = a.length;
				a = b;
			}
		}

		long next() {
			long v = a[head];
			head = head + 1 & a.length - 1;
			return v;
		}

		void clear() {
			head = tail = 0;
			if (a.length > 1 << 17) a = new long[4096];
		}
	}

	/** A section of the world during one walk. */
	private static final class Part {
		private int id, x, y, z;
		private long key;
		private DataLayer layer;
		private byte[] light;
		private int all;
		private boolean mine;
		private int told;
		private int hollow;
		private final Part[] near = new Part[6];
		/** 0: not asked yet, 1: nothing but air, 2: blocks, 3: ask the chunk, 4: no chunk */
		private int kind;
		private LightChunk chunk;
		private LevelChunkSection blocks;
		private byte[] looks;
		/** how many blocks have been looked at one by one; -1: none, and what is in the list is old */
		private int looked;

		int get(int i) {
			byte[] l = light;
			return l == null ? all : l[i >> 1] >> ((i & 1) << 2) & 15;
		}

		long at(int i) {
			return BlockPos.asLong((x << 4) + (i & 15), (y << 4) + (i >> 8), (z << 4) + (i >> 4 & 15));
		}
	}

	/**
	 * Does the two walks of a light engine, first the one that takes light away.
	 *
	 * @return how many steps there were
	 */
	public static int walk(LightEngine<?, ?> engine, boolean sky, LongArrayFIFOQueue less, LongArrayFIFOQueue more) {
		if (less.isEmpty() && more.isEmpty()) return 0;
		Glow g = IDLE.poll();
		if (g == null) g = new Glow();
		g.engine = engine;
		g.walker = (Walker) engine;
		g.storage = engine.storage;
		g.sky = sky;
		int n = 0;
		try {
			while (!more.isEmpty()) g.take(more, g.more);
			while (!less.isEmpty()) g.take(less, g.less);
			n += g.darken();
			n += g.brighten();
			return n;
		} finally {
			g.clear();
			IDLE.offer(g);
		}
	}

	private void take(LongArrayFIFOQueue from, Queue to) {
		long at = from.dequeueLong(), step = from.dequeueLong();
		int x = BlockPos.getX(at), y = BlockPos.getY(at), z = BlockPos.getZ(at);
		to.add((long) part(x >> 4, y >> 4, z >> 4).id << 24 | (long) ((y & 15) << 8 | (z & 15) << 4 | x & 15) << 12 | step & 4095);
	}

	private void clear() {
		for (int i = 0; i < used; i++) {
			Part p = parts[i];
			p.layer = null;
			p.light = null;
			p.chunk = null;
			p.blocks = null;
			Arrays.fill(p.near, null);
			// a few hundred of them are kept with their memory
			if (i >= 160) p.looks = null;
		}
		if (used > 2048) {
			parts = Arrays.copyOf(parts, 2048);
			keys = new long[256];
			table = new Part[256];
		} else {
			Arrays.fill(table, null);
		}
		used = 0;
		more.clear();
		less.clear();
		engine = null;
		walker = null;
		storage = null;
	}

	private static int spot(long key, int mask) {
		long h = key * 0x9E3779B97F4A7C15L;
		return (int) (h ^ h >>> 32) & mask;
	}

	private Part part(int x, int y, int z) {
		long key = SectionPos.asLong(x, y, z);
		int mask = table.length - 1, s = spot(key, mask);
		for (Part p; (p = table[s]) != null; s = s + 1 & mask) if (keys[s] == key) return p;
		if (used == parts.length) parts = Arrays.copyOf(parts, used * 2);
		Part p = parts[used];
		if (p == null) p = parts[used] = new Part();
		p.id = used++;
		p.key = key;
		p.x = x;
		p.y = y;
		p.z = z;
		p.mine = false;
		p.told = 0;
		p.hollow = -1;
		p.kind = 0;
		p.looked = -1;
		p.layer = storage.getDataLayer(key, true);
		p.light = p.layer == null ? null : p.layer.data;
		p.all = p.layer == null || p.light != null ? 0 : p.layer.get(0, 0, 0);
		table[s] = p;
		keys[s] = key;
		if (used * 2 > table.length) {
			Part[] old = table;
			long[] was = keys;
			table = new Part[old.length * 2];
			keys = new long[old.length * 2];
			mask = table.length - 1;
			for (int i = 0; i < old.length; i++) {
				if (old[i] == null) continue;
				int q = spot(was[i], mask);
				while (table[q] != null) q = q + 1 & mask;
				table[q] = old[i];
				keys[q] = was[i];
			}
		}
		return p;
	}

	private Part beside(Part p, int way) {
		Part q = p.near[way];
		if (q != null) return q;
		Direction d = WAYS[way];
		q = part(p.x + d.getStepX(), p.y + d.getStepY(), p.z + d.getStepZ());
		p.near[way] = q;
		q.near[way ^ 1] = p;
		return q;
	}

	private void set(Part p, int i, int v) {
		if (!p.mine) {
			p.mine = true;
			if (storage.changedSections.add(p.key)) p.layer = storage.updatingSectionData.copyDataLayer(p.key);
			p.light = p.layer.getData();
		}
		int b = i >> 1, s = (i & 1) << 2;
		p.light[b] = (byte) (p.light[b] & ~(15 << s) | v << s);
		int x = i & 15, y = i >> 8, z = i >> 4 & 15;
		int edge = (x == 0 ? 0 : x == 15 ? 2 : 1) * 9 + (y == 0 ? 0 : y == 15 ? 2 : 1) * 3 + (z == 0 ? 0 : z == 15 ? 2 : 1);
		if ((p.told & 1 << edge) == 0) {
			p.told |= 1 << edge;
			SectionPos.aroundAndAtBlockPos(p.at(i), storage.sectionsAffectedByLightUpdates::add);
		}
	}

	private void find(Part p) {
		LightChunk c = walker.nitrogenium$chunk(p.x, p.z);
		p.chunk = c;
		if (c == null) {
			p.kind = 4;
		} else if (c.getClass() == ProtoChunk.class || c.getClass() == ImposterProtoChunk.class || c.getClass() == LevelChunk.class && !((LevelChunk) c).getLevel().isDebug()) {
			ChunkAccess a = (ChunkAccess) c;
			int i = a.getSectionIndexFromSectionY(p.y);
			LevelChunkSection[] all = a.getSections();
			p.blocks = i >= 0 && i < all.length ? all[i] : null;
			p.kind = p.blocks == null ? 1 : 2;
		} else {
			p.kind = 3;
		}
	}

	private BlockState state(Part p, int i) {
		if (p.kind == 0) find(p);
		return switch (p.kind) {
			case 1 -> Blocks.AIR.defaultBlockState();
			case 2 -> p.blocks.hasOnlyAir() ? Blocks.AIR.defaultBlockState() : p.blocks.getBlockState(i & 15, i >> 8, i >> 4 & 15);
			case 3 -> p.chunk.getBlockState(BlockPos.of(p.at(i)));
			default -> Blocks.BEDROCK.defaultBlockState();
		};
	}

	/** How much light a block takes away, and whether its shape does not matter. */
	private int look(Part p, int i) {
		if (p.looked < 0) {
			p.looked = 0;
			if (p.looks == null) p.looks = new byte[4096];
			else Arrays.fill(p.looks, (byte) 0);
		}
		int k = p.looks[i];
		if (k != 0) return k;
		BlockState s = state(p, i);
		if (++p.looked == 48 && p.kind == 2) all(p);
		return p.looks[i] = (byte) dims(s, p.at(i));
	}

	private int dims(BlockState s, long at) {
		return Math.min(16, walker.nitrogenium$dims(s, at)) | (LightEngine.isEmptyShape(s) ? OPEN : 0);
	}

	/** A section that many steps lead through is looked at as a whole. */
	private void all(Part p) {
		var d = p.blocks.getStates().data;
		Palette<BlockState> q = d.palette();
		if (p.blocks.hasOnlyAir() || !(q instanceof LinearPalette || q instanceof HashMapPalette) || !(d.storage() instanceof SimpleBitStorage b) || b.getBits() > 8) return;
		int bits = b.getBits(), each = 64 / bits, mask = (1 << bits) - 1, size = q.getSize(), i = 0;
		byte[] of = new byte[mask + 1], looks = p.looks;
		for (int k = 0; k < size; k++) {
			BlockState s = q.valueFor(k);
			if (walker.nitrogenium$same(s)) of[k] = (byte) dims(s, 0L);
		}
		for (long v : b.getRaw()) for (int e = Math.min(4096, i + each); i < e; v >>>= bits) looks[i++] = of[(int) v & mask];
	}

	/** Sections without light right below a block at the bottom edge of its section: light falls through them. */
	private int hollow(Part p, int i) {
		int x = i & 15, z = i >> 4;
		if (i >= 256 || x != 0 && x != 15 && z != 0 && z != 15) return 0;
		if (p.hollow >= 0) return p.hollow;
		int n = 0;
		while (p.y - n - 1 >= lowest && storage.getDataLayer(SectionPos.asLong(p.x, p.y - n - 1, p.z), true) == null) n++;
		return p.hollow = n;
	}

	/** Light that has gone sideways into another chunk goes on straight down below the sections without light. */
	private void fall(Part p, int i, int way, int v, boolean brighter, int hollow) {
		int x = i & 15, z = i >> 4 & 15;
		if (!(way == 2 ? z == 15 : way == 3 ? z == 0 : way == 4 ? x == 15 : way == 5 && x == 0)) return;
		for (int y = p.y - 1; y >= p.y - hollow; y--) {
			Part q = part(p.x, y, p.z);
			if (q.layer == null) continue;
			for (int k = 15; k >= 0; k--) {
				int j = k << 8 | i & 255;
				set(q, j, brighter ? v : 0);
				if (!brighter) less.add(step(q, j, v | ALL & ~(1 << (way ^ 1) + 4)));
				else if (v > 1) more.add(step(q, j, v | FLAT | ALL & ~(1 << (way ^ 1) + 4)));
			}
		}
	}

	private static long step(Part p, int i, int bits) {
		return (long) p.id << 24 | (long) i << 12 | bits;
	}

	/** Whether a step in this direction leaves the section. */
	private static boolean leaves(int i, int way) {
		return switch (way) {
			case 0 -> i < 0x100;
			case 1 -> i >= 0xF00;
			case 2 -> (i & 0xF0) == 0;
			case 3 -> (i & 0xF0) == 0xF0;
			case 4 -> (i & 15) == 0;
			default -> (i & 15) == 15;
		};
	}

	private static final int[] INSIDE = {-256, 256, -16, 16, -1, 1};
	private static final int[] ACROSS = {0xF00, -0xF00, 0xF0, -0xF0, 15, -15};

	private int brighten() {
		int n = 0;
		Queue more = this.more;
		boolean sky = this.sky;
		lowest = sky ? ((net.minecraft.world.level.lighting.SkyLightSectionStorage.SkyDataLayerStorageMap) (Object) storage.updatingSectionData).currentLowestY : 0;
		while (more.head != more.tail) {
			long e = more.next();
			n++;
			Part p = parts[(int) (e >>> 24)];
			int i = (int) (e >>> 12) & 4095, bits = (int) e & 4095, from = bits & 15;
			if (p.layer == null) continue;
			int now = p.get(i);
			if (now < from && (bits & SOURCE) != 0) {
				set(p, i, from);
				now = from;
			}
			if (now != from) continue;
			int hollow = sky ? hollow(p, i) : 0;
			for (int way = 0; way < 6; way++) {
				if ((bits & 16 << way) == 0) continue;
				Part q;
				int j;
				if (leaves(i, way)) {
					q = beside(p, way);
					if (q.layer == null) continue;
					j = i + ACROSS[way];
				} else {
					q = p;
					j = i + INSIDE[way];
				}
				int have = q.get(j);
				if (from - 1 <= have) continue;
				int look = look(q, j), v = from - (look & DIMS);
				if (v <= have) continue;
				boolean open = (look & OPEN) != 0;
				if (!open || (bits & FLAT) == 0 && (look(p, i) & OPEN) == 0) {
					BlockState a = (bits & FLAT) != 0 ? Blocks.AIR.defaultBlockState() : state(p, i);
					if (walker.nitrogenium$blocks(a, p.at(i), state(q, j), q.at(j), WAYS[way])) continue;
				}
				set(q, j, v);
				if (v > 1) more.add(step(q, j, v | ALL & ~(1 << (way ^ 1) + 4) | (open ? FLAT : 0)));
				if (hollow != 0) fall(q, j, way, v, true, hollow);
			}
		}
		return n;
	}

	private int darken() {
		int n = 0;
		Queue less = this.less;
		boolean sky = this.sky;
		lowest = sky ? ((net.minecraft.world.level.lighting.SkyLightSectionStorage.SkyDataLayerStorageMap) (Object) storage.updatingSectionData).currentLowestY : 0;
		while (less.head != less.tail) {
			long e = less.next();
			n++;
			Part p = parts[(int) (e >>> 24)];
			int i = (int) (e >>> 12) & 4095, bits = (int) e & 4095, from = bits & 15;
			int hollow = sky ? hollow(p, i) : 0;
			for (int way = 0; way < 6; way++) {
				if ((bits & 16 << way) == 0) continue;
				Part q;
				int j;
				if (leaves(i, way)) {
					q = beside(p, way);
					j = i + ACROSS[way];
				} else {
					q = p;
					j = i + INSIDE[way];
				}
				if (q.layer == null) continue;
				int have = q.get(j);
				if (have == 0) continue;
				int back = 1 << (way ^ 1) + 4;
				if (have > from - 1) {
					more.add(step(q, j, have | back));
				} else if (sky) {
					set(q, j, 0);
					less.add(step(q, j, have | ALL & ~back));
					if (hollow != 0) fall(q, j, way, have, false, hollow);
				} else {
					BlockState s = state(q, j);
					int own = s.getLightEmission();
					if (own > 0 && !storage.lightOnInSection(q.key)) own = 0;
					set(q, j, 0);
					if (own < have) less.add(step(q, j, have | ALL & ~back));
					if (own > 0) more.add(step(q, j, own | ALL | SOURCE | (LightEngine.isEmptyShape(s) ? FLAT : 0)));
				}
			}
		}
		return n;
	}
}
