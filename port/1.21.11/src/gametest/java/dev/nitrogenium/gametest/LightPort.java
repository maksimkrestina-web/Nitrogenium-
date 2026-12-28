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
			client.options.renderDistance().set(10);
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
			for (String k : new String[] {"weather clear", "gamerule doDaylightCycle false", "gamerule advance_time false", "gamerule doWeatherCycle false", "gamerule advance_weather false", "gamerule doMobSpawning false", "gamerule spawn_mobs false", "gamemode spectator @a", "tp @a -263.5 86 329.5 150 -14"}) server.runCommand(k);
			c.runOnClient(x -> {
				dev.nitrogenium.util.Ui.hideHud(x, true);
				LightSettings s = NitrogeniumConfig.get().shaders;
				s.enabled = true;
				s.apply(LightSettings.Preset.HIGH);
			});
			c.waitTicks(300);
			LightSettings.Look[] looks = LightSettings.Look.values();
			for (int i = 0; i < 18; i++) view("day-" + looks[i].name().toLowerCase(Locale.ROOT), looks[i], 2500, "tp @a -263.5 74 329.5 40 -2", 50);
			for (int i : new int[] {0, 6, 7, 8, 11, 12}) view("dusk-" + looks[i].name().toLowerCase(Locale.ROOT), looks[i], 12500, "tp @a -263.5 74 329.5 90 -4", 50);
			for (int i : new int[] {0, 2, 8, 11, 14}) view("night-" + looks[i].name().toLowerCase(Locale.ROOT), looks[i], 15500, "tp @a -263.5 74 329.5 -90 -22", 50);
			c.runOnClient(x -> NitrogeniumConfig.get().shaders.cloudCover = 0.1);
			for (int k = 0; k < 8; k += 1) if (k != 4) view("moon" + k, LightSettings.Look.NEUTRAL, 24000 * k + 18000, "tp @a -263.5 86 329.5 0 -58", 30);
			c.runOnClient(x -> NitrogeniumConfig.get().shaders.cloudCover = 0.42);
			view("end", LightSettings.Look.NEUTRAL, 6000, "execute in minecraft:the_end run tp @a 60 80 0 66 -18", 260);
			view("end-high", LightSettings.Look.NEUTRAL, 6000, "execute in minecraft:the_end run tp @a 0 140 0 80 -10", 60);
			view("end-back", LightSettings.Look.NEUTRAL, 6000, "execute in minecraft:the_end run tp @a -60 90 30 -110 -4", 60);
			c.runOnClient(x -> NitrogeniumConfig.get().renderScale = 0.3);
			view("end-30", LightSettings.Look.NEUTRAL, 6000, "execute in minecraft:the_end run tp @a 60 80 0 66 -18", 90);
			view("day-30", LightSettings.Look.SUMMER, 2500, "execute in minecraft:overworld run tp @a -263.5 74 329.5 40 -10", 160);
		}
	}
}
