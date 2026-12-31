package dev.nitrogenium.mixin.world;

import dev.nitrogenium.disk.Press;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.BufferedOutputStream;
import java.io.OutputStream;

/** See {@link Press}. */
@Mixin(RegionFileVersion.class)
public abstract class RegionFileVersionMixin {
	@Shadow
	@Final
	public static RegionFileVersion VERSION_DEFLATE;

	@Inject(method = "wrap(Ljava/io/OutputStream;)Ljava/io/OutputStream;", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$press(OutputStream to, CallbackInfoReturnable<OutputStream> cir) {
		if ((Object) this == VERSION_DEFLATE) cir.setReturnValue(new BufferedOutputStream(Press.over(to)));
	}
}
