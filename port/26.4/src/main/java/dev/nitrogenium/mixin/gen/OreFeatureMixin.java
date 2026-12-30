package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Lode;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** See {@link Lode}. */
@Mixin(OreFeature.class)
public abstract class OreFeatureMixin {
	@Inject(method = "place", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos at, CallbackInfoReturnable<Boolean> cir) {
		if (!Lode.off && ((Object) this).getClass() == OreFeature.class) cir.setReturnValue(Lode.place(level, random, at, (OreFeature) (Object) this));
	}
}
