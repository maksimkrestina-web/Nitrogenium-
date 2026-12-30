package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Needs;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/** Writes down the conditions of the behaviour that is being put together. */
@Mixin(BehaviorBuilder.Instance.class)
public abstract class BehaviorBuilderInstanceMixin implements Needs.Teller {
	@Unique
	private final List<MemoryModuleType<?>> nitrogenium$kinds = new ArrayList<>();
	@Unique
	private final List<MemoryStatus> nitrogenium$states = new ArrayList<>();
	/** Something else is asked as well and may roll dice; then the order counts and nothing is looked at early. */
	@Unique
	private boolean nitrogenium$other;

	@Override
	public Needs nitrogenium$told() {
		return nitrogenium$other || nitrogenium$kinds.isEmpty() ? null : Needs.of(nitrogenium$kinds, nitrogenium$states);
	}

	@Unique
	private void nitrogenium$add(MemoryModuleType<?> kind, MemoryStatus state) {
		nitrogenium$kinds.add(kind);
		nitrogenium$states.add(state);
	}

	@Inject(method = "registered", at = @At("HEAD"))
	private void nitrogenium$registered(MemoryModuleType<?> kind, CallbackInfoReturnable<?> cir) {
		nitrogenium$add(kind, MemoryStatus.REGISTERED);
	}

	@Inject(method = "present", at = @At("HEAD"))
	private void nitrogenium$present(MemoryModuleType<?> kind, CallbackInfoReturnable<?> cir) {
		nitrogenium$add(kind, MemoryStatus.VALUE_PRESENT);
	}

	@Inject(method = "absent", at = @At("HEAD"))
	private void nitrogenium$absent(MemoryModuleType<?> kind, CallbackInfoReturnable<?> cir) {
		nitrogenium$add(kind, MemoryStatus.VALUE_ABSENT);
	}

	@Inject(method = "ifTriggered", at = @At("HEAD"))
	private void nitrogenium$triggered(CallbackInfoReturnable<?> cir) {
		nitrogenium$other = true;
	}
}
