package dev.nitrogenium.gametest;

import dev.nitrogenium.config.NitrogeniumConfig;
import java.lang.management.ManagementFactory;
import java.nio.file.*;
import java.util.*;
import jdk.jfr.Configuration;
import jdk.jfr.Recording;
import jdk.jfr.consumer.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;

/** What a frame costs the thread that draws, scene by scene; one run per set of mods. */
public class LightPort implements FabricClientGameTest {
	private static final String WHO = System.getProperty("frame.who", "ours");
	private static final Set<String> ONLY = new HashSet<>(Arrays.asList(System.getProperty("frame.only", "").split(",")));
	private static final boolean PROFILE = Boolean.getBoolean("frame.profile");
	private static final com.sun.management.ThreadMXBean BEAN = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
	private ClientGameTestContext context;
	private TestServerContext server;
	private long render;
	private static volatile long frames, ticks, ticking, tickBytes;
	private static long tick0, tickB0;

	private interface Setup {
		void run() throws Exception;
	}

	private static void say(String s, Object... a) {
		System.out.println("[Light] " + String.format(Locale.ROOT, s, a));
	}

	private static String memory() throws Exception {
		try (var lines = Files.lines(Paths.get("/proc/self/status"))) {
			return lines.filter(l -> l.startsWith("VmRSS")).findFirst().orElse("").replaceAll("\\s+", " ");
		}
	}

	private void cmd(String... all) {
		for (String x : all) server.runCommand(x);
	}

	/** Turns the camera a little at every tick while it measures. */
	private void look(int ticks, float yaw, float pitch, float swing, float step) {
		for (int i = 0; i < ticks; i++) {
			int k = i;
			context.runOnClient(c -> {
				if (c.player == null) return;
				c.player.setYRot(step != 0 ? yaw + k * step : yaw + swing * (float) Math.sin(k * 0.1));
				c.player.setXRot(pitch + swing * 0.3f * (float) Math.sin(k * 0.07));
			});
			context.waitTick();
		}
	}

