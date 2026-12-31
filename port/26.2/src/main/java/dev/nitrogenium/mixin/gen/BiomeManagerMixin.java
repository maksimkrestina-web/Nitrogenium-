package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Zone;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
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
	private BiomeManager.NoiseBiomeSource noiseBiomeSource;

	@Inject(method = "getBiome", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$one(BlockPos pos, CallbackInfoReturnable<Holder<Biome>> cir) {
		if (!(noiseBiomeSource instanceof WorldGenRegion r)) return;
		Holder<Biome> b = Zone.one(r, pos.getX() - 2 >> 2, pos.getY() - 2 >> 2, pos.getZ() - 2 >> 2);
		if (b != null) cir.setReturnValue(b);
	}
}
