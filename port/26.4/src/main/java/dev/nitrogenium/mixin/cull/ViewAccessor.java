package dev.nitrogenium.mixin.cull;

import net.minecraft.client.renderer.culling.Frustum;
import org.joml.FrustumIntersection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The planes of what the camera sees, and where they start. */
@Mixin(Frustum.class)
public interface ViewAccessor {
	@Accessor("intersection")
	FrustumIntersection nitrogenium$planes();

	@Accessor("camX")
	double nitrogenium$x();

	@Accessor("camY")
	double nitrogenium$y();

	@Accessor("camZ")
	double nitrogenium$z();
}
