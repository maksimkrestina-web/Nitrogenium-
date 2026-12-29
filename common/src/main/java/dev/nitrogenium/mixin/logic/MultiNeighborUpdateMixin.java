package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Circuit;
import dev.nitrogenium.logic.Current;
import dev.nitrogenium.logic.Near;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.redstone.NeighborUpdater;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tells the six neighbours of a block that it changed; those that never listen are passed by. */
@Mixin(targets = "net.minecraft.world.level.redstone.CollectingNeighborUpdater$MultiNeighborUpdate")
public abstract class MultiNeighborUpdateMixin {
	@Shadow
	@Final
	private BlockPos sourcePos;
	@Shadow
	@Final
	private Block sourceBlock;
	@Shadow
	@Final
	private Direction skipDirection;
	@Shadow
	private int idx;

	@Inject(method = "runNext", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$next(Level level, CallbackInfoReturnable<Boolean> cir) {
		if (!(level instanceof ServerLevel s) || !s.getServer().isSameThread() || level.enabledFeatures().contains(FeatureFlags.REDSTONE_EXPERIMENTS)) return;
		Current near = ((Near) level).nitrogenium$current();
		Direction[] order = NeighborUpdater.UPDATE_ORDER;
		boolean told = false;
		while (!told && idx < order.length) {
			Direction d = order[idx++];
			int x = sourcePos.getX() + d.getStepX(), y = sourcePos.getY() + d.getStepY(), z = sourcePos.getZ() + d.getStepZ();
			int fact = near.fact(x, y, z);
			if (fact < 0 || (fact & Circuit.HEARS_BIT) != 0) {
				NeighborUpdater.executeUpdate(level, near.at(x, y, z), new BlockPos(x, y, z), sourceBlock, null, false);
				told = true;
			}
			if (idx < order.length && order[idx] == skipDirection) idx++;
		}
		cir.setReturnValue(idx < order.length);
	}
}
