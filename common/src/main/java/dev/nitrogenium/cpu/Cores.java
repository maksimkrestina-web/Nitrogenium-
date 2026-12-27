package dev.nitrogenium.cpu;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Which processor core the calling thread runs on, for the benchmark.
 * <p>
 * A phone has slow and fast cores, and the system moves threads between them by load. A slow core
 * needs two to four times as long for the same work, so a render thread that lands there for a
 * moment makes a long frame although nothing in the game changed. Linux and Android tell it in a
 * file; elsewhere everything here just says "unknown".
 */
public final class Cores {
	private static final Path SELF = Path.of("/proc/thread-self/stat");
	private static boolean known = Files.isReadable(SELF);
	private static long[] maxKhz;

	private Cores() {
	}

	/** Core the calling thread is on, or -1. Opens a file. */
	public static int current() {
		if (!known) return -1;
		try {
			return core(Files.readString(SELF));
		} catch (Exception e) {
			known = false;
			return -1;
		}
	}

	/** The 39th field; the second one, the name in brackets, may hold spaces itself. */
	static int core(String stat) {
		String[] f = stat.substring(stat.lastIndexOf(')') + 2).split(" ");
		return Integer.parseInt(f[36].trim());
	}

	private static long[] maxKhz() {
		if (maxKhz == null) {
			long[] f = new long[Math.min(64, Runtime.getRuntime().availableProcessors())];
			for (int i = 0; i < f.length; i++) f[i] = read("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq");
			maxKhz = f;
		}
		return maxKhz;
	}

	private static long read(String file) {
		try {
			return Long.parseLong(Files.readString(Path.of(file)).trim());
		} catch (Exception e) {
			return 0;
		}
	}

	/** Current clock of a core in MHz, 0 when the system does not tell. */
	public static int mhz(int core) {
		return core < 0 ? 0 : (int) (read("/sys/devices/system/cpu/cpu" + core + "/cpufreq/scaling_cur_freq") / 1000);
	}

	/** Bit per core that is not in the slowest group; 0 when all are alike or nothing is known. */
	static long fastMask(long[] maxKhz) {
		long slowest = Long.MAX_VALUE, fastest = 0;
		for (long f : maxKhz) {
			if (f <= 0) return 0;
			slowest = Math.min(slowest, f);
			fastest = Math.max(fastest, f);
		}
		if (slowest >= fastest * 0.9) return 0;
		long mask = 0;
		for (int i = 0; i < maxKhz.length; i++) if (maxKhz[i] > slowest) mask |= 1L << i;
		return mask;
	}

	/** Whether this device has slow cores that can be told apart. */
	public static boolean mixed() {
		return fastMask(maxKhz()) != 0;
	}

	/** Whether {@code core} belongs to the slowest group of a device with different cores. */
	public static boolean slow(int core) {
		long mask = fastMask(maxKhz());
		return mask != 0 && core >= 0 && core < 64 && (mask >>> core & 1) == 0;
	}
}
