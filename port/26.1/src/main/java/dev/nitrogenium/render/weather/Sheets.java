package dev.nitrogenium.render.weather;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.nitrogenium.render.vertex.VertexRoom;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteOrder;
import java.util.List;

/** The sheets of rain and snow: all of them go into the vertex buffer in one piece. */
public final class Sheets {
	private static final boolean POSSIBLE = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;

	private Sheets() {
	}

	/**
	 * @param sideX half of this, times one, is how far a sheet reaches; by place around the camera, 32 in a row
	 * @return false if the game has to do it
	 */
	public static boolean write(VertexConsumer out, List<WeatherEffectRenderer.ColumnInstance> columns, Vec3 camera, float near, int radius, float strength, float[] sideX, float[] sideZ) {
		if (!POSSIBLE || !(out instanceof VertexRoom room)) return false;
		int n = columns.size();
		if (n == 0) return true;
		long p = room.nitrogenium$room(n * 4, DefaultVertexFormat.PARTICLE);
		if (p == 0L) return false;
		float far = radius * radius;
		int cx = Mth.floor(camera.x), cz = Mth.floor(camera.z);
		for (int i = 0; i < n; i++, p += 112) {
			WeatherEffectRenderer.ColumnInstance c = columns.get(i);
			float x = (float) (c.x() + 0.5 - camera.x), z = (float) (c.z() + 0.5 - camera.z);
			float alpha = Mth.lerp(Math.min((x * x + z * z) / far, 1.0F), near, 0.5F) * strength;
			int color = Mth.floor(alpha * 255.0F) << 24 | 0xFFFFFF;
			int at = (c.z() - cz + 16) * 32 + c.x() - cx + 16;
			float sx = sideX[at] / 2.0F, sz = sideZ[at] / 2.0F;
			float top = (float) (c.topY() - camera.y), bottom = (float) (c.bottomY() - camera.y);
			float u = c.uOffset(), v0 = c.bottomY() * 0.25F + c.vOffset(), v1 = c.topY() * 0.25F + c.vOffset();
			int light = c.lightCoords();
			corner(p, x - sx, top, z - sz, u, v0, color, light);
			corner(p + 28, x + sx, top, z + sz, u + 1.0F, v0, color, light);
			corner(p + 56, x + sx, bottom, z + sz, u + 1.0F, v1, color, light);
			corner(p + 84, x - sx, bottom, z - sz, u, v1, color, light);
		}
		return true;
	}

	private static void corner(long p, float x, float y, float z, float u, float v, int abgr, int light) {
		MemoryUtil.memPutFloat(p, x);
		MemoryUtil.memPutFloat(p + 4, y);
		MemoryUtil.memPutFloat(p + 8, z);
		MemoryUtil.memPutFloat(p + 12, u);
		MemoryUtil.memPutFloat(p + 16, v);
		MemoryUtil.memPutInt(p + 20, abgr);
		MemoryUtil.memPutInt(p + 24, light);
	}
}
