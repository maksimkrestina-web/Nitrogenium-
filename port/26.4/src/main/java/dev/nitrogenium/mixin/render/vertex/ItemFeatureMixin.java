package dev.nitrogenium.mixin.render.vertex;

import dev.nitrogenium.render.vertex.PackedQuads;
import dev.nitrogenium.render.vertex.QuadWriter;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** All sides of an item are written at once by {@link QuadWriter}. */
@Mixin(ItemFeatureRenderer.class)
public abstract class ItemFeatureMixin extends RenderTypeFeatureRenderer<ItemFeatureRenderer.Submit> {
	@Inject(method = "prepareMainSubmit", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$write(ItemFeatureRenderer.Submit item, CallbackInfo ci) {
		if (item.foilType() != ItemStackRenderState.FoilType.NONE) return;
		// the lists of an item are the same in every frame here
		PackedQuads quads = PackedQuads.of(item.quads());
		if (!quads.ready() || quads.type() == null) return;
		QuadWriter.backs(!quads.type().nonOitPipeline.isCull());
		boolean done = QuadWriter.write(getVertexBuilder(quads.type()), item.pose(), quads, item.tintLayers(), item.lightCoords(), item.overlayCoords());
		QuadWriter.backs(true);
		if (done) ci.cancel();
	}
}
