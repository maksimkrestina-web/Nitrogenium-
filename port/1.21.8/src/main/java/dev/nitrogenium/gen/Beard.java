package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectListIterator;

import java.util.ArrayList;
import java.util.List;

/**
 * The ground that is drawn up to buildings and cut away around them. A village has dozens of houses and paths, and the
 * game weighs all of them for every block of the chunk; a cell only has to know the few that reach it.
 */
public final class Beard {
	private static final int REACH = 12;
	private final DensityFunctions.BeardifierOrMarker source;
	private final List<Beardifier.Rigid> pieces;
	private final List<JigsawJunction> junctions;

	private Beard(DensityFunctions.BeardifierOrMarker source, List<Beardifier.Rigid> pieces, List<JigsawJunction> junctions) {
		this.source = source;
		this.pieces = pieces;
		this.junctions = junctions;
	}

	/** null: no buildings near. */
	public static Beard of(DensityFunctions.BeardifierOrMarker b) {
		if (b == DensityFunctions.BeardifierMarker.INSTANCE) return null;
		if (b.getClass() != Beardifier.class) return new Beard(b, null, null);
		Beardifier k = (Beardifier) b;
		List<Beardifier.Rigid> pieces = all(k.pieceIterator);
		List<JigsawJunction> junctions = all(k.junctionIterator);
		return pieces.isEmpty() && junctions.isEmpty() ? null : new Beard(b, pieces, junctions);
	}

	/** What is left of the walk, which is all of it between two questions. */
	private static <T> List<T> all(ObjectListIterator<T> i) {
		List<T> l = new ArrayList<>();
		while (i.hasNext()) l.add(i.next());
		i.back(Integer.MAX_VALUE);
		return l;
	}

	/** What reaches a cell; null if nothing does. */
	DensityFunction in(Cell c) {
		if (pieces == null) return source;
		List<Beardifier.Rigid> p = null;
		for (int i = 0; i < pieces.size(); i++) {
			Beardifier.Rigid r = pieces.get(i);
			BoundingBox b = r.box();
			int floor = b.minY() + r.groundLevelDelta();
			if (!near(b.minX(), b.maxX(), c.x, c.w) || !near(b.minZ(), b.maxZ(), c.z, c.w) || !near(Math.min(floor, b.minY()), Math.max(floor, b.maxY()), c.y, c.h)) continue;
			if (p == null) p = new ArrayList<>(4);
			p.add(r);
		}
		List<JigsawJunction> j = null;
		for (int i = 0; i < junctions.size(); i++) {
			JigsawJunction q = junctions.get(i);
			if (!near(q.getSourceX(), q.getSourceX(), c.x, c.w) || !near(q.getSourceZ(), q.getSourceZ(), c.z, c.w) || !near(q.getSourceGroundY(), q.getSourceGroundY(), c.y, c.h)) continue;
			if (j == null) j = new ArrayList<>(4);
			j.add(q);
		}
		return p == null && j == null ? null : new Beardifier(new ObjectArrayList<>(p == null ? List.<Beardifier.Rigid>of() : p).iterator(), new ObjectArrayList<>(j == null ? List.<JigsawJunction>of() : j).iterator());
	}

	private static boolean near(int from, int to, int at, int size) {
		return at + size > from - REACH && at <= to + REACH;
	}
}
