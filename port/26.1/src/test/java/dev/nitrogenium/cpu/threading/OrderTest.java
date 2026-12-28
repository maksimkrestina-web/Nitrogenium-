package dev.nitrogenium.cpu.threading;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;

class OrderTest {
	@Test
	void workersStepBackAndReturn() throws Exception {
		CountDownLatch end = new CountDownLatch(1);
		Thread worker = new Thread(() -> {
			try {
				end.await();
			} catch (InterruptedException e) {
				// done
			}
		}, "Worker-Main-7");
		worker.setDaemon(true);
		worker.start();
		Order.tick(true);
		assertEquals(Thread.NORM_PRIORITY - 2, worker.getPriority());
		Order.tick(false);
		assertEquals(Thread.NORM_PRIORITY, worker.getPriority());
		end.countDown();
	}
}
