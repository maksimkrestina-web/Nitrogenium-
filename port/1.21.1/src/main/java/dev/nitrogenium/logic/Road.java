package dev.nitrogenium.logic;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * What the blocks are to somebody walking, for one search of a way. The kind is worked out once per block state, and
 * sections without anything dangerous answer for all of their blocks at once; the game looks at 26 blocks around
 * every step to keep mobs away from fire, cacti and water.
 */
public final class Road {
	/** Implemented by the game's block states. */
	public interface Holder {
		/** The kind, or null when the game has to be asked every time. */
		PathType nitrogenium$road();
	}

	/** Implemented by the game's search for a way. */
	public interface Traveller {
		Road nitrogenium$road();
	}

	private final CollisionGetter level;
	private final int bottom;
	private final int floors;
	private int sx = Integer.MIN_VALUE;
	private int sy;
	private int sz;
	private LevelChunkSection section;
	/** 0 a section, 1 nothing but air, 2 the game has to be asked. */
	private int kind;

	public Road(CollisionGetter level) {
		this.level = level;
		this.bottom = level.getMinBuildHeight() >> 4;
		this.floors = level.getHeight() >> 4;
	}

	private void enter(int cx, int cy, int cz) {
		sx = cx;
		sy = cy;
		sz = cz;
		section = null;
		int f = cy - bottom;
		if (f < 0 || f >= floors) {
			kind = 1;
			return;
		}
		if (!(level.getChunkForCollisions(cx, cz) instanceof ChunkAccess c)) {
			kind = 2;
			return;
		}
		LevelChunkSection s = c.getSection(f);
		kind = s.hasOnlyAir() ? 1 : 0;
		section = s;
	}

	/** {@code WalkNodeEvaluator.getPathTypeFromState}; null when the game has to look. */
	public PathType at(int x, int y, int z) {
		if (x >> 4 != sx || y >> 4 != sy || z >> 4 != sz) enter(x >> 4, y >> 4, z >> 4);
		if (kind != 0) return kind == 1 ? PathType.OPEN : null;
		return ((Holder) (Object) section.getBlockState(x & 15, y & 15, z & 15)).nitrogenium$road();
	}

	/** Whether nothing around a place can be of any harm. */
	public boolean calm(int x, int y, int z) {
		int x0 = x - 1 >> 4, x1 = x + 1 >> 4, y0 = y - 1 >> 4, y1 = y + 1 >> 4, z0 = z - 1 >> 4, z1 = z + 1 >> 4;
		for (int cx = x0; cx <= x1; cx++) for (int cz = z0; cz <= z1; cz++) for (int cy = y0; cy <= y1; cy++) {
			if (cx != sx || cy != sy || cz != sz) enter(cx, cy, cz);
			if (kind == 2 || kind == 0 && (((Marks.Of) section).nitrogenium$marks() & Marks.HAZARD) != 0) return false;
		}
		return true;
	}

	/** Asks the game once about a state; blocks that other mods gave a kind of their own are asked every time. */
	public static PathType make(BlockState state) {
		try {
			if (Signs.of(state.getBlock())) return null;
			boolean[] elsewhere = {false};
			PathType t = WalkNodeEvaluator.getPathTypeFromState(new BlockGetter() {
				@Override
				public BlockEntity getBlockEntity(BlockPos pos) {
					elsewhere[0] = true;
					return null;
				}

				@Override
				public BlockState getBlockState(BlockPos pos) {
					if (!pos.equals(BlockPos.ZERO)) elsewhere[0] = true;
					return state;
				}

				@Override
				public FluidState getFluidState(BlockPos pos) {
					if (!pos.equals(BlockPos.ZERO)) elsewhere[0] = true;
					return state.getFluidState();
				}

				@Override
				public int getHeight() {
					elsewhere[0] = true;
					return 256;
				}

				@Override
				public int getMinBuildHeight() {
					elsewhere[0] = true;
					return 0;
				}
			}, BlockPos.ZERO);
			return elsewhere[0] ? null : t;
		} catch (Throwable t) {
			return null;
		}
	}

	static boolean harmful(PathType t) {
		return t == null || t == PathType.DAMAGE_OTHER || t == PathType.DAMAGE_FIRE || t == PathType.LAVA || t == PathType.WATER || t == PathType.DAMAGE_CAUTIOUS;
	}

	/** Fabric API lets mods give a block a kind of their own; its registry has had several names. */
	private static final class Signs {
		private static final Method ASK = find();

		private static Method find() {
			for (String name : new String[]{"LandPathNodeTypesRegistry", "LandPathTypeRegistry", "LandPathTypesRegistry"}) {
				try {
					for (Method m : Class.forName("net.fabricmc.fabric.api.registry." + name).getMethods()) {
						if (Modifier.isStatic(m.getModifiers()) && m.getReturnType() != void.class && m.getParameterCount() == 1 && m.getParameterTypes()[0] == Block.class) return m;
					}
				} catch (Throwable t) {
					// not this one
				}
			}
			return null;
		}

		static boolean of(Block block) throws ReflectiveOperationException {
			return ASK != null && ASK.invoke(null, block) != null;
		}
	}

	/** For tests: the method that knows about other mods' blocks. */
	public static String signs() {
		return String.valueOf(Signs.ASK);
	}
}
