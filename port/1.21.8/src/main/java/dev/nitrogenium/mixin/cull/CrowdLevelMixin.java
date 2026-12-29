package dev.nitrogenium.mixin.cull;

import dev.nitrogenium.cull.Crowd;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bodies move at a tick, and come and go in between: {@link Crowd} looks at them again. */
@Mixin(ClientLevel.class)
public abstract class CrowdLevelMixin {
	@Inject(method = {"addEntity", "removeEntity", "tickEntities"}, at = @At("HEAD"))
	private void nitrogenium$stirred(CallbackInfo ci) {
		Crowd.stirred();
	}
}
