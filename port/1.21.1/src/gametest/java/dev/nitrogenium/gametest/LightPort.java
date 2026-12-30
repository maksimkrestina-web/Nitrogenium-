package dev.nitrogenium.gametest;

import dev.nitrogenium.gen.Grove;
import java.util.*;
import java.util.concurrent.*;
import java.nio.file.*;
import jdk.jfr.*;
import jdk.jfr.consumer.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.chunk.status.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.ticks.ProtoChunkTicks;

/** Trees, plants and houses in chunks that are being made: every block, height, tick and mark against the game's own way. Saved save( */
public class LightPort implements ModInitializer {
	public static final java.util.concurrent.atomic.AtomicLong SEED = new java.util.concurrent.atomic.AtomicLong();
	public static volatile boolean seeded;
	private MinecraftServer server;
	private static volatile long said = System.nanoTime();

	private static void say(String s, Object... a) {
		said = System.nanoTime();
		System.out.println("[Logic] " + String.format(Locale.ROOT, s, a));
	}

	@Override
	public void onInitialize() {
		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			server = s;
			Thread w = new Thread(() -> {
				try {
					while (System.nanoTime() - said < 200e9) Thread.sleep(3000);
				} catch (InterruptedException e) {
					return;
				}
				for (Map.Entry<Thread, StackTraceElement[]> e : Thread.getAllStackTraces().entrySet()) if (e.getKey().getName().equals("bench") || e.getKey().getName().startsWith("Server")) System.out.println("[Logic] STUCK " + e.getKey().getName() + " " + Arrays.toString(e.getValue()).substring(0, Math.min(3000, Arrays.toString(e.getValue()).length())));
				Runtime.getRuntime().halt(3);
			}, "watchdog");
			w.setDaemon(true);
			w.start();
			Thread t = new Thread(() -> {
				try {
					run();
				} catch (Throwable e) {
					e.printStackTrace(System.out);
					say("FAILED %s", e);
				}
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

	private static final class Holds extends GenerationChunkHolder {
		private final ProtoChunk chunk;

		private Holds(ChunkPos p, ProtoChunk c) {
			super(p);
			chunk = c;
		}

		@Override
		public ChunkAccess getChunkIfPresentUnchecked(ChunkStatus s) {
			return chunk;
		}

		protected void addSaveDependency(CompletableFuture<?> f) {
		}

		@Override
		public int getTicketLevel() {
			return 33;
		}

		@Override
		public int getQueueLevel() {
			return 33;
		}
	}

	/** five by five chunks as they are before anything grows */
	private record Place(ServerLevel l, int cx, int cz, ProtoChunk[] base) {
	}

	private static ChunkStatus before() {
		return ChunkStatus.FEATURES.getParent();
	}

	private Place place(ServerLevel l, int cx, int cz) {
		return on(() -> {
			ProtoChunk[] c = new ProtoChunk[25];
			for (int i = 0; i < 25; i++) c[i] = (ProtoChunk) l.getChunk(cx + i / 5 - 2, cz + i % 5 - 2, before(), true);
			return new Place(l, cx, cz, c);
		});
	}

	private static boolean grass(ServerLevel l, int cx, int cz) {
		ChunkAccess c = l.getChunk(cx, cz, before(), true);
		for (int i = 0; i < 4; i++) {
			int x = 2 + i % 2 * 11, z = 2 + i / 2 * 11;
			if (!c.getBlockState(new BlockPos(x, c.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), z)).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)) return false;
		}
		return true;
	}

	private static ProtoChunk[] copy(Place p, Holder<Biome> biome, int only) {
		ServerLevel l = p.l;
		ProtoChunk[] o = new ProtoChunk[25];
		for (int i = 0; i < 25; i++) {
			ProtoChunk a = p.base[i];
			LevelChunkSection[] s = new LevelChunkSection[a.getSections().length];
			for (int k = 0; k < s.length; k++) s[k] = copied(a.getSections()[k]);
			ProtoChunk b = new ProtoChunk(a.getPos(), UpgradeData.EMPTY, s, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(), l, l.registryAccess().registryOrThrow(Registries.BIOME), null);
			b.setPersistedStatus(before());
			for (var h : a.getHeightmaps()) b.setHeightmap(h.getKey(), h.getValue().getRawData().clone());
			if (biome != null) b.fillBiomesFromNoise((x, y, z, sampler) -> biome, null);
			o[i] = b;
		}
		return o;
	}

	private WorldGenRegion region(Place p, ProtoChunk[] c, int i, ProtoChunk empty) {
		int x = p.cx + i / 5 - 2, z = p.cz + i % 5 - 2;
		StaticCache2D<GenerationChunkHolder> near = StaticCache2D.create(x, z, 8, (a, b) -> {
			int u = a - p.cx + 2, v = b - p.cz + 2;
			return new Holds(new ChunkPos(a, b), u >= 0 && v >= 0 && u < 5 && v < 5 ? c[u * 5 + v] : empty);
		});
		return new WorldGenRegion(p.l, near, ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.FEATURES), c[i]);
	}

