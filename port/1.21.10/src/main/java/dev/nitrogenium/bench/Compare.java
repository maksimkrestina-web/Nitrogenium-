package dev.nitrogenium.bench;

import com.mojang.blaze3d.platform.NativeImage;
import dev.nitrogenium.Nitrogenium;
import dev.nitrogenium.compat.Compat;
import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.far.FarWorld;
import dev.nitrogenium.gfx.Snap;
import dev.nitrogenium.render.light.Lighting;
import dev.nitrogenium.terrain.Terrain;
import dev.nitrogenium.util.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * The same view with everything of the mod switched off and with the mod: two pictures and two frame rates, put on one picture to show
 * around. Either for the speed, then both draw the same (no shaders, no far world, full resolution), or for the look, then the mod
 * runs with all the player has set. The view stands still. Both ways are measured twice, there and back, as in the benchmark, so that a
 * device that gets warm does not favour one of them.
 */
public final class Compare {
	private static final double LONG = Math.min(2.5, Double.parseDouble(System.getProperty("nitrogenium.benchTurn", "6")) * 0.45), WAIT = 14;
	private static final boolean[] PLAN = {false, true, true, false};
	private static final int CAPACITY = 8192;

	/** What the screen shows. Textures of the pictures, their size, frames per second; {@code same}: both show the same picture. */
	public record Shown(ResourceLocation off, ResourceLocation on, int width, int height, double fpsOff, double fpsOn, boolean same, String about) {
	}

	private static boolean running, measuring, speed;
	private static int run, count, hidden, pictures;
	private static boolean hud;
	private static long phase, quiet, last;
	private static final float[] MS = new float[CAPACITY];
	private static final double[] FPS = new double[4];
	private static final ResourceLocation[] IDS = {Ui.id("compare/off"), Ui.id("compare/on")};
	private static int width, height;
	private static Held held;
	private static Shown shown;

	private Compare() {
	}

	public static boolean running() {
		return running;
	}

	public static Shown shown() {
		return shown;
	}

	static void again(Minecraft client) {
		start(client, speed);
	}

	/** @param same the speed is what matters: the mod draws what the game draws */
	public static void start(Minecraft client, boolean same) {
		if (Benchmark.running() || client.player == null || client.level == null) return;
		held = new Held(client);
		running = true;
		speed = same;
		shown = null;
		last = 0;
		hidden = -1;
		pictures = 0;
		client.setScreen(null);
		begin(0);
	}

	private static void begin(int r) {
		boolean first = r == 0, change = first || PLAN[r] != PLAN[r - 1];
		run = r;
		measuring = false;
		count = 0;
		phase = quiet = System.nanoTime();
		if (!change) return;
		NitrogeniumConfig c = held.steady();
		if (!PLAN[r]) {
			Benchmark.switchOff(c);
		}
		if (!PLAN[r] || speed) {
			c.shaders.enabled = false;
			c.renderScale = 1;
			c.farDistance = 0;
		}
		NitrogeniumConfig.set(c);
		Terrain.requestReload();
	}

	/** Start of every frame, render thread. */
	static void onFrame(Minecraft client) {
		CompareScreen.onFrame();
		if (!running) return;
		String why = Held.cancelled(client);
		if (why == null && held.disturbed(client)) why = "nitrogenium.bench.disturbed";
		if (why != null) {
			stop(client);
			if (client.player != null) Ui.overlay(client, Component.translatable(why));
			return;
		}
		client.player.setYRot(held.yaw);
		client.player.setXRot(held.pitch);
		long now = System.nanoTime();
		float ms = last == 0 ? 0 : (now - last) / 1e6f;
		last = now;
		if (hidden >= 0) { // a few frames without the interface, then the picture
			if (++hidden < 5) return;
			hidden = -1;
			picture(client, PLAN[run] ? 1 : 0);
			if (!running) return;
			Ui.hideHud(client, hud);
			begin(run + 1);
			return;
		}
		double t = (now - phase) / 1e9;
		if (measuring) {
			if (ms > 0 && count < CAPACITY) MS[count++] = ms;
			if (t < LONG) return;
			FPS[run] = BenchStats.fps(MS, count);
			if (run < 2) {
				hud = Ui.hudHidden(client);
				Ui.hideHud(client, true);
				hidden = 0;
			} else if (run == 2) begin(3);
			else finish(client);
			return;
		}
		boolean shaded = NitrogeniumConfig.get().shaders.enabled && Lighting.failure() == null && Lighting.obstacle() == null;
		boolean ready = (Compat.SODIUM || client.levelRenderer.hasRenderedAllSections()) && (!shaded || Lighting.finished()) && (!FarWorld.wanted() || FarWorld.settled() || t > 6);
		if (!ready || ms > 250) quiet = now;
		if (now - quiet >= (run == 0 ? 1.5 : 1.0) * 1e9 || t >= WAIT) {
			measuring = true;
			count = 0;
			phase = now;
		}
	}

