package dev.nitrogenium.mixin.light;

import dev.nitrogenium.light.Glow;
import dev.nitrogenium.light.Pages;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.DataLayerStorageMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** See {@link Pages}. */
@Mixin(DataLayerStorageMap.class)
public abstract class DataLayerStorageMapMixin {
	@Shadow
	@Final
	@Mutable
	protected Long2ObjectOpenHashMap<DataLayer> map;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void nitrogenium$pages(Long2ObjectOpenHashMap<DataLayer> all, CallbackInfo ci) {
		if (!Glow.off && all.getClass() == Long2ObjectOpenHashMap.class) map = Pages.of(all);
	}
}
