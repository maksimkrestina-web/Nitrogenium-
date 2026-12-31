package dev.nitrogenium.mixin.logic;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.sensing.SecondaryPoiSensor;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only farmers care for a second workplace; the others looked at 405 blocks for nothing. */
@Mixin(SecondaryPoiSensor.class)
public abstract class SecondaryPoiSensorMixin {
	@Inject(method = "doTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/npc/villager/Villager;)V", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$none(ServerLevel level, Villager v, CallbackInfo ci) {
		if (!v.getVillagerData().profession().value().secondaryPoi().isEmpty()) return;
		v.getBrain().eraseMemory(MemoryModuleType.SECONDARY_JOB_SITE);
		ci.cancel();
	}
}
