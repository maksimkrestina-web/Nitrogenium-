package dev.nitrogenium.disk;

import net.minecraft.util.BitStorage;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.chunk.HashMapPalette;
import net.minecraft.world.level.chunk.LinearPalette;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.SingleValuePalette;

import java.util.Arrays;
import java.util.List;

/**
 * A section of a chunk on its way to the disk. The game unpacks the 4096 blocks into numbers, looks every one of them
 * up in a map and packs them again; but nearly always all blocks of the palette are still there, and then the section
 * can be written the way it lies in memory. Only if some have gone are the numbers written anew, through a table.
 */
public final class Packer {
	/** The blocks by number, and the numbers; null: the section is all of one block. */
	public record Packed(List<Object> names, long[] data, int bits) {
	}

	private static final ThreadLocal<byte[]> TABLE = ThreadLocal.withInitial(() -> new byte[256]);

	private Packer() {
	}

	/** How many bits a number takes in the file; the same in every version of the game. */
	private static int bits(int size, int names) {
		int b = names <= 1 ? 0 : 32 - Integer.numberOfLeadingZeros(names - 1);
		return size == 4096 && b > 0 && b < 4 ? 4 : b;
	}

	/** Null: a kind of section this does not know. */
	public static Packed pack(BitStorage from, Palette<?> palette) {
		int size = from.getSize();
		if (size != 4096 && size != 64) return null;
		if (palette instanceof SingleValuePalette<?>) return new Packed(List.of(palette.valueFor(0)), null, 0);
		int bits = from.getBits(), known = palette.getSize();
		if (!(from instanceof SimpleBitStorage) || !(palette instanceof LinearPalette<?> || palette instanceof HashMapPalette<?>) || bits > 8 || known > 1 << bits) return null;
		byte[] table = TABLE.get();
		Arrays.fill(table, 0, 1 << bits, (byte) 0);
		long[] raw = from.getRaw();
		int each = 64 / bits, mask = (1 << bits) - 1, left = size;
		for (long v : raw) for (int k = Math.min(each, left), i = left -= k; k > 0; k--, v >>>= bits) table[(int) v & mask] = 1;
		int used = 0;
		for (int i = 0; i <= mask; i++) {
			if (table[i] == 0) continue;
			if (i >= known) return null;
			used++;
		}
		Object[] names = new Object[used];
		int to = bits(size, used);
		if (used == known && to == bits) {
			for (int i = 0; i < used; i++) names[i] = palette.valueFor(i);
			return new Packed(Arrays.asList(names), raw, bits);
		}
		for (int i = 0, n = 0; i < known; i++) {
			if (table[i] == 0) continue;
			names[n] = palette.valueFor(i);
			table[i] = (byte) n++;
		}
		if (used == 1) return new Packed(Arrays.asList(names), null, 0);
		int per = 64 / to, at = 0, shift = 0;
		long[] out = new long[(size + per - 1) / per];
		long w = 0;
		left = size;
		for (long v : raw) {
			int k = Math.min(each, left);
			left -= k;
			for (; k > 0; k--, v >>>= bits) {
				w |= (long) (table[(int) v & mask] & 255) << shift;
				shift += to;
				if (shift + to > 64) {
					out[at++] = w;
					w = 0;
					shift = 0;
				}
			}
		}
		if (shift > 0) out[at] = w;
		return new Packed(Arrays.asList(names), out, to);
	}
}
