package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Marks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game works out its own facts about a state again when data packs are loaded; ours go with them. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {
	@Inject(method = "initCache", at = @At("TAIL"))
	private void nitrogenium$forget(CallbackInfo ci) {
		if ((Object) this instanceof Marks.Forgetful f) f.nitrogenium$forget();
	}
}
