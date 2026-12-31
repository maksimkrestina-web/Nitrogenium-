package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Current;
import dev.nitrogenium.logic.Form;
import dev.nitrogenium.logic.Marks;
import dev.nitrogenium.logic.Near;
import dev.nitrogenium.logic.Runnel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.EnumMap;
import java.util.Map;

/**
 * Where water goes next. To find the nearest hole the game follows every path up to four blocks long, a hundred of
 * them, through a map of remembered blocks; here the places are visited once each, nearest first. The answer is the
 * same: the length of the shortest way.
 */
@Mixin(FlowingFluid.class)
public abstract class FlowingFluidMixin extends Fluid {
	@Unique
	private static final Direction[] nitrogenium$sides = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
	@Unique
	private static final Runnel nitrogenium$run = new Runnel();
	/** Flowing states by amount and whether they fall. */
	@Unique
	private FluidState[] nitrogenium$flowing;
	/** 0 not known yet, 1 one of the game's own liquids, 2 not. */
	@Unique
	private byte nitrogenium$own;

	@Shadow
	public abstract Fluid getFlowing();

	@Shadow
	public abstract FluidState getFlowing(int amount, boolean falling);

	@Shadow
	public abstract FluidState getSource(boolean falling);

	@Shadow
	protected abstract boolean canConvertToSource(Level level);

	@Shadow
	protected abstract int getDropOff(LevelReader level);

	@Shadow
	protected abstract int getSlopeFindDistance(LevelReader level);

	@Shadow
	protected abstract boolean canPassThroughWall(Direction side, BlockGetter level, BlockPos from, BlockState a, BlockPos to, BlockState b);

	@Shadow
	protected abstract boolean canHoldFluid(BlockGetter level, BlockPos pos, BlockState state, Fluid fluid);

	@Unique
	private boolean nitrogenium$own(Level any) {
		if (!(any instanceof ServerLevel level)) return false;
		if (nitrogenium$own == 0) nitrogenium$own = (byte) (getClass().getName().startsWith("net.minecraft.") ? 1 : 2);
		return nitrogenium$own == 1 && level.getServer().isSameThread();
	}

	@Unique
	private boolean nitrogenium$holds(BlockState s) {
		Runnel.Holder h = (Runnel.Holder) (Object) s;
		byte b = h.nitrogenium$holds();
		if (b == 0) h.nitrogenium$holds(b = (byte) (s.getBlock() instanceof LiquidBlockContainer || canHoldFluid(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, s, Fluids.EMPTY) ? 1 : 2));
		return b == 1;
	}

	/** {@code canPassThroughWall} from one block to the one beside it. */
	@Unique
	private boolean nitrogenium$pass(Direction side, ServerLevel level, int x, int y, int z, BlockState a, BlockState b) {
		Form f = ((Marks.Holder) (Object) b).nitrogenium$form();
		if (f == Form.FULL) return false;
		Form g = ((Marks.Holder) (Object) a).nitrogenium$form();
		if (g == Form.FULL) return false;
		if ((f == Form.NONE || f == Form.LIQUID) && (g == Form.NONE || g == Form.LIQUID)) return true;
		return canPassThroughWall(side, level, new BlockPos(x, y, z), a, new BlockPos(x + side.getStepX(), y + side.getStepY(), z + side.getStepZ()), b);
	}

	@Unique
	private boolean nitrogenium$source(FluidState s) {
		return s.getType().isSame(this) && s.isSource();
	}

	@Unique
	private FluidState nitrogenium$flowing(int amount, boolean falling) {
		FluidState[] t = nitrogenium$flowing;
		if (t == null) nitrogenium$flowing = t = new FluidState[18];
		int i = amount * 2 + (falling ? 1 : 0);
		if (i < 2 || i >= t.length) return getFlowing(amount, falling);
		FluidState s = t[i];
		return s != null ? s : (t[i] = getFlowing(amount, falling));
	}

	@Unique
	private FluidState nitrogenium$fresh(ServerLevel level, Current near, int x, int y, int z, BlockState state) {
		int most = 0, sources = 0;
		for (Direction side : nitrogenium$sides) {
			BlockState s = near.at(x + side.getStepX(), y, z + side.getStepZ());
			FluidState f = s.getFluidState();
			if (f.isEmpty() || !f.getType().isSame(this) || !nitrogenium$pass(side, level, x, y, z, state, s)) continue;
			if (f.isSource()) sources++;
			most = Math.max(most, f.getAmount());
		}
		if (sources >= 2 && canConvertToSource(level)) {
			BlockState s = near.at(x, y - 1, z);
			if (s.isSolid() || nitrogenium$source(s.getFluidState())) return getSource(false);
		}
		BlockState up = near.at(x, y + 1, z);
		FluidState f = up.getFluidState();
		if (!f.isEmpty() && f.getType().isSame(this) && nitrogenium$pass(Direction.UP, level, x, y, z, state, up)) return nitrogenium$flowing(8, true);
		int left = most - getDropOff(level);
		return left <= 0 ? Fluids.EMPTY.defaultFluidState() : nitrogenium$flowing(left, false);
	}

