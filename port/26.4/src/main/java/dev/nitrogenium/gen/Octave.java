package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import net.minecraft.world.level.levelgen.synth.SmearedPerlinNoise;

/**
 * One octave of the game's gradient noise, asked for a whole column of heights at a time. The hashes of a lattice cell
 * and the parts of the slopes that hang on x and z stay the same while y stays in the cell, so they are worked out once
 * per cell instead of once per point; every sum and product that is left is done in the game's order.
 */
final class Octave {
	private static final float[] GX = {1, -1, 1, -1, 1, -1, 1, -1, 0, 0, 0, 0, 1, 0, -1, 0};
	private static final float[] GY = {1, 1, -1, -1, 0, 0, 0, 0, 1, -1, 1, -1, 1, -1, 1, -1};
	private static final float[] GZ = {0, 0, 0, 0, 1, 1, -1, -1, 1, 1, -1, -1, 0, 1, 0, -1};
	private final byte[] p;
	private final double xo, zo;
	final double yo;
	/** steps in which the old terrain noise looks at its slopes; 0 for any other */
	final double smear;

	Octave(PerlinNoise n) {
		p = n.perms;
		xo = n.offsetX;
		yo = n.offsetY;
		zo = n.offsetZ;
		smear = n instanceof SmearedPerlinNoise s ? s.fudgeYScale : 0.0;
	}

	/** sum[i] += amp * noise for the heights [from, to); x and z are scaled and wrapped, without the octave's origin. */
	void add(double x, double z, Lattice l, float[] sum, int from, int to, float amp) {
		x += xo;
		z += zo;
		byte[] p = this.p;
		int cx = Num.floor(x), cz = Num.floor(z);
		float fx = (float) (x - cx), fz = (float) (z - cz), fx1 = fx - 1.0F, fz1 = fz - 1.0F, u = Num.smooth(fx), w = Num.smooth(fz);
		int pa = p[cx & 255] & 255, pb = p[cx + 1 & 255] & 255;
		int[] cell = l.cell;
		float[] at = l.at, weight = l.weight;
		int i = from;
		while (i < to) {
			int cy = cell[i];
			int aa = p[pa + cy & 255] + cz, ab = p[pa + cy + 1 & 255] + cz, ba = p[pb + cy & 255] + cz, bb = p[pb + cy + 1 & 255] + cz;
			int g = p[aa & 255] & 15;
			float a0 = GX[g] * fx + GZ[g] * fz, b0 = GY[g];
			g = p[ba & 255] & 15;
			float a1 = GX[g] * fx1 + GZ[g] * fz, b1 = GY[g];
			g = p[ab & 255] & 15;
			float a2 = GX[g] * fx + GZ[g] * fz, b2 = GY[g];
			g = p[bb & 255] & 15;
			float a3 = GX[g] * fx1 + GZ[g] * fz, b3 = GY[g];
			g = p[aa + 1 & 255] & 15;
			float a4 = GX[g] * fx + GZ[g] * fz1, b4 = GY[g];
			g = p[ba + 1 & 255] & 15;
			float a5 = GX[g] * fx1 + GZ[g] * fz1, b5 = GY[g];
			g = p[ab + 1 & 255] & 15;
			float a6 = GX[g] * fx + GZ[g] * fz1, b6 = GY[g];
			g = p[bb + 1 & 255] & 15;
			float a7 = GX[g] * fx1 + GZ[g] * fz1, b7 = GY[g];
			do {
				float y = at[i], y1 = y - 1.0F, v = weight[i];
				float d0 = a0 + b0 * y, d1 = a1 + b1 * y, d2 = a2 + b2 * y1, d3 = a3 + b3 * y1;
				float d4 = a4 + b4 * y, d5 = a5 + b5 * y, d6 = a6 + b6 * y1, d7 = a7 + b7 * y1;
				float e0 = d0 + u * (d1 - d0), e1 = d2 + u * (d3 - d2), e2 = d4 + u * (d5 - d4), e3 = d6 + u * (d7 - d6);
				float f0 = e0 + v * (e1 - e0), f1 = e2 + v * (e3 - e2);
				sum[i] += amp * (f0 + w * (f1 - f0));
			} while (++i < to && cell[i] == cy);
		}
	}

	/** The noise at one point; the coordinates are scaled, not wrapped. */
	float at(double x, double y, double z) {
		double h = y;
		x = Num.wrap(x) + xo;
		y = Num.wrap(y) + yo;
		z = Num.wrap(z) + zo;
		byte[] p = this.p;
		int cx = Num.floor(x), cy = Num.floor(y), cz = Num.floor(z);
		double ry = y - cy;
		float fx = (float) (x - cx), real = (float) ry, fy = smear == 0.0 ? real : (float) (ry - Lattice.smear(h, ry, smear)), fz = (float) (z - cz);
		float fx1 = fx - 1.0F, fy1 = fy - 1.0F, fz1 = fz - 1.0F;
		int pa = p[cx & 255], pb = p[cx + 1 & 255];
		int aa = p[pa + cy & 255] + cz, ab = p[pa + cy + 1 & 255] + cz, ba = p[pb + cy & 255] + cz, bb = p[pb + cy + 1 & 255] + cz;
		int g = p[aa & 255] & 15;
		float d0 = GX[g] * fx + GY[g] * fy + GZ[g] * fz;
		g = p[ba & 255] & 15;
		float d1 = GX[g] * fx1 + GY[g] * fy + GZ[g] * fz;
		g = p[ab & 255] & 15;
		float d2 = GX[g] * fx + GY[g] * fy1 + GZ[g] * fz;
		g = p[bb & 255] & 15;
		float d3 = GX[g] * fx1 + GY[g] * fy1 + GZ[g] * fz;
		g = p[aa + 1 & 255] & 15;
		float d4 = GX[g] * fx + GY[g] * fy + GZ[g] * fz1;
		g = p[ba + 1 & 255] & 15;
		float d5 = GX[g] * fx1 + GY[g] * fy + GZ[g] * fz1;
		g = p[ab + 1 & 255] & 15;
		float d6 = GX[g] * fx + GY[g] * fy1 + GZ[g] * fz1;
		g = p[bb + 1 & 255] & 15;
		float d7 = GX[g] * fx1 + GY[g] * fy1 + GZ[g] * fz1;
		float u = Num.smooth(fx), v = Num.smooth(real), w = Num.smooth(fz);
		float e0 = d0 + u * (d1 - d0), e1 = d2 + u * (d3 - d2), e2 = d4 + u * (d5 - d4), e3 = d6 + u * (d7 - d6);
		float f0 = e0 + v * (e1 - e0), f1 = e2 + v * (e3 - e2);
		return f0 + w * (f1 - f0);
	}
}
