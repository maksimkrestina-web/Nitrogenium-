package dev.nitrogenium.mixin.logic;

import net.minecraft.world.level.chunk.HashMapPalette;
import net.minecraft.world.level.chunk.LinearPalette;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.SingleValuePalette;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Reads a block. There are four kinds of palettes, too many for the processor to guess the next one; told apart by
 * hand each of them becomes a plain read of an array.
 */
@Mixin(PalettedContainer.class)
public abstract class PalettedContainerMixin<T> {
	@Shadow
	private volatile PalettedContainer.Data<T> data;

	/**
	 * @author Nitrogenium
	 * @reason the most called method of the game
	 */
	@Overwrite
	public T get(int i) {
		PalettedContainer.Data<T> d = data;
		Palette<T> p = d.palette();
		if (p instanceof LinearPalette<T> l) return l.valueFor(d.storage().get(i));
		if (p instanceof HashMapPalette<T> h) return h.valueFor(d.storage().get(i));
		if (p instanceof SingleValuePalette<T> s) return s.valueFor(0);
		return p.valueFor(d.storage().get(i));
	}
}
