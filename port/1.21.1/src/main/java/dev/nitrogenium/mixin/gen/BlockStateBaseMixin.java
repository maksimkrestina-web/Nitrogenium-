package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Grove;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Room for what trees have to know about a state; data packs may change it. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin implements Grove.Known {
	@Unique
	private short nitrogenium$plant;

	@Unique
	private BlockState[] nitrogenium$apart;

	@Override
	public BlockState[] nitrogenium$apart() {
		BlockState[] a = nitrogenium$apart;
		return a != null ? a : (nitrogenium$apart = Grove.apart((BlockState) (Object) this));
	}

	@Override
	public short nitrogenium$plant() {
		short p = nitrogenium$plant;
		return p != 0 ? p : (nitrogenium$plant = Grove.learn((BlockState) (Object) this));
	}

	@Inject(method = "initCache", at = @At("TAIL"))
	private void nitrogenium$plants(CallbackInfo ci) {
		nitrogenium$plant = 0;
	}
}
