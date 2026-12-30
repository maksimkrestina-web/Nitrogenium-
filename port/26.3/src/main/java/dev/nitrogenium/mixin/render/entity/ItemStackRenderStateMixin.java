package dev.nitrogenium.mixin.render.entity;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.nitrogenium.render.vertex.ItemSize;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * In every frame the game prepares room for an item in each hand and on the head of every creature, and Fabric's renderer
 * hangs a buffer on it. Hardly any of them holds something: the room is made when an item needs it.
 */
@Mixin(ItemStackRenderState.class)
public abstract class ItemStackRenderStateMixin {
	@Shadow
	private int activeLayerCount;
	@Shadow
	private ItemStackRenderState.LayerRenderState[] layers;
	@Shadow
	ItemDisplayContext displayContext;
	@Shadow
	private AABB cachedModelBoundingBox;
	@Unique
	private static final ItemSize[] NITROGENIUM$SIZES = new ItemSize[256];

	@WrapOperation(method = "<init>", at = @At(value = "NEW", target = "net/minecraft/client/renderer/item/ItemStackRenderState$LayerRenderState"))
	private ItemStackRenderState.LayerRenderState nitrogenium$later(ItemStackRenderState owner, Operation<ItemStackRenderState.LayerRenderState> original) {
		return null;
	}

	@ModifyReturnValue(method = "newLayer", at = @At("RETURN"))
	private ItemStackRenderState.LayerRenderState nitrogenium$now(ItemStackRenderState.LayerRenderState layer) {
		return layer != null ? layer : nitrogenium$make(activeLayerCount - 1);
	}

	/** Asked for its light even when it is empty. */
	@ModifyReturnValue(method = "firstLayer", at = @At("RETURN"))
	private ItemStackRenderState.LayerRenderState nitrogenium$first(ItemStackRenderState.LayerRenderState layer) {
		return layer != null ? layer : nitrogenium$make(0);
	}

	/** How large a thing is does not change from frame to frame; the game measures every corner of every item on the ground in each of them. */
	@WrapMethod(method = "getModelBoundingBox")
	private AABB nitrogenium$size(Operation<AABB> measure) {
		if (cachedModelBoundingBox != null || activeLayerCount != 1) return measure.call();
		ItemStackRenderState.LayerRenderState layer = layers[0];
		boolean left = displayContext.leftHand();
		int i = System.identityHashCode(layer.extents) * 31 + System.identityHashCode(layer.itemTransform) & NITROGENIUM$SIZES.length - 1;
		ItemSize known = NITROGENIUM$SIZES[i];
		if (known == null || known.extents() != layer.extents || known.transform() != layer.itemTransform || known.left() != left || !known.local().equals(layer.localTransform)) NITROGENIUM$SIZES[i] = known = new ItemSize(layer.extents, layer.itemTransform, new Matrix4f(layer.localTransform), left, measure.call());
		return cachedModelBoundingBox = known.box();
	}

	@Unique
	private ItemStackRenderState.LayerRenderState nitrogenium$make(int i) {
		return layers[i] = ((ItemStackRenderState) (Object) this).new LayerRenderState();
	}
}
