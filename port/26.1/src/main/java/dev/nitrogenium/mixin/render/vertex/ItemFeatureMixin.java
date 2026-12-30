package dev.nitrogenium.mixin.render.vertex;

import dev.nitrogenium.render.vertex.PackedQuads;
import dev.nitrogenium.render.vertex.QuadWriter;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** All sides of an item are written at once by {@link QuadWriter}. */
@Mixin(ItemFeatureRenderer.class)
public abstract class ItemFeatureMixin {
	@Inject(method = "renderItem", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$write(MultiBufferSource.BufferSource to, OutlineBufferSource outline, SubmitNodeStorage.ItemSubmit item, CallbackInfo ci) {
		if (item.foilType() != ItemStackRenderState.FoilType.NONE || item.outlineColor() != 0 || !(item.quads() instanceof PackedQuads quads) || !quads.ready() || quads.type() == null) return;
		QuadWriter.backs(!quads.type().pipeline().isCull());
		boolean done = QuadWriter.write(to.getBuffer(quads.type()), item.pose(), quads, item.tintLayers(), item.lightCoords(), item.overlayCoords());
		QuadWriter.backs(true);
		if (done) ci.cancel();
	}
}
