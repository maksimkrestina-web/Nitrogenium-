package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Circuit;
import dev.nitrogenium.logic.Marks;
import dev.nitrogenium.logic.Soil;
import dev.nitrogenium.logic.Ticking;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps the union of what the blocks of a section can do, see {@link Marks}, and which of them random ticks reach. */
@Mixin(LevelChunkSection.class)
public abstract class LevelChunkSectionMixin implements Marks.Of, Ticking, Circuit.Board, Soil.Patch {
	@Shadow
	@Final
	private PalettedContainer<BlockState> states;
	/** 0: not looked at yet */
	@Unique
	private int nitrogenium$marks;
	@Unique
	private int nitrogenium$epoch;
	@Unique
	private long[] nitrogenium$ticks;
	@Unique
	private Soil nitrogenium$soil;
	@Unique
	private int nitrogenium$index;
	/** Asked for so many times without having them; worth the work only for sections that go on ticking. */
	@Unique
	private int nitrogenium$asked;

	@Shadow
	public abstract BlockState getBlockState(int x, int y, int z);

	@Override
	public long[] nitrogenium$ticks() {
		long[] t = nitrogenium$ticks;
		if (t != null) return t;
		if (++nitrogenium$asked < 60 + (System.identityHashCode(this) & 127)) return null;
		t = new long[64];
		BlockState last = null;
		boolean on = false;
		for (int i = 0; i < 4096; i++) {
			BlockState s = getBlockState(i & 15, i >> 8, i >> 4 & 15);
			if (s != last) {
				last = s;
				on = nitrogenium$ticks(s);
			}
			if (on) t[i >> 6] |= 1L << i;
		}
		if (nitrogenium$soil != null) nitrogenium$soil.learn(nitrogenium$index, t);
		return nitrogenium$ticks = t;
	}

	@Override
	public void nitrogenium$tell(Soil soil, int index) {
		nitrogenium$soil = soil;
		nitrogenium$index = index;
		if (nitrogenium$ticks != null) nitrogenium$asked = 1000;
		nitrogenium$ticks = null;
	}

	@Shadow
	public abstract boolean isRandomlyTicking();

	@Unique
	private byte[] nitrogenium$board;
	@Unique
	private int nitrogenium$boardAsked;

	@Override
	public byte[] nitrogenium$board() {
		byte[] b = nitrogenium$board;
		if (b != null) return b;
		if (++nitrogenium$boardAsked < 400) return null;
		b = new byte[4096];
		for (int i = 0; i < 4096; i++) b[i] = Circuit.of(getBlockState(i & 15, i >> 8, i >> 4 & 15)).fact;
		return nitrogenium$board = b;
	}

	@Unique
	private static boolean nitrogenium$ticks(BlockState s) {
		return s.isRandomlyTicking() || s.getFluidState().isRandomlyTicking();
	}

	@Override
	public int nitrogenium$marks() {
		int m = nitrogenium$marks;
		return m != 0 && nitrogenium$epoch == Marks.epoch ? m : nitrogenium$look();
	}

	@Unique
	private int nitrogenium$look() {
		int[] m = {Marks.KNOWN};
		nitrogenium$epoch = Marks.epoch;
		// a full palette is not walked but answers yes at once: then everything is possible
		if (states.maybeHas(s -> {
			m[0] |= Marks.of(s);
			return false;
		})) m[0] = Marks.ALL;
		return nitrogenium$marks = m[0];
	}

	@Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("RETURN"))
	private void nitrogenium$set(int x, int y, int z, BlockState state, boolean lock, CallbackInfoReturnable<BlockState> cir) {
		if (nitrogenium$marks != 0) nitrogenium$marks |= Marks.of(state);
		Circuit.changed(cir.getReturnValue(), state);
		byte[] b = nitrogenium$board;
		if (b != null) b[y << 8 | z << 4 | x] = Circuit.of(state).fact;
		boolean on = nitrogenium$ticks(state);
		long[] t = nitrogenium$ticks;
		if (t != null) {
			int i = y << 8 | z << 4 | x;
			if (on) t[i >> 6] |= 1L << i;
			else t[i >> 6] &= ~(1L << i);
		}
		if (nitrogenium$soil != null) nitrogenium$soil.changed(nitrogenium$index, x, y, z, on, isRandomlyTicking());
	}

	@Inject(method = {"read", "recalcBlockCounts"}, at = @At("RETURN"))
	private void nitrogenium$read(CallbackInfo ci) {
		nitrogenium$marks = 0;
		nitrogenium$ticks = null;
		nitrogenium$board = null;
		if (nitrogenium$soil != null) nitrogenium$soil.forget();
		Circuit.structure++;
	}
}
