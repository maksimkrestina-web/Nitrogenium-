package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Grove;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every block that changes was looked up twice in a map of beds, hives and work places. */
@Mixin(PoiTypes.class)
public abstract class PoiTypesMixin {
	@Inject(method = "forState", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$wild(BlockState state, CallbackInfoReturnable<Optional<Holder<PoiType>>> cir) {
		if (!Grove.off && Grove.wild(state)) cir.setReturnValue(Optional.empty());
	}
}
