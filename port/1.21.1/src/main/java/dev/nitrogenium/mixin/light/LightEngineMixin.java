package dev.nitrogenium.mixin.light;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.nitrogenium.light.Glow;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.lighting.SkyLightEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Both walks of light, see {@link Glow}. */
@Mixin(LightEngine.class)
public abstract class LightEngineMixin implements Glow.Walker {
	@Shadow
	@Final
	private LongArrayFIFOQueue decreaseQueue;
	@Shadow
	@Final
	private LongArrayFIFOQueue increaseQueue;

	@Shadow
	protected abstract LightChunk getChunk(int x, int z);

	@Shadow
	protected abstract int getOpacity(BlockState s, BlockPos at);

	@Shadow
	protected abstract boolean shapeOccludes(long pa, BlockState a, long pb, BlockState b, Direction d);

	@Override
	public boolean nitrogenium$blocks(BlockState from, long a, BlockState to, long b, Direction d) {
		return shapeOccludes(a, from, b, to, d);
	}

	@Override
	public int nitrogenium$dims(BlockState s, long at) {
		return getOpacity(s, s.cache != null ? BlockPos.ZERO : BlockPos.of(at));
	}

	@Override
	public LightChunk nitrogenium$chunk(int x, int z) {
		return getChunk(x, z);
	}

	@Override
	public boolean nitrogenium$same(BlockState s) {
		return s.cache != null;
	}

	@WrapOperation(method = "runLightUpdates", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/lighting/LightEngine;propagateDecreases()I"))
	private int nitrogenium$walk(LightEngine<?, ?> me, Operation<Integer> original) {
		boolean sky = me.getClass() == SkyLightEngine.class;
		if (Glow.off || !sky && me.getClass() != BlockLightEngine.class) return original.call(me);
		return Glow.walk(me, sky, decreaseQueue, increaseQueue);
	}
}
