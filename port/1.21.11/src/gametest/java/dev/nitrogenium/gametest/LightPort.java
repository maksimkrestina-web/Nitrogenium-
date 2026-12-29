package dev.nitrogenium.gametest;

import dev.nitrogenium.gen.Engine;
import java.lang.management.*;
import java.util.*;
import java.util.concurrent.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;

/** The mod's world generator against the game's: every block, height, biome and mark of the same chunks, and the time both take. */
public class LightPort implements ModInitializer {
	private MinecraftServer server;
	private static final ThreadMXBean CPU = ManagementFactory.getThreadMXBean();

	private static volatile long said = System.nanoTime();

	/** Stacks of whoever is busy when nothing has been said for a while. */
	private static void watchdog(MinecraftServer server) {
		Thread t = new Thread(() -> {
			int n = 0;
			while (n < 3) {
				try {
					Thread.sleep(5000);
				} catch (InterruptedException e) {
					return;
				}
				if (System.nanoTime() - said < 100e9) continue;
				said = System.nanoTime();
				n++;
				for (Map.Entry<Thread, StackTraceElement[]> e : Thread.getAllStackTraces().entrySet()) {
					StackTraceElement[] k = e.getValue();
					if (k.length < 4 || k[0].toString().contains("park") && !e.getKey().getName().startsWith("Server") && !e.getKey().getName().equals("bench")) continue;
					StringBuilder o = new StringBuilder("[Logic] STUCK " + e.getKey().getName() + ":");
					for (int i = 0; i < Math.min(30, k.length); i++) o.append(" < ").append(k[i].getClassName().replaceAll("^.*\\.", "")).append('.').append(k[i].getMethodName()).append(':').append(k[i].getLineNumber());
					System.out.println(o);
				}
			}
			Runtime.getRuntime().halt(3);
		}, "watchdog");
		t.setDaemon(true);
		t.start();
	}

	private static void say(String s, Object... a) {
		said = System.nanoTime();
		System.out.println("[Logic] " + String.format(Locale.ROOT, s, a));
	}

