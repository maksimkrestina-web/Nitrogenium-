package dev.nitrogenium.mixin.world;

import dev.nitrogenium.disk.Longs;
import net.minecraft.nbt.LongArrayTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.DataOutput;
import java.io.IOException;

/** See {@link Longs}. */
@Mixin(LongArrayTag.class)
public abstract class LongArrayTagMixin {
	@Shadow
	private long[] data;

	@Inject(method = "write", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$write(DataOutput to, CallbackInfo ci) throws IOException {
		to.writeInt(data.length);
		Longs.write(to, data);
		ci.cancel();
	}
}
