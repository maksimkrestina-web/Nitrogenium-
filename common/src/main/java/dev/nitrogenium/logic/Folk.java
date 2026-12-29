package dev.nitrogenium.logic;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.LevelEntityGetterAdapter;
import net.minecraft.world.phys.AABB;

import java.util.Arrays;

/**
 * The bodies of one section of the world with their boxes in one row of numbers, in the order the game keeps them.
 * "Who is here?" then reads memory front to back and does not touch those who are not.
 */
public final class Folk {
	private static final EntityAccess[] NOBODY = new EntityAccess[0];
	private static final double[] NOTHING = new double[0];

	/** Implemented by the game's store of sections. */
	public interface Town {
		/** Bodies in the whole store that others can run into. */
		int nitrogenium$hard();

		void nitrogenium$hard(int more);

		boolean nitrogenium$hardIn(double minX, double minY, double minZ, double maxX, double maxY, double maxZ);

		/** A body with these {@link Kinds} came (1) or went (-1). */
		void nitrogenium$kinds(long mask, int more);
	}

	public EntityAccess[] who = NOBODY;
	public double[] box = NOTHING;
	public int size;
	/** How many others can run into. */
	public int hard;
	/** Something is stored here that is not known in full; the game's own lists answer. */
	public boolean foreign;
	public Town town;
	/** Which {@link Kinds} are here; a few too many after somebody has left. */
	private long kinds;
	private int version = -1;
	private int left;

	public void add(EntityAccess e) {
		if (size == who.length) {
			int n = Math.max(4, size + (size >> 1));
			who = Arrays.copyOf(who, n);
			box = Arrays.copyOf(box, n * 6);
		}
		int at = size++;
		who[at] = e;
		long mask = Kinds.mask(e.getClass());
		kinds |= mask;
		if (town != null) town.nitrogenium$kinds(mask, 1);
		put(at, e.getBoundingBox());
		if (e instanceof Entity body) {
			Resident r = (Resident) body;
			if (r.nitrogenium$home() != null) r.nitrogenium$home().foreign = true;
			r.nitrogenium$settle(this, at);
			if ((r.nitrogenium$kin() & Kin.HARD) != 0) count(1);
		} else {
			foreign = true;
		}
	}

	public void remove(EntityAccess e) {
		int at = -1;
		if (e instanceof Entity body && ((Resident) body).nitrogenium$home() == this) at = ((Resident) body).nitrogenium$place();
		if (at < 0 || at >= size || who[at] != e) {
			at = 0;
			while (at < size && who[at] != e) at++;
			if (at == size) {
				foreign = true;
				return;
			}
		}
		size--;
		int rest = size - at;
		if (rest > 0) {
			System.arraycopy(who, at + 1, who, at, rest);
			System.arraycopy(box, at * 6 + 6, box, at * 6, rest * 6);
			for (int i = at; i < size; i++) {
				if (who[i] instanceof Entity body && ((Resident) body).nitrogenium$home() == this) ((Resident) body).nitrogenium$settle(this, i);
			}
		}
		who[size] = null;
		if (++left > 8) version = -1;
		if (town != null) town.nitrogenium$kinds(Kinds.mask(e.getClass()), -1);
		if (e instanceof Entity body) {
			Resident r = (Resident) body;
			if (r.nitrogenium$home() == this) r.nitrogenium$settle(null, -1);
			if ((r.nitrogenium$kin() & Kin.HARD) != 0) count(-1);
		}
		if (size == 0) {
			who = NOBODY;
			box = NOTHING;
			foreign = false;
		}
	}

	private void count(int more) {
		hard += more;
		if (town != null) town.nitrogenium$hard(more);
	}

	/** False when nobody here is of a class, by its number. */
	public boolean may(int kind) {
		if (kind < 0) return true;
		if (version != Kinds.version) {
			version = Kinds.version;
			left = 0;
			long k = 0;
			for (int i = 0; i < size; i++) k |= Kinds.mask(who[i].getClass());
			kinds = k;
		}
		return (kinds >>> kind & 1L) != 0L;
	}

	/** A body of this section has a new box. */
	public void put(int at, AABB b) {
		int p = at * 6;
		double[] to = box;
		to[p] = b.minX;
		to[p + 1] = b.minY;
		to[p + 2] = b.minZ;
		to[p + 3] = b.maxX;
		to[p + 4] = b.maxY;
		to[p + 5] = b.maxZ;
	}

	/** Whether somebody one could run into may be near the box. */
	public static boolean hard(Level level, double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		if (!(level.getEntities() instanceof LevelEntityGetterAdapter<?> g)) return true;
		Town t = (Town) g.sectionStorage;
		return t.nitrogenium$hard() != 0 && t.nitrogenium$hardIn(minX, minY, minZ, maxX, maxY, maxZ);
	}
}
