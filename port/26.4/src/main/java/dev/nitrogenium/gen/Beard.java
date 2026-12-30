package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;

/**
 * The ground that is drawn up to buildings and cut away around them. A village has dozens of houses and paths, and the
 * game weighs all of them for every block of the chunk; a cell only has to know the few that reach it.
 */
final class Beard {
	private static final int REACH = 12;
	/** The fields of the game's own list, if some mod has given it more of them: there may be other buildings in those. */
	private static final Field[] FIELDS = fields(3);
	private final Beardifier source;
	/** there is more in it than the lists say */
	private final boolean whole;

	private Beard(Beardifier source, boolean whole) {
		this.source = source;
		this.whole = whole;
	}

	/** null: no buildings near. */
	static Beard of(Beardifier b) {
		if (b != null && more(b)) return new Beard(b, true);
		return b == null || b.affectedBox == null || b.pieces.isEmpty() && b.junctions.isEmpty() ? null : new Beard(b, false);
	}

	private static Field[] fields(int own) {
		List<Field> l = new ArrayList<>();
		for (Field f : Beardifier.class.getDeclaredFields()) if (!Modifier.isStatic(f.getModifiers())) l.add(f);
		if (l.size() <= own) return new Field[0];
		for (Field f : l) f.setAccessible(true);
		return l.toArray(new Field[0]);
	}

	/** Whether another mod knows of buildings that are not in the game's two lists. */
	private static boolean more(Beardifier b) {
		try {
			for (Field f : FIELDS) {
				Object v = f.get(b);
				if (v == null || v == b.pieces || v == b.junctions || v instanceof BoundingBox || v instanceof Collection<?> c && c.isEmpty() || v instanceof Iterator<?> i && !i.hasNext()) continue;
				return true;
			}
			return false;
		} catch (IllegalAccessException e) {
			return true;
		}
	}

	/** What reaches a cell; null if nothing does. */
	Beardifier in(Cell c) {
		return in(c.x, c.y, c.z, c.w, c.h);
	}

	/** What reaches a column at some height or other. */
	Beardifier in(int x, int z) {
		return in(x, -(1 << 24), z, 1, 1 << 25);
	}

	private Beardifier in(int x, int y, int z, int w, int h) {
		if (whole) return source;
		List<Beardifier.Rigid> p = null;
		for (int i = 0; i < source.pieces.size(); i++) {
			Beardifier.Rigid r = source.pieces.get(i);
			BoundingBox b = r.box();
			int floor = b.minY() + r.groundLevelDelta();
			if (!near(b.minX(), b.maxX(), x, w) || !near(b.minZ(), b.maxZ(), z, w) || !near(Math.min(floor, b.minY()), Math.max(floor, b.maxY()), y, h)) continue;
			if (p == null) p = new ArrayList<>(4);
			p.add(r);
		}
		List<JigsawJunction> j = null;
		for (int i = 0; i < source.junctions.size(); i++) {
			JigsawJunction q = source.junctions.get(i);
			if (!near(q.getSourceX(), q.getSourceX(), x, w) || !near(q.getSourceZ(), q.getSourceZ(), z, w) || !near(q.getSourceGroundY(), q.getSourceGroundY(), y, h)) continue;
			if (j == null) j = new ArrayList<>(4);
			j.add(q);
		}
		return p == null && j == null ? null : new Beardifier(p == null ? List.of() : p, j == null ? List.of() : j, source.affectedBox);
	}

	private static boolean near(int from, int to, int at, int size) {
		return at + size > from - REACH && at <= to + REACH;
	}
}
