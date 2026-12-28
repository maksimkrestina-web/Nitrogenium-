package dev.nitrogenium.core.jvm;

import dev.nitrogenium.core.detect.EnvironmentDetector;

import java.lang.management.ManagementFactory;
import java.util.List;

/**
 * Good arguments for the Java that runs the game, as a line to copy. A running Java cannot change how it cleans its memory, only the
 * launcher can when it starts one, so the player pastes the line into the launcher's settings. The mod itself never touches them.
 */
public final class JavaArguments {
	public enum Status { ACTIVE, OTHER }

	/** Space for new objects in MB: a pause lasts as long as it takes to copy what is still alive there. */
	private static final int YOUNG_MB = 170;
	private static final String MARKER = "-XX:MaxGCPauseMillis=40";
	private static Status status;

	private JavaArguments() {
	}

	public static String line() {
		return String.join(" ", list(Runtime.getRuntime().maxMemory() >> 20, EnvironmentDetector.get().bigCores()));
	}

	/** Whether this game has been started with them. */
	public static synchronized Status status() {
		if (status == null) {
			try {
				List<String> now = ManagementFactory.getRuntimeMXBean().getInputArguments();
				status = now.contains("-XX:+UseG1GC") && now.contains(MARKER) ? Status.ACTIVE : Status.OTHER;
			} catch (Throwable e) { // some Java for phones comes without this part
				status = Status.OTHER;
			}
		}
		return status;
	}

	/** Largest share of the memory for new objects in percent; the smallest is half of it. */
	static int youngPercent(long heapMb) {
		return heapMb <= 0 ? 8 : (int) Math.max(4, Math.min(20, Math.round(YOUNG_MB * 100.0 / heapMb)));
	}

	static List<String> list(long heapMb, int bigCores) {
		int young = youngPercent(heapMb), parallel = Math.max(2, Math.min(4, bigCores));
		return List.of("-XX:+IgnoreUnrecognizedVMOptions", "-XX:+UnlockExperimentalVMOptions", "-XX:+UseG1GC", MARKER,
				"-XX:G1NewSizePercent=" + young / 2, "-XX:G1MaxNewSizePercent=" + young, "-XX:G1HeapRegionSize=4M", "-XX:G1ReservePercent=15",
				"-XX:ParallelGCThreads=" + parallel, "-XX:ConcGCThreads=" + Math.max(1, parallel / 2), "-XX:+ParallelRefProcEnabled",
				"-XX:MaxTenuringThreshold=1",
				// Linux and Android: the places in line that Order gives the threads count there too
				"-XX:ThreadPriorityPolicy=1", "-XX:CompilerThreadPriority=3");
	}
}
