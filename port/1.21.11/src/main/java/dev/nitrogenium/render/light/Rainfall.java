package dev.nitrogenium.render.light;

import dev.nitrogenium.render.post.GlState;
import java.nio.FloatBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

/** What the weather has to know of the land: how high it stands around the player, so that nothing falls through a roof, and where it snows. */
final class Rainfall {
	static final int SIZE = 64;
	/** Rows that are read anew in every frame. */
	private static final int ROWS = 16;

	private static int texture, row;
	private static Object world;
	private static final float[] TYPE = new float[SIZE / 4 * SIZE / 4];
	private static final BlockPos.MutableBlockPos AT = new BlockPos.MutableBlockPos();
	/** Share of the land around that has snow, 0 to 1. */
	static float snowy;

	private Rainfall() {
	}

	/** The texture: a column of the world lies at its place modulo 64; r height of the first free block, g 0 nothing falls, 1 rain, 2 snow. */
	static int texture(Minecraft client, double x, double z) {
		boolean all = texture == 0 || world != client.level;
		if (texture == 0) {
			texture = GL11.glGenTextures();
			GlState.bindTex(3, texture);
			GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RG16F, SIZE, SIZE, 0, GL30.GL_RG, GL11.GL_FLOAT, (FloatBuffer) null);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
		}
		world = client.level;
		int cx = (int) Math.floor(x), cz = (int) Math.floor(z);
		for (int k = 0; k < (all ? SIZE / ROWS : 1); k++) {
			read(client, cx, cz);
			row = (row + ROWS) % SIZE;
		}
		if (all || row == 0) {
			int snow = 0;
			for (float t : TYPE) if (t > 1.5f) snow++;
			snowy = snow / (float) TYPE.length;
		}
		return texture;
	}

	private static void read(Minecraft client, int cx, int cz) {
		FloatBuffer data = MemoryUtil.memAllocFloat(SIZE * ROWS * 2);
		try {
			for (int j = row; j < row + ROWS; j++) {
				// of all columns with this place the one nearest to the player
				int z = cz + Math.floorMod(j - cz + SIZE / 2, SIZE) - SIZE / 2;
				for (int i = 0; i < SIZE; i++) {
					int x = cx + Math.floorMod(i - cx + SIZE / 2, SIZE) - SIZE / 2, y = client.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
					int t = (j >> 2) * (SIZE >> 2) + (i >> 2);
					if ((i & 3) == 0 && (j & 3) == 0) TYPE[t] = Lighting.falls(client, AT.set(x, y, z));
					data.put(y).put(TYPE[t]);
				}
			}
			data.flip();
			GlState.bindTex(3, texture);
			LightPasses.upload(() -> GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, row, SIZE, ROWS, GL30.GL_RG, GL11.GL_FLOAT, data));
		} finally {
			MemoryUtil.memFree(data);
		}
	}

	static void delete() {
		if (texture != 0) GL11.glDeleteTextures(texture);
		texture = 0;
	}
}
