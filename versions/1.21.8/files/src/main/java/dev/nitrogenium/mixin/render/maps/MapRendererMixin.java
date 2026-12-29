package dev.nitrogenium.mixin.render.maps;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.nitrogenium.render.maps.MapSheet;
import net.minecraft.client.renderer.MapRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.state.MapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Maps are drawn from sheets, see {@link MapSheet}. */
@Mixin(MapRenderer.class)
public abstract class MapRendererMixin {
	@WrapOperation(method = "render", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/client/renderer/MultiBufferSource;getBuffer(Lnet/minecraft/client/renderer/RenderType;)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
	private VertexConsumer nitrogenium$sheet(MultiBufferSource from, RenderType type, Operation<VertexConsumer> get, @Local(argsOnly = true) MapRenderState map) {
		MapSheet.Place place = MapSheet.at(map.texture);
		return get.call(from, place == null ? type : place.type());
	}

	@WrapOperation(method = "render", at = {
			@At(value = "INVOKE", ordinal = 0, target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;setUv(FF)Lcom/mojang/blaze3d/vertex/VertexConsumer;"),
			@At(value = "INVOKE", ordinal = 1, target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;setUv(FF)Lcom/mojang/blaze3d/vertex/VertexConsumer;"),
			@At(value = "INVOKE", ordinal = 2, target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;setUv(FF)Lcom/mojang/blaze3d/vertex/VertexConsumer;"),
			@At(value = "INVOKE", ordinal = 3, target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;setUv(FF)Lcom/mojang/blaze3d/vertex/VertexConsumer;")})
	private VertexConsumer nitrogenium$there(VertexConsumer out, float u, float v, Operation<VertexConsumer> put, @Local(argsOnly = true) MapRenderState map) {
		MapSheet.Place place = MapSheet.at(map.texture);
		return place == null ? put.call(out, u, v) : put.call(out, place.u(u), place.v(v));
	}
}
