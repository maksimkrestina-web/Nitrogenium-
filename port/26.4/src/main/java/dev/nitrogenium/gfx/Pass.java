package dev.nitrogenium.gfx;

import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import net.minecraft.client.renderer.RenderPassLayouts;
import java.util.Optional;
import org.joml.Vector4f;
import org.joml.Vector4fc;

import java.util.OptionalDouble;

/** Drawing into a picture, from {@link #into} to {@link #close}. While it lasts nothing may be written to the card. */
public final class Pass implements AutoCloseable {
	/** How a picture is read: its points; softly between them; softly and from its smaller copies; as the game reads its blocks. */
	public enum Read { POINT, SOFT, SMALL, BLOCKS }

	private static final Vector4fc NOTHING = new Vector4f(0f, 0f, 0f, 0f);
	private static GpuBuffer indices;
	private static IndexType type;
	private static GpuSampler blocks;

	private final RenderPass pass;

	private Pass(RenderPass pass) {
		this.pass = pass;
	}

	/** How the game reads the textures of its blocks in this frame. */
	public static void blocks(GpuSampler s) {
		blocks = s;
	}

	/** Quads the list of their corners is long enough for. Land in the distance has fields of hundreds of thousands, and a list that has to be made anew for them holds the frame up. */
	private static final int MOST = 65536;

	/** Before a pass: it will draw quads. */
	public static void quads() {
		var all = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
		indices = all.getBuffer(MOST * 6);
		type = all.type();
	}

	/**
	 * @param empty the picture is emptied first
	 * @param depth may be null; {@code far}: it is emptied first
	 */
	public static Pass into(String name, Pic color, boolean empty, Pic depth, boolean far) {
		var c = RenderSystem.getDevice().createCommandEncoder();
		Optional<Vector4fc> clear = empty ? Optional.of(NOTHING) : Optional.empty();
		return new Pass(depth == null ? c.createRenderPass(() -> "nitrogenium " + name, RenderPassLayouts.COLOR_ONLY, color.view, clear)
				: c.createRenderPass(() -> "nitrogenium " + name, RenderPassLayouts.COLOR_DEPTH, color.view, clear, depth.view, far ? OptionalDouble.of(0.0) : OptionalDouble.empty()));
	}

	/** What follows is drawn so. */
	public void paint(Paint p) {
		pass.setPipeline(p.compiled());
		if (indices != null) pass.setIndexBuffer(indices, type);
	}

	public void numbers(String name, Buf b, int from, int size) {
		pass.setUniform(name, b.buffer.slice(from, size));
	}

	/** The numbers of the game's air under the name "Fog". */
	public void air() {
		pass.setUniform("Fog", RenderSystem.getShaderFog());
	}

	public void picture(String name, Pic p, Read how) {
		var all = RenderSystem.getSamplerCache();
		pass.setUniform(name, p.view, how == Read.BLOCKS && blocks != null ? blocks : how == Read.POINT ? all.getClampToEdge(FilterMode.NEAREST) : all.getClampToEdge(FilterMode.LINEAR, how != Read.SOFT));
	}

	public void shapes(Buf b) {
		pass.setVertexBuffer(0, b.buffer.slice());
	}

	public void draw(int quad, int quads) {
		for (int m; quads > 0; quads -= m, quad += m) {
			m = Math.min(quads, MOST);
			boolean first = quad + m <= MOST;
			pass.drawIndexed(m * 6, 1, first ? quad * 6 : 0, first ? 0 : quad * 4, 0);
		}
	}

	/** One triangle over everything. */
	public void all() {
		pass.draw(3, 1, 0, 0);
	}

	@Override
	public void close() {
		pass.close();
	}
}
