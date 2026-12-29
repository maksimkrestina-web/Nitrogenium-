package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Roll;
import net.minecraft.server.level.DistanceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts the steps of players from chunk to chunk. */
@Mixin(DistanceManager.class)
public abstract class DistanceManagerMixin implements Roll.Players {
	@Unique
	private int nitrogenium$steps;

	@Override
	public int nitrogenium$steps() {
		return nitrogenium$steps;
	}

	@Inject(method = {"addPlayer", "removePlayer"}, at = @At("RETURN"))
	private void nitrogenium$step(CallbackInfo ci) {
		nitrogenium$steps++;
	}
}
