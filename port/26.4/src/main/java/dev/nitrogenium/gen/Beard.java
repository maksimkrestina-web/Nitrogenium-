package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;

import java.util.ArrayList;
import java.util.List;

/**
 * The ground that is drawn up to buildings and cut away around them. A village has dozens of houses and paths, and the
 * game weighs all of them for every block of the chunk; a cell only has to know the few that reach it.
 */
final class Beard {
	private static final int REACH = 12;
	private final Beardifier source;

	private Beard(Beardifier source) {
		this.source = source;
	}

	/** null: no buildings near. */
	static Beard of(Beardifier b) {
		return b == null || b.affectedBox == null || b.pieces.isEmpty() && b.junctions.isEmpty() ? null : new Beard(b);
	}

	/** What reaches a cell; null if nothing does. */
	Beardifier in(Cell c) {
		List<Beardifier.Rigid> p = null;
		for (int i = 0; i < source.pieces.size(); i++) {
			Beardifier.Rigid r = source.pieces.get(i);
			BoundingBox b = r.box();
			int floor = b.minY() + r.groundLevelDelta();
			if (!near(b.minX(), b.maxX(), c.x, c.w) || !near(b.minZ(), b.maxZ(), c.z, c.w) || !near(Math.min(floor, b.minY()), Math.max(floor, b.maxY()), c.y, c.h)) continue;
			if (p == null) p = new ArrayList<>(4);
			p.add(r);
		}
		List<JigsawJunction> j = null;
		for (int i = 0; i < source.junctions.size(); i++) {
			JigsawJunction q = source.junctions.get(i);
			if (!near(q.getSourceX(), q.getSourceX(), c.x, c.w) || !near(q.getSourceZ(), q.getSourceZ(), c.z, c.w) || !near(q.getSourceGroundY(), q.getSourceGroundY(), c.y, c.h)) continue;
			if (j == null) j = new ArrayList<>(4);
			j.add(q);
		}
		return p == null && j == null ? null : new Beardifier(p == null ? List.of() : p, j == null ? List.of() : j, source.affectedBox);
	}

	private static boolean near(int from, int to, int at, int size) {
		return at + size > from - REACH && at <= to + REACH;
	}
}
