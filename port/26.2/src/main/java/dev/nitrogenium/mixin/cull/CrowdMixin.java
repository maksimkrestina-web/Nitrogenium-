package dev.nitrogenium.mixin.cull;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.nitrogenium.cull.Crowd;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Only bodies that can be in view are asked whether they are, see {@link Crowd}. */
@Mixin(LevelExtractor.class)
public abstract class CrowdMixin {
	@Shadow
	private ClientLevel level;

	@ModifyExpressionValue(method = "extractVisibleEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;entitiesForRendering()Ljava/lang/Iterable;"))
	private Iterable<Entity> nitrogenium$inView(Iterable<Entity> all, @Local(argsOnly = true) Camera camera, @Local(argsOnly = true) Frustum view) {
		Vec3 at = camera.position();
		ViewAccessor v = (ViewAccessor) view;
		return Crowd.of(level, all, view, v.nitrogenium$planes(), v.nitrogenium$x(), v.nitrogenium$y(), v.nitrogenium$z(), at.x, at.y, at.z, EntityViewAccessor.nitrogenium$viewScale());
	}
}
