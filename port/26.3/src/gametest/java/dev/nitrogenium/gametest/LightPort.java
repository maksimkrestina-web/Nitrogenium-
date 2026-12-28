package dev.nitrogenium.gametest;

import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.render.light.LightSettings;
import dev.nitrogenium.terrain.Terrain;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;

/** Models of another mod: connected textures. */
public class LightPort implements FabricClientGameTest {
	/** A model of every kind that the rendering API allows, next to those of Continuity. */
	private static final class Odd implements net.minecraft.client.renderer.block.dispatch.BlockStateModel {
		private final net.minecraft.client.renderer.block.dispatch.BlockStateModel from;
		private final int kind;

		Odd(net.minecraft.client.renderer.block.dispatch.BlockStateModel from, int kind) {
			this.from = from;
			this.kind = kind;
		}

		@Override
		public void collectParts(net.minecraft.util.RandomSource r, java.util.List<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart> to) {
			from.collectParts(r, to);
		}

		@Override
		public net.minecraft.client.resources.model.sprite.Material.Baked particleMaterial() {
			return from.particleMaterial();
		}

		@Override
		public int materialFlags() {
			return from.materialFlags();
		}

		@Override
		public void emitQuads(net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter e, net.minecraft.client.renderer.block.BlockAndTintGetter w, net.minecraft.core.BlockPos p, net.minecraft.world.level.block.state.BlockState s,
				net.minecraft.util.RandomSource r, java.util.function.Predicate<net.minecraft.core.Direction> cull) {
			var sprite = from.particleMaterial();
			for (var d : net.minecraft.core.Direction.values()) {
				if (kind == 0) {
					e.square(d, 0, 0, 1, 1, 0).materialBake(sprite, 4).color(0xFFFF4040, 0xFF40FF40, 0xFF4040FF, 0xFFFFFFFF).emit();
				} else if (kind == 1) {
					e.square(d, 0, 0, 1, 1, 0).materialBake(sprite, 4).color(-1, -1, -1, -1).emit();
					e.square(d, 0.25f, 0.25f, 0.75f, 0.75f, 0).materialBake(sprite, 4).color(0xFF20FFFF, 0xFF20FFFF, 0xFF20FFFF, 0xFF20FFFF).emissive(true)
							.chunkLayer(net.minecraft.client.renderer.chunk.ChunkSectionLayer.CUTOUT).emit();
				} else if (kind == 2) {
					e.square(d, 0, 0, 1, 1, 0).materialBake(sprite, 4).color(-1, -1, -1, -1).ambientOcclusion(net.fabricmc.fabric.api.util.TriState.FALSE).shadeDirectionOverride(net.minecraft.core.Direction.UP).emit();
				} else {
					e.square(d, 0.1f, 0.2f, 0.7f, 0.9f, -0.25f).materialBake(sprite, 4).color(-1, -1, -1, -1).cullFace(null).emit();
					e.square(d, 0.2f, 0.1f, 0.9f, 0.6f, 0.3f).materialBake(sprite, 4).color(0xFFFFA0FF, 0xFFFFA0FF, 0xFFFFFFFF, 0xFFFFFFFF).emit();
				}
			}
		}
	}

	static {
		net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin.register(x -> x.modifyBlockModelAfterBake().register((model, c) -> {
			var b = c.state().getBlock();
			int kind = b == net.minecraft.world.level.block.Blocks.GOLD_BLOCK ? 0 : b == net.minecraft.world.level.block.Blocks.IRON_BLOCK ? 1 : b == net.minecraft.world.level.block.Blocks.DIAMOND_BLOCK ? 2
					: b == net.minecraft.world.level.block.Blocks.EMERALD_BLOCK ? 3 : -1;
			return kind < 0 ? model : new Odd(model, kind);
		}));
	}

	private static void say(String s, Object... a) {
		System.out.println("[Light] " + String.format(Locale.ROOT, s, a));
	}

	private void backend(ClientGameTestContext c, boolean ours) {
		c.runOnClient(x -> {
			NitrogeniumConfig.get().drawBackend = ours ? NitrogeniumConfig.DrawBackend.AUTO : NitrogeniumConfig.DrawBackend.VANILLA;
			Terrain.requestReload();
		});
		c.waitTicks(160);
	}

	private void foreign(ClientGameTestContext c, String when) {
		c.runOnClient(x -> {
			try {
				Object looks = Class.forName("dev.nitrogenium.mesh.Looks").getConstructors()[0].newInstance(x.level);
				var fresh = looks.getClass().getDeclaredMethod("fresh", net.minecraft.world.level.block.state.BlockState.class);
				fresh.setAccessible(true);
				int all = 0, n = 0;
				var names = new java.util.TreeSet<String>();
				for (var s : net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY) {
					Object l = fresh.invoke(looks, s);
					var f = l.getClass().getDeclaredField("cell");
					f.setAccessible(true);
					all++;
					if ((f.getInt(l) & 1 << 27) != 0) {
						n++;
						names.add(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath());
					}
				}
				say("%s: %d of %d states are left to the game, %d blocks: %s", when, n, all, names.size(), names.size() > 60 ? names.toString().substring(0, 300) : names);
			} catch (ReflectiveOperationException | RuntimeException e) {
				say("%s: %s %s", when, e, e.getCause());
			}
		});
	}

