package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Strewn;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** See {@link Strewn}. */
@Mixin(PlacedFeature.class)
public abstract class PlacedFeatureMixin {
	@Shadow
	@Final
	private Holder<ConfiguredFeature<?, ?>> feature;
	@Shadow
	@Final
	private List<PlacementModifier> placement;

	@Inject(method = "placeWithContext", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$place(PlacementContext world, RandomSource random, BlockPos at, CallbackInfoReturnable<Boolean> cir) {
		if (!Strewn.off) cir.setReturnValue(Strewn.place(world, random, at, placement, feature.value()));
	}
}
