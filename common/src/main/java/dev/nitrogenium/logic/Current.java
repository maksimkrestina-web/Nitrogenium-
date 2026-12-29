package dev.nitrogenium.logic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Reads the power around a place. The order in which dust updates its neighbours is the game's, machines depend on it;
 * only the questions asked at every step (what gives power here, and through what) are answered from tables instead of
 * through some thirty lookups of blocks and as many calls. One per world.
 */
public final class Current {
	private static final Direction[] SIDES = Direction.values();

	private final Level level;
	private final int bottom;
	private final int floors;
	private final boolean debug;
	/** The section that was read last. */
	private LevelChunk chunk;
	private LevelChunkSection section;
	private int sx = Integer.MIN_VALUE;
	private int sy;
	private int sz;

	public Current(Level level) {
		this.level = level;
		this.bottom = level.getMinY() >> 4;
		this.floors = level.getHeight() >> 4;
		this.debug = level.isDebug();
	}

	/** To be called before a row of questions: chunks may have come and gone since the last one. */
	public Current open() {
		sx = Integer.MIN_VALUE;
		return this;
	}

	public BlockState at(int x, int y, int z) {
		int cx = x >> 4, cy = y >> 4, cz = z >> 4;
		if (cx != sx || cy != sy || cz != sz) {
			int f = cy - bottom;
			if (f < 0 || f >= floors || debug) return level.getBlockState(new BlockPos(x, y, z));
			LevelChunk c = chunk;
			if (c == null || cx != sx || cz != sz) c = level.getChunk(cx, cz);
			chunk = c;
			section = c.getSection(f);
			sx = cx;
			sy = cy;
			sz = cz;
		}
		return section.getBlockState(x & 15, y & 15, z & 15);
	}

	/** {@code SignalGetter.getDirectSignalTo}. */
	private int strongTo(int x, int y, int z, boolean dust) {
		int best = 0;
		for (Direction d : SIDES) {
			int nx = x + d.getStepX(), ny = y + d.getStepY(), nz = z + d.getStepZ();
			BlockState s = at(nx, ny, nz);
			Circuit c = Circuit.of(s);
			if (!c.source && !(dust && c.wire)) continue;
			int v = c.strong(s, level, nx, ny, nz, d);
			if (v >= 15) return v;
			if (v > best) best = v;
		}
		return best;
	}

	/** {@code SignalGetter.getBestNeighborSignal}; without dust when dust itself asks. */
	public int best(BlockPos p, boolean dust) {
		int x = p.getX(), y = p.getY(), z = p.getZ(), best = 0;
		for (Direction d : SIDES) {
			int v = signal(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ(), d, dust);
			if (v >= 15) return 15;
			if (v > best) best = v;
		}
		return best;
	}

	/** {@code SignalGetter.hasNeighborSignal}. */
	public boolean any(BlockPos p) {
		int x = p.getX(), y = p.getY(), z = p.getZ();
		for (Direction d : SIDES) if (signal(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ(), d, true) > 0) return true;
		return false;
	}

	private int signal(int x, int y, int z, Direction d, boolean dust) {
		BlockState s = at(x, y, z);
		Circuit c = Circuit.of(s);
		int v = c.source || dust && c.wire ? c.weak(s, level, x, y, z, d) : 0;
		return c.conducts(s, level, x, y, z) ? Math.max(v, strongTo(x, y, z, dust)) : v;
	}

	/** {@code DefaultRedstoneWireEvaluator.calculateTargetStrength}. */
	public int strength(BlockPos p) {
		int best = best(p, false);
		if (best == 15) return 15;
		int x = p.getX(), y = p.getY(), z = p.getZ(), dust = 0;
		int roof = -1;
		for (int i = 2; i < 6; i++) {
			Direction d = SIDES[i];
			int nx = x + d.getStepX(), nz = z + d.getStepZ();
			BlockState s = at(nx, y, nz);
			dust = Math.max(dust, power(s));
			boolean wall = Circuit.of(s).conducts(s, level, nx, y, nz);
			if (wall) {
				if (roof < 0) {
					BlockState up = at(x, y + 1, z);
					roof = Circuit.of(up).conducts(up, level, x, y + 1, z) ? 1 : 0;
				}
				if (roof == 0) dust = Math.max(dust, power(at(nx, y + 1, nz)));
			} else {
				dust = Math.max(dust, power(at(nx, y - 1, nz)));
			}
		}
		return Math.max(best, dust - 1);
	}

	private static int power(BlockState s) {
		return s.is(Blocks.REDSTONE_WIRE) ? s.getValue(RedStoneWireBlock.POWER) : 0;
	}
}
