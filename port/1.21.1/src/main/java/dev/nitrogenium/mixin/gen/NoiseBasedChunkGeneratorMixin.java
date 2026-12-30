package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Beard;
import dev.nitrogenium.gen.Engine;
import dev.nitrogenium.gen.Made;
import dev.nitrogenium.gen.Water;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.apache.commons.lang3.mutable.MutableObject;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.OptionalInt;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Rock, hollows, water and veins of a chunk, and the height of the ground for buildings, from the mod's generator. */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseBasedChunkGeneratorMixin {
	@Shadow
	@Final
	private Holder<NoiseGeneratorSettings> settings;
	@Shadow
	@Final
	private Supplier<Aquifer.FluidPicker> globalFluidPicker;

	@Shadow
	protected abstract NoiseChunk createNoiseChunk(ChunkAccess chunk, StructureManager structures, Blender blender, RandomState random);

	/** The open water of the game itself depends on the height alone. */
	@Unique
	private static boolean nitrogenium$plain(Aquifer.FluidPicker p) {
		return p.getClass().getName().startsWith(NoiseBasedChunkGenerator.class.getName());
	}

	@Inject(method = "doFill", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$fill(Blender blender, StructureManager structures, RandomState random, ChunkAccess chunk, int minCell, int cells, CallbackInfoReturnable<ChunkAccess> cir) {
		Aquifer.FluidPicker open = globalFluidPicker.get();
		if (blender != Blender.empty() || !nitrogenium$plain(open) || SharedConstants.debugVoidTerrain(chunk.getPos())) return;
		NoiseChunk made = chunk.getOrCreateNoiseChunk(c -> createNoiseChunk(c, structures, blender, random));
		Engine e = ((Made) made).nitrogenium$engine();
		if (e == null || !e.fits(chunk, cells)) return;
		Beard beard = Beard.of(((Made) made).nitrogenium$beard());
		e.filler().fill(chunk, made.aquifer() instanceof Water w ? w : null, open, beard);
		cir.setReturnValue(chunk);
	}

	@Inject(method = "iterateNoiseColumn", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$column(LevelHeightAccessor level, RandomState random, int x, int z, MutableObject<NoiseColumn> column, Predicate<BlockState> wanted, CallbackInfoReturnable<OptionalInt> cir) {
		Aquifer.FluidPicker open = globalFluidPicker.get();
		NoiseGeneratorSettings s = settings.value();
		Engine e = Engine.of(random, s);
		if (e == null || !nitrogenium$plain(open) || !e.covers(s.noiseSettings().clampToHeightAccessor(level))) return;
		BlockState[] all = column == null ? null : new BlockState[s.noiseSettings().height()];
		if (all != null) column.setValue(new NoiseColumn(s.noiseSettings().minY(), all));
		int y = e.filler().column(x, z, open, all, wanted, Integer.MIN_VALUE);
		cir.setReturnValue(y == Integer.MIN_VALUE ? OptionalInt.empty() : OptionalInt.of(y));
	}
}
