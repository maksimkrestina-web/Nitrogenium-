package dev.nitrogenium.mixin.render.vertex;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.nitrogenium.render.vertex.QuadWriter;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** All sides of an item are written at once by {@link QuadWriter}. */
@Mixin(ItemRenderer.class)
public abstract class QuadListMixin {
	@Inject(method = "renderItem", at = @At("HEAD"))
	private static void nitrogenium$backs(ItemDisplayContext how, PoseStack poses, MultiBufferSource to, int light, int overlay, int[] tints, List<BakedQuad> quads, RenderType type, ItemStackRenderState.FoilType foil, CallbackInfo ci) {
		QuadWriter.backs(type != Sheets.cutoutBlockSheet() && type != Sheets.translucentItemSheet());
	}

	@Inject(method = "renderQuadList", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$write(PoseStack poses, VertexConsumer out, List<BakedQuad> quads, int[] tints, int light, int overlay, CallbackInfo ci) {
		boolean done = QuadWriter.write(out, poses.last(), quads, tints, -1, light, overlay);
		QuadWriter.backs(true);
		if (done) ci.cancel();
	}
}
