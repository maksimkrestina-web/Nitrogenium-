package dev.nitrogenium.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.*;
import io.netty.channel.embedded.EmbeddedChannel;
import java.lang.management.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import jdk.jfr.*;
import jdk.jfr.consumer.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;

/** Heavy scenes for the game's logic on a server without a screen: CPU time per tick and where it goes. */
public class LightPort implements ModInitializer {
	private static final ThreadMXBean CPU = ManagementFactory.getThreadMXBean();
	private static final String WHO = System.getProperty("logic.who", "none");
	private static final String ONLY = System.getProperty("logic.only", "");
	private static final boolean PROFILE = Boolean.getBoolean("logic.profile");
	/** Same beginning, same seeds: every run has to go the same way, tick by tick. */
	private static final boolean TWIN = Boolean.getBoolean("logic.twin");
	private static final String DUMP = System.getProperty("logic.dump", "");
	public static final java.util.concurrent.atomic.AtomicLong SEED = new java.util.concurrent.atomic.AtomicLong();
	public static volatile boolean seeded;
	private MinecraftServer server;
	private ServerLevel level;
	private ServerPlayer player;
	private volatile long ticks;
	private volatile boolean measuring;
	private long wall0, cpu0, wall, cpu, alloc0, alloc;
	private double worst;
	private int n;
	private int place;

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
		ServerTickEvents.START_SERVER_TICK.register(s -> {
			wall0 = System.nanoTime();
			cpu0 = CPU.getCurrentThreadCpuTime();
			alloc0 = ((com.sun.management.ThreadMXBean) CPU).getCurrentThreadAllocatedBytes();
		});
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (measuring) {
				long w = System.nanoTime() - wall0;
				wall += w;
				worst = Math.max(worst, w / 1e6);
				cpu += CPU.getCurrentThreadCpuTime() - cpu0;
				alloc += ((com.sun.management.ThreadMXBean) CPU).getCurrentThreadAllocatedBytes() - alloc0;
				n++;
			}
			if (twinLeft > 0) twinTick();
			ticks++;
		});
		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			watchdog(s);
			server = s;
			level = s.overworld();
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

	private void cmd(String... all) {
		on(() -> {
			for (String c : all) server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c);
			return null;
		});
	}

	private void ticks(int k) throws InterruptedException {
		long to = ticks + k;
		while (ticks < to) Thread.sleep(2);
	}

	private Map<String, Long> threads() {
		Map<String, Long> m = new TreeMap<>();
		for (long id : CPU.getAllThreadIds()) {
			ThreadInfo i = CPU.getThreadInfo(id);
			long t = CPU.getThreadCpuTime(id);
			if (i != null && t > 0) m.merge(i.getThreadName().replaceAll("[-#\\s]*\\d+$", ""), t, Long::sum);
		}
		return m;
	}

	private void begin() {
		wall = cpu = alloc = 0;
		worst = 0;
		n = 0;
		measuring = true;
	}

	private interface Setup {
		void run() throws Exception;
	}

	private volatile int twinLeft;
	private int twinAt;
	private int cxNow;
	private String twinName;
	private final StringBuilder[] twinOut = {new StringBuilder(), new StringBuilder(), new StringBuilder()};
	private static java.lang.reflect.Field seedField;

	private static long shape(Object o) {
		if (!(o instanceof net.minecraft.world.phys.shapes.VoxelShape s)) return 5;
		long h = 7;
		for (var b : s.toAabbs()) for (double d : new double[]{b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ}) h = mix(h, Double.doubleToLongBits(d));
		return h;
	}

	/** A method by its name, whatever it takes besides: a world, a place and a side are at hand. */
	private static Object ask(Object of, String name, Object... has) throws Exception {
		for (var m : of.getClass().getMethods()) {
			if (!m.getName().equals(name) || m.isBridge()) continue;
			Class<?>[] t = m.getParameterTypes();
			Object[] a = new Object[t.length];
			boolean all = true;
			for (int i = 0; i < t.length && all; i++) {
				all = false;
				for (Object h : has) if (t[i].isInstance(h)) {
					a[i] = h;
					all = true;
				}
			}
			if (!all) continue;
			m.setAccessible(true);
			return m.invoke(of, a);
		}
		return "none";
	}

	/** Everything the game works out about its blocks at the start, as numbers to compare. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	private void blocks() throws Exception {
		long states = 1, values = 1, sides = 1, shapes = 1, light = 1, texts = 1;
		var level = net.minecraft.world.level.EmptyBlockGetter.INSTANCE;
		var zero = net.minecraft.core.BlockPos.ZERO;
		int n = 0;
		for (var state : net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY) {
			n++;
			for (Object q : state.getProperties()) {
				var p = (net.minecraft.world.level.block.state.properties.Property) q;
				values = mix(values, p.getName().hashCode() * 31L + p.getName(state.getValue(p)).hashCode());
				values = mix(values, (state.hasProperty(p) ? 1 : 0) + ((Optional<?>) state.getOptionalValue(p)).get().toString().hashCode());
				for (Object v : p.getPossibleValues()) {
					states = mix(states, net.minecraft.world.level.block.Block.getId((net.minecraft.world.level.block.state.BlockState) state.setValue(p, (Comparable) v)));
					states = mix(states, net.minecraft.world.level.block.Block.getId((net.minecraft.world.level.block.state.BlockState) state.trySetValue(p, (Comparable) v)));
				}
				states = mix(states, net.minecraft.world.level.block.Block.getId((net.minecraft.world.level.block.state.BlockState) state.cycle(p)));
			}
			var W = net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED;
			var A = net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_25;
			states = mix(states, net.minecraft.world.level.block.Block.getId(state.trySetValue(W, true)));
			values = mix(values, (state.hasProperty(A) ? 1 : 0) + state.getOptionalValue(A).hashCode());
			try {
				state.setValue(A, 999);
				values = mix(values, 1);
			} catch (IllegalArgumentException e) {
				values = mix(values, e.getMessage().hashCode());
			}
			try {
				values = mix(values, state.getValue(A));
			} catch (IllegalArgumentException e) {
				values = mix(values, e.getMessage().hashCode());
			}
			texts = mix(texts, state.toString().hashCode());
			for (var d : net.minecraft.core.Direction.values()) {
				for (var t : net.minecraft.world.level.block.SupportType.values()) sides = mix(sides, state.isFaceSturdy(level, zero, d, t) ? 1 : 0);
				shapes = mix(shapes, shape(ask(state, "getFaceOcclusionShape", level, zero, d)));
			}
			for (String k : new String[]{"getOcclusionShape", "getCollisionShape", "getShape", "getBlockSupportShape"}) shapes = mix(shapes, shape(ask(state, k, level, zero, net.minecraft.world.phys.shapes.CollisionContext.empty())));
			for (String k : new String[]{"isSolidRender", "blocksMotion", "isCollisionShapeFullBlock", "propagatesSkylightDown", "hasLargeCollisionShape", "getLightBlock", "getLightDampening", "isSolid", "getLightEmission", "isRandomlyTicking", "canOcclude"}) light = mix(light, ask(state, k, level, zero).toString().hashCode());
			var f = state.getFluidState();
			for (Object q : f.getProperties()) values = mix(values, f.getValue((net.minecraft.world.level.block.state.properties.Property) q).toString().hashCode());
			texts = mix(texts, f.toString().hashCode());
		}
		say("%s | static %d states: neighbours %x values %x sides %x shapes %x light %x texts %x", WHO, n, states, values, sides, shapes, light, texts);
	}

	private static long mix(long h, long v) {
		h = (h ^ v) * 0x9E3779B97F4A7C15L;
		return h ^ h >>> 29;
	}

	private static long state(net.minecraft.util.RandomSource r) {
		if (r instanceof Told t) r = t.of;
		try {
			if (seedField == null) {
				seedField = net.minecraft.world.level.levelgen.LegacyRandomSource.class.getDeclaredField("seed");
				seedField.setAccessible(true);
			}
			return r instanceof net.minecraft.world.level.levelgen.LegacyRandomSource ? ((java.util.concurrent.atomic.AtomicLong) seedField.get(r)).get() : 0;
		} catch (ReflectiveOperationException e) {
			return 0;
		}
	}

	/** Goals that run, where the path is, how long nobody has been near. */
	private static String doing(net.minecraft.world.entity.Mob m) {
		var o = new StringBuilder(" does ");
		try {
			for (String n : new String[]{"goalSelector", "targetSelector"}) {
				var f = net.minecraft.world.entity.Mob.class.getDeclaredField(n);
				f.setAccessible(true);
				for (var g : ((net.minecraft.world.entity.ai.goal.GoalSelector) f.get(m)).getAvailableGoals()) if (g.isRunning()) o.append(g.getGoal().getClass().getSimpleName()).append(' ');
			}
		} catch (ReflectiveOperationException x) {
			o.append(x);
		}
		var n = m.getNavigation();
		var p = n.getPath();
		o.append("| nav ").append(n.isDone()).append(p == null ? " none" : " " + p.getNextNodeIndex() + "/" + p.getNodeCount() + " " + p.getTarget()).append(" idle ").append(m.getNoActionTime());
		var c = m.level().players();
		double d = 1e9;
		for (var q : c) d = Math.min(d, q.distanceToSqr(m));
		return o.append(String.format(Locale.ROOT, " player %.6f of %d", d, c.size())).toString();
	}

	private void twinTick() {
		int t = ++twinAt;
		hear(t);
		boolean dump = false;
		for (String d : DUMP.split(",")) if (d.equals(twinName + ":" + t)) dump = true;
		long all = mix(1, state(level.getRandom()));
		if (dump) say("D %s:%d | level %x", twinName, t, state(level.getRandom()));
		for (net.minecraft.world.entity.Entity e : level.getAllEntities()) {
			if (e instanceof ServerPlayer) continue;
			long h = mix(e.getId(), net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getId(e.getType()));
			h = mix(mix(mix(h, Double.doubleToLongBits(e.getX() + 0.0)), Double.doubleToLongBits(e.getY() + 0.0)), Double.doubleToLongBits(e.getZ() + 0.0));
			var v = e.getDeltaMovement();
			h = mix(mix(mix(h, Double.doubleToLongBits(v.x + 0.0)), Double.doubleToLongBits(v.y + 0.0)), Double.doubleToLongBits(v.z + 0.0));
			h = mix(mix(h, Float.floatToIntBits(e.getYRot())), Float.floatToIntBits(e.getXRot()));
			h = mix(mix(h, e.onGround() ? 1 : 0), Double.doubleToLongBits(e.fallDistance));
			h = mix(mix(h, e.getRemainingFireTicks()), e.isInWater() ? 1 : 0);
			long rs = state(e.getRandom());
			h = mix(h, rs);
			String more = "";
			if (e instanceof net.minecraft.world.entity.LivingEntity l) {
				h = mix(mix(mix(h, Float.floatToIntBits(l.getHealth())), Float.floatToIntBits(l.yBodyRot)), Float.floatToIntBits(l.yHeadRot));
				h = mix(mix(h, l.deathTime), l.hurtTime);
				more = " hp " + l.getHealth();
			}
			if (e instanceof net.minecraft.world.entity.Mob m && m.getTarget() != null) h = mix(h, m.getTarget().getId());
			if (e instanceof net.minecraft.world.entity.item.ItemEntity i) {
				h = mix(mix(h, i.getItem().getCount()), i.getAge());
				more = " x" + i.getItem().getCount() + " age " + i.getAge();
			}
			if (dump && e instanceof net.minecraft.world.entity.Mob m) more += doing(m);
			all = mix(all, h);
			if (dump) say("D %s:%d | %d %s %s v %s r %.3f %.3f g %b rnd %x%s", twinName, t, e.getId(), e.getType().toShortString(), e.position(), v, e.getYRot(), e.getXRot(), e.onGround(), rs, more);
		}
		twinOut[0].append(Integer.toHexString((int) (all >>> 32))).append(' ');
		if (t % 10 == 0 || dump) {
			long b = 7;
			for (int x = -4; x < 4; x++) for (int z = -4; z < 4; z++) {
				var c = level.getChunkSource().getChunkNow((cxNow >> 4) + x, z);
				if (c == null) continue;
				int q = 0;
				for (var sec : c.getSections()) {
					q++;
					if (sec.hasOnlyAir()) continue;
					long one = q;
					for (int i = 0; i < 4096; i++) {
						int id = net.minecraft.world.level.block.Block.getId(sec.getBlockState(i & 15, i >> 8, i >> 4 & 15));
						if (id != 0) one = mix(one, id * 4096L + i);
					}
					b = mix(b, one);
					if (dump) say("B %s:%d | %d %d %d %x", twinName, t, x, z, q, one);
				}
			}
			if (t % 10 == 0) twinOut[1].append(Integer.toHexString((int) (b >>> 32))).append(' ');
		}
		if (t % 20 == 0 || dump) {
			long b = 9;
			for (int x = -4; x < 4; x++) for (int z = -4; z < 4; z++) {
				var c = level.getChunkSource().getChunkNow((cxNow >> 4) + x, z);
				if (c == null) continue;
				var list = new ArrayList<>(c.getBlockEntities().values());
				list.sort(Comparator.comparing(q -> q.getBlockPos()));
				for (var be : list) {
					long one = mix(be.getBlockPos().asLong(), be.saveWithoutMetadata(level.registryAccess()).hashCode());
					b = mix(b, one);
					if (dump) say("C %s:%d | %s %s", twinName, t, be.getBlockPos().toShortString(), be.saveWithoutMetadata(level.registryAccess()));
				}
			}
			if (t % 20 == 0) twinOut[2].append(Integer.toHexString((int) (b >>> 32))).append(' ');
		}
		if (told != null) trace();
		if (--twinLeft == 0) server.tickRateManager().setFrozen(true);
	}

	/** Waits until no chunk comes, goes or changes its state any more. */
	private void settle() throws Exception {
		long last = -1;
		for (int calm = 0; calm < 20; ) {
			Thread.sleep(80);
			long now = on(() -> {
				long h = level.getChunkSource().getLoadedChunksCount();
				int c = 0;
				for (int x = -14; x <= 14; x++) for (int z = -14; z <= 14; z++) {
					BlockPos p = new BlockPos(cxNow + x * 16 + 8, 100, z * 16 + 8);
					if (level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) != null) c++;
					if (level.isPositionEntityTicking(p)) c += 1000;
				}
				boolean all = true;
				for (int x = -4; x < 4; x++) for (int z = -4; z < 4; z++) all &= level.isPositionEntityTicking(new BlockPos(cxNow + x * 16 + 8, 100, z * 16 + 8));
				return all ? h * 100000000L + c : -1L;
			});
			if (now == last && now >= 0) calm++;
			else calm = 0;
			last = now;
		}
	}

	/**
	 * Chunks tick in the order of a hash map, and that order remembers how the map has grown and shrunk; here it is
	 * filled anew, so that two runs begin with the same one.
	 */
	private void canon() {
		try {
			Object keeper = field(net.minecraft.server.level.ChunkMap.class, "distanceManager").get(level.getChunkSource().chunkMap);
			java.lang.reflect.Field t;
			try {
				t = field(net.minecraft.server.level.DistanceManager.class, "simulationChunkTracker");
			} catch (NoSuchFieldException e) {
				t = field(net.minecraft.server.level.DistanceManager.class, "tickingTicketsTracker");
			}
			Object tracker = t.get(keeper);
			var m = (it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap) field(tracker.getClass(), "chunks").get(tracker);
			long[] keys = m.keySet().toLongArray();
			Arrays.sort(keys);
			byte[] v = new byte[keys.length];
			for (int i = 0; i < v.length; i++) v[i] = m.get(keys[i]);
			m.clear();
			m.trim();
			for (int i = 0; i < v.length; i++) m.put(keys[i], v[i]);
			java.lang.reflect.Method set = tracker.getClass().getDeclaredMethod("setLevel", long.class, int.class);
			set.setAccessible(true);
			if (keys.length > 0) set.invoke(tracker, keys[0], (int) v[0]);
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}

	private static java.lang.reflect.Field field(Class<?> c, String name) throws NoSuchFieldException {
		java.lang.reflect.Field f = c.getDeclaredField(name);
		f.setAccessible(true);
		return f;
	}

	private void alike(long salt) {
		try {
			java.lang.reflect.Field f;
			try {
				f = field(net.minecraft.world.entity.Entity.class, "ENTITY_COUNTER");
			} catch (NoSuchFieldException e) {
				f = field(ServerLevel.class, "ENTITY_COUNTER");
			}
			((java.util.concurrent.atomic.AtomicInteger) f.get(null)).set((int) (1000000 + salt * 100000));
			f = net.minecraft.world.level.Level.class.getDeclaredField("randValue");
			f.setAccessible(true);
			f.setInt(level, (int) (salt * 7919 + 13));
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
		SEED.set(salt * 1000003L + 17);
		seeded = true;
		level.getRandom().setSeed(salt * 31 + 7);
		((net.minecraft.world.level.storage.ServerLevelData) level.getLevelData()).setGameTime(5000000 + salt * 100000);
	}

	private void twin(String name, int length, Setup setup) throws Exception {
		int salt = name.hashCode() & 0xFF;
		on(() -> {
			server.tickRateManager().setFrozen(true);
			for (var e : new ArrayList<>(com.google.common.collect.Lists.newArrayList(level.getAllEntities()))) if (!(e instanceof ServerPlayer)) e.discard();
			return null;
		});
		ticks(3);
		on(() -> {
			alike(salt);
			return null;
		});
		setup.run();
		ticks(60);
		Thread.sleep(400);
		settle();
		ticks(60);
		on(() -> {
			canon();
			alike(salt + 300);
			int k = 0;
			for (var e : level.getAllEntities()) e.getRandom().setSeed(salt * 100003L + k++);
			for (StringBuilder o : twinOut) o.setLength(0);
			twinAt = 0;
			twinName = name;
			twinLeft = length;
			trace();
			server.tickRateManager().setFrozen(false);
			return null;
		});
		while (twinLeft > 0) Thread.sleep(5);
		ticks(2);
		say("W %s | %s | bodies | %s", WHO, name, twinOut[0]);
		say("W %s | %s | blocks | %s", WHO, name, twinOut[1]);
		say("W %s | %s | stores | %s", WHO, name, twinOut[2]);
	}

	/** A place of its own for every scene, 8x8 chunks loaded and ticking. */
	private int[] arena(int y, boolean floor) throws Exception {
		int cx = 20000 / 16 * 16 + 1024 * place++, cz = 0;
		cxNow = cx;
		cmd("forceload remove all", "kill @e[type=!minecraft:player]", String.format("forceload add %d %d %d %d", cx - 64, cz - 64, cx + 63, cz + 63));
		for (int i = 0; i < 6000; i++) {
			boolean all = on(() -> {
				for (int x = -4; x < 4; x++) for (int z = -4; z < 4; z++) if (level.getChunkSource().getChunkNow((cx >> 4) + x, (cz >> 4) + z) == null) return false;
				return true;
			});
			if (all) break;
			Thread.sleep(10);
		}
		int h = y > 0 ? y : on(() -> level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz));
		if (floor) for (int x = -64; x < 64; x += 32) for (int z = -64; z < 64; z += 32) cmd(String.format("fill %d %d %d %d %d %d minecraft:stone", cx + x, h - 1, cz + z, cx + x + 31, h - 1, cz + z + 31));
		cmd(String.format("tp @a %d %d %d", cx, h + 12, cz));
		ticks(20);
		if (TWIN) settle();
		return new int[] {cx, h, cz};
	}

	/** All kinds of ground for a twin run: steps, fences, water, webs and whatever else a body can meet. */
	private void course(int cx, int y, int cz, int n, int seed) {
		String[] kinds = {"stone", "stone", "oak_slab", "oak_slab[type=top]", "oak_stairs[facing=north]", "oak_stairs[facing=east,half=top]", "oak_stairs[facing=south]", "oak_fence", "cobblestone_wall", "snow[layers=3]", "snow[layers=7]", "water", "cobweb",
				"sweet_berry_bush[age=2]", "cactus", "soul_sand", "honey_block", "slime_block", "ladder[facing=west]", "oak_trapdoor[open=true,facing=south]", "oak_trapdoor", "scaffolding", "powder_snow", "white_carpet", "farmland", "magma_block", "anvil", "chest",
				"hopper", "cauldron", "water_cauldron[level=2]", "glass_pane", "iron_bars", "end_rod", "bamboo", "pointed_dripstone", "big_dripleaf", "lily_pad", "campfire", "oak_leaves", "ice", "blue_ice", "shulker_box", "oak_door[half=lower]", "oak_fence_gate", "oak_pressure_plate", "tripwire", "bell", "lantern", "candle", "sea_pickle", "turtle_egg", "dirt_path", "brewing_stand", "oak_button[face=floor]", "azalea", "moss_carpet", "lava"};
		Random q = new Random(seed);
		on(() -> {
			for (int i = 0; i < n; i++) {
				int x = cx + q.nextInt(80) - 40, z = cz + q.nextInt(80) - 40, h = q.nextInt(6) == 0 ? 1 : 0;
				String k = kinds[q.nextInt(kinds.length)];
				if (k.equals("lava") && q.nextInt(4) != 0) k = "stone";
				server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "setblock " + x + " " + (y + h) + " " + z + " " + k + " replace");
			}
			return null;
		});
	}

	private void scene(String name, int warm, int measure, Setup setup) throws Exception {
		if (!ONLY.isEmpty() && !Arrays.asList(ONLY.split(",")).contains(name)) return;
		if (TWIN) {
			place = name.hashCode() & 63;
			if (!name.equals("idle")) twin(name, Integer.getInteger("logic.length", 300), setup);
			return;
		}
		setup.run();
		ticks(warm);
		begin();
		ticks(measure);
		measuring = false;
		int count = on(() -> {
			int k = 0;
			for (var e : level.getAllEntities()) k++;
			return k;
		});
		say("%s | %s | cpu %.3f ms/tick | wall %.3f | worst %.1f | alloc %.0f KB/tick | %d entities", WHO, name, cpu / 1e6 / n, wall / 1e6 / n, worst, alloc / 1024.0 / n, count);
		if (PROFILE) profile(name, () -> ticks(measure * Integer.getInteger("logic.longer", 6)));
	}

	private void profile(String name, Setup work) throws Exception {
		Path f = Paths.get(name + ".jfr");
		try (Recording r = new Recording(Configuration.getConfiguration("profile"))) {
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

	private void summon(String type, double x, double y, double z, String nbt) {
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), String.format(Locale.ROOT, "summon %s %.2f %.2f %.2f %s", type, x, y, z, nbt));
	}

	private void run() throws Exception {
		try {
			say("%s | signs %s", WHO, Class.forName("dev.nitrogenium.logic.Road").getMethod("signs").invoke(null));
		} catch (Throwable t) {
			say("%s | no signs: %s", WHO, t);
		}
		say("%s | started after %.1f s", WHO, ManagementFactory.getRuntimeMXBean().getUptime() / 1000.0);
		if (Boolean.getBoolean("logic.static")) try {
			blocks();
		} catch (Throwable t) {
			t.printStackTrace(System.out);
			say("%s | static FAILED %s", WHO, t);
		}
		for (int i = 0; i < 4; i++) {
			System.gc();
			Thread.sleep(150);
		}
		say("%s | memory after start %d MB", WHO, ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed() >> 20);
		on(() -> {
			CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.nameUUIDFromBytes("bench".getBytes()), "bench"), false);
			player = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
			Connection c = new Connection(PacketFlow.SERVERBOUND);
			EmbeddedChannel ch = new EmbeddedChannel(c);
			ch.pipeline().addFirst(new ChannelOutboundHandlerAdapter() {
				@Override
				public void write(ChannelHandlerContext x, Object msg, ChannelPromise p) {
					io.netty.util.ReferenceCountUtil.release(msg);
					p.setSuccess();
				}
			});
			server.getPlayerList().placeNewPlayer(c, player, cookie);
			player.setGameMode(GameType.CREATIVE);
			player.getAbilities().flying = true;
			player.onUpdateAbilities();
			return null;
		});
		cmd("gamerule doMobSpawning false", "gamerule spawn_mobs false", "gamerule doDaylightCycle false", "gamerule advance_time false", "gamerule doWeatherCycle false", "gamerule advance_weather false", "gamerule doPatrolSpawning false",
				"gamerule spawn_patrols false", "gamerule doTraderSpawning false", "gamerule spawn_wandering_traders false", "gamerule commandModificationBlockLimit 100000", "gamerule max_block_modifications 100000", "time set 18000", "weather clear",
				"gamerule keepInventory true", "gamerule doMobLoot false", "gamerule mob_drops false");
		on(() -> {
			server.tickRateManager().setTickRate(10000f);
			return null;
		});
		Random r = new Random(5) {
			// the scenes of a twin run do not depend on which of them are played
			@Override
			protected int next(int bits) {
				return super.next(bits);
			}
		};

		scene("idle", 200, 600, () -> {
			arena(0, false);
			cmd("gamerule doMobSpawning true", "gamerule spawn_mobs true");
		});
		cmd("gamerule doMobSpawning false", "gamerule spawn_mobs false");

		scene("mobs", 300, 500, () -> {
			int[] a = arena(0, false);
			if (TWIN) course(a[0], a[1], a[2], 1500, 11);
			String[] types = {"zombie", "skeleton", "cow", "sheep", "pig", "chicken", "creeper", "spider"};
			on(() -> {
				for (int i = 0; i < 400; i++) {
					int x = a[0] + r.nextInt(80) - 40, z = a[2] + r.nextInt(80) - 40;
					summon(types[i % types.length], x + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 0.1, z + 0.5, "{PersistenceRequired:1b}");
				}
				return null;
			});
		});

		scene("villagers", 300, 500, () -> {
			int[] a = arena(150, true);
			on(() -> {
				String[] jobs = {"composter", "barrel", "smoker", "lectern", "fletching_table", "loom", "stonecutter", "blast_furnace", "brewing_stand", "cartography_table"};
				for (int i = 0; i < 100; i++) {
					int x = a[0] + (i % 10) * 5 - 25, z = a[2] + (i / 10) * 5 - 25;
					for (String c : new String[] {String.format("setblock %d 150 %d red_bed[facing=south,part=foot]", x, z), String.format("setblock %d 150 %d red_bed[facing=south,part=head]", x, z + 1), i % 2 == 0 ? String.format("setblock %d 150 %d %s", x + 2, z, jobs[i / 2 % jobs.length]) : String.format("setblock %d 150 %d oak_fence", x + 2, z)})
						server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c);
					summon("villager", x + 1.5, 150, z + 0.5, "{PersistenceRequired:1b}");
				}
				return null;
			});
			cmd("time set 3000");
		});
		cmd("time set 18000");

		scene("crammed", 200, 500, () -> {
			int[] a = arena(150, true);
			cmd("gamerule maxEntityCramming 0", "gamerule max_entity_cramming 0");
			cmd(String.format("fill %d 150 %d %d 152 %d glass outline", a[0] - 4, a[2] - 4, a[0] + 4, a[2] + 4), String.format("fill %d 150 %d %d 152 %d glass outline", a[0] + 10, a[2] - 2, a[0] + 13, a[2] + 1));
			on(() -> {
				for (int i = 0; i < 150; i++) summon("cow", a[0] - 2.5 + r.nextDouble() * 5, 150, a[2] - 2.5 + r.nextDouble() * 5, "{PersistenceRequired:1b}");
				for (int i = 0; i < 100; i++) summon("chicken", a[0] + 11.4 + r.nextDouble(), 150, a[2] - 0.6 + r.nextDouble(), "{PersistenceRequired:1b}");
				return null;
			});
		});

		scene("chase", 100, 400, () -> {
			int[] a = arena(150, true);
			if (TWIN) course(a[0], 150, a[2], 700, 13);
			on(() -> {
				for (int i = 0; i < 700; i++) {
					int x = a[0] + r.nextInt(60) - 30, z = a[2] + r.nextInt(60) - 30;
					server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), String.format("fill %d 150 %d %d 151 %d stone", x, z, x, z));
				}
				for (int i = 0; i < 6; i++) {
					int x = a[0] + (i % 3) * 16 - 16, z = a[2] + (i / 3) * 20 - 10;
					server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), String.format("fill %d 150 %d %d 154 %d stone", x, z, x, z));
					summon("villager", x + 0.5, 155, z + 0.5, "{PersistenceRequired:1b,NoAI:1b,Invulnerable:1b}");
				}
				for (int i = 0; i < 80; i++) summon("zombie", a[0] + r.nextInt(60) - 29.5, 152, a[2] + r.nextInt(60) - 29.5, "{PersistenceRequired:1b}");
				return null;
			});
		});

		scene("items", 100, 500, () -> {
			int[] a = arena(150, true);
			if (TWIN) course(a[0], 150, a[2], 900, 12);
			on(() -> {
				String[] it = {"stone", "dirt", "oak_log", "wheat", "iron_ingot", "gold_nugget", "bone", "string", "feather", "coal", "stick", "apple"};
				for (int i = 0; i < 1000; i++) summon("item", a[0] + r.nextDouble() * 40 - 20, 151, a[2] + r.nextDouble() * 40 - 20, String.format("{Age:-32768s,PickupDelay:32767s,Item:{id:\"minecraft:%s\",count:%d}}", it[r.nextInt(it.length)], 40 + r.nextInt(20)));
				return null;
			});
		});

		scene("hoppers", 100, 500, () -> {
			int[] a = arena(150, true);
			on(() -> {
				for (int x = 0; x < 30; x++) for (int z = 0; z < 30; z++) {
					String p = (a[0] + x - 15) + " 151 " + (a[2] + z - 15);
					String c = z % 6 == 5 ? "chest" : z % 6 == 0 ? "hopper[facing=south]{Items:[{Slot:0b,id:\"minecraft:stone\",count:64},{Slot:1b,id:\"minecraft:dirt\",count:64},{Slot:2b,id:\"minecraft:stone\",count:64}]}" : "hopper[facing=south]";
					server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "setblock " + p + " " + c);
				}
				return null;
			});
		});

		scene("machines", 100, 500, () -> {
			int[] a = arena(150, true);
			on(() -> {
				String[] all = {"furnace", "campfire", "campfire[lit=false]", "brewing_stand", "shulker_box", "chest", "blast_furnace", "smoker", "barrel", "bee_nest", "sculk_sensor", "beacon", "conduit", "enchanting_table", "bell", "jukebox"};
				for (int i = 0; i < 1600; i++) {
					server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), String.format("setblock %d %d %d %s", a[0] + i % 20 * 2 - 20, 151 + i / 400 * 3, a[2] + i / 20 % 20 * 2 - 20, all[i % all.length]));
				}
				return null;
			});
		});

		scene("redstone", 60, 400, () -> {
			int[] a = arena(150, true);
			on(() -> {
				for (int k = 0; k < 12; k++) {
					int x = a[0] + (k % 4) * 18 - 36, z = a[2] + (k / 4) * 18 - 27;
					for (String c : new String[] {String.format("fill %d 150 %d %d 150 %d redstone_wire", x + 1, z, x + 14, z + 14), String.format("setblock %d 150 %d observer[facing=west]", x, z + 7), String.format("setblock %d 150 %d observer[facing=east]", x - 1, z + 7)})
						server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c);
				}
				return null;
			});
		});

		scene("fluids", 0, 400, () -> {
			int[] a = arena(150, true);
			on(() -> {
				for (int k = 0; k < 40; k++) {
					int x = a[0] + (k % 8) * 12 - 48, z = a[2] + (k / 8) * 20 - 48;
					server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), String.format("setblock %d 158 %d %s", x, z, k % 4 == 3 ? "lava" : "water"));
				}
				return null;
			});
		});

		scene("tnt", 0, 120, () -> {
			int[] a = arena(100, false);
			cmd(String.format("fill %d 90 %d %d 110 %d stone", a[0] - 24, a[2] - 24, a[0] + 24, a[2] + 24));
			on(() -> {
				for (int k = 0; k < 160; k++) summon("tnt", a[0] + r.nextInt(40) - 20 + 0.5, 111 + k % 3, a[2] + r.nextInt(40) - 20 + 0.5, "{fuse:" + (20 + k / 4) + "s}");
				for (int k = 0; k < 60; k++) summon("cow", a[0] + r.nextInt(40) - 20 + 0.5, 111, a[2] + r.nextInt(40) - 20 + 0.5, "{PersistenceRequired:1b,Invulnerable:1b}");
				return null;
			});
		});

		if (ONLY.isEmpty() || ONLY.contains("light")) {
			int[] a = arena(0, false);
			Map<String, Long> t0 = threads();
			long w0 = System.nanoTime();
			Setup work = () -> {
				for (int k = 0; k < 150; k++) {
					int q = k;
					on(() -> {
						Random p = new Random(q / 2);
						for (int i = 0; i < 40; i++) {
							int x = a[0] + p.nextInt(110) - 55, z = a[2] + p.nextInt(110) - 55, y = 10 + p.nextInt(90);
							level.setBlock(new BlockPos(x, y, z), (q & 1) == 0 ? net.minecraft.world.level.block.Blocks.GLOWSTONE.defaultBlockState() : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
						}
						return null;
					});
					ticks(1);
				}
				Thread.sleep(200);
			};
			work.run();
			say("%s | light | %s | wall %.2f s", WHO, diff(t0, threads()), (System.nanoTime() - w0) / 1e9 - 0.2);
			if (PROFILE) profile("light", work);
		}

		if (ONLY.isEmpty() || ONLY.contains("gen")) {
			cmd("forceload remove all", "kill @e[type=!minecraft:player]", "tp @a 0 200 90000");
			ticks(100);
			for (int round = 0; round < 3; round++) {
				int x0 = 102400 + 2048 * round, z0 = 51200, round2 = round;
				Map<String, Long> t0 = threads();
				long w0 = System.nanoTime();
				Setup work = () -> {
					int s = PROFILE && round2 == 2 ? 1024 : 0;
					cmd(String.format("forceload add %d %d %d %d", x0 + s, z0, x0 + s + 255, z0 + 255));
					for (int i = 0; i < 60000; i++) {
						int done = on(() -> {
							int k = 0;
							for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) if (level.getChunkSource().getChunkNow((x0 + s >> 4) + x, (z0 >> 4) + z) != null) k++;
							return k;
						});
						if (done == 256) break;
						Thread.sleep(5);
					}
				};
				if (PROFILE && round == 2) {
					profile("gen", work);
					continue;
				}
				work.run();
				say("%s | gen %d | 256 chunks: wall %.2f s | %s", WHO, round, (System.nanoTime() - w0) / 1e9, diff(t0, threads()));
				cmd("forceload remove all");
				ticks(40);
			}
			long t = System.nanoTime();
			on(() -> server.saveEverything(true, true, true));
			say("%s | save all | %.2f s", WHO, (System.nanoTime() - t) / 1e9);
			for (int round = 0; round < 3; round++) {
				cmd("forceload remove all");
				for (int i = 0; i < 4000; i++) {
					if (on(() -> level.getChunkSource().getChunkNow((102400 + 128) >> 4, (51200 + 128) >> 4) == null && level.getChunkSource().getChunkNow((104448 + 128) >> 4, (51200 + 128) >> 4) == null)) break;
					Thread.sleep(5);
				}
				ticks(200);
				Map<String, Long> t0 = threads();
				long w0 = System.nanoTime();
				Setup work = () -> {
					for (int q = 0; q < 2; q++) {
						int x0 = 102400 + 2048 * q;
						cmd(String.format("forceload add %d %d %d %d", x0, 51200, x0 + 255, 51200 + 255));
					}
					for (int i = 0; i < 20000; i++) {
						int done = on(() -> {
							int k = 0;
							for (int q = 0; q < 2; q++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) if (level.getChunkSource().getChunkNow((102400 + 2048 * q >> 4) + x, (51200 >> 4) + z) != null) k++;
							return k;
						});
						if (done == 512) break;
						Thread.sleep(3);
					}
				};
				if (PROFILE && round == 2) {
					profile("load", work);
					continue;
				}
				work.run();
				say("%s | load %d | 512 chunks: wall %.2f s | %s", WHO, round, (System.nanoTime() - w0) / 1e9, diff(t0, threads()));
			}
		}
		// a scene of its own for saving: the same 512 chunks again and again
		if (ONLY.isEmpty() || ONLY.contains("save") || ONLY.contains("gen")) {
			cmd("forceload remove all");
			for (int q = 0; q < 2; q++) cmd(String.format("forceload add %d %d %d %d", 102400 + 2048 * q, 51200, 102400 + 2048 * q + 255, 51200 + 255));
			for (int i = 0; i < 40000; i++) {
				int done = on(() -> {
					int k = 0;
					for (int q = 0; q < 2; q++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) if (level.getChunkSource().getChunkNow((102400 + 2048 * q >> 4) + x, (51200 >> 4) + z) != null) k++;
					return k;
				});
				if (done == 512) break;
				Thread.sleep(3);
			}
			on(() -> server.saveEverything(true, true, true));
			for (int round = 0; round < 5; round++) {
				Setup work = () -> {
					on(() -> {
						for (int q = 0; q < 2; q++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
							var c = level.getChunkSource().getChunkNow((102400 + 2048 * q >> 4) + x, (51200 >> 4) + z);
							if (c != null) dirty(c);
						}
						return server.saveEverything(true, true, true);
					});
				};
				if (PROFILE && round == 4) {
					profile("save", () -> {
						for (int i = 0; i < 6; i++) work.run();
					});
					continue;
				}
				Map<String, Long> t0 = threads();
				long w0 = System.nanoTime();
				work.run();
				say("%s | save %d | 512 chunks: wall %.2f s | %s", WHO, round, (System.nanoTime() - w0) / 1e9, diff(t0, threads()));
			}
		}
		// what is read back has to be what was written, holes in the palettes included
		if (ONLY.isEmpty() || ONLY.contains("save") || ONLY.contains("gen")) {
			cmd("tick freeze");
			ticks(20);
			if (Boolean.getBoolean("logic.sizes")) {
				byte[][] raw = new byte[512][];
				for (int i = 0; i < 512; i++) {
					var at = new net.minecraft.world.level.ChunkPos((102400 + 2048 * (i >> 8) >> 4) + (i >> 4 & 15), (51200 >> 4) + (i & 15));
					var tag = level.getChunkSource().chunkMap.read(at).join();
					var out = new java.io.ByteArrayOutputStream();
					if (tag.isPresent()) net.minecraft.nbt.NbtIo.write(tag.get(), new java.io.DataOutputStream(out));
					raw[i] = out.toByteArray();
				}
				long plain = 0;
				for (byte[] b : raw) plain += b.length;
				byte[] to = new byte[4 << 20];
				for (int warm = 0; warm < 2; warm++) for (int l = 1; l <= 9; l++) {
					var d = new java.util.zip.Deflater(l);
					long sum = 0, sectors = 0, t0 = System.nanoTime();
					for (byte[] b : raw) {
						d.reset();
						d.setInput(b);
						d.finish();
						int n = 0;
						while (!d.finished()) n += d.deflate(to);
						sum += n;
						sectors += (n + 5 + 4095) / 4096;
					}
					d.end();
					if (warm == 1) say("%s | level %d: %d -> %d bytes each, %.1f sectors, %.3f s for 512", WHO, l, plain / 512, sum / 512, sectors / 512.0, (System.nanoTime() - t0) / 1e9);
				}
			}
			on(() -> {
				Random p = new Random(7);
				var AIR = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
				for (int q = 0; q < 2; q++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
					var c = level.getChunkSource().getChunkNow((102400 + 2048 * q >> 4) + x, (51200 >> 4) + z);
					int k = p.nextInt(4);
					for (var s : c.getSections()) {
						if (s.hasOnlyAir()) continue;
						// one kind of block gone, or many new ones
						if (k == 0) {
							var gone = s.getBlockState(p.nextInt(16), p.nextInt(16), p.nextInt(16));
							for (int i = 0; i < 4096; i++) if (s.getBlockState(i & 15, i >> 8, i >> 4 & 15) == gone) s.setBlockState(i & 15, i >> 8, i >> 4 & 15, AIR, false);
						} else if (k == 1) {
							for (int i = 0, n = 1 << p.nextInt(12); i < n; i++) s.setBlockState(p.nextInt(16), p.nextInt(16), p.nextInt(16), net.minecraft.world.level.block.Block.stateById(1 + p.nextInt(400)), false);
						}
					}
					dirty(c);
				}
				return null;
			});
			long before = print();
			List<Object[]> was = printed;
			on(() -> server.saveEverything(true, true, true));
			cmd("forceload remove all");
			for (int i = 0; i < 6000; i++) {
				if (on(() -> level.getChunkSource().getChunkNow((102400 + 128) >> 4, (51200 + 128) >> 4) == null && level.getChunkSource().getChunkNow((104448 + 128) >> 4, (51200 + 128) >> 4) == null && level.getChunkSource().getLoadedChunksCount() < 1200)) break;
				Thread.sleep(5);
			}
			ticks(100);
			say("%s | still there after the unloading: %d of 512", WHO, on(() -> {
				int k = 0;
				for (int q = 0; q < 2; q++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) if (level.getChunkSource().getChunkNow((102400 + 2048 * q >> 4) + x, (51200 >> 4) + z) != null) k++;
				return k;
			}));
			for (int q = 0; q < 2; q++) cmd(String.format("forceload add %d %d %d %d", 102400 + 2048 * q, 51200, 102400 + 2048 * q + 255, 51200 + 255));
			for (int i = 0; i < 40000; i++) {
				if (on(() -> {
					for (int q = 0; q < 2; q++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) if (level.getChunkSource().getChunkNow((102400 + 2048 * q >> 4) + x, (51200 >> 4) + z) == null) return false;
					return true;
				})) break;
				Thread.sleep(3);
			}
			long after = print();
			say("%s | read back %s: %x %x", WHO, before == after ? "same" : "DIFFERENT", before, after);
			if (before != after) parted(was, printed);
			cmd("tick unfreeze");
			long size = 0, chunks = 0;
			try (var files = Files.walk(Paths.get("."))) {
				for (Path f : files.filter(q -> q.toString().endsWith(".mca") && q.toString().contains("region")).toList()) {
					try (var ch = java.nio.channels.FileChannel.open(f)) {
						var head = java.nio.ByteBuffer.allocate(4096);
						ch.read(head, 0);
						var len = java.nio.ByteBuffer.allocate(4);
						for (int i = 0; i < 1024; i++) {
							int at = head.getInt(i * 4) >>> 8;
							if (at == 0) continue;
							len.clear();
							ch.read(len, at * 4096L);
							size += len.getInt(0);
							chunks++;
						}
					}
				}
			}
			say("%s | on disk %d chunks, %d bytes each", WHO, chunks, size / Math.max(1, chunks));
		}
		for (int i = 0; i < 4; i++) {
			System.gc();
			Thread.sleep(150);
		}
		say("%s | memory at the end %d MB", WHO, ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed() >> 20);
		say("%s | done", WHO);
	}

	/** Blocks and biomes of the 512 chunks as one number; the parts are kept to say where two prints differ. */
	private long print() {
		return on(() -> {
			long h = 3;
			printed = new ArrayList<>();
			for (int q = 0; q < 2; q++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
				var c = level.getChunkSource().getChunkNow((102400 + 2048 * q >> 4) + x, (51200 >> 4) + z);
				int n = 0;
				for (var s : c.getSections()) {
					int[] all = new int[4097];
					for (int i = 0; i < 4096; i++) h = mix(h, all[i] = net.minecraft.world.level.block.Block.getId(s.getBlockState(i & 15, i >> 8, i >> 4 & 15)));
					for (int i = 0; i < 64; i++) {
						int id = s.getBiome((i & 3) * 4, (i >> 4) * 4, (i >> 2 & 3) * 4).unwrapKey().get().hashCode();
						h = mix(h, id);
						all[4096] = all[4096] * 31 + id;
					}
					printed.add(new Object[]{"chunk " + q + " " + x + " " + z + " section " + n++, all});
				}
				// one whose block the edits took away is not read back
				var names = new TreeMap<String, String>();
				c.getBlockEntities().forEach((at, e) -> {
					if (e.getType().isValid(c.getBlockState(at))) names.put(at.toShortString(), e.getClass().getSimpleName());
				});
				h = mix(h, names.hashCode());
				printed.add(new Object[]{"chunk " + q + " " + x + " " + z, names});
			}
			return h;
		});
	}

	private List<Object[]> printed;

	private void parted(List<Object[]> a, List<Object[]> b) {
		int said = 0;
		for (int i = 0; i < a.size() && said < 12; i++) {
			Object x = a.get(i)[1], y = b.get(i)[1];
			if (x instanceof int[] p) {
				int[] q = (int[]) y;
				int n = 0;
				String first = "";
				for (int k = 0; k < p.length; k++) if (p[k] != q[k]) if (n++ < 3) first += (k == 4096 ? " biomes" : " " + (k & 15) + "," + (k >> 8) + "," + (k >> 4 & 15) + " " + net.minecraft.world.level.block.Block.stateById(p[k]) + " -> " + net.minecraft.world.level.block.Block.stateById(q[k]));
				if (n > 0) {
					said++;
					say("%s | parted %s: %d blocks,%s", WHO, a.get(i)[0], n, first);
				}
			} else if (!x.equals(y)) {
				said++;
				say("%s | parted %s: entities %s -> %s", WHO, a.get(i)[0], x, y);
			}
		}
	}

	private static void dirty(net.minecraft.world.level.chunk.LevelChunk c) {
		c.markUnsaved();
	}

	private static String diff(Map<String, Long> a, Map<String, Long> b) {
		StringBuilder o = new StringBuilder();
		b.forEach((k, v) -> {
			double d = (v - a.getOrDefault(k, 0L)) / 1e9;
			if (d > 0.03) o.append(String.format(Locale.ROOT, "%s %.2f s, ", k, d));
		});
		return "cpu: " + o;
	}

	/** Asks another source and writes down who wanted to know. */
	private static final class Told implements net.minecraft.util.RandomSource {
		final net.minecraft.util.RandomSource of;
		final Map<String, Integer> who = new java.util.TreeMap<>();

		Told(net.minecraft.util.RandomSource of) {
			this.of = of;
		}

		private void ask(String what) {
			String k = StackWalker.getInstance().walk(q -> q.skip(2).filter(f -> !f.getClassName().endsWith("RandomSource")).limit(4).map(f -> f.getClassName().replaceAll("^.*\\.", "") + "." + f.getMethodName() + ":" + f.getLineNumber()).collect(java.util.stream.Collectors.joining(" < ")));
			who.merge(what + " " + k, 1, Integer::sum);
		}

		public net.minecraft.util.RandomSource fork() { ask("fork"); return of.fork(); }
		public net.minecraft.world.level.levelgen.PositionalRandomFactory forkPositional() { ask("forkPositional"); return of.forkPositional(); }
		public void setSeed(long l) { of.setSeed(l); }
		public int nextInt() { ask("int"); return of.nextInt(); }
		public int nextInt(int n) { ask("int" + n); return of.nextInt(n); }
		public long nextLong() { ask("long"); return of.nextLong(); }
		public boolean nextBoolean() { ask("bool"); return of.nextBoolean(); }
		public float nextFloat() { ask("float"); return of.nextFloat(); }
		public double nextDouble() { ask("double"); return of.nextDouble(); }
		public double nextGaussian() { ask("gauss"); return of.nextGaussian(); }
	}

	private Told told;
	private final Map<Integer, Told> heard = new java.util.HashMap<>();

	/** -Dlogic.hear=22,23,24: what every body asks its own source for in these ticks, and who asks. */
	private void hear(int t) {
		String when = System.getProperty("logic.hear", "");
		if (when.isEmpty()) return;
		boolean now = Arrays.asList(when.split(",")).contains(Integer.toString(t));
		try {
			java.lang.reflect.Field f = net.minecraft.world.entity.Entity.class.getDeclaredField("random");
			f.setAccessible(true);
			for (net.minecraft.world.entity.Entity e : level.getAllEntities()) {
				if (e instanceof ServerPlayer) continue;
				Told h = heard.get(e.getId());
				if (h == null || e.getRandom() != h) {
					heard.put(e.getId(), h = new Told(e.getRandom()));
					f.set(e, h);
					continue;
				}
				if (now) say("H %s:%d | %d %s | %s | %x", twinName, t, e.getId(), net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath(), h.who, state(h));
				h.who.clear();
			}
		} catch (ReflectiveOperationException x) {
			throw new RuntimeException(x);
		}
	}

	/** -Dlogic.trace=scene:ticks */
	private void trace() {
		String t = System.getProperty("logic.trace", "");
		if (!t.startsWith(twinName + ":")) return;
		int n = Integer.parseInt(t.substring(t.indexOf(':') + 1));
		if (told == null) {
			try {
				java.lang.reflect.Field f = net.minecraft.world.level.Level.class.getDeclaredField("random");
				f.setAccessible(true);
				told = new Told(level.getRandom());
				f.set(level, told);
			} catch (ReflectiveOperationException e) {
				throw new RuntimeException(e);
			}
			return;
		}
		if (twinAt <= n) for (var e : told.who.entrySet()) say("T %s %s:%d | %d %s", WHO, twinName, twinAt, e.getValue(), e.getKey());
		told.who.clear();
	}
}
