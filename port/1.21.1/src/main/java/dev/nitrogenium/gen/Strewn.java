package dev.nitrogenium.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.HeightmapPlacement;
import net.minecraft.world.level.levelgen.placement.InSquarePlacement;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.RandomOffsetPlacement;
import net.minecraft.world.level.levelgen.placement.RepeatingPlacement;

import java.util.List;

/**
 * Where trees, ores and flowers go. The game strings a stream of streams together for every one of them and pulls the
 * places through it one by one; these are the same steps in the same order, as calls.
 */
public final class Strewn {
	/** For tests: the game's own way. */
	public static boolean off;

	private final PlacementContext world;
	private final RandomSource random;
	private final List<PlacementModifier> steps;
	private final ConfiguredFeature<?, ?> what;
	private boolean any;

	private Strewn(PlacementContext world, RandomSource random, List<PlacementModifier> steps, ConfiguredFeature<?, ?> what) {
		this.world = world;
		this.random = random;
		this.steps = steps;
		this.what = what;
	}

	public static boolean place(PlacementContext world, RandomSource random, BlockPos at, List<PlacementModifier> steps, ConfiguredFeature<?, ?> what) {
		Strewn s = new Strewn(world, random, steps, what);
		s.step(0, at);
		return s.any;
	}

	private void step(int i, BlockPos at) {
		for (; i < steps.size(); i++) {
			PlacementModifier m = steps.get(i);
			if (m instanceof PlacementFilter f) {
				if (!f.shouldPlace(world, random, at)) return;
			} else if (m instanceof RepeatingPlacement r) {
				int n = r.count(random, at);
				if (n <= 0) return;
				for (int k = 1; k < n; k++) step(i + 1, at);
				// the last one goes on in this loop
			} else if (m.getClass() == InSquarePlacement.class) {
				int x = random.nextInt(16) + at.getX();
				int z = random.nextInt(16) + at.getZ();
				at = new BlockPos(x, at.getY(), z);
			} else if (m instanceof HeightRangePlacement h) {
				at = at.atY(h.height.sample(random, world));
			} else if (m instanceof HeightmapPlacement h) {
				int x = at.getX(), z = at.getZ();
				int y = world.getHeight(h.heightmap, x, z);
				if (y <= world.getMinBuildHeight()) return;
				at = new BlockPos(x, y, z);
			} else if (m instanceof RandomOffsetPlacement o) {
				int x = at.getX() + o.xzSpread.sample(random);
				int y = at.getY() + o.ySpread.sample(random);
				int z = at.getZ() + o.xzSpread.sample(random);
				at = new BlockPos(x, y, z);
			} else {
				int next = i + 1;
				m.getPositions(world, random, at).forEach(p -> step(next, p));
				return;
			}
		}
		if (what.place(world.getLevel(), world.generator(), random, at)) any = true;
	}
}
