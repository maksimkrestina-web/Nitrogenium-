package dev.nitrogenium.mixin.world;

import dev.nitrogenium.disk.Longs;
import net.minecraft.nbt.NbtAccounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.DataInput;
import java.io.IOException;

/** See {@link Longs}. */
@Mixin(targets = "net.minecraft.nbt.LongArrayTag$1")
public abstract class LongArrayTypeMixin {
	@Inject(method = "readAccounted", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$read(DataInput in, NbtAccounter count, CallbackInfoReturnable<long[]> cir) throws IOException {
		count.accountBytes(24L);
		int n = in.readInt();
		count.accountBytes(8L, n);
		long[] data = new long[n];
		Longs.read(in, data);
		cir.setReturnValue(data);
	}
}
