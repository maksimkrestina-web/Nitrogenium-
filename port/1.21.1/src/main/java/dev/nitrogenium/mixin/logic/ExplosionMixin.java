package dev.nitrogenium.mixin.logic;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.nitrogenium.logic.Blast;
import dev.nitrogenium.logic.Near;
import dev.nitrogenium.logic.Sight;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;
import java.util.List;

/** See {@link Blast} and {@link Sight}. */
@Mixin(Explosion.class)
public abstract class ExplosionMixin {
	@Shadow
	@Final
	private Level level;
	@Shadow
	@Final
	private double x;
	@Shadow
	@Final
	private double y;
	@Shadow
	@Final
	private double z;
	@Shadow
	@Final
	private float radius;
	@Shadow
	@Final
	private ExplosionDamageCalculator damageCalculator;
	@Unique
	private List<BlockPos> nitrogenium$positions;

	/** The rays start with the first of three loops up to 16; it does not run when the answer is there already. */
	@ModifyConstant(method = "explode", constant = @Constant(intValue = 16), slice = @org.spongepowered.asm.mixin.injection.Slice(to = @At(value = "INVOKE", target = "Lnet/minecraft/util/RandomSource;nextFloat()F")))
	private int nitrogenium$rays(int sixteen) {
		if (nitrogenium$positions == null && level instanceof ServerLevel s && s.getServer().isSameThread())
			nitrogenium$positions = Blast.positions((Explosion) (Object) this, level, ((Near) level).nitrogenium$current(), damageCalculator, new Vec3(x, y, z), radius, level.random);
		return nitrogenium$positions != null ? 0 : sixteen;
	}

	@WrapOperation(method = "explode", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/objects/ObjectArrayList;addAll(Ljava/util/Collection;)Z", remap = false))
	private boolean nitrogenium$take(ObjectArrayList<BlockPos> list, Collection<BlockPos> found, Operation<Boolean> original) {
		Collection<BlockPos> own = nitrogenium$positions;
		nitrogenium$positions = null;
		return original.call(list, own != null ? own : found);
	}

	@Inject(method = "getSeenPercent", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$seen(Vec3 from, Entity body, CallbackInfoReturnable<Float> cir) {
		if (body.level() instanceof ServerLevel s && s.getServer().isSameThread()) cir.setReturnValue(Sight.seen(s, ((Near) s).nitrogenium$current(), from, body));
	}
}
