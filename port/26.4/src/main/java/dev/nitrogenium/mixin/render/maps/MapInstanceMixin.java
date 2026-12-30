package dev.nitrogenium.mixin.render.maps;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.NativeImage;
import dev.nitrogenium.render.maps.MapSheet;
import net.minecraft.resources.Identifier;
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
	private Identifier location;

	@Inject(method = "updateTextureIfNeeded", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/NativeImage;writeToGpuTexture(Lcom/mojang/renderpearl/api/commands/CommandEncoder;Lcom/mojang/renderpearl/api/textures/GpuTexture;)V"))
	private void nitrogenium$paint(CallbackInfo ci, @Local NativeImage pixels) {
		MapSheet.paint(location, pixels);
	}

	@Inject(method = "close", at = @At("HEAD"))
	private void nitrogenium$drop(CallbackInfo ci) {
		MapSheet.drop(location);
	}
}
