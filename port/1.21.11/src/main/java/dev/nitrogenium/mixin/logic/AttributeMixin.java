package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Trait;
import net.minecraft.world.entity.ai.attributes.Attribute;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Every attribute has a number. */
@Mixin(Attribute.class)
public abstract class AttributeMixin implements Trait {
	@Unique
	private final int nitrogenium$number = NUMBERS.getAndIncrement();

	@Override
	public int nitrogenium$number() {
		return nitrogenium$number;
	}
}
