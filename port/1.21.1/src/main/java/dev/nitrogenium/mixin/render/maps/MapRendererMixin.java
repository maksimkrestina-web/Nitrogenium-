package dev.nitrogenium.mixin.render.maps;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.nitrogenium.render.maps.MapSheet;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Maps are painted on sheets and drawn from there, see {@link MapSheet}. */
@Mixin(targets = "net.minecraft.client.gui.MapRenderer$MapInstance")
public abstract class MapRendererMixin {
	@Shadow
	@Final
	private DynamicTexture texture;

	@Inject(method = "updateTexture", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/DynamicTexture;upload()V"))
	private void nitrogenium$paint(CallbackInfo ci) {
		MapSheet.paint(this, texture.getPixels());
	}

	@Inject(method = "close", at = @At("HEAD"))
	private void nitrogenium$drop(CallbackInfo ci) {
		MapSheet.drop(this);
	}

	@WrapOperation(method = "draw", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/client/renderer/MultiBufferSource;getBuffer(Lnet/minecraft/client/renderer/RenderType;)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
	private VertexConsumer nitrogenium$sheet(MultiBufferSource from, RenderType type, Operation<VertexConsumer> get) {
		MapSheet.Place place = MapSheet.at(this);
		return get.call(from, place == null ? type : place.type());
	}

	@WrapOperation(method = "draw", at = {
			@At(value = "INVOKE", ordinal = 0, target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;setUv(FF)Lcom/mojang/blaze3d/vertex/VertexConsumer;"),
			@At(value = "INVOKE", ordinal = 1, target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;setUv(FF)Lcom/mojang/blaze3d/vertex/VertexConsumer;"),
			@At(value = "INVOKE", ordinal = 2, target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;setUv(FF)Lcom/mojang/blaze3d/vertex/VertexConsumer;"),
			@At(value = "INVOKE", ordinal = 3, target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;setUv(FF)Lcom/mojang/blaze3d/vertex/VertexConsumer;")})
	private VertexConsumer nitrogenium$there(VertexConsumer out, float u, float v, Operation<VertexConsumer> put) {
		MapSheet.Place place = MapSheet.at(this);
		return place == null ? put.call(out, u, v) : put.call(out, place.u(u), place.v(v));
	}
}
