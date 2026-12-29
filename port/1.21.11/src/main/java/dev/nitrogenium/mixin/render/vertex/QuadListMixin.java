package dev.nitrogenium.mixin.render.vertex;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.nitrogenium.render.vertex.QuadWriter;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** All sides of an item are written at once by {@link QuadWriter}. */
@Mixin(ItemRenderer.class)
public abstract class QuadListMixin {
	@Inject(method = "renderQuadList", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$write(PoseStack poses, VertexConsumer out, List<BakedQuad> quads, int[] tints, int light, int overlay, CallbackInfo ci) {
		if (QuadWriter.write(out, poses.last(), quads, tints, -1, light, overlay)) ci.cancel();
	}
}
