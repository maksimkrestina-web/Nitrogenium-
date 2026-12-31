package dev.nitrogenium.mixin.render.vertex;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where the order of the sides of a mesh goes. */
@Mixin(MeshData.class)
public interface MeshDataAccessor {
	@Accessor("indexBuffer")
	void nitrogenium$order(ByteBufferBuilder.Result order);
}
