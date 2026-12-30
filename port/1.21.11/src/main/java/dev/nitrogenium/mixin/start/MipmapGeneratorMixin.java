package dev.nitrogenium.mixin.start;

import com.mojang.blaze3d.platform.NativeImage;
import dev.nitrogenium.start.Mips;
import net.minecraft.client.renderer.texture.MipmapGenerator;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The smaller copies of block and item pictures are worked out by {@link Mips}, to the same result. */
@Mixin(MipmapGenerator.class)
public abstract class MipmapGeneratorMixin {
	@Shadow
	private static boolean hasTransparentPixel(NativeImage image) {
		throw new AssertionError();
	}

	@Inject(method = "generateMipLevels", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$levels(Identifier name, NativeImage[] have, int levels, MipmapStrategy how, float more, CallbackInfoReturnable<NativeImage[]> cir) {
		if (how == MipmapStrategy.DARK_CUTOUT) return;
		if (how == MipmapStrategy.AUTO) how = hasTransparentPixel(have[0]) ? MipmapStrategy.CUTOUT : MipmapStrategy.MEAN;
		boolean cut = how == MipmapStrategy.CUTOUT || how == MipmapStrategy.STRICT_CUTOUT;
		if (cut && have.length == 1 && !name.getPath().startsWith("item/")) Mips.solidify(have[0]);
		if (levels + 1 <= have.length) {
			cir.setReturnValue(have);
			return;
		}
		NativeImage[] all = new NativeImage[levels + 1];
		all[0] = have[0];
		float limit = how == MipmapStrategy.STRICT_CUTOUT ? 0.3F : 0.5F;
		float wanted = cut ? Mips.coverage(Mips.alpha(have[0]), have[0].getWidth(), have[0].getHeight(), limit, 1.0F) : 0.0F;
		for (int i = 1; i <= levels; i++) {
			all[i] = i < have.length ? have[i] : Mips.half(all[i - 1]);
			if (cut) Mips.cover(all[i], wanted, limit, more);
		}
		cir.setReturnValue(all);
	}

	@Inject(method = "alphaTestCoverage", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$coverage(NativeImage image, float limit, float scale, CallbackInfoReturnable<Float> cir) {
		cir.setReturnValue(Mips.coverage(Mips.alpha(image), image.getWidth(), image.getHeight(), limit, scale));
	}

	@Inject(method = "scaleAlphaToCoverage", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$cover(NativeImage image, float wanted, float limit, float more, CallbackInfo ci) {
		ci.cancel();
		Mips.cover(image, wanted, limit, more);
	}
}
