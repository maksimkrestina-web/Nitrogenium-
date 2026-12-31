package dev.nitrogenium.mixin.start;

import com.mojang.blaze3d.font.GlyphProvider;
import dev.nitrogenium.start.Fonts;
import net.minecraft.client.gui.font.FontManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Letters that are at hand are not fetched ahead of time, see {@link Fonts}. */
@Mixin(FontManager.class)
public abstract class FontManagerMixin {
	@Inject(method = "finalizeProviderLoading", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$atHand(List<GlyphProvider.Conditional> all, GlyphProvider.Conditional missing, CallbackInfo ci) {
		for (GlyphProvider.Conditional c : all) if (!Fonts.atHand(c.provider())) return;
		all.add(0, missing);
		ci.cancel();
	}
}