	private static final int[] INNER = {6, 7, 8, 11, 12, 13, 16, 17, 18};

	private static void prime(ChunkAccess c) {
		dev.nitrogenium.gen.Crest.off = Grove.off;
		Heightmap.primeHeightmaps(c, EnumSet.of(Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE));
	}

	private String differ(ProtoChunk[] a, ProtoChunk[] b) {
		int n = 0, blocks = 0;
		StringBuilder o = new StringBuilder();
		for (int c = 0; c < 25; c++) {
			String at = a[c].getPos().toString();
			for (int s = 0; s < a[c].getSectionsCount(); s++) {
				LevelChunkSection p = a[c].getSection(s), q = b[c].getSection(s);
				for (int i = 0; i < 4096; i++) {
					BlockState x = p.getBlockState(i & 15, i >> 8, i >> 4 & 15), y = q.getBlockState(i & 15, i >> 8, i >> 4 & 15);
					if (x != y) {
						blocks++;
						if (n++ < 4) o.append(String.format(" %s block %d %d %d: %s, ours %s;", at, i & 15, (s << 4) + (i >> 8), i >> 4 & 15, x, y));
					}
				}
				if (p.hasOnlyAir() != q.hasOnlyAir() || p.isRandomlyTickingBlocks() != q.isRandomlyTickingBlocks() || p.isRandomlyTickingFluids() != q.isRandomlyTickingFluids()) if (n++ < 5) o.append(" counts;");
			}
			Map<Heightmap.Types, long[]> h = new TreeMap<>();
			for (var e : a[c].getHeightmaps()) h.put(e.getKey(), e.getValue().getRawData());
			for (var e : b[c].getHeightmaps()) if (!Arrays.equals(h.remove(e.getKey()), e.getValue().getRawData()) && n++ < 6) o.append(" " + at + " heights " + e.getKey() + ";");
			if (!h.isEmpty() && n++ < 6) o.append(" " + at + " no heights " + h.keySet() + ";");
			String t = ticks(a[c]), u = ticks(b[c]);
			if (!t.equals(u) && n++ < 7) {
				int k = 0;
				while (k < t.length() && k < u.length() && t.charAt(k) == u.charAt(k)) k++;
				o.append(String.format(" %s ticks %d %d: %s, ours %s;", at, t.length(), u.length(), t.substring(Math.max(0, k - 80), Math.min(t.length(), k + 120)), u.substring(Math.max(0, k - 80), Math.min(u.length(), k + 120))));
			}
			if (!Arrays.deepToString(a[c].getPostProcessing()).equals(Arrays.deepToString(b[c].getPostProcessing())) && n++ < 8) o.append(" " + at + " marks;");
			if (!new TreeMap<>(a[c].getBlockEntityNbts()).toString().equals(new TreeMap<>(b[c].getBlockEntityNbts()).toString()) && n++ < 9) o.append(" " + at + " boxes;");
			if (a[c].getEntities().size() != b[c].getEntities().size() && n++ < 9) o.append(" " + at + " mobs;");
		}
		return n == 0 ? null : blocks + " blocks," + o;
	}

	private int ticking, told;

