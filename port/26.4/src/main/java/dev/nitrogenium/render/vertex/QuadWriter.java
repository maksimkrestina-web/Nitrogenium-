package dev.nitrogenium.render.vertex;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.nitrogenium.anim.Animations;
import dev.nitrogenium.render.light.EntityCapture;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteOrder;

/** Items and blocks held, dropped, framed or carried: a side of the model goes into the vertex buffer in one piece. */
public final class QuadWriter {
	private static final boolean POSSIBLE = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;

	/** For the tests: the game writes everything itself, so that both pictures can be laid on each other. */
	public static boolean gamesWay;

	private QuadWriter() {
	}

	private static final Vector3f DIRECTION = new Vector3f();
	private static final int[] NORMAL = new int[6];
	private static final Direction[] SIDES = Direction.values();

	/** The eye can be so far from where the world is drawn from while the player walks (the picture sways). */
	private static final float SWAY = 0.15F;
	private static int[] picked = new int[256];
	private static boolean backs = true;

	/** Whether the sides written next are drawn from behind too. The game's own types for items and blocks do not draw backs. */
	public static void backs(boolean shown) {
		backs = shown;
	}

	private static void normal(PoseStack.Pose pose, int d) {
		Vector3f v = pose.transformNormal(SIDES[d].getUnitVec3f(), DIRECTION);
		NORMAL[d] = Shape.pack(v.x * 127f, v.y * 127f, v.z * 127f);
	}

	/**
	 * All sides of an item from its rows; sides that show the eye their back are not written if nobody would draw them.
	 *
	 * @param tints colours by number
	 * @return false if the game has to do it
	 */
	public static boolean write(VertexConsumer out, PoseStack.Pose pose, PackedQuads from, int[] tints, int light, int overlay) {
		if (!POSSIBLE || gamesWay || !(out instanceof VertexRoom room) || !room.nitrogenium$takes(DefaultVertexFormat.ENTITY)) return false;
		Matrix4f m = pose.pose();
		float m00 = m.m00(), m01 = m.m01(), m02 = m.m02(), m10 = m.m10(), m11 = m.m11(), m12 = m.m12(), m20 = m.m20(), m21 = m.m21(), m22 = m.m22(), m30 = m.m30(), m31 = m.m31(), m32 = m.m32();
		boolean shadow = EntityCapture.capturing();
		int n = from.size(), count = n;
		int[] pick = null;
		float det = m00 * (m11 * m22 - m12 * m21) + m01 * (m12 * m20 - m10 * m22) + m02 * (m10 * m21 - m11 * m20);
		if (!backs && !shadow && det > 0F && eyeIsHere()) {
			pick = picked.length >= n ? picked : (picked = new int[n * 2]);
			count = facing(from, pick, det, m00, m01, m02, m10, m11, m12, m20, m21, m22, m30, m31, m32);
			if (count == 0) return true;
			if (count == n) pick = null;
		}
		long p = room.nitrogenium$room(count * 4, DefaultVertexFormat.ENTITY);
		if (p == 0L) return false;
		for (TextureAtlasSprite s : from.sprites) Animations.used(s);
		for (int d = 0; d < 6; d++) if ((from.sides & 1 << d) != 0) normal(pose, d);
		float[] place = from.place;
		long[] picture = from.picture;
		boolean plain = from.plain;
		long lights = overlay & 0xFFFFFFFFL | (long) light << 32;
		int abgr = -1;
		for (int i = 0; i < count; i++) {
			int q = pick == null ? i : pick[i], normal = NORMAL[from.side[q]], at = q * 12;
			long there = lights;
			if (!plain) {
				int number = from.tint[q], glow = from.glow[q];
				int argb = number >= 0 && number < tints.length ? tints[number] : -1;
				abgr = argb & 0xFF00FF00 | (argb & 0xFF0000) >>> 16 | (argb & 0xFF) << 16;
				if (glow != 0) there = overlay & 0xFFFFFFFFL | (long) LightCoordsUtil.lightCoordsWithEmission(light, glow) << 32;
			}
			long first = p;
			for (int c = 0; c < 4; c++, at += 3, p += Shape.VERTEX) {
				float x = place[at], y = place[at + 1], z = place[at + 2];
				MemoryUtil.memPutFloat(p, m00 * x + (m10 * y + (m20 * z + m30)));
				MemoryUtil.memPutFloat(p + 4, m01 * x + (m11 * y + (m21 * z + m31)));
				MemoryUtil.memPutFloat(p + 8, m02 * x + (m12 * y + (m22 * z + m32)));
				MemoryUtil.memPutInt(p + 12, abgr);
				MemoryUtil.memPutLong(p + 16, picture[q * 4 + c]);
				MemoryUtil.memPutLong(p + 24, there);
				MemoryUtil.memPutInt(p + 32, normal);
			}
			if (shadow && abgr >>> 24 == 255) EntityCapture.add(first, 4);
		}
		return true;
	}

