package dev.nitrogenium.render.vertex;

import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/** How large a model is when it is held or lies this way. */
public record ItemSize(Object extents, ItemTransform transform, Matrix4f local, boolean left, AABB box) {
}