	private static void picture(Minecraft client, int which) {
		try {
			Snap.take(client, whole -> {
				int w = whole.getWidth(), h = whole.getHeight();
				float k = Math.min(1f, 1920f / Math.max(w, h));
				width = Math.max(1, Math.round(w * k));
				height = Math.max(1, Math.round(h * k));
				NativeImage image = new NativeImage(width, height, false);
				try (whole) {
					whole.resizeSubRectTo(0, 0, w, h, image);
				}
				client.execute(() -> {
					ResourceLocation id = IDS[which];
					client.getTextureManager().release(id);
					DynamicTexture picture = Ui.texture("compare", image);
					client.getTextureManager().register(id, picture);
					pictures |= 1 << which;
				});
			});
		} catch (RuntimeException e) {
			Nitrogenium.LOGGER.warn("[Nitrogenium] No picture for the comparison: {}", e.toString());
			Ui.hideHud(client, hud);
			stop(client);
		}
	}

	private static void finish(Minecraft client) {
		stop(client);
		NitrogeniumConfig c = NitrogeniumConfig.get();
		boolean shaders = !speed && c.shaders.enabled && Lighting.failure() == null;
		if (pictures != 3) return;
		var env = dev.nitrogenium.core.detect.EnvironmentDetector.get();
		StringBuilder s = new StringBuilder(env.gpuLabel()).append("  \u00b7  Minecraft ").append(Benchmark.version("minecraft")).append("  \u00b7  ")
				.append(client.getWindow().getWidth()).append('\u00d7').append(client.getWindow().getHeight()).append("  \u00b7  ")
				.append(Component.translatable("nitrogenium.tune.chunks", client.options.getEffectiveRenderDistance()).getString());
		if (!speed && FarWorld.wanted()) s.append(" + ").append(Component.translatable("nitrogenium.compare.far", FarWorld.distance()).getString());
		if (shaders) s.append("  \u00b7  ").append(Component.translatable("nitrogenium.tune.shaders", Tune.quality(c.shaders.preset)).getString());
		if (!speed && c.renderScale < 0.995) s.append("  \u00b7  ").append(Math.round(c.renderScale * 100)).append(" %");
		shown = new Shown(IDS[0], IDS[1], width, height, (FPS[0] + FPS[3]) / 2, (FPS[1] + FPS[2]) / 2, speed, s.toString());
		Nitrogenium.LOGGER.info(String.format(java.util.Locale.ROOT, "[Nitrogenium] Comparison: off %.1f (%.1f, %.1f), on %.1f (%.1f, %.1f)", shown.fpsOff, FPS[0], FPS[3], shown.fpsOn, FPS[1], FPS[2]));
		client.setScreen(new CompareScreen(null));
	}

	private static void stop(Minecraft client) {
		if (hidden >= 0) Ui.hideHud(client, hud);
		hidden = -1;
		running = false;
		held.back(client);
		held = null;
	}

	/** The pictures are not needed any more. */
	static void forget(Minecraft client) {
		shown = null;
		for (ResourceLocation id : IDS) client.getTextureManager().release(id);
	}

	static Component progress() {
		return running ? Component.translatable("nitrogenium.compare.progress", run + 1, PLAN.length) : null;
	}
}
