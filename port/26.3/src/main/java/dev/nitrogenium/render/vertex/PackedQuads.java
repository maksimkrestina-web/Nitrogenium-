package dev.nitrogenium.render.vertex;

import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import org.joml.Vector3fc;

import java.util.AbstractList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.RandomAccess;
import java.util.Set;

/**
 * The sides of an item as the game keeps them, and once they have been drawn a few times the same in rows of numbers:
 * places, corners of the picture, and which way a side looks.
 */
public final class PackedQuads extends AbstractList<BakedQuad> implements RandomAccess {
	/** Drawn so often before the rows are worth their memory: the inventory draws most things once. */
	private static final int SOON = 8;
	private static final float FLAT = 1e-5F;
	private final List<BakedQuad> quads;
	private int drawn;
	/** Three numbers per corner. */
	float[] place;
	/** One per corner, as it lies in the buffer. */
	long[] picture;
	/** Direction of each side, and the same or -1 if the side does not lie across an axis or shows its back that way. */
	byte[] side, across;
	/** Where on its axis a side lies. */
	float[] depth;
	int[] tint;
	byte[] glow;
	TextureAtlasSprite[] sprites;
	/** Directions that occur, one bit each. */
	int sides;
	/** No side has a colour or a glow of its own. */
	boolean plain;
	private RenderType type;

	public PackedQuads(List<BakedQuad> quads) {
		this.quads = quads;
	}

	@Override
	public BakedQuad get(int i) {
		return quads.get(i);
	}

	@Override
	public int size() {
		return quads.size();
	}

	/** What all sides are drawn with, if it is the same for all of them. Known as soon as they are {@link #ready}. */
	public RenderType type() {
		return type;
	}

	private static final PackedQuads[] KNOWN = new PackedQuads[1 << 11];

	/** The same sides as before, if this very list came before. */
	public static PackedQuads of(List<BakedQuad> quads) {
		if (quads instanceof PackedQuads p) return p;
		int h = System.identityHashCode(quads), i = (h ^ h >>> 11) & KNOWN.length - 1;
		PackedQuads p = KNOWN[i];
		if (p == null || p.quads != quads) KNOWN[i] = p = new PackedQuads(quads);
		return p;
	}

	/** Whether the rows are there. */
	public boolean ready() {
		if (place != null) return true;
		if (++drawn < SOON) return false;
		pack();
		return true;
	}

	private void pack() {
		int n = quads.size();
		float[] at = new float[n * 12];
		picture = new long[n * 4];
		side = new byte[n];
		across = new byte[n];
		depth = new float[n];
		tint = new int[n];
		glow = new byte[n];
		plain = true;
		type = n == 0 ? null : quads.get(0).materialInfo().itemRenderType();
		sides = 0;
		Set<TextureAtlasSprite> all = new LinkedHashSet<>();
		for (int q = 0; q < n; q++) {
			BakedQuad quad = quads.get(q);
			for (int c = 0; c < 4; c++) {
				Vector3fc v = quad.position(c);
				at[q * 12 + c * 3] = v.x();
				at[q * 12 + c * 3 + 1] = v.y();
				at[q * 12 + c * 3 + 2] = v.z();
				long uv = quad.packedUV(c);
				picture[q * 4 + c] = Float.floatToRawIntBits(UVPair.unpackU(uv)) & 0xFFFFFFFFL | (long) Float.floatToRawIntBits(UVPair.unpackV(uv)) << 32;
			}
			Direction d = quad.direction();
			side[q] = (byte) d.ordinal();
			sides |= 1 << d.ordinal();
			across[q] = across(at, q * 12, d) ? side[q] : -1;
			depth[q] = at[q * 12 + d.getAxis().ordinal()];
			BakedQuad.MaterialInfo material = quad.materialInfo();
			if (material.itemRenderType() != type) type = null;
			tint[q] = material.tintIndex();
			glow[q] = (byte) material.lightEmission();
			plain &= tint[q] == -1 && glow[q] == 0;
			all.add(material.sprite());
		}
		sprites = all.toArray(new TextureAtlasSprite[0]);
		place = at;
	}

	/** Whether the side is flat across the axis of its direction and its front, by the order of its corners, looks that way. */
	private static boolean across(float[] at, int i, Direction d) {
		int a = d.getAxis().ordinal(), b = (a + 1) % 3, c = (a + 2) % 3;
		for (int k = 1; k < 4; k++) if (Math.abs(at[i + k * 3 + a] - at[i + a]) > FLAT) return false;
		float twice = 0F;
		for (int k = 0; k < 4; k++) {
			int l = (k + 1) % 4;
			twice += at[i + k * 3 + b] * at[i + l * 3 + c] - at[i + l * 3 + b] * at[i + k * 3 + c];
		}
		return twice * d.getAxisDirection().getStep() > 0F;
	}
}
