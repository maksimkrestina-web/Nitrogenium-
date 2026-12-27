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
			for (int k : new int[]{0, 1, 2, 3, 4, 6, 8, 11, 13, 14, 16, 17}) {
				LightSettings.Look l = looks[k];
				set(n -> { n.shaders.applyLook(l); n.shaders.cloudCover = 0.12; });
				int yaw = switch (l) { case SUMMER -> -62; case NEON, BLOOD, DUNE, CUPRUM -> 0; case OTHER -> 200; case NOIR, COLD, DEEP -> 180; case STONE -> 72; case NEUTRAL -> 96; default -> 150; };
				int pitch = switch (l) { case BLOOD, DUNE, NEON -> -48; case DEEP -> -50; case STONE, NEUTRAL -> -38; default -> -20; };
				server.runCommand("tp @a -263.5 86 329.5 " + yaw + " " + pitch);
				c.waitTicks(70);
				for (int g = 0; g < 200 && !ask(x -> "" + dev.nitrogenium.render.light.Lighting.farLights()).equals("1.0"); g++) c.waitTicks(4);
				shot(l.name().toLowerCase(Locale.ROOT));
			}
			set(n -> n.shaders.applyLook(LightSettings.Look.NEUTRAL));
			server.runCommand("execute in minecraft:the_end run tp @a 100.5 51 0.5 90 -8");
			c.waitTicks(200);
			land("end-arrive");
			server.runCommand("execute in minecraft:the_end run tp @a 62 74 -34 82 -6");
			c.waitTicks(120);
			land("end-island");
			server.runCommand("execute in minecraft:the_end run tp @a -34 64 22 70 -18");
			c.waitTicks(100);
			land("end-back");
			server.runCommand("execute in minecraft:the_end run tp @a 0 130 60 160 40");
			c.waitTicks(100);
			land("end-above");
			set(n -> n.shaders.apply(LightSettings.Preset.ULTRA));
			server.runCommand("execute in minecraft:the_end run tp @a 58 70 -10 100 -14");
			c.waitTicks(260);
			land("end-ultra");
			set(n -> n.shaders.apply(LightSettings.Preset.HIGH));
			server.runCommand("execute in minecraft:the_end run tp @a 1000 80 0 90 -4");
			c.waitTicks(200);
			land("end-outer");
			say("fail %s", ask(x -> "" + dev.nitrogenium.render.light.Lighting.failure()));
		}
		say("end");
	}
}
