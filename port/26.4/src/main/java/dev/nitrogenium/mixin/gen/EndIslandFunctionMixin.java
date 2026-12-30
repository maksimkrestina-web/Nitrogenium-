package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Engine;
import dev.nitrogenium.gen.Isles;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The islands of the End: the game looks at 625 of them for every point, and at the same ones for every height. */
@Mixin(targets = "net.minecraft.world.level.levelgen.densityfunction.generator.EndIslandFunction$Sampler")
public abstract class EndIslandFunctionMixin {
	@Shadow
	@Final
	private SimplexNoise islandNoise;
	@Unique
	private Isles nitrogenium$isles;

	@Inject(method = "sampleValue", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$kept(SamplerContext context, int x, int y, int z, CallbackInfoReturnable<Float> cir) {
		if (Engine.off) return;
		Isles i = nitrogenium$isles;
		if (i == null) nitrogenium$isles = i = new Isles(islandNoise);
		cir.setReturnValue((i.height(x / 8, z / 8) - 8.0F) / 128.0F);
	}
}
