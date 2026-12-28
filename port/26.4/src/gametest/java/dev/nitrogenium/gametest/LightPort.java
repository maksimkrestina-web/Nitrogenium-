package dev.nitrogenium.gametest;

import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.render.light.*;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import org.lwjgl.opengl.*;

public class LightPort implements FabricClientGameTest {
	private static void say(String s, Object... a) {
		System.out.println("[Light] " + String.format(Locale.ROOT, s, a));
	}

	@Override
	public void runTest(ClientGameTestContext c) {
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
			TestServerContext server = world.getServer();
			for (String k : new String[] {"time set 3000", "weather clear", "gamerule doDaylightCycle false"}) server.runCommand(k);
			c.runOnClient(x -> {
				x.gui.hud.isHidden() = true;
				LightSettings s = NitrogeniumConfig.get().shaders;
				s.enabled = true;
				s.apply(LightSettings.Preset.HIGH);
			});
			c.waitTicks(200);
			int n = 0;
			for (int[] at : new int[][] {{0, 0}, {1500, 600}, {-900, 2400}, {3000, -1200}}) {
				server.runCommand("execute as @a at @s run tp @s " + at[0] + " 150 " + at[1] + " " + n * 70 + " -12");
				c.waitTicks(160);
				c.takeScreenshot(String.format(Locale.ROOT, "%02d-high", n++));
			}
		}
	}
}
