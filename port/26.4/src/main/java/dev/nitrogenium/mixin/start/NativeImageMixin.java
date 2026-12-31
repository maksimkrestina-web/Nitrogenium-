package dev.nitrogenium.mixin.start;

import com.mojang.blaze3d.platform.NativeImage;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The six pictures behind the title are put together line by line instead of point by point: six million points at every start. */
@Mixin(NativeImage.class)
public abstract class NativeImageMixin {
	@Shadow
	@Final
	private NativeImage.Format format;
	@Shadow
	@Final
	private int width;
	@Shadow
	@Final
	private int height;
	@Shadow
	private long pixels;

	@Inject(method = "copyRect(Lcom/mojang/blaze3d/platform/NativeImage;IIIIIIZZ)V", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$lines(NativeImage to, int x, int y, int toX, int toY, int w, int h, boolean mirrorX, boolean mirrorY, CallbackInfo ci) {
		if (mirrorX || (Object) this == to || format != NativeImage.Format.RGBA || to.format() != NativeImage.Format.RGBA || pixels == 0L || to.getPointer() == 0L) return;
		if (w <= 0 || h <= 0 || x < 0 || y < 0 || toX < 0 || toY < 0 || x + w > width || y + h > height || toX + w > to.getWidth() || toY + h > to.getHeight()) return;
		ci.cancel();
		for (int i = 0; i < h; i++) {
			MemoryUtil.memCopy(pixels + ((long) (y + i) * width + x) * 4L, to.getPointer() + ((long) (toY + (mirrorY ? h - 1 - i : i)) * to.getWidth() + toX) * 4L, w * 4L);
		}
	}
}
