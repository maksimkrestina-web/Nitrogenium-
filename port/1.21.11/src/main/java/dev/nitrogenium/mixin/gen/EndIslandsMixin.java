package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Engine;
import dev.nitrogenium.gen.Isles;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The islands of the End: the game looks at 625 of them for every point, and at the same ones for every height. */
@Mixin(targets = "net.minecraft.world.level.levelgen.DensityFunctions$EndIslandDensityFunction")
public abstract class EndIslandsMixin {
	@Shadow
	@Final
	private SimplexNoise islandNoise;
	@Unique
	private final Isles nitrogenium$isles = new Isles();

	@Inject(method = "compute", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$kept(DensityFunction.FunctionContext at, CallbackInfoReturnable<Double> cir) {
		if (!Engine.off) cir.setReturnValue((nitrogenium$isles.height(islandNoise, at.blockX() / 8, at.blockZ() / 8) - 8.0) / 128.0);
	}
}
