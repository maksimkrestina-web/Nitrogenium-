package dev.nitrogenium.start;

import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.SpaceProvider;
import it.unimi.dsi.fastutil.ints.AbstractIntSet;
import it.unimi.dsi.fastutil.ints.IntIterator;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.gui.font.AllMissingGlyphProvider;
import net.minecraft.client.gui.font.providers.BitmapProvider;
import net.minecraft.client.gui.font.providers.UnihexProvider;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * Letters. For every font the game fetches each of a hundred and thirty thousand letters twice before the title shows:
 * once in case one has to be loaded, once to sort them by width for the scrambled text of enchanting tables. Pictures
 * and the large hex font have all their letters at hand, and the widths can wait until something is scrambled.
 */
public final class Fonts {
	private Fonts() {
	}

	/** Whether asking for a letter only looks it up. */
	public static boolean atHand(GlyphProvider p) {
		return p instanceof BitmapProvider || p instanceof UnihexProvider || p instanceof SpaceProvider || p instanceof AllMissingGlyphProvider;
	}

	/** Those that give at least one letter, the first in the row comes first. */
	public static List<GlyphProvider> used(List<GlyphProvider> row) {
		List<IntSet> has = new ArrayList<>();
		int last = -1;
		for (GlyphProvider p : row) {
			IntSet s = p.getSupportedGlyphs();
			if (s.iterator().hasNext()) last = has.size();
			has.add(s);
		}
		BitSet taken = new BitSet();
		List<GlyphProvider> used = new ArrayList<>();
		for (int i = 0; i <= last; i++) {
			boolean any = false;
			for (IntIterator it = has.get(i).iterator(); it.hasNext(); ) {
				int c = it.nextInt();
				if (taken.get(c)) continue;
				any = true;
				if (i == last) break;
				taken.set(c);
			}
			if (any) used.add(row.get(i));
		}
		return used;
	}

	/** The letters a table has, looked up in the table itself. */
	public static final class Codes extends AbstractIntSet {
		private final Object[][] blocks;
		private final Object[] empty;
		private int size = -1;

		public Codes(Object[][] blocks, Object[] empty) {
			this.blocks = blocks;
			this.empty = empty;
		}

		@Override
		public boolean contains(int c) {
			return c >= 0 && c >> 8 < blocks.length && blocks[c >> 8][c & 255] != null;
		}

		@Override
		public int size() {
			if (size < 0) {
				int n = 0;
				for (Object[] b : blocks) if (b != empty) for (Object o : b) if (o != null) n++;
				size = n;
			}
			return size;
		}

		@Override
		public IntIterator iterator() {
			return new IntIterator() {
				private int next = after(-1);

				private int after(int c) {
					for (c++; c >> 8 < blocks.length; c++) {
						Object[] b = blocks[c >> 8];
						if (b == empty) c |= 255;
						else if (b[c & 255] != null) return c;
					}
					return -1;
				}

				@Override
				public boolean hasNext() {
					return next >= 0;
				}

				@Override
				public int nextInt() {
					int c = next;
					if (c < 0) throw new NoSuchElementException();
					next = after(c);
					return c;
				}
			};
		}
	}
}
