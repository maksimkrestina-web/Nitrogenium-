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
			String day = "tp @a -263.5 74 329.5 40 -2", shore = "tp @a -263.5 74 329.5 -90 -4", west = "tp @a -263.5 74 329.5 90 -4", moon = "tp @a -263.5 86 329.5 0 -58", ground = "tp @a -263.5 72 329.5 -60 24";
			for (int k = 0; k < 2; k++) {
				boolean on = k == 1;
				c.runOnClient(x -> NitrogeniumConfig.get().shaders.enabled = on);
				String w = on ? "ours" : "game";
				view(w + "-day", looks[0], 2500, day, on ? 120 : 50);
				view(w + "-shore", looks[0], 4000, shore, 50);
				view(w + "-ground", looks[0], 4000, ground, 50);
				view(w + "-dusk", looks[0], 12500, west, 50);
				view(w + "-duskback", looks[0], 12500, shore, 50);
				view(w + "-night", looks[0], 15500, "tp @a -263.5 74 329.5 -90 -22", 50);
				view(w + "-moon", looks[0], 18000, moon, 50);
				view(w + "-crescent", looks[0], 24000 * 3 + 18000, moon, 50);
			}
			for (int i = 1; i < 18; i++) view("day-" + looks[i].name().toLowerCase(Locale.ROOT), looks[i], 2500, day, 40);
			for (int i : new int[] {1, 2, 3, 7, 8, 10, 11, 14}) view("dusk-" + looks[i].name().toLowerCase(Locale.ROOT), looks[i], 12500, west, 40);
			for (int i : new int[] {2, 8, 11, 14}) view("night-" + looks[i].name().toLowerCase(Locale.ROOT), looks[i], 15500, "tp @a -263.5 74 329.5 -90 -22", 40);
			view("shore-other", LightSettings.Look.OTHER, 4000, shore, 40);
		}
	}
}
