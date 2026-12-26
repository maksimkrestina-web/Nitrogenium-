package dev.nitrogenium.gametest;

import dev.nitrogenium.config.FarProfile;
import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.far.Far;
import dev.nitrogenium.far.FarScreen;
import dev.nitrogenium.far.FarWorld;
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
			s.setGenerateStructures(true);
		}).create()) {
			TestServerContext server = world.getServer();
			for (String s : new String[]{"gamerule send_command_feedback false", "gamerule spawn_mobs false", "gamerule advance_weather false",
					"time set 3500", "weather clear", "gamemode spectator @a", "tp @a -270 125 370 0 14"}) server.runCommand(s);
			c.waitTicks(200);
			server.runCommand("execute positioned over motion_blocking run fill -274 ~2 374 -262 ~2 386 grass_block");
			for (int k = 0; k < 6; k++) server.runCommand("execute positioned " + (-272 + k * 2) + " 0 380 positioned over motion_blocking run summon cow ~ ~ ~");
			c.runOnClient(x -> { x.options.hideGui = false; x.options.framerateLimit().set(260); });
			c.waitTicks(20);
			set(n -> { n.shaders.enabled = false; n.renderScale = 1.0; });
			server.runCommand("tp @a -270 100 370 0 5");
			server.runCommand("execute as @a at @s positioned over motion_blocking run tp @s ~ ~14 ~ 0 5");
			server.runCommand("gamemode spectator @a");
			server.runCommand("time set 18000");
			c.waitTicks(60);
			land("ready");
			call(1);
			aim();
			c.waitTicks(30);
			shot("light");
			away();
			set(n -> { n.shaders.enabled = true; n.renderScale = 0.4; });
			c.waitTicks(80);
			call(1); // the next chapter is the herd: it waits for animals
			server.runCommand("time set 4000");
			server.runCommand("gamemode creative @a");
			server.runCommand("execute as @a at @s run fill ~-6 ~-2 ~-3 ~6 ~-2 ~14 grass_block");
			server.runCommand("execute as @a at @s run fill ~-6 ~-1 ~-3 ~6 ~4 ~14 air");
			server.runCommand("execute as @a at @s run tp @s ~ ~-1 ~ 0 12");
			c.waitTicks(20);
			for (String o : new String[]{"~-3 ~ ~7", "~-1 ~ ~9", "~1 ~ ~6", "~3 ~ ~8"}) server.runCommand("execute as @a at @s run summon cow " + o);
			for (int k = 0; k < 40 && !state().contains("now 2"); k++) c.waitTicks(3);
			say("herd: %s", state());
			c.waitTicks(28);
			say("looking: %s", state());
			shot("herd-look");
			c.waitTicks(80);
			shot("herd-after");
			server.runCommand("gamemode spectator @a");
			server.runCommand("execute as @a at @s run tp @s ~ ~8 ~");
			c.waitTicks(40);
			call(1);
			aim();
			c.waitTicks(50);
			shot("figure");
			away();
			for (int k = 0; k < 2; k++) { // light, figure
				if (k == 0) server.runCommand("time set 18000");
				else server.runCommand("time set 11500");
				c.waitTicks(40);
				call(1);
				aim();
				c.waitTicks(50);
				shot(k == 0 ? "light-shaders" : "figure-near");
				away();
			}
			server.runCommand("time set 5000");
			c.waitTicks(30);
			call(0);
			c.waitTicks(30);
			shot("photo-before");
			c.runOnClient(x -> net.minecraft.client.Screenshot.grab(x.gameDirectory, x.getMainRenderTarget(), t -> say("message: %s", t.getString())));
			c.waitTicks(20);
			say("photo: %s, files %s", state(), ask(x -> String.join(", ", x.gameDirectory.toPath().resolve("screenshots").toFile().list())));
			c.waitTicks(10);
			call(1);
			aim();
			c.waitTicks(50);
			shot("face");
			double[] at = at();
			server.runCommand(String.format(Locale.ROOT, "tp @a %.1f %.1f %.1f", at[0] - 4, at[1] + 0.2, at[2] - 5));
			c.waitTicks(4);
			for (int k = 0; k < 6; k++) {
				aim();
				c.waitTicks(k == 0 ? 1 : 9);
				shot("gone-" + k);
			}
			c.waitTicks(20);
			shot("thanks");
			say("found: %s", ask(x -> "" + NitrogeniumConfig.get().cuprumFound));
			server.runCommand("tp @a -270 112 370 0 8");
			set(n -> n.shaders.applyLook(LightSettings.Look.CUPRUM));
			for (int t : new int[]{5000, 12500, 18000}) {
				server.runCommand("time set " + t);
				c.waitTicks(60);
				shot("style-" + t);
			}
			show("options", x -> new NitrogeniumOptionsScreen(null));
		}
		say("end");
	}

	private String state() {
		return ask(x -> Cuprum.state());
	}

	private double[] at() {
		String[] s = state().split(", at ")[1].split(" ");
		return new double[]{Double.parseDouble(s[0]), Double.parseDouble(s[1]), Double.parseDouble(s[2])};
	}

	private void call(int wait) {
		context.runOnClient(x -> Waypoints.addHere(x, "Cuprum"));
		context.waitTicks(25);
		for (int k = 0; k < 40 && wait > 0 && state().contains("now 0"); k++) context.waitTicks(5);
		say("called: %s", state());
	}

	private void aim() {
		double[] at = at();
		context.runOnClient(x -> {
			var e = x.player.getEyePosition();
			double dx = at[0] - e.x, dy = at[1] + 1.2 - e.y, dz = at[2] - e.z;
			x.player.setYRot((float) Math.toDegrees(Math.atan2(-dx, dz)));
			x.player.setXRot((float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
		});
	}

	private void away() {
		say("away: %s", state());
		context.runOnClient(x -> x.player.setYRot(x.player.getYRot() + 150));
		context.waitTicks(40);
		say("gone: %s", state());
	}
}
