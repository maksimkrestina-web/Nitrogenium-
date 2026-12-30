package dev.nitrogenium.mixin.gen;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.nitrogenium.gen.Engine;
import dev.nitrogenium.gen.Made;
import dev.nitrogenium.gen.Water;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.OreVeinifier;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.material.MaterialRuleList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * For every chunk, and for every height a building asks about, the game copies its whole tree of density functions.
 * Where the mod's generator does the work, the copy is not made; should somebody else want to walk through the chunk
 * the game's way after all, it is made then.
 */
@Mixin(NoiseChunk.class)
public abstract class NoiseChunkMixin implements Made {
	@Unique
	private Engine nitrogenium$engine;
	@Unique
	private boolean nitrogenium$bare;
	@Shadow
	@Final
	private Aquifer aquifer;
	@Shadow
	@Final
	private DensityFunctions.BeardifierOrMarker beardifier;
	@Shadow
	@Final
	@Mutable
	private NoiseChunk.BlockStateFiller blockStateRule;
	@Shadow
	@Final
	int firstNoiseX;
	@Shadow
	@Final
	int firstNoiseZ;
	@Shadow
	@Final
	int noiseSizeXZ;

	@Shadow
	protected abstract DensityFunction wrap(DensityFunction f);

	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/NoiseRouter;mapAll(Lnet/minecraft/world/level/levelgen/DensityFunction$Visitor;)Lnet/minecraft/world/level/levelgen/NoiseRouter;"))
	private NoiseRouter nitrogenium$noCopy(NoiseRouter router, DensityFunction.Visitor visitor, Operation<NoiseRouter> original, @Local(argsOnly = true) RandomState random, @Local(argsOnly = true) NoiseGeneratorSettings settings,
			@Local(argsOnly = true) NoiseSettings noise, @Local(argsOnly = true) Blender blender) {
		Engine e = blender == Blender.empty() ? Engine.of(random, settings) : null;
		if (e == null || !e.covers(noise)) return original.call(router, visitor);
		nitrogenium$engine = e;
		nitrogenium$bare = true;
		return router;
	}

	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/Aquifer;create(Lnet/minecraft/world/level/levelgen/NoiseChunk;Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/world/level/levelgen/NoiseRouter;Lnet/minecraft/world/level/levelgen/PositionalRandomFactory;IILnet/minecraft/world/level/levelgen/Aquifer$FluidPicker;)Lnet/minecraft/world/level/levelgen/Aquifer;"))
	private Aquifer nitrogenium$water(NoiseChunk self, ChunkPos pos, NoiseRouter router, PositionalRandomFactory random, int minY, int height, Aquifer.FluidPicker open, Operation<Aquifer> original) {
		Engine e = nitrogenium$engine;
		return e == null ? original.call(self, pos, router, random, minY, height, open) : new Water(e, pos.x, pos.z, firstNoiseX, firstNoiseZ, noiseSizeXZ + 1, open);
	}

	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/DensityFunction;mapAll(Lnet/minecraft/world/level/levelgen/DensityFunction$Visitor;)Lnet/minecraft/world/level/levelgen/DensityFunction;"))
	private DensityFunction nitrogenium$noTree(DensityFunction f, DensityFunction.Visitor visitor, Operation<DensityFunction> original) {
		return nitrogenium$bare ? f : original.call(f, visitor);
	}

	@Inject(method = "initializeForFirstCellX", at = @At("HEAD"))
	private void nitrogenium$dress(CallbackInfo ci) {
		if (!nitrogenium$bare) return;
		nitrogenium$bare = false;
		RandomState random = nitrogenium$engine.random();
		NoiseRouter r = random.router().mapAll(this::wrap);
		Aquifer water = aquifer;
		DensityFunction all = DensityFunctions.cacheAllInCell(DensityFunctions.add(r.finalDensity(), DensityFunctions.BeardifierMarker.INSTANCE)).mapAll(this::wrap);
		List<NoiseChunk.BlockStateFiller> l = new ArrayList<>();
		l.add(c -> water.computeSubstance(c, all.compute(c)));
		if (nitrogenium$engine.hasVeins()) l.add(OreVeinifier.create(r.veinToggle(), r.veinRidged(), r.veinGap(), random.oreRandom()));
		blockStateRule = new MaterialRuleList(l.toArray(new NoiseChunk.BlockStateFiller[0]));
	}

	@Inject(method = "preliminarySurfaceLevel", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$ground(int x, int z, CallbackInfoReturnable<Integer> cir) {
		Engine e = nitrogenium$engine;
		if (e != null) cir.setReturnValue(e.ground(x >> 2, z >> 2));
	}

	@Inject(method = "cachedClimateSampler", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$climate(NoiseRouter router, List<Climate.ParameterPoint> spawn, CallbackInfoReturnable<Climate.Sampler> cir) {
		Climate.Sampler s = nitrogenium$engine == null ? null : nitrogenium$engine.sampler();
		if (s != null) cir.setReturnValue(s);
	}

	@Override
	public Engine nitrogenium$engine() {
		return nitrogenium$engine;
	}

	@Override
	public DensityFunctions.BeardifierOrMarker nitrogenium$beard() {
		return beardifier;
	}
}
