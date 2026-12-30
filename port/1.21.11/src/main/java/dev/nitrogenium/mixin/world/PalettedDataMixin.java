package dev.nitrogenium.mixin.world;

import net.minecraft.util.BitStorage;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PaletteResize;
import net.minecraft.world.level.chunk.SingleValuePalette;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The first other block in a section of one kind: the game writes the number of the old kind, zero, into 4096 places that are zero. */
@Mixin(targets = "net.minecraft.world.level.chunk.PalettedContainer$Data")
public abstract class PalettedDataMixin<T> {
	@Shadow
	@Final
	private BitStorage storage;
	@Shadow
	@Final
	private Palette<T> palette;

	@Inject(method = "copyFrom", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$first(Palette<T> old, BitStorage from, CallbackInfo ci) {
		if (!(old instanceof SingleValuePalette) || !(storage instanceof SimpleBitStorage s) || palette.getSize() != 0) return;
		if (s.getRaw().length > 0 && s.getRaw()[0] != 0L || palette.idFor(old.valueFor(0), PaletteResize.noResizeExpected()) != 0) return;
		ci.cancel();
	}
}
