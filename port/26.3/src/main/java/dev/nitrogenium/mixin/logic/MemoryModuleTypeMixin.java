package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Memoirs;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Every kind of memory has a number. */
@Mixin(MemoryModuleType.class)
public abstract class MemoryModuleTypeMixin implements Memoirs.Numbered {
	@Unique
	private final int nitrogenium$number = Memoirs.next();

	@Override
	public int nitrogenium$number() {
		return nitrogenium$number;
	}
}
