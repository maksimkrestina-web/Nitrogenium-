package dev.nitrogenium.bench;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.nitrogenium.Nitrogenium;
import dev.nitrogenium.bench.Tuning.Goal;
import dev.nitrogenium.bench.Tuning.Setup;
import dev.nitrogenium.compat.Compat;
import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.config.NitrogeniumConfig.DrawWay;
import dev.nitrogenium.core.detect.EnvironmentDetector;
import dev.nitrogenium.far.FarWorld;
import dev.nitrogenium.render.light.LightSettings;
import dev.nitrogenium.render.light.LightSettings.Preset;
import dev.nitrogenium.render.light.Lighting;
import dev.nitrogenium.terrain.DrawChoice;
import dev.nitrogenium.terrain.Terrain;
import dev.nitrogenium.util.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * Sets the mod up for this device: the player says what matters, the view turns for half a minute while {@link Tuning} tries this and
 * that, and what was found is kept, with the settings from before beside it for a way back. Nothing changes without being asked.
 */
public final class Tune {
	private static final double TURN = Double.parseDouble(System.getProperty("nitrogenium.benchTurn", "6")) * 0.6;
	/** Longest waits for the world: at first, and after a change. */
	private static final double FIRST = 20, LATER = 14;
	private static final int CAPACITY = 8192;

	/** What was found last. */
	public record Found(Goal goal, Setup setup, int fps, int distance, boolean land, int tries) {
	}

	private static Tuning tuning;
	private static Goal goal;
	private static Held held;
	private static Setup setup;
	private static boolean measuring;
	private static long phase, quiet, last;
	private static int chunks, count;
	private static final float[] MS = new float[CAPACITY];
	private static double turned;
	private static Found found;

	private Tune() {
	}

	public static boolean running() {
		return tuning != null;
	}

	public static Found found() {
		return found;
	}

	/** The answer has been read. */
	static void forget() {
		found = null;
	}

	// ---------------------------------------------------------------- asking

	private static int calm;

	/** Client tick: once on every device, some seconds after joining a world of one's own, when nothing else is going on. */
	public static void onTick(Minecraft client) {
		if (client.player == null || !Ui.noScreen(client) || Benchmark.running() || client.player.hurtTime > 0 || !client.player.onGround()) {
			calm = 0;
			return;
		}
		if (++calm < 160) return;
		calm = 0;
		NitrogeniumConfig cfg = NitrogeniumConfig.get();
		if (DrawChoice.device().equals(cfg.tuneAsked) || net.fabricmc.loader.api.FabricLoader.getInstance().isDevelopmentEnvironment()) return;
		cfg.tuneAsked = DrawChoice.device();
		NitrogeniumConfig.save();
		DrawChoice.asked(); // one question is enough: this one finds that out too
		if (client.hasSingleplayerServer()) client.gui.setScreen(new TuneScreen(null));
		else Ui.chat(client, Component.translatable("nitrogenium.tune.hint")); // on a server nobody can stand still for a question
	}

	// ---------------------------------------------------------------- trying

	public static void start(Minecraft client, Goal wish) {
		if (Benchmark.running() || client.player == null || client.level == null) return;
		boolean phone = EnvironmentDetector.get().android();
		List<DrawWay> ways = phone && Compat.ownTerrain() && NitrogeniumConfig.get().drawBackend == NitrogeniumConfig.DrawBackend.AUTO ? List.of(DrawWay.GAME, DrawChoice.engine()) : List.of();
		goal = wish;
		found = null;
		if (Lighting.failure() != null) Lighting.retry();
		land = FarWorld.wanted() ? FarWorld.distance() : 0;
		tuning = new Tuning(wish, Ui.refresh(client), phone, Lighting.obstacle() == null, Compat.renderScaleAllowed(), ways, land);
		held = new Held(client);
		setup = null;
		last = 0;
		turned = 0;
		client.gui.setScreen(null);
		Nitrogenium.LOGGER.info("[Nitrogenium] Looking for settings: {}", wish);
		begin(client, true);
	}

	/** Chunks of the far world as the player has it. */
	private static int land;

