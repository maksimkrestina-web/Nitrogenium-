package dev.nitrogenium.mixin.logic;

import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.atomic.AtomicInteger;

/** The game asks its thread for the profiler at every chunk and every entity; while nobody profiles, one number answers. */
@Mixin(Profiler.class)
public abstract class ProfilerMixin {
	/** Profilers in use that really write something down. */
	@Unique
	private static final AtomicInteger nitrogenium$real = new AtomicInteger();
	@Shadow
	@Final
	private static ThreadLocal<ProfilerFiller> ACTIVE;

	@Shadow
	private static ProfilerFiller getDefaultFiller() {
		throw new AssertionError();
	}

	@Inject(method = "startUsing", at = @At("TAIL"))
	private static void nitrogenium$start(ProfilerFiller filler, CallbackInfo ci) {
		if (ACTIVE.get() != InactiveProfiler.INSTANCE) nitrogenium$real.incrementAndGet();
	}

	@Inject(method = "stopUsing", at = @At("HEAD"))
	private static void nitrogenium$stop(CallbackInfo ci) {
		ProfilerFiller f = ACTIVE.get();
		if (f != null && f != InactiveProfiler.INSTANCE) nitrogenium$real.decrementAndGet();
	}

	@Inject(method = "get", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$get(CallbackInfoReturnable<ProfilerFiller> cir) {
		if (nitrogenium$real.get() == 0) cir.setReturnValue(getDefaultFiller());
	}
}
