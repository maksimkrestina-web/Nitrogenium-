package dev.nitrogenium.mixin.render.vertex;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.nitrogenium.render.vertex.QuadOrder;
import dev.nitrogenium.render.vertex.VertexRoom;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.nio.ByteOrder;

/** See-through sides of things (text, items, slimes) are put in order where they lie, see {@link QuadOrder#of}. */
@Mixin(MultiBufferSource.BufferSource.class)
public abstract class BufferSourceMixin {
	@WrapOperation(method = "endBatch(Lnet/minecraft/client/renderer/rendertype/RenderType;Lcom/mojang/blaze3d/vertex/BufferBuilder;)V", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/MeshData;sortQuads(Lcom/mojang/blaze3d/vertex/ByteBufferBuilder;Lcom/mojang/blaze3d/vertex/VertexSorting;)Lcom/mojang/blaze3d/vertex/MeshData$SortState;"))
	private MeshData.SortState nitrogenium$order(MeshData mesh, ByteBufferBuilder memory, VertexSorting by, Operation<MeshData.SortState> sort, @Local(argsOnly = true) RenderType type, @Local(argsOnly = true) BufferBuilder from) {
		// items are there or not at every point: whatever lies behind is hidden, in any order
		if ((type == Sheets.translucentItemSheet() || type == Sheets.translucentBlockItemSheet()) && ((VertexRoom) from).nitrogenium$allSolid()) return null;
		boolean flat = by == VertexSorting.ORTHOGRAPHIC_Z;
		MeshData.DrawState d = mesh.drawState();
		if (!flat && by != VertexSorting.DISTANCE_TO_ORIGIN || d.mode() != VertexFormat.Mode.QUADS || d.format().getOffset(VertexFormatElement.POSITION) != 0 || ByteOrder.nativeOrder() != ByteOrder.LITTLE_ENDIAN) return sort.call(mesh, memory, by);
		int n = d.vertexCount() / 4;
		int[] order = QuadOrder.of(MemoryUtil.memAddress(mesh.vertexBuffer()), d.format().getVertexSize(), n, flat);
		QuadOrder.write(memory.reserve(n * 6 * d.indexType().bytes), order, n, d.indexType() == VertexFormat.IndexType.SHORT);
		((MeshDataAccessor) mesh).nitrogenium$order(memory.build());
		// what the game would keep to put them in order again is not asked for here
		return null;
	}
}
