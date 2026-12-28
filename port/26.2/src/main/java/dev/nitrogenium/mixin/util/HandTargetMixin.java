package dev.nitrogenium.mixin.util;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.nitrogenium.render.scale.RenderScaler;
import net.minecraft.client.renderer.GameRenderer;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game takes the target from the field here, past {@link FramebufferOverrideMixin}: the depth that is cleared before the hand is drawn, and the whole frame of a film. */
@Mixin(GameRenderer.class)
public abstract class HandTargetMixin {
	@ModifyExpressionValue(method = {"render", "renderLevel"}, at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
			target = "Lnet/minecraft/client/renderer/GameRenderer;mainRenderTarget:Lcom/mojang/blaze3d/pipeline/RenderTarget;"))
	private RenderTarget nitrogenium$sameTarget(RenderTarget original) {
		RenderTarget world = RenderScaler.override();
		if (world == null) world = dev.nitrogenium.film.Film.target();
		return world != null ? world : original;
	}
}
