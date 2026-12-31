package dev.nitrogenium.mesh;

import dev.nitrogenium.anim.Animations;
import dev.nitrogenium.engine.Packer;
import dev.nitrogenium.terrain.TerrainPass;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.MeshBuilder;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.renderer.v1.model.SpriteFinder;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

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
	private final Context context = new Context();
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
		return POSSIBLE && Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS) instanceof TextureAtlas a ? SpriteFinder.get(a) : null;
	}

	private static boolean possible() {
		try {
			return RendererAccess.INSTANCE.hasRenderer();
		} catch (RuntimeException | LinkageError e) {
			return false;
		}
	}

	/** Asks a model for its quads at this place; how many there are now in {@link #quads}. */
	int ask(Look k, BlockAndTintGetter region, BlockPos pos, long seed) {
		count = 0;
		try {
			context.begin(region, pos, k.state, seed);
			context.accept(k.model);
			context.flush();
		} catch (RuntimeException | LinkageError e) {
			throw new Failure(e);
		}
		return count;
	}

	/** What a model writes to. If its quads are gathered, what somebody wants to change about them is done when the change begins or ends. */
	private final class Context implements RenderContext, RenderContext.BakedModelConsumer, Supplier<RandomSource> {
		private final MeshBuilder plain = RendererAccess.INSTANCE.getRenderer().meshBuilder(), changed = RendererAccess.INSTANCE.getRenderer().meshBuilder();
		private final List<QuadTransform> changes = new ArrayList<>();
		/** Null: quads are gathered. */
		private final QuadEmitter straight = straight();
		private final RandomSource random = RandomSource.create();
		private BlockAndTintGetter region;
		private BlockPos pos;
		private BlockState state;
		private long seed;

		private QuadEmitter straight() {
			if (!RendererAccess.INSTANCE.getRenderer().getClass().getName().startsWith("net.fabricmc.fabric.impl.client.indigo.")) return null;
			try {
				return new Straight(q -> {
					for (int i = changes.size() - 1; i >= 0; i--) if (!changes.get(i).transform(q)) return;
					take(q);
				});
			} catch (LinkageError e) {
				return null;
			}
		}

		void begin(BlockAndTintGetter region, BlockPos pos, BlockState state, long seed) {
			this.region = region;
			this.pos = pos;
			this.state = state;
			this.seed = seed;
			changes.clear();
			if (straight == null) plain.build();
		}

		void flush() {
			if (straight != null) return;
			if (changes.isEmpty()) {
				plain.build().forEach(Emitted.this::take);
				return;
			}
			changed.build();
			plain.build().forEach(q -> {
				QuadEmitter to = changed.getEmitter();
				to.copyFrom(q);
				for (int i = changes.size() - 1; i >= 0; i--) if (!changes.get(i).transform(to)) return;
				to.emit();
			});
			changed.build().forEach(Emitted.this::take);
		}

		@Override
		public QuadEmitter getEmitter() {
			if (straight == null) return plain.getEmitter();
			((Straight) straight).clear();
			return straight;
		}

		@Override
		public boolean hasTransform() {
			return !changes.isEmpty();
		}

		@Override
		public void pushTransform(QuadTransform change) {
			flush();
			changes.add(change);
		}

		@Override
		public void popTransform() {
			flush();
			changes.remove(changes.size() - 1);
		}

		@Override
		public boolean isFaceCulled(Direction d) {
			return d != null && covered.test(d);
		}

		@Override
		public BakedModelConsumer bakedModelConsumer() {
			return this;
		}

		@Override
		public void accept(BakedModel model) {
			accept(model, state);
		}

		@Override
		public void accept(BakedModel model, BlockState state) {
			((FabricBakedModel) model).emitBlockQuads(region, state, pos, this, this);
		}

		@Override
		public RandomSource get() {
			random.setSeed(seed);
			return random;
		}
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
		RenderMaterial m = q.material();
		int layer = m.blendMode() == BlendMode.DEFAULT ? -1 : TerrainPass.index(m.blendMode().blockRenderLayer), tint = m.disableColorIndex() ? -1 : q.colorIndex();
		TriState smooth = m.ambientOcclusion();
		int light = m.emissive() ? 0xF000F0 : Math.max(Math.max(q.lightmap(0), q.lightmap(1)), Math.max(q.lightmap(2), q.lightmap(3)));
		key[n++] = tint;
		key[n++] = light;
		key[n++] = q.lightFace().ordinal() | (behind == null ? Part.ALWAYS : behind.ordinal()) << 4 | (layer & 15) << 8 | smooth.ordinal() << 12 | (m.disableDiffuse() ? 0 : 1) << 16;
		int hash = 0;
		for (int i = 0; i < n; i++) hash = (hash ^ key[i]) * 0x9E3779B1 + (hash >>> 15);
		int place = (hash ^ hash >>> 16) & PLACES - 1;
		Quad found = known[place];
		if (found == null || found.hash != hash || !Arrays.equals(found.key, key)) {
			known[place] = found = new Quad(key, hash, side(q, layer, tint, !m.disableDiffuse(), light), behind == null ? Part.ALWAYS : behind.ordinal(), smooth == TriState.DEFAULT ? 0 : smooth == TriState.TRUE ? 1 : -1);
			this.key = new int[KEY];
		}
		if (count == quads.length) quads = Arrays.copyOf(quads, count * 2);
		quads[count++] = found;
	}

	private Side side(QuadView q, int layer, int tint, boolean shaded, int light) {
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
		Side side = new Side(at, uv, q.lightFace().ordinal(), shaded, layer, tint, Math.max(light >> 4 & 15, light >> 20 & 15), sprite == null ? 0L : Animations.mask(sprite));
		side.colors = colors;
		return side;
	}
}
