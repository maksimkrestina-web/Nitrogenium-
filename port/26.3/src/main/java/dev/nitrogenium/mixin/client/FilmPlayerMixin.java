package dev.nitrogenium.mixin.client;

import dev.nitrogenium.film.Film;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While the camera of a film leads the player the film itself tells the server where that is, no more than once in its tick. */
@Mixin(LocalPlayer.class)
public abstract class FilmPlayerMixin {
	@Inject(method = "sendPosition", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$film(CallbackInfo ci) {
		if (Film.camera() != null) ci.cancel();
	}
}
