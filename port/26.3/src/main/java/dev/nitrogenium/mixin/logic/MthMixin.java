package dev.nitrogenium.mixin.logic;

import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

/** Angles are brought between -180 and 180 thousands of times per frame and tick, nearly always from within one turn: no division is needed for that. */
@Mixin(Mth.class)
public abstract class MthMixin {
	/**
	 * @author Nitrogenium
	 * @reason the same number without a division
	 */
	@Overwrite
	public static float wrapDegrees(float f) {
		if (f >= -180.0F && f < 180.0F) return f;
		if (f >= 180.0F && f < 540.0F) return f - 360.0F;
		if (f >= -540.0F && f < -180.0F && f != -360.0F) return f + 360.0F;
		float g = f % 360.0F;
		if (g >= 180.0F) g -= 360.0F;
		if (g < -180.0F) g += 360.0F;
		return g;
	}

	/**
	 * @author Nitrogenium
	 * @reason the same number without a division
	 */
	@Overwrite
	public static double wrapDegrees(double f) {
		if (f >= -180.0 && f < 180.0) return f;
		if (f >= 180.0 && f < 540.0) return f - 360.0;
		if (f >= -540.0 && f < -180.0 && f != -360.0) return f + 360.0;
		double g = f % 360.0;
		if (g >= 180.0) g -= 360.0;
		if (g < -180.0) g += 360.0;
		return g;
	}
}
