package dev.nitrogenium.gametest;

import dev.nitrogenium.gen.Engine;
import java.lang.management.*;
import java.util.*;
import java.util.concurrent.*;
import java.nio.file.*;
import jdk.jfr.*;
import jdk.jfr.consumer.*;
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
	public static final java.util.concurrent.atomic.AtomicLong SEED = new java.util.concurrent.atomic.AtomicLong();
	public static volatile boolean seeded;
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
		final Map<BlockPos, Holder<Biome>> around = new ConcurrentHashMap<>();
		Near near;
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
		NoiseBasedChunkGenerator g = new NoiseBasedChunkGenerator(level.getChunkSource().getGenerator().getBiomeSource(), holder);
		return world(name, level, g, RandomState.create(server.registryAccess().lookupOrThrow(Registries.NOISE), seed, holder.value()), false);
	}

	private final long[] time = new long[8];

	private ProtoChunk biomes(World w, int cx, int cz, boolean off) {
		Engine.off = dev.nitrogenium.gen.Burrow.off = off;
		ServerLevel l = w.level;
		ProtoChunk c = new ProtoChunk(new ChunkPos(cx, cz), UpgradeData.EMPTY, l, l.palettedContainerFactory(), null);
		c.setPersistedStatus(ChunkStatus.EMPTY);
		long t = System.nanoTime();
		w.generator.createBiomes(w.random, Blender.empty(), l.structureManager(), c).join();
		time[off ? 0 : 4] += System.nanoTime() - t;
		c.setPersistedStatus(ChunkStatus.BIOMES);
		Engine.off = dev.nitrogenium.gen.Burrow.off = false;
		return c;
	}

	/** like: whose rough biomes are to be used, so that a tie between two of them does not show in every block. */
	private void rest(World w, ProtoChunk c, ProtoChunk like, boolean off) {
		Engine.off = dev.nitrogenium.gen.Burrow.off = off;
		ServerLevel l = w.level;
		int o = off ? 0 : 4, cx = c.getPos().x(), cz = c.getPos().z();
		BiomeResolver near = (x, y, z) -> {
			int y1 = Math.max(l.getMinY() >> 2, Math.min(y, (l.getMinY() + l.getHeight() >> 2) - 1));
			if (x >> 2 == cx && z >> 2 == cz) return like.getNoiseBiome(x, y1, z);
			return w.around.computeIfAbsent(new BlockPos(x, y1, z), q -> w.generator.getBiomeSource().createResolver(w.random.createClimateSampler(net.minecraft.world.level.levelgen.densityfunction.SamplerContext.EMPTY_UNCACHED)).getNoiseBiome(q.getX(), q.getY(), q.getZ()));
		};
		// what the game collects from the chunk and those around it
		Set<Holder<Biome>> possible = new HashSet<>();
		for (int x = -1; x <= 4; x++) for (int z = -1; z <= 4; z++) for (int y = l.getMinY() - 4 >> 2; y <= l.getMinY() + l.getHeight() >> 2; y++) possible.add(near.getNoiseBiome(cx * 4 + x, y, cz * 4 + z));
		long t = System.nanoTime();
		var manager = new net.minecraft.world.level.biome.BiomeManager(near, net.minecraft.world.level.biome.BiomeManager.obfuscateSeed(l.getSeed()));
		long u = System.nanoTime();
		time[o + 1] += u - t;
		w.generator.buildTerrain(c, Blender.empty(), w.random, l.structureManager(), manager, near(w), possible).join();
		time[o + 2] += System.nanoTime() - u;
		Engine.off = dev.nitrogenium.gen.Burrow.off = false;
	}

	/** What the chunks around are asked through; some mods want one even where the game can do without. */
	private static final class Near extends WorldGenRegion {
		private World world;
		private Map<Long, ChunkAccess> chunks;

		private Near() {
			super(null, null, null, null);
		}

		@Override
		public ChunkAccess getChunk(int x, int z) {
			ServerLevel l = world.level;
			return chunks.computeIfAbsent((long) x << 32 | z & 0xffffffffL, k -> new ProtoChunk(new ChunkPos(x, z), UpgradeData.EMPTY, l, l.palettedContainerFactory(), null));
		}

		@Override
		public RegistryAccess registryAccess() {
			return world.level.registryAccess();
		}

		@Override
		public long getSeed() {
			return world.level.getSeed();
		}

		@Override
		public ServerLevel getLevel() {
			return world.level;
		}
	}

	private static Near near(World w) {
		if (w.near == null) {
			try {
			var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
			f.setAccessible(true);
			Near n = (Near) ((sun.misc.Unsafe) f.get(null)).allocateInstance(Near.class);
			n.world = w;
			n.chunks = new ConcurrentHashMap<>();
			w.near = n;
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException(e);
			}
		}
		return w.near;
	}

	private static int ties;

	/** Two biomes that lie equally near to the climate: the game takes the one of the block before, whatever that was. */
	private static boolean tie(World w, int x, int y, int z, Holder<Biome> a, Holder<Biome> b) {
		if (!(w.generator.getBiomeSource() instanceof MultiNoiseBiomeSource s)) return false;
		Climate.TargetPoint t = w.random.createClimateSampler(net.minecraft.world.level.levelgen.densityfunction.SamplerContext.EMPTY_UNCACHED).sample(x, y, z);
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
		int qx = a.getPos().x() << 2, qz = a.getPos().z() << 2;
		for (int y = a.getMinY() >> 2; y < a.getMinY() + a.getHeight() >> 2; y++) for (int i = 0; i < 16; i++) {
			Holder<Biome> p = a.getNoiseBiome(qx + (i & 3), y, qz + (i >> 2)), q = b.getNoiseBiome(qx + (i & 3), y, qz + (i >> 2));
			if (p == q) continue;
			if (tie(w, qx + (i & 3), y, qz + (i >> 2), p, q)) ties++;
			else if (n++ < 6) o.append(String.format(" rough biome %d %d %d: %s, ours %s;", qx + (i & 3), y, qz + (i >> 2), p, q));
		}
		for (int s = 0; s < a.getSectionsCount(); s++) {
			LevelChunkSection p = a.getSection(s), q = b.getSection(s);
			for (int i = 0; i < 4096; i++) {
				BlockState x = p.getBlockState(i & 15, i >> 8, i >> 4 & 15), y = q.getBlockState(i & 15, i >> 8, i >> 4 & 15);
				if (x != y && n++ < 6) o.append(String.format(" block %d %d %d: %s, ours %s;", i & 15, a.getMinY() + (s << 4) + (i >> 8), i >> 4 & 15, x, y));
			}
			if ((p.nonEmptyBlockCount != q.nonEmptyBlockCount || p.tickingBlockCount != q.tickingBlockCount || p.tickingFluidCount != q.tickingFluidCount || p.fluidCount != q.fluidCount) && n++ < 6)
				o.append(" counts of section " + s + ": " + p.nonEmptyBlockCount + " " + p.tickingBlockCount + " " + p.tickingFluidCount + " " + p.fluidCount + ", ours " + q.nonEmptyBlockCount + " " + q.tickingBlockCount + " " + q.tickingFluidCount + " " + q.fluidCount + ";");
		}
		for (Heightmap.Types t : new Heightmap.Types[] {Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG}) for (int i = 0; i < 256; i++) {
			int x = a.getHeight(t, i & 15, i >> 4), y = b.getHeight(t, i & 15, i >> 4);
			if (x != y && n++ < 8) o.append(String.format(" %s %d %d: %d, ours %d;", t, i & 15, i >> 4, x, y));
		}
		if (!Arrays.deepToString(a.getPostProcessing()).equals(Arrays.deepToString(b.getPostProcessing())) && n++ < 9) o.append(" marks;");
		return n == 0 ? null : n + ":" + o;
	}

	/** Chunks where buildings pull at the ground, by the list of the game or of another mod that says so. */
	private final Map<String, Integer> beards = new TreeMap<>();

	private void beards(World w, int cx, int cz) throws Exception {
		Object b = Beardifier.forStructuresInChunk(w.level.structureManager(), new ChunkPos(cx, cz));
		for (var f : Beardifier.class.getDeclaredFields()) {
			if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
			f.setAccessible(true);
			Object v = f.get(b);
			if (v instanceof Collection<?> c && !c.isEmpty() || v instanceof Iterator<?> i && i.hasNext()) beards.merge(f.getName(), 1, Integer::sum);
		}
	}

	private int[][] with(int[][] places, ServerLevel l, int side) {
		List<int[]> all = new ArrayList<>(Arrays.asList(places));
		for (var tag : List.of(net.minecraft.tags.StructureTags.EYE_OF_ENDER_LOCATED, net.minecraft.tags.StructureTags.VILLAGE)) {
			BlockPos p = on(() -> l.findNearestMapStructure(tag, new BlockPos(300, 64, 500), 60, false));
			say("place %s: %s", tag.location(), p);
			if (p != null) all.add(new int[] {(p.getX() >> 4) - side / 2, (p.getZ() >> 4) - side / 2});
		}
		return all.toArray(new int[0][]);
	}

	private void compare(World w, int[][] places, int side, int rounds) throws Exception {
		int bad = 0, all = 0;
		ties = 0;
		w.around.clear();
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
					if (round == 0 && w.structures) beards(w, cx, cz);
					boolean swap = (x + z + round & 1) == 0;
					ProtoChunk a = null, b;
					if (swap) a = biomes(w, cx, cz, true);
					b = biomes(w, cx, cz, false);
					if (!swap) a = biomes(w, cx, cz, true);
					if (swap) rest(w, a, a, true);
					rest(w, b, a, false);
					if (!swap) rest(w, a, a, true);
					String d = differ(w, a, b);
					n++;
					all++;
					if (d != null) {
						bad++;
						if (first == null) first = String.format("chunk %d %d: %s", cx, cz, d);
						if (bad < 5) say("DIFF %s chunk %d %d: %s", w.name, cx, cz, d);
					}
				}
			}
			if (round == rounds - 1 || round == 0) say("gen %s | round %d | %d chunks | game: rough biomes %.2f biomes %.2f terrain %.2f ms | ours: %.2f %.2f %.2f ms", w.name, round, n, time[0] / 1e6 / n, time[1] / 1e6 / n, time[2] / 1e6 / n, time[4] / 1e6 / n, time[5] / 1e6 / n, time[6] / 1e6 / n);
		}
		say("same %s | %d of %d chunks differ, %d ties of biomes%s%s", w.name, bad, all, ties, Engine.of(w.random, w.generator.generatorSettings().value(), w.generator) == null ? " | NO ENGINE" : "", first == null ? "" : " | " + first.substring(0, Math.min(1500, first.length())));
	}

	private static Object w(World w, int x, int z) {
		return w.level.getChunk(x, z, ChunkStatus.STRUCTURE_REFERENCES, true);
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
				int a = w.generator.getFirstFreeHeight(x + k * 3, z, t, w.level, w.random);
				NoiseColumn c = i % 4 == 0 ? w.generator.getBaseColumn(x + k * 3, z, w.level, w.random) : null;
				Engine.off = dev.nitrogenium.gen.Burrow.off = false;
				long t1 = System.nanoTime();
				int b = w.generator.getFirstFreeHeight(x + k * 3, z, t, w.level, w.random);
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

	private void places(World w, int n) {
		Random r = new Random(5);
		int bad = 0, tied = 0;
		String first = null;
		BiomeResolver game = w.generator.getBiomeSource().createResolver(w.random.createClimateSampler(net.minecraft.world.level.levelgen.densityfunction.SamplerContext.EMPTY_UNCACHED)), ours = w.generator.getBiomeSource().createUncachedResolver(w.random);
		for (int i = 0; i < n; i++) {
			int x = r.nextInt(20000) - 10000, y = r.nextInt(96) - 16, z = r.nextInt(20000) - 10000;
			Engine.off = true;
			Holder<Biome> a = game.getNoiseBiome(x, y, z);
			Engine.off = dev.nitrogenium.gen.Burrow.off = false;
			Holder<Biome> b = ours.getNoiseBiome(x, y, z);
			if (a == b) continue;
			if (tie(w, x, y, z, a, b)) tied++;
			else if (bad++ == 0) first = String.format("%d %d %d: %s, ours %s", x, y, z, a, b);
		}
		say("same %s places | %d of %d differ, %d ties, %s%s", w.name, bad, n, tied, ours.getClass().getName().contains("Engine") ? "ours" : "NOT OURS", first == null ? "" : " | " + first);
	}

	private void profile(String name, Setup work) throws Exception {
		Path f = Paths.get(name + ".jfr");
		try (Recording r = new Recording(jdk.jfr.Configuration.getConfiguration("profile"))) {
			r.enable("jdk.ExecutionSample").withPeriod(java.time.Duration.ofMillis(5));
			r.start();
			work.run();
			r.stop();
			r.dump(f);
		}
		Map<String, Map<String, Integer>> self = new TreeMap<>(), all = new TreeMap<>();
		Map<String, Integer> count = new TreeMap<>();
		Map<String, Node> trees = new TreeMap<>();
		Map<String, Map<String, Long>> sites = new TreeMap<>();
		Map<String, Long> bytes = new TreeMap<>();
		try (RecordingFile rf = new RecordingFile(f)) {
			while (rf.hasMoreEvents()) {
				RecordedEvent e = rf.readEvent();
				String kind = e.getEventType().getName();
				boolean sample = kind.equals("jdk.ExecutionSample");
				if (!sample && !kind.equals("jdk.ObjectAllocationSample") || e.getStackTrace() == null) continue;
				RecordedThread t = sample ? e.getThread("sampledThread") : e.getThread();
				if (t == null || t.getJavaName() == null) continue;
				String who = t.getJavaName().replaceAll("[-#\\s]*\\d+$", "");
				List<RecordedFrame> fr = e.getStackTrace().getFrames();
				if (sample) {
					count.merge(who, 1, Integer::sum);
					Node at = trees.computeIfAbsent(who, k -> new Node());
					at.n++;
					for (int q = fr.size() - 1; q >= 0; q--) {
						at = at.kids.computeIfAbsent(fr.get(q).getMethod().getType().getName().replace("net.minecraft.", "").replaceAll("^.*\\.", "") + "." + fr.get(q).getMethod().getName(), k -> new Node());
						at.n++;
					}
					Set<String> seen = new HashSet<>();
					boolean top = true;
					for (RecordedFrame q : fr) {
						String m = q.getMethod().getType().getName().replace("net.minecraft.", "") + "." + q.getMethod().getName();
						if (top) self.computeIfAbsent(who, k -> new HashMap<>()).merge(m, 1, Integer::sum);
						top = false;
						if (seen.add(m)) all.computeIfAbsent(who, k -> new HashMap<>()).merge(m, 1, Integer::sum);
					}
				} else {
					long w = e.getLong("weight");
					bytes.merge(who, w, Long::sum);
					String site = "?";
					int depth = 0;
					StringBuilder b = new StringBuilder();
					for (RecordedFrame q : fr) {
						String c = q.getMethod().getType().getName();
						if (c.startsWith("java.") || c.startsWith("jdk.") || c.startsWith("com.google") || c.startsWith("it.unimi")) continue;
						b.append(depth == 0 ? "" : " < ").append(c.substring(c.lastIndexOf('.') + 1)).append('.').append(q.getMethod().getName());
						if (++depth == 3) break;
					}
					site = b.toString();
					sites.computeIfAbsent(who, k -> new HashMap<>()).merge(site, w, Long::sum);
				}
			}
		}
		for (String who : count.keySet()) {
			int total = count.get(who);
			if (total < 60) continue;
			say("P %s | %s | %d samples, %d MB", name, who, total, bytes.getOrDefault(who, 0L) >> 20);
			print("self", self.get(who), total, 60, 0.005);
			StringBuilder tree = new StringBuilder();
			trees.get(who).print(tree, total, 0, Double.parseDouble(System.getProperty("logic.least", "0.012")));
			for (String line : tree.toString().split("\n")) say("T %s", line);
			Map<String, Long> s = sites.get(who);
			if (s != null) {
				long b = Math.max(1, bytes.get(who));
				StringBuilder o = new StringBuilder();
				s.entrySet().stream().sorted((x, y) -> Long.compare(y.getValue(), x.getValue())).limit(16).forEach(x -> o.append(String.format(Locale.ROOT, "%.1f%% %s; ", 100.0 * x.getValue() / b, x.getKey())));
				say("P   alloc: %s", o);
			}
		}
		Files.deleteIfExists(f);
	}

	private static final class Node {
		int n;
		final Map<String, Node> kids = new HashMap<>();

		void print(StringBuilder o, int total, int depth, double least) {
			kids.entrySet().stream().sorted((a, b) -> b.getValue().n - a.getValue().n).filter(e -> e.getValue().n > total * least).forEach(e -> {
				Node k = e.getValue();
				String name = e.getKey();
				int hidden = 0;
				while (k.kids.size() == 1 || !k.kids.isEmpty() && k.kids.values().stream().mapToInt(x -> x.n).max().getAsInt() > k.n * 0.985) {
					Map.Entry<String, Node> only = k.kids.entrySet().stream().max(Comparator.comparingInt(x -> x.getValue().n)).get();
					name = only.getKey();
					k = only.getValue();
					hidden++;
				}
				int own = k.n - k.kids.values().stream().mapToInt(x -> x.n).sum();
				o.append(".".repeat(depth)).append(String.format(Locale.ROOT, "%.1f %s%s%s\n", 100.0 * e.getValue().n / total, hidden > 0 ? e.getKey() + " > " : "", name, own > total * 0.004 ? String.format(Locale.ROOT, " [own %.1f]", 100.0 * own / total) : ""));
				k.print(o, total, depth + 1, least);
			});
		}
	}

	private static void print(String what, Map<String, Integer> m, int total, int limit, double least) {
		StringBuilder o = new StringBuilder();
		m.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(limit).filter(e -> e.getValue() > total * least).forEach(e -> o.append(String.format(Locale.ROOT, "%.1f%% %s; ", 100.0 * e.getValue() / total, e.getKey())));
		say("P   %s: %s", what, o.toString().replace("net.minecraft.", ""));
	}

	private interface Setup {
		void run() throws Exception;
	}

	/** What the rules of a world are made of, a few levels deep. */
	private static void outline(Object o, String at, int depth, int[] left) throws Exception {
		if (left[0]-- <= 0) return;
		StringBuilder b = new StringBuilder();
		List<Object[]> kids = new ArrayList<>();
		if (o == null) b.append("null");
		else if (o instanceof Collection<?> c) {
			b.append(c.size()).append(" of ").append(o.getClass().getSimpleName());
			int i = 0;
			for (Object k : c) if (i++ < 24) kids.add(new Object[] {"[" + (i - 1) + "]", k});
		} else if (o instanceof Map<?, ?> m) {
			b.append(m.size()).append(" of ").append(o.getClass().getSimpleName());
			for (var e : m.entrySet()) kids.add(new Object[] {String.valueOf(e.getKey()), e.getValue()});
		} else {
			b.append(o.getClass().getName().replace("net.minecraft.world.level.levelgen.", ""));
			if (o.getClass().isRecord()) for (var c : o.getClass().getRecordComponents()) {
				c.getAccessor().setAccessible(true);
				Object v = c.getAccessor().invoke(o);
				String t = c.getType().getSimpleName();
				if (t.contains("Rule") || t.equals("List") || t.equals("Map") || t.contains("Holder")) kids.add(new Object[] {c.getName() + ":" + t, v});
				else {
					String s = String.valueOf(v);
					b.append(' ').append(c.getName()).append('=').append(s, 0, Math.min(60, s.length()));
				}
			}
			else if (o.getClass().getName().contains("terra")) for (var f : o.getClass().getDeclaredFields()) b.append(' ').append(f.getType().getSimpleName()).append(' ').append(f.getName());
		}
		say("R %s%s %s", ".".repeat(depth), at, b);
		if (depth < Integer.getInteger("gen.outline", 0)) for (Object[] k : kids) outline(k[1], (String) k[0], depth + 1, left);
	}

	private static final Map<Object, Boolean> SEEN = new IdentityHashMap<>();

	private static List<Object> parts(Object o) throws Exception {
		List<Object> l = new ArrayList<>();
		if (o instanceof Collection<?> c) l.addAll(c);
		else if (o instanceof Holder<?> h) l.add(h.value());
		else if (o != null && o.getClass().isRecord()) for (var c : o.getClass().getRecordComponents()) {
			if (c.getType().isPrimitive()) continue;
			c.getAccessor().setAccessible(true);
			Object v = c.getAccessor().invoke(o);
			if (v != null && (v instanceof Collection<?> || v instanceof Holder<?> || v.getClass().getName().contains("levelgen") || v.getClass().getName().contains("ensity") || v.getClass().getName().contains("Spline"))) l.add(v);
		}
		else if (o != null && !o.getClass().isEnum() && (o.getClass().getName().contains("ensity") || o.getClass().getName().contains("Spline"))) for (Class<?> k = o.getClass(); k != null && k != Object.class; k = k.getSuperclass()) for (var c : k.getDeclaredFields()) {
			if (c.getType().isPrimitive() || java.lang.reflect.Modifier.isStatic(c.getModifiers())) continue;
			c.setAccessible(true);
			Object v = c.get(o);
			if (v != null && (v instanceof Collection<?> || v instanceof Holder<?> || v.getClass().getName().contains("levelgen") || v.getClass().getName().contains("ensity") || v.getClass().getName().contains("Spline"))) l.add(v);
		}
		return l;
	}

	private static String brief(Object o) {
		String s = String.valueOf(o).replaceAll("net\\.minecraft\\.world\\.level\\.levelgen\\.", "");
		String c = o == null ? "null" : o.getClass().getName().replaceAll("^.*\\.", "");
		StringBuilder b = new StringBuilder(c);
		if (o != null && o.getClass().isRecord()) for (var r : o.getClass().getRecordComponents()) if (r.getType().isPrimitive() || r.getType().isEnum()) try {
			r.getAccessor().setAccessible(true);
			b.append(' ').append(r.getName()).append('=').append(r.getAccessor().invoke(o));
		} catch (Exception e) {
			b.append('?');
		}
		if (o != null && o.getClass().isEnum()) b.append(' ').append(o);
		return b.toString();
	}

	/** Where the buildings come into the density: every step from the outside to them. */
	private static boolean buildings(Object o, int depth) throws Exception {
		String n = o == null ? "" : o.getClass().getName();
		if (n.contains("eardifier") || o != null && o.getClass().isEnum() && String.valueOf(o).toUpperCase(Locale.ROOT).contains("BEARDIFIER")) {
			say("D %sBUILDINGS", ".".repeat(depth));
			return true;
		}
		if (o == null || SEEN.containsKey(o)) return false;
		boolean any = false;
		int i = 0;
		for (Object k : parts(o)) {
			i++;
			if (buildings(k, depth + 1)) {
				any = true;
				StringBuilder b = new StringBuilder();
				for (Object q : parts(o)) b.append(" | ").append(brief(q));
				say("D %s%s, part %d of%s", ".".repeat(depth), brief(o), i, b.length() > 700 ? b.substring(0, 700) : b);
			}
		}
		if (!any) SEEN.put(o, true);
		return any;
	}

	/** Functions that do not come from the game itself, and what is kept by column though it may have a height. */
	private static void strangers(Object o, String at, Set<String> said) throws Exception {
		if (o == null || SEEN.put(o, true) != null) return;
		String n = o.getClass().getName();
		if (!n.startsWith("net.minecraft") && !n.startsWith("java.") && !n.startsWith("com.google") && !n.startsWith("it.unimi")) {
			String limits = "";
			for (String m : new String[] {"minValue", "maxValue"}) try {
				var k = o.getClass().getMethod(m);
				k.setAccessible(true);
				limits += " " + m + "=" + k.invoke(o);
			} catch (ReflectiveOperationException e) {
				limits += " ?";
			}
			if (said.size() < 40 && said.add(n + limits)) say("S %s%s | %s | in %s", n, limits, String.valueOf(o).length() > 160 ? String.valueOf(o).substring(0, 160) : o, at);
		}
		for (Object k : parts(o)) strangers(k, at.length() > 160 ? at : at + ">" + o.getClass().getSimpleName() + (o.getClass().getSimpleName().equals("Marker") ? "(" + brief(o) + ")" : ""), said);
	}

	private static void grids(Object o, String at, int[] left) throws Exception {
		if (o == null || SEEN.put(o, true) != null) return;
		String n = o.getClass().getName();
		if ((n.contains("nterpolated") || n.contains("pscale") || brief(o).contains("Interpolated")) && left[0]-- > 0) say("G %s at %s", brief(o), at);
		for (Object k : parts(o)) grids(k, at.length() > 200 ? at : at + ">" + o.getClass().getSimpleName(), left);
	}

	private void run() throws Exception {
		if (Boolean.getBoolean("gen.shape")) for (ServerLevel l : server.getAllLevels()) if (l.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator g) {
			var r = l.getChunkSource().randomState().router;
			say("D == %s", l.dimension());
			say("D root %s", brief(r.finalDensity()));
			SEEN.clear();
			buildings(r.finalDensity(), 0);
			SEEN.clear();
			grids(r.finalDensity(), "", new int[] {30});
			SEEN.clear();
			strangers(r.finalDensity(), "", new TreeSet<>());
		}
		if (Boolean.getBoolean("gen.shapeOnly")) return;
		if (Integer.getInteger("gen.outline", 0) > 0) for (ServerLevel l : server.getAllLevels()) if (l.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator g) {
			say("R == %s, twice the same object: %s", l.dimension(), g.generatorSettings().value().materialRule() == g.generatorSettings().value().materialRule());
			outline(g.generatorSettings().value().materialRule().value(), "rules", 0, new int[] {90});
		}
		ServerLevel over = server.overworld(), nether = server.getLevel(Level.NETHER), end = server.getLevel(Level.END);
		List<World> all = new ArrayList<>();
		World o = world("overworld", over, (NoiseBasedChunkGenerator) over.getChunkSource().getGenerator(), over.getChunkSource().randomState(), true);
		int[][] far = {{0, 0}, {-900, 300}, {2000, -1700}, {-5000, -5200}, {12000, 700}, {300, 9000}, {-20000, 15000}, {70000, -40000}};
		int side = Integer.getInteger("gen.side", 6), rounds = Integer.getInteger("gen.rounds", 3);
		World nw = world("nether", nether, (NoiseBasedChunkGenerator) nether.getChunkSource().getGenerator(), nether.getChunkSource().randomState(), true);
		World ew = world("end", end, (NoiseBasedChunkGenerator) end.getChunkSource().getGenerator(), end.getChunkSource().randomState(), true);
		if (Boolean.getBoolean("logic.profile")) {
			for (String name : System.getProperty("gen.world", "overworld").split(",")) {
				World u = switch (name) {
					case "nether" -> nw;
					case "end" -> ew;
					case "islands" -> preset("islands", over, NoiseGeneratorSettings.FLOATING_ISLANDS, 3L);
					default -> o;
				};
				int[][] where = u == o ? far : new int[][] {{0, 0}, {80, -30}, {-400, 1000}, {3000, 3000}};
				boolean off = Boolean.getBoolean("gen.game");
				for (int[] p : where) for (int x = 0; x < side; x++) for (int z = 0; z < side; z++) {
					int cx = p[0] + x, cz = p[1] + z;
					if (u.structures) on(() -> w(u, cx, cz));
					ProtoChunk c = biomes(u, cx, cz, off);
					rest(u, c, c, off);
				}
				Arrays.fill(time, 0);
				int[] n = {0};
				profile("gen " + name, () -> {
					long t = System.nanoTime();
					while (System.nanoTime() - t < Double.parseDouble(System.getProperty("gen.seconds", "20")) * 1e9) for (int[] p : where) for (int x = 0; x < side; x++) for (int z = 0; z < side; z++) {
						ProtoChunk c = biomes(u, p[0] + x, p[1] + z, off);
						rest(u, c, c, off);
						n[0]++;
					}
				});
				int k = off ? 0 : 4;
				say("%s %s %.3f %.3f %.3f ms", off ? "game" : "ours", name, time[k] / 1e6 / n[0], time[k + 1] / 1e6 / n[0], time[k + 2] / 1e6 / n[0]);
			}
			return;
		}
		compare(o, with(far, over, side), side, rounds);
		say("buildings %s", beards);
		heights(o, 400);
		places(o, 3000);
		compare(nw, new int[][] {{0, 0}, {500, -300}, {-4000, 1000}}, side, rounds);
		compare(ew, new int[][] {{0, 0}, {80, -30}, {-400, 1000}, {3000, 3000}}, side, 2);
		compare(preset("amplified", over, NoiseGeneratorSettings.AMPLIFIED, 77L), new int[][] {{0, 0}, {900, 300}, {-3000, 80}}, side, 2);
		compare(preset("large biomes", over, NoiseGeneratorSettings.LARGE_BIOMES, -5L), new int[][] {{0, 0}, {900, 300}, {-3000, 80}}, side, 2);
		compare(preset("caves", over, NoiseGeneratorSettings.CAVES, 3L), new int[][] {{0, 0}, {900, 300}}, side, 2);
		compare(preset("islands", over, NoiseGeneratorSettings.FLOATING_ISLANDS, 3L), new int[][] {{0, 0}, {900, 300}}, side, 2);
		for (long s = 1; s < 5; s++) compare(preset("seed " + s, over, NoiseGeneratorSettings.OVERWORLD, s * 7919), new int[][] {{0, 0}, {-700, 1300}}, side, 1);
		say("done");
	}
}
