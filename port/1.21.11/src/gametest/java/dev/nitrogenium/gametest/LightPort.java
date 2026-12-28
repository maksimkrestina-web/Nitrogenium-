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
			for (int i : new int[] {2, 10, 12, 14}) view(looks[i].name().toLowerCase(Locale.ROOT), looks[i], 4000, at, 45);
			view("night-noir", LightSettings.Look.NOIR, 15500, at, 45);
			view("night-blood", LightSettings.Look.BLOOD, 15500, at, 45);
			server.runCommand("weather clear");
			c.waitTicks(260);
			view("clear-dawn", LightSettings.Look.NEUTRAL, 23600, at, 45);
			view("clear-day", LightSettings.Look.NEUTRAL, 4000, at, 45);
		}
	}
}
