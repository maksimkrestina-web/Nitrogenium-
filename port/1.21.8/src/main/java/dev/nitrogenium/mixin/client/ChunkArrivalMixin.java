package dev.nitrogenium.mixin.client;

import dev.nitrogenium.governor.Budget;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ChunkArrivalMixin {
	@Inject(method = "handleLevelChunkWithLight", at = @At("RETURN"), require = 0)
	private void nitrogenium$unpacked(CallbackInfo ci) {
		Budget.unpacked();
	}
}
