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
		c.waitTicks(130);
		c.takeScreenshot(String.format(Locale.ROOT, "%02d-%s", n++, name));
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		c = context;
		c.runOnClient(client -> {
			client.options.renderDistance().set(6);
			client.options.pauseOnLostFocus = false;
			NitrogeniumConfig.get().farDistance = 0;
		});
		c.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext world = c.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setSeed("nitro-light-7");
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
		}).create()) {
			server = world.getServer();
			for (String k : new String[] {"weather clear", "gamerule doDaylightCycle false", "gamerule advance_time false"}) server.runCommand(k);
			c.runOnClient(x -> {
				dev.nitrogenium.util.Ui.hideHud(x, true);
				LightSettings s = NitrogeniumConfig.get().shaders;
				s.enabled = true;
				s.apply(LightSettings.Preset.HIGH);
			});
			c.waitTicks(200);
			view("day", LightSettings.Look.NEUTRAL, 3000, "tp @a 0 120 0 40 -8");
			view("day-summer", LightSettings.Look.SUMMER, 5000, "tp @a 1500 120 600 200 -14");
			view("dusk", LightSettings.Look.WARM, 12300, "tp @a 1500 120 600 90 -8");
			view("other-day", LightSettings.Look.OTHER, 6000, "tp @a 0 120 0 -150 -22");
			view("other-night", LightSettings.Look.OTHER, 18000, "tp @a 0 120 0 -150 -22");
			view("moon", LightSettings.Look.NEUTRAL, 15500, "tp @a 0 120 0 -90 -35");
			view("night", LightSettings.Look.CINEMATIC, 18000, "tp @a 0 120 0 150 -30");
			c.runOnClient(x -> NitrogeniumConfig.get().renderScale = 0.4);
			view("night-40", LightSettings.Look.NEUTRAL, 18000, "tp @a 0 120 0 150 -30");
			server.runCommand("gamerule doDaylightCycle true");
			server.runCommand("gamerule advance_time true");
			c.waitTicks(80);
			c.takeScreenshot("08-night-40-turning");
			c.runOnClient(x -> NitrogeniumConfig.get().renderScale = 1.0);
			view("end", LightSettings.Look.NEUTRAL, 6000, "execute in minecraft:the_end run tp @a 60 80 0 66 -20");
			view("end-back", LightSettings.Look.NEUTRAL, 6000, "execute in minecraft:the_end run tp @a -60 90 30 -110 -4");
		}
	}
}
