package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Near;
import dev.nitrogenium.logic.Sight;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Looks from one mob to another; see {@link Sight}. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin extends Entity {
	private LivingEntityMixin(EntityType<?> type, Level level) {
		super(type, level);
	}

	@Inject(method = "hasLineOfSight(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/ClipContext$Block;Lnet/minecraft/world/level/ClipContext$Fluid;D)Z", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$see(Entity other, ClipContext.Block block, ClipContext.Fluid fluid, double y, CallbackInfoReturnable<Boolean> cir) {
		if (block != ClipContext.Block.COLLIDER || fluid != ClipContext.Fluid.NONE || other.level() != level() || !(level() instanceof ServerLevel s) || !s.getServer().isSameThread()) return;
		double x0 = getX(), y0 = getEyeY(), z0 = getZ(), x1 = other.getX(), z1 = other.getZ();
		double dx = x0 - x1, dy = y0 - y, dz = z0 - z1;
		if (Math.sqrt(dx * dx + dy * dy + dz * dz) > 128.0) return;
		cir.setReturnValue(Sight.clear(s, ((Near) s).nitrogenium$current(), this, x0, y0, z0, x1, y, z1));
	}
}
