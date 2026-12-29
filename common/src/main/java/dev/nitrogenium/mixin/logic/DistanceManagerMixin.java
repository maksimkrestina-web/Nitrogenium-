package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Roll;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.SimulationChunkTracker;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts the steps of players from chunk to chunk. */
@Mixin(DistanceManager.class)
public abstract class DistanceManagerMixin implements Roll.Players {
	@Unique
	private int nitrogenium$steps;

	@Shadow
	@Final
	private SimulationChunkTracker simulationChunkTracker;

	@Override
	public int nitrogenium$steps() {
		return nitrogenium$steps;
	}

	@Override
	public int nitrogenium$moves() {
		return ((Roll.Range) simulationChunkTracker).nitrogenium$moves();
	}

	@Inject(method = {"addPlayer", "removePlayer"}, at = @At("RETURN"))
	private void nitrogenium$step(CallbackInfo ci) {
		nitrogenium$steps++;
	}
}
