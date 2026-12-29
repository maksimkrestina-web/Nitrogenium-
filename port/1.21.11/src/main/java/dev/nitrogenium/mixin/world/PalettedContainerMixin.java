package dev.nitrogenium.mixin.world;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.serialization.Codec;
import dev.nitrogenium.disk.Packer;
import dev.nitrogenium.gen.StateMemo;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.chunk.HashMapPalette;
import net.minecraft.world.level.chunk.LinearPalette;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.Strategy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Arrays;
import java.util.Optional;

/** Saved chunks: sections are written the way they lie in memory, names of blocks are remembered, and counting the blocks of a section takes an array instead of a map. */
@Mixin(PalettedContainer.class)
public abstract class PalettedContainerMixin {
	/** See {@link Packer}. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	@Inject(method = "pack", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$pack(Strategy strategy, CallbackInfoReturnable<PalettedContainerRO.PackedData> cir) {
		PalettedContainer.Data<?> d = ((PalettedContainer<?>) (Object) this).data;
		Packer.Packed p = Packer.pack(d.storage(), d.palette(), n -> strategy.getConfigurationForPaletteSize(n).bitsInStorage());
		if (p != null) cir.setReturnValue(new PalettedContainerRO.PackedData(p.names(), p.data() == null ? Optional.empty() : Optional.of(Arrays.stream(p.data())), p.bits()));
	}

	/** Names of blocks in saved chunks are remembered. */
	@ModifyVariable(method = "codecRW", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private static <T> Codec<T> nitrogenium$memo(Codec<T> codec, @Local(argsOnly = true) T example) {
		return StateMemo.of(codec, example);
	}

	/** Counts the blocks of a section; the game puts 4096 numbers into a hash map for that. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	@Inject(method = "count", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$count(PalettedContainer.CountConsumer to, CallbackInfo ci) {
		PalettedContainer.Data<?> d = ((PalettedContainer<?>) (Object) this).data;
		Palette<?> p = d.palette();
		if (!(p instanceof LinearPalette || p instanceof HashMapPalette) || !(d.storage() instanceof SimpleBitStorage s) || s.getBits() > 8) return;
		int bits = s.getBits(), each = 64 / bits, size = s.getSize(), mask = (1 << bits) - 1, known = p.getSize();
		int[] n = new int[mask + 1];
		int left = size;
		for (long v : s.getRaw()) {
			int k = Math.min(each, left);
			left -= k;
			for (; k > 0; k--, v >>>= bits) n[(int) v & mask]++;
		}
		for (int i = known; i < n.length; i++) if (n[i] != 0) return;
		ci.cancel();
		for (int i = 0; i < known; i++) if (n[i] != 0) to.accept(p.valueFor(i), n[i]);
	}
}
