package dev.nitrogenium.gen;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

/**
 * Trees of new chunks. Once a tree stands the game tells every leaf how far the next log is and lets all blocks at its
 * edge look at each other, asking the world again for every side of every block. Here the blocks are read straight from
 * the chunks, and what a kind of block does when it is asked is known beforehand. Leaves end up with the distances the
 * game gives them, which hang on the order in which its hash sets hand out the blocks: that order is kept.
 */
public final class Grove {
	/** For tests: the game's own way. */
	public static boolean off;

	/** A state remembers what trees have to know about it; 0: not looked at yet. */
	public interface Known {
		short nitrogenium$plant();
	}

	private static final int KNOWN = 1;
	/** a leaf may grow here */
	private static final int ROOM = 2;
	/** a place villagers or bees may care about */
	private static final int HOME = 4;
	/** does nothing when the block next to it changes */
	private static final int STILL = 8;
	/** leaves as the game has them, dry */
	private static final int LEAF = 16;
	/** bits: how far the leaves count from this block to a log, {@link #NONE}: they do not */
	private static final int FAR = 5, NONE = 15;
	/** bits: the distance a leaf has written down */
	private static final int OWN = 9;

	private static final Direction[] ALL = Direction.values();
	private static final int LARGEST = 1 << 16;
	/** the order of the blocks in a hash set is only known while they are numbered like this */
	private static final boolean USUAL = usual();
	private static final Class<?>[] LOOKS = {BlockState.class, LevelReader.class, ScheduledTickAccess.class, BlockPos.class, Direction.class, BlockPos.class, BlockState.class, RandomSource.class};

	private static final ClassValue<Integer> SHAPE = new ClassValue<>() {
		@Override
		protected Integer computeValue(Class<?> block) {
			try {
				for (Class<?> c = block; c != null && c != Object.class; c = c.getSuperclass()) {
					boolean own = false, touched = false;
					for (Method m : c.getDeclaredMethods()) {
						boolean same = Arrays.equals(m.getParameterTypes(), LOOKS);
						if (same && m.getReturnType() == BlockState.class) {
							own = true;
							touched |= foreign(m);
						} else {
							touched |= m.getName().indexOf('$') >= 0 && foreign(m) && about(m);
						}
					}
					if (own) return touched ? 0 : c == BlockBehaviour.class ? STILL : c == LeavesBlock.class ? LEAF : 0;
				}
			} catch (Throwable t) {
				return 0;
			}
			return 0;
		}
	};

	private static final ThreadLocal<Grove> OWNED = ThreadLocal.withInitial(Grove::new);

	private WorldGenRegion level;
	private boolean busy;
	private int cx, cz, wide, deep, bottom, floors;
	private LevelChunkSection[][] columns = new LevelChunkSection[9][];
	private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(), beside = new BlockPos.MutableBlockPos();
	private int x0, y0, z0, sx, sy, sz;

	private byte[] full = new byte[4096], far = new byte[4096], put = new byte[4096];
	private int[] hash = new int[4096];
	private long[] told = new long[128];
	private final Line[] lines = new Line[7];
	/** leaves with their eight distances */
	private final BlockState[] kinds = new BlockState[32];
	private final BlockState[][] apart = new BlockState[32][];

	private Grove() {
		for (int i = 0; i < 7; i++) lines[i] = new Line();
	}

	private static boolean usual() {
		for (int i = 0; i < 40; i++) {
			int x = i * 7919 - 90001, y = i * 13 - 64, z = 70001 - i * 5003;
			if (new BlockPos(x, y, z).hashCode() != (y + z * 31) * 31 + x) return false;
		}
		return true;
	}

	/** Whether another mod has put this method into the class. */
	private static boolean foreign(Method m) {
		MixinMerged by = m.getAnnotation(MixinMerged.class);
		return by != null && !by.mixin().startsWith("dev.nitrogenium.");
	}

