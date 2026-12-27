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
		say("%s: %s, gl error %s", name, ask(c -> FarWorld.state()), ask(c -> "" + (dev.nitrogenium.compat.GlContext.available() ? org.lwjgl.opengl.GL11.glGetError() : -1)));
		context.takeScreenshot(String.format(Locale.ROOT, "%02d-%s", number++, name));
	}

	private void land(String name) {
		context.waitTicks(4);
		for (int i = 0; i < 150 && !context.computeOnClient(c -> FarWorld.settled() && c.levelRenderer.hasRenderedAllSections()); i++) context.waitTicks(2);
		context.waitTicks(12);
		shot(name);
	}

	private void show(String name, java.util.function.Function<Minecraft, Screen> what) {
		context.runOnClient(client -> client.gui.setScreen(what.apply(client)));
		context.waitTicks(8);
		shot(name);
	}

	private void close() {
		context.runOnClient(client -> client.gui.setScreen(null));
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
		c.waitFor(client -> client.gui.overlay() == null, 2400);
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
			c.runOnClient(x -> { x.options.framerateLimit().set(260); });
			c.waitTicks(20);
			set(n -> { n.shaders.enabled = true; n.shaders.apply(LightSettings.Preset.HIGH); n.renderScale = 1.0; n.farDistance = 0; });
			// ---- colours and codes
			server.runCommand("tp @a -270 112 370 0 8");
			server.runCommand("gamemode spectator @a");
			server.runCommand("time set 5000");
			c.waitTicks(60);
			show("palette-empty", x -> new dev.nitrogenium.util.preset.PaletteScreen(null));
			for (int k = 0; k < 4; k++) {
				int seed = 11 + k * 7;
				c.runOnClient(x -> dev.nitrogenium.util.preset.Preset.surprise(NitrogeniumConfig.get().shaders, new java.util.Random(seed)));
				for (int h : new int[]{5000, 12600, 18500}) {
					if (k > 1 && h != 5000) continue;
					c.runOnClient(x -> dev.nitrogenium.render.light.Lighting.hour = h);
					c.waitTicks(25);
					shot("surprise-" + k + "-" + h);
				}
			}
			String code = ask(x -> dev.nitrogenium.util.preset.Preset.write(NitrogeniumConfig.get().shaders));
			say("code: %s", code);
			c.runOnClient(x -> dev.nitrogenium.util.preset.Presets.save(x, "Test: preset / 1", new dev.nitrogenium.util.preset.PresetScreen(null)));
			c.waitTicks(30);
			shot("presets");
			say("files: %s", ask(x -> String.join(", ", dev.nitrogenium.util.preset.Presets.folder(x).toFile().list())));
			set(n -> n.shaders.applyLook(LightSettings.Look.NEUTRAL));
			show("try", x -> new dev.nitrogenium.util.preset.TryScreen(null, code, null));
			c.runOnClient(x -> x.gui.screen().onClose());
			c.waitTicks(20);
			say("back: %s %s", ask(x -> "" + NitrogeniumConfig.get().shaders.own.on), ask(x -> "" + NitrogeniumConfig.get().shaders.look));
			// ---- water in a colour, his picture in it, his shadow
			c.runOnClient(x -> {
				var o = NitrogeniumConfig.get().shaders.own;
				o.on = true;
				o.all = LightSettings.Colors.none();
				o.all[LightSettings.Colors.WATER] = 0xB040FF;
				o.all[LightSettings.Colors.CLOUDS] = 0xFFB0C0;
			});
			for (int y = 63; y < 105; y += 14) server.runCommand("fill -290 " + y + " 316 -260 " + (y + 13) + " 376 air");
			server.runCommand("fill -290 62 316 -260 62 376 grass_block");
			server.runCommand("fill -290 58 330 -260 61 356 sand");
			server.runCommand("fill -290 60 330 -260 62 356 water");
			server.runCommand("tp @a -275 65 368 180 14");
			c.waitTicks(80);
			shot("water-colour");
			set(n -> { n.shaders.own.on = false; n.cuprumStep = 5; });
			for (int k = 0; k < 6 && !state().contains("now 7"); k++) {
				server.runCommand("tp @a -275 63 " + (362 - k) + " 180 12");
				c.waitTicks(20);
				call(0);
				c.waitTicks(15);
			}
			say("water: %s", state());
			look();
			c.waitTicks(20);
			shot("mirror");
			end();
			set(n -> n.cuprumStep = 3);
			server.runCommand("gamemode survival @a");
			server.runCommand("time set 10800");
			server.runCommand("tp @a -270 100 370 -90 35");
			server.runCommand("fill -290 99 350 -250 99 390 grass_block");
			server.runCommand("fill -290 100 350 -250 104 390 air");
			c.waitTicks(60);
			call(1);
			say("shade: %s", state());
			c.waitTicks(12);
			shot("shade");
			end();
			// ---- a film with the interface, one with somebody in it
			set(n -> { n.cuprumStep = 9; n.cuprumFilmed = false; });
			server.runCommand("gamemode survival @a");
			server.runCommand("time set 5000");
			server.runCommand("give @a diamond_sword");
			server.runCommand("give @a torch 32");
			server.runCommand("tp @a -270 100 370 0 5");
			c.waitTicks(40);
			for (int k = 0; k < 2; k++) {
				int face = k == 0 ? 2 : 0;
				c.runOnClient(x -> {
					Film.setPoint(x);
					Film.TRACK.clear();
					var p = x.player.getEyePosition();
					Film.TRACK.set(p.x, p.y + 4, p.z, 0, 10);
					Film.TRACK.set(p.x + 5, p.y + 5, p.z + 6, 25, 10);
					Film.WISH.lines = 720;
					Film.WISH.seconds = 2;
					Film.WISH.ultra = false;
					Film.WISH.face = face;
				});
				if (k == 0) show("film-screen", x -> new FilmScreen(null));
				else show("film-screen-2", x -> new FilmScreen(null));
				c.runOnClient(x -> Film.shoot(x));
				for (int i = 0; i < 4000; i++) {
					c.waitTicks(2);
					if (c.computeOnClient(x -> !Film.busy() && Film.result() != null)) break;
				}
				say("film %d: %s, filmed %s", k, ask(x -> Film.result().getString()), ask(x -> "" + NitrogeniumConfig.get().cuprumFilmed));
				int n = k;
				c.waitTicks(10);
				c.runOnClient(x -> {
					try {
						var from = x.gameDirectory.toPath().resolve("films");
						for (String f : from.toFile().list()) java.nio.file.Files.copy(from.resolve(f), x.gameDirectory.toPath().resolve("screenshots/film" + n + (f.contains("clean") ? "-clean" : "") + ".mp4.png"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
						for (String f : from.toFile().list()) java.nio.file.Files.delete(from.resolve(f));
					} catch (Exception e) {
						say("no film: %s", e);
					}
				});
				close();
				c.waitTicks(30);
			}
			say("player: %s", ask(x -> x.player.position() + " " + x.gameMode.getPlayerMode() + " gui " + x.gui.hud.isHidden() + " scale " + x.getWindow().getGuiScale()));
			shot("last");
		}
		say("end");
	}

	private void end() {
		context.runOnClient(x -> Cuprum.leave());
		context.waitTicks(5);
	}

	private void look() {
		context.runOnClient(x -> {
			double[] a = Cuprum.point();
			var e = x.player.getEyePosition();
			x.player.setYRot((float) Math.toDegrees(Math.atan2(-(a[0] - e.x), a[2] - e.z)));
			x.player.setXRot((float) -Math.toDegrees(Math.atan2(a[1] - e.y, Math.hypot(a[0] - e.x, a[2] - e.z))));
		});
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