	/** Whether everything is drawn around the eye, near things larger: not so in the inventory. */
	private static boolean eyeIsHere() {
		if (RenderSystem.getProjectionType() != ProjectionType.PERSPECTIVE) return false;
		Matrix4f view = RenderSystem.getModelViewStack();
		return view.m30() == 0F && view.m31() == 0F && view.m32() == 0F;
	}

	/** Numbers of the sides whose front the eye can see, or might if it sways a little. */
	private static int facing(PackedQuads from, int[] pick, float det, float m00, float m01, float m02, float m10, float m11, float m12, float m20, float m21, float m22, float m30, float m31, float m32) {
		// where a side across an axis lies, seen from the eye: the way across is the product of the other two axes
		for (int a = 0; a < 3; a++) {
			float x, y, z;
			if (a == 0) {
				x = m11 * m22 - m12 * m21;
				y = m12 * m20 - m10 * m22;
				z = m10 * m21 - m11 * m20;
			} else if (a == 1) {
				x = m21 * m02 - m22 * m01;
				y = m22 * m00 - m20 * m02;
				z = m20 * m01 - m21 * m00;
			} else {
				x = m01 * m12 - m02 * m11;
				y = m02 * m10 - m00 * m12;
				z = m00 * m11 - m01 * m10;
			}
			float one = 1F / (float) Math.sqrt(x * x + y * y + z * z), away = (x * m30 + y * m31 + z * m32) * one, step = det * one;
			for (int d = 0; d < 6; d++) {
				if (SIDES[d].getAxis().ordinal() != a) continue;
				int s = SIDES[d].getAxisDirection().getStep();
				AWAY[d] = away * s;
				STEP[d] = step * s;
			}
		}
		int count = 0;
		byte[] across = from.across;
		float[] depth = from.depth;
		for (int q = 0; q < across.length; q++) {
			int d = across[q];
			// greater than nothing: the eye is behind the side
			if (d >= 0 && AWAY[d] + STEP[d] * depth[q] > SWAY) continue;
			pick[count++] = q;
		}
		return count;
	}

	private static final float[] AWAY = new float[6], STEP = new float[6];

	/** One side with the colours and lights of its corners. False if the game has to do it. */
	public static boolean write(VertexRoom room, PoseStack.Pose pose, BakedQuad quad, QuadInstance corners) {
		if (!POSSIBLE || gamesWay) return false;
		long p = room.nitrogenium$room(4, DefaultVertexFormat.ENTITY);
		if (p == 0L) return false;
		Matrix4f m = pose.pose();
		Vector3f n = pose.transformNormal(quad.direction().getUnitVec3f(), new Vector3f());
		int normal = Shape.pack(n.x * 127f, n.y * 127f, n.z * 127f), emission = quad.materialInfo().lightEmission(), solid = 0xFF000000;
		long overlay = corners.overlayCoords() & 0xFFFFFFFFL;
		float m00 = m.m00(), m01 = m.m01(), m02 = m.m02(), m10 = m.m10(), m11 = m.m11(), m12 = m.m12(), m20 = m.m20(), m21 = m.m21(), m22 = m.m22(), m30 = m.m30(), m31 = m.m31(), m32 = m.m32();
		Animations.used(quad.materialInfo().sprite());
		long first = p;
		for (int i = 0; i < 4; i++, p += Shape.VERTEX) {
			Vector3fc at = quad.position(i);
			long uv = quad.packedUV(i);
			float x = at.x(), y = at.y(), z = at.z();
			MemoryUtil.memPutFloat(p, m00 * x + (m10 * y + (m20 * z + m30)));
			MemoryUtil.memPutFloat(p + 4, m01 * x + (m11 * y + (m21 * z + m31)));
			MemoryUtil.memPutFloat(p + 8, m02 * x + (m12 * y + (m22 * z + m32)));
			int argb = ARGB.scaleRGB(corners.getColor(), (int) corners.getBrightness(i));
			solid &= argb;
			MemoryUtil.memPutInt(p + 12, argb & 0xFF00FF00 | (argb & 0xFF0000) >>> 16 | (argb & 0xFF) << 16);
			MemoryUtil.memPutFloat(p + 16, UVPair.unpackU(uv));
			MemoryUtil.memPutFloat(p + 20, UVPair.unpackV(uv));
			MemoryUtil.memPutLong(p + 24, overlay | (long) corners.getLightCoordsWithEmission(i, emission) << 32);
			MemoryUtil.memPutInt(p + 32, normal);
		}
		if (solid == 0xFF000000 && EntityCapture.capturing()) EntityCapture.add(first, 4);
		return true;
	}
}