	/** Whether a method another mod has added could belong to the one that is asked for. */
	private static boolean about(Method m) {
		Class<?>[] p = m.getParameterTypes();
		return m.getReturnType() == BlockState.class || p.length > LOOKS.length && Arrays.equals(p, 0, LOOKS.length, LOOKS, 0, LOOKS.length);
	}

	public static short learn(BlockState s) {
		int m = KNOWN;
		boolean kept = s.hasProperty(BlockStateProperties.PERSISTENT) && s.getValue(BlockStateProperties.PERSISTENT);
		if (!kept && (s.isAir() || s.is(BlockTags.REPLACEABLE_BY_TREES))) m |= ROOM;
		if (PoiTypes.hasPoi(s)) m |= HOME;
		int own = s.hasProperty(LeavesBlock.DISTANCE) ? s.getValue(LeavesBlock.DISTANCE) : 0;
		int shape = SHAPE.get(s.getBlock().getClass());
		if (shape != LEAF || own > 0 && !s.getValue(LeavesBlock.WATERLOGGED)) m |= shape;
		return (short) (m | LeavesBlock.getOptionalDistanceAt(s).orElse(NONE) << FAR | own << OWN);
	}

	private static int of(BlockState s) {
		return ((Known) s).nitrogenium$plant();
	}

	/** Whether a leaf may grow in the place of this block. */
	public static boolean room(BlockState s) {
		return (of(s) & ROOM) != 0;
	}

	/** Whether nobody lives or works at this block. */
	public static boolean wild(BlockState s) {
		return (of(s) & HOME) == 0;
	}

	private static int far(int known) {
		return known >> FAR & 15;
	}

	/** Whether all blocks from here to there may be changed and are still being made; readies the chunks and one block more around. */
	private boolean open(LevelAccessor l, int xa, int za, int xb, int zb) {
		if (!(l instanceof WorldGenRegion r)) return false;
		int mx = r.getCenter().getMinBlockX() >> 4, mz = r.getCenter().getMinBlockZ() >> 4;
		int ca = xa >> 4, cb = xb >> 4, da = za >> 4, db = zb >> 4;
		if (ca < mx - 1 || cb > mx + 1 || da < mz - 1 || db > mz + 1 || r.getChunk(mx, mz).isUpgrading()) return false;
		cx = xa - 1 >> 4;
		cz = za - 1 >> 4;
		wide = (xb + 1 >> 4) - cx + 1;
		deep = (zb + 1 >> 4) - cz + 1;
		if (wide * deep > columns.length) columns = new LevelChunkSection[wide * deep][];
		for (int i = 0; i < wide; i++) {
			for (int j = 0; j < deep; j++) {
				LevelChunkSection[] s = null;
				if (i + cx >= mx - 1 && i + cx <= mx + 1 && j + cz >= mz - 1 && j + cz <= mz + 1) {
					ChunkAccess c = r.getChunk(i + cx, j + cz);
					if (c.getClass() == ProtoChunk.class) s = c.getSections();
				}
				if (s == null && i + cx >= ca && i + cx <= cb && j + cz >= da && j + cz <= db) return false;
				columns[i * deep + j] = s;
			}
		}
		level = r;
		bottom = r.getMinY() >> 4;
		floors = r.getHeight() >> 4;
		return true;
	}

	private void close() {
		Arrays.fill(columns, null);
		level = null;
		busy = false;
	}

	private BlockState read(int x, int y, int z) {
		LevelChunkSection[] c = columns[((x >> 4) - cx) * deep + (z >> 4) - cz];
		if (c == null) return level.getBlockState(new BlockPos(x, y, z));
		int s = (y >> 4) - bottom;
		if (s < 0 || s >= floors) return Blocks.VOID_AIR.defaultBlockState();
		LevelChunkSection q = c[s];
		return q.hasOnlyAir() ? Blocks.AIR.defaultBlockState() : q.getBlockState(x & 15, y & 15, z & 15);
	}

