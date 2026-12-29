package dev.nitrogenium.disk;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteOrder;

/** Rows of numbers to and from the disk, a few thousand per chunk: 512 at a time instead of one by one. */
public final class Longs {
	private static final int ROOM = 512;
	private static final VarHandle VIEW = MethodHandles.byteArrayViewVarHandle(long[].class, ByteOrder.BIG_ENDIAN);
	private static final ThreadLocal<byte[]> BYTES = ThreadLocal.withInitial(() -> new byte[ROOM * 8]);

	private Longs() {
	}

	public static void write(DataOutput to, long[] data) throws IOException {
		byte[] b = BYTES.get();
		for (int from = 0; from < data.length; from += ROOM) {
			int n = Math.min(ROOM, data.length - from);
			for (int i = 0; i < n; i++) VIEW.set(b, i * 8, data[from + i]);
			to.write(b, 0, n * 8);
		}
	}

	public static void read(DataInput in, long[] data) throws IOException {
		byte[] b = BYTES.get();
		for (int from = 0; from < data.length; from += ROOM) {
			int n = Math.min(ROOM, data.length - from);
			in.readFully(b, 0, n * 8);
			for (int i = 0; i < n; i++) data[from + i] = (long) VIEW.get(b, i * 8);
		}
	}
}
