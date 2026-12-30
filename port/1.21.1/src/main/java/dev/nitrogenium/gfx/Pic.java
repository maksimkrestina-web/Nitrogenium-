package dev.nitrogenium.gfx;

import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;

/** A picture on the graphics card. */
public final class Pic implements AutoCloseable {
	final int id;
	private final int width, height;
	/** It belongs to the game. */
	private final boolean lent;
	private Shown shown;
	private ResourceLocation name;

	private Pic(int id, int width, int height, boolean lent) {
		this.id = id;
		this.width = width;
		this.height = height;
		this.lent = lent;
	}

	private static Pic make(int inside, int format, int type, int w, int h, int mips) {
		int id = GL11.glGenTextures();
		Gfx.bind(id);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_BASE_LEVEL, 0);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, mips - 1);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
		for (int i = 0; i < mips; i++) GL11.glTexImage2D(GL11.GL_TEXTURE_2D, i, inside, w >> i, h >> i, 0, format, type, (ByteBuffer) null);
		return new Pic(id, w, h, false);
	}

	/** Colours, with so many smaller copies (the picture itself is the first). */
	public static Pic color(String name, int w, int h, int mips) {
		return make(GL11.GL_RGBA8, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, w, h, mips);
	}

	public static Pic depth(String name, int w, int h) {
		return make(GL30.GL_DEPTH_COMPONENT32F, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, w, h, 1);
	}

	/** Of the same kind as the depth of the game's own pictures, so that it can be copied into this. */
	public static Pic gameDepth(String name, int w, int h) {
		return make(GL11.GL_DEPTH_COMPONENT, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, w, h, 1);
	}

	// ---- the game's own, asked for anew in every frame

	/** What the world is being drawn into. */
	public static Pic screen() {
		var t = Minecraft.getInstance().getMainRenderTarget();
		return new Pic(t.getColorTextureId(), t.width, t.height, true);
	}

	public static Pic screenDepth() {
		var t = Minecraft.getInstance().getMainRenderTarget();
		return new Pic(t.getDepthTextureId(), t.width, t.height, true);
	}

	/** What is seen where nothing is, if the game keeps it apart until everything solid is drawn: it does not in this version. */
	public static Pic behind() {
		return null;
	}

	/** The textures of all blocks. */
	public static Pic blocks() {
		return new Pic(Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getId(), 0, 0, true);
	}

	/** How bright lamps and sky make things: 16 by 16. */
	public static Pic light() {
		return new Pic(Minecraft.getInstance().gameRenderer.lightTexture().lightTexture.getId(), 16, 16, true);
	}

	// ----

	public int width() {
		return width;
	}

	public int height() {
		return height;
	}

	/** Its number for OpenGL. */
	public int gl() {
		return id;
	}

	/** Red, green, blue and how solid, one byte each. */
	public void write(ByteBuffer rgba, int mip, int x, int y, int w, int h) {
		Gfx.bind(id);
		Gfx.plainRows();
		GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, mip, x, y, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, rgba);
	}

	/** Becomes what is on the screen now; both have to be of the same size. */
	public void copyScreen() {
		var from = Minecraft.getInstance().getMainRenderTarget();
		GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.frameBufferId);
		Gfx.bind(id);
		GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
	}

	private static int out, in;

	/** Becomes the same as another depth of its size and kind. */
	public void copy(Pic from) {
		int before = GlStateManager.getBoundFramebuffer();
		if (out == 0) {
			out = GL30.glGenFramebuffers();
			in = GL30.glGenFramebuffers();
		}
		GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, out);
		GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, from.id, 0);
		GL11.glReadBuffer(GL11.GL_NONE);
		GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, in);
		GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, id, 0);
		GL20.glDrawBuffers(GL11.GL_NONE);
		GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
		GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, before);
	}

	private static final class Shown extends AbstractTexture {
		private final boolean smooth;

		private Shown(int id, boolean smooth) {
			this.id = id;
			this.smooth = smooth;
		}

		@Override
		public void load(ResourceManager files) {
			// it is drawn, not read
		}

		@Override
		public void releaseId() { // the picture belongs to somebody else
			id = -1;
		}

		@Override
		public void setFilter(boolean blur, boolean mipmap) {
			// always as soft as it was meant
			if (!smooth) super.setFilter(false, false);
		}
	}

	/** The interface can draw it under this name from now on. */
	public void show(ResourceLocation name) {
		show(name, true);
	}

	/** {@code smooth}: points run into each other when it is drawn larger. */
	public void show(ResourceLocation name, boolean smooth) {
		this.name = name;
		shown = new Shown(id, smooth);
		Minecraft.getInstance().getTextureManager().register(name, shown);
	}

	@Override
	public void close() {
		if (lent) return;
		if (shown != null) Minecraft.getInstance().getTextureManager().release(name);
		shown = null;
		GlStateManager._deleteTexture(id);
	}
}
