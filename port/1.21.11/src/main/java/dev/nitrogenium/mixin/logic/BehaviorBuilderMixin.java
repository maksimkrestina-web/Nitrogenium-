package dev.nitrogenium.mixin.logic;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.nitrogenium.logic.Needs;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Tells a behaviour which memories its conditions ask for. */
@Mixin(BehaviorBuilder.class)
public abstract class BehaviorBuilderMixin {
	@ModifyExpressionValue(method = "create(Ljava/util/function/Function;)Lnet/minecraft/world/entity/ai/behavior/OneShot;", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/behavior/declarative/BehaviorBuilder;instance()Lnet/minecraft/world/entity/ai/behavior/declarative/BehaviorBuilder$Instance;"))
	private static <E extends LivingEntity> BehaviorBuilder.Instance<E> nitrogenium$instance(BehaviorBuilder.Instance<E> i, @Share("teller") LocalRef<Needs.Teller> teller) {
		teller.set((Needs.Teller) (Object) i);
		return i;
	}

	@ModifyReturnValue(method = "create(Ljava/util/function/Function;)Lnet/minecraft/world/entity/ai/behavior/OneShot;", at = @At("RETURN"))
	private static <E extends LivingEntity> OneShot<E> nitrogenium$tell(OneShot<E> made, @Share("teller") LocalRef<Needs.Teller> teller) {
		Needs n = teller.get() == null ? null : teller.get().nitrogenium$told();
		if (n != null) ((Needs.Told) made).nitrogenium$needs(n);
		return made;
	}
}
