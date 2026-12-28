package dev.nitrogenium.gametest;

import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.render.light.*;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;

public class LightPort implements FabricClientGameTest {
	private int n;
	private TestServerContext server;
	private ClientGameTestContext c;

	private void view(String name, LightSettings.Look look, int time, String place) {
		c.runOnClient(x -> NitrogeniumConfig.get().shaders.applyLook(look));
		server.runCommand("time set " + time);
		server.runCommand(place);
		c.waitTicks(90);
		c.takeScreenshot(String.format(Locale.ROOT, "%02d-%s", n++, name));
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		c = context;
		c.runOnClient(client -> {
			client.options.renderDistance().set(8);
			client.options.pauseOnLostFocus = false;
			client.options.fov().set(90);
			NitrogeniumConfig.get().farDistance = 0;
		});
		c.getInput().resizeWindow(1280, 576);
		try (TestSingleplayerContext world = c.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setSeed("nitro-light-7");
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
		}).create()) {
			server = world.getServer();
			for (String k : new String[] {"weather clear", "gamerule doDaylightCycle false", "gamerule advance_time false", "gamerule doWeatherCycle false", "gamerule advance_weather false"}) server.runCommand(k);
			c.runOnClient(x -> {
				dev.nitrogenium.util.Ui.hideHud(x, true);
				LightSettings s = NitrogeniumConfig.get().shaders;
				s.enabled = true;
				s.apply(LightSettings.Preset.HIGH);
			});
			c.waitTicks(200);
			view("day", LightSettings.Look.NEUTRAL, 3000, "tp @a 0 120 0 40 -4");
			server.runCommand("fill -4 158 -4 4 158 4 minecraft:barrier");
			server.runCommand("fill -4 260 -4 4 260 4 minecraft:barrier");
			view("day-high", LightSettings.Look.NEUTRAL, 6000, "tp @a 0 159 0 90 5");
			view("over-clouds", LightSettings.Look.NEUTRAL, 6000, "tp @a 0 261 0 90 20");
			view("night-high", LightSettings.Look.NEUTRAL, 18000, "tp @a 0 159 0 150 5");
			view("sunset", LightSettings.Look.NEUTRAL, 12600, "tp @a 0 159 0 90 0");
			view("moon", LightSettings.Look.NEUTRAL, 18000, "tp @a 0 159 0 20 -50");
			c.runOnClient(x -> NitrogeniumConfig.get().renderScale = 0.3);
			view("vivid-30", LightSettings.Look.VIVID, 18000, "tp @a 0 159 0 150 5");
			view("other-30", LightSettings.Look.OTHER, 18000, "tp @a 0 159 0 -151 -10");
			view("noon-30", LightSettings.Look.NOON, 5000, "tp @a 0 159 0 -90 -20");
			c.runOnClient(x -> NitrogeniumConfig.get().shaders.softClouds = true);
			view("soft", LightSettings.Look.NEUTRAL, 3000, "tp @a 0 120 0 40 -4");
			c.runOnClient(x -> NitrogeniumConfig.get().shaders.softClouds = false);
			server.runCommand("weather rain");
			c.waitTicks(160);
			view("rain", LightSettings.Look.NEUTRAL, 6000, "tp @a 0 120 0 40 -4");
			server.runCommand("weather clear");
			c.runOnClient(x -> NitrogeniumConfig.get().shaders.heaven = false);
			view("plain-night", LightSettings.Look.NEUTRAL, 18000, "tp @a 0 159 0 20 -30");
			c.runOnClient(x -> NitrogeniumConfig.get().shaders.heaven = true);
			view("end-30", LightSettings.Look.NEUTRAL, 6000, "execute in minecraft:the_end run tp @a 60 80 0 66 -20");
			c.runOnClient(x -> NitrogeniumConfig.get().renderScale = 1.0);
			view("end", LightSettings.Look.NEUTRAL, 6000, "execute in minecraft:the_end run tp @a 0 140 0 66 -5");
			view("end-back", LightSettings.Look.NEUTRAL, 6000, "execute in minecraft:the_end run tp @a -60 90 30 -110 -4");
		}
	}
}