	private boolean size(int x0, int y0, int z0, int sx, int sy, int sz) {
		if ((long) sx * sy * sz > LARGEST) return false;
		this.x0 = x0;
		this.y0 = y0;
		this.z0 = z0;
		this.sx = sx;
		this.sy = sy;
		this.sz = sz;
		int n = sx * sy * sz;
		if (full.length < n) {
			full = new byte[n];
			far = new byte[n];
			put = new byte[n];
			hash = new int[n];
		}
		return true;
	}

	/**
	 * The leaves in the box learn how far the next log is.
	 *
	 * @return the blocks of the tree, or null if the game has to do it
	 */
	@Nullable
	public static DiscreteVoxelShape leaves(LevelAccessor level, BoundingBox box, Set<BlockPos> logs, Set<BlockPos> hung, Set<BlockPos> roots) {
		if (off || !USUAL) return null;
		Grove g = OWNED.get();
		if (g.busy || !g.open(level, box.minX(), box.minZ(), box.maxX(), box.maxZ())) return null;
		g.busy = true;
		try {
			return g.size(box.minX(), box.minY(), box.minZ(), box.getXSpan(), box.getYSpan(), box.getZSpan()) ? g.spread(logs, hung, roots) : null;
		} finally {
			g.close();
		}
	}

	private int cell(BlockPos p) {
		int x = p.getX() - x0, y = p.getY() - y0, z = p.getZ() - z0;
		return x < 0 || y < 0 || z < 0 || x >= sx || y >= sy || z >= sz ? -1 : (x * sy + y) * sz + z;
	}

	@Nullable
	private DiscreteVoxelShape spread(Set<BlockPos> logs, Set<BlockPos> hung, Set<BlockPos> roots) {
		int n = sx * sy * sz, sy = this.sy, sz = this.sz;
		byte[] full = this.full, far = this.far, put = this.put;
		Arrays.fill(full, 0, n, (byte) 0);
		Arrays.fill(far, 0, n, (byte) -1);
		Arrays.fill(put, 0, n, (byte) 0);
		for (Line l : lines) l.clear(n);
		for (BlockPos p : hung) fill(p);
		for (BlockPos p : roots) fill(p);
		for (BlockPos p : logs) {
			int c = cell(p);
			if (c < 0 || !add(0, c, p.getX(), p.getY(), p.getZ())) return null;
		}
		int k = 0;
		while (true) {
			while (k < 7 && lines[k].left > 0) {
				int c = lines[k].next();
				if (k != 0) far[c] = put[c] = (byte) k;
				full[c] = 1;
				int z = c % sz, y = c / sz % sy, x = c / sz / sy;
				for (int d = 0; d < 6; d++) {
					// down, up, north, south, west, east
					int e;
					if (d == 0) {
						if (y == 0) continue;
						e = c - sz;
					} else if (d == 1) {
						if (y == sy - 1) continue;
						e = c + sz;
					} else if (d == 2) {
						if (z == 0) continue;
						e = c - 1;
					} else if (d == 3) {
						if (z == sz - 1) continue;
						e = c + 1;
					} else if (d == 4) {
						if (x == 0) continue;
						e = c - sy * sz;
					} else {
						if (x == sx - 1) continue;
						e = c + sy * sz;
					}
					if (full[e] != 0) continue;
					int ex = x0 + x + (d == 4 ? -1 : d == 5 ? 1 : 0), ey = y0 + y + (d == 0 ? -1 : d == 1 ? 1 : 0), ez = z0 + z + (d == 2 ? -1 : d == 3 ? 1 : 0);
					int f = far[e];
					if (f < 0) far[e] = (byte) (f = far(of(read(ex, ey, ez))));
					if (f == NONE) continue;
					int o = Math.min(f, k + 1);
					if (o < 7) {
						if (!add(o, e, ex, ey, ez)) return null;
						k = Math.min(k, o);
					}
				}
			}
			if (k >= 7) break;
			k++;
		}
		DiscreteVoxelShape shape = new BitSetDiscreteVoxelShape(sx, sy, sz);
		for (int x = 0, c = 0; x < sx; x++) for (int y = 0; y < sy; y++) for (int z = 0; z < sz; z++, c++) {
			if (full[c] == 0) continue;
			shape.fill(x, y, z);
			if (put[c] == 0) continue;
			BlockState here = read(x0 + x, y0 + y, z0 + z), now = at(here, put[c]);
			if (now != here) level.setBlock(at.set(x0 + x, y0 + y, z0 + z), now, 19);
		}
		return shape;
	}

