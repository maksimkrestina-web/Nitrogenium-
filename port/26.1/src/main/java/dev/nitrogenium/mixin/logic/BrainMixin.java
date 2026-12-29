package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Memoirs;
import dev.nitrogenium.logic.Plan;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemorySlot;
import net.minecraft.world.entity.schedule.Activity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;
import java.util.Set;

/**
 * The mind of villagers, piglins and the like. The game walks through maps of maps of sets for every mob at every tick;
 * the same steps are done here over arrays, in the same order.
 */
@Mixin(Brain.class)
public abstract class BrainMixin<E extends LivingEntity> {
	@Shadow
	@Final
	@Mutable
	private Map<MemoryModuleType<?>, MemorySlot<?>> memories;
	@Shadow
	@Final
	private Map<Integer, Map<Activity, Set<BehaviorControl<? super E>>>> availableBehaviorsByPriority;
	@Shadow
	@Final
	private Set<Activity> activeActivities;
	@Unique
	private Plan nitrogenium$plan;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void nitrogenium$memoirs(CallbackInfo ci) {
		memories = new Memoirs<>(memories);
	}

	@Unique
	private Plan nitrogenium$plan() {
		Plan p = nitrogenium$plan;
		return p != null ? p : (nitrogenium$plan = new Plan(availableBehaviorsByPriority.values(), activeActivities));
	}

	@Inject(method = {"addActivity", "removeAllBehaviors"}, at = @At("RETURN"))
	private void nitrogenium$changed(CallbackInfo ci) {
		nitrogenium$plan = null;
	}

	@Inject(method = "setActiveActivity", at = @At("RETURN"))
	private void nitrogenium$active(Activity activity, CallbackInfo ci) {
		if (nitrogenium$plan != null) nitrogenium$plan.update(activeActivities);
	}

	@Inject(method = "forgetOutdatedMemories", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$forget(CallbackInfo ci) {
		if (!(memories instanceof Memoirs<MemorySlot<?>> m)) return;
		ci.cancel();
		for (int i = 0; i < m.size(); i++) m.value(i).tick();
	}

	@SuppressWarnings("unchecked")
	@Inject(method = "startEachNonRunningBehavior", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$start(ServerLevel level, E body, CallbackInfo ci) {
		ci.cancel();
		long now = level.getGameTime();
		Plan p = nitrogenium$plan();
		for (int i = 0; i < p.on.length; i++) {
			if (!p.on[i]) continue;
			for (BehaviorControl<?> b : p.behaviors[i]) {
				if (b.getStatus() == Behavior.Status.STOPPED) ((BehaviorControl<? super E>) b).tryStart(level, body, now);
			}
		}
	}

	@SuppressWarnings("unchecked")
	@Inject(method = "tickEachRunningBehavior", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$tick(ServerLevel level, E body, CallbackInfo ci) {
		ci.cancel();
		long now = level.getGameTime();
		Plan p = nitrogenium$plan();
		BehaviorControl<?>[] run = p.running;
		int n = 0;
		for (BehaviorControl<?>[] group : p.behaviors) for (BehaviorControl<?> b : group) if (b.getStatus() == Behavior.Status.RUNNING) run[n++] = b;
		for (int i = 0; i < n; i++) ((BehaviorControl<? super E>) run[i]).tickOrStop(level, body, now);
	}
}
