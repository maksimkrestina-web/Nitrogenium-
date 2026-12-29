package dev.nitrogenium.render.vertex;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.nitrogenium.anim.Animations;
import dev.nitrogenium.render.light.EntityCapture;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteOrder;
import java.util.List;

/** Items and blocks held, dropped, framed or carried: a side of the model goes into the vertex buffer in one piece. */
public final class QuadWriter {
	private static final boolean POSSIBLE = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;

	private QuadWriter() {
	}

	/** What is left of a byte that has been made a fraction and back. */
	private static final int[] BACK = new int[256];
	private static final Vector3f DIRECTION = new Vector3f();
	private static final int[] NORMAL = new int[6];
	private static final Direction[] SIDES = Direction.values();

	static {
		for (int i = 0; i < 256; i++) BACK[i] = ARGB.as8BitChannel(i / 255.0F);
	}

	/**
	 * All sides of an item or a block with one light: place, light and the six directions are worked out once. Render thread only.
	 *
	 * @param tints  colours by number, or null: every coloured side has {@code tint}
	 * @return false if the game has to do it
	 */
	public static boolean write(VertexConsumer out, PoseStack.Pose pose, List<BakedQuad> quads, int[] tints, int tint, int light, int overlay) {
		if (!POSSIBLE || !(out instanceof VertexRoom room)) return false;
		int n = quads.size();
		if (n == 0) return true;
		long p = room.nitrogenium$room(n * 4, DefaultVertexFormat.NEW_ENTITY);
		if (p == 0L) return false;
		Matrix4f m = pose.pose();
		float m00 = m.m00(), m01 = m.m01(), m02 = m.m02(), m10 = m.m10(), m11 = m.m11(), m12 = m.m12(), m20 = m.m20(), m21 = m.m21(), m22 = m.m22(), m30 = m.m30(), m31 = m.m31(), m32 = m.m32();
		int known = 0;
		boolean shadow = EntityCapture.capturing();
		for (int q = 0; q < n; q++) {
			BakedQuad quad = quads.get(q);
			int d = quad.direction().ordinal(), number = quad.tintIndex(), abgr = -1;
			if ((known & 1 << d) == 0) {
				known |= 1 << d;
				Vector3f v = pose.transformNormal(SIDES[d].getUnitVec3f(), DIRECTION);
				NORMAL[d] = Shape.pack(v.x * 127f, v.y * 127f, v.z * 127f);
			}
			if (number != -1) {
				int c = tints == null ? tint : number >= 0 && number < tints.length ? tints[number] : -1;
				if (c != -1) abgr = BACK[c >>> 24] << 24 | BACK[c & 255] << 16 | BACK[c >> 8 & 255] << 8 | BACK[c >> 16 & 255];
			}
			int normal = NORMAL[d], glow = quad.lightEmission();
			long lights = overlay & 0xFFFFFFFFL | (long) (glow == 0 ? light : LightTexture.lightCoordsWithEmission(light, glow)) << 32;
			Animations.used(quad.sprite());
			if (shadow && abgr >>> 24 == 255) shadow(p, quad, m00, m01, m02, m10, m11, m12, m20, m21, m22, m30, m31, m32, abgr, lights, normal);
			else side(p, quad, m00, m01, m02, m10, m11, m12, m20, m21, m22, m30, m31, m32, abgr, lights, normal);
			p += Shape.VERTEX * 4L;
		}
		return true;
	}

	private static void shadow(long p, BakedQuad quad, float m00, float m01, float m02, float m10, float m11, float m12, float m20, float m21, float m22, float m30, float m31, float m32, int abgr, long lights, int normal) {
		side(p, quad, m00, m01, m02, m10, m11, m12, m20, m21, m22, m30, m31, m32, abgr, lights, normal);
		EntityCapture.add(p, 4);
	}

