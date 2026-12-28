package dev.nitrogenium.egg;

import dev.nitrogenium.Nitrogenium;
import dev.nitrogenium.gfx.Buf;
import dev.nitrogenium.gfx.Paint;
import dev.nitrogenium.gfx.Pass;
import dev.nitrogenium.gfx.Pic;
import dev.nitrogenium.render.light.Lighting;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

/**
 * Draws what {@link Cuprum} wants to be seen over the finished picture of the world. What stands in front of it is known from the
 * depth of the world and of the hand, which are kept aside when each of them is drawn. Nothing is kept or drawn while there is nothing.
 */
final class CuprumView {
	private static final int NUMBERS = 64 + 6 * 16;
	/** From a number in the depth buffer to its place between the near and the far end; where nothing is. */
	private static final float DEPTH_TIMES = 2f, DEPTH_PLUS = -1f, DEPTH_NONE = 1f;
	private static final Matrix4f SEEN = new Matrix4f(), BACK = new Matrix4f();
	private static double camX, camY, camZ;
	private static boolean ready, held, failed;
	private static Paint paint;
	private static Pic world, hand;
	private static Buf numbers;

	private CuprumView() {
	}

	/** Right after the world: how it was seen, and how far everything is. */
	static void world(Minecraft client, Matrix4f[] matrices) {
		ready = held = false;
		if (failed) return;
		if (!Cuprum.visible()) {
			free();
			return;
		}
		Matrix4f proj = null, view = null;
		for (Matrix4f m : matrices) {
			if (m == null) continue;
			if (proj == null && Math.abs(m.m23() + 1f) < 1e-3f && Math.abs(m.m33()) < 1e-5f) proj = m;
			else if (view == null && Math.abs(m.m33() - 1f) < 1e-5f && Math.abs(m.m30()) + Math.abs(m.m31()) + Math.abs(m.m32()) < 1e-5f) view = m;
		}
		if (proj == null) return;
		Lighting.steady(SEEN.set(proj));
		if (view != null) SEEN.mul(view);
		SEEN.invert(BACK);
		var cam = client.gameRenderer.getMainCamera().getPosition();
		camX = cam.x;
		camY = cam.y;
		camZ = cam.z;
		try {
			Pic depth = Pic.screenDepth();
			int w = depth.width(), h = depth.height();
			if (world == null || world.width() != w || world.height() != h) {
				free();
				world = Pic.gameDepth("cuprum world", w, h);
				hand = Pic.gameDepth("cuprum hand", w, h);
				numbers = Buf.numbers("cuprum", NUMBERS);
			}
			world.copy(depth);
			ready = true;
		} catch (Throwable t) {
			fail(t);
		}
	}

	/** The hand is drawn too. */
	static void hand() {
		if (!ready) return;
		try {
			Pic depth = Pic.screenDepth();
			if (depth.width() != hand.width() || depth.height() != hand.height()) return;
			hand.copy(depth);
			held = true;
		} catch (Throwable t) {
			fail(t);
		}
	}

	/** Over the finished picture, below the interface. */
	static void draw() {
		if (!ready || !held) return;
		ready = false;
		ByteBuffer b = MemoryUtil.memCalloc(NUMBERS);
		try {
			Pic screen = Pic.screen();
			int w = screen.width(), h = screen.height();
			if (paint == null) paint = Paint.of("cuprum", Paint.Form.ALL, "far/finish", "egg/cuprum").numbers("Cuprum").pictures("World", "Hand").over().flat().make();
			BACK.get(0, b);
			b.position(64);
			b.putFloat((float) (Cuprum.x - camX)).putFloat((float) (Cuprum.y - camY)).putFloat((float) (Cuprum.z - camZ)).putFloat(2.15f);
			b.putFloat(Cuprum.shown()).putFloat(Cuprum.face()).putFloat((System.nanoTime() / 1_000_000L % 3_600_000L) / 1000f).putFloat(Cuprum.gone());
			b.putFloat(w).putFloat(h).putFloat(DEPTH_TIMES).putFloat(DEPTH_PLUS);
			Vector4f p = SEEN.transform(new Vector4f((float) (Cuprum.x - camX), (float) (Cuprum.y - camY) + 1.3f, (float) (Cuprum.z - camZ), 1f));
			float light = p.w <= 0 ? 0f : Cuprum.light();
			b.putFloat(p.x / p.w * 0.5f + 0.5f).putFloat(p.y / p.w * 0.5f + 0.5f).putFloat(light).putFloat(Math.max(1.1f, h / 1080f * 2.5f));
			b.putFloat(DEPTH_NONE).putFloat(Cuprum.shade()).putFloat(Cuprum.mirror()).putFloat((float) (Cuprum.water - camY));
			b.putFloat(Cuprum.SUN.x).putFloat(Cuprum.SUN.y).putFloat(Cuprum.SUN.z).putFloat(0f).flip();
			numbers.write(b);
			try (Pass pass = Pass.into("cuprum", screen, false, null, false)) {
				pass.paint(paint);
				pass.numbers("Cuprum", numbers, 0, NUMBERS);
				pass.picture("World", world, Pass.Read.POINT);
				pass.picture("Hand", hand, Pass.Read.POINT);
				pass.all();
			}
		} catch (Throwable t) {
			fail(t);
		} finally {
			MemoryUtil.memFree(b);
		}
	}

	private static void fail(Throwable t) {
		failed = true;
		ready = false;
		Nitrogenium.LOGGER.warn("[Nitrogenium] A surprise is switched off", t);
	}

	private static void free() {
		if (world == null) return;
		world.close();
		hand.close();
		numbers.close();
		world = hand = null;
		numbers = null;
	}
}
