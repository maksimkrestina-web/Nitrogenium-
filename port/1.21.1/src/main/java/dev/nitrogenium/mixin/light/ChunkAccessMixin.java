package dev.nitrogenium.mixin.light;

import dev.nitrogenium.light.Glow;
import dev.nitrogenium.light.Lamps;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** See {@link Lamps}. */
@Mixin(ChunkAccess.class)
public abstract class ChunkAccessMixin {
	@Inject(method = "findBlockLightSources", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$lamps(BiConsumer<BlockPos, BlockState> to, CallbackInfo ci) {
		if (Glow.off) return;
		Lamps.find((ChunkAccess) (Object) this, to);
		ci.cancel();
	}
}
