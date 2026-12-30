package dev.nitrogenium.mixin.cull;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.nitrogenium.cull.Crowd;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The renderer is not asked about a body that {@link Crowd} has just seen. */
@Mixin(EntityRenderDispatcher.class)
public abstract class CrowdDispatcherMixin {
	@WrapOperation(method = "shouldRender", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDDF)Z"))
	private boolean nitrogenium$seen(EntityRenderer<?, ?> renderer, Entity e, Frustum view, double x, double y, double z, float part, Operation<Boolean> ask) {
		return Crowd.sees(e) || ask.call(renderer, e, view, x, y, z, part);
	}
}
