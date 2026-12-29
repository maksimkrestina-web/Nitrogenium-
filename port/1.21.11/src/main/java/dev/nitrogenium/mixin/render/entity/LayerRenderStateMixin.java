package dev.nitrogenium.mixin.render.entity;

import dev.nitrogenium.render.vertex.PackedQuads;
import dev.nitrogenium.render.vertex.SharedLayer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** See {@link SharedLayer}. */
@Mixin(ItemStackRenderState.LayerRenderState.class)
public abstract class LayerRenderStateMixin implements SharedLayer {
	@Shadow
	@Final
	@Mutable
	private List<BakedQuad> quads;
	@Shadow
	private RenderType renderType;
	@Unique
	private boolean nitrogenium$shared;

	@Override
	public boolean nitrogenium$shared() {
		return nitrogenium$shared;
	}

	@Override
	public void nitrogenium$share(PackedQuads quads) {
		this.quads = quads;
		nitrogenium$shared = true;
	}

	@Override
	public RenderType nitrogenium$type() {
		return renderType;
	}

	@Inject(method = "clear", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$stay(CallbackInfo ci) {
		if (nitrogenium$shared) ci.cancel();
	}
}