	private void time(ClientGameTestContext c, String when) {
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < 4; i++) {
			c.runOnClient(x -> Terrain.requestReload());
			long t = System.nanoTime();
			c.waitTicks(3);
			for (int k = 0; k < 2400; k++) {
				boolean done = c.computeOnClient(x -> Terrain.finished());
				if (done) break;
				c.waitTicks(1);
			}
			b.append(String.format(Locale.ROOT, "%.2f ", (System.nanoTime() - t) / 1e9));
			c.waitTicks(20);
		}
		say("%s: all chunks again in %ss; %s", when, b, c.computeOnClient(x -> Terrain.statistics()));
	}

	private void packs(ClientGameTestContext c, boolean on) {
		c.runOnClient(x -> {
			var r = x.getResourcePackRepository();
			say("packs: %s, chosen %s", r.getAvailableIds(), r.getSelectedIds());
			for (String id : java.util.List.copyOf(r.getAvailableIds())) {
				if (!id.startsWith("continuity")) continue;
				if (on) r.addPack(id);
				else r.removePack(id);
			}
			say("now %s", r.getSelectedIds());
			x.reloadResourcePacks();
		});
		c.waitTicks(20);
		c.waitTicks(400);
		c.waitTicks(100);
	}

	@Override
	public void runTest(ClientGameTestContext c) {
		c.runOnClient(client -> {
			client.options.renderDistance().set(8);
			client.options.simulationDistance().set(5);
			client.options.pauseOnLostFocus = false;
			NitrogeniumConfig.get().farDistance = 0;
		});
		c.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext world = c.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setSeed("nitro-light-7");
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
		}).create()) {
			TestServerContext server = world.getServer();
			for (String k : new String[] {"time set 5000", "weather clear", "execute as @a at @s run tp @s 0 150 0 180 10", "fill -14 148 -20 14 148 4 minecraft:smooth_stone",
					"fill -12 149 -14 -7 154 -14 minecraft:glass", "fill -6 149 -14 -2 153 -14 minecraft:light_blue_stained_glass", "fill -1 149 -14 3 152 -14 minecraft:bookshelf",
					"fill 4 149 -14 8 153 -14 minecraft:sandstone", "fill 9 149 -14 13 153 -14 minecraft:glass_pane", "fill -5 149 -10 -2 151 -8 minecraft:glass", "fill 2 149 -10 4 150 -8 minecraft:red_sandstone",
					"fill 6 149 -10 8 149 -9 minecraft:oak_stairs", "setblock 0 149 -8 minecraft:lantern", "setblock 5 149 -7 minecraft:oak_sapling", "fill -3 149 -5 -2 149 -4 minecraft:gold_block", "fill -7 149 -6 -4 150 -5 minecraft:iron_block", "setblock -7 151 -6 minecraft:stone", "fill 3 149 -5 6 150 -4 minecraft:diamond_block",
					"fill 1 149 -5 2 149 -5 minecraft:emerald_block", "setblock -3 150 -5 minecraft:stone_slab", "gamerule doDaylightCycle false", "gamerule advance_time false", "execute as @a at @s run tp @s 0.5 150 1.5 180 8"}) server.runCommand(k);
			c.runOnClient(x -> dev.nitrogenium.util.Ui.hideHud(x, true));
			c.waitTicks(300);
			boolean own = dev.nitrogenium.mesh.Mesher.possible();
			say("own mesher possible: %s", own);
			packs(c, false);
			foreign(c, "packs off");
			time(c, "packs off");
			c.takeScreenshot("00-packs-off-ours");
			packs(c, true);
			foreign(c, "packs on");
			time(c, "packs on");
			c.waitTicks(60);
			c.takeScreenshot("01-ours");
			server.runCommand("execute as @a at @s run tp @s 0.5 95 90.5 180 25");
			c.waitTicks(160);
			c.takeScreenshot("02-land-ours");
			backend(c, false);
			c.takeScreenshot("03-land-game");
			server.runCommand("execute as @a at @s run tp @s 0.5 150 1.5 180 8");
			c.waitTicks(100);
			c.takeScreenshot("04-game");
			backend(c, true);
			c.takeScreenshot("05-ours-again");
			c.runOnClient(x -> {
				LightSettings s = NitrogeniumConfig.get().shaders;
				s.apply(LightSettings.Preset.HIGH);
				s.enabled = true;
			});
			c.waitTicks(200);
			c.takeScreenshot("06-shaders");
			c.runOnClient(x -> {
				NitrogeniumConfig.get().shaders.enabled = false;
				NitrogeniumConfig.get().farDistance = 32;
				x.options.renderDistance().set(2);
			});
			server.runCommand("execute as @a at @s run tp @s 0.5 165 90 180 12");
			c.waitTicks(400);
			c.takeScreenshot("07-far");
		}
	}
}