	@Inject(method = "getNewLiquid", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$new(Level any, BlockPos pos, BlockState state, CallbackInfoReturnable<FluidState> cir) {
		if (nitrogenium$own(any) && any instanceof ServerLevel level) cir.setReturnValue(nitrogenium$fresh(level, ((Near) level).nitrogenium$current(), pos.getX(), pos.getY(), pos.getZ(), state));
	}

	@Unique
	private BlockState nitrogenium$at(Current near, int x, int y, int z, int cell) {
		BlockState s = nitrogenium$run.states[cell];
		return s != null ? s : (nitrogenium$run.states[cell] = near.at(x + cell % 17 - 8, y, z + cell / 17 - 8));
	}

	/** {@code SpreadContext.isHole}. */
	@Unique
	private boolean nitrogenium$hole(ServerLevel level, Current near, int x, int y, int z, int cell) {
		byte b = nitrogenium$run.holes[cell];
		if (b != 0) return b == 1;
		BlockState s = nitrogenium$at(near, x, y, z, cell);
		int cx = x + cell % 17 - 8, cz = z + cell / 17 - 8;
		BlockState under = near.at(cx, y - 1, cz);
		boolean hole = nitrogenium$pass(Direction.DOWN, level, cx, y, cz, s, under)
				&& (under.getFluidState().getType().isSame(this) || nitrogenium$holds(under) && nitrogenium$takes(level, cx, y - 1, cz, under, getFlowing()));
		nitrogenium$run.holes[cell] = (byte) (hole ? 1 : 2);
		return hole;
	}

	@Unique
	private boolean nitrogenium$takes(ServerLevel level, int x, int y, int z, BlockState s, Fluid fluid) {
		return !(s.getBlock() instanceof LiquidBlockContainer) || canHoldFluid(level, new BlockPos(x, y, z), s, fluid);
	}

	/** {@code getSlopeDistance}: steps from a neighbour of the middle to the nearest hole, 1000 when there is none close by. */
	@Unique
	private int nitrogenium$slope(ServerLevel level, Current near, int x, int y, int z, int start, int limit) {
		Runnel run = nitrogenium$run;
		byte round = run.round();
		int[] queue = run.queue;
		int head = 0, tail = 0;
		queue[tail++] = start;
		run.seen[start] = round;
		for (int steps = 1; steps <= limit && head < tail; steps++) {
			for (int end = tail; head < end; head++) {
				int cell = queue[head];
				BlockState a = nitrogenium$at(near, x, y, z, cell);
				int cx = x + cell % 17 - 8, cz = z + cell / 17 - 8;
				for (int i = 0; i < 4; i++) {
					int next = cell + Runnel.STEP[i];
					if (run.seen[next] == round || cell == start && next == Runnel.MIDDLE) continue;
					BlockState b = nitrogenium$at(near, x, y, z, next);
					Direction side = nitrogenium$sides[i];
					if (nitrogenium$source(b.getFluidState()) || !nitrogenium$holds(b) || !nitrogenium$pass(side, level, cx, y, cz, a, b)
							|| !nitrogenium$takes(level, cx + side.getStepX(), y, cz + side.getStepZ(), b, getFlowing())) continue;
					if (nitrogenium$hole(level, near, x, y, z, next)) return steps;
					run.seen[next] = round;
					queue[tail++] = next;
				}
			}
		}
		return 1000;
	}

	@Inject(method = "getSpread", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$spread(Level any, BlockPos pos, BlockState state, CallbackInfoReturnable<Map<Direction, FluidState>> cir) {
		int limit = getSlopeFindDistance(any);
		if (!nitrogenium$own(any) || !(any instanceof ServerLevel level) || limit > 7) return;
		Current near = ((Near) level).nitrogenium$current();
		int x = pos.getX(), y = pos.getY(), z = pos.getZ(), best = 1000;
		Map<Direction, FluidState> out = new EnumMap<>(Direction.class);
		boolean begun = false;
		for (int i = 0; i < 4; i++) {
			Direction side = nitrogenium$sides[i];
			int nx = x + side.getStepX(), nz = z + side.getStepZ();
			BlockState s = near.at(nx, y, nz);
			FluidState f = s.getFluidState();
			if (nitrogenium$source(f) || !nitrogenium$holds(s) || !nitrogenium$pass(side, level, x, y, z, state, s)) continue;
			FluidState fresh = nitrogenium$fresh(level, near, nx, y, nz, s);
			if (!nitrogenium$takes(level, nx, y, nz, s, fresh.getType())) continue;
			if (!begun) {
				begun = true;
				nitrogenium$run.begin();
			}
			int start = Runnel.MIDDLE + Runnel.STEP[i];
			int steps = nitrogenium$hole(level, near, x, y, z, start) ? 0 : nitrogenium$slope(level, near, x, y, z, start, limit);
			if (steps < best) out.clear();
			if (steps <= best) {
				out.put(side, fresh);
				best = steps;
			}
		}
		cir.setReturnValue(out);
	}
}
