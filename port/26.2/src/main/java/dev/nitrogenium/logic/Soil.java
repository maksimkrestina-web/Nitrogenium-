package dev.nitrogenium.logic;

import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Where in a chunk random ticks can meet something that grows. Three random places in every section of every chunk are
 * looked at in every tick, and nearly all of them are stone or air; one number per section, a bit for each cube of
 * 4×4×4 blocks, tells so without going there.
 */
public final class Soil {
	/** Implemented by the game's chunks. */
	public interface Holder {
		Soil nitrogenium$soil();
	}

	/** Implemented by the game's chunk sections. */
	public interface Patch {
		/** Tells the section whom to tell about its changes. */
		void nitrogenium$tell(Soil soil, int index);
	}

	private final LevelChunkSection[] sections;
	/** The sections as they were when the numbers below were made. */
	private final LevelChunkSection[] known;
	private final long[] cubes;
	/** A bit for every section with random ticks. */
	private long ticking;
	private boolean fresh;

	public Soil(LevelChunkSection[] sections) {
		this.sections = sections;
		this.known = new LevelChunkSection[sections.length];
		this.cubes = new long[sections.length];
	}

	/** The next section with random ticks from this one on, 64 when there is none. */
	public int next(int from) {
		if (!fresh) look();
		return from > 63 ? 64 : Long.numberOfTrailingZeros(ticking & -1L << from);
	}

	/** Somebody may have put another section in the place of one; that is looked for now and then. */
	public void check() {
		if (!fresh) return;
		for (int i = 0; i < known.length; i++) if (known[i] != sections[i]) fresh = false;
	}

	public long cubes(int section) {
		return cubes[section];
	}

	public static int cube(int x, int y, int z) {
		return y >> 2 << 4 | z >> 2 << 2 | x >> 2;
	}

	private void look() {
		fresh = true;
		ticking = 0;
		for (int i = 0; i < sections.length; i++) {
			LevelChunkSection s = sections[i];
			if (known[i] != s) {
				known[i] = s;
				((Patch) s).nitrogenium$tell(this, i);
			}
			cubes[i] = 0;
			if (!s.isRandomlyTicking()) continue;
			ticking |= 1L << i;
			long[] t = ((Ticking) s).nitrogenium$ticks();
			if (t != null) learn(i, t);
			// everything until it is known better
			else cubes[i] = -1L;
		}
	}

	/** The bits of a section are known now. */
	public void learn(int section, long[] ticks) {
		long c = 0;
		for (int i = 0; i < 64; i++) {
			long t = ticks[i];
			if (t == 0) continue;
			int y = i >> 2, z = (i & 3) << 2;
			// 64 bits: four rows of z, 16 of x
			for (int k = 0; k < 4; k++, t >>>= 16) {
				if ((t & 0xFFFF) == 0) continue;
				for (int x = 0; x < 4; x++) if ((t >> x * 4 & 15) != 0) c |= 1L << cube(x << 2, y, z + k);
			}
		}
		cubes[section] = c;
	}

	/** A block of a section has changed to one that ticks, or the counts of the section have. */
	public void changed(int section, int x, int y, int z, boolean ticks, boolean any) {
		if (ticks) cubes[section] |= 1L << cube(x, y, z);
		if (any) ticking |= 1L << section;
		else ticking &= ~(1L << section);
	}

	public void forget() {
		fresh = false;
	}
}
