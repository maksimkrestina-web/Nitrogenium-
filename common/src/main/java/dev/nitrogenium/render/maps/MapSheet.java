package dev.nitrogenium.render.maps;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.nitrogenium.gfx.Pic;
import dev.nitrogenium.render.vertex.QuadWriter;
import dev.nitrogenium.util.Ui;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Maps in frames and in the hand: 64 of them lie side by side on one texture. The game keeps a texture for each of them, so
 * that a wall of a hundred maps is a hundred calls to the driver; from a sheet it is two. Render thread only.
 */
public final class MapSheet {
	/** Every map has a rim of one point that repeats its edge: nothing of its neighbour can shine in. */
	private static final int SIDE = 128, CELL = SIDE + 2, ACROSS = 8, SIZE = CELL * ACROSS;
	private static final float SPAN = (float) SIDE / SIZE;
	private static final List<MapSheet> SHEETS = new ArrayList<>();
	private static final Map<Object, Place> PLACES = new HashMap<>();
	private static int number;

	private final Pic picture = Pic.color("maps", SIZE, SIZE, 1);
	private final RenderType type;
	/** Cells in use, one bit each. */
	private long taken;

	private MapSheet() {
		Identifier name = Ui.id("maps/" + number++);
		picture.show(name, false);
		type = RenderTypes.text(name);
	}

	/** Where a map lies. */
	public static final class Place {
		private final MapSheet sheet;
		private final int cell;
		private final float u, v;

		private Place(MapSheet sheet, int cell) {
			this.sheet = sheet;
			this.cell = cell;
			u = (cell % ACROSS * CELL + 1F) / SIZE;
			v = (cell / ACROSS * CELL + 1F) / SIZE;
		}

		public RenderType type() {
			return sheet.type;
		}

		/** The sheet of paper, as the game puts it. */
		public void write(PoseStack.Pose pose, VertexConsumer out, int light) {
			out.addVertex(pose, 0F, 128F, -0.01F).setColor(-1).setUv(u, v + SPAN).setLight(light);
			out.addVertex(pose, 128F, 128F, -0.01F).setColor(-1).setUv(u + SPAN, v + SPAN).setLight(light);
			out.addVertex(pose, 128F, 0F, -0.01F).setColor(-1).setUv(u + SPAN, v).setLight(light);
			out.addVertex(pose, 0F, 0F, -0.01F).setColor(-1).setUv(u, v).setLight(light);
		}
	}

	/** Where the map with this name lies, or null. */
	public static Place at(Object map) {
		return QuadWriter.gamesWay ? null : PLACES.get(map);
	}

	/** A map was painted, for the first time or anew. */
	public static void paint(Object map, NativeImage image) {
		if (image == null || image.getWidth() != SIDE || image.getHeight() != SIDE) return;
		Place p = PLACES.get(map);
		if (p == null) PLACES.put(map, p = place());
		ByteBuffer points = MemoryUtil.memAlloc(CELL * CELL * 4);
		try {
			boolean little = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;
			for (int y = 0, i = 0; y < CELL; y++) {
				int from = Math.min(Math.max(y - 1, 0), SIDE - 1);
				for (int x = 0; x < CELL; x++, i += 4) {
					int c = Ui.get(image, Math.min(Math.max(x - 1, 0), SIDE - 1), from);
					// red, green, blue, how solid
					int rgba = c << 8 | c >>> 24;
					points.putInt(i, little ? Integer.reverseBytes(rgba) : rgba);
				}
			}
			p.sheet.picture.write(points, 0, p.cell % ACROSS * CELL, p.cell / ACROSS * CELL, CELL, CELL);
		} finally {
			MemoryUtil.memFree(points);
		}
	}

	/** The game lets a map go. */
	public static void drop(Object map) {
		Place p = PLACES.remove(map);
		if (p == null) return;
		MapSheet s = p.sheet;
		s.taken &= ~(1L << p.cell);
		if (s.taken != 0L) return;
		SHEETS.remove(s);
		s.picture.close();
	}

	private static Place place() {
		MapSheet sheet = null;
		for (MapSheet s : SHEETS) if (s.taken != -1L) sheet = s;
		if (sheet == null) SHEETS.add(sheet = new MapSheet());
		int cell = Long.numberOfTrailingZeros(~sheet.taken);
		sheet.taken |= 1L << cell;
		return new Place(sheet, cell);
	}
}
