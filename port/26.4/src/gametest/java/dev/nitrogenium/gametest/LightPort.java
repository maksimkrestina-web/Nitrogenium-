package dev.nitrogenium.gametest;

import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.world.level.ColorResolver;

public class LightPort implements FabricClientGameTest {
	private static void say(String s, Object... a) {
		System.out.println("[Light] " + String.format(Locale.ROOT, s, a));
	}

	@Override
	public void runTest(ClientGameTestContext c) {
		c.runOnClient(k -> k.options.renderDistance().set(8));
		try (TestSingleplayerContext world = c.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setSeed("nitro-light-7");
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
		}).create()) {
			var server = world.getServer();
			server.runCommand("gamemode spectator @a");
			server.runCommand("tp @a 0 120 0");
			c.waitTicks(200);
			String[] kinds = {"swamp", "dark_forest", "badlands", "warm_ocean", "cherry_grove", "mangrove_swamp"};
			for (int i = 0; i < 36; i++) {
				int x = (i % 6) * 13 - 39, z = (i / 6) * 11 - 33;
				server.runCommand("fillbiome " + x + " 40 " + z + " " + (x + 6 + i % 3) + " 100 " + (z + 5 + i % 4) + " minecraft:" + kinds[(i * 5 + i / 6) % 6]);
			}
			c.waitTicks(60);
			for (int radius : new int[] {2, 1, 5, 7, 0}) {
				c.runOnClient(k -> k.options.biomeBlendRadius().set(radius));
				c.waitTicks(40);
				String o = c.computeOnClient(client -> {
					var level = client.level;
					int r = radius, n = 0, bad = 0;
					var random = new java.util.Random(7);
					var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
					var seen = new java.util.HashSet<Integer>();
					long ours = 0, game = 0;
					for (ColorResolver kind : new ColorResolver[] {BiomeColors.GRASS_COLOR_RESOLVER, BiomeColors.FOLIAGE_COLOR_RESOLVER, BiomeColors.WATER_COLOR_RESOLVER}) {
						for (int k = 0; k < 6000; k++) {
							int x = random.nextInt(160) - 80, y = random.nextInt(k % 4 == 0 ? 420 : 70) + (k % 4 == 0 ? -76 : 36), z = random.nextInt(160) - 80;
							int red = 0, green = 0, blue = 0, all = (2 * r + 1) * (2 * r + 1);
							long t0 = System.nanoTime();
							for (int dz = -r; dz <= r; dz++) for (int dx = -r; dx <= r; dx++) {
								pos.set(x + dx, y, z + dz);
								int w = kind.getColor(level.getBiome(pos).value(), x + dx, z + dz);
								red += w >> 16 & 255;
								green += w >> 8 & 255;
								blue += w & 255;
							}
							long t1 = System.nanoTime();
							pos.set(x, y, z);
							int a = level.calculateBlockTint(pos, kind);
							long t2 = System.nanoTime();
							game += t1 - t0;
							ours += t2 - t1;
							n++;
							seen.add(a);
							if ((a & 0xffffff) != (red / all << 16 | green / all << 8 | blue / all)) bad++;
						}
					}
					return n + " places, " + seen.size() + " colours, " + bad + " wrong | ns each: game " + game / n + ", ours " + ours / n;
				});
				say("radius %d: %s", radius, o);
			}
			say("end");
		}
	}
}
