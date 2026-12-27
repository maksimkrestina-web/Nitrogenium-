package dev.nitrogenium.gametest;

import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.far.*;
import java.util.Locale;
import java.util.Properties;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;

/** Several worlds behind one address. */
public class LightPort implements FabricClientGameTest {
	private int number;

	private static void say(String s, Object... a) {
		System.out.println("[Light] " + String.format(Locale.ROOT, s, a));
	}

	private void visit(ClientGameTestContext c, String seed, String what, Runnable between) {
		Properties p = new Properties();
		p.setProperty("level-seed", seed);
		p.setProperty("level-type", "minecraft:normal");
		p.setProperty("level-name", "world-" + seed);
		p.setProperty("view-distance", "6");
		p.setProperty("max-tick-time", "-1");
		p.setProperty("spawn-protection", "0");
		p.setProperty("gamemode", "creative");
		try (TestDedicatedServerContext server = c.worldBuilder().setUseConsistentSettings(false).createServer(p)) {
			for (int k = 0; k < (between == null ? 1 : 2); k++) {
				try (TestServerConnection conn = server.connect()) {
					c.waitTicks(200);
					for (int i = 0; i < 15 && c.computeOnClient(x -> Far.pending()) != 0; i++) c.waitTicks(10);
					c.waitTicks(100);
					say("%s, visit %d: local %s, %s; far %s; distance %d", what, k, c.computeOnClient(x -> x.isLocalServer()), c.computeOnClient(x -> Far.state()), c.computeOnClient(x -> FarWorld.state()), c.computeOnClient(x -> x.options.getEffectiveRenderDistance()));
					if (k == 0) {
						server.runCommand("execute as @a at @s run tp @s ~200 120 ~ -90 20");
						c.waitTicks(400);
						server.runCommand("execute as @a at @s run tp @s ~-200 130 ~ -90 15");
						c.waitTicks(300);
						say("%s, after a flight: far %s", what, c.computeOnClient(x -> FarWorld.state()));
					}
					c.runOnClient(x -> x.options.hideGui = true);
					c.takeScreenshot(String.format(Locale.ROOT, "%02d-%s-%d", number++, what, k));
				}
				c.waitTicks(40);
				if (k == 0 && between != null) between.run();
			}
		}
		c.waitTicks(40);
		list();
	}

	private static void list() {
		try (var d = java.nio.file.Files.walk(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("nitrogenium").resolve("far"), 2)) {
			StringBuilder b = new StringBuilder();
			for (var p : (Iterable<java.nio.file.Path>) d::iterator) b.append(p.getParent().getFileName()).append('/').append(p.getFileName()).append(' ');
			say("folders: %s", b);
		} catch (java.io.IOException e) {
			say("%s", e);
		}
	}

	@Override
	public void runTest(ClientGameTestContext c) {
		c.runOnClient(client -> {
			client.options.renderDistance().set(8);
			client.options.simulationDistance().set(5);
			client.options.pauseOnLostFocus = false;
			NitrogeniumConfig.get().farDistance = 32;
		});
		c.getInput().resizeWindow(1280, 720);
		visit(c, "nitro-light-7", "first", null);
		visit(c, "another-land", "second", () -> {
			// a server that sends another number every time
			try (var d = java.nio.file.Files.walk(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("nitrogenium").resolve("far"), 2)) {
				for (var p : (Iterable<java.nio.file.Path>) d::iterator) if (p.getFileName().toString().contains("@")) java.nio.file.Files.move(p, p.resolveSibling(p.getFileName().toString().replaceAll("@.*", "@abcdef")));
			} catch (java.io.IOException e) {
				say("%s", e);
			}
		});
		visit(c, "nitro-light-7", "first-again", null);
	}
}
