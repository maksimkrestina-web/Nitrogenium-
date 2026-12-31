package dev.nitrogenium.mixin.logic;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.nitrogenium.logic.Marks;
import dev.nitrogenium.logic.Walls;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game asks the sections around a body for water; a pond somewhere in them is not yet water around the body. */
@Mixin(EntityFluidInteraction.class)
public abstract class EntityFluidInteractionMixin {
	@WrapOperation(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/EntityFluidInteraction;hasFluidAndLoaded(Lnet/minecraft/world/level/Level;IIIIII)Z"))
	private boolean nitrogenium$near(Level level, int x0, int y0, int z0, int x1, int y1, int z1, Operation<Boolean> original) {
		Walls w = Walls.of(level);
		int m = w.marks(x0, y0, z0, x1, y1, z1);
		if (m > 0 && (m & Marks.FLUID) != 0) m = w.marksIn(x0 + 1, y0, z0 + 1, x1 - 1, y1, z1 - 1);
		return (m < 0 || (m & Marks.FLUID) != 0) && original.call(level, x0, y0, z0, x1, y1, z1);
	}
}
