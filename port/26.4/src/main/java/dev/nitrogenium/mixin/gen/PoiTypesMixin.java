package dev.nitrogenium.mixin.gen;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.nitrogenium.gen.Grove;
import java.util.Map;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Every block that changes was looked up twice in a map of beds, hives and work places. */
@Mixin(PoiTypes.class)
public abstract class PoiTypesMixin {
	@WrapOperation(method = "forState", at = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
	private static Object nitrogenium$wild(Map<?, ?> all, Object state, Operation<Object> look) {
		return !Grove.off && state instanceof BlockState s && Grove.wild(s) ? null : look.call(all, state);
	}
}