	private void fill(BlockPos p) {
		int c = cell(p);
		if (c >= 0) full[c] = 1;
	}

	private BlockState at(BlockState s, int distance) {
		int i = System.identityHashCode(s) & 31;
		if (kinds[i] != s) {
			kinds[i] = s;
			apart[i] = new BlockState[8];
		}
		BlockState r = apart[i][distance];
		return r != null ? r : (apart[i][distance] = s.setValue(LeavesBlock.DISTANCE, distance));
	}

	private boolean add(int k, int c, int x, int y, int z) {
		int h = (y + z * 31) * 31 + x;
		hash[c] = h ^ h >>> 16;
		return lines[k].add(c, hash);
	}

	/** Blocks in the order in which a hash set that is emptied from the front hands them out. */
	private static final class Line {
		int left;
		private int size, limit, first;
		private int[] head = new int[256], tail = new int[256], count = new int[256];
		private int[] after = new int[0];
		private long[] in = new long[0];

		void clear(int cells) {
			left = size = first = 0;
			if (after.length < cells) {
				after = new int[cells];
				in = new long[(cells >> 6) + 1];
			} else {
				Arrays.fill(in, 0, (cells >> 6) + 1, 0L);
			}
		}

		/** @return false: the set would grow trees of its own, and nobody knows their order */
		boolean add(int c, int[] hash) {
			if ((in[c >> 6] & 1L << c) != 0) return true;
			in[c >> 6] |= 1L << c;
			if (size == 0) {
				size = 16;
				limit = 12;
				Arrays.fill(head, 0, 16, -1);
				Arrays.fill(count, 0, 16, 0);
			}
			int b = hash[c] & size - 1, n = count[b];
			hang(b, c);
			if (b < first) first = b;
			if (n >= 8) {
				if (size >= 64) return false;
				grow(hash);
			}
			if (++left > limit) grow(hash);
			return true;
		}

		private void hang(int b, int c) {
			if (head[b] < 0) head[b] = c;
			else after[tail[b]] = c;
			tail[b] = c;
			after[c] = -1;
			count[b]++;
		}

		private void grow(int[] hash) {
			int[] old = head;
			int n = size;
			size = n * 2;
			limit *= 2;
			head = new int[Math.max(size, old.length)];
			if (tail.length < size) {
				tail = new int[size];
				count = new int[size];
			}
			Arrays.fill(head, 0, size, -1);
			Arrays.fill(count, 0, size, 0);
			first = 0;
			for (int b = 0; b < n; b++) {
				for (int c = old[b], next; c >= 0; c = next) {
					next = after[c];
					hang(hash[c] & size - 1, c);
				}
			}
		}

		int next() {
			while (head[first] < 0) first++;
			int c = head[first];
			head[first] = after[c];
			count[first]--;
			left--;
			in[c >> 6] &= ~(1L << c);
			return c;
		}
	}

	/**
	 * All blocks at the edge of a shape and those next to them look at each other.
	 *
	 * @return false if the game has to do it
	 */
	public static boolean edges(LevelAccessor level, int flags, DiscreteVoxelShape shape, int x0, int y0, int z0) {
		if (off) return false;
		int sx = shape.getXSize(), sy = shape.getYSize(), sz = shape.getZSize();
		if (sx <= 0 || sy <= 0 || sz <= 0) return false;
		Grove g = OWNED.get();
		if (g.busy || !g.open(level, x0, z0, x0 + sx - 1, z0 + sz - 1)) return false;
		g.busy = true;
		try {
			if (!g.size(x0, y0, z0, sx, sy, sz)) return false;
			g.look(shape, flags & -2);
			return true;
		} finally {
			g.close();
		}
	}

