package dev.nitrogenium.gametest;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.mesh.Tints;
import dev.nitrogenium.render.light.*;
import dev.nitrogenium.render.terrain.*;
import dev.nitrogenium.terrain.LiveRegion;
import java.io.*;
import java.nio.*;
import java.util.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.*;
import net.minecraft.core.*;
import net.minecraft.world.level.block.state.BlockState;

/** Scenes of the Nether for the stand. */
public class LightPort implements FabricClientGameTest {
	private TestServerContext server;
	private ClientGameTestContext c;
	private int n;

	private static void say(String s, Object... a) {
		System.out.println("[Light] " + String.format(Locale.ROOT, s, a));
	}

	private static double ray(net.minecraft.client.multiplayer.ClientLevel w, double x, double y, double z, double dx, double dy, double dz, int[] lava, BlockPos.MutableBlockPos p) {
		for (double t = 0; t < 90; t += 0.7) {
			BlockState s = w.getBlockState(p.set(x + dx * t, y + dy * t, z + dz * t));
			if (s.isAir()) continue;
			if (s.getBlock() == net.minecraft.world.level.block.Blocks.LAVA) lava[0]++;
			else if (!s.canOcclude() && t > 3) continue;
			return t;
		}
		return 90;
	}

	private double[] site(String biome, int seed, double lavaWeight) {
		return c.computeOnClient(x -> {
			var w = x.level;
			var at = x.player.blockPosition();
			Random r = new Random(seed);
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
			double best = -1;
			double[] out = {at.getX(), at.getY(), at.getZ(), 0, 0};
			int tried = 0;
			for (int i = 0; i < 400000 && tried < 2500; i++) {
				int bx = at.getX() + r.nextInt(97) - 48, bz = at.getZ() + r.nextInt(97) - 48, by = 32 + r.nextInt(60);
				if (!w.getBlockState(p.set(bx, by, bz)).canOcclude() || !w.getBlockState(p.set(bx, by + 1, bz)).isAir() || !w.getBlockState(p.set(bx, by + 2, bz)).isAir()) continue;
				if (!w.getBiome(p).unwrapKey().map(k -> k.identifier().getPath().equals(biome)).orElse(false)) continue;
				tried++;
				double ex = bx + 0.5, ey = by + 2.62, ez = bz + 0.5;
				double[] mean = new double[24];
				double[] near = new double[24];
				int[] lava = new int[24];
				for (int k = 0; k < 24; k++) {
					double yaw = Math.toRadians(k * 15), least = 90, sum = 0;
					int[] l = {0};
					for (double pitch : new double[] {-22, -8, 6, 18}) {
						double q = Math.toRadians(pitch), d = ray(w, ex, ey, ez, -Math.sin(yaw) * Math.cos(q), -Math.sin(q), Math.cos(yaw) * Math.cos(q), l, p);
						least = Math.min(least, d);
						sum += Math.min(d, 75);
					}
					mean[k] = sum / 4;
					near[k] = least;
					lava[k] = l[0];
				}
				for (int k = 0; k < 24; k++) {
					double s = 0, least = 90, l = 0;
					for (int j = -3; j <= 3; j++) {
						int q = Math.floorMod(k + j, 24);
						s += mean[q] / 7;
						least = Math.min(least, near[q]);
						l += lava[q] / 28.0;
					}
					s *= Math.min(1, least / 5);
					s += Math.min(l, 0.35) * lavaWeight;
					if (s > best) {
						best = s;
						out = new double[] {ex, by + 1, ez, k * 15 > 180 ? k * 15 - 360 : k * 15, 3};
					}
				}
			}
			say("%s: %d tried, best %.1f at %s", biome, tried, best, Arrays.toString(out));
			return out;
		});
	}