	@Override
	public void onInitialize() {
		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			watchdog(s);
			server = s;
			Thread t = new Thread(() -> {
				try {
					run();
				} catch (Throwable e) {
					e.printStackTrace(System.out);
					say("FAILED %s", e);
				}
				server.halt(false);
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

	private static final class World {
		String name;
		NoiseBasedChunkGenerator generator;
		RandomState random;
		ServerLevel level;
		boolean structures;
	}

	private World world(String name, ServerLevel level, NoiseBasedChunkGenerator g, RandomState r, boolean structures) {
		World w = new World();
		w.name = name;
		w.level = level;
		w.generator = g;
		w.random = r;
		w.structures = structures;
		return w;
	}

	private World preset(String name, ServerLevel level, ResourceKey<NoiseGeneratorSettings> key, long seed) {
		var holder = server.registryAccess().lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(key);
		RandomState r = RandomState.create(holder.value(), server.registryAccess().lookupOrThrow(Registries.NOISE), seed);
		return world(name, level, new NoiseBasedChunkGenerator(level.getChunkSource().getGenerator().getBiomeSource(), holder), r, false);
	}

	private final long[] time = new long[8];

	private ProtoChunk make(World w, int cx, int cz, boolean off, int stages) throws Exception {
		Engine.off = off;
		ServerLevel l = w.level;
		int o = off ? 0 : 4;
		ProtoChunk c = new ProtoChunk(new ChunkPos(cx, cz), UpgradeData.EMPTY, l, l.palettedContainerFactory(), null);
		c.setPersistedStatus(ChunkStatus.EMPTY);
		StructureManager s = l.structureManager();
		long t = System.nanoTime();
		w.generator.createBiomes(w.random, Blender.empty(), s, c).join();
		long u = System.nanoTime();
		time[o] += u - t;
		w.generator.fillFromNoise(Blender.empty(), w.random, s, c).join();
		t = System.nanoTime();
		time[o + 1] += t - u;
		if (stages > 2) {
			c.setPersistedStatus(ChunkStatus.NOISE);
			BiomeManager b = l.getBiomeManager().withDifferentSource((x, y, z) -> w.generator.getBiomeSource().getNoiseBiome(x, y, z, w.random.sampler()));
			WorldGenerationContext ctx = new WorldGenerationContext(w.generator, l);
			w.generator.buildSurface(c, ctx, w.random, s, b, l.registryAccess().lookupOrThrow(Registries.BIOME), Blender.empty());
			time[o + 2] += System.nanoTime() - t;
		}
		Engine.off = false;
		return c;
	}

	private static int ties;

	/** Two biomes that lie equally near to the climate: the game takes the one of the block before, whatever that was. */
	private static boolean tie(World w, int x, int y, int z, Holder<Biome> a, Holder<Biome> b) {
		if (!(w.generator.getBiomeSource() instanceof MultiNoiseBiomeSource s)) return false;
		Climate.TargetPoint t = w.random.sampler().sample(x, y, z);
		long da = Long.MAX_VALUE, db = Long.MAX_VALUE, least = Long.MAX_VALUE;
		for (var p : s.parameters().values()) {
			long d = p.getFirst().fitness(t);
			least = Math.min(least, d);
			if (p.getSecond() == a) da = Math.min(da, d);
			if (p.getSecond() == b) db = Math.min(db, d);
		}
		return da == least && db == least;
	}

	/** null: the same. */
	private static String differ(World w, ProtoChunk a, ProtoChunk b) {
		StringBuilder o = new StringBuilder();
		int n = 0;
		for (int s = 0; s < a.getSectionsCount(); s++) {
			LevelChunkSection p = a.getSection(s), q = b.getSection(s);
			for (int i = 0; i < 4096; i++) {
				BlockState x = p.getBlockState(i & 15, i >> 8, i >> 4 & 15), y = q.getBlockState(i & 15, i >> 8, i >> 4 & 15);
				if (x != y && n++ < 6) o.append(String.format(" block %d %d %d: %s, ours %s;", i & 15, a.getMinY() + (s << 4) + (i >> 8), i >> 4 & 15, x, y));
			}
			for (int i = 0; i < 64; i++) if (p.getNoiseBiome(i & 3, i >> 4, i >> 2 & 3) != q.getNoiseBiome(i & 3, i >> 4, i >> 2 & 3)) {
				int qx = (a.getPos().x << 2) + (i & 3), qy = (a.getMinY() >> 2) + s * 4 + (i >> 4), qz = (a.getPos().z << 2) + (i >> 2 & 3);
				if (tie(w, qx, qy, qz, p.getNoiseBiome(i & 3, i >> 4, i >> 2 & 3), q.getNoiseBiome(i & 3, i >> 4, i >> 2 & 3))) ties++;
				else if (n++ < 6) o.append(String.format(" biome %d %d %d: %s, ours %s;", qx, qy, qz, p.getNoiseBiome(i & 3, i >> 4, i >> 2 & 3), q.getNoiseBiome(i & 3, i >> 4, i >> 2 & 3)));
			}
			if ((p.nonEmptyBlockCount != q.nonEmptyBlockCount || p.tickingBlockCount != q.tickingBlockCount || p.tickingFluidCount != q.tickingFluidCount) && n++ < 6)
				o.append(" counts of section " + s + ": " + p.nonEmptyBlockCount + " " + p.tickingBlockCount + " " + p.tickingFluidCount + ", ours " + q.nonEmptyBlockCount + " " + q.tickingBlockCount + " " + q.tickingFluidCount + ";");
		}
		for (Heightmap.Types t : new Heightmap.Types[] {Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG})
			if (!Arrays.equals(a.getOrCreateHeightmapUnprimed(t).getRawData(), b.getOrCreateHeightmapUnprimed(t).getRawData()) && n++ < 8) o.append(" heights " + t + ";");
		if (!Arrays.deepToString(a.getPostProcessing()).equals(Arrays.deepToString(b.getPostProcessing())) && n++ < 9) o.append(" marks;");
		return n == 0 ? null : n + ":" + o;
	}

	private void compare(World w, int[][] places, int side, int rounds) throws Exception {
		int bad = 0, all = 0;
		ties = 0;
		String first = null;
		for (int round = 0; round < rounds; round++) {
			Arrays.fill(time, 0);
			int n = 0;
			for (int[] p : places) {
				if (round == 0 && w.structures) on(() -> {
					for (int x = 0; x < side; x++) for (int z = 0; z < side; z++) w.level.getChunk(p[0] + x, p[1] + z, ChunkStatus.STRUCTURE_REFERENCES, true);
					return null;
				});
				for (int x = 0; x < side; x++) for (int z = 0; z < side; z++) {
					int cx = p[0] + x, cz = p[1] + z;
					boolean swap = (x + z + round & 1) == 0;
					ProtoChunk a = null, b;
					if (swap) a = make(w, cx, cz, true, 3);
					b = make(w, cx, cz, false, 3);
					if (!swap) a = make(w, cx, cz, true, 3);
					String d = differ(w, a, b);
					n++;
					all++;
					if (d != null) {
						bad++;
						if (first == null) first = String.format("chunk %d %d: %s", cx, cz, d);
					}
				}
			}
			if (round == rounds - 1 || round == 0) say("gen %s | round %d | %d chunks | game: biomes %.2f noise %.2f surface %.2f ms | ours: %.2f %.2f %.2f ms", w.name, round, n, time[0] / 1e6 / n, time[1] / 1e6 / n, time[2] / 1e6 / n, time[4] / 1e6 / n, time[5] / 1e6 / n, time[6] / 1e6 / n);
		}
		say("same %s | %d of %d chunks differ, %d ties of biomes%s", w.name, bad, all, ties, first == null ? "" : " | " + first.substring(0, Math.min(1500, first.length())));
	}

	private void heights(World w, int n) throws Exception {
		Random r = new Random(9);
		int bad = 0;
		long g = 0, o = 0;
		String first = null;
		for (int i = 0; i < n; i++) {
			int x = r.nextInt(40000) - 20000, z = r.nextInt(40000) - 20000;
			Heightmap.Types t = i % 3 == 0 ? Heightmap.Types.OCEAN_FLOOR_WG : i % 3 == 1 ? Heightmap.Types.WORLD_SURFACE_WG : Heightmap.Types.MOTION_BLOCKING;
			for (int k = 0; k < 2; k++) {
				Engine.off = true;
				long t0 = System.nanoTime();
				int a = w.generator.getBaseHeight(x + k * 3, z, t, w.level, w.random);
				NoiseColumn c = i % 4 == 0 ? w.generator.getBaseColumn(x + k * 3, z, w.level, w.random) : null;
				Engine.off = false;
				long t1 = System.nanoTime();
				int b = w.generator.getBaseHeight(x + k * 3, z, t, w.level, w.random);
				NoiseColumn d = i % 4 == 0 ? w.generator.getBaseColumn(x + k * 3, z, w.level, w.random) : null;
				if (i > n / 2) {
					g += t1 - t0;
					o += System.nanoTime() - t1;
				}
				boolean same = a == b;
				if (c != null) for (int y = w.level.getMinY(); y < w.level.getMaxY(); y++) if (c.getBlock(y) != d.getBlock(y)) {
					same = false;
					if (first == null) first = String.format("column %d %d at %d: %s, ours %s", x, z, y, c.getBlock(y), d.getBlock(y));
				}
				if (!same) bad++;
				if (a != b && first == null) first = String.format("height %d %d %s: %d, ours %d", x, z, t, a, b);
			}
		}
		say("same %s heights | %d of %d differ | game %.1f us, ours %.1f us%s", w.name, bad, n * 2, g / 1e3 / n, o / 1e3 / n, first == null ? "" : " | " + first);
	}

	private void run() throws Exception {
		ServerLevel over = server.overworld(), nether = server.getLevel(Level.NETHER), end = server.getLevel(Level.END);
		List<World> all = new ArrayList<>();
		World o = world("overworld", over, (NoiseBasedChunkGenerator) over.getChunkSource().getGenerator(), over.getChunkSource().randomState(), true);
		int[][] far = {{0, 0}, {-900, 300}, {2000, -1700}, {-5000, -5200}, {12000, 700}, {300, 9000}, {-20000, 15000}, {70000, -40000}};
		int side = Integer.getInteger("gen.side", 6), rounds = Integer.getInteger("gen.rounds", 3);
		compare(o, far, side, rounds);
		heights(o, 400);
		compare(world("nether", nether, (NoiseBasedChunkGenerator) nether.getChunkSource().getGenerator(), nether.getChunkSource().randomState(), true), new int[][] {{0, 0}, {500, -300}, {-4000, 1000}}, side, rounds);
		compare(world("end", end, (NoiseBasedChunkGenerator) end.getChunkSource().getGenerator(), end.getChunkSource().randomState(), true), new int[][] {{0, 0}, {80, -30}, {-400, 1000}, {3000, 3000}}, side, 2);
		compare(preset("amplified", over, NoiseGeneratorSettings.AMPLIFIED, 77L), new int[][] {{0, 0}, {900, 300}, {-3000, 80}}, side, 2);
		compare(preset("large biomes", over, NoiseGeneratorSettings.LARGE_BIOMES, -5L), new int[][] {{0, 0}, {900, 300}, {-3000, 80}}, side, 2);
		compare(preset("caves", over, NoiseGeneratorSettings.CAVES, 3L), new int[][] {{0, 0}, {900, 300}}, side, 2);
		compare(preset("islands", over, NoiseGeneratorSettings.FLOATING_ISLANDS, 3L), new int[][] {{0, 0}, {900, 300}}, side, 2);
		for (long s = 1; s < 5; s++) compare(preset("seed " + s, over, NoiseGeneratorSettings.OVERWORLD, s * 7919), new int[][] {{0, 0}, {-700, 1300}}, side, 1);
		say("done");
	}
}
