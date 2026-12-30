package dev.nitrogenium.mixin.render.vertex;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.nitrogenium.render.vertex.PackedQuads;
import dev.nitrogenium.render.vertex.QuadWriter;
import dev.nitrogenium.render.vertex.VertexRoom;
import net.minecraft.client.color.item.ItemColors;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** All sides of an item are written at once by {@link QuadWriter}. */
@Mixin(ItemRenderer.class)
public abstract class QuadListMixin {
	@Shadow
	@Final
	private ItemColors itemColors;

	@Inject(method = "renderQuadList", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$write(PoseStack poses, VertexConsumer out, List<BakedQuad> quads, ItemStack stack, int light, int overlay, CallbackInfo ci) {
		if (quads.isEmpty() || !(out instanceof VertexRoom)) return;
		PackedQuads packed = PackedQuads.of(quads);
		int[] tints = null;
		if (packed.colours < 0) return;
		if (packed.colours != 0 && !stack.isEmpty()) {
			tints = new int[32 - Integer.numberOfLeadingZeros(packed.colours)];
			for (int i = 0; i < tints.length; i++) if ((packed.colours & 1 << i) != 0) tints[i] = itemColors.getColor(stack, i);
		}
		// none of the kinds an item is drawn with shows its backs
		QuadWriter.backs(false);
		boolean done = QuadWriter.write(out, poses.last(), packed, tints, -1, light, overlay);
		QuadWriter.backs(true);
		if (done) ci.cancel();
	}
}
