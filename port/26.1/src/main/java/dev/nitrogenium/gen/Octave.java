package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.synth.ImprovedNoise;

/**
 * One octave of the game's gradient noise, asked for a whole column of heights at a time. The hashes of a lattice cell
 * and the parts of the slopes that hang on x and z stay the same while y stays in the cell, so they are worked out once
 * per cell instead of once per point; every sum and product that is left is done in the game's order.
 */
final class Octave {
	private static final double[] GX = {1, -1, 1, -1, 1, -1, 1, -1, 0, 0, 0, 0, 1, 0, -1, 0};
	private static final double[] GY = {1, 1, -1, -1, 0, 0, 0, 0, 1, -1, 1, -1, 1, -1, 1, -1};
	private static final double[] GZ = {0, 0, 0, 0, 1, 1, -1, -1, 1, 1, -1, -1, 0, 1, 0, -1};
	final byte[] p;
	final double xo, yo, zo;

	Octave(ImprovedNoise n) {
		p = n.p;
		xo = n.xo;
		yo = n.yo;
		zo = n.zo;
	}

	/** sum[i] += amp * noise * val for the heights [from, to); x and z are scaled and wrapped, without the octave's origin. */
	void add(double x, double z, Lattice l, double[] sum, int from, int to, double amp, double val) {
		x += xo;
		z += zo;
		byte[] p = this.p;
		int cx = Num.floor(x), cz = Num.floor(z);
		double fx = x - cx, fz = z - cz, fx1 = fx - 1.0, fz1 = fz - 1.0, u = Num.smooth(fx), w = Num.smooth(fz);
		int pa = p[cx & 255] & 255, pb = p[cx + 1 & 255] & 255;
		int[] cell = l.cell;
		double[] at = l.at, weight = l.weight;
		int i = from;
		while (i < to) {
			int cy = cell[i];
			int aa = p[pa + cy & 255] + cz, ab = p[pa + cy + 1 & 255] + cz, ba = p[pb + cy & 255] + cz, bb = p[pb + cy + 1 & 255] + cz;
			int g = p[aa & 255] & 15;
			double a0 = GX[g] * fx, b0 = GY[g], c0 = GZ[g] * fz;
			g = p[ba & 255] & 15;
			double a1 = GX[g] * fx1, b1 = GY[g], c1 = GZ[g] * fz;
			g = p[ab & 255] & 15;
			double a2 = GX[g] * fx, b2 = GY[g], c2 = GZ[g] * fz;
			g = p[bb & 255] & 15;
			double a3 = GX[g] * fx1, b3 = GY[g], c3 = GZ[g] * fz;
			g = p[aa + 1 & 255] & 15;
			double a4 = GX[g] * fx, b4 = GY[g], c4 = GZ[g] * fz1;
			g = p[ba + 1 & 255] & 15;
			double a5 = GX[g] * fx1, b5 = GY[g], c5 = GZ[g] * fz1;
			g = p[ab + 1 & 255] & 15;
			double a6 = GX[g] * fx, b6 = GY[g], c6 = GZ[g] * fz1;
			g = p[bb + 1 & 255] & 15;
			double a7 = GX[g] * fx1, b7 = GY[g], c7 = GZ[g] * fz1;
			do {
				double y = at[i], y1 = y - 1.0, v = weight[i];
				double d0 = a0 + b0 * y + c0, d1 = a1 + b1 * y + c1, d2 = a2 + b2 * y1 + c2, d3 = a3 + b3 * y1 + c3;
				double d4 = a4 + b4 * y + c4, d5 = a5 + b5 * y + c5, d6 = a6 + b6 * y1 + c6, d7 = a7 + b7 * y1 + c7;
				double e0 = d0 + u * (d1 - d0), e1 = d2 + u * (d3 - d2), e2 = d4 + u * (d5 - d4), e3 = d6 + u * (d7 - d6);
				double f0 = e0 + v * (e1 - e0), f1 = e2 + v * (e3 - e2);
				sum[i] += amp * (f0 + w * (f1 - f0)) * val;
			} while (++i < to && cell[i] == cy);
		}
	}

	/** The noise at one point; the coordinates are scaled and wrapped. */
	double at(double x, double y, double z) {
		x += xo;
		y += yo;
		z += zo;
		byte[] p = this.p;
		int cx = Num.floor(x), cy = Num.floor(y), cz = Num.floor(z);
		double fx = x - cx, fy = y - cy, fz = z - cz, fx1 = fx - 1.0, fy1 = fy - 1.0, fz1 = fz - 1.0;
		int pa = p[cx & 255], pb = p[cx + 1 & 255];
		int aa = p[pa + cy & 255] + cz, ab = p[pa + cy + 1 & 255] + cz, ba = p[pb + cy & 255] + cz, bb = p[pb + cy + 1 & 255] + cz;
		int g = p[aa & 255] & 15;
		double d0 = GX[g] * fx + GY[g] * fy + GZ[g] * fz;
		g = p[ba & 255] & 15;
		double d1 = GX[g] * fx1 + GY[g] * fy + GZ[g] * fz;
		g = p[ab & 255] & 15;
		double d2 = GX[g] * fx + GY[g] * fy1 + GZ[g] * fz;
		g = p[bb & 255] & 15;
		double d3 = GX[g] * fx1 + GY[g] * fy1 + GZ[g] * fz;
		g = p[aa + 1 & 255] & 15;
		double d4 = GX[g] * fx + GY[g] * fy + GZ[g] * fz1;
		g = p[ba + 1 & 255] & 15;
		double d5 = GX[g] * fx1 + GY[g] * fy + GZ[g] * fz1;
		g = p[ab + 1 & 255] & 15;
		double d6 = GX[g] * fx + GY[g] * fy1 + GZ[g] * fz1;
		g = p[bb + 1 & 255] & 15;
		double d7 = GX[g] * fx1 + GY[g] * fy1 + GZ[g] * fz1;
		double u = Num.smooth(fx), v = Num.smooth(fy), w = Num.smooth(fz);
		double e0 = d0 + u * (d1 - d0), e1 = d2 + u * (d3 - d2), e2 = d4 + u * (d5 - d4), e3 = d6 + u * (d7 - d6);
		double f0 = e0 + v * (e1 - e0), f1 = e2 + v * (e3 - e2);
		return f0 + w * (f1 - f0);
	}
}
