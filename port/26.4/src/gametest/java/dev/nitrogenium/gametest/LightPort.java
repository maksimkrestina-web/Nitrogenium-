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
			for (int i = 0; i < 18; i++) view(looks[i].name().toLowerCase(Locale.ROOT), looks[i], 4000, "tp @a 19.5 64 50.5 318 -4", 45);
			view("rainbow", LightSettings.Look.SUMMER, 1200, "tp @a 19.5 74 50.5 90 -14", 50);
			for (int i : new int[] {0, 5, 8, 11, 12}) view("night-" + looks[i].name().toLowerCase(Locale.ROOT), looks[i], 15500, "tp @a 19.5 64 50.5 318 -4", 45);
			// under a roof with an open side: nothing may fall inside
			server.runCommand("fill 14 63 45 26 63 57 oak_planks");
			server.runCommand("fill 14 68 45 26 68 57 oak_planks");
			server.runCommand("fill 14 64 45 26 67 45 oak_planks");
			view("roof", LightSettings.Look.NEON, 15500, "tp @a 19.5 64 47.5 0 0", 45);
			server.runCommand("fill 14 63 45 26 68 57 air");
			server.runCommand("weather thunder 1000000");
			c.waitTicks(130);
			c.runOnClient(x -> NitrogeniumConfig.get().shaders.applyLook(LightSettings.Look.BLOOD));
			server.runCommand("tp @a 19.5 64 50.5 318 -4");
			c.waitTicks(40);
			server.runCommand("summon lightning_bolt 60 70 100");
			c.waitTicks(3);
			c.takeScreenshot("25-bolt");
			c.runOnClient(x -> NitrogeniumConfig.get().renderScale = 0.3);
			view("stone-30", LightSettings.Look.STONE, 4000, "tp @a 19.5 64 50.5 318 -4", 60);
			c.runOnClient(x -> NitrogeniumConfig.get().shaders.ownWeather = false);
			view("game", LightSettings.Look.NEUTRAL, 4000, "tp @a 19.5 64 50.5 318 -4", 60);
		}
	}
}
