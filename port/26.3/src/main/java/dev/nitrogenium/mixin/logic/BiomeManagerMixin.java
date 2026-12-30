package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Near;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The biome of a block is that of one of the eight points around it, and the game rolls three numbers for each of them
 * to find out which. Where all eight agree, and they nearly always do, there is nothing to find out.
 */
@Mixin(BiomeManager.class)
public abstract class BiomeManagerMixin {
	@Shadow
	@Final
	private BiomeResolver noiseBiomeSource;

	@Inject(method = "getBiome(III)Lnet/minecraft/core/Holder;", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$agree(int px, int py, int pz, CallbackInfoReturnable<Holder<Biome>> cir) {
		int x = px - 2 >> 2, y = py - 2 >> 2, z = pz - 2 >> 2;
		BiomeResolver s = noiseBiomeSource;
		// a point beyond the edge of the chunk may not be there yet, or cost more than the numbers
		if ((x & 3) == 3 || (z & 3) == 3) return;
		if (s instanceof Near near) {
			LevelChunk c = near.nitrogenium$near(x >> 2, z >> 2);
			if (c == null) return;
			s = c;
		} else if (!(s instanceof WorldGenRegion)) {
			return;
		}
		Holder<Biome> b = s.getNoiseBiome(x, y, z);
		if (s.getNoiseBiome(x + 1, y + 1, z + 1) != b || s.getNoiseBiome(x + 1, y, z) != b || s.getNoiseBiome(x, y, z + 1) != b || s.getNoiseBiome(x, y + 1, z) != b
				|| s.getNoiseBiome(x + 1, y, z + 1) != b || s.getNoiseBiome(x + 1, y + 1, z) != b || s.getNoiseBiome(x, y + 1, z + 1) != b) return;
		cir.setReturnValue(b);
	}
}
