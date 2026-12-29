package dev.nitrogenium.disk;

import java.io.IOException;
import java.io.OutputStream;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

/**
 * Squeezes chunks for the disk. Nearly all of the time a chunk takes to be saved goes into this, and the game asks for
 * more thoroughness than it gets back: a lighter setting makes files a little larger and takes a fraction of the time.
 * The files are the same kind, any game reads them.
 */
public final class Press extends DeflaterOutputStream {
	private static final int LEVEL = Integer.getInteger("nitrogenium.press", 4);
	/** Setting one up takes a quarter of a megabyte; each thread keeps its own. */
	private static final ThreadLocal<Deflater> OWN = new ThreadLocal<>();
	private boolean done;

	private Press(OutputStream to, Deflater by) {
		super(to, by, 8192);
	}

	public static OutputStream over(OutputStream to) {
		Deflater d = OWN.get();
		if (d == null) d = new Deflater(LEVEL);
		else OWN.remove();
		return new Press(to, d);
	}

	@Override
	public void close() throws IOException {
		if (done) return;
		done = true;
		try {
			super.close();
		} finally {
			if (OWN.get() == null) {
				def.reset();
				OWN.set(def);
			} else {
				def.end();
			}
		}
	}
}