	private void look(DiscreteVoxelShape shape, int flags) {
		int sx = this.sx, sy = this.sy, sz = this.sz, plane = sy * sz;
		byte[] full = this.full;
		for (int x = 0, c = 0; x < sx; x++) for (int y = 0; y < sy; y++) for (int z = 0; z < sz; z++) full[c++] = shape.isFull(x, y, z) ? (byte) 1 : 0;
		int words = ((sx + 2) * (sy + 2) * (sz + 2) >> 6) + 1;
		if (told.length < words) told = new long[words];
		else Arrays.fill(told, 0, words, 0L);
		for (int x = 0; x < sx; x++) for (int y = 0; y < sy; y++) {
			int was = 0;
			for (int z = 0, c = (x * sy + y) * sz; z <= sz; z++, c++) {
				int is = z == sz ? 0 : full[c];
				if (is > was) face(Direction.NORTH, x, y, z, flags);
				else if (is < was) face(Direction.SOUTH, x, y, z - 1, flags);
				was = is;
			}
		}
		for (int z = 0; z < sz; z++) for (int x = 0; x < sx; x++) {
			int was = 0;
			for (int y = 0, c = x * plane + z; y <= sy; y++, c += sz) {
				int is = y == sy ? 0 : full[c];
				if (is > was) face(Direction.DOWN, x, y, z, flags);
				else if (is < was) face(Direction.UP, x, y - 1, z, flags);
				was = is;
			}
		}
		for (int y = 0; y < sy; y++) for (int z = 0; z < sz; z++) {
			int was = 0;
			for (int x = 0, c = y * sz + z; x <= sx; x++, c += plane) {
				int is = x == sx ? 0 : full[c];
				if (is > was) face(Direction.WEST, x, y, z, flags);
				else if (is < was) face(Direction.EAST, x - 1, y, z, flags);
				was = is;
			}
		}
	}

	private void face(Direction d, int x, int y, int z, int flags) {
		int ax = x0 + x, ay = y0 + y, az = z0 + z, bx = ax + d.getStepX(), by = ay + d.getStepY(), bz = az + d.getStepZ();
		BlockState a = read(ax, ay, az), b = read(bx, by, bz);
		int ka = of(a), kb = of(b);
		if ((ka & STILL) == 0) {
			if ((ka & LEAF) != 0) {
				leaf(a, ka, far(kb), ax, ay, az);
			} else {
				at.set(ax, ay, az);
				beside.set(bx, by, bz);
				BlockState now = a.updateShape(level, level, at, d, beside, b, level.getRandom());
				if (now != a) {
					level.setBlock(at, now, flags);
					ka = of(a = now);
				}
			}
		}
		if ((kb & STILL) == 0) {
			if ((kb & LEAF) != 0) {
				leaf(b, kb, far(ka), bx, by, bz);
			} else {
				at.set(bx, by, bz);
				beside.set(ax, ay, az);
				BlockState now = b.updateShape(level, level, at, d.getOpposite(), beside, a, level.getRandom());
				if (now != b) level.setBlock(at, now, flags);
			}
		}
	}

	/** A leaf next to something that is so far from a log wants to be looked after, once. */
	private void leaf(BlockState s, int known, int beside, int x, int y, int z) {
		int i = (beside == NONE ? 7 : beside) + 1;
		if (i == 1 && known >> OWN == 1) return;
		int c = ((x - x0 + 1) * (sy + 2) + y - y0 + 1) * (sz + 2) + z - z0 + 1;
		if ((told[c >> 6] & 1L << c) != 0) return;
		told[c >> 6] |= 1L << c;
		level.scheduleTick(at.set(x, y, z), s.getBlock(), 1);
	}
}
