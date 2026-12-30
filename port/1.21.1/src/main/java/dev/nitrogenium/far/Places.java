package dev.nitrogenium.far;

import dev.nitrogenium.Nitrogenium;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Which world of a server this is. Behind one address there can be many, a lobby, an arena, the land where people live, and all of
 * them call themselves by the same name; the land of one must not stand in the distance of another. Two things tell them apart: the
 * number the game mixes its biomes with, which comes from the seed, and the land itself. The first world keeps the plain name, so what was
 * remembered before is found again; the others have their number behind it.
 */
final class Places {
	/** Next to the fields: the number of the world they belong to. */
	private static final String MARK = "world.txt";
	private static final int[] AT = {3, 3, 12, 4, 8, 8, 4, 12, 13, 13};
	private static final int MOST = 12, ENOUGH = 14 * AT.length / 2;
	private static final long PATIENCE = 4_000;

	private final Path plain;
	private final String number;
	private final long since = System.currentTimeMillis();
	private boolean asked;

	Places(Path plain, long seed) {
		this.plain = plain;
		number = Long.toHexString(seed);
	}

	/** Where a place is and how high its ground, three numbers each. */
	private static int[] look(ClientLevel level, int cx, int cz, int radius) {
		int[] out = new int[(2 * radius + 1) * (2 * radius + 1) * AT.length / 2 * 3];
		int n = 0;
		for (int z = -radius; z <= radius; z++) {
			for (int x = -radius; x <= radius; x++) {
				if (!level.getChunkSource().hasChunk(cx + x, cz + z)) continue;
				LevelChunk c = level.getChunk(cx + x, cz + z);
				for (int i = 0; i < AT.length; i += 2) {
					int h = c.getHeight(Heightmap.Types.WORLD_SURFACE, AT[i], AT[i + 1]);
					if (h < level.getMinBuildHeight()) continue;
					out[n++] = (cx + x << 4) + AT[i];
					out[n++] = (cz + z << 4) + AT[i + 1];
					out[n++] = h + 1;
				}
			}
		}
		return java.util.Arrays.copyOf(out, n);
	}

	/** What is to be compared, or null as long as too little of the world is there. Once. Client thread. */
	int[] ready(ClientLevel level, int cx, int cz) {
		if (asked) return null;
		boolean first = !Files.isDirectory(plain) && others().isEmpty();
		int[] seen = first ? new int[0] : look(level, cx, cz, 5);
		if (!first && seen.length < ENOUGH * 3 && (System.currentTimeMillis() - since < PATIENCE || seen.length == 0)) return null;
		asked = true;
		return seen;
	}

	private List<Path> others() {
		List<Path> l = new ArrayList<>();
		if (!Files.isDirectory(plain.getParent())) return l;
		try (var d = Files.newDirectoryStream(plain.getParent(), plain.getFileName() + "@*")) {
			d.forEach(l::add);
		} catch (IOException e) {
			Nitrogenium.LOGGER.warn("[Nitrogenium] The worlds of this server cannot be listed: {}", e.toString());
		}
		return l;
	}

	private static long touched(Path p) {
		try {
			return Files.getLastModifiedTime(p).toMillis();
		} catch (IOException e) {
			return 0;
		}
	}

	private String owner(Path p) {
		if (!p.equals(plain)) {
			String n = p.getFileName().toString();
			n = n.substring(n.indexOf('@') + 1);
			return n.indexOf('-') < 0 ? n : n.substring(0, n.indexOf('-'));
		}
		try {
			return Files.exists(p.resolve(MARK)) ? Files.readString(p.resolve(MARK)).trim() : number; // from before worlds were told apart
		} catch (IOException e) {
			return "";
		}
	}

	/** The store of the world that was looked at. On the thread that remembers. */
	Store open(int[] seen, int kept) {
		List<Path> all = new ArrayList<>();
		if (Files.isDirectory(plain)) all.add(plain);
		List<Path> more = others();
		more.sort(Comparator.comparingLong(Places::touched).reversed());
		all.addAll(more);
		// those with the same number first
		all.sort(Comparator.comparing((Path p) -> !owner(p).equals(number)));
		int n = Math.min(MOST, all.size());
		int[] known = new int[n], same = new int[n];
		boolean[] own = new boolean[n];
		for (int i = 0; i < n; i++) {
			own[i] = owner(all.get(i)).equals(number);
			try (Store s = new Store(all.get(i), 64)) {
				for (int k = 0; k < seen.length; k += 3) {
					int x = seen[k], z = seen[k + 1], h = s.get(0, x >> 6, z >> 6).height(x & 63, z & 63, Integer.MIN_VALUE);
					if (h == Integer.MIN_VALUE) continue;
					known[i]++;
					if (Math.abs(h - seen[k + 2]) <= 2) same[i]++;
				}
			}
		}
		int take = choose(known, same, own, varied(seen));
		Path folder = take >= 0 ? all.get(take) : all.isEmpty() ? plain : free();
		if (take >= 0 || !all.isEmpty()) Nitrogenium.LOGGER.info("[Nitrogenium] World {} of this server: {}{}", number, folder.getFileName(), take < 0 ? ", new" : " (" + same[take] + " of " + known[take] + " known places are the same)");
		if (folder.equals(plain) && !Files.exists(plain.resolve(MARK))) {
			try {
				Files.createDirectories(plain);
				Files.writeString(plain.resolve(MARK), number);
			} catch (IOException e) {
				Nitrogenium.LOGGER.warn("[Nitrogenium] {} cannot be written: {}", plain, e.toString());
			}
		}
		this.folder = folder;
		return new Store(folder, kept);
	}

	/** Set by {@link #open}. */
	Path folder;

	private Path free() {
		for (int i = 1; ; i++) {
			Path p = plain.resolveSibling(plain.getFileName() + "@" + number + (i == 1 ? "" : "-" + i));
			if (!Files.exists(p) || i > 99) return p;
		}
	}

	/** Whether the land has a shape one could recognise. */
	private static boolean varied(int[] seen) {
		int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
		var heights = new java.util.HashSet<Integer>();
		for (int k = 2; k < seen.length; k += 3) {
			low = Math.min(low, seen[k]);
			high = Math.max(high, seen[k]);
			heights.add(seen[k]);
		}
		return heights.size() >= 5 && high - low >= 5;
	}

	/**
	 * @param known places both know, {@code same}: of these how many are alike; {@code own}: the world's number is the same, those first
	 * @return which one it is, -1: none of them
	 */
	static int choose(int[] known, int[] same, boolean[] own, boolean varied) {
		int best = -1;
		for (int i = 0; i < known.length; i++) {
			// some servers send another number every time: then only the land itself can say it, and it has to say it clearly
			boolean is = own[i] ? known[i] >= 10 && same[i] >= known[i] * 0.6 : varied && known[i] >= 30 && same[i] >= known[i] * 0.9;
			if (is && (best < 0 || own[i] && !own[best] || own[i] == own[best] && same[i] > same[best])) best = i;
		}
		if (best >= 0) return best;
		// the number is right and nothing speaks against it: another part of the same world
		for (int i = 0; i < known.length; i++) if (own[i] && known[i] < 10) return i;
		return -1;
	}
}
