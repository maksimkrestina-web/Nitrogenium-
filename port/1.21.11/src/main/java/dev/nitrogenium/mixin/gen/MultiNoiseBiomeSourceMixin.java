package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Climates;
import dev.nitrogenium.gen.Engine;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** One biome from the numbers that are kept per column. */
@Mixin(MultiNoiseBiomeSource.class)
public abstract class MultiNoiseBiomeSourceMixin implements Climates.Source {
	@Shadow
	protected abstract Climate.ParameterList<Holder<Biome>> parameters();

	@Override
	public Climate.ParameterList<Holder<Biome>> nitrogenium$parameters() {
		return parameters();
	}

	@Inject(method = "getNoiseBiome(IIILnet/minecraft/world/level/biome/Climate$Sampler;)Lnet/minecraft/core/Holder;", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$biome(int x, int y, int z, Climate.Sampler sampler, CallbackInfoReturnable<Holder<Biome>> cir) {
		Engine e = Engine.of(sampler);
		Climates<Holder<Biome>> c = e == null || !e.trusts((MultiNoiseBiomeSource) (Object) this) ? null : Climates.flat(parameters());
		if (c != null) cir.setReturnValue(c.find(e, x, y, z));
	}
}
