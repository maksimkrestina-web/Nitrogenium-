package dev.nitrogenium.governor;

import dev.nitrogenium.core.detect.EnvironmentDetector;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;

/**
 * How much of a frame new land may take where the game itself would do all of it at once. New chunks come in rows, a hundred sections
 * together; spread over a few frames nobody sees the difference, except that the picture no longer stops.
 */
public final class Budget {
	private static final long WAITING = 25_000_000L;
	private static int phone = -1;

	private Budget() {
	}

	private static boolean phone() {
		if (phone < 0) {
			try {
				phone = EnvironmentDetector.get().android() ? 1 : 0;
			} catch (Throwable t) {
				return false;
			}
		}
		return phone == 1;
	}

	/** Behind a loading screen or a menu nobody sees a long frame. */
	private static boolean unseen() {
		Minecraft c = Minecraft.getInstance();
		return c.gui.overlay() != null || c.level == null || c.gui.screen() instanceof LevelLoadingScreen;
	}

	/** Until when sections may be handed to the builders (nanoseconds as {@link System#nanoTime}). */
	public static long sections() {
		return System.nanoTime() + (unseen() ? WAITING : phone() ? 1_200_000L : 2_000_000L);
	}

	/** Until when finished sections may go to the graphics card. */
	public static long uploads() {
		return System.nanoTime() + (unseen() ? WAITING : phone() ? 2_000_000L : 3_000_000L);
	}

	/** Nanoseconds of a tick that chunks from the server may take, 7 ms in the game. */
	public static double packets(double usual) {
		return phone() ? Math.min(usual, 4_000_000.0) : usual;
	}

	// ---- what the server sends

	private static long began, stopped, away, ending;
	private static int chunks;
	private static float frame = 16f;

	/** Milliseconds a frame usually takes. */
	static void usual(float ms) {
		if (ms > 0) frame = Math.min(50f, ms);
	}

	/** The packets of this frame begin. */
	public static void packetsBegin() {
		began = System.nanoTime();
		if (stopped != 0) away += began - stopped;
		stopped = 0;
		chunks = 0;
	}

	/** A chunk has been unpacked. */
	public static void unpacked() {
		chunks++;
	}

	/**
	 * Whether the rest waits for the next frame: chunks come twenty times a second in a heap, and the frame that has to unpack all of them
	 * is as long as two. Nothing changes places, and what the server sends in a tick is through before the next one.
	 */
	public static boolean packetsEnough() {
		if (chunks == 0 || unseen()) return false;
		long now = System.nanoTime();
		double tick = packets(7_000_000.0);
		if (now - began < Math.max(300_000.0, tick * 1.5 * frame / 50)) return false;
		if (ending == 0) ending = now;
		// it has not been empty for a while: more comes than was agreed
		if (now - ending > 250_000_000L && now - began < tick) return false;
		stopped = now;
		return true;
	}

	/** Nothing waits any more. */
	public static void packetsDone() {
		ending = 0;
	}

	/** Time in which a heap of chunks lay waiting for a frame, since the last question: it says nothing about how long a chunk takes. */
	public static long waited() {
		long t = away;
		away = 0;
		return t;
	}

	private static long light;
	private static int lit;

	public static void lightBegin() {
		light = System.nanoTime();
		lit = 0;
	}

	/** Whether the light of further chunks waits for the next frame; {@code waiting}: how many there are. */
	public static boolean lightEnough(int waiting) {
		return lit++ > 0 && waiting < 300 && !unseen() && System.nanoTime() - light > Math.max(300_000.0, packets(7_000_000.0) * frame / 50);
	}
}
