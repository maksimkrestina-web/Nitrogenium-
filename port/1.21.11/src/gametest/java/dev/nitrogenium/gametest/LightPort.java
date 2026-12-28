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
			server.runCommand("fill -4 200 -4 4 200 4 minecraft:stone");
			view("night", LightSettings.Look.NEUTRAL, 18000, "tp @a 0 201 0 150 -28");
			view("other-night", LightSettings.Look.OTHER, 18000, "tp @a 0 201 0 -150 -24");
			c.waitTicks(0);
			view("vivid-night", LightSettings.Look.VIVID, 18000, "tp @a 0 201 0 150 -35");
			view("stone-night", LightSettings.Look.STONE, 18000, "tp @a 0 201 0 144 -30");
			c.waitTicks(200);
			c.runOnClient(x -> NitrogeniumConfig.get().shaders.cloudCover = 0);
			view("moon", LightSettings.Look.NEUTRAL, 18000, "tp @a 0 201 0 0 -58");
			c.runOnClient(x -> NitrogeniumConfig.get().renderScale = 0.3);
			c.runOnClient(x -> x.options.fov().set(30));
			server.runCommand("gamerule doDaylightCycle true");
			server.runCommand("gamerule advance_time true");
			view("moon-30-turning", LightSettings.Look.NEUTRAL, 18000, "tp @a 0 201 0 0 -58");
			c.runOnClient(x -> x.options.fov().set(70));
			c.runOnClient(x -> NitrogeniumConfig.get().renderScale = 1.0);
			view("end", LightSettings.Look.NEUTRAL, 6000, "execute in minecraft:the_end run tp @a 60 80 0 66 -20");
			c.waitTicks(260);
			c.takeScreenshot("06-end-later");
			view("end-far", LightSettings.Look.NEUTRAL, 6000, "execute in minecraft:the_end run tp @a 0 140 0 66 -12");
			view("end-back", LightSettings.Look.NEUTRAL, 6000, "execute in minecraft:the_end run tp @a -60 90 30 -110 -4");
		}
	}
}
