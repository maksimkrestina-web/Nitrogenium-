package dev.nitrogenium.mixin.start;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFixer;
import com.mojang.datafixers.DataFixerBuilder;
import dev.nitrogenium.start.LazyFixer;
import net.minecraft.util.datafix.DataFixers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

/** What reads worlds of older versions is set up when there is one, see {@link LazyFixer}. */
@Mixin(DataFixers.class)
public abstract class DataFixersMixin {
	@Unique
	private static LazyFixer nitrogenium$fixer;

	@Shadow
	private static DataFixerBuilder.Result createFixerUpper() {
		throw new AssertionError();
	}

	@WrapOperation(method = "<clinit>", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/datafix/DataFixers;createFixerUpper()Lcom/mojang/datafixers/DataFixerBuilder$Result;"))
	private static DataFixerBuilder.Result nitrogenium$later(Operation<DataFixerBuilder.Result> now) {
		nitrogenium$fixer = new LazyFixer(() -> createFixerUpper().fixer());
		return null;
	}

	@Inject(method = "getDataFixer", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$fixer(CallbackInfoReturnable<DataFixer> cir) {
		if (nitrogenium$fixer != null) cir.setReturnValue(nitrogenium$fixer);
	}

	/** Rules for the list of worlds are worked out ahead of time by the game; those of this version need none. */
	@Inject(method = "optimize", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$notNow(Set<DSL.TypeReference> types, CallbackInfoReturnable<CompletableFuture<?>> cir) {
		if (nitrogenium$fixer != null) cir.setReturnValue(CompletableFuture.completedFuture(null));
	}
}
