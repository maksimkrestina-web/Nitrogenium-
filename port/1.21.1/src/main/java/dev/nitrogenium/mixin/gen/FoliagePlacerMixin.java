package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Grove;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The game asks three times what is there before it puts a leaf. */
@Mixin(FoliagePlacer.class)
public abstract class FoliagePlacerMixin {
	@Inject(method = "tryPlaceLeaf", at = @At("HEAD"), cancellable = true)
	private static void nitrogenium$leaf(LevelSimulatedReader level, FoliagePlacer.FoliageSetter to, RandomSource random, TreeConfiguration tree, BlockPos at, CallbackInfoReturnable<Boolean> cir) {
		if (Grove.off || !(level instanceof WorldGenRegion r)) return;
		BlockState here = r.getBlockState(at);
		if (!Grove.room(here)) {
			cir.setReturnValue(false);
			return;
		}
		BlockState leaf = tree.foliageProvider.getState(random, at);
		if (leaf.hasProperty(BlockStateProperties.WATERLOGGED)) {
			boolean wet = here.getFluidState().isSourceOfType(Fluids.WATER);
			if (leaf.getValue(BlockStateProperties.WATERLOGGED) != wet) leaf = leaf.setValue(BlockStateProperties.WATERLOGGED, wet);
		}
		to.set(at, leaf);
		cir.setReturnValue(true);
	}
}
