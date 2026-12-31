package dev.nitrogenium.mixin.render.vertex;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.nitrogenium.render.vertex.PlainModels;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The loader's rendering API takes the frames of pictures its own way, side by side and number by number. Frames made of
 * nothing but the game's own sides need not go there.
 */
@Mixin(value = ItemFrameRenderer.class, priority = 1500)
public abstract class ItemFrameRendererMixin {
	@WrapOperation(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitBlockModel(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/block/model/BlockStateModel;FFFIII)V"))
	private void nitrogenium$plain(SubmitNodeCollector to, PoseStack poses, RenderType type, BlockStateModel model, float r, float g, float b, int light, int overlay, int outline, Operation<Void> submit) {
		if (PlainModels.plain(model)) to.submitBlockModel(poses, type, model, r, g, b, light, overlay, outline);
		else submit.call(to, poses, type, model, r, g, b, light, overlay, outline);
	}
}
