package dev.nitrogenium.gfx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL32;

import java.nio.ByteBuffer;
import java.util.function.Consumer;

/**
 * A picture of any size that takes the place of the window while the world is drawn, and that can be read back without waiting for
 * the card.
 */
public final class Canvas implements AutoCloseable {
	/** So many pictures can be on their way back at once. */
	private static final int WAYS = 3;

	public final int width, height;
	private final TextureTarget target;
	private final int[] back = new int[WAYS];
	private final long[] fence = new long[WAYS];
	@SuppressWarnings("unchecked")
	private final Consumer<ByteBuffer>[] busy = new Consumer[WAYS];
	private final ResourceLocation name;
	private int windowWidth, windowHeight;
	private double windowScale;
	private boolean closed;

	public Canvas(ResourceLocation name, int width, int height) {
		this.name = name;
		this.width = width;
		this.height = height;
		target = new TextureTarget(width, height, true, Minecraft.ON_OSX);
		target.setClearColor(0f, 0f, 0f, 1f);
		for (int i = 0; i < WAYS; i++) {
			back[i] = GL15.glGenBuffers();
			GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, back[i]);
			GL15.glBufferData(GL21.GL_PIXEL_PACK_BUFFER, (long) width * height * 4, GL15.GL_STREAM_READ);
		}
		GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
		Minecraft.getInstance().getTextureManager().register(name, new Shown(target.getColorTextureId()));
	}

	public RenderTarget target() {
		return target;
	}

	/** The game takes the window for as large as this picture from now on. */
	public void begin(Minecraft client) {
		var w = client.getWindow();
		windowWidth = w.getWidth();
		windowHeight = w.getHeight();
		w.setWidth(width);
		w.setHeight(height);
		target.clear(Minecraft.ON_OSX);
		target.bindWrite(true);
	}

	public void end(Minecraft client) {
		client.getWindow().setWidth(windowWidth);
		client.getWindow().setHeight(windowHeight);
		client.getMainRenderTarget().bindWrite(true);
	}

	/** The interface is made for this picture too: as large on it as it is on the window. After {@link #begin}. */
	public void gui(Minecraft client) {
		var w = client.getWindow();
		windowScale = w.getGuiScale();
		int scale = Math.round((float) windowScale * Math.min((float) height / windowHeight, (float) width / Math.min(windowWidth, windowHeight * 4 / 3)));
		w.setGuiScale(Math.max(1, Math.min(scale, width / 200)));
	}

	/** After {@link #end}. */
	public void noGui(Minecraft client) {
		client.getWindow().setGuiScale(windowScale);
	}

	/** Whether so many more pictures can be read back now. */
	public boolean free(int many) {
		look();
		for (var b : busy) if (b == null) many--;
		return many <= 0;
	}

	/** Nothing is on its way back. */
	public boolean quiet() {
		look();
		for (var b : busy) if (b != null) return false;
		return true;
	}

	/** Gives the picture as it is now, red, green, blue and one byte more, the lowest row first, in some frame after this one. */
	public void read(Consumer<ByteBuffer> then) {
		int i = 0;
		while (busy[i] != null) i++;
		int before = GlStateManager.getBoundFramebuffer();
		GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, target.frameBufferId);
		GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, back[i]);
		GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
		GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, 0);
		GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, 0);
		GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4);
		GL11.glReadPixels(0, 0, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 0L);
		GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
		GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, before);
		fence[i] = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
		busy[i] = then;
	}

	/** Hands on what has come back in the meantime. */
	private void look() {
		for (int i = 0; i < WAYS; i++) {
			if (busy[i] == null || GL32.glClientWaitSync(fence[i], GL32.GL_SYNC_FLUSH_COMMANDS_BIT, 0L) == GL32.GL_TIMEOUT_EXPIRED) continue;
			GL32.glDeleteSync(fence[i]);
			Consumer<ByteBuffer> then = busy[i];
			busy[i] = null;
			GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, back[i]);
			ByteBuffer data = GL30.glMapBufferRange(GL21.GL_PIXEL_PACK_BUFFER, 0L, (long) width * height * 4, GL30.GL_MAP_READ_BIT);
			if (data != null) {
				then.accept(data);
				GL15.glUnmapBuffer(GL21.GL_PIXEL_PACK_BUFFER);
			}
			GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
		}
	}

	@Override
	public void close() {
		if (closed) return;
		closed = true;
		Minecraft.getInstance().getTextureManager().release(name);
		target.destroyBuffers();
		for (int i = 0; i < WAYS; i++) {
			if (busy[i] != null) GL32.glDeleteSync(fence[i]);
			GL15.glDeleteBuffers(back[i]);
		}
	}

	/** For the interface; the picture itself belongs to the canvas. */
	private static final class Shown extends AbstractTexture {
		private Shown(int id) {
			this.id = id;
		}

		@Override
		public void load(ResourceManager files) {
			// it is drawn, not read
		}

		@Override
		public void releaseId() {
			id = -1;
		}

		@Override
		public void setFilter(boolean blur, boolean mipmap) {
			// as the game made it
		}
	}
}
