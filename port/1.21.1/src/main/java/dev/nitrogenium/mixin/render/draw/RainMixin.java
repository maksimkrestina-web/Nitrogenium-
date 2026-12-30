package dev.nitrogenium.mixin.render.draw;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.nitrogenium.render.weather.Rain;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Rain and snow remember what they were told about each place, see {@link Rain}. */
@Mixin(LevelRenderer.class)
public abstract class RainMixin {
	@Shadow
	private ClientLevel level;
	@Shadow
	private int ticks;
	@Unique
	private final Rain nitrogenium$rain = new Rain();

	@Inject(method = "renderSnowAndRain", at = @At("HEAD"))
	private void nitrogenium$frame(CallbackInfo ci) {
		if (level != null) nitrogenium$rain.frame(level, ticks);
	}

	@WrapOperation(method = "renderSnowAndRain", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBiome(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Holder;"))
	private Holder<Biome> nitrogenium$biome(Level level, BlockPos pos, Operation<Holder<Biome>> ask) {
		return nitrogenium$rain.biome(level, pos, ask);
	}

	@WrapOperation(method = "renderSnowAndRain", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"))
	private int nitrogenium$ground(Level level, Heightmap.Types type, int x, int z, Operation<Integer> ask) {
		return nitrogenium$rain.ground(level, type, x, z, ask);
	}

	@WrapOperation(method = "renderSnowAndRain", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;getLightColor(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;)I"))
	private int nitrogenium$light(BlockAndTintGetter level, BlockPos pos, Operation<Integer> ask) {
		return nitrogenium$rain.light(level, pos, ask);
	}
}
