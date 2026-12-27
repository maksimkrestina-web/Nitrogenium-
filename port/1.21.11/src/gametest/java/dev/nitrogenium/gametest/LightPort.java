package dev.nitrogenium.gametest;

import dev.nitrogenium.config.FarProfile;
import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.far.Far;
import dev.nitrogenium.far.FarScreen;
import dev.nitrogenium.far.FarWorld;
import dev.nitrogenium.film.*;
import dev.nitrogenium.film.*;
import dev.nitrogenium.gui.NitrogeniumOptionsScreen;
import dev.nitrogenium.gui.OptionPages;
import dev.nitrogenium.gui.theme.Palette;
import dev.nitrogenium.util.map.Waypoints;
import java.util.Locale;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import dev.nitrogenium.egg.Cuprum;
import dev.nitrogenium.render.light.LightSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;

/** What is new in 3.0, once each, in any version of the game. */
public class LightPort implements FabricClientGameTest {
	private ClientGameTestContext context;
	private int number;

	private static void say(String s, Object... a) {
		System.out.println("[Light] " + String.format(Locale.ROOT, s, a));
	}

	private String ask(java.util.function.Function<Minecraft, String> what) {
		return context.computeOnClient(c -> what.apply(c));
	}

	private void set(Consumer<NitrogeniumConfig> what) {
		context.runOnClient(c -> what.accept(NitrogeniumConfig.get()));
	}

	private void shot(String name) {
		say("%s: %s, gl error %s", name, ask(c -> FarWorld.state()), ask(c -> "" + org.lwjgl.opengl.GL11.glGetError()));
		context.takeScreenshot(String.format(Locale.ROOT, "%02d-%s", number++, name));
	}

	private void land(String name) {
		context.waitTicks(4);
		for (int i = 0; i < 150 && !context.computeOnClient(c -> FarWorld.settled() && c.levelRenderer.hasRenderedAllSections()); i++) context.waitTicks(2);
		context.waitTicks(12);
		shot(name);
	}

	private void show(String name, java.util.function.Function<Minecraft, Screen> what) {
		context.runOnClient(client -> client.setScreen(what.apply(client)));
		context.waitTicks(8);
		shot(name);
	}

	private void close() {
		context.runOnClient(client -> client.setScreen(null));
		context.waitTicks(3);
	}

	@Override
	public void runTest(ClientGameTestContext c) {
		context = c;
		c.runOnClient(client -> {
			client.options.renderDistance().set(9);
			client.options.simulationDistance().set(5);
			client.options.enableVsync().set(false);
			client.options.pauseOnLostFocus = false;
			client.options.guiScale().set(2);
			NitrogeniumConfig n = NitrogeniumConfig.get();
			FarProfile.MAXIMUM.apply(n);
			n.renderScale = 0.4;
			n.shaders.enabled = true;
			n.governorEnabled = false;
			n.minimap = false;
			n.farDistance = 0;
			n.farHaze = NitrogeniumConfig.FarHaze.NORMAL;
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
			for (String q : new String[]{"gamerule advance_time false", "gamerule doDaylightCycle false", "gamerule advance_weather false", "gamerule doWeatherCycle false", "weather clear", "gamerule doMobSpawning false", "gamerule spawn_mobs false", "time set 18000", "gamemode spectator @a", "tp @a -263.5 86 329.5 150 -14"}) server.runCommand(q);
			set(n -> { n.renderScale = 1.0; n.shaders.apply(LightSettings.Preset.HIGH); n.shaders.applyLook(LightSettings.Look.NEUTRAL); n.shaders.cloudCover = 0.2; });
			c.waitTicks(100);
			for (int k = 0; k < 40 && !ask(x -> "" + dev.nitrogenium.render.light.Lighting.finished()).equals("true"); k++) c.waitTicks(10);
			say("fail %s", ask(x -> "" + dev.nitrogenium.render.light.Lighting.failure()));
			land("neutral");
			LightSettings.Look[] looks = LightSettings.Look.values();
			for (int day = 0; day < 2; day++) {
				server.runCommand("time set " + (day == 0 ? 12280 : 2300));
				for (int k = 0; k < 18; k++) {
					if (day == 1 && java.util.List.of(1, 3, 9, 11, 15, 16).contains(k)) continue;
					LightSettings.Look l = looks[k];
					set(n -> { n.shaders.applyLook(l); n.shaders.cloudCover = 0.30; });
					server.runCommand("tp @a -263.5 " + (day == 0 ? "86 329.5 90 -14" : "78 329.5 -100 -24"));
					c.waitTicks(k == 0 ? 120 : 30);
					c.runOnClient(client -> client.gui.getChat().clearMessages(true));
					c.waitTicks(3);
					shot((day == 0 ? "dusk-" : "day-") + l.name().toLowerCase(Locale.ROOT));
				}
			}
			server.runCommand("time set 12950");
			set(n -> n.shaders.applyLook(LightSettings.Look.NEUTRAL));
			c.waitTicks(80);
			shot("after-sunset");
			server.runCommand("time set 11000");
			set(n -> n.shaders.applyLook(LightSettings.Look.VIVID));
			server.runCommand("tp @a -263.5 86 329.5 -90 -18");
			c.waitTicks(80);
			shot("rainbow");
			for (LightSettings.Preset q : new LightSettings.Preset[]{LightSettings.Preset.LOW, LightSettings.Preset.MEDIUM, LightSettings.Preset.ULTRA}) {
				set(n -> { n.shaders.apply(q); n.shaders.applyLook(LightSettings.Look.NEUTRAL); });
				server.runCommand("time set 1500");
				server.runCommand("tp @a -263.5 74 329.5 40 4");
				c.waitTicks(80);
				shot("quality-" + q.name().toLowerCase(Locale.ROOT));
			}
			say("fail %s", ask(x -> "" + dev.nitrogenium.render.light.Lighting.failure()));
		}
		say("end");
	}
}
