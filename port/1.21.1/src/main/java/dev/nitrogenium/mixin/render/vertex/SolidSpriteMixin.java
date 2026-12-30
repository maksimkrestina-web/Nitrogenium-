package dev.nitrogenium.mixin.render.vertex;

import com.mojang.blaze3d.platform.NativeImage;
import dev.nitrogenium.render.vertex.SolidSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Looks through a picture once, when somebody wants to know. */
@Mixin(SpriteContents.class)
public abstract class SolidSpriteMixin implements SolidSprite {
	@Shadow
	@Final
	private NativeImage originalImage;
	/** 0: not looked yet, 1: solid, 2: not. */
	@Unique
	private byte nitrogenium$solid;

	@Shadow
	protected abstract int getFrameCount();

	@Override
	public boolean nitrogenium$solid() {
		if (nitrogenium$solid == 0) nitrogenium$solid = (byte) (nitrogenium$look() ? 1 : 2);
		return nitrogenium$solid == 1;
	}

	@Unique
	private boolean nitrogenium$look() {
		// a moving picture may be blended from two
		if (getFrameCount() > 1) return false;
		try {
			for (int y = 0; y < originalImage.getHeight(); y++) {
				for (int x = 0; x < originalImage.getWidth(); x++) {
					int a = originalImage.getPixelRGBA(x, y) >>> 24;
					if (a != 0 && a != 255) return false;
				}
			}
			return true;
		} catch (RuntimeException e) {
			return false; // it has been let go already
		}
	}
}
