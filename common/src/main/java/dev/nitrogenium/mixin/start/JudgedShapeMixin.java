package dev.nitrogenium.mixin.start;

import dev.nitrogenium.start.Judged;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** See {@link Judged}. */
@Mixin(VoxelShape.class)
public abstract class JudgedShapeMixin implements Judged {
	@Unique
	private byte nitrogenium$full;
	@Unique
	private volatile boolean[] nitrogenium$sides;

	@Override
	public byte nitrogenium$full() {
		return nitrogenium$full;
	}

	@Override
	public void nitrogenium$full(byte answer) {
		nitrogenium$full = answer;
	}

	@Override
	public boolean[] nitrogenium$sides() {
		return nitrogenium$sides;
	}

	@Override
	public void nitrogenium$sides(boolean[] sides) {
		nitrogenium$sides = sides;
	}
}
