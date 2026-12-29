package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Kept;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** See {@link Kept}. */
@Mixin(DimensionDataStorage.class)
public abstract class DimensionDataStorageMixin {
	@Inject(method = "set", at = @At("RETURN"))
	private void nitrogenium$set(CallbackInfo ci) {
		Kept.changes++;
	}
}
