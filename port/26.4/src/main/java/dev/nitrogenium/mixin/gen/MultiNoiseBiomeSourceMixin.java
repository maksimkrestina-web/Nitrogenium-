package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Climates;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Hands out the list of climates. */
@Mixin(MultiNoiseBiomeSource.class)
public abstract class MultiNoiseBiomeSourceMixin implements Climates.Source {
	@Shadow
	protected abstract Climate.ParameterList<Holder<Biome>> parameters();

	@Override
	public Climate.ParameterList<Holder<Biome>> nitrogenium$parameters() {
		return parameters();
	}
}
