package dev.nitrogenium.mixin.render.entity;

import dev.nitrogenium.render.vertex.PackedQuads;
import dev.nitrogenium.render.vertex.SharedLayer;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4fc;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.function.Supplier;

/**
 * An item without colours of its own and without a shimmer looks the same in every hand and in every frame: what the game
 * puts together for each of them anew is put together once, see {@link SharedLayer}.
 */
@Mixin(CuboidItemModelWrapper.class)
public abstract class CuboidItemMixin {
	@Unique
	private static final ItemDisplayContext[] NITROGENIUM$WAYS = ItemDisplayContext.values();
	@Shadow
	@Final
	private List<ItemTintSource> tints;
	@Shadow
	@Final
	private QuadCollection quads;
	@Shadow
	@Final
	private Supplier<Vector3fc[]> extents;
	@Shadow
	@Final
	private ModelRenderProperties properties;
	@Shadow
	@Final
	private Matrix4fc transformation;
	@Unique
	private SharedLayer[] nitrogenium$layers;
	@Unique
	private PackedQuads nitrogenium$quads;

	@Inject(method = "update", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$same(ItemStackRenderState to, ItemStack stack, ItemModelResolver resolver, ItemDisplayContext way, ClientLevel level, ItemOwner owner, int seed, CallbackInfo ci) {
		// a model without sides may have been given others by the loader's rendering API
		if (!tints.isEmpty() || quads.getAll().isEmpty() || stack.hasFoil() || way.ordinal() >= NITROGENIUM$WAYS.length || NITROGENIUM$WAYS[way.ordinal()] != way) return;
		if (nitrogenium$layers == null) nitrogenium$layers = new SharedLayer[NITROGENIUM$WAYS.length];
		SharedLayer layer = nitrogenium$layers[way.ordinal()];
		if (layer == null) nitrogenium$layers[way.ordinal()] = layer = nitrogenium$make(way);
		to.appendModelIdentityElement(this);
		((SharedLayer.Holder) to).nitrogenium$put(layer);
		if (quads.hasMaterialFlag(2)) to.setAnimated();
		ci.cancel();
	}

	@Unique
	private SharedLayer nitrogenium$make(ItemDisplayContext way) {
		if (nitrogenium$quads == null) nitrogenium$quads = new PackedQuads(quads.getAll());
		ItemStackRenderState owner = new ItemStackRenderState();
		owner.displayContext = way;
		ItemStackRenderState.LayerRenderState layer = owner.newLayer();
		layer.setExtents(extents);
		layer.setLocalTransform(transformation);
		properties.applyToLayer(layer, way);
		((SharedLayer) layer).nitrogenium$share(nitrogenium$quads);
		return (SharedLayer) layer;
	}
}