	private String ticks(ProtoChunk c) {
		var t = ((ProtoChunkTicks<?>) c.getBlockTicks()).scheduledTicks();
		ticking += t.size();
		return t + " " + ((ProtoChunkTicks<?>) c.getFluidTicks()).scheduledTicks();
	}

	private void run() throws Exception {
		say("trees %s", server.getServerVersion());
		for (ServerLevel l : server.getAllLevels()) {
			String dim = l.dimension().location().getPath();
			boolean over = dim.equals("overworld");
			List<Place> places = new ArrayList<>();
			int n = over ? 14 : 5;
			for (int i = 0; i < n; i++) places.add(place(l, (dim.equals("the_end") ? 90 : 40) + i * 57, 60 + i * i * 31));
			if (over) {
				// most of them on grass
				for (int i = 0, k = 3; i < 400 && k < n; i++) {
					int cx = -900 + i % 20 * 61, cz = 700 + i / 20 * 53;
					if (on(() -> grass(l, cx - 1, cz - 1) && grass(l, cx + 1, cz + 1) && grass(l, cx + 1, cz - 1))) places.set(k++, place(l, cx, cz));
				}
			}
			say("%s | %d places", dim, n);
			ProtoChunk empty = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, l, l.registryAccess().registryOrThrow(Registries.BIOME), null);
			empty.setPersistedStatus(before());
			if (over && Boolean.getBoolean("logic.profile")) {
				watch(l, places, empty);
				return;
			}
			if (!dim.equals("the_end")) features(l, places, empty);
			if (!dim.equals("the_end")) tunnels(l, over ? 30 : 12);
			biomes(l, places, empty, over ? 8 : 4);
		}
		say("done");
	}

	/** Everything that can grow, many times over one another. */
	private void features(ServerLevel l, List<Place> places, ProtoChunk empty) {
		var gen = l.getChunkSource().getGenerator();
		int all = 0, bad = 0, grown = 0, turn = 0;
		ticking = 0;
		for (var f : server.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).holders().toList()) {
			String name = f.key().location().getPath();
			if (name.contains("end_") || name.contains("monster_room")) continue;
			for (int again = 0; again < 2; again++) {
				Place p = places.get(turn++ % places.size());
				ProtoChunk[][] c = new ProtoChunk[2][];
				String[] fate = new String[2];
				for (int pass = 0; pass < 2; pass++) {
					Grove.off = pass == 0;
					c[pass] = copy(p, null, 0);
					WorldgenRandom r = new WorldgenRandom(new XoroshiroRandomSource(turn * 7919L));
					StringBuilder o = new StringBuilder();
					for (int i : INNER) {
						prime(c[pass][i]);
						WorldGenRegion w = region(p, c[pass], i, empty);
						for (int k = 0; k < 6; k++) {
							int x = (p.cx + i / 5 - 2 << 4) + r.nextInt(16), z = (p.cz + i % 5 - 2 << 4) + r.nextInt(16);
							int y = k < 4 ? w.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) : 40 + r.nextInt(80);
							try {
								boolean did = f.value().place(w, gen, r, new BlockPos(x, y, z));
								if (did && pass == 1) grown++;
								o.append(did ? '1' : '0');
							} catch (Exception e) {
								if (told++ < 4) {
									say("thrown by %s, %s", name, pass == 0 ? "game" : "ours");
									e.printStackTrace(System.out);
								}
								o.append(e.getClass().getSimpleName());
							}
						}
						o.append(w.getRandom().nextLong());
					}
					fate[pass] = o.append(r.nextLong()).toString();
				}
				Grove.off = false;
				all++;
				String d = differ(c[0], c[1]);
				if (d != null || !fate[0].equals(fate[1])) {
					if (bad++ < 25) say("same %s %s | DIFFERS %s%s", l.dimension().location().getPath(), name, d, fate[0].equals(fate[1]) ? "" : " | other fate");
				}
			}
		}
		say("same %s features | %d of %d differ | %d things grown, %d ticks", l.dimension().location().getPath(), bad, all, grown, ticking);
	}

	private void watch(ServerLevel l, List<Place> places, ProtoChunk empty) throws Exception {
		Grove.off = Boolean.getBoolean("logic.off");
		var set = ((NoiseBasedChunkGenerator) l.getChunkSource().getGenerator()).generatorSettings();
		List<Holder<Biome>> all = new ArrayList<>(l.getChunkSource().getGenerator().getBiomeSource().possibleBiomes());
		all.removeIf(h -> !List.of(System.getProperty("logic.biomes", "forest,dark_forest,birch_forest,taiga,jungle,old_growth_spruce_taiga,swamp,plains").split(",")).contains(h.unwrapKey().get().location().getPath()));
		Callable<Object> work = () -> {
			long end = System.nanoTime() + 25000000000L, took = 0;
			int turn = 0, n = 0;
			while (System.nanoTime() < end) {
				Holder<Biome> b = all.get(turn % all.size());
				var gen = new NoiseBasedChunkGenerator(new FixedBiomeSource(b), set);
				Place p = places.get(3 + turn++ * 5 % (places.size() - 3));
				ProtoChunk[] c = copy(p, b, 0);
				for (int i : INNER) {
					prime(c[i]);
					WorldGenRegion w = region(p, c, i, empty);
					long t = System.nanoTime();
					gen.applyBiomeDecoration(w, c[i], l.structureManager().forWorldGenRegion(w));
					took += System.nanoTime() - t;
					n++;
				}
			}
			say("watch | %.3f ms per chunk", took / 1e6 / n);
			return null;
		};
		work.call();
		profile("trees", work);
		say("done");
	}

	/** Caves dug into chunks that have their ground. */
	private void tunnels(ServerLevel l, int many) {
		var gen = (NoiseBasedChunkGenerator) l.getChunkSource().getGenerator();
		int bad = 0, all = 0;
		for (int round = 0; round < 3; round++) {
			long[] time = new long[2];
			int n = 0, dug = 0;
			for (int k = 0; k < many; k++) {
				int cx = 700 + k * 23, cz = -500 + k * 41;
				ProtoChunk[] base = on(() -> {
					ProtoChunk[] c = new ProtoChunk[9];
					for (int i = 0; i < 9; i++) c[i] = (ProtoChunk) l.getChunk(cx + i / 3, cz + i % 3, ChunkStatus.SURFACE, true);
					return c;
				});
				for (int i = 0; i < 9; i++) {
					ProtoChunk[][] out = new ProtoChunk[2][25];
					String[] masks = new String[2];
					for (int q = 0; q < 2; q++) {
						int pass = q ^ (k + i) & 1;
						dev.nitrogenium.gen.Burrow.off = pass == 0;
						ProtoChunk a = base[i];
						LevelChunkSection[] s = new LevelChunkSection[a.getSections().length];
						for (int y = 0; y < s.length; y++) s[y] = copied(a.getSections()[y]);
						ProtoChunk b = new ProtoChunk(a.getPos(), UpgradeData.EMPTY, s, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(), l, l.registryAccess().registryOrThrow(Registries.BIOME), null);
						b.setPersistedStatus(ChunkStatus.SURFACE);
						for (var h : a.getHeightmaps()) b.setHeightmap(h.getKey(), h.getValue().getRawData().clone());
						StaticCache2D<GenerationChunkHolder> near = StaticCache2D.create(a.getPos().x, a.getPos().z, 8, (x, z) -> new Holds(new ChunkPos(x, z), new ProtoChunk(new ChunkPos(x, z), UpgradeData.EMPTY, l, l.registryAccess().registryOrThrow(Registries.BIOME), null)));
						WorldGenRegion w = new WorldGenRegion(l, near, ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.CARVERS), b);
						long t = System.nanoTime();
						gen.applyCarvers(w, l.getSeed(), l.getChunkSource().randomState(), l.getBiomeManager(), l.structureManager().forWorldGenRegion(w), b, net.minecraft.world.level.levelgen.GenerationStep.Carving.AIR);
						time[pass] += System.nanoTime() - t;
						masks[pass] = Arrays.toString(b.getOrCreateCarvingMask(net.minecraft.world.level.levelgen.GenerationStep.Carving.AIR).toArray());
						Arrays.fill(out[pass], b);
						n++;
					}
					dev.nitrogenium.gen.Burrow.off = false;
					all++;
					if (masks[0].length() > 4) dug++;
					String d = differ(out[0], out[1]);
					if (d != null || !masks[0].equals(masks[1])) if (bad++ < 6) say("same %s tunnels | DIFFERS %s", l.dimension().location().getPath(), d);
				}
			}
			say("tunnels %s | round %d | per chunk: game %.3f ms, ours %.3f ms | %d chunks dug", l.dimension().location().getPath(), round, time[0] / 5e5 / n, time[1] / 5e5 / n, dug);
		}
		say("same %s tunnels | %d of %d differ", l.dimension().location().getPath(), bad, all);
	}

	/** Whole chunks as the game grows them, once for every biome there is. */
	private void biomes(ServerLevel l, List<Place> places, ProtoChunk empty, int rounds) {
		var set = ((NoiseBasedChunkGenerator) l.getChunkSource().getGenerator()).generatorSettings();
		List<Holder<Biome>> all = new ArrayList<>(l.getChunkSource().getGenerator().getBiomeSource().possibleBiomes());
		all.sort(Comparator.comparing(h -> h.unwrapKey().get().location().toString()));
		int bad = 0, seen = 0;
		for (int round = 0; round < rounds; round++) {
			long[] time = new long[2];
			ticking = 0;
			StringBuilder slow = new StringBuilder();
			int turn = round;
			for (Holder<Biome> b : all) {
				var gen = new NoiseBasedChunkGenerator(new FixedBiomeSource(b), set);
				Place p = places.get(turn++ % places.size());
				ProtoChunk[][] c = new ProtoChunk[2][];
				long[] took = new long[2];
				for (int q = 0; q < 2; q++) {
					int pass = q ^ turn & 1;
					Grove.off = pass == 0;
					c[pass] = copy(p, b, 0);
					for (int i : INNER) {
						prime(c[pass][i]);
						WorldGenRegion w = region(p, c[pass], i, empty);
						long t = System.nanoTime();
						gen.applyBiomeDecoration(w, c[pass][i], l.structureManager().forWorldGenRegion(w));
						took[pass] += System.nanoTime() - t;
					}
				}
				Grove.off = false;
				time[0] += took[0];
				time[1] += took[1];
				if (round == rounds - 1) slow.append(String.format(Locale.ROOT, " %s %.2f/%.2f", b.unwrapKey().get().location().getPath(), took[0] / 9e6, took[1] / 9e6));
				seen++;
				String d = differ(c[0], c[1]);
				if (d != null && bad++ < 15) say("same %s | DIFFERS %s", b.unwrapKey().get().location().getPath(), d);
			}
			say("grow %s | round %d | %d biomes | per chunk: game %.3f ms, ours %.3f ms | %d ticks |%s", l.dimension().location().getPath(), round, all.size(), time[0] / 9e6 / all.size(), time[1] / 9e6 / all.size(), ticking, slow);
		}
		say("same %s biomes | %d of %d differ", l.dimension().location().getPath(), bad, seen);
	}

	private void profile(String name, Callable<?> work) throws Exception {
		Path f = Paths.get(name + ".jfr");
		try (Recording r = new Recording(jdk.jfr.Configuration.getConfiguration("profile"))) {
			r.enable("jdk.ExecutionSample").withPeriod(java.time.Duration.ofMillis(5));
			r.start();
			work.call();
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
			print("self", self.get(who), total, 70, 0.004);
			print("incl", all.get(who), total, 170, 0.006);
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
	/** The game's own copy of a section of one kind writes into the original. */
	@SuppressWarnings("unchecked")
	private static LevelChunkSection copied(LevelChunkSection s) {
		net.minecraft.world.level.chunk.PalettedContainer<net.minecraft.world.level.block.state.BlockState> p = (net.minecraft.world.level.chunk.PalettedContainer<net.minecraft.world.level.block.state.BlockState>) s.getStates().recreate();
		for (int i = 0; i < 4096; i++) p.getAndSetUnchecked(i & 15, i >> 8, i >> 4 & 15, s.getBlockState(i & 15, i >> 8, i >> 4 & 15));
		return new LevelChunkSection(p, s.getBiomes());
	}
}
