package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Lode;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** See {@link Lode}. */
@Mixin(OreFeature.class)
public abstract class OreFeatureMixin {
	@Inject(method = "place", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$place(FeaturePlaceContext<OreConfiguration> c, CallbackInfoReturnable<Boolean> cir) {
		if (!Lode.off && ((Object) this).getClass() == OreFeature.class) cir.setReturnValue(Lode.place(c.level(), c.random(), c.origin(), c.config()));
	}
}
