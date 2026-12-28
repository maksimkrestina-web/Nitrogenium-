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

	private void view(String name, LightSettings.Look look, int time, String place, int wait) {
		c.runOnClient(x -> NitrogeniumConfig.get().shaders.applyLook(look));
		server.runCommand("time set " + time);
		server.runCommand(place);
		c.waitTicks(wait);
		c.takeScreenshot(String.format(Locale.ROOT, "%02d-%s", n++, name));
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		c = context;
		c.runOnClient(client -> {
			client.options.renderDistance().set(8);
			client.options.pauseOnLostFocus = false;
			client.options.fov().set(80);
			NitrogeniumConfig.get().farDistance = 0;
		});
		c.getInput().resizeWindow(1120, 630);
		try (TestSingleplayerContext world = c.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setSeed("nitro-light-7");
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
		}).create()) {
			server = world.getServer();
			for (String k : new String[] {"gamerule doDaylightCycle false", "gamerule advance_time false", "gamerule doWeatherCycle false", "gamerule advance_weather false", "gamerule doMobSpawning false", "gamerule spawn_mobs false", "gamemode spectator @a", "tp @a 19.5 64 50.5 318 -4", "weather rain 1000000"}) server.runCommand(k);
			c.runOnClient(x -> {
				dev.nitrogenium.util.Ui.hideHud(x, true);
				LightSettings s = NitrogeniumConfig.get().shaders;
				s.enabled = true;
				s.apply(LightSettings.Preset.HIGH);
			});
			c.waitTicks(320);
			LightSettings.Look[] looks = LightSettings.Look.values();
			String at = "tp @a -263.5 74 329.5 -90 -8";
			server.runCommand(at);
			c.waitTicks(200);
			for (int i = 0; i < 17; i++) view(looks[i].name().toLowerCase(Locale.ROOT), looks[i], 4000, at, 45);
			view("rainbow", LightSettings.Look.SUMMER, 11300, "tp @a -263.5 74 329.5 -90 -14", 50);
			for (int i : new int[] {0, 5, 8, 11, 12, 14}) view("night-" + looks[i].name().toLowerCase(Locale.ROOT), looks[i], 15500, at, 45);
			c.runOnClient(x -> NitrogeniumConfig.get().renderScale = 0.3);
			view("scale-30", LightSettings.Look.STONE, 4000, at, 60);
			c.runOnClient(x -> NitrogeniumConfig.get().shaders.autoReduce = false);
			view("scale-30-whole", LightSettings.Look.STONE, 4000, at, 60);
			c.runOnClient(x -> NitrogeniumConfig.get().renderScale = 1.0);
			for (String k : new String[] {"-296 60 298 -265 91 329", "-296 60 330 -265 91 361", "-264 60 298 -233 91 329", "-264 60 330 -233 91 361"}) server.runCommand("fillbiome " + k + " minecraft:snowy_plains");
			c.waitTicks(60);
			for (int i : new int[] {0, 1, 2, 6, 8}) view("snow-" + looks[i].name().toLowerCase(Locale.ROOT), looks[i], 4000, at, 45);
			c.runOnClient(x -> NitrogeniumConfig.get().shaders.ownWeather = false);
			view("plain", LightSettings.Look.NEON, 4000, at, 45);
		}
	}
}