	private static void side(long p, BakedQuad quad, float m00, float m01, float m02, float m10, float m11, float m12, float m20, float m21, float m22, float m30, float m31, float m32, int abgr, long lights, int normal) {
		corner(p, quad.position0(), quad.packedUV0(), m00, m01, m02, m10, m11, m12, m20, m21, m22, m30, m31, m32, abgr, lights, normal);
		corner(p + Shape.VERTEX, quad.position1(), quad.packedUV1(), m00, m01, m02, m10, m11, m12, m20, m21, m22, m30, m31, m32, abgr, lights, normal);
		corner(p + Shape.VERTEX * 2L, quad.position2(), quad.packedUV2(), m00, m01, m02, m10, m11, m12, m20, m21, m22, m30, m31, m32, abgr, lights, normal);
		corner(p + Shape.VERTEX * 3L, quad.position3(), quad.packedUV3(), m00, m01, m02, m10, m11, m12, m20, m21, m22, m30, m31, m32, abgr, lights, normal);
	}

	private static void corner(long p, Vector3fc at, long uv, float m00, float m01, float m02, float m10, float m11, float m12, float m20, float m21, float m22, float m30, float m31, float m32, int abgr, long lights, int normal) {
		float x = at.x(), y = at.y(), z = at.z();
		MemoryUtil.memPutFloat(p, m00 * x + (m10 * y + (m20 * z + m30)));
		MemoryUtil.memPutFloat(p + 4, m01 * x + (m11 * y + (m21 * z + m31)));
		MemoryUtil.memPutFloat(p + 8, m02 * x + (m12 * y + (m22 * z + m32)));
		MemoryUtil.memPutInt(p + 12, abgr);
		// first across, then down: the two halves the other way round
		MemoryUtil.memPutLong(p + 16, uv >>> 32 | uv << 32);
		MemoryUtil.memPutLong(p + 24, lights);
		MemoryUtil.memPutInt(p + 32, normal);
	}

	/** One side with one light and one colour. False if the game has to do it. */
	public static boolean write(VertexRoom room, PoseStack.Pose pose, BakedQuad quad, float r, float g, float b, float a, int light, int overlay) {
		if (!POSSIBLE) return false;
		long p = room.nitrogenium$room(4, DefaultVertexFormat.NEW_ENTITY);
		if (p == 0L) return false;
		Matrix4f m = pose.pose();
		Vector3f n = pose.transformNormal(quad.direction().getUnitVec3f(), new Vector3f());
		int normal = Shape.pack(n.x * 127f, n.y * 127f, n.z * 127f), argb = ARGB.colorFromFloat(a, r, g, b), abgr = argb & 0xFF00FF00 | (argb & 0xFF0000) >>> 16 | (argb & 0xFF) << 16;
		long lights = overlay & 0xFFFFFFFFL | (long) LightTexture.lightCoordsWithEmission(light, quad.lightEmission()) << 32;
		float m00 = m.m00(), m01 = m.m01(), m02 = m.m02(), m10 = m.m10(), m11 = m.m11(), m12 = m.m12(), m20 = m.m20(), m21 = m.m21(), m22 = m.m22(), m30 = m.m30(), m31 = m.m31(), m32 = m.m32();
		Animations.used(quad.sprite());
		long first = p;
		for (int i = 0; i < 4; i++, p += Shape.VERTEX) {
			Vector3fc at = quad.position(i);
			long uv = quad.packedUV(i);
			float x = at.x(), y = at.y(), z = at.z();
			MemoryUtil.memPutFloat(p, m00 * x + (m10 * y + (m20 * z + m30)));
			MemoryUtil.memPutFloat(p + 4, m01 * x + (m11 * y + (m21 * z + m31)));
			MemoryUtil.memPutFloat(p + 8, m02 * x + (m12 * y + (m22 * z + m32)));
			MemoryUtil.memPutInt(p + 12, abgr);
			MemoryUtil.memPutFloat(p + 16, UVPair.unpackU(uv));
			MemoryUtil.memPutFloat(p + 20, UVPair.unpackV(uv));
			MemoryUtil.memPutLong(p + 24, lights);
			MemoryUtil.memPutInt(p + 32, normal);
		}
		if (argb >>> 24 == 255 && EntityCapture.capturing()) EntityCapture.add(first, 4);
		return true;
	}
}
