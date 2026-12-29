package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Road;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nothing harmful in the sections around: the 24 blocks around a step do not have to be looked at. */
@Mixin(WalkNodeEvaluator.class)
public abstract class WalkNodeEvaluatorMixin {
	@Inject(method = "checkNeighbourBlocks", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$calm(PathfindingContext context, int x, int y, int z, PathType type, CallbackInfoReturnable<PathType> cir) {
		if (((Road.Traveller) context).nitrogenium$road().calm(x, y, z)) cir.setReturnValue(type);
	}
}
