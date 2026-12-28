package dev.nitrogenium.render.light;

import com.mojang.blaze3d.platform.NativeImage;
import dev.nitrogenium.render.post.GlState;
import dev.nitrogenium.util.Ui;
import java.io.InputStream;
import java.nio.ByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.system.MemoryUtil;

/**
 * The game's own moon, from the game or from the resource pack in use: its eight phases in one picture, four in a row. Older versions of
 * the game keep them like that, newer ones as eight files.
 */
final class MoonPicture {
	private static final String[] PHASES = {"full_moon", "waning_gibbous", "third_quarter", "waning_crescent", "new_moon", "waxing_crescent", "first_quarter", "waxing_gibbous"};
	private static int texture, packs, look;

	private MoonPicture() {
	}

	/** The texture; read again when other packs are in use. */
	static int texture(Minecraft client) {
		if (texture != 0 && ++look % 240 != 0) return texture;
		int now = client.getResourceManager().listPacks().map(p -> p.packId()).toList().hashCode();
		if (texture != 0 && now == packs) return texture;
		packs = now;
		int[] size = new int[2];
		int[] all = read(client, size);
		if (texture == 0) texture = GL11.glGenTextures();
		GlState.bindTex(4, texture);
		ByteBuffer data = MemoryUtil.memAlloc(size[0] * size[1] * 4);
		int[] ways = {GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_ROWS, GL11.GL_UNPACK_SKIP_PIXELS, GL11.GL_UNPACK_ALIGNMENT}, before = new int[4];
		for (int i = 0; i < 4; i++) {
			before[i] = GL11.glGetInteger(ways[i]);
			GL11.glPixelStorei(ways[i], i == 3 ? 4 : 0);
		}
		try {
			for (int c : all) data.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) c).put((byte) (c >> 24));
			data.flip();
			GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, size[0], size[1], 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, data);
		} finally {
			MemoryUtil.memFree(data);
			for (int i = 0; i < 4; i++) GL11.glPixelStorei(ways[i], before[i]);
		}
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
		return texture;
	}

	private static int[] read(Minecraft client, int[] size) {
		// one picture for all
		try (NativeImage whole = open(client, "textures/environment/moon_phases.png")) {
			if (whole != null && whole.getWidth() >= 4 && whole.getHeight() >= 2) {
				size[0] = whole.getWidth() / 4 * 4;
				size[1] = whole.getHeight() / 2 * 2;
				int[] all = new int[size[0] * size[1]];
				for (int i = 0; i < all.length; i++) all[i] = Ui.get(whole, i % size[0], i / size[0]);
				return all;
			}
		}
		// or one for each
		int side = 0;
		int[] all = null;
		for (int k = 0; k < 8; k++) {
			try (NativeImage one = open(client, "textures/environment/celestial/moon/" + PHASES[k] + ".png")) {
				if (one == null) continue;
				if (all == null) {
					side = Math.min(1024, one.getWidth());
					size[0] = side * 4;
					size[1] = side * 2;
					all = new int[size[0] * size[1]];
				}
				for (int y = 0; y < side; y++) for (int x = 0; x < side; x++)
					all[(k / 4 * side + y) * size[0] + k % 4 * side + x] = Ui.get(one, x * one.getWidth() / side, Math.min(y, one.getHeight() - 1) * one.getWidth() / side % one.getHeight());
			}
		}
		return all != null ? all : drawn(size);
	}

	private static NativeImage open(Minecraft client, String path) {
		try {
			var there = client.getResourceManager().getResource(ResourceLocation.withDefaultNamespace(path));
			if (there.isEmpty()) return null;
			try (InputStream in = there.get().open()) {
				return NativeImage.read(in);
			}
		} catch (Exception e) {
			return null;
		}
	}

	/** Should there be none: a plain square of light with the shadow of its phase. */
	private static int[] drawn(int[] size) {
		size[0] = 128;
		size[1] = 64;
		int[] all = new int[size[0] * size[1]];
		for (int k = 0; k < 8; k++) {
			for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
				double u = (x + 0.5) / 4 - 1, turn = Math.cos(k * Math.PI / 4);
				boolean lit = k == 0 || k != 4 && (k < 4 ? -u : u) > -turn;
				if (lit) all[(k / 4 * 32 + 12 + y) * 128 + k % 4 * 32 + 12 + x] = 0xFF000000 | ((x * 7 + y * 5) % 11 < 3 ? 0xB4BCC8 : 0xE6EAF0);
			}
		}
		return all;
	}

	static void delete() {
		if (texture != 0) GL11.glDeleteTextures(texture);
		texture = 0;
	}
}
