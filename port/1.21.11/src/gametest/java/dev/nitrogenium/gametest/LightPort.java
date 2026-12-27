package dev.nitrogenium.gametest;

import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.render.light.LightSettings;
import java.util.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;

/** Where the thread that draws spends its time. */
public class LightPort implements FabricClientGameTest {
	private ClientGameTestContext context;
	private Thread render;

	private static void say(String s, Object... a) {
		System.out.println("[Light] " + String.format(Locale.ROOT, s, a));
	}

	private static String name(StackTraceElement e) {
		String c = e.getClassName();
		return c.substring(c.lastIndexOf('.') + 1) + "." + e.getMethodName().replaceAll("^(handler|mdc|wrapOperation|modify\\w*|redirect|wrapWithCondition)\\$?\\w*\\$(nitrogenium)?", "~");
	}

	private void sample(String title, int seconds) throws Exception {
		Map<String, Integer> in = new HashMap<>(), leaf = new HashMap<>(), own = new HashMap<>();
		int n = 0;
		long f0 = context.computeOnClient(c -> frames), t0 = System.nanoTime(), end = t0 + seconds * 1_000_000_000L;
		Thread w = Thread.currentThread();
		int[] count = {0};
		boolean[] stop = {false};
		Thread s = new Thread(() -> {
			while (!stop[0]) {
				StackTraceElement[] st = render.getStackTrace();
				if (st.length == 0) continue;
				count[0]++;
				Set<String> seen = new HashSet<>();
				String first = null, mine = null;
				for (StackTraceElement e : st) {
					String k = name(e);
					if (seen.add(k)) in.merge(k, 1, Integer::sum);
					if (first == null && !e.getClassName().startsWith("java.") && !e.getClassName().startsWith("jdk.")) first = k;
					if (mine == null && (e.getClassName().startsWith("dev.nitrogenium") || e.getClassName().startsWith("net.minecraft") || e.getClassName().startsWith("com.mojang"))) mine = k + ":" + e.getLineNumber();
				}
				leaf.merge(name(st[0]) + " < " + first, 1, Integer::sum);
				if (mine != null) own.merge(mine, 1, Integer::sum);
				try {
					Thread.sleep(1);
				} catch (InterruptedException e) {
					return;
				}
			}
		}, "sampler");
		s.setPriority(9);
		s.start();
		for (int i = 0; i < seconds * 20; i++) {
			int k = i;
			context.runOnClient(c -> {
				c.player.setYRot(k * 1.2f);
				c.player.setXRot(8f + 6f * (float) Math.sin(k * 0.05));
			});
			context.waitTick();
		}
		stop[0] = true;
		s.join();
		long f1 = context.computeOnClient(c -> frames);
		double ms = (System.nanoTime() - t0) / 1e6;
		say("== %s: %d frames, %.2f ms each, %d samples", title, f1 - f0, ms / Math.max(1, f1 - f0), count[0]);
		top("in", in, count[0], 75);
		top("own", own, count[0], 40);
		top("leaf", leaf, count[0], 40);
	}

	private static void top(String what, Map<String, Integer> m, int all, int most) {
		m.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(most).forEach(e -> say("%s %5.1f%% %s", what, 100.0 * e.getValue() / all, e.getKey()));
	}

	private static long frames;

	private static Object field(Object o, String n) throws Exception {
		var f = o.getClass().getDeclaredField(n);
		f.setAccessible(true);
		return f.get(o);
	}

	@Override
	public void runTest(ClientGameTestContext c) {
		context = c;
		c.runOnClient(client -> {
			render = Thread.currentThread();
			client.options.renderDistance().set(12);
			client.options.simulationDistance().set(6);
			client.options.enableVsync().set(false);
			client.options.framerateLimit().set(260);
			client.options.pauseOnLostFocus = false;
			client.getWindow().setWindowed(128, 72);
			NitrogeniumConfig n = NitrogeniumConfig.get();
			n.governorEnabled = false;
			n.dynamicResolution = false;
		});
		net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(net.minecraft.resources.Identifier.fromNamespaceAndPath("lab", "count"), (g, t) -> frames++);
		try (TestSingleplayerContext world = c.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setSeed("nitro-light-7");
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			s.setGenerateStructures(true);
		}).create()) {
			var server = world.getServer();
			for (String x : new String[]{"time set 3000", "weather clear", "gamemode creative @a", "execute as @a at @s run summon cow ~3 ~ ~3", "execute as @a at @s run summon sheep ~5 ~ ~3"}) server.runCommand(x);
			for (int i = 0; i < 24; i++) server.runCommand("execute as @a at @s run summon " + new String[]{"cow", "sheep", "pig", "chicken", "zombie", "villager"}[i % 6] + " ~" + (i % 7 - 3) * 2 + " ~1 ~" + (i / 7 - 2) * 3);
			c.waitTicks(500);
			c.runOnClient(client -> {
				try {
					Object e = dev.nitrogenium.terrain.Terrain.engine(), g = field(e, "grid");
					Object[] layers = (Object[]) field(e, "layers");
					long[] dark = (long[]) field(g, "dark");
					for (int k = 0; k < layers.length; k++) {
						long[] has = (long[]) field(layers[k], "has"), low = (long[]) field(layers[k], "low"), high = (long[]) field(layers[k], "high");
						long all = 0, no = 0, n = 0, d = 0;
						for (int s = 0; s < has.length * 64; s++) {
							if ((has[s >> 6] >>> s & 1) == 0) continue;
							long q = (low[s] & 0xFFFF) + (low[s] >>> 16 & 0xFFFF) + (low[s] >>> 32 & 0xFFFF) + (low[s] >>> 48) + (high[s] & 0xFFFF) + (high[s] >>> 16 & 0xFFFF) + (high[s] >>> 32 & 0xFFFF);
							all += q;
							n++;
							if ((dark[s >> 6] >>> s & 1) != 0) { no += q; d++; }
						}
						say("layer %d: %d sections %d quads, dark %d sections %d quads", k, n, all, d, no);
					}
				} catch (Exception x) {
					throw new RuntimeException(x);
				}
			});
			sample("plain", 14);
			c.runOnClient(client -> {
				LightSettings s = NitrogeniumConfig.get().shaders;
				s.apply(LightSettings.Preset.HIGH);
				s.autoReduce = false;
				s.enabled = true;
			});
			c.waitTicks(200);
			sample("shaders", 14);
			c.runOnClient(client -> {
				NitrogeniumConfig.get().shaders.enabled = false;
				NitrogeniumConfig.get().farDistance = 64;
			});
			c.waitTicks(400);
			sample("far", 14);
			c.takeScreenshot("end");
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}
}
