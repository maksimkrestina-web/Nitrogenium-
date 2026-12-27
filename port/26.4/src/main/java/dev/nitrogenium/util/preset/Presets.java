package dev.nitrogenium.util.preset;

import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import dev.nitrogenium.util.Ui;
import dev.nitrogenium.render.light.Lighting;
import dev.nitrogenium.gui.cryo.CryoTheme;
import dev.nitrogenium.mixin.client.HudAccessor;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import dev.nitrogenium.Nitrogenium;
import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.gfx.Snap;
import dev.nitrogenium.render.light.LightSettings;
import dev.nitrogenium.util.IoExecutor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Presets of the shaders as files in {@code nitrogenium/presets}: a small text with a name, who made it and its code, and beside it a
 * picture of the same name. To pass one on it is enough to give both files, or the text alone, or only the code.
 */
public final class Presets {
	private static final int LARGEST = 16384, WIDTH = 640;

	/** @param picture may not be there */
	public record Saved(String name, String author, String code, Path file, Path picture, long time) {
	}

	private Presets() {
	}

	public static Path folder(Minecraft client) {
		return client.gameDirectory.toPath().resolve("nitrogenium").resolve("presets");
	}

	/** All there are, the newest first; those that cannot be read are left out. */
	public static void list(Minecraft client, Consumer<List<Saved>> then) {
		Path from = folder(client);
		IoExecutor.submit(() -> {
			List<Saved> all = new ArrayList<>();
			if (Files.isDirectory(from)) {
				try (Stream<Path> files = Files.list(from)) {
					files.filter(f -> f.getFileName().toString().endsWith(".json")).limit(500).forEach(f -> {
						Saved s = read(f);
						if (s != null) all.add(s);
					});
				} catch (IOException e) {
					Nitrogenium.LOGGER.warn("[Nitrogenium] The presets cannot be read: {}", e.toString());
				}
			}
			all.sort(Comparator.comparingLong(Saved::time).reversed());
			client.execute(() -> then.accept(all));
		});
	}

	private static Saved read(Path f) {
		try {
			if (Files.size(f) > LARGEST) return null;
			JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
			String code = Preset.find(o.get("code").getAsString());
			if (code == null || Preset.style(code) == null) return null;
			String file = f.getFileName().toString();
			String name = o.has("name") ? line(o.get("name").getAsString()) : file.substring(0, file.length() - 5);
			return new Saved(name, o.has("author") ? line(o.get("author").getAsString()) : "", code, f, f.resolveSibling(file.substring(0, file.length() - 5) + ".png"), Files.getLastModifiedTime(f).toMillis());
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	/** One short line without marks that could colour or break it. */
	private static String line(String s) {
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < s.length() && b.length() < 40; i++) {
			char c = s.charAt(i);
			if (c == '\u00a7') i++;
			else if (c >= ' ') b.append(c);
		}
		return b.toString().strip();
	}

	// ---------------------------------------------------------------- saving

	private static int frames = -1;
	private static String name;
	private static Screen back;
	private static boolean gui;

	/** Writes down how the shaders look now, with a picture of the world as it is seen at the moment. */
	public static void save(Minecraft client, String title, Screen then) {
		name = line(title);
		back = then;
		gui = client.gui.hud.isHidden();
		((HudAccessor) client.gui.hud).nitrogenium$setHidden(true);
		client.gui.setScreen(null);
		frames = 0;
	}

	/** Beginning of a frame: a few without the interface, then the picture. */
	public static void onFrame(Minecraft client) {
		if (frames < 0 || ++frames < 5) return;
		frames = -1;
		((HudAccessor) client.gui.hud).nitrogenium$setHidden(gui);
		Path folder = folder(client);
		JsonObject o = new JsonObject();
		o.addProperty("name", name);
		o.addProperty("author", client.getUser().getName());
		o.addProperty("code", Preset.write(NitrogeniumConfig.get().shaders));
		String file = name.replaceAll("[^\\p{L}\\p{N} _-]", "").strip();
		String base = file.isEmpty() ? "preset" : file;
		Screen to = back;
		back = null;
		try {
			Snap.take(client, whole -> IoExecutor.submit(() -> {
				try (whole) {
					Files.createDirectories(folder);
					String free = base;
					for (int i = 2; Files.exists(folder.resolve(free + ".json")); i++) free = base + " " + i;
					int w = Math.min(WIDTH, whole.getWidth()), h = Math.max(1, w * whole.getHeight() / whole.getWidth());
					try (NativeImage small = new NativeImage(w, h, false)) {
						whole.resizeSubRectTo(0, 0, whole.getWidth(), whole.getHeight(), small);
						small.writeToFile(folder.resolve(free + ".png"));
					}
					Files.writeString(folder.resolve(free + ".json"), o + "\n", StandardCharsets.UTF_8);
				} catch (IOException | RuntimeException e) {
					Nitrogenium.LOGGER.warn("[Nitrogenium] A preset cannot be saved: {}", e.toString());
				}
				client.execute(() -> client.gui.setScreen(to));
			}));
		} catch (RuntimeException e) {
			Nitrogenium.LOGGER.warn("[Nitrogenium] No picture for a preset: {}", e.toString());
			client.gui.setScreen(to);
		}
	}

	public static void delete(Saved s, Runnable then) {
		IoExecutor.submit(() -> {
			try {
				Files.deleteIfExists(s.file);
				Files.deleteIfExists(s.picture);
			} catch (IOException e) {
				Nitrogenium.LOGGER.warn("[Nitrogenium] A preset cannot be deleted: {}", e.toString());
			}
			Minecraft.getInstance().execute(then);
		});
	}

	// ---------------------------------------------------------------- trying one

	/** The settings of the shaders before a preset is tried. */
	public static LightSettings copy() {
		return NitrogeniumConfig.get().copy().shaders;
	}

	/** The shaders do not run: says so and why, because nothing of what is chosen can be seen. */
	static void dark(GuiGraphicsExtractor c, Font font, int middle, int width) {
		if (Lighting.running()) return;
		String fail = Lighting.failure(), obstacle = Lighting.obstacle();
		Component why = fail != null ? Component.translatable("nitrogenium.status.shader_failed", fail) : Component.translatable(obstacle != null ? obstacle : "nitrogenium.status.shaders_off");
		var lines = font.split(why, width - 16);
		CryoTheme.glass(c, middle - width / 2, 4, width, 10 + lines.size() * 10, CryoTheme.PANEL, CryoTheme.BORDER);
		for (int i = 0; i < lines.size(); i++) Ui.text(c, font, lines.get(i), middle - width / 2 + 8, 10 + i * 10, CryoTheme.YELLOW, false);
	}
}