	private void dump(String name, int radius) {
		c.runOnClient(x -> {
			try {
				File dir = new File("dump");
				dir.mkdirs();
				var w = x.level;
				var at = x.player.blockPosition();
				int px = at.getX() >> 4, pz = at.getZ() >> 4;
				var atlas = (net.minecraft.client.renderer.texture.TextureAtlas) x.getTextureManager().getTexture(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS);
				int id = ((com.mojang.blaze3d.opengl.GlTexture) atlas.getTexture()).glId();
				org.lwjgl.opengl.GL11.glBindTexture(3553, id);
				int tw = org.lwjgl.opengl.GL11.glGetTexLevelParameteri(3553, 0, 0x1000), th = org.lwjgl.opengl.GL11.glGetTexLevelParameteri(3553, 0, 0x1001);
				StringBuilder t = new StringBuilder("atlas " + tw + " " + th + " 5\norigin " + (px << 4) + " " + at.getY() + " " + (pz << 4) + "\n");
				try (var out = new BufferedOutputStream(new FileOutputStream(new File(dir, name + ".bin")), 1 << 20)) {
					var compiler = new SectionCompiler(x.getBlockRenderer(), x.getBlockEntityRenderDispatcher());
					var buffers = new SectionBufferBuilderPack();
					Tints tints = new Tints(w);
					byte[] bytes = new byte[0];
					for (int cx = px - radius; cx <= px + radius; cx++) for (int cz = pz - radius; cz <= pz + radius; cz++) for (int cy = 0; cy < 8; cy++) {
						LiveRegion region = new LiveRegion(w, cx, cy, cz, Map.of(), tints);
						BlockLightColors.scan(region, cx << 4, cy << 4, cz << 4);
						SectionContext.begin(region, cx << 4, cy << 4, cz << 4);
						var results = compiler.compile(SectionPos.of(cx, cy, cz), region, VertexSorting.DISTANCE_TO_ORIGIN, buffers);
						for (Map.Entry<ChunkSectionLayer, MeshData> e : results.renderedLayers.entrySet()) {
							int li = e.getKey().ordinal();
							if (li > 2) continue;
							MaterialTagger.tag(e.getValue(), SectionContext.current(), li == 2);
							ByteBuffer v = e.getValue().vertexBuffer();
							int count = e.getValue().drawState().vertexCount(), stride = e.getValue().drawState().format().getVertexSize(), size = count * stride;
							if (bytes.length < size) bytes = new byte[size];
							v.duplicate().get(bytes, 0, size);
							out.write(bytes, 0, size);
							t.append(li).append(' ').append((cx - px) * 16).append(' ').append(cy * 16).append(' ').append((cz - pz) * 16).append(' ').append(count).append(' ').append(stride).append('\n');
						}
						SectionContext.end();
						results.release();
						buffers.clearAll();
					}
					for (int l = 0; l < 5; l++) {
						ByteBuffer b = org.lwjgl.system.MemoryUtil.memAlloc((tw >> l) * (th >> l) * 4);
						org.lwjgl.opengl.GL11.glPixelStorei(0x0D05, 1);
						org.lwjgl.opengl.GL11.glGetTexImage(3553, l, 0x1908, 0x1401, b);
						byte[] q = new byte[b.remaining()];
						b.get(q);
						out.write(q);
						b.rewind();
						org.lwjgl.system.MemoryUtil.memFree(b);
					}
				}
				try (var f = new FileWriter(new File(dir, name + ".txt"))) {
					f.write(t.toString());
				}
				say("dumped %s: %d MB", name, new File(dir, name + ".bin").length() >> 20);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		});
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		c = context;
		c.runOnClient(client -> {
			client.options.renderDistance().set(8);
			client.options.pauseOnLostFocus = false;
			client.options.fov().set(70);
			NitrogeniumConfig.get().farDistance = 0;
		});
		c.getInput().resizeWindow(1120, 630);
		try (TestSingleplayerContext world = c.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setSeed("nitro-light-7");
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
		}).create()) {
			server = world.getServer();
			for (String k : new String[] {"difficulty peaceful", "gamerule doMobSpawning false", "gamerule spawn_mobs false", "gamemode spectator @a", "execute in the_nether run tp @a 0.5 70 0.5 0 0"}) server.runCommand(k);
			c.runOnClient(x -> {
				dev.nitrogenium.util.Ui.hideHud(x, true);
				LightSettings s = NitrogeniumConfig.get().shaders;
				s.enabled = true;
				s.apply(LightSettings.Preset.HIGH);
			});
			c.waitTicks(200);
			String[] names = {"nether_wastes", "crimson_forest", "warped_forest", "soul_sand_valley", "basalt_deltas"};
			for (int i = 0; i < names.length; i++) {
				String biome = names[i];
				double[] found = new double[3];
				server.runOnServer(s -> {
					var w = s.getLevel(net.minecraft.world.level.Level.NETHER);
					var p = w.findClosestBiome3d(b -> b.unwrapKey().map(k -> k.identifier().getPath().equals(biome)).orElse(false), new BlockPos(0, 60, 0), 3000, 32, 64);
					if (p != null) {
						found[0] = p.getFirst().getX();
						found[1] = p.getFirst().getY();
						found[2] = p.getFirst().getZ();
					}
				});
				server.runCommand(String.format(Locale.ROOT, "execute in the_nether run tp @a %.1f 70 %.1f 0 0", found[0] + 24, found[2] + 24));
				c.waitTicks(260);
				double[] at = site(biome, i, i == 0 ? 120 : 30);
				String go = String.format(Locale.ROOT, "execute in the_nether run tp @a %.2f %.2f %.2f %.1f %.1f", at[0], at[1], at[2], at[3], at[4]);
				server.runCommand(go);
				c.waitTicks(200);
				for (LightSettings.Look l : new LightSettings.Look[] {LightSettings.Look.NEUTRAL}) {
					c.runOnClient(x -> NitrogeniumConfig.get().shaders.applyLook(l));
					c.waitTicks(50);
					c.takeScreenshot(String.format(Locale.ROOT, "%02d-%s-%s", n++, biome, l.name().toLowerCase(Locale.ROOT)));
				}
				c.runOnClient(x -> NitrogeniumConfig.get().shaders.enabled = false);
				c.waitTicks(50);
				c.takeScreenshot(String.format(Locale.ROOT, "%02d-%s-vanilla", n++, biome));
				c.runOnClient(x -> NitrogeniumConfig.get().shaders.enabled = true);
				c.waitTicks(50);
				dump(biome, 5);
			}
		}
	}
}
