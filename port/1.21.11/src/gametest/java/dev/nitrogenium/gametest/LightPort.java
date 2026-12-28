package dev.nitrogenium.gametest;

import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.render.light.*;
import java.util.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.*;
import net.minecraft.world.level.block.state.BlockState;

/** Scenes of the Nether for the stand. */
public class LightPort implements FabricClientGameTest {
	private TestServerContext server;
	private ClientGameTestContext c;
	private int n;

	private static void say(String s, Object... a) {
		System.out.println("[Light] " + String.format(Locale.ROOT, s, a));
	}

	private static double ray(net.minecraft.client.multiplayer.ClientLevel w, double x, double y, double z, double dx, double dy, double dz, int[] lava, BlockPos.MutableBlockPos p) {
		for (double t = 0; t < 90; t += 0.7) {
			BlockState s = w.getBlockState(p.set(x + dx * t, y + dy * t, z + dz * t));
			if (s.isAir()) continue;
			if (s.getBlock() == net.minecraft.world.level.block.Blocks.LAVA) lava[0]++;
			else if (!s.canOcclude() && t > 3) continue;
			return t;
		}
		return 90;
	}

	private double[] site(String biome, int seed, double lavaWeight) {
		return c.computeOnClient(x -> {
			var w = x.level;
			var at = x.player.blockPosition();
			Random r = new Random(seed);
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
			double best = -1;
			double[] out = {at.getX(), at.getY(), at.getZ(), 0, 0};
			int tried = 0;
			for (int i = 0; i < 400000 && tried < 2500; i++) {
				int bx = at.getX() + r.nextInt(97) - 48, bz = at.getZ() + r.nextInt(97) - 48, by = 32 + r.nextInt(60);
				if (!w.getBlockState(p.set(bx, by, bz)).canOcclude() || !w.getBlockState(p.set(bx, by + 1, bz)).isAir() || !w.getBlockState(p.set(bx, by + 2, bz)).isAir()) continue;
				if (!w.getBiome(p).unwrapKey().map(k -> k.toString().contains(":" + biome)).orElse(false)) continue;
				tried++;
				double ex = bx + 0.5, ey = by + 2.62, ez = bz + 0.5;
				double[] mean = new double[24];
				double[] near = new double[24];
				int[] lava = new int[24];
				for (int k = 0; k < 24; k++) {
					double yaw = Math.toRadians(k * 15), least = 90, sum = 0;
					int[] l = {0};
					for (double pitch : new double[] {-22, -8, 6, 18}) {
						double q = Math.toRadians(pitch), d = ray(w, ex, ey, ez, -Math.sin(yaw) * Math.cos(q), -Math.sin(q), Math.cos(yaw) * Math.cos(q), l, p);
						least = Math.min(least, d);
						sum += Math.min(d, 75);
					}
					mean[k] = sum / 4;
					near[k] = least;
					lava[k] = l[0];
				}
				for (int k = 0; k < 24; k++) {
					double s = 0, least = 90, l = 0;
					for (int j = -3; j <= 3; j++) {
						int q = Math.floorMod(k + j, 24);
						s += mean[q] / 7;
						least = Math.min(least, near[q]);
						l += lava[q] / 28.0;
					}
					s *= Math.min(1, least / 5);
					s += Math.min(l, 0.35) * lavaWeight;
					if (s > best) {
						best = s;
						out = new double[] {ex, by + 1, ez, k * 15 > 180 ? k * 15 - 360 : k * 15, 3};
					}
				}
			}
			say("%s: %d tried, best %.1f at %s", biome, tried, best, Arrays.toString(out));
			return out;
		});
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		c = context;
		c.runOnClient(client -> {
			client.options.renderDistance().set(8);
			client.options.pauseOnLostFocus = false;
			client.options.fov().set(75);
			NitrogeniumConfig.get().farDistance = 0;
		});
		c.getInput().resizeWindow(1120, 630);
		try (TestSingleplayerContext world = c.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setSeed("nitro-light-7");
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
		}).create()) {
			server = world.getServer();
			for (String k : new String[] {"difficulty peaceful", "gamerule doMobSpawning false", "gamerule spawn_mobs false", "gamemode spectator @a", "execute in the_nether run tp @a 0.5 70 0.5 0 0"}) server.runCommand(k);
			c.runOnClient(x -> {
				dev.nitrogenium.util.Ui.hideHud(x, true);
				LightSettings s = NitrogeniumConfig.get().shaders;
				s.enabled = true;
				s.apply(LightSettings.Preset.HIGH);
			});
			c.waitTicks(200);
			String[] names = {"nether_wastes", "crimson_forest", "warped_forest", "soul_sand_valley", "basalt_deltas"};
			for (int i = 0; i < names.length; i++) {
				String biome = names[i];
				double[] found = new double[3];
				server.runOnServer(s -> {
					var w = s.getLevel(net.minecraft.world.level.Level.NETHER);
					var p = w.findClosestBiome3d(b -> b.unwrapKey().map(k -> k.toString().contains(":" + biome)).orElse(false), new BlockPos(0, 60, 0), 3000, 32, 64);
					if (p != null) {
						found[0] = p.getFirst().getX();
						found[1] = p.getFirst().getY();
						found[2] = p.getFirst().getZ();
					}
				});
				server.runCommand(String.format(Locale.ROOT, "execute in the_nether run tp @a %.1f 70 %.1f 0 0", found[0] + 24, found[2] + 24));
				c.waitTicks(260);
				double[] at = site(biome, i, i == 0 ? 120 : 30);
				String go = String.format(Locale.ROOT, "execute in the_nether run tp @a %.2f %.2f %.2f %.1f %.1f", at[0], at[1], at[2], at[3], at[4]);
				server.runCommand(go);
				c.waitTicks(200);
				LightSettings.Look[] all = LightSettings.Look.values();
				int[] which = i == 0 ? new int[] {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16} : new int[] {0, i == 1 ? 7 : i == 2 ? 8 : i == 3 ? 12 : 3};
				for (int l : which) {
					c.runOnClient(x -> NitrogeniumConfig.get().shaders.applyLook(all[l]));
					c.waitTicks(40);
					c.takeScreenshot(String.format(Locale.ROOT, "%02d-%s-%s", n++, biome.substring(0, 5), all[l].name().toLowerCase(Locale.ROOT)));
				}
			}
			server.runCommand("execute in overworld run tp @a -263.5 74 329.5 -90 20");
			server.runCommand("time set 4000");
			c.waitTicks(200);
			for (String k : new String[] {"execute in overworld run fill -260 72 324 -250 72 334 stone", "execute in overworld run fill -259 72 325 -251 72 333 lava", "execute in overworld run fill -249 72 324 -249 78 334 stone", "execute in overworld run setblock -250 77 329 lava"}) server.runCommand(k);
			c.waitTicks(120);
			for (int l : new int[] {0, 8, 9}) {
				c.runOnClient(x -> NitrogeniumConfig.get().shaders.applyLook(LightSettings.Look.values()[l]));
				c.waitTicks(40);
				c.takeScreenshot(String.format(Locale.ROOT, "%02d-lava-day-%d", n++, l));
			}
			server.runCommand("time set 18000");
			c.runOnClient(x -> NitrogeniumConfig.get().shaders.applyLook(LightSettings.Look.NEUTRAL));
			c.waitTicks(60);
			c.takeScreenshot(String.format(Locale.ROOT, "%02d-lava-night", n++));
			c.waitTicks(5);
			if (false) {
			}
		}
	}
}
