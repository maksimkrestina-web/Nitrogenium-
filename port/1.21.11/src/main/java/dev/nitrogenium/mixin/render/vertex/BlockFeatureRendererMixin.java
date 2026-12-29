package dev.nitrogenium.mixin.render.vertex;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.nitrogenium.render.vertex.PlainModels;
import dev.nitrogenium.render.vertex.QuadWriter;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.feature.BlockFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Blocks drawn as things, the frames of pictures above all, are written at once, see {@link PlainModels}. */
@Mixin(BlockFeatureRenderer.class)
public abstract class BlockFeatureRendererMixin {
	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;renderModel(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/client/renderer/block/model/BlockStateModel;FFFII)V"))
	private void nitrogenium$write(PoseStack.Pose pose, VertexConsumer out, BlockStateModel model, float r, float g, float b, int light, int overlay, Operation<Void> draw, @Local SubmitNodeStorage.BlockModelSubmit what) {
		QuadWriter.backs(!what.renderType().pipeline().isCull());
		boolean done = PlainModels.write(pose, out, model, r, g, b, light, overlay);
		QuadWriter.backs(true);
		if (!done) draw.call(pose, out, model, r, g, b, light, overlay);
	}
}
