package dev.nitrogenium.mixin.render.draw;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Map;
import java.util.function.Function;

/** Particles come sorted by kind: the heap for the next one is nearly always the heap of the last one. */
@Mixin(QuadParticleRenderState.class)
public abstract class QuadParticleStateMixin {
	@Unique
	private Object nitrogenium$kind, nitrogenium$heap;

	@WrapOperation(method = "add", at = @At(value = "INVOKE", target = "Ljava/util/Map;computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;"))
	private Object nitrogenium$same(Map<Object, Object> heaps, Object kind, Function<Object, Object> make, Operation<Object> find) {
		if (kind == nitrogenium$kind) return nitrogenium$heap;
		nitrogenium$kind = kind;
		return nitrogenium$heap = find.call(heaps, kind, make);
	}
}
