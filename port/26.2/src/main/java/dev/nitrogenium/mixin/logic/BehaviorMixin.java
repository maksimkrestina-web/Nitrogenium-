package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Needs;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/** See {@link Needs}. */
@Mixin(Behavior.class)
public abstract class BehaviorMixin<E extends LivingEntity> {
	@Shadow
	@Final
	protected Map<MemoryModuleType<?>, MemoryStatus> entryCondition;
	@Unique
	private Needs nitrogenium$needs;

	@Inject(method = "hasRequiredMemories", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$required(E body, CallbackInfoReturnable<Boolean> cir) {
		Needs n = nitrogenium$needs;
		if (n == null || n.size() != entryCondition.size()) nitrogenium$needs = n = Needs.of(entryCondition);
		cir.setReturnValue(n.met(body.getBrain()));
	}
}
