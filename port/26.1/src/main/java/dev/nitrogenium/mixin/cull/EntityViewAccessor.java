package dev.nitrogenium.mixin.cull;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** From how far away bodies are drawn. */
@Mixin(Entity.class)
public interface EntityViewAccessor {
	@Accessor("viewScale")
	static double nitrogenium$viewScale() {
		throw new AssertionError();
	}
}
