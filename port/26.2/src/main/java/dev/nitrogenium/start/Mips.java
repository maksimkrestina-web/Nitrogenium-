package dev.nitrogenium.start;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.util.ARGB;
import org.lwjgl.system.MemoryUtil;

import java.util.Arrays;

/**
 * Smaller copies of the pictures of blocks and items. What comes out is the same to the last bit as from the game; only
 * the way there is shorter: no check per point, tables for the arithmetic that depends on a single number, and no
 * sixteen samples where all four corners are full or empty.
 */
public final class Mips {
	private Mips() {
	}

	/** Gives the empty points of a picture the colour of the nearest full one. */
	public static void solidify(NativeImage image) {
		int w = image.getWidth(), h = image.getHeight(), n = w * h;
		long p = image.getPointer();
		int[] color = new int[n], queue = new int[n];
		boolean[] done = new boolean[n];
		int tail = 0;
		for (int x = 0; x < w; x++) {
			for (int y = 0, i = x; y < h; y++, i += w) {
				int c = MemoryUtil.memGetInt(p + i * 4L);
				if (c >>> 24 == 0) continue;
				done[i] = true;
				color[i] = c;
				queue[tail++] = i;
			}
		}
		int full = tail;
		if (full == n) return;
		for (int head = 0; head < tail; head++) {
			int i = queue[head], x = i % w, c = color[i];
			if (x + 1 < w && !done[i + 1]) tail = reach(i + 1, c, color, done, queue, tail);
			if (x > 0 && !done[i - 1]) tail = reach(i - 1, c, color, done, queue, tail);
			if (i + w < n && !done[i + w]) tail = reach(i + w, c, color, done, queue, tail);
			if (i >= w && !done[i - w]) tail = reach(i - w, c, color, done, queue, tail);
		}
		if (full == 0) {
			for (int i = 0; i < n; i++) MemoryUtil.memPutInt(p + i * 4L, 0);
			return;
		}
		for (int k = full; k < tail; k++) MemoryUtil.memPutInt(p + queue[k] * 4L, color[queue[k]] & 0xFFFFFF);
	}

	private static int reach(int i, int c, int[] color, boolean[] done, int[] queue, int tail) {
		done[i] = true;
		color[i] = c;
		queue[tail] = i;
		return tail + 1;
	}

	/** One size smaller. */
	public static NativeImage half(NativeImage from) {
		NativeImage to = new NativeImage(from.getWidth() >> 1, from.getHeight() >> 1, false);
		int w = to.getWidth(), h = to.getHeight();
		long p = from.getPointer(), q = to.getPointer(), line = from.getWidth() * 4L;
		for (int y = 0; y < h; y++) {
			long a = p + 2L * y * line, b = a + line;
			for (int x = 0; x < w; x++, a += 8, b += 8, q += 4) {
				int c0 = MemoryUtil.memGetInt(a), c1 = MemoryUtil.memGetInt(a + 4), c2 = MemoryUtil.memGetInt(b), c3 = MemoryUtil.memGetInt(b + 4);
				// red and blue are treated alike, so their order does not matter; four equal points stay what they are
				MemoryUtil.memPutInt(q, c0 == c1 && c0 == c2 && c0 == c3 && same(c0) ? c0 : ARGB.meanLinear(c0, c1, c2, c3));
			}
		}
		return to;
	}

	/** Whether four points of this colour come out as this colour; the tables of the game do not lead back to every number. */
	private static final class Back {
		static final boolean[] SAME = new boolean[256];

		static {
			for (int i = 0; i < 256; i++) {
				int c = i << 16 | i << 8 | i;
				SAME[i] = (ARGB.meanLinear(c, c, c, c) & 255) == i;
			}
		}
	}

	private static boolean same(int c) {
		return Back.SAME[c & 255] && Back.SAME[c >> 8 & 255] && Back.SAME[c >> 16 & 255];
	}

	/** How much of a picture is left when everything thinner than {@code limit} is cut away. */
	public static float coverage(int[] alpha, int w, int h, float limit, float scale) {
		float[] by = new float[256];
		for (int i = 0; i < 256; i++) by[i] = Math.clamp(i / 255.0F * scale, 0.0F, 1.0F);
		float low = limit * 0.999F, high = limit * 1.001F, sum = 0.0F;
		for (int y = 0; y < h - 1; y++) {
			int i = y * w;
			float n = by[alpha[i]], p = by[alpha[i + w]];
			for (int x = 0; x < w - 1; x++) {
				float o = by[alpha[i + x + 1]], q = by[alpha[i + w + x + 1]];
				if (n > high && o > high && p > high && q > high) sum += 1.0F;
				else if (!(n < low && o < low && p < low && q < low)) sum += samples(n, o, p, q, limit) / 16.0F;
				n = o;
				p = q;
			}
		}
		return sum / ((w - 1) * (h - 1));
	}

	private static float samples(float n, float o, float p, float q, float limit) {
		float r = 0.0F;
		for (int s = 0; s < 4; s++) {
			float t = (s + 0.5F) / 4.0F;
			for (int u = 0; u < 4; u++) {
				float v = (u + 0.5F) / 4.0F;
				float w = n * (1.0F - v) * (1.0F - t) + o * v * (1.0F - t) + p * (1.0F - v) * t + q * v * t;
				if (w > limit) r++;
			}
		}
		return r;
	}

	public static int[] alpha(NativeImage image) {
		int[] a = new int[image.getWidth() * image.getHeight()];
		long p = image.getPointer();
		for (int i = 0; i < a.length; i++) a[i] = MemoryUtil.memGetInt(p + i * 4L) >>> 24;
		return a;
	}

	/** Makes a small picture thicker or thinner until as much of it is left as of the large one. */
	public static void cover(NativeImage image, float wanted, float limit, float more) {
		int[] alpha = alpha(image);
		int w = image.getWidth(), h = image.getHeight();
		float low = 0.0F, high = 4.0F, scale = 1.0F, best = 1.0F, off = Float.MAX_VALUE;
		for (int i = 0; i < 5; i++) {
			float now = coverage(alpha, w, h, limit, scale), d = Math.abs(now - wanted);
			if (d < off) {
				off = d;
				best = scale;
			}
			if (now < wanted) low = scale;
			else if (now > wanted) high = scale;
			else break;
			scale = (low + high) * 0.5F;
		}
		int[] to = new int[256];
		Arrays.fill(to, -1);
		long p = image.getPointer();
		for (int i = 0; i < alpha.length; i++) {
			int a = alpha[i];
			if (to[a] < 0) to[a] = ARGB.color(Math.clamp(a / 255.0F * best + more + 0.025F, 0.0F, 1.0F), 0) >>> 24;
			MemoryUtil.memPutInt(p + i * 4L, to[a] << 24 | MemoryUtil.memGetInt(p + i * 4L) & 0xFFFFFF);
		}
	}
}
