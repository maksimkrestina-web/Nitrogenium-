package dev.nitrogenium.start;

import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFixer;
import com.mojang.datafixers.schemas.Schema;
import com.mojang.serialization.Dynamic;

import java.util.function.Supplier;

/**
 * Turns worlds of older versions into ones of this version. The game sets this up at every start, a thousand rules and
 * twenty megabytes of descriptions of how everything was once saved, although worlds of this version never need it.
 * Here it is set up when the first thing from an older version is read.
 */
public final class LazyFixer implements DataFixer {
	private final Supplier<DataFixer> make;
	private volatile DataFixer real;

	public LazyFixer(Supplier<DataFixer> make) {
		this.make = make;
	}

	private DataFixer real() {
		DataFixer r = real;
		if (r != null) return r;
		synchronized (this) {
			if (real == null) real = make.get();
			return real;
		}
	}

	@Override
	public <T> Dynamic<T> update(DSL.TypeReference type, Dynamic<T> input, int version, int newVersion) {
		return version < newVersion ? real().update(type, input, version, newVersion) : input;
	}

	@Override
	public Schema getSchema(int key) {
		return real().getSchema(key);
	}
}
