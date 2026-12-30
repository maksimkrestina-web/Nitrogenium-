package dev.nitrogenium.gen;

import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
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
public final class Beard {
	private static final int REACH = 12;
	/** The fields of the game's own list, if some mod has given it more of them: there may be other buildings in those. */
	private static final Field[] FIELDS = fields(3);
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
		if (more(k, k.pieces, k.junctions)) return new Beard(b, null, null);
		return k.affectedBox == null || k.pieces.isEmpty() && k.junctions.isEmpty() ? null : new Beard(b, k.pieces, k.junctions);
	}

	private static Field[] fields(int own) {
		List<Field> l = new ArrayList<>();
		for (Field f : Beardifier.class.getDeclaredFields()) if (!Modifier.isStatic(f.getModifiers())) l.add(f);
		if (l.size() <= own) return new Field[0];
		for (Field f : l) f.setAccessible(true);
		return l.toArray(new Field[0]);
	}

	/** Whether another mod knows of buildings that are not in the game's two lists. */
	private static boolean more(Beardifier b, Object pieces, Object junctions) {
		try {
			for (Field f : FIELDS) {
				Object v = f.get(b);
				if (v == null || v == pieces || v == junctions || v instanceof BoundingBox || v instanceof Collection<?> c && c.isEmpty() || v instanceof Iterator<?> i && !i.hasNext()) continue;
				return true;
			}
			return false;
		} catch (IllegalAccessException e) {
			return true;
		}
	}

	/** What reaches a cell; null if nothing does. */
	DensityFunction in(Cell c) {
		return in(c.x, c.y, c.z, c.w, c.h);
	}

	/** What reaches a column at some height or other. */
	DensityFunction in(int x, int z) {
		return in(x, -(1 << 24), z, 1, 1 << 25);
	}

	private DensityFunction in(int x, int y, int z, int w, int h) {
		if (pieces == null) return source;
		List<Beardifier.Rigid> p = null;
		for (int i = 0; i < pieces.size(); i++) {
			Beardifier.Rigid r = pieces.get(i);
			BoundingBox b = r.box();
			int floor = b.minY() + r.groundLevelDelta();
			if (!near(b.minX(), b.maxX(), x, w) || !near(b.minZ(), b.maxZ(), z, w) || !near(Math.min(floor, b.minY()), Math.max(floor, b.maxY()), y, h)) continue;
			if (p == null) p = new ArrayList<>(4);
			p.add(r);
		}
		List<JigsawJunction> j = null;
		for (int i = 0; i < junctions.size(); i++) {
			JigsawJunction q = junctions.get(i);
			if (!near(q.getSourceX(), q.getSourceX(), x, w) || !near(q.getSourceZ(), q.getSourceZ(), z, w) || !near(q.getSourceGroundY(), q.getSourceGroundY(), y, h)) continue;
			if (j == null) j = new ArrayList<>(4);
			j.add(q);
		}
		return p == null && j == null ? null : new Beardifier(p == null ? List.of() : p, j == null ? List.of() : j, ((Beardifier) source).affectedBox);
	}

	private static boolean near(int from, int to, int at, int size) {
		return at + size > from - REACH && at <= to + REACH;
	}
}
