package dev.nitrogenium.gen;

import com.mojang.datafixers.util.Pair;
import dev.nitrogenium.Nitrogenium;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.Random;

/**
 * Some mods put biomes of their own between those of the game. Then its list of climates is not the whole truth, and the
 * game has to be asked with everything that has been added to it. Known ones are looked for by name; any other shows when
 * some places all over the world are asked about in both ways.
 */
final class Trust {
	private static final boolean OTHERS = FabricLoader.getInstance().isModLoaded("terrablender") || FabricLoader.getInstance().isModLoaded("biolith");
	private static final int TRIES = 1000, MOST = 8;

	private record Answer(WeakReference<MultiNoiseBiomeSource> to, boolean good) {
	}

	private final Engine engine;
	private volatile Answer[] answers = new Answer[0];
	private Thread busy;

	Trust(Engine engine) {
		this.engine = engine;
	}

	/** Whether the biomes of this source are what its list says. */
	boolean of(MultiNoiseBiomeSource s) {
		if (OTHERS) return false;
		for (Answer a : answers) if (a.to.refersTo(s)) return a.good;
		return ask(s);
	}

	private synchronized boolean ask(MultiNoiseBiomeSource s) {
		// the question comes back through the game while it is being answered
		if (busy == Thread.currentThread()) return false;
		for (Answer a : answers) if (a.to.refersTo(s)) return a.good;
		// a world has one source; whoever makes new ones all the time gets the game's own answers
		if (answers.length == MOST) return false;
		boolean good;
		busy = Thread.currentThread();
		try {
			good = compare(s);
		} finally {
			busy = null;
		}
		if (!good) Nitrogenium.LOGGER.info("[Nitrogenium] Another mod has a say in the biomes: they are left to the game");
		Answer[] all = Arrays.copyOf(answers, answers.length + 1);
		all[answers.length] = new Answer(new WeakReference<>(s), good);
		answers = all;
		return good;
	}

	private boolean compare(MultiNoiseBiomeSource s) {
		Climates<Holder<Biome>> c = Climates.flat(((Climates.Source) s).nitrogenium$parameters());
		if (c == null) return false;
		Random r = new Random(engine.hashCode());
		Climate.Sampler sampler = engine.random.createClimateSampler(SamplerContext.EMPTY_UNCACHED);
		var game = s.createResolver(sampler);
		for (int i = 0; i < TRIES; i++) {
			int x = r.nextInt(40000) - 20000, y = r.nextInt(96) - 16, z = r.nextInt(40000) - 20000;
			Holder<Biome> theirs = game.getNoiseBiome(x, y, z), ours = c.find(engine, x, y, z);
			if (theirs != ours && !asNear(s, sampler.sample(x, y, z), theirs, ours)) return false;
		}
		return true;
	}

	/** Two biomes of the list can be equally near to a climate; then it depends on the place before which one it is. */
	private static boolean asNear(MultiNoiseBiomeSource s, Climate.TargetPoint at, Holder<Biome> a, Holder<Biome> b) {
		long da = Long.MAX_VALUE, db = Long.MAX_VALUE;
		for (Pair<Climate.ParameterPoint, Holder<Biome>> p : ((Climates.Source) s).nitrogenium$parameters().values()) {
			if (p.getSecond() == a) da = Math.min(da, p.getFirst().fitness(at));
			if (p.getSecond() == b) db = Math.min(db, p.getFirst().fitness(at));
		}
		return da == db;
	}
}
