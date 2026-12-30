package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Near;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.redstone.DefaultRedstoneWireEvaluator;
import net.minecraft.world.level.redstone.RedstoneWireEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** See {@link dev.nitrogenium.logic.Current}. */
@Mixin(DefaultRedstoneWireEvaluator.class)
public abstract class DefaultRedstoneWireEvaluatorMixin extends RedstoneWireEvaluator {
	private DefaultRedstoneWireEvaluatorMixin(RedstoneWireBlock block) {
		super(block);
	}

	@Inject(method = "calculateTargetStrength", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$strength(Level level, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
		if (wireBlock == Blocks.REDSTONE_WIRE && level instanceof ServerLevel s && s.getServer().isSameThread()) cir.setReturnValue(((Near) level).nitrogenium$current().strength(pos));
	}
}
