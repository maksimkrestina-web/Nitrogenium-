package dev.nitrogenium.mixin.start;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFixer;
import com.mojang.datafixers.DataFixerBuilder;
import dev.nitrogenium.start.LazyFileFixer;
import dev.nitrogenium.start.LazyFixer;
import net.minecraft.SharedConstants;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.filefix.FileFixerUpper;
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
	@Unique
	private static LazyFileFixer nitrogenium$files;
	/** The fixer and the file fixer, once somebody has needed them. */
	@Unique
	private static Object[] nitrogenium$both;

	@Shadow
	private static void addFixers(DataFixerBuilder data, FileFixerUpper.Builder files) {
		throw new AssertionError();
	}

	@Unique
	private static synchronized Object[] nitrogenium$both() {
		if (nitrogenium$both == null) {
			int version = SharedConstants.getCurrentVersion().dataVersion().version();
			DataFixerBuilder data = new DataFixerBuilder(version);
			FileFixerUpper.Builder files = new FileFixerUpper.Builder(version);
			addFixers(data, files);
			DataFixerBuilder.Result made = data.build();
			nitrogenium$both = new Object[]{made.fixer(), files.build(made)};
		}
		return nitrogenium$both;
	}

	@WrapOperation(method = "<clinit>", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/datafix/DataFixers;addFixers(Lcom/mojang/datafixers/DataFixerBuilder;Lnet/minecraft/util/filefix/FileFixerUpper$Builder;)V"))
	private static void nitrogenium$later(DataFixerBuilder data, FileFixerUpper.Builder files, Operation<Void> now) {
		nitrogenium$fixer = new LazyFixer(() -> (DataFixer) nitrogenium$both()[0]);
		nitrogenium$files = new LazyFileFixer(() -> (FileFixerUpper) nitrogenium$both()[1]);
	}

	@Inject(method = "getDataFixer", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$fixer(CallbackInfoReturnable<DataFixer> cir) {
		if (nitrogenium$fixer != null) cir.setReturnValue(nitrogenium$fixer);
	}

	@Inject(method = "getFileFixer", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$files(CallbackInfoReturnable<FileFixerUpper> cir) {
		if (nitrogenium$files != null) cir.setReturnValue(nitrogenium$files);
	}

	/** Rules for the list of worlds are worked out ahead of time by the game; those of this version need none. */
	@Inject(method = "optimize", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$notNow(Set<DSL.TypeReference> types, CallbackInfoReturnable<CompletableFuture<?>> cir) {
		if (nitrogenium$fixer != null) cir.setReturnValue(CompletableFuture.completedFuture(null));
	}
}
