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
 * The game's own moon and sun, from the game or from the resource pack in use: the eight phases in one picture, four in a row, and the sun
 * below them. Older versions of the game keep the phases like that, newer ones as eight files.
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
		int[] all = withSun(client, solid(read(client, size), size), size);
		if (texture == 0) texture = GL11.glGenTextures();
		GlState.bindTex(4, texture);
		ByteBuffer data = MemoryUtil.memAlloc(size[0] * size[1] * 4);
		try {
			for (int c : all) data.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) c).put((byte) (c >> 24));
			data.flip();
			LightPasses.upload(() -> GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, size[0], size[1], 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, data));
		} finally {
			MemoryUtil.memFree(data);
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

	/**
	 * Which points are the moon itself and which only the light round it: what shines when it is full. The last is as good as black, the
	 * moon hides what is behind it, whatever its phase.
	 */
	private static int[] solid(int[] all, int[] size) {
		int w = size[0] / 4, h = size[1] / 2;
		for (int k = 7; k >= 0; k--) {
			for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
				int full = all[y * size[0] + x], i = (k / 4 * h + y) * size[0] + k % 4 * w + x, c = all[i];
				int bright = Math.max(full >> 16 & 255, Math.max(full >> 8 & 255, full & 255)), seen = c >>> 24;
				int r = (c >> 16 & 255) * seen / 255, g = (c >> 8 & 255) * seen / 255, b = (c & 255) * seen / 255;
				all[i] = (full >>> 24 > 127 && bright > 76 ? 0xFF000000 : 0) | r << 16 | g << 8 | b;
			}
		}
		return all;
	}

	/** One more row: the sun, in points as large as those of the moon. */
	private static int[] withSun(Minecraft client, int[] moons, int[] size) {
		int w = size[0], h = size[1] / 2, side = w / 4;
		int[] all = java.util.Arrays.copyOf(moons, w * h * 3);
		size[1] = h * 3;
		for (String path : new String[]{"textures/environment/celestial/sun.png", "textures/environment/sun.png"}) {
			try (NativeImage sun = open(client, path)) {
				if (sun == null) continue;
				int tall = Math.min(sun.getHeight(), sun.getWidth());
				for (int y = 0; y < h; y++) for (int x = 0; x < side; x++) all[(2 * h + y) * w + x] = Ui.get(sun, x * sun.getWidth() / side, y * tall / h);
				return all;
			}
		}
		for (int y = 0; y < h; y++) for (int x = 0; x < side; x++) {
			if (Math.abs(2 * x + 1 - side) * 4 <= side && Math.abs(2 * y + 1 - h) * 4 <= h) all[(2 * h + y) * w + x] = 0xFFFFFFF0;
		}
		return all;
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
