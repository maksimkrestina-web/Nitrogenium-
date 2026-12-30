package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Engine;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** The seed of a dimension carries the generator that was put together from it. */
@Mixin(RandomState.class)
public abstract class RandomStateMixin implements Engine.Holder {
	@Unique
	private volatile Engine nitrogenium$engine;

	@Override
	public Engine nitrogenium$engine() {
		return nitrogenium$engine;
	}

	@Override
	public void nitrogenium$engine(Engine e) {
		nitrogenium$engine = e;
	}
}
