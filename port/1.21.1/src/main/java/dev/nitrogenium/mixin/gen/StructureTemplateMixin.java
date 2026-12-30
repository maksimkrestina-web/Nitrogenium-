package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Grove;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Blocks at the edge of a new tree or house look at their neighbours, see {@link Grove}. */
@Mixin(StructureTemplate.class)
public abstract class StructureTemplateMixin {
	@Inject(method = "updateShapeAtEdge(Lnet/minecraft/world/level/LevelAccessor;ILnet/minecraft/world/phys/shapes/DiscreteVoxelShape;III)V", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$edges(LevelAccessor level, int flags, DiscreteVoxelShape shape, int x, int y, int z, CallbackInfo ci) {
		if (Grove.edges(level, flags, shape, x, y, z)) ci.cancel();
	}
}