	private void scene(String name, float yaw, float pitch, float swing, float step, Setup setup) throws Exception {
		if (!ONLY.contains("") && !ONLY.contains(name)) return;
		setup.run();
		look(100, yaw, pitch, swing, step);
		if (Boolean.getBoolean("frame.shots")) {
			context.takeScreenshot(WHO + "-" + name);
			say("shot %s: %s", name, context.computeOnClient(k -> k.player.position() + " bodies " + k.level.getEntityCount() + " " + k.levelRenderer.getEntityStatistics() + " " + k.levelRenderer.getSectionStatistics()));
			return;
		}
		if (Boolean.getBoolean("frame.trace")) {
			// two rare questions to the driver show in the trace where a scene starts and ends
			context.runOnClient(k -> {
				k.options.framerateLimit().set(30);
				for (int i = 0; i < 3; i++) org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_VENDOR);
			});
			long f0 = frames;
			look(60, yaw, pitch, swing, step);
			context.runOnClient(k -> {
				for (int i = 0; i < 3; i++) org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_RENDERER);
			});
			say("traced %s | %s | %d frames", WHO, name, frames - f0);
			return;
		}
		if (PROFILE) {
			profile(name, () -> look(300, yaw, pitch, swing, step));
			return;
		}
		StringBuilder o = new StringBuilder();
		double best = 1e9, sum = 0, tick = 1e9;
		for (int round = 0; round < 3; round++) {
			long f0 = frames, c0 = BEAN.getThreadCpuTime(render), a0 = BEAN.getThreadAllocatedBytes(render), t0 = System.nanoTime(), k0 = ticks, u0 = ticking, b0 = tickBytes;
			look(80, yaw, pitch, swing, step);
			long n = Math.max(1, frames - f0), k = Math.max(1, ticks - k0), u = ticking - u0;
			double cpu = (BEAN.getThreadCpuTime(render) - c0 - u) / 1e6 / n, wall = (System.nanoTime() - t0) / 1e6 / n;
			long bytes = (BEAN.getThreadAllocatedBytes(render) - a0 - (tickBytes - b0)) / n;
			best = Math.min(best, cpu);
			sum += cpu;
			tick = Math.min(tick, u / 1e6 / k);
			o.append(String.format(Locale.ROOT, " %.3f/%.3f %dK", cpu, wall, bytes >> 10));
		}
		say("R %s | %s | best %.3f mean %.3f ms cpu per frame | tick %.3f ms | cpu/wall kb:%s | %s", WHO, name, best, sum / 3, tick, o, memory());
	}

	@Override
	public void runTest(ClientGameTestContext c) {
		context = c;
		var os = (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
		say("S %s | start | %.1f s wall, %.1f s cpu until the title", WHO, (System.currentTimeMillis() - ManagementFactory.getRuntimeMXBean().getStartTime()) / 1e3, os.getProcessCpuTime() / 1e9);
		if (Boolean.getBoolean("frame.heap")) heap("title");
		if (Boolean.getBoolean("frame.check")) c.runOnClient(k -> {
			try {
				check(k);
				faces(k);
			} catch (Throwable e) {
				e.printStackTrace(System.out);
				say("FAILED %s", e);
			}
		});
		if (Boolean.getBoolean("frame.start")) try {
			begun();
		} catch (Exception e) {
			say("FAILED %s", e);
		}
		c.runOnClient(client -> {
			render = Thread.currentThread().threadId();
			client.options.renderDistance().set(Integer.getInteger("fly.view", 12));
			client.options.simulationDistance().set(5);
			client.options.enableVsync().set(false);
			client.options.framerateLimit().set(260);
			client.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
			client.options.pauseOnLostFocus = false;
			client.options.entityDistanceScaling().set(5.0);
			client.getWindow().setWindowed(854, 480);
			NitrogeniumConfig n = NitrogeniumConfig.get();
			n.governorEnabled = false;
			n.dynamicResolution = false;
			// the same work for all
			n.maxParticles = 16384;
			n.particleDistance = 128;
			n.thinParticles = false;
			for (String m : new String[]{"sodium", "lithium", "immediatelyfast", "entityculling", "moreculling", "badoptimizations", "ferritecore", "modernfix"})
				net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(m).ifPresent(k -> say("with %s %s", m, k.getMetadata().getVersion().getFriendlyString()));
		});
		net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(net.minecraft.resources.Identifier.fromNamespaceAndPath("lab", "count"), (g, t) -> {
		});
		net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents.END_MAIN.register(x -> {
			frames++;
			if (flying && seen < when.length) {
				when[seen] = System.nanoTime();
				used[seen++] = BEAN.getCurrentThreadCpuTime();
			}
			if (SPIN > 0) { // the driver of a phone wants its share of the thread
				long until = BEAN.getCurrentThreadCpuTime() + SPIN;
				while (BEAN.getCurrentThreadCpuTime() < until) Thread.onSpinWait();
			}
		});
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.START_CLIENT_TICK.register(x -> {
			tick0 = BEAN.getCurrentThreadCpuTime();
			tickB0 = BEAN.getThreadAllocatedBytes(render);
		});
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(x -> {
			ticking += BEAN.getCurrentThreadCpuTime() - tick0;
			tickBytes += BEAN.getThreadAllocatedBytes(render) - tickB0;
			ticks++;
		});
		try (TestSingleplayerContext world = c.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setSeed("nitro-light-7");
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			s.setGenerateStructures(true);
		}).create()) {
			server = world.getServer();
			cmd("time set 3000", "weather clear", "gamemode creative @a", "gamerule doMobSpawning false", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule sendCommandFeedback false", "gamerule spawn_mobs false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule send_command_feedback false", "kill @e[type=!player]");
			c.waitTicks(400);
			if (Boolean.getBoolean("frame.heap")) {
				int same = 0, last = -1;
				for (int i = 0; i < 200 && same < 5; i++) {
					c.waitTicks(20);
					int n = c.computeOnClient(k -> k.getSingleplayerServer().overworld().getChunkSource().getLoadedChunksCount() * 10000 + k.level.getChunkSource().getLoadedChunksCount());
					same = n == last ? same + 1 : 0;
					last = n;
				}
				say("S %s | chunks at the server and the client: %d", WHO, last);
				heap("world");
			}
			if (Boolean.getBoolean("frame.mesh")) meshing();
			else if (ONLY.contains("fly")) fly();
			else scenes();
			say("end");
		} catch (Exception e) {
			e.printStackTrace(System.out);
			say("FAILED %s", e);
			throw new RuntimeException(e);
		}
	}

	private static Map<Long, Long> threads() {
		var o = new java.util.HashMap<Long, Long>();
		for (long id : BEAN.getAllThreadIds()) o.put(id, BEAN.getThreadCpuTime(id));
		return o;
	}

	/** What threads of one name have used since; those that began meanwhile count from nothing. */
	private static Map<String, Long> since(Map<Long, Long> before) {
		var o = new java.util.TreeMap<String, Long>();
		threads().forEach((id, t) -> {
			var i = BEAN.getThreadInfo(id);
			if (i != null && t > 0) o.merge(i.getThreadName().replaceAll("[-# ]*[0-9]+.*$", ""), t - before.getOrDefault(id, 0L), Long::sum);
		});
		return o;
	}

	/** Every section around is built anew while the eye turns twice: what the threads that build them use. */
	private void meshing() throws Exception {
		context.runOnClient(k -> {
			NitrogeniumConfig.get().farDistance = 0;
			k.options.framerateLimit().set(60);
		});
		cmd("tick freeze", "execute as @a at @s run tp @s ~ ~20 ~");
		hover();
		int same = 0, last = -1;
		for (int i = 0; i < 200 && same < 5; i++) {
			context.waitTicks(20);
			int n = context.computeOnClient(k -> k.level.getChunkSource().getLoadedChunksCount());
			same = n == last ? same + 1 : 0;
			last = n;
		}
		say("M %s | %d chunks on the client", WHO, last);
		for (int round = 0; round < 6; round++) {
			look(40, 0, 20, 0, 0);
			var before = threads();
			long t0 = System.nanoTime();
			context.runOnClient(k -> k.levelRenderer.allChanged());
			long done = 0;
			int quiet = 0;
			for (int i = 0; i < 48; i++) {
				look(5, i * 15, 20, 0, 3);
				boolean ready = context.computeOnClient(k -> k.levelRenderer.hasRenderedAllSections());
				quiet = ready ? quiet + 1 : 0;
				if (!ready) done = System.nanoTime() - t0;
			}
			var o = new StringBuilder();
			since(before).forEach((n, t) -> {
				double d = t / 1e6;
				if (d > 20) o.append(String.format(Locale.ROOT, "%s %.0f ms, ", n, d));
			});
			say("M %s | round %d | last work seen after %.1f s | %s| %s", WHO, round, done / 1e9, o, context.computeOnClient(k -> k.levelRenderer.getSectionStatistics()));
		}
	}

	private static long mix(long h, long v) {
		h = (h ^ v) * 0x9E3779B97F4A7C15L;
		return h ^ h >>> 29;
	}

	private static long shape(net.minecraft.world.phys.shapes.VoxelShape s) {
		long h = 7;
		for (var b : s.toAabbs()) for (double d : new double[]{b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ}) h = mix(h, Double.doubleToLongBits(d));
		return h;
	}

	/** Everything the start of the game works out, as numbers to compare: states, shapes, pictures, letters. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	private static org.joml.Vector3f spot(org.joml.Matrix4f m, org.joml.Vector3fc v) {
		return m.transformPosition(v.x(), v.y(), v.z(), new org.joml.Vector3f());
	}

	/** No side that can be seen may be left out. */
	private void faces(net.minecraft.client.Minecraft client) throws Exception {
		Class<?> writer = Class.forName("dev.nitrogenium.render.vertex.QuadWriter"), packed = Class.forName("dev.nitrogenium.render.vertex.PackedQuads");
		var facing = java.util.Arrays.stream(writer.getDeclaredMethods()).filter(m -> m.getName().equals("facing")).findFirst().orElseThrow();
		var pack = packed.getDeclaredMethod("pack");
		var solid = packed.getDeclaredField("solid");
		facing.setAccessible(true);
		pack.setAccessible(true);
		solid.setAccessible(true);
		var layers = net.minecraft.client.renderer.item.ItemStackRenderState.class.getDeclaredField("layers");
		layers.setAccessible(true);
		var quadsOf = net.minecraft.client.renderer.item.ItemStackRenderState.LayerRenderState.class.getDeclaredField("quads");
		quadsOf.setAccessible(true);
		var random = new java.util.Random(7);
		long seen = 0, left = 0, wrong = 0, models = 0, solids = 0, odd = 0;
		var across = packed.getDeclaredField("across");
		across.setAccessible(true);
		for (var item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
			var state = new net.minecraft.client.renderer.item.ItemStackRenderState();
			client.getItemModelResolver().updateForTopItem(state, new net.minecraft.world.item.ItemStack(item), net.minecraft.world.item.ItemDisplayContext.GROUND, null, null, 0);
			if (state.isEmpty()) continue;
			for (Object layer : (Object[]) layers.get(state)) {
				if (layer == null) continue;
				var quads = (java.util.List<net.minecraft.client.renderer.block.model.BakedQuad>) quadsOf.get(layer);
				if (quads.isEmpty()) continue;
				Object p = packed.getConstructor(java.util.List.class).newInstance(new java.util.ArrayList<>(quads));
				pack.invoke(p);
				models++;
				if (solid.getBoolean(p)) solids++;
				for (byte b : (byte[]) across.get(p)) if (b < 0) odd++;
				for (int t = 0; t < 40; t++) {
					var poses = new com.mojang.blaze3d.vertex.PoseStack();
					float far = 0.2F + random.nextFloat() * random.nextFloat() * 12F;
					poses.translate((random.nextFloat() - 0.5F) * far * 2, (random.nextFloat() - 0.5F) * far * 2, (random.nextFloat() - 0.5F) * far * 2);
					poses.mulPose(new org.joml.Quaternionf().rotationXYZ(random.nextFloat() * 7, random.nextFloat() * 7, random.nextFloat() * 7));
					float size = 0.25F + random.nextFloat();
					poses.scale(size, size, t % 4 == 0 ? size * 0.5F : size);
					var m = poses.last().pose();
					var eye = new org.joml.Vector3f(random.nextFloat() - 0.5F, random.nextFloat() - 0.5F, random.nextFloat() - 0.5F).normalize().mul(random.nextFloat() * 0.112F);
					int[] pick = new int[quads.size()];
					float det = m.m00() * (m.m11() * m.m22() - m.m12() * m.m21()) + m.m01() * (m.m12() * m.m20() - m.m10() * m.m22()) + m.m02() * (m.m10() * m.m21() - m.m11() * m.m20());
					int n = (int) facing.invoke(null, p, pick, det, m.m00(), m.m01(), m.m02(), m.m10(), m.m11(), m.m12(), m.m20(), m.m21(), m.m22(), m.m30(), m.m31(), m.m32());
					var in = new java.util.BitSet();
					for (int i = 0; i < n; i++) in.set(pick[i]);
					for (int q = 0; q < quads.size(); q++) {
						var a = spot(m, quads.get(q).position(0));
						var b = spot(m, quads.get(q).position(1)).sub(a);
						var c = spot(m, quads.get(q).position(2)).sub(a);
						var d = spot(m, quads.get(q).position(3)).sub(a);
						var way = new org.joml.Vector3f(b).cross(c).add(new org.joml.Vector3f(c).cross(d));
						boolean front = way.dot(new org.joml.Vector3f(eye).sub(a)) > 0F;
						if (front) seen++;
						if (!in.get(q)) {
							left++;
							if (front) wrong++;
						}
					}
				}
			}
		}
		say("faces: %d models, %d solid, %d odd sides; %d seen, %d left out, WRONG %d", models, solids, odd, seen, left, wrong);
	}

	private void check(net.minecraft.client.Minecraft client) throws Exception {
		long states = 1, values = 1, sides = 1, shapes = 1, light = 1, texts = 1;
		var level = net.minecraft.world.level.EmptyBlockGetter.INSTANCE;
		var zero = net.minecraft.core.BlockPos.ZERO;
		int n = 0;
		for (var state : net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY) {
			n++;
			for (net.minecraft.world.level.block.state.properties.Property p : state.getProperties()) {
				values = mix(values, p.getName().hashCode() * 31L + p.getName(state.getValue(p)).hashCode());
				values = mix(values, state.hasProperty(p) ? 1 : 0);
				for (Object v : p.getPossibleValues()) states = mix(states, net.minecraft.world.level.block.Block.getId((net.minecraft.world.level.block.state.BlockState) state.setValue(p, (Comparable) v)));
				states = mix(states, net.minecraft.world.level.block.Block.getId((net.minecraft.world.level.block.state.BlockState) state.cycle(p)));
			}
			values = mix(values, state.getValueOrElse(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_25, 77));
			states = mix(states, net.minecraft.world.level.block.Block.getId((net.minecraft.world.level.block.state.BlockState) state.trySetValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true)));
			texts = mix(texts, state.toString().hashCode());
			texts = mix(texts, state.getValues().toString().hashCode());
			for (var d : net.minecraft.core.Direction.values()) {
				for (var t : net.minecraft.world.level.block.SupportType.values()) sides = mix(sides, state.isFaceSturdy(level, zero, d, t) ? 1 : 0);
				shapes = mix(shapes, shape(state.getFaceOcclusionShape(d)));
			}
			shapes = mix(shapes, shape(state.getOcclusionShape()));
			shapes = mix(shapes, shape(state.getCollisionShape(level, zero)));
			light = mix(light, (state.isSolidRender() ? 1 : 0) + (state.blocksMotion() ? 2 : 0) + (state.isCollisionShapeFullBlock(level, zero) ? 4 : 0) + (state.propagatesSkylightDown() ? 8 : 0) + (state.hasLargeCollisionShape() ? 16 : 0) + state.getLightBlock() * 32L);
		}
		say("C %s | %d states: neighbours %x values %x sides %x shapes %x light %x texts %x", WHO, n, states, values, sides, shapes, light, texts);
		long mips = 1;
		int pictures = 0;
		var all = new TreeMap<>(client.getResourceManager().listResources("textures", q -> q.getPath().endsWith(".png") && (q.getPath().contains("/block/") || q.getPath().contains("/item/") || q.getPath().contains("/entity/chest"))));
		for (var e : all.entrySet()) for (var how : net.minecraft.client.renderer.texture.MipmapStrategy.values()) try (var in = e.getValue().open()) {
			var image = com.mojang.blaze3d.platform.NativeImage.read(in);
			if (image.getWidth() > 64 || image.getHeight() > 64 || (image.getWidth() & 15) != 0 || (image.getHeight() & 15) != 0) continue;
			String path = e.getKey().getPath().substring(9);
			var made = net.minecraft.client.renderer.texture.MipmapGenerator.generateMipLevels(net.minecraft.resources.Identifier.withDefaultNamespace(path.substring(0, path.length() - 4)), new com.mojang.blaze3d.platform.NativeImage[]{image}, 4, how, how.ordinal() * 0.05f);
			for (var m : made) {
				for (int c : m.getPixelsABGR()) mips = mix(mips, c);
				m.close();
			}
			pictures++;
		}
		say("C %s | %d pictures: %x", WHO, pictures, mips);
		long copies = 1;
		Random r = new Random(5);
		for (int i = 0; i < 400; i++) {
			var a = new com.mojang.blaze3d.platform.NativeImage(20 + r.nextInt(20), 20 + r.nextInt(20), false);
			var b = new com.mojang.blaze3d.platform.NativeImage(20 + r.nextInt(20), 20 + r.nextInt(20), true);
			for (int x = 0; x < a.getWidth(); x++) for (int y = 0; y < a.getHeight(); y++) a.setPixelABGR(x, y, r.nextInt());
			int w = 1 + r.nextInt(12), h = 1 + r.nextInt(12);
			a.copyRect(b, r.nextInt(8), r.nextInt(8), r.nextInt(8), r.nextInt(8), w, h, r.nextInt(4) == 0, r.nextBoolean());
			for (int c : b.getPixelsABGR()) copies = mix(copies, c);
			a.close();
			b.close();
		}
		say("C %s | copies %x", WHO, copies);
		var fm = field(client, net.minecraft.client.gui.font.FontManager.class);
		Map<?, ?> sets = (Map<?, ?>) field(fm, Map.class);
		var names = new TreeMap<String, String>();
		for (var e : sets.entrySet()) {
			var set = (net.minecraft.client.gui.font.FontSet) e.getValue();
			set.getRandomGlyph(net.minecraft.util.RandomSource.create(3), 6);
			long h = 1;
			var f = net.minecraft.client.gui.font.FontSet.class.getDeclaredField("glyphsByWidth");
			f.setAccessible(true);
			for (var w : new TreeMap<>((Map<Integer, List<Integer>>) f.get(set)).entrySet()) {
				h = mix(h, w.getKey());
				for (int c : new TreeSet<>(w.getValue())) h = mix(h, c);
			}
			f = net.minecraft.client.gui.font.FontSet.class.getDeclaredField("activeProviders");
			f.setAccessible(true);
			StringBuilder o = new StringBuilder();
			for (Object p : (List<?>) f.get(set)) o.append(p.getClass().getSimpleName()).append(' ');
			names.put(e.getKey().toString(), o + Long.toHexString(h));
		}
		say("C %s | fonts %s", WHO, names);
	}

	private static Object field(Object of, Class<?> type) throws Exception {
		for (Class<?> k = of.getClass(); k != null; k = k.getSuperclass()) for (var f : k.getDeclaredFields()) {
			if (!type.isAssignableFrom(f.getType()) || java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
			f.setAccessible(true);
			Object v = f.get(of);
			if (v != null) return v;
		}
		throw new IllegalStateException("no " + type + " in " + of.getClass());
	}

	/** What lies in the heap after a thorough cleaning. */
	private void heap(String when) {
		try {
			for (int i = 0; i < 4; i++) {
				System.gc();
				Thread.sleep(300);
			}
			var m = ManagementFactory.getMemoryMXBean();
			StringBuilder pools = new StringBuilder();
			for (var q : ManagementFactory.getPlatformMXBeans(java.lang.management.BufferPoolMXBean.class)) pools.append(String.format(Locale.ROOT, ", %s %.1f MB in %d", q.getName(), q.getMemoryUsed() / 1048576.0, q.getCount()));
			say("S %s | heap %s | %.1f MB of %.1f MB taken, beside it %.1f MB, %s%s", WHO, when, m.getHeapMemoryUsage().getUsed() / 1048576.0, m.getHeapMemoryUsage().getCommitted() / 1048576.0, m.getNonHeapMemoryUsage().getUsed() / 1048576.0, memory(), pools);
			String nmt = (String) ManagementFactory.getPlatformMBeanServer().invoke(new javax.management.ObjectName("com.sun.management:type=DiagnosticCommand"), "vmNativeMemory", new Object[]{new String[]{"summary"}}, new String[]{String[].class.getName()});
			for (String x : nmt.split("\n")) if (x.contains("committed=") && (x.startsWith("Total") || x.startsWith("-"))) say("N %s | %s | %s", WHO, when, x.trim().replaceAll("\\s+", " "));
			String h = (String) ManagementFactory.getPlatformMBeanServer().invoke(new javax.management.ObjectName("com.sun.management:type=DiagnosticCommand"), "gcClassHistogram", new Object[]{new String[0]}, new String[]{String[].class.getName()});
			String[] l = h.split("\n");
			for (int i = 0; i < Math.min(l.length, 48); i++) say("H %s | %s | %s", WHO, when, l[i].trim().replaceAll("\\s+", " "));
		} catch (Exception e) {
			say("FAILED %s", e);
		}
	}

	private void fly(double x, double y, double z) {
		cmd(String.format(Locale.ROOT, "tp @a %.1f %.1f %.1f 0 0", x, y, z));
		hover();
	}

	/** Off the ground first: who stands on it cannot start to fly. */
	private void hover() {
		context.waitTicks(4);
		for (int i = 0; i < 5; i++) {
			context.runOnClient(k -> {
				k.player.getAbilities().flying = true;
				k.player.onUpdateAbilities();
				k.player.setDeltaMovement(0, 0, 0);
			});
			context.waitTicks(3);
		}
	}

	private void scenes() throws Exception {
		scene("land", 0, 12, 0, 1.2f, () -> {
			cmd("execute as @a at @s run tp @s ~ ~14 ~");
			hover();
			context.waitTicks(200);
		});
		scene("rain", 0, -8, 0, 1.2f, () -> {
			cmd("weather rain");
			context.waitTicks(120);
		});
		cmd("weather clear");
		// everything else high over the ground, looking south
		int y = 200;
		scene("mobs", 0, 10, 6, 0, () -> {
			fly(0.5, y + 6, -14);
			cmd(String.format("fill -20 %d 0 20 %d 30 minecraft:stone", y, y));
			String[] kinds = {"cow", "sheep", "pig", "chicken", "zombie", "villager", "skeleton", "creeper", "horse", "iron_golem"};
			for (int i = 0; i < 300; i++) cmd(String.format("summon %s %d %d %d {NoAI:1b,PersistenceRequired:1b,Rotation:[%df,0f]}", kinds[i % 10], i % 20 * 2 - 19, y + 1, i / 20 * 2, i * 37 % 360));
			context.waitTicks(80);
		});
		scene("wall", 0, 10, 6, 0, () -> {
			cmd(String.format("fill -30 %d -3 30 %d -2 minecraft:stone", y, y + 24));
			context.waitTicks(60);
		});
		cmd(String.format("fill -30 %d -3 30 %d -2 minecraft:air", y, y + 24), "kill @e[type=!player]");
		scene("chests", 0, 14, 6, 0, () -> {
			cmd("kill @e[type=!player]");
			for (int i = 0; i < 400; i++) {
				int x = i % 20 * 2 - 19, z = i / 20;
				String b = switch (i % 8) {
					case 0, 1 -> "chest";
					case 2 -> "white_bed[part=foot]";
					case 3 -> "red_banner";
					case 4 -> "skeleton_skull";
					case 5 -> "blue_shulker_box";
					case 6 -> "ender_chest";
					default -> "decorated_pot";
				};
				cmd(String.format("setblock %d %d %d minecraft:%s", x, y + 1, z, b));
			}
			context.waitTicks(80);
		});
		scene("signs", 0, 14, 6, 0, () -> {
			for (int i = 0; i < 400; i++) cmd(String.format("setblock %d %d %d minecraft:oak_sign[rotation=8]{front_text:{messages:[\"Line one %d\",\"of a sign\",\"with text\",\"on it all\"]}}", i % 20 * 2 - 19, y + 1, i / 20, i));
			context.waitTicks(80);
		});
		cmd(String.format("fill -20 %d 0 20 %d 30 minecraft:air", y + 1, y + 2));
		scene("items", 0, 14, 6, 0, () -> {
			String[] kinds = {"diamond_sword", "stone", "oak_stairs", "apple", "torch", "iron_chestplate", "bow", "chest", "red_wool", "ender_pearl"};
			for (int i = 0; i < 300; i++) cmd(String.format("summon item %d %d %d {Item:{id:\"minecraft:%s\",count:%d},Age:-32768s,PickupDelay:32767s}", i % 20 * 2 - 19, y + 1, i / 20 * 2, kinds[i % 10], 1 + i % 5 * 12));
			context.waitTicks(80);
		});
		cmd("kill @e[type=!player]");
		scene("frames", 0, 0, 6, 0, () -> {
			cmd(String.format("fill -20 %d 12 20 %d 12 minecraft:stone", y, y + 16));
			for (int i = 0; i < 300; i++) cmd(String.format("summon item_frame %d %d 11 {Facing:2b,Item:{id:\"minecraft:%s\",count:1}}", i % 30 - 15, y + 1 + i / 30, i % 2 == 0 ? "diamond" : "stone"));
			context.waitTicks(80);
		});
		cmd(String.format("fill -20 %d 12 20 %d 12 minecraft:air", y, y + 16), "kill @e[type=!player]");
		scene("maps", 0, 0, 6, 0, () -> {
			fly(0.5, y + 6, -14);
			cmd(String.format("fill -20 %d 12 20 %d 12 minecraft:stone", y, y + 16));
			server.runOnServer(s -> {
				for (int n = 0; n < 240; n++) {
					var d = net.minecraft.world.level.saveddata.maps.MapItemSavedData.createFresh(0, 0, (byte) 0, false, false, net.minecraft.world.level.Level.OVERWORLD);
					for (int i = 0; i < d.colors.length; i++) d.colors[i] = (byte) (4 + (i / 128 / 16 * 8 + i % 128 / 16 + n) * 4 % 200);
					s.overworld().setMapData(new net.minecraft.world.level.saveddata.maps.MapId(7000 + n), d);
				}
			});
			for (int i = 0; i < 240; i++) cmd(String.format("summon item_frame %d %d 11 {Facing:2b,Item:{id:\"minecraft:filled_map\",count:1,components:{\"minecraft:map_id\":%d}}}", i % 24 - 12, y + 1 + i / 24, 7000 + i));
			context.waitTicks(300);
		});
		cmd(String.format("fill -20 %d 12 20 %d 12 minecraft:air", y, y + 16), "kill @e[type=!player]");
		scene("particles", 0, 5, 6, 0, () -> {
			context.runOnClient(k -> k.options.particles().set(net.minecraft.server.level.ParticleStatus.ALL));
			for (int i = 0; i < 4; i++) cmd(String.format("setblock %d %d 4 minecraft:repeating_command_block{Command:\"particle minecraft:%s %d %d 10 8 5 8 0 250 force\",auto:1b}", i * 2 - 4, y - 3, new String[]{"flame", "cloud", "happy_villager", "smoke"}[i], i * 4 - 8, y + 6));
			context.waitTicks(80);
		});
		cmd(String.format("fill -10 %d 0 10 %d 10 minecraft:air", y - 4, y - 2));
		scene("hud", 0, -30, 3, 0, () -> {
			cmd("scoreboard objectives add lab dummy \"The lab\"", "scoreboard objectives setdisplay sidebar lab");
			for (int i = 0; i < 15; i++) cmd("scoreboard players set line" + i + " lab " + i * 7);
			for (int i = 0; i < 3; i++) cmd("bossbar add lab:b" + i + " \"Boss " + i + "\"", "bossbar set lab:b" + i + " players @a");
			for (int i = 0; i < 9; i++) cmd("item replace entity @a hotbar." + i + " with minecraft:" + new String[]{"diamond_sword", "stone", "oak_stairs", "apple", "torch", "iron_chestplate", "bow", "chest", "red_wool"}[i] + " " + (i == 0 || i == 5 || i == 6 ? 1 : 32));
			context.waitTicks(60);
		});
		scene("screen", 0, -30, 0, 0, () -> {
			context.runOnClient(k -> k.setScreen(new CreativeModeInventoryScreen(k.player, k.player.connection.enabledFeatures(), true)));
			context.waitTicks(20);
		});
		context.runOnClient(k -> k.setScreen(null));
	}

	private static final long SPIN = (long) (Double.parseDouble(System.getProperty("fly.spin", "0")) * 1e6);
	private static volatile boolean flying;
	private static volatile int seen;
	private static final long[] when = new long[400000], used = new long[400000];

	/** A flight over land nobody has seen yet: how long every frame takes, and what the drawing thread does in the long ones. */
	private void fly() throws Exception {
		int cap = Integer.getInteger("fly.cap", 120);
		context.runOnClient(k -> {
			k.options.framerateLimit().set(cap);
			NitrogeniumConfig n = NitrogeniumConfig.get();
			n.governorEnabled = Boolean.getBoolean("fly.governor");
			n.farDistance = Integer.getInteger("fly.far", 64);
			n.smartThreads = !"false".equals(System.getProperty("fly.smart"));
			if (Boolean.getBoolean("fly.game")) n.drawBackend = NitrogeniumConfig.DrawBackend.VANILLA;
			String shader = System.getProperty("fly.shader");
			if (shader != null) n.shaders.apply(dev.nitrogenium.render.light.LightSettings.Preset.valueOf(shader));
			say("cores %d heap %d MB", Runtime.getRuntime().availableProcessors(), Runtime.getRuntime().maxMemory() >> 20);
		});
		cmd("tp @a 0 150 0 -90 25");
		context.waitTicks(60);
		int secs = Integer.getInteger("fly.seconds", 40);
		for (int round = 0; round < Integer.getInteger("fly.rounds", 3); round++) {
			int z = 5000 * (round + 1);
			cmd("tp @a 0 150 " + z + " -90 25");
			context.waitTicks(300);
			Path f = Paths.get("fly" + round + ".jfr");
			boolean stay = Boolean.getBoolean("fly.stay");
			var gcs = ManagementFactory.getGarbageCollectorMXBeans();
			long g0 = gcs.stream().mapToLong(g -> g.getCollectionTime()).sum(), n0 = gcs.stream().mapToLong(g -> g.getCollectionCount()).sum();
			var before = threads();
			var bytes = new HashMap<Long, Long>();
			for (long id : BEAN.getAllThreadIds()) bytes.put(id, BEAN.getThreadAllocatedBytes(id));
			int c0 = context.computeOnClient(k -> k.getSingleplayerServer().overworld().getChunkSource().getLoadedChunksCount());
			Recording r = new Recording(Configuration.getConfiguration("profile"));
			r.enable("jdk.ExecutionSample").withPeriod(java.time.Duration.ofMillis(10));
			r.enable("jdk.NativeMethodSample").withPeriod(java.time.Duration.ofMillis(10));
			r.start();
			java.time.Instant i0 = java.time.Instant.now();
			long t0 = System.nanoTime();
			seen = 0;
			flying = true;
			double speed = Double.parseDouble(System.getProperty("fly.speed", "1.1"));
			for (int i = 0; i < secs * 20; i++) {
				int k = i;
				context.runOnClient(c -> {
					if (c.player == null) return;
					c.player.getAbilities().flying = true;
					c.player.setDeltaMovement(stay ? 0 : speed, 0, 0);
					c.player.setYRot(-90 + 20 * (float) Math.sin(k * 0.05));
					c.player.setXRot(25);
				});
				context.waitTick();
			}
			flying = false;
			r.stop();
			r.dump(f);
			r.close();
			int n = seen;
			double wall = (when[n - 1] - when[0]) / 1e9;
			double[] ms = new double[n - 1], cpu = new double[n - 1];
			for (int i = 1; i < n; i++) {
				ms[i - 1] = (when[i] - when[i - 1]) / 1e6;
				cpu[i - 1] = (used[i] - used[i - 1]) / 1e6;
			}
			double[] s = ms.clone(), u = cpu.clone();
			Arrays.sort(s);
			Arrays.sort(u);
			int l1 = 0, l2 = 0, l3 = 0;
			double lost = 0;
			for (double d : ms) {
				if (d > 2.5 * s[n / 2] && d > 8) l1++;
				if (d > 33) l2++;
				if (d > 66) l3++;
				if (d > 1.5 * s[n / 2]) lost += d - s[n / 2];
			}
			var o = new StringBuilder();
			since(before).forEach((name, t) -> {
				if (t > 5e8) o.append(String.format(Locale.ROOT, "%s %.1f, ", name, t / 1e9));
			});
			say("F %s | round %d | %.0f fps | frame ms: middle %.1f, 95%% %.1f, 99%% %.1f, 99.9%% %.1f, longest %.0f | over 2.5 middles %d, 33 ms %d, 66 ms %d, lost %.0f ms | render cpu ms: middle %.2f, 99%% %.1f, longest %.0f | gc %d times %d ms", WHO, round, n / wall, s[n / 2], s[n * 95 / 100], s[n * 99 / 100], s[(int) (n * 0.999)], s[n - 2], l1, l2, l3, lost, u[n / 2], u[n * 99 / 100], u[n - 2],
					gcs.stream().mapToLong(g -> g.getCollectionCount()).sum() - n0, gcs.stream().mapToLong(g -> g.getCollectionTime()).sum() - g0);
			say("F %s | round %d | cpu s: %s| x %.0f, chunks %d -> %d, client %s, %s", WHO, round, o, (double) context.computeOnClient(k -> k.player.getX()), c0, context.computeOnClient(k -> k.getSingleplayerServer().overworld().getChunkSource().getLoadedChunksCount()),
					context.computeOnClient(k -> k.level.getChunkSource().getLoadedChunksCount()), context.computeOnClient(k -> k.levelRenderer.getSectionStatistics()));
			var alloc = new java.util.TreeMap<String, Long>();
			for (long id : BEAN.getAllThreadIds()) {
				var i = BEAN.getThreadInfo(id);
				if (i != null) alloc.merge(i.getThreadName().replaceAll("[-# ]*[0-9]+.*$", ""), BEAN.getThreadAllocatedBytes(id) - bytes.getOrDefault(id, 0L), Long::sum);
			}
			var q = new StringBuilder();
			alloc.forEach((name, b) -> {
				if (b > 50 << 20) q.append(name).append(' ').append(b >> 20).append(", ");
			});
			say("F %s | round %d | allocated MB: %s| far: %s", WHO, round, q, dev.nitrogenium.far.Far.state());
			String state = context.computeOnClient(k -> {
				try {
					return dev.nitrogenium.cpu.threading.SmartThreads.state();
				} catch (Throwable t) {
					return "";
				}
			});
			say("F %s | round %d | threads %s", WHO, round, state);
			inside(f, i0, t0, n);
			Files.deleteIfExists(f);
		}
	}

	/** What the drawing thread is at in frames of more than 20 ms. */
	private void inside(Path f, java.time.Instant i0, long t0, int n) throws Exception {
		Node long1 = new Node(), all = new Node();
		int[] many = new int[2];
		var others = new java.util.TreeMap<String, Node>();
		List<String> pauses = new ArrayList<>();
		try (RecordingFile file = new RecordingFile(f)) {
			while (file.hasMoreEvents()) {
				RecordedEvent e = file.readEvent();
				String type = e.getEventType().getName();
				if (type.equals("jdk.GCPhasePause") && e.getDuration().toMillis() > 8) pauses.add(e.getDuration().toMillis() + "");
				if (!type.equals("jdk.ExecutionSample") && !type.equals("jdk.NativeMethodSample")) continue;
				RecordedThread t = e.getThread("sampledThread");
				if (t == null || e.getStackTrace() == null) continue;
				if (t.getJavaThreadId() != render) {
					if (t.getJavaName() == null) continue;
					Node x = others.computeIfAbsent(t.getJavaName().replaceAll("[-# ]*[0-9]+.*$", ""), k -> new Node());
					x.n++;
					List<RecordedFrame> fr = e.getStackTrace().getFrames();
					for (int k = fr.size() - 1; k >= 0; k--) {
						RecordedMethod m = fr.get(k).getMethod();
						String c = m.getType().getName();
						x = x.kids.computeIfAbsent(c.substring(c.lastIndexOf('.') + 1) + "." + m.getName(), y -> new Node());
						x.n++;
					}
					continue;
				}
				long at = t0 + java.time.Duration.between(i0, e.getStartTime()).toNanos();
				int i = Arrays.binarySearch(when, 0, n, at);
				i = i < 0 ? -i - 1 : i;
				boolean lng = i > 0 && i < n && when[i] - when[i - 1] > 20_000_000L;
				List<RecordedFrame> fr = e.getStackTrace().getFrames();
				for (int w = 0; w < (lng ? 2 : 1); w++) {
					Node x = w == 0 ? all : long1;
					many[w]++;
					x.n++;
					for (int k = fr.size() - 1; k >= 0; k--) {
						RecordedMethod m = fr.get(k).getMethod();
						String c = m.getType().getName();
						x = x.kids.computeIfAbsent(c.substring(c.lastIndexOf('.') + 1) + "." + m.getName(), q -> new Node());
						x.n++;
					}
				}
			}
		}
		say("L pauses over 8 ms: %s", pauses);
		others.forEach((name, x) -> {
			if (x.n < 60) return;
			StringBuilder o = new StringBuilder();
			x.print(o, x.n, 0, 0.04);
			say("T %s | %d samples", name, x.n);
			for (String line : o.toString().split("\n")) if (!line.isBlank()) say("T   %s", line);
		});
		for (int w = 0; w < 2; w++) {
			StringBuilder o = new StringBuilder();
			(w == 0 ? all : long1).print(o, Math.max(1, many[w]), 0, w == 0 ? 0.03 : 0.025);
			say("L %s | %d samples", w == 0 ? "all frames" : "long frames", many[w]);
			for (String line : o.toString().split("\n")) if (!line.isBlank()) say("L   %s", line);
		}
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
		tell(name, f);
	}

	/** The start of the game, recorded from its first moment on by the virtual machine. */
	private void begun() throws Exception {
		for (Recording r : jdk.jfr.FlightRecorder.getFlightRecorder().getRecordings()) {
			Path f = Paths.get("start.jfr");
			r.dump(f);
			r.stop();
			tell("start", f);
		}
	}

	private void tell(String name, Path f) throws Exception {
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