	private static void begin(Minecraft client, boolean first) {
		Setup to = tuning.next(), from = setup;
		setup = to;
		NitrogeniumConfig c = held.steady();
		put(c, to);
		NitrogeniumConfig.set(c);
		client.options.renderDistance().set(distance(to, held.distance));
		measuring = false;
		phase = quiet = System.nanoTime();
		if (first || from.shaders() == Preset.OFF != (to.shaders() == Preset.OFF) || from.way() != to.way()) Terrain.requestReload();
	}

	private static int distance(Setup s, int own) {
		return s.light() ? Math.min(own, Math.max(5, own * 2 / 3)) : own;
	}

	private static void put(NitrogeniumConfig c, Setup s) {
		if (s.shaders() == Preset.OFF) c.shaders.enabled = false;
		else c.shaders.apply(s.shaders());
		c.renderScale = s.scale() / 100.0;
		if (s.way() != null) Benchmark.draw(c, s.way());
		if (s.far() != land) c.farDistance = s.far();
		if (s.light()) {
			c.particleDistance = Math.min(c.particleDistance, 32);
			c.maxParticles = Math.min(c.maxParticles, 1500);
			c.blockEntityDistance = Math.min(c.blockEntityDistance, 32);
		}
	}

	/** Start of every frame, render thread. */
	static void onFrame(Minecraft client) {
		if (tuning == null) return;
		String why = Held.cancelled(client);
		if (why == null && held.disturbed(client)) why = "nitrogenium.bench.disturbed";
		if (why != null) {
			stop(client);
			if (client.player != null) Ui.overlay(client, Component.translatable(why));
			return;
		}
		long now = System.nanoTime();
		float ms = last == 0 ? 0 : (now - last) / 1e6f;
		last = now;
		double t = (now - phase) / 1e9;
		boolean shaded = setup.shaders() != Preset.OFF;
		if (shaded && Lighting.failure() != null) {
			Nitrogenium.LOGGER.info("[Nitrogenium] The shaders do not work here: {}", Lighting.failure());
			tuning.broken();
			go(client);
			return;
		}
		int there = client.level.getChunkSource().getLoadedChunksCount();
		boolean ready = (Compat.SODIUM || client.levelRenderer.hasRenderedAllSections()) && (!shaded || Lighting.finished() && (!NitrogeniumConfig.get().shaders.heaven() || Lighting.farLights() >= 1f || t > 6))
				&& (setup.far() == 0 || FarWorld.settled() || t > 6);
		if (there != chunks || !ready || ms > 250) quiet = now;
		chunks = there;
		boolean first = tuning.tries() == 0;
		if (measuring) {
			if (ms > 0 && count < CAPACITY) MS[count++] = ms;
			if (t >= TURN) {
				// a frame rate that breaks in all the time is worth less than its mean
				double fps = Math.min(BenchStats.fps(MS, count), BenchStats.low1(MS, count) * 2.2);
				Nitrogenium.LOGGER.info(String.format(Locale.ROOT, "[Nitrogenium] %s: %.1f fps", setup, fps));
				tuning.measured(fps);
				go(client);
				return;
			}
		} else if (now - quiet >= (first ? 2.0 : 0.8) * 1e9 || t >= (first ? FIRST : LATER)) {
			measuring = true;
			count = 0;
			phase = now;
		}
		turned += Math.min(ms, 100) / 1000.0 / TURN;
		double a = turned - Math.floor(turned);
		client.player.setYRot(held.yaw + (float) (360 * a));
		client.player.setXRot((float) (6 + 12 * Math.sin(2 * Math.PI * a)));
		client.player.yRotO = client.player.getYRot();
		client.player.xRotO = client.player.getXRot();
	}

	private static void go(Minecraft client) {
		if (tuning.next() != null) begin(client, false);
		else finish(client);
	}

	private static void stop(Minecraft client) {
		tuning = null;
		held.back(client);
		held = null;
	}

