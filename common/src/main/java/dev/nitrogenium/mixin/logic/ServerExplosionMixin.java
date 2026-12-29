package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Blast;
import dev.nitrogenium.logic.Near;
import dev.nitrogenium.logic.Sight;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** See {@link Blast} and {@link Sight}. */
@Mixin(ServerExplosion.class)
public abstract class ServerExplosionMixin {
	@Shadow
	@Final
	private ServerLevel level;
	@Shadow
	@Final
	private Vec3 center;
	@Shadow
	@Final
	private float radius;
	@Shadow
	@Final
	private ExplosionDamageCalculator damageCalculator;

	@Inject(method = "calculateExplodedPositions", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$positions(CallbackInfoReturnable<List<BlockPos>> cir) {
		if (!level.getServer().isSameThread()) return;
		List<BlockPos> l = Blast.positions((Explosion) this, level, ((Near) level).nitrogenium$current(), damageCalculator, center, radius, level.getRandom());
		if (l != null) cir.setReturnValue(l);
	}

	@Inject(method = "getSeenPercent", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$seen(Vec3 from, Entity body, CallbackInfoReturnable<Float> cir) {
		if (body.level() instanceof ServerLevel s && s.getServer().isSameThread()) cir.setReturnValue(Sight.seen(s, ((Near) s).nitrogenium$current(), from, body));
	}
}
