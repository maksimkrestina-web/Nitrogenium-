package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Seek;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MoveToBlockGoal;
import net.minecraft.world.entity.ai.goal.RemoveBlockGoal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zombies look for turtle eggs among 13 000 blocks; first ask the sections around whether they have any. */
@Mixin(MoveToBlockGoal.class)
public abstract class MoveToBlockGoalMixin {
	@Shadow
	@Final
	protected PathfinderMob mob;
	@Shadow
	@Final
	private int searchRange;
	@Shadow
	@Final
	private int verticalSearchRange;
	@Shadow
	protected int verticalSearchStart;

	@Inject(method = "findNearestBlock", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$any(CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this instanceof RemoveBlockGoal g && g.getClass().getName().startsWith("net.minecraft.")) {
			BlockPos p = mob.blockPosition();
			int up = Math.max(Math.abs(verticalSearchRange), Math.abs(verticalSearchStart)) + 2;
			if (!Seek.near(mob.level(), p, searchRange, up, g.blockToRemove)) cir.setReturnValue(false);
		}
	}
}
