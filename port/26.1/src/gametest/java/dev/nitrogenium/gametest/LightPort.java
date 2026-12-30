package dev.nitrogenium.gametest;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** Makes new land in all three worlds and saves it; whoever made it, the files must be the same. */
public class LightPort implements ModInitializer {
	public static final java.util.concurrent.atomic.AtomicLong SEED = new java.util.concurrent.atomic.AtomicLong();
	public static volatile boolean seeded;

	private static void say(String s) {
		System.out.println("[Logic] " + s);
	}

	@Override
	public void onInitialize() {
		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			Thread t = new Thread(() -> {
				try {
					make(s);
				} catch (Throwable e) {
					e.printStackTrace(System.out);
					say("FAILED " + e);
				}
				s.halt(false);
			}, "maker");
			t.setDaemon(true);
			t.start();
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> say("stopped"));
	}

	private static void run(MinecraftServer s, String... commands) {
		s.submit(() -> {
			for (String c : commands) s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), c);
		}).join();
	}

	private static void make(MinecraftServer s) throws Exception {
		run(s, "gamerule doMobSpawning false", "gamerule randomTickSpeed 0", "gamerule doFireTick false", "tick freeze", "gamerule spawn_mobs false", "gamerule random_tick_speed 0");
		int[][] at = {{0, 0}, {1200, -700}, {-3000, 2500}, {8000, 9000}, {-12000, -400}, {5000, -15000}, {30000, 200}, {-700, 24000}};
		String[] worlds = {"overworld", "the_nether", "the_end"};
		for (String w : worlds) {
			ServerLevel level = null;
			for (ServerLevel l : s.getAllLevels()) if (l.dimension().toString().contains(w)) level = l;
			ServerLevel world = level;
			long t = System.nanoTime();
			int n = 0;
			for (int[] p : at) {
				if (w.equals("the_nether") && n == 3 * 100 || w.equals("the_end") && n == 3 * 100) break;
				int x = p[0] >> 4, z = p[1] >> 4;
				run(s, "execute in minecraft:" + w + " run forceload add " + (x << 4) + " " + (z << 4) + " " + ((x + 9 << 4) + 15) + " " + ((z + 9 << 4) + 15));
				for (int k = 0; k < 12000; k++) {
					boolean all = s.submit(() -> {
						for (int i = 0; i < 100; i++) if (world.getChunkSource().getChunkNow(x + i / 10, z + i % 10) == null) return false;
						return true;
					}).join();
					if (all) break;
					Thread.sleep(20);
				}
				n += 100;
			}
			say(String.format("%s: %d chunks in %.1f s", w, n, (System.nanoTime() - t) / 1e9));
		}
		Thread.sleep(1500);
		run(s, "save-all flush");
		say("made");
	}
}
