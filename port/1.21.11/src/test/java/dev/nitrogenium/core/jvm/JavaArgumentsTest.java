package dev.nitrogenium.core.jvm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class JavaArgumentsTest {
	@Test
	void shareForNewObjects() {
		assertEquals(8, JavaArguments.youngPercent(2096));
		assertEquals(17, JavaArguments.youngPercent(1024));
		assertEquals(20, JavaArguments.youngPercent(512));
		assertEquals(4, JavaArguments.youngPercent(8192));
	}

	/** A line a player pastes must never keep the game from starting. */
	@Test
	void javaStartsWithThem() throws Exception {
		for (long mb : new long[] {774, 2096, 8192}) {
			List<String> c = new ArrayList<>(List.of(System.getProperty("java.home") + File.separator + "bin" + File.separator + "java", "-Xmx" + mb + "m"));
			c.addAll(JavaArguments.list(mb, 4));
			c.add("-version");
			Process p = new ProcessBuilder(c).redirectErrorStream(true).start();
			String said = new String(p.getInputStream().readAllBytes());
			assertTrue(p.waitFor(60, TimeUnit.SECONDS) && p.exitValue() == 0, said);
		}
	}
}
