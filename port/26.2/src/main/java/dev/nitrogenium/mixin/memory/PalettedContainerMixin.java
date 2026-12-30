package dev.nitrogenium.mixin.memory;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.util.ThreadingDetector;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Every section of a chunk carries a lock whose only use is to stop the game with a report if two threads write to it at
 * once: five objects, more than the numbers of a simple section take, and a lock on every change. A chunk belongs to one
 * thread at a time, and the game does not need the proof on every block.
 */
@Mixin(PalettedContainer.class)
public abstract class PalettedContainerMixin {
	@Unique
	private static final ThreadingDetector nitrogenium$ONE = new ThreadingDetector("PalettedContainer");

	@WrapOperation(method = "<init>*", at = @At(value = "NEW", target = "(Ljava/lang/String;)Lnet/minecraft/util/ThreadingDetector;"))
	private ThreadingDetector nitrogenium$one(String name, Operation<ThreadingDetector> make) {
		return nitrogenium$ONE;
	}

	/**
	 * @author Nitrogenium
	 * @reason no lock on every block
	 */
	@Overwrite
	public void acquire() {
	}

	/**
	 * @author Nitrogenium
	 * @reason no lock on every block
	 */
	@Overwrite
	public void release() {
	}
}
