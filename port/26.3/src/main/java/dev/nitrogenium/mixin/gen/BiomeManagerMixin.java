package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Zone;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeResolver;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** See {@link Zone}. */
@Mixin(BiomeManager.class)
public abstract class BiomeManagerMixin {
	@Shadow
	@Final
	private BiomeResolver noiseBiomeSource;

	@Inject(method = "getBiome(III)Lnet/minecraft/core/Holder;", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$one(int x, int y, int z, CallbackInfoReturnable<Holder<Biome>> cir) {
		if (!(noiseBiomeSource instanceof WorldGenRegion r)) return;
		Holder<Biome> b = Zone.one(r, x - 2 >> 2, y - 2 >> 2, z - 2 >> 2);
		if (b != null) cir.setReturnValue(b);
	}
}
