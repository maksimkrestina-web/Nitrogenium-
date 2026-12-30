package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Roll;
import net.minecraft.server.level.SimulationChunkTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** See {@link Roll.Range}. */
@Mixin(SimulationChunkTracker.class)
public abstract class SimulationChunkTrackerMixin implements Roll.Range {
	@Unique
	private int nitrogenium$moves;

	@Override
	public int nitrogenium$moves() {
		return nitrogenium$moves;
	}

	@Inject(method = "setLevel", at = @At("HEAD"))
	private void nitrogenium$move(long chunk, int level, CallbackInfo ci) {
		nitrogenium$moves++;
	}
}
