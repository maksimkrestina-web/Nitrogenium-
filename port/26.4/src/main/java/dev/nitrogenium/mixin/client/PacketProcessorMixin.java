package dev.nitrogenium.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.nitrogenium.governor.Budget;
import net.minecraft.client.Minecraft;
import net.minecraft.network.PacketProcessor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A heap of new chunks is unpacked over the frames of a tick instead of in one of them; the server has a processor of its own. */
@Mixin(PacketProcessor.class)
public abstract class PacketProcessorMixin {
	@Shadow
	@Final
	private Thread runningThread;

	private boolean nitrogenium$client() {
		return runningThread == Thread.currentThread() && Minecraft.getInstance() != null && Minecraft.getInstance().isSameThread();
	}

	@Inject(method = "processQueuedPackets", at = @At("HEAD"), require = 0)
	private void nitrogenium$begin(CallbackInfo ci) {
		if (nitrogenium$client()) Budget.packetsBegin();
	}

	@ModifyExpressionValue(method = "processQueuedPackets", at = @At(value = "INVOKE", target = "Ljava/util/Queue;isEmpty()Z"), require = 0)
	private boolean nitrogenium$enough(boolean empty) {
		if (!nitrogenium$client()) return empty;
		if (empty) Budget.packetsDone();
		return empty || Budget.packetsEnough();
	}
}
