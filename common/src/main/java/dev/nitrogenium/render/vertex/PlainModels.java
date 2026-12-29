package dev.nitrogenium.render.vertex;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.block.model.SimpleModelWrapper;
import net.minecraft.client.renderer.block.model.SingleVariant;
import net.minecraft.client.renderer.block.model.multipart.MultiPartModel;
import net.minecraft.client.resources.model.WeightedVariants;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;

/**
 * Models of blocks that are drawn as things: the frames of pictures, a block in the hand of an enderman. The game picks
 * the same parts with the same dice every time; here the sides of a model are gathered once. Models of other mods that
 * give their sides through the loader's rendering API are left alone. Render thread only.
 */
public final class PlainModels {
	private static final List<BakedQuad> NOT_OURS = new ArrayList<>();
	/** Those that were asked for lately. After the game has loaded its models anew the old ones give way by and by. */
	private static final BlockStateModel[] MODELS = new BlockStateModel[256];
	@SuppressWarnings("unchecked")
	private static final List<BakedQuad>[] SIDES = new List[MODELS.length];

	private PlainModels() {
	}

	/** Whether a model is one of the game's own kinds: everything it is made of lies in lists. */
	public static boolean plain(BlockStateModel model) {
		return of(model) != NOT_OURS;
	}

	private static List<BakedQuad> of(BlockStateModel model) {
		int h = System.identityHashCode(model), i = (h ^ h >>> 8) & MODELS.length - 1;
		if (MODELS[i] == model) return SIDES[i];
		List<BakedQuad> quads = gather(model);
		MODELS[i] = model;
		SIDES[i] = quads;
		return quads;
	}

	public static boolean write(PoseStack.Pose pose, VertexConsumer out, BlockStateModel model, float r, float g, float b, int light, int overlay) {
		if (!(out instanceof VertexRoom)) return false;
		List<BakedQuad> quads = of(model);
		return quads != NOT_OURS && QuadWriter.write(out, pose, quads, null, ARGB.colorFromFloat(1.0F, Mth.clamp(r, 0.0F, 1.0F), Mth.clamp(g, 0.0F, 1.0F), Mth.clamp(b, 0.0F, 1.0F)), light, overlay);
	}

	private static List<BakedQuad> gather(BlockStateModel model) {
		Class<?> kind = model.getClass();
		if (kind != SingleVariant.class && kind != WeightedVariants.class && kind != MultiPartModel.class) return NOT_OURS;
		List<BakedQuad> quads = new ArrayList<>();
		for (BlockModelPart part : model.collectParts(RandomSource.create(42L))) {
			if (part.getClass() != SimpleModelWrapper.class) return NOT_OURS;
			for (Direction d : Direction.values()) quads.addAll(part.getQuads(d));
			quads.addAll(part.getQuads(null));
		}
		return new PackedQuads(quads);
	}
}
