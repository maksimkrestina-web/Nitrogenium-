package dev.nitrogenium.gametest;

import dev.nitrogenium.bench.*;
import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.render.light.LightSettings;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;

/** The search for settings and the comparison, as a player goes through them. */
public class LightPort implements FabricClientGameTest {
	private ClientGameTestContext context;
	private int number;

	private static void say(String s, Object... a) {
		System.out.println("[Light] " + String.format(Locale.ROOT, s, a));
	}

	private void shot(String name) {
		context.takeScreenshot(String.format(Locale.ROOT, "%02d-%s", number++, name));
	}

	private String state() {
		return context.computeOnClient(c -> {
			NitrogeniumConfig n = NitrogeniumConfig.get();
			return n.shaders.enabled + " " + n.shaders.preset + " " + n.renderScale + " far " + n.farDistance + " rd " + c.options.renderDistance().get() + " way " + n.drawBackend + " fps " + n.targetFps + " governor " + n.governorEnabled + " limit " + c.options.framerateLimit().get();
		});
	}

	private void press(int nth) {
		context.runOnClient(c -> {
			var all = c.screen.children();
			var b = (net.minecraft.client.gui.components.AbstractWidget) all.get(nth);
			c.screen.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(b.getX() + 5, b.getY() + 5, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false);
		});
		context.waitTicks(4);
	}

	private void until(String what) {
		context.waitTicks(20);
		shot(what + "-running");
		int i = 0;
		while (i++ < 1200 && context.computeOnClient(c -> Benchmark.running())) context.waitTicks(5);
		say("%s took %d ticks", what, i * 5);
		context.waitTicks(10);
	}

	@Override
	public void runTest(ClientGameTestContext c) {
		context = c;
		c.runOnClient(client -> {
			client.options.renderDistance().set(8);
			client.options.simulationDistance().set(5);
			client.options.guiScale().set(3);
			client.options.pauseOnLostFocus = false;
			client.getLanguageManager().setSelected("ru_ru");
			client.options.languageCode = "ru_ru";
			client.reloadResourcePacks();
		});
		c.waitTicks(20);
		c.waitFor(client -> client.getOverlay() == null, 2400);
		c.getInput().resizeWindow(1280, 720);
		c.waitTicks(10);
		try (TestSingleplayerContext world = c.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setSeed("nitro-light-7");
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
		}).create()) {
			TestServerContext server = world.getServer();
			server.runCommand("time set 2500");
			server.runCommand("gamemode creative @a");
			c.waitTicks(300);
			String before = state();
			say("before: %s", before);
			c.runOnClient(client -> client.setScreen(new TuneScreen(null)));
			c.waitTicks(5);
			shot("ask");
			press(1);
			until("balanced");
			shot("found-balanced");
			say("balanced: %s; %s", Tune.found(), state());
			press(1);
			c.waitTicks(20);
			String back = state();
			say("back: %s %s", back, back.equals(before) ? "SAME" : "DIFFERENT");
			c.runOnClient(client -> client.setScreen(new TuneScreen(null)));
			c.waitTicks(5);
			press(2);
			until("beauty");
			shot("found-beauty");
			say("beauty: %s; %s", Tune.found(), state());
			press(0);
			c.waitTicks(40);
			c.runOnClient(client -> client.setScreen(new TuneScreen(null)));
			c.waitTicks(5);
			shot("ask-again");
			c.runOnClient(client -> {
				client.options.guiScale().set(4);
				client.resizeDisplay();
			});
			c.waitTicks(5);
			shot("ask-large");
			c.runOnClient(client -> client.setScreen(new CompareScreen(null)));
			c.waitTicks(5);
			shot("compare-ask-large");
			c.runOnClient(client -> {
				client.options.guiScale().set(3);
				client.resizeDisplay();
				client.setScreen(new TuneScreen(null));
			});
			c.waitTicks(5);
			// moving stops it and gives everything back
			String now = state();
			press(0);
			c.waitTicks(30);
			server.runCommand("execute as @a at @s run tp @s ~6 ~ ~");
			c.waitTicks(30);
			say("stopped: running %s, %s", c.computeOnClient(x -> Benchmark.running()), state().equals(now) ? "SAME" : "DIFFERENT " + state());
			c.runOnClient(client -> {
				client.setScreen(null);
				Tune.goBack(client);
				client.player.setYRot(120);
				client.player.setXRot(6);
			});
			c.waitTicks(60);
			c.runOnClient(client -> client.setScreen(new CompareScreen(null)));
			c.waitTicks(5);
			shot("compare-ask");
			press(0);
			until("compare");
			shot("compare-plain");
			say("compare: %s", Compare.shown());
			press(0);
			c.waitTicks(40);
			shot("compare-saved");
			c.runOnClient(client -> {
				client.screen.onClose();
				LightSettings s = NitrogeniumConfig.get().shaders;
				s.apply(LightSettings.Preset.HIGH);
				s.applyLook(LightSettings.Look.SUMMER);
			});
			c.waitTicks(200);
			c.runOnClient(client -> Compare.start(client, false));
			until("compare-shaders");
			shot("compare-shaders");
			press(0);
			c.waitTicks(60);
			say("settings after: %s, hud hidden %s", state(), c.computeOnClient(x -> dev.nitrogenium.util.Ui.hudHidden(x)));
			String files = c.computeOnClient(x -> String.join(", ", java.util.Objects.requireNonNull(new java.io.File(x.gameDirectory, "screenshots").list())));
			say("files: %s", files);
			// what has been saved is looked at too
			c.runOnClient(x -> x.setScreen(new dev.nitrogenium.util.shots.ScreenshotScreen(null)));
			c.waitTicks(60);
			shot("saved");
		}
	}
}
