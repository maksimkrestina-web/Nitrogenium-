package dev.nitrogenium.cpu.threading;

/**
 * The picture first. While land is generated all cores are busy, and every thread of the game stands in line with the same right:
 * the one that draws waits behind those that make chunks nobody sees yet. Here the ones that can wait are told so, with Java's own
 * priorities. Windows and macOS follow them; Linux and Android only if Java was started with ThreadPriorityPolicy=1, which is part
 * of the line in {@link dev.nitrogenium.core.jvm.JavaArguments}.
 */
public final class Order {
	private static final int NONE = 0;
	private static Thread[] all = new Thread[128];
	private static int ticks;
	private static boolean applied;
	private static volatile int count;

	private Order() {
	}

	/** Threads that have been given another place in line (tests, the report). */
	public static int count() {
		return count;
	}

	/** Client thread, every tick: new threads are looked for every few seconds. */
	public static void tick(boolean wanted) {
		if (!wanted && !applied) return;
		if (wanted == applied && ++ticks % 100 != 0) return;
		applied = wanted;
		ThreadGroup g = Thread.currentThread().getThreadGroup();
		while (g.getParent() != null) g = g.getParent();
		int n;
		while ((n = g.enumerate(all, true)) == all.length) all = new Thread[all.length * 2];
		int changed = 0;
		for (int i = 0; i < n; i++) {
			Thread t = all[i];
			all[i] = null;
			int place = place(t.getName());
			if (place == NONE) continue;
			if (!wanted) place = Thread.NORM_PRIORITY;
			else changed++;
			if (t.getPriority() != place) t.setPriority(place);
		}
		count = changed;
	}

	/** The priority for a thread of that name, 0: leave it alone. */
	static int place(String name) {
		if (name.startsWith("Render thread")) return Thread.NORM_PRIORITY + 2;
		if (name.startsWith("Worker-Main") || name.startsWith("IO-Worker") || name.startsWith("Download-")) return Thread.NORM_PRIORITY - 2;
		return NONE; // the mod's own ones know their place from birth
	}
}
