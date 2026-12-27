package dev.nitrogenium.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.nitrogenium.film.Clock;
import dev.nitrogenium.film.Film;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.gizmos.Gizmos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** A film: time goes on by one picture at a time, and before the frame for the window there may be one for the film. */
@Mixin(Minecraft.class)
public abstract class FilmFrameMixin {
	@ModifyArg(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/DeltaTracker$Timer;advanceGameTime(J)I"))
	private long nitrogenium$clock(long now) {
		return Clock.millis();
	}

	@ModifyArg(method = "renderFrame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/DeltaTracker$Timer;advanceRealTime(J)V"))
	private long nitrogenium$frameClock(long now) {
		return Clock.millis();
	}

	@WrapOperation(method = "renderFrame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;update(Lnet/minecraft/client/DeltaTracker;)V"))
	private void nitrogenium$film(GameRenderer renderer, DeltaTracker time, Operation<Void> original) {
		Minecraft client = (Minecraft) (Object) this;
		Film.before(client);
		if (Film.wholeBegins(client)) {
			try {
				original.call(renderer, time);
				renderer.extract(time, true);
				try (Gizmos.TemporaryCollection ignored = client.levelRenderer.collectPerFrameRenderThreadGizmos()) {
					renderer.render(time, true);
				}
			} finally {
				Film.wholeEnds(client);
			}
		}
		original.call(renderer, time);
	}

	/** While it is made the window shows only the interface: the world is in the picture already. */
	@WrapOperation(method = "renderFrame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;extract(Lnet/minecraft/client/DeltaTracker;Z)V"))
	private void nitrogenium$window(GameRenderer renderer, DeltaTracker time, boolean world, Operation<Void> original) {
		original.call(renderer, time, world && !Film.skips());
	}

	@WrapOperation(method = "renderFrame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;render(Lnet/minecraft/client/DeltaTracker;Z)V"))
	private void nitrogenium$show(GameRenderer renderer, DeltaTracker time, boolean world, Operation<Void> original) {
		original.call(renderer, time, world && !Film.skips());
	}
}
