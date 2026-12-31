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
		c.getInput().resizeWindow(854, 480);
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
			c.waitTicks(200);
			LightSettings.Look[] looks = LightSettings.Look.values();
			String day = "tp @a -263.5 74 329.5 40 -2", shore = "tp @a -263.5 74 329.5 -90 -4", west = "tp @a -263.5 74 329.5 90 -4", moon = "tp @a -263.5 86 329.5 0 -58", ground = "tp @a -263.5 72 329.5 -60 24";
			c.runOnClient(x -> NitrogeniumConfig.get().shaders.enabled = true);
			String[] places = {day, shore, ground, west, shore, "tp @a -263.5 74 329.5 -90 -22", moon, moon, "execute in minecraft:the_end run tp @a 60 80 0 66 -18"};
			int[] times = {2500, 4000, 4000, 12500, 12500, 15500, 18000, 24000 * 3 + 18000, 6000};
			String[] names = {"day", "shore", "ground", "dusk", "duskback", "night", "moon", "crescent", "end"};
			boolean first = true;
			for (String w : System.getProperty("van.looks", "NEUTRAL:03567,OTHER:0").split(",")) {
				LightSettings.Look l = LightSettings.Look.valueOf(w.split(":")[0]);
				String which = w.contains(":") ? w.split(":")[1] : "01234567";
				for (char q : which.toCharArray()) {
					int k = q - '0';
					view(l.name().toLowerCase(Locale.ROOT) + "-" + names[k], l, times[k], places[k], first ? 80 : q == '8' ? 200 : 24);
					first = false;
				}
			}
		}
	}
}
