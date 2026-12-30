package dev.nitrogenium.render.vertex;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;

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
	TextureAtlasSprite[] sprites;
	/** Directions that occur, one bit each. */
	int sides;
	/** No picture has half see-through points. */
	boolean solid;
	/** No side has a colour of its own. */
	boolean plain;

	/** Numbers of the colours that sides ask for, one bit each; -1 if there are more than the game ever has. */
	public final int colours;

	public PackedQuads(List<BakedQuad> quads) {
		this.quads = quads;
		int all = 0;
		for (BakedQuad q : quads) {
			int t = q.getTintIndex();
			if (t != -1) all |= t >= 0 && t < 31 ? 1 << t : -1;
		}
		colours = all;
	}

	@Override
	public BakedQuad get(int i) {
		return quads.get(i);
	}

	@Override
	public int size() {
		return quads.size();
	}

	private static final PackedQuads[] KNOWN = new PackedQuads[1 << 11];

	/** The same sides as before, if this very list came before: models here give out the same lists every time. */
	public static PackedQuads of(List<BakedQuad> quads) {
		if (quads instanceof PackedQuads p) return p;
		int h = System.identityHashCode(quads), i = (h ^ h >>> 11) & KNOWN.length - 1;
		PackedQuads p = KNOWN[i];
		if (p == null || p.quads != quads) KNOWN[i] = p = new PackedQuads(quads);
		return p;
	}

	/** Whether the rows are there. */
	boolean ready() {
		if (place != null) return true;
		if (++drawn < SOON) return false;
		// other mods may keep more in a side than the game does
		for (BakedQuad q : quads) if (q.getVertices().length != 32) return false;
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
		solid = plain = true;
		sides = 0;
		Set<TextureAtlasSprite> all = new LinkedHashSet<>();
		for (int q = 0; q < n; q++) {
			BakedQuad quad = quads.get(q);
			for (int c = 0; c < 4; c++) {
				int[] from = quad.getVertices();
				for (int i = 0; i < 3; i++) at[q * 12 + c * 3 + i] = Float.intBitsToFloat(from[c * 8 + i]);
				picture[q * 4 + c] = from[c * 8 + 4] & 0xFFFFFFFFL | (long) from[c * 8 + 5] << 32;
			}
			Direction d = quad.getDirection();
			side[q] = (byte) d.ordinal();
			sides |= 1 << d.ordinal();
			across[q] = across(at, q * 12, d) ? side[q] : -1;
			depth[q] = at[q * 12 + d.getAxis().ordinal()];
			tint[q] = quad.getTintIndex();
			plain &= tint[q] == -1;
			if (all.add(quad.getSprite())) solid &= ((SolidSprite) quad.getSprite().contents()).nitrogenium$solid();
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
