package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Near;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedStoneWireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** See {@link dev.nitrogenium.logic.Current}. */
@Mixin(RedStoneWireBlock.class)
public abstract class RedStoneWireBlockMixin {
	@Inject(method = "calculateTargetStrength", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$strength(Level level, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
		if ((Object) this == Blocks.REDSTONE_WIRE && level instanceof ServerLevel s && s.getServer().isSameThread()) cir.setReturnValue(((Near) level).nitrogenium$current().strength(pos));
	}
}
