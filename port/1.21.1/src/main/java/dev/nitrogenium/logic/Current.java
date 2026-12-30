package dev.nitrogenium.logic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Reads the power around a place. The order in which dust updates its neighbours is the game's, machines depend on it;
 * only the questions asked at every step (what gives power here, and through what) are answered from tables instead of
 * through some thirty lookups of blocks and as many calls. Where redstone is busy, every section keeps one byte per
 * block for it, see {@link Circuit#fact}. One per world.
 */
public final class Current {
	private static final Direction[] SIDES = Direction.values();
	private static final int REMEMBERED = 4096;

	private final Level level;
	private final int bottom;
	private final int floors;
	private final boolean debug;
	/** The section that was read last. */
	private LevelChunk chunk;
	private LevelChunkSection section;
	private byte[] board;
	private int sx = Integer.MIN_VALUE;
	private int sy;
	private int sz;

	/** Dust that kept its shape when it was told to look at a side, and the {@link Circuit#structure} of that moment. */
	private final long[] shapeAt = new long[REMEMBERED];
	private final int[] shapeThen = new int[REMEMBERED];
	private final short[] shapeKept = new short[REMEMBERED];

	public Current(Level level) {
		this.level = level;
		this.bottom = level.getMinBuildHeight() >> 4;
		this.floors = level.getHeight() >> 4;
		this.debug = level.isDebug();
	}

	/** To be called before a row of questions: chunks may have come and gone since the last one. */
	public Current open() {
		sx = Integer.MIN_VALUE;
		return this;
	}

	private void enter(int cx, int cy, int cz) {
		int f = cy - bottom;
		LevelChunk c = chunk;
		if (c == null || cx != sx || cz != sz) c = f < 0 || f >= floors ? null : level.getChunk(cx, cz);
		chunk = c;
		section = c == null || f < 0 || f >= floors || debug ? null : c.getSection(f);
		board = section == null ? null : ((Circuit.Board) section).nitrogenium$board();
		sx = cx;
		sy = cy;
		sz = cz;
	}

	public BlockState at(int x, int y, int z) {
		if (x >> 4 != sx || y >> 4 != sy || z >> 4 != sz) enter(x >> 4, y >> 4, z >> 4);
		LevelChunkSection s = section;
		return s == null ? level.getBlockState(new BlockPos(x, y, z)) : s.getBlockState(x & 15, y & 15, z & 15);
	}

	public int fact(int x, int y, int z) {
		if (x >> 4 != sx || y >> 4 != sy || z >> 4 != sz) enter(x >> 4, y >> 4, z >> 4);
		byte[] b = board;
		return b != null ? b[(y & 15) << 8 | (z & 15) << 4 | x & 15] : Circuit.of(at(x, y, z)).fact;
	}

	private boolean conducts(int f, int x, int y, int z) {
		return (f & 0x80 | f & Circuit.CONDUCTS) == Circuit.CONDUCTS || f >= 0 && (f & Circuit.ASKS) != 0 && at(x, y, z).isRedstoneConductor(level, new BlockPos(x, y, z));
	}

	/** {@code SignalGetter.getDirectSignalTo}. */
	private int strongTo(int x, int y, int z, boolean dust) {
		int best = 0;
		for (Direction d : SIDES) {
			int nx = x + d.getStepX(), ny = y + d.getStepY(), nz = z + d.getStepZ();
			int f = fact(nx, ny, nz);
			if (f < 0 ? !dust : (f & Circuit.SOURCE) == 0) continue;
			BlockState s = at(nx, ny, nz);
			int v = Circuit.of(s).strong(s, level, nx, ny, nz, d);
			if (v >= 15) return v;
			if (v > best) best = v;
		}
		return best;
	}

	/** {@code SignalGetter.getBestNeighborSignal}. */
	public int best(BlockPos p) {
		int x = p.getX(), y = p.getY(), z = p.getZ(), best = 0;
		for (Direction d : SIDES) {
			int nx = x + d.getStepX(), ny = y + d.getStepY(), nz = z + d.getStepZ();
			int v = signal(fact(nx, ny, nz), nx, ny, nz, d, true);
			if (v >= 15) return 15;
			if (v > best) best = v;
		}
		return best;
	}

	/** {@code SignalGetter.hasNeighborSignal}. */
	public boolean any(BlockPos p) {
		int x = p.getX(), y = p.getY(), z = p.getZ();
		for (Direction d : SIDES) {
			int nx = x + d.getStepX(), ny = y + d.getStepY(), nz = z + d.getStepZ();
			if (signal(fact(nx, ny, nz), nx, ny, nz, d, true) > 0) return true;
		}
		return false;
	}

	/** {@code SignalGetter.getSignal}; dust is silent when dust itself asks. */
	private int signal(int f, int x, int y, int z, Direction d, boolean dust) {
		int v = 0;
		if (f < 0) {
			if (!dust) return 0;
			BlockState s = at(x, y, z);
			return s.getSignal(level, new BlockPos(x, y, z), d);
		}
		if ((f & Circuit.SOURCE) != 0) {
			BlockState s = at(x, y, z);
			v = Circuit.of(s).weak(s, level, x, y, z, d);
		}
		return conducts(f, x, y, z) ? Math.max(v, strongTo(x, y, z, dust)) : v;
	}

	/** {@code DefaultRedstoneWireEvaluator.calculateTargetStrength}. */
	public int strength(BlockPos p) {
		int x = p.getX(), y = p.getY(), z = p.getZ();
		int best = signal(fact(x, y - 1, z), x, y - 1, z, Direction.DOWN, false);
		if (best >= 15) return 15;
		int above = fact(x, y + 1, z);
		best = Math.max(best, signal(above, x, y + 1, z, Direction.UP, false));
		if (best >= 15) return 15;
		int dust = 0;
		boolean roof = conducts(above, x, y + 1, z);
		for (int i = 2; i < 6; i++) {
			Direction d = SIDES[i];
			int nx = x + d.getStepX(), nz = z + d.getStepZ();
			int f = fact(nx, y, nz);
			if (f < 0) {
				dust = Math.max(dust, f & 15);
				int g = fact(nx, y - 1, nz);
				if (g < 0) dust = Math.max(dust, g & 15);
				continue;
			}
			best = Math.max(best, signal(f, nx, y, nz, d, false));
			if (best >= 15) return 15;
			if (conducts(f, nx, y, nz)) {
				if (roof) continue;
				int g = fact(nx, y + 1, nz);
				if (g < 0) dust = Math.max(dust, g & 15);
			} else {
				int g = fact(nx, y - 1, nz);
				if (g < 0) dust = Math.max(dust, g & 15);
			}
		}
		return Math.max(best, dust - 1);
	}

	/**
	 * Whether the block at a place stays as it is when it looks at one of its sides: it never looks, or it is dust that
	 * looked before and nothing but the brightness of dust has changed since.
	 */
	public boolean settled(BlockPos p, Direction side) {
		int x = p.getX(), y = p.getY(), z = p.getZ();
		BlockState s = at(x, y, z);
		Circuit c = Circuit.of(s);
		if (!c.shapes) return true;
		if (c.links < 0) return false;
		long key = p.asLong();
		int i = slot(key);
		return shapeAt[i] == key && shapeThen[i] == Circuit.structure && shapeKept[i] >> 8 == c.links && (shapeKept[i] >> side.ordinal() & 1) != 0;
	}

	/** Dust has just looked at a side and nothing has changed by it. */
	public void settle(BlockPos p, Direction side) {
		BlockState s = at(p.getX(), p.getY(), p.getZ());
		if (!s.is(Blocks.REDSTONE_WIRE)) return;
		int links = Circuit.of(s).links;
		long key = p.asLong();
		int i = slot(key);
		if (shapeAt[i] != key || shapeThen[i] != Circuit.structure || shapeKept[i] >> 8 != links) {
			shapeAt[i] = key;
			shapeThen[i] = Circuit.structure;
			shapeKept[i] = (short) (links << 8);
		}
		shapeKept[i] |= (short) (1 << side.ordinal());
	}

	private static int slot(long key) {
		return (int) (key * 0x9E3779B97F4A7C15L >>> 52);
	}
}
