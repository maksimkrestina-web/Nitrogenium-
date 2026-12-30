package dev.nitrogenium.gametest;

import dev.nitrogenium.light.Glow;
import java.lang.management.*;
import java.util.*;
import java.util.concurrent.*;
import java.nio.file.*;
import jdk.jfr.*;
import jdk.jfr.consumer.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.lighting.*;

/** Two light engines over the same chunks, one that goes the game's way and one that goes ours: every section, every message. */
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

	private static final int SIDE = 13;

	private final class Side implements LightChunkGetter {
		final ServerLevel l;
		final LevelChunk[] all;
		final int cx, cz;
		final Set<String> told = new HashSet<>();
		final LevelLightEngine engine;
		final boolean off;
		long time, steps;
		boolean quiet;

		Side(ServerLevel l, LevelChunk[] all, int cx, int cz, boolean off) {
			this.l = l;
			this.all = all;
			this.cx = cx;
			this.cz = cz;
			this.off = off;
			Glow.off = off;
			engine = new LevelLightEngine(this, true, l.dimensionType().hasSkyLight());
			Glow.off = false;
		}

		@Override
		public LightChunk getChunkForLighting(int x, int z) {
			int i = x - cx, j = z - cz;
			return i < 0 || j < 0 || i >= SIDE || j >= SIDE ? null : all[i * SIDE + j];
		}

		@Override
		public BlockGetter getLevel() {
			return l;
		}

		@Override
		public void onLightUpdate(LightLayer layer, SectionPos p) {
			if (!quiet) told.add(layer + " " + p.asLong());
		}

		void go() {
			Glow.off = off;
			long t = CPU.getCurrentThreadCpuTime();
			steps += engine.runLightUpdates();
			time += CPU.getCurrentThreadCpuTime() - t;
			Glow.off = false;
		}

		void doing(Runnable r) {
			Glow.off = off;
			long t = CPU.getCurrentThreadCpuTime();
			r.run();
			time += CPU.getCurrentThreadCpuTime() - t;
			Glow.off = false;
		}
	}

	private static final ThreadMXBean CPU = ManagementFactory.getThreadMXBean();

	private static String differ(Side a, Side b) {
		int n = 0;
		StringBuilder o = new StringBuilder();
		for (int x = -2; x < SIDE + 2; x++) for (int z = -2; z < SIDE + 2; z++) for (int y = a.engine.getMinLightSection() - 1; y <= a.engine.getMaxLightSection(); y++) {
			SectionPos p = SectionPos.of(a.cx + x, y, a.cz + z);
			for (LightLayer t : LightLayer.values()) {
				DataLayer u = a.engine.getLayerListener(t).getDataLayerData(p), v = b.engine.getLayerListener(t).getDataLayerData(p);
				if (u == null && v == null) continue;
				if (u == null || v == null || !Arrays.equals(u.copy().getData(), v.copy().getData())) {
					if (n++ < 3) {
						String how = u == null ? "none" : v == null ? "ours none" : "";
						if (u != null && v != null) for (int i = 0; i < 4096; i++) if (u.get(i & 15, i >> 8, i >> 4 & 15) != v.get(i & 15, i >> 8, i >> 4 & 15)) {
							how = String.format("cell %d %d %d: %d, ours %d", i & 15, i >> 8, i >> 4 & 15, u.get(i & 15, i >> 8, i >> 4 & 15), v.get(i & 15, i >> 8, i >> 4 & 15));
							break;
						}
						o.append(" " + t + " " + x + " " + y + " " + z + " " + how + ";");
					}
				}
			}
		}
		if (!a.told.equals(b.told)) {
			n++;
			o.append(" told " + a.told.size() + " " + b.told.size());
		}
		a.told.clear();
		b.told.clear();
		return n == 0 ? null : n + ":" + o;
	}

	private void run() throws Exception {
		say("light %s", server.getServerVersion());
		for (ServerLevel l : server.getAllLevels()) {
			String dim = l.dimension().location().getPath();
			int bad = 0, all = 0;
			for (int place = 0; place < (dim.equals("overworld") ? 6 : 3); place++) {
				int at0 = place + Integer.getInteger("logic.place", 0), cx = -400 + at0 * 131, cz = 300 + at0 * 47;
				LevelChunk[] c = new LevelChunk[SIDE * SIDE];
				for (int i = 0; i < c.length; i++) {
					int k = i;
					c[i] = on(() -> l.getChunk(cx + k / SIDE, cz + k % SIDE));
				}
				if (Boolean.getBoolean("logic.profile")) {
					Callable<Object> work = () -> {
						long end = System.nanoTime() + 20000000000L, n = 0, took = 0;
						while (System.nanoTime() < end) {
							Side q = new Side(l, c, cx, cz, Boolean.getBoolean("logic.off"));
							q.quiet = true;
							for (int i = 0; i < c.length; i += 2) {
								int from = i, to = Math.min(c.length, i + 2);
								q.doing(() -> {
									for (int j = from; j < to; j++) {
										LevelChunk k = c[j];
										for (int y = 0; y < k.getSectionsCount(); y++) if (!k.getSection(y).hasOnlyAir()) q.engine.updateSectionStatus(SectionPos.of(k.getPos(), k.getSectionYFromSectionIndex(y)), false);
										q.engine.propagateLightSources(k.getPos());
									}
								});
								q.go();
							}
							took += q.time;
							n += c.length;
						}
						say("watch | %.3f ms per chunk", took / 1e6 / n);
						return null;
					};
					work.call();
					profile("light", work);
					say("done");
					return;
				}
				Side a = null, b = null;
				for (int round = 0; round < 4; round++) {
					Side p = new Side(l, c, cx, cz, true), q = new Side(l, c, cx, cz, false);
					Random r = new Random(round * 31L + place);
					List<Integer> order = new ArrayList<>();
					for (int i = 0; i < c.length; i++) order.add(i);
					if (round % 2 == 1) Collections.shuffle(order, r);
					p.quiet = q.quiet = round > 1;
					int at = 0;
					while (at < order.size()) {
						int n = 1 + r.nextInt(4), from = at, to = Math.min(order.size(), at + n);
						at = to;
						for (Side s : r.nextBoolean() ? new Side[] {p, q} : new Side[] {q, p}) {
							s.doing(() -> {
								for (int i = from; i < to; i++) {
									LevelChunk k = c[order.get(i)];
									for (int y = 0; y < k.getSectionsCount(); y++) if (!k.getSection(y).hasOnlyAir()) s.engine.updateSectionStatus(SectionPos.of(k.getPos(), k.getSectionYFromSectionIndex(y)), false);
									s.engine.propagateLightSources(k.getPos());
								}
							});
							s.go();
						}
						if (round < 2 && at % 5 == 0) {
							all++;
							String d = differ(p, q);
							if (d != null && bad++ < 6) say("same %s start | DIFFERS place %d round %d after %d: %s", dim, place, round, at, d);
						}
					}
					all++;
					p.told.clear();
					q.told.clear();
					String d = differ(p, q);
					if (d != null && bad++ < 6) say("same %s start | DIFFERS place %d round %d: %s", dim, place, round, d);
					if (round == 3) say("start %s place %d | %d chunks | game %.3f ms, ours %.3f ms per chunk | %d steps, %d", dim, place, c.length, p.time / 1e6 / c.length, q.time / 1e6 / c.length, p.steps, q.steps);
					a = p;
					b = q;
				}
				// changes of every kind
				a.quiet = b.quiet = false;
				Random r = new Random(place + 5);
				int blocks = Block.BLOCK_STATE_REGISTRY.size();
				for (int stage = 0; stage < 4; stage++) {
					a.time = b.time = 0;
					int rounds = stage == 0 ? 400 : 120, many = stage == 0 ? 1 : stage == 1 ? 12 : stage == 2 ? 200 : 60;
					for (int k = 0; k < rounds; k++) {
						int ox = r.nextInt(SIDE * 16 - 40) + 20, oz = r.nextInt(SIDE * 16 - 40) + 20;
						int oy = l.getMinBuildHeight() + 8 + r.nextInt(l.getHeight() - 60), kind = r.nextInt(4);
						if (r.nextBoolean()) oy = c[(ox >> 4) * SIDE + (oz >> 4)].getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, ox & 15, oz & 15) + r.nextInt(5) - 2;
						for (int n = 0; n < many; n++) {
							int x = ox + (many == 1 ? 0 : r.nextInt(12) - 6), z = oz + (many == 1 ? 0 : r.nextInt(12) - 6), y = Math.max(l.getMinBuildHeight(), Math.min(l.getMinBuildHeight() + l.getHeight() - 1, oy + (many == 1 ? 0 : r.nextInt(12) - 6)));
							BlockState now = kind == 0 ? Blocks.AIR.defaultBlockState() : kind == 1 ? Blocks.STONE.defaultBlockState() : kind == 2 ? Block.stateById(r.nextInt(blocks)) : (r.nextBoolean() ? Blocks.GLOWSTONE : r.nextBoolean() ? Blocks.TORCH : Blocks.STONE_SLAB).defaultBlockState();
							LevelChunk h = c[(x >> 4) * SIDE + (z >> 4)];
							LevelChunkSection s = h.getSection(h.getSectionIndex(y));
							boolean was = s.hasOnlyAir();
							BlockState old = s.setBlockState(x & 15, y & 15, z & 15, now, false);
							if (was != s.hasOnlyAir()) {
								SectionPos p = SectionPos.of(h.getPos(), y >> 4);
								a.engine.updateSectionStatus(p, s.hasOnlyAir());
								b.engine.updateSectionStatus(p, s.hasOnlyAir());
							}
							if (old != now) {
								h.getSkyLightSources().update(h, x & 15, y, z & 15);
								BlockPos p = new BlockPos((cx << 4) + x, y, (cz << 4) + z);
								a.engine.checkBlock(p);
								b.engine.checkBlock(p);
							}
						}
						if (r.nextBoolean()) {
							a.go();
							b.go();
						} else {
							b.go();
							a.go();
						}
						all++;
						String d = differ(a, b);
						if (d != null && bad++ < 12) say("same %s changes | DIFFERS place %d stage %d round %d: %s", dim, place, stage, k, d);
					}
					if (place == 2) say("changes %s | %d at once | game %.1f us, ours %.1f us", dim, many, a.time / 1e3 / rounds, b.time / 1e3 / rounds);
				}
				// chunks that go away
				for (int i = 0; i < c.length; i += 3) for (Side s : new Side[] {a, b}) {
					s.engine.setLightEnabled(c[i].getPos(), false);
					for (int y = 0; y < c[i].getSectionsCount(); y++) s.engine.updateSectionStatus(SectionPos.of(c[i].getPos(), c[i].getSectionYFromSectionIndex(y)), true);
					if (i % 2 == 0) s.go();
				}
				a.go();
				b.go();
				all++;
				String d = differ(a, b);
				if (d != null && bad++ < 12) say("same %s gone | DIFFERS place %d: %s", dim, place, d);
			}
			say("same %s light | %d of %d differ", dim, bad, all);
		}
		say("done");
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
}
