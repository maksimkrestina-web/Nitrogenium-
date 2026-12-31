package dev.nitrogenium.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.nitrogenium.governor.Budget;
import java.util.Deque;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game takes in the light of ten chunks in a frame, however long that is. */
@Mixin(ClientLevel.class)
public abstract class LightQueueMixin {
	@Inject(method = "pollLightUpdates", at = @At("HEAD"), require = 0)
	private void nitrogenium$begin(CallbackInfo ci) {
		Budget.lightBegin();
	}

	@WrapOperation(method = "pollLightUpdates", at = @At(value = "INVOKE", target = "Ljava/util/Deque;poll()Ljava/lang/Object;"), require = 0)
	private Object nitrogenium$enough(Deque<?> queue, Operation<Object> poll) {
		return Budget.lightEnough(queue.size()) ? null : poll.call(queue);
	}
}
