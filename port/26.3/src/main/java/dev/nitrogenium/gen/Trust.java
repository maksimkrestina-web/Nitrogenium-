package dev.nitrogenium.gen;

import dev.nitrogenium.Nitrogenium;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

import java.util.Random;

/**
 * Some mods put biomes of their own between those of the game. Then its list of climates is not the whole truth, and the
 * game has to be asked with everything that has been added to it. Known ones are looked for by name; any other shows when
 * a few places of the world are asked about in both ways.
 */
final class Trust {
	private static final boolean OTHERS = FabricLoader.getInstance().isModLoaded("terrablender") || FabricLoader.getInstance().isModLoaded("biolith");
	private static final int TRIES = 96;
	private final Engine engine;
	private volatile MultiNoiseBiomeSource asked;
	private volatile boolean same;
	private Thread busy;

	Trust(Engine engine) {
		this.engine = engine;
	}

	/** Whether the biomes of this source are what its list says. */
	boolean of(MultiNoiseBiomeSource s) {
		if (asked == s) return same;
		synchronized (this) {
			// the question comes back through the game while it is being answered
			if (busy == Thread.currentThread()) return false;
			if (asked != s) {
				busy = Thread.currentThread();
				try {
					same = !OTHERS && compare(s);
				} finally {
					busy = null;
				}
				if (!same) Nitrogenium.LOGGER.info("[Nitrogenium] Another mod has a say in the biomes: they are left to the game");
				asked = s;
			}
			return same;
		}
	}

	private boolean compare(MultiNoiseBiomeSource s) {
		Climates<Holder<Biome>> c = Climates.flat(((Climates.Source) s).nitrogenium$parameters());
		if (c == null) return false;
		Random r = new Random(engine.hashCode());
		var game = s.createResolver(engine.random.createClimateSampler(SamplerContext.EMPTY_UNCACHED));
		int other = 0;
		for (int i = 0; i < TRIES; i++) {
			int x = r.nextInt(40000) - 20000, y = r.nextInt(96) - 16, z = r.nextInt(40000) - 20000;
			if (game.getNoiseBiome(x, y, z) != c.find(engine, x, y, z)) other++;
		}
		// two biomes can be equally near to a climate, but not twice in so few places
		return other < 2;
	}
}
