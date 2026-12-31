package dev.nitrogenium.mixin.gen;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.datafixers.util.Pair;
import dev.nitrogenium.gen.Druse;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.feature.GeodeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.GeodeConfiguration;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/** See {@link Druse}. */
@Mixin(GeodeFeature.class)
public abstract class GeodeFeatureMixin {
	@WrapOperation(method = "place", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;betweenClosed(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)Ljava/lang/Iterable;"))
	private Iterable<BlockPos> nitrogenium$reach(BlockPos a, BlockPos b, Operation<Iterable<BlockPos>> all, @Local(ordinal = 0) List<Pair<BlockPos, Integer>> points, @Local(ordinal = 4) double least, @Local NormalNoise noise, @Local GeodeConfiguration shape) {
		return Druse.off ? all.call(a, b) : Druse.reach(a, b, points, least, noise, shape.noiseMultiplier());
	}
}
