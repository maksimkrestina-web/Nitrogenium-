package dev.nitrogenium.gen;

import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.SingleValuePalette;
import org.jspecify.annotations.Nullable;

/**
 * The biome of a block in chunks that are being made is that of one of the eight points around it, and three numbers are
 * rolled for each of them to find out which. Where all eight are of one biome there is nothing to find out, and mostly a
 * whole section has no other.
 */
public final class Zone {
	private Zone() {
	}

	/** x, y, z: the lowest of the eight points, in steps of four blocks. Null: they differ, or lie too far away. */
	@Nullable
	public static Holder<Biome> one(WorldGenRegion r, int x, int y, int z) {
		int mx = r.getCenter().getMinBlockX() >> 4, mz = r.getCenter().getMinBlockZ() >> 4;
		int ca = x >> 2, cb = x + 1 >> 2, da = z >> 2, db = z + 1 >> 2;
		if (ca < mx - 1 || cb > mx + 1 || da < mz - 1 || db > mz + 1) return null;
		int low = r.getMinY() >> 2, high = low + (r.getHeight() >> 2) - 1;
		int ya = Math.max(low, Math.min(y, high)), yb = Math.max(low, Math.min(y + 1, high));
		Holder<Biome> b = null;
		for (int c = ca; c <= cb; c++) {
			for (int d = da; d <= db; d++) {
				ChunkAccess chunk = r.getChunk(c, d);
				LevelChunkSection[] all = chunk.getSections();
				for (int s = ya >> 2; s <= yb >> 2; s++) {
					if (!(all[s - (low >> 2)].getBiomes() instanceof PalettedContainer<Holder<Biome>> p)) return null;
					if (p.data.palette() instanceof SingleValuePalette<Holder<Biome>> one) {
						Holder<Biome> h = one.valueFor(0);
						if (b == null) b = h;
						else if (b != h) return null;
						continue;
					}
					for (int px = Math.max(x, c << 2), ex = Math.min(x + 1, (c << 2) + 3); px <= ex; px++) {
						for (int pz = Math.max(z, d << 2), ez = Math.min(z + 1, (d << 2) + 3); pz <= ez; pz++) {
							for (int py = Math.max(ya, s << 2), ey = Math.min(yb, (s << 2) + 3); py <= ey; py++) {
								Holder<Biome> h = p.get(px & 3, py & 3, pz & 3);
								if (b == null) b = h;
								else if (b != h) return null;
							}
						}
					}
				}
			}
		}
		return b;
	}
}
