package dev.nitrogenium.gametest;

import dev.nitrogenium.bench.*;
import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.render.light.LightSettings;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;

/** The search for settings and the comparison, as a player goes through them. */
public class LightPort implements FabricClientGameTest {
	private ClientGameTestContext context;
	private int number;

	private static void say(String s, Object... a) {
		System.out.println("[Light] " + String.format(Locale.ROOT, s, a));
	}

	private void shot(String name) {
		context.takeScreenshot(String.format(Locale.ROOT, "%02d-%s", number++, name));
	}

	private String state() {
		return context.computeOnClient(c -> {
			NitrogeniumConfig n = NitrogeniumConfig.get();
			return n.shaders.enabled + " " + n.shaders.preset + " " + n.renderScale + " rd " + c.options.renderDistance().get() + " way " + n.drawBackend + " fps " + n.targetFps + " governor " + n.governorEnabled + " limit " + c.options.framerateLimit().get();
		});
	}

	private void press(int nth) {
		context.runOnClient(c -> {
			var all = c.screen.children();
			var b = (net.minecraft.client.gui.components.AbstractWidget) all.get(nth);
			c.screen.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(b.getX() + 5, b.getY() + 5, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false);
		});
		context.waitTicks(4);
	}

	private void until(String what) {
		context.waitTicks(20);
		shot(what + "-running");
		int i = 0;
		while (i++ < 1200 && context.computeOnClient(c -> Benchmark.running())) context.waitTicks(5);
		say("%s took %d ticks", what, i * 5);
		context.waitTicks(10);
	}

	@Override
	public void runTest(ClientGameTestContext c) {
		context = c;
		c.runOnClient(client -> {
			client.options.renderDistance().set(8);
			client.options.simulationDistance().set(5);
			client.options.guiScale().set(3);
			client.options.pauseOnLostFocus = false;
			client.getLanguageManager().setSelected("ru_ru");
			client.options.languageCode = "ru_ru";
			client.reloadResourcePacks();
		});
		c.waitTicks(20);
		c.waitFor(client -> client.getOverlay() == null, 2400);
		c.getInput().resizeWindow(1280, 720);
		c.waitTicks(10);
		try (TestSingleplayerContext world = c.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setSeed("nitro-light-7");
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
		}).create()) {
			TestServerContext server = world.getServer();
			server.runCommand("time set 2500");
			server.runCommand("gamemode creative @a");
			c.waitTicks(300);
			c.runOnClient(client -> {
				client.options.framerateLimit().set(260);
				client.options.enableVsync().set(false);
				client.player.setYRot(120);
				client.player.setXRot(6);
			});
			String[] what = {"off", "on", "on far 0", "on far 0 leaves plain", "on far 0 vanilla terrain", "on vanilla terrain", "on far 0 single", "on far 0 all", "on far no plants no shapes", "on", "off"};
			for (String w : what) {
				c.runOnClient(client -> {
					NitrogeniumConfig n = NitrogeniumConfig.get();
					n.governorEnabled = false;
					n.dynamicResolution = false;
					n.farDistance = w.contains("far 0") || w.equals("off") ? 0 : -1;
					n.farPlants = w.contains("no plants") ? NitrogeniumConfig.FarPlants.OFF : NitrogeniumConfig.FarPlants.NEAR;
					n.farShapes = !w.contains("no plants");
					boolean on = !w.equals("off");
					n.leavesCulling = on && !w.contains("leaves plain");
					n.entityCulling = n.blockEntityCulling = n.animateOnlyVisible = on;
					n.drawBackend = on && !w.contains("vanilla") ? NitrogeniumConfig.DrawBackend.AUTO : NitrogeniumConfig.DrawBackend.VANILLA;
					n.autoWay = w.contains("single") ? NitrogeniumConfig.DrawWay.SINGLE : w.contains("all") ? NitrogeniumConfig.DrawWay.ALL : null;
					n.autoWayFor = n.autoWay == null ? "" : dev.nitrogenium.terrain.DrawChoice.device();
					dev.nitrogenium.terrain.Terrain.requestReload();
				});
				c.waitTicks(140);
				double sum = 0;
				for (int i = 0; i < 8; i++) {
					c.waitTicks(20);
					sum += c.computeOnClient(x -> x.getFps());
				}
				say("%-30s %.1f fps, %s %d", w, sum / 8, c.computeOnClient(x -> dev.nitrogenium.terrain.DrawChoice.way().toString()), c.computeOnClient(x -> dev.nitrogenium.far.FarWorld.distance()));
				shot(w.replace(' ', '-'));
			}
		}
	}
}
