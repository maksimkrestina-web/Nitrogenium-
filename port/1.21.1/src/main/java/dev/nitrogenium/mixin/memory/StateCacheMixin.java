package dev.nitrogenium.mixin.memory;

import dev.nitrogenium.memory.Pool;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** What a state remembers about itself: equal shapes and equal lists of solid sides are kept once, see {@link Pool}. */
@Mixin(targets = "net.minecraft.world.level.block.state.BlockBehaviour$BlockStateBase$Cache")
public abstract class StateCacheMixin {
	@Shadow
	@Final
	@Mutable
	protected VoxelShape collisionShape;
	@Shadow
	@Final
	@Mutable
	private boolean[] faceSturdy;
	@Shadow
	@Final
	@Mutable
	private VoxelShape[] occlusionShapes;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void nitrogenium$same(CallbackInfo ci) {
		collisionShape = Pool.same(collisionShape);
		faceSturdy = Pool.same(faceSturdy);
		occlusionShapes = Pool.same(occlusionShapes);
	}
}
