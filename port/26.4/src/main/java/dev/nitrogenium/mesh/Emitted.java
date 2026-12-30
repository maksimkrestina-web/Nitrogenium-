package dev.nitrogenium.mesh;

import dev.nitrogenium.anim.Animations;
import dev.nitrogenium.engine.Packer;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableMesh;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.client.renderer.v1.model.FabricBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.sprite.SpriteFinder;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;

import java.util.Arrays;
import java.util.function.Predicate;

/**
 * Quads of the models that belong to other mods: connected textures, glowing parts, blocks that look different at every place.
 * They come through the rendering API of the loader. There are only so many different ones, so each is prepared once and found
 * again by its numbers. One for a {@link Mesher}.
 */
final class Emitted {
	/** Whether the API is there and somebody stands behind it. */
	static final boolean POSSIBLE = possible();
	private static final int PLACES = 1 << 13, KEY = 26;

	/** One quad as it came. */
	static final class Quad {
		private final int[] key;
		private final int hash;
		final Side side;
		/** The neighbour that can hide it, {@link Part#ALWAYS} for none. */
		final int behind;
		/** Shaded by the blocks around: 1 yes, 0 as usual for the block, -1 no. */
		final int smooth;

		Quad(int[] key, int hash, Side side, int behind, int smooth) {
			this.key = key;
			this.hash = hash;
			this.side = side;
			this.behind = behind;
			this.smooth = smooth;
		}
	}

	/** The other mod's model did not do it. */
	static final class Failure extends RuntimeException {
		Failure(Throwable why) {
			super(null, why, false, false);
		}
	}

	/** What the block at hand is drawn with. */
	Quad[] quads = new Quad[16];
	private int count;
	private final MutableMesh mesh = Renderer.get().mutableMesh();
	private final Predicate<Direction> covered;
	private final SpriteFinder sprites;
	private final Quad[] known = new Quad[PLACES];
	private int[] key = new int[KEY];

	Emitted(Object sprites, Predicate<Direction> covered) {
		this.sprites = (SpriteFinder) sprites;
		this.covered = covered;
	}

	/** Render thread: tells to which texture a quad belongs. */
	static Object sprites() {
		return POSSIBLE && Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS) instanceof TextureAtlas a ? a.spriteFinder() : null;
	}

	private static boolean possible() {
		try {
			return Renderer.get() != null;
		} catch (RuntimeException | LinkageError e) {
			return false;
		}
	}

	/** Asks a model for its quads at this place; how many there are now in {@link #quads}. */
	int ask(Look k, BlockAndTintGetter region, BlockPos pos, RandomSource random) {
		count = 0;
		try {
			mesh.clear();
			((FabricBlockStateModel) k.model).emitQuads(mesh.emitter(), region, pos, k.state, random, d -> d != null && covered.test(d));
			mesh.forEach(this::take);
		} catch (RuntimeException | LinkageError e) {
			throw new Failure(e);
		}
		return count;
	}

	private void take(QuadView q) {
		Direction behind = q.cullFace();
		if (behind != null && covered.test(behind)) return;
		int[] key = this.key;
		int n = 0;
		for (int v = 0; v < 4; v++) {
			key[n++] = Float.floatToRawIntBits(q.x(v));
			key[n++] = Float.floatToRawIntBits(q.y(v));
			key[n++] = Float.floatToRawIntBits(q.z(v));
			key[n++] = Packer.texture(q.u(v)) | Packer.texture(q.v(v)) << 16;
			key[n++] = q.color(v);
		}
		ChunkSectionLayer layer = q.chunkLayer();
		TriState smooth = q.ambientOcclusion();
		int light = q.emissive() ? 0xF000F0 : Math.max(Math.max(q.lightmap(0), q.lightmap(1)), Math.max(q.lightmap(2), q.lightmap(3)));
		key[n++] = q.tintIndex();
		key[n++] = light;
		key[n++] = q.lightFace().ordinal() | (behind == null ? Part.ALWAYS : behind.ordinal()) << 4 | (layer == null ? 15 : layer.ordinal()) << 8 | smooth.ordinal() << 12 | shade(q) << 16;
		int hash = 0;
		for (int i = 0; i < n; i++) hash = (hash ^ key[i]) * 0x9E3779B1 + (hash >>> 15);
		int place = (hash ^ hash >>> 16) & PLACES - 1;
		Quad found = known[place];
		if (found == null || found.hash != hash || !Arrays.equals(found.key, key)) {
			known[place] = found = new Quad(key, hash, side(q, layer == null ? 0 : layer.ordinal(), light), behind == null ? Part.ALWAYS : behind.ordinal(), smooth == TriState.DEFAULT ? 0 : smooth == TriState.TRUE ? 1 : -1);
			this.key = new int[KEY];
		}
		if (count == quads.length) quads = Arrays.copyOf(quads, count * 2);
		quads[count++] = found;
	}

	/** The direction whose shade it takes. */
	private static int shade(QuadView q) {
		Direction d = q.shadeDirectionOverride();
		return (d == null ? q.lightFace() : d).ordinal();
	}

	private Side side(QuadView q, int layer, int light) {
		float[] at = new float[12];
		int[] uv = new int[4];
		int[] colors = null;
		for (int v = 0; v < 4; v++) {
			at[v * 3] = q.x(v);
			at[v * 3 + 1] = q.y(v);
			at[v * 3 + 2] = q.z(v);
			uv[v] = Packer.texture(q.u(v)) | Packer.texture(q.v(v)) << 16;
			for (int i = v * 3; i < v * 3 + 3; i++) if (!(at[i] > -7f && at[i] < 8f)) throw new IllegalArgumentException("a very large model");
			if ((q.color(v) & 0xFFFFFF) != 0xFFFFFF) {
				if (colors == null) colors = new int[]{-1, -1, -1, -1};
				colors[v] = q.color(v) | 0xFF000000;
			}
		}
		TextureAtlasSprite sprite = sprites == null ? null : sprites.find(q);
		Side side = new Side(at, uv, q.lightFace().ordinal(), shade(q), layer, q.tintIndex(), Math.max(light >> 4 & 15, light >> 20 & 15), sprite == null ? 0L : Animations.mask(sprite));
		side.colors = colors;
		return side;
	}
}
