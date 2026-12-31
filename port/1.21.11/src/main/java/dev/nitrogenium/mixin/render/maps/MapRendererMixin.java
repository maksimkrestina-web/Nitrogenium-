package dev.nitrogenium.mixin.render.maps;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.nitrogenium.render.maps.MapSheet;
import net.minecraft.client.renderer.MapRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.MapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Maps are drawn from sheets, see {@link MapSheet}. */
@Mixin(MapRenderer.class)
public abstract class MapRendererMixin {
	@WrapOperation(method = "render", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitCustomGeometry(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/SubmitNodeCollector$CustomGeometryRenderer;)V"))
	private void nitrogenium$sheet(SubmitNodeCollector to, PoseStack poses, RenderType type, SubmitNodeCollector.CustomGeometryRenderer paper, Operation<Void> submit, @Local(argsOnly = true) MapRenderState map, @Local(argsOnly = true) int light) {
		MapSheet.Place place = MapSheet.at(map.texture);
		if (place == null) submit.call(to, poses, type, paper);
		else submit.call(to, poses, place.type(), (SubmitNodeCollector.CustomGeometryRenderer) (pose, out) -> place.write(pose, out, light));
	}
}
