package dev.nitrogenium.gametest;

import dev.nitrogenium.gametest.harness.ClientGameTestContext;
import dev.nitrogenium.gametest.harness.TestSingleplayerContext;

import dev.nitrogenium.gametest.harness.*;
import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.render.light.*;
import java.util.Locale;
import org.lwjgl.opengl.*;

public class LightPort {
	private static void say(String s, Object... a) {
		System.out.println("[Light] " + String.format(Locale.ROOT, s, a));
	}

	public void runTest(ClientGameTestContext c) {
		c.runOnClient(client -> {
			client.options.renderDistance().set(6);
			client.options.pauseOnLostFocus = false;
			NitrogeniumConfig.get().farDistance = 0;
		});
		c.runOnClient(client -> client.getWindow().setWindowed(1280, 720));
		try (TestSingleplayerContext world = c.createWorld("nitro-light-7")) {
			TestSingleplayerContext.Server server = world.getServer();
			for (String k : new String[] {"time set 3000", "weather clear", "gamerule doDaylightCycle false"}) server.runCommand(k);
			c.runOnClient(x -> {
				x.options.hideGui = true;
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
