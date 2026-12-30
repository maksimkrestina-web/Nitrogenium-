package dev.nitrogenium.gametest;

import dev.nitrogenium.gen.*;
import java.util.*;
import java.util.concurrent.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/** Trees, ores and flowers of whole chunks, placed twice from the same start: the game's way and ours. */
public class LightPort implements ModInitializer {
	public static final java.util.concurrent.atomic.AtomicLong SEED = new java.util.concurrent.atomic.AtomicLong();
	public static volatile boolean seeded;
	private MinecraftServer server;

	private static void say(String s, Object... a) {
		System.out.println("[Logic] " + String.format(Locale.ROOT, s, a));
	}

	@Override
	public void onInitialize() {
		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			server = s;
			Thread t = new Thread(() -> {
				try {
					for (String d : new String[] {"overworld", "the_nether", "the_end"}) run(d);
				} catch (Throwable e) {
					e.printStackTrace(System.out);
					say("FAILED %s", e);
				}
				say("done");
				Runtime.getRuntime().halt(0);
			}, "bench");
			t.setDaemon(true);
			t.start();
		});
	}

	private <T> T on(Callable<T> r) {
		return server.submit(() -> {
			try {
				return r.call();
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		}).join();
	}

	private record Saved(LevelChunkSection[] sections, Map<Heightmap.Types, long[]> maps, Set<BlockPos> stores) {
	}

	private static Saved save(LevelChunk c) {
		LevelChunkSection[] s = new LevelChunkSection[c.getSections().length];
		for (int i = 0; i < s.length; i++) s[i] = c.getSections()[i].copy();
		Map<Heightmap.Types, long[]> m = new EnumMap<>(Heightmap.Types.class);
		for (var e : c.getHeightmaps()) m.put(e.getKey(), e.getValue().getRawData().clone());
		return new Saved(s, m, new HashSet<>(c.getBlockEntities().keySet()));
	}

	private static void restore(LevelChunk c, Saved s) {
		for (int i = 0; i < s.sections.length; i++) c.getSections()[i] = s.sections[i].copy();
		for (var e : s.maps.entrySet()) c.setHeightmap(e.getKey(), e.getValue().clone());
		for (BlockPos p : new ArrayList<>(c.getBlockEntities().keySet())) if (!s.stores.contains(p)) c.removeBlockEntity(p);
	}

	private static int[] read(LevelChunk[] all) {
		int n = all[0].getSections().length;
		int[] o = new int[all.length * n * 4096];
		int p = 0;
		for (LevelChunk c : all) for (LevelChunkSection s : c.getSections()) {
			if (s.hasOnlyAir()) p += 4096;
			else for (int i = 0; i < 4096; i++) o[p++] = Block.getId(s.getBlockState(i & 15, i >> 8, i >> 4 & 15));
		}
		return o;
	}

	private void run(String dim) throws Exception {
		ServerLevel level = null;
		for (ServerLevel l : server.getAllLevels()) if (l.dimension().identifier().getPath().equals(dim)) level = l;
		ServerLevel world = level;
		int chunks = dim.equals("overworld") ? 160 : 60, wrong = 0, different = 0;
		long[] time = new long[6];
		int changed = 0;
		for (int k = 0; k < chunks; k++) {
			int cx = (dim.equals("the_end") ? 100 : 300) + k % 16 * 37, cz = 200 + k / 16 * 41;
			on(() -> {
				for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) world.setChunkForced(cx + x, cz + z, true);
				return null;
			});
			for (int i = 0; i < 20000; i++) {
				if (on(() -> {
					for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if (world.getChunkSource().getChunkNow(cx + x, cz + z) == null) return false;
					return true;
				})) break;
				Thread.sleep(3);
			}
			int kk = k;
			int[] r = on(() -> {
				LevelChunk[] all = new LevelChunk[25];
				Saved[] saved = new Saved[25];
				for (int i = 0; i < 25; i++) saved[i] = save(all[i] = world.getChunk(cx + i / 5 - 2, cz + i % 5 - 2));
				int[] before = read(all);
				long[] seeds = new long[2];
				int[][] got = new int[2][];
				for (int pass = 0; pass < 2; pass++) {
					Lode.off = pass == 0 || "ore".equals(System.getProperty("feat.off")) || "both".equals(System.getProperty("feat.off"));
					dev.nitrogenium.gen.Druse.off = pass == 0 || "geode".equals(System.getProperty("feat.off")) || "both".equals(System.getProperty("feat.off"));
					world.getRandom().setSeed(kk);
					long t0 = System.nanoTime();
					ores = geodes = 0;
					seeds[pass] = decorate(world, cx, cz);
					time[pass] += System.nanoTime() - t0;
					time[pass + 2] += ores;
					time[pass + 4] += geodes;
					got[pass] = read(all);
					for (int i = 0; i < 25; i++) restore(all[i], saved[i]);
				}
				int bad = 0, made = 0;
				String first = "";
				for (int i = 0; i < before.length; i++) {
					if (got[0][i] != before[i]) made++;
					if (got[0][i] != got[1][i] && bad++ == 0) first = String.format("chunk %d %d section %d cell %d: %s, ours %s", all[i / (4096 * all[0].getSections().length)].getPos().x(), all[i / (4096 * all[0].getSections().length)].getPos().z(), i / 4096 % all[0].getSections().length, i & 4095, Block.stateById(got[0][i]), Block.stateById(got[1][i]));
				}
				if (bad > 0 || seeds[0] != seeds[1]) say("%s | chunk %d %d | %d blocks differ, random %s | %s", dim, cx, cz, bad, seeds[0] == seeds[1] ? "alike" : "apart", first);
				for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) world.setChunkForced(cx + x, cz + z, false);
				return new int[] {bad, made, seeds[0] == seeds[1] ? 0 : 1};
			});
			if (r[0] > 0) wrong++;
			different += r[2];
			changed += r[1];
		}
		say("feat %s | %d of %d chunks differ, %d with other random numbers | %d blocks placed | per chunk: game %.2f ms (ores %.2f), ours %.2f ms (ores %.2f) | geode: game %.2f ours %.2f", dim, wrong, chunks, different, changed,
				time[0] / 1e6 / chunks, time[2] / 1e6 / chunks, time[1] / 1e6 / chunks, time[3] / 1e6 / chunks, time[4] / 1e6 / chunks, time[5] / 1e6 / chunks);
	}

	private long ores, geodes;

	private long decorate(ServerLevel world, int cx, int cz) {
		var gen = world.getChunkSource().getGenerator();
		BlockPos origin = new BlockPos(cx << 4, world.getMinY(), cz << 4);
		WorldgenRandom random = new WorldgenRandom(new XoroshiroRandomSource(RandomSupport.generateUniqueSeed()));
		long l = random.setDecorationSeed(world.getSeed(), origin.getX(), origin.getZ());
		var biome = world.getBiome(origin.offset(8, 100, 8));
		var steps = gen.getBiomeGenerationSettings(biome).features();
		long state = 1;
		for (int s = 0; s < steps.size(); s++) {
			int n = 0;
			for (Holder<PlacedFeature> f : steps.get(s)) {
				random.setFeatureSeed(l, n++, s);
				boolean ore = f.value().feature().value() instanceof OreFeature;
				long t = System.nanoTime();
				boolean done = new net.minecraft.world.level.levelgen.placement.FeaturePlacer(world, gen).placeWithBiomeCheck(f.value(), random, origin);
				if (ore) ores += System.nanoTime() - t;
				if (f.value().feature().value() instanceof net.minecraft.world.level.levelgen.feature.GeodeFeature) {
					// one for certain in every chunk, whatever the dice say
					random.setSeed(l + 17);
					t = System.nanoTime();
					done ^= f.value().feature().value().place(world, gen, random, origin.offset(8, 96, 8));
					geodes += System.nanoTime() - t;
				}
				state = state * 31 + random.nextLong() + (done ? 1 : 0);
			}
		}
		return state;
	}
}
