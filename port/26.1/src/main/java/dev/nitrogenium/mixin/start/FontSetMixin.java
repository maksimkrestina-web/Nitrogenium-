package dev.nitrogenium.mixin.start;

import com.mojang.blaze3d.font.GlyphProvider;
import dev.nitrogenium.start.Fonts;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** The letters of a font are sorted by their width when something is scrambled for the first time, see {@link Fonts}. */
@Mixin(FontSet.class)
public abstract class FontSetMixin {
	/** What the font was made of; null: the widths are known. */
	@Unique
	private List<GlyphProvider.Conditional> nitrogenium$all;
	@Unique
	private Set<FontOption> nitrogenium$options;

	@Shadow
	private List<GlyphProvider> selectProviders(List<GlyphProvider.Conditional> all, Set<FontOption> options) {
		throw new AssertionError();
	}

	@Inject(method = "selectProviders", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$later(List<GlyphProvider.Conditional> all, Set<FontOption> options, CallbackInfoReturnable<List<GlyphProvider>> cir) {
		if (nitrogenium$all == all && nitrogenium$options == options) {
			nitrogenium$all = null;
			return;
		}
		nitrogenium$all = null;
		List<GlyphProvider> row = new ArrayList<>();
		for (GlyphProvider.Conditional c : all) {
			if (!Fonts.atHand(c.provider())) return;
			if (c.filter().apply(options)) row.add(c.provider());
		}
		nitrogenium$all = all;
		nitrogenium$options = options;
		cir.setReturnValue(Fonts.used(row));
	}

	@Inject(method = "getRandomGlyph", at = @At("HEAD"))
	private void nitrogenium$now(CallbackInfoReturnable<?> cir) {
		if (nitrogenium$all != null) selectProviders(nitrogenium$all, nitrogenium$options);
	}
}
