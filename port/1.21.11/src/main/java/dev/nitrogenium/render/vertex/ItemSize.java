package dev.nitrogenium.render.vertex;

import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.world.phys.AABB;

/** How large a model is when it is held or lies this way. */
public record ItemSize(Object extents, ItemTransform transform, boolean left, AABB box) {
}