	private static void finish(Minecraft client) {
		Tuning t = tuning;
		Held before = held;
		stop(client);
		remember(client, before);
		Setup s = t.best();
		NitrogeniumConfig c = NitrogeniumConfig.get().copy();
		put(c, s);
		c.governorEnabled = true;
		c.targetFps = goal == Goal.BEAUTY ? 30 : t.target() >= 120 ? 120 : 60;
		c.lastPreset = "";
		c.tuneAsked = DrawChoice.device();
		NitrogeniumConfig.set(c);
		NitrogeniumConfig.save();
		int far = distance(s, before.distance);
		client.options.renderDistance().set(far);
		client.options.save();
		found = new Found(goal, s, (int) Math.round(t.expected()), far, land > 0, t.tries());
		Nitrogenium.LOGGER.info(String.format(Locale.ROOT, "[Nitrogenium] Settings found: %s, about %.0f fps, %d tries", s, t.expected(), t.tries()));
		client.gui.setScreen(new TuneScreen(null));
	}

	/** What stands on the screen meanwhile, or null. */
	static Component progress() {
		if (tuning == null || setup == null) return null;
		Component what = setup.shaders() == Preset.OFF ? Component.translatable(setup.far() < land ? setup.far() == 0 ? "nitrogenium.tune.no_far" : "nitrogenium.tune.less_far" : "nitrogenium.tune.plain") : Component.translatable("nitrogenium.tune.shaders", quality(setup.shaders()));
		return Component.translatable("nitrogenium.tune.progress", tuning.tries() + 1, what, setup.scale());
	}

	static Component quality(Preset p) {
		return Component.translatable("nitrogenium.shader.preset." + p.name().toLowerCase(Locale.ROOT));
	}

	// ---------------------------------------------------------------- the way back

	private static Path file() {
		return NitrogeniumConfig.path().resolveSibling("nitrogenium-before-tuning.json");
	}

	private static Boolean kept;

	/** Whether there are settings from before. */
	public static boolean canGoBack() {
		if (kept == null) kept = Files.isRegularFile(file());
		return kept;
	}

	private static void remember(Minecraft client, Held before) {
		if (canGoBack()) return; // tried again: the way back leads to what the player had set
		JsonObject o = new JsonObject();
		o.addProperty("renderDistance", before.distance);
		o.add("config", JsonParser.parseString(before.config.json()));
		try {
			Files.writeString(file(), o.toString(), StandardCharsets.UTF_8);
			kept = true;
		} catch (IOException e) {
			Nitrogenium.LOGGER.warn("[Nitrogenium] The settings from before cannot be kept: {}", e.toString());
		}
	}

	/** The settings from before; everything the tuning does not touch stays as it is now. */
	public static void goBack(Minecraft client) {
		if (!canGoBack()) return;
		try {
			JsonObject o = JsonParser.parseString(Files.readString(file(), StandardCharsets.UTF_8)).getAsJsonObject();
			NitrogeniumConfig was = NitrogeniumConfig.parse(o.get("config").toString()).config(), c = NitrogeniumConfig.get().copy();
			LightSettings now = c.shaders;
			c.shaders = was.shaders;
			if (now.look != was.shaders.look && now.look != LightSettings.Look.CUSTOM) { // a style chosen since then is not part of it
				c.shaders.applyLook(now.look);
				c.shaders.own = now.own;
			}
			c.renderScale = was.renderScale;
			c.farDistance = was.farDistance;
			c.drawBackend = was.drawBackend;
			c.autoWay = was.autoWay;
			c.autoWayFor = was.autoWayFor;
			c.particleDistance = was.particleDistance;
			c.maxParticles = was.maxParticles;
			c.blockEntityDistance = was.blockEntityDistance;
			c.governorEnabled = was.governorEnabled;
			c.targetFps = was.targetFps;
			c.lastPreset = was.lastPreset;
			NitrogeniumConfig.set(c);
			NitrogeniumConfig.save();
			client.options.renderDistance().set(o.get("renderDistance").getAsInt());
			client.options.save();
			Terrain.requestReload();
			Files.deleteIfExists(file());
		} catch (IOException | RuntimeException e) {
			Nitrogenium.LOGGER.warn("[Nitrogenium] The settings from before cannot be read: {}", e.toString());
		}
		kept = null;
		found = null;
	}
}
