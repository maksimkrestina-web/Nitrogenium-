package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Trait;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.util.Arrays;
import java.util.Map;

/** Every mob asks for its speed, gravity, step height and more in every tick; they are found by number, not by name. */
@Mixin(AttributeMap.class)
public abstract class AttributeMapMixin {
	@Shadow
	@Final
	private Map<Holder<Attribute>, AttributeInstance> attributes;
	@Shadow
	@Final
	private AttributeSupplier supplier;
	@Unique
	private AttributeInstance[] nitrogenium$row;
	/** How many attributes of its own the mob had when the row was begun; a new one may take the place of a default. */
	@Unique
	private int nitrogenium$own;

	/**
	 * @author Nitrogenium
	 * @reason asked a dozen times by every mob in every tick
	 */
	@Overwrite
	public double getValue(Holder<Attribute> h) {
		int i = ((Trait) h.value()).nitrogenium$number();
		AttributeInstance[] row = nitrogenium$row;
		if (row == null || i >= row.length) {
			nitrogenium$row = row = new AttributeInstance[Math.max(i + 1, Trait.NUMBERS.get())];
			nitrogenium$own = attributes.size();
		} else if (nitrogenium$own != attributes.size()) {
			Arrays.fill(row, null);
			nitrogenium$own = attributes.size();
		}
		AttributeInstance a = row[i];
		if (a == null) {
			a = attributes.get(h);
			if (a == null) a = supplier.getAttributeInstance(h);
			row[i] = a;
		}
		return a.getValue();
	}
}
