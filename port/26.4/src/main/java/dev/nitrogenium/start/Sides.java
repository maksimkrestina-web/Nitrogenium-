package dev.nitrogenium.start;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.nitrogenium.memory.Pool;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Which sides of a block carry a torch, a rail or a door. The game holds the six sides of each of its thirty thousand
 * states against three patterns, a good part of the time it takes to start. The answer hangs on nothing but the shape
 * the state offers, and there are only a few hundred of those.
 */
public final class Sides {
	private static final Direction[] ALL = Direction.values();
	private static final SupportType[] TYPES = SupportType.values();

	private record Last(BlockState state, boolean[] sides) {
	}

	private static volatile Last last;

	private Sides() {
	}

	public static boolean carries(SupportType type, BlockState state, BlockGetter level, BlockPos pos, Direction side, Operation<Boolean> ask) {
		Last l = last;
		if (l == null || l.state != state) last = l = new Last(state, find(state, level, pos, ask));
		return l.sides[side.ordinal() * TYPES.length + type.ordinal()];
	}

	private static boolean[] find(BlockState state, BlockGetter level, BlockPos pos, Operation<Boolean> ask) {
		VoxelShape shape = Pool.same(state.getBlockSupportShape(level, pos));
		Judged j = (Judged) shape;
		boolean[] sides = j.nitrogenium$sides();
		if (sides != null) return sides;
		sides = new boolean[ALL.length * TYPES.length];
		for (Direction d : ALL) for (SupportType t : TYPES) sides[d.ordinal() * TYPES.length + t.ordinal()] = ask.call(t, state, level, pos, d);
		j.nitrogenium$sides(sides);
		return sides;
	}
}
