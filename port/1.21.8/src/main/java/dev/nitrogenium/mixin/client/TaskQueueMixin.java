package dev.nitrogenium.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.nitrogenium.governor.Budget;
import net.minecraft.client.Minecraft;
import net.minecraft.util.thread.BlockableEventLoop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A heap of new chunks is unpacked over the frames of a tick instead of in one of them. What the server sends lies among the client's tasks. */
@Mixin(BlockableEventLoop.class)
public abstract class TaskQueueMixin {
	@Inject(method = "runAllTasks", at = @At("HEAD"), require = 0)
	private void nitrogenium$begin(CallbackInfo ci) {
		if ((Object) this instanceof Minecraft) Budget.packetsBegin();
	}

	@WrapOperation(method = "runAllTasks", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/thread/BlockableEventLoop;pollTask()Z"), require = 0)
	private boolean nitrogenium$enough(BlockableEventLoop<?> loop, Operation<Boolean> poll) {
		if (!((Object) this instanceof Minecraft)) return poll.call(loop);
		if (Budget.packetsEnough()) return false;
		boolean more = poll.call(loop);
		if (!more) Budget.packetsDone();
		return more;
	}
}
