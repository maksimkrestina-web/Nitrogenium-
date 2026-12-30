package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Climates;
import dev.nitrogenium.gen.Engine;
import net.minecraft.world.level.biome.Climate;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Biomes are looked up in the flat copy of the game's tree. */
@Mixin(Climate.ParameterList.class)
public abstract class ParameterListMixin<T> implements Climates.Holder<T> {
	@Shadow
	@Final
	private Climate.RTree<T> index;
	@Unique
	private volatile Climates<T> nitrogenium$flat;
	@Unique
	private volatile boolean nitrogenium$tried;

	@Override
	public Climates<T> nitrogenium$flat() {
		if (!nitrogenium$tried) {
			nitrogenium$flat = Climates.of(index);
			nitrogenium$tried = true;
		}
		return nitrogenium$flat;
	}

	@Inject(method = "findValue", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$find(Climate.TargetPoint t, CallbackInfoReturnable<T> cir) {
		Climates<T> c = Engine.off ? null : nitrogenium$flat();
		if (c != null) cir.setReturnValue(c.find(t));
	}
}
