package dev.nitrogenium.mixin.start;

import dev.nitrogenium.start.Fonts;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.gui.font.CodepointMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Which letters a table has is read from the table, not from a copy of a megabyte. */
@Mixin(CodepointMap.class)
public abstract class CodepointMapMixin {
	@Shadow
	@Final
	private Object[] empty;
	@Shadow
	@Final
	private Object[][] blockMap;

	@Inject(method = "keySet", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$codes(CallbackInfoReturnable<IntSet> cir) {
		cir.setReturnValue(new Fonts.Codes(blockMap, empty));
	}
}
