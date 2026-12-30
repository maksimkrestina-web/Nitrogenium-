package dev.nitrogenium.mixin.logic;

import net.minecraft.util.SimpleBitStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

/** The packed numbers behind every block, without two range checks that the array does anyway. */
@Mixin(SimpleBitStorage.class)
public abstract class SimpleBitStorageMixin {
	@Shadow
	@Final
	private long[] data;
	@Shadow
	@Final
	private int bits;
	@Shadow
	@Final
	private long mask;
	@Shadow
	@Final
	private int valuesPerLong;

	@Shadow
	protected abstract int cellIndex(int i);

	/**
	 * @author Nitrogenium
	 * @reason called for every block that is read
	 */
	@Overwrite
	public int get(int i) {
		int c = cellIndex(i);
		return (int) (data[c] >> (i - c * valuesPerLong) * bits & mask);
	}

	/**
	 * @author Nitrogenium
	 * @reason called for every block that is written
	 */
	@Overwrite
	public void set(int i, int v) {
		int c = cellIndex(i), s = (i - c * valuesPerLong) * bits;
		data[c] = data[c] & ~(mask << s) | (v & mask) << s;
	}

	/**
	 * @author Nitrogenium
	 * @reason called for every block that is written
	 */
	@Overwrite
	public int getAndSet(int i, int v) {
		int c = cellIndex(i), s = (i - c * valuesPerLong) * bits;
		long l = data[c];
		data[c] = l & ~(mask << s) | (v & mask) << s;
		return (int) (l >> s & mask);
	}
}
