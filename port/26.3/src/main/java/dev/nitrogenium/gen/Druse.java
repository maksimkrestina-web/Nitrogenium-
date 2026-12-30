package dev.nitrogenium.gen;

import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.synth.Noise;

import java.util.BitSet;
import java.util.Iterator;
import java.util.List;

/**
 * Geodes. The game weighs every block of a box of 33 by 33 by 33 around the middle, each with a noise of its own, and six
 * out of seven turn out to lie outside. Here that is found out beforehand, column by column; the game gets the rest, in its
 * order, and decides about them itself.
 */
public final class Druse {
	/** For tests: the game's own way. */
	public static boolean off;
	/** what sums in another order may differ by, and much more */
	private static final double DOUBT = 1.0E-6;

	private Druse() {
	}

	/** The blocks from one corner to the other that the shell may reach. least: what a block has to come to. */
	public static Iterable<BlockPos> reach(BlockPos a, BlockPos b, List<Pair<BlockPos, Integer>> points, double least, Noise noise, double weight) {
		int x0 = Math.min(a.getX(), b.getX()), y0 = Math.min(a.getY(), b.getY()), z0 = Math.min(a.getZ(), b.getZ());
		int w = Math.max(a.getX(), b.getX()) - x0 + 1, h = Math.max(a.getY(), b.getY()) - y0 + 1, d = Math.max(a.getZ(), b.getZ()) - z0 + 1;
		if (off || w > 128 || h > 128 || d > 128) return BlockPos.betweenClosed(a, b);
		Stack n;
		try {
			n = new Stack(noise);
		} catch (Reader.Unfit e) {
			return BlockPos.betweenClosed(a, b);
		}
		int[] y = new int[h];
		for (int i = 0; i < h; i++) y[i] = y0 + i;
		Stack.Rows rows = n.rows(y, 1.0, 1.0);
		double[] sum = new double[h];
		float[] out = new float[h];
		int count = points.size();
		double[] px = new double[count], pz = new double[count], more = new double[count];
		double[][] up = new double[count][h];
		int c = 0;
		for (Pair<BlockPos, Integer> p : points) {
			px[c] = p.getFirst().getX();
			pz[c] = p.getFirst().getZ();
			more[c] = p.getSecond();
			for (int i = 0; i < h; i++) up[c][i] = (double) (y[i] - p.getFirst().getY()) * (y[i] - p.getFirst().getY());
			c++;
		}
		BitSet hit = new BitSet(w * h * d);
		for (int z = 0; z < d; z++) {
			for (int x = 0; x < w; x++) {
				n.column(x0 + x, z0 + z, rows, out, 0, h);
				for (int i = 0; i < h; i++) sum[i] = out[i] * weight * count;
				for (int k = 0; k < count; k++) {
					double dx = x0 + x - px[k], dz = z0 + z - pz[k], flat = dx * dx + dz * dz + more[k];
					double[] u = up[k];
					for (int i = 0; i < h; i++) sum[i] += 1.0 / Math.sqrt(flat + u[i]);
				}
				for (int i = 0; i < h; i++) if (!(sum[i] < least - DOUBT)) hit.set((z * h + i) * w + x);
			}
		}
		return () -> new Iterator<>() {
			private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
			private int next = hit.nextSetBit(0);

			@Override
			public boolean hasNext() {
				return next >= 0;
			}

			@Override
			public BlockPos next() {
				int i = next;
				next = hit.nextSetBit(i + 1);
				return at.set(x0 + i % w, y0 + i / w % h, z0 + i / w / h);
			}
		};
	}
}
