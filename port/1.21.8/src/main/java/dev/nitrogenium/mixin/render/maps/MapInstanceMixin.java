package dev.nitrogenium.mixin.render.maps;

import dev.nitrogenium.render.maps.MapSheet;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whatever the game paints on a map goes onto its sheet too, see {@link MapSheet}. */
@Mixin(targets = "net.minecraft.client.resources.MapTextureManager$MapInstance")
public abstract class MapInstanceMixin {
	@Shadow
	@Final
	private DynamicTexture texture;
	@Shadow
	@Final
	ResourceLocation location;

	@Inject(method = "updateTextureIfNeeded", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/DynamicTexture;upload()V"))
	private void nitrogenium$paint(CallbackInfo ci) {
		MapSheet.paint(location, texture.getPixels());
	}

	@Inject(method = "close", at = @At("HEAD"))
	private void nitrogenium$drop(CallbackInfo ci) {
		MapSheet.drop(location);
	}
}
