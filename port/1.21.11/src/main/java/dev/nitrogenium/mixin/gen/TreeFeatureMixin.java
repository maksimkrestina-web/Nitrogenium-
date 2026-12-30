package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Grove;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The leaves of a new tree count to the next log, see {@link Grove}. */
@Mixin(TreeFeature.class)
public abstract class TreeFeatureMixin {
	@Inject(method = "updateLeaves", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$leaves(LevelAccessor level, BoundingBox box, Set<BlockPos> logs, Set<BlockPos> hung, Set<BlockPos> roots, CallbackInfoReturnable<DiscreteVoxelShape> cir) {
		DiscreteVoxelShape s = Grove.leaves(level, box, logs, hung, roots);
		if (s != null) cir.setReturnValue(s);
	}
}
