package dev.nitrogenium.mixin.util;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.nitrogenium.egg.Cuprum;
import dev.nitrogenium.util.shots.Shots;
import java.io.File;
import java.util.function.Consumer;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the gallery copy that a screenshot is being saved, whichever way it was started. */
@Mixin(Screenshot.class)
public abstract class ScreenshotMixin {
	@Inject(method = "grab*", at = @At("HEAD"))
	private static void nitrogenium$grab(CallbackInfo ci) {
		Shots.onGrab();
	}

	@Inject(method = "grab(Ljava/io/File;Lcom/mojang/blaze3d/pipeline/RenderTarget;Ljava/util/function/Consumer;)V", at = @At("HEAD"), cancellable = true, require = 0)
	private static void nitrogenium$later(File folder, RenderTarget picture, Consumer<Component> say, CallbackInfo ci) {
		if (Cuprum.photograph(folder, picture, say)) ci.cancel();
	}
}
