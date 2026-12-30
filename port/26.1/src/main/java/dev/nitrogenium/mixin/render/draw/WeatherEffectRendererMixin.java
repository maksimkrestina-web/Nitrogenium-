package dev.nitrogenium.mixin.render.draw;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.nitrogenium.render.light.Lighting;
import dev.nitrogenium.render.weather.Rain;
import dev.nitrogenium.render.weather.Sheets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Rain and snow remember what they were told about each place, see {@link Rain}. */
@Mixin(WeatherEffectRenderer.class)
public abstract class WeatherEffectRendererMixin {
	@Shadow
	@Final
	private float[] columnSizeX;
	@Shadow
	@Final
	private float[] columnSizeZ;
	@Unique
	private final Rain nitrogenium$rain = new Rain();

	@Shadow
	private Biome.Precipitation getPrecipitationAt(Level level, BlockPos pos) {
		throw new AssertionError();
	}

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$columns(Level level, int ticks, float part, Vec3 camera, WeatherRenderState to, CallbackInfo ci) {
		ci.cancel();
		to.intensity = level.getRainLevel(part);
		if (to.intensity <= 0.0F || Lighting.hidesWeather()) return;
		to.radius = Minecraft.getInstance().options.weatherRadius().get();
		nitrogenium$rain.columns(level, ticks, part, ticks + part, Mth.floor(camera.x), Mth.floor(camera.y), Mth.floor(camera.z), to.radius, this::getPrecipitationAt,
				(snow, x, z, bottom, top, u, v, light) -> (snow ? to.snowColumns : to.rainColumns).add(new WeatherEffectRenderer.ColumnInstance(x, z, bottom, top, u, v, light)));
	}

	@Inject(method = "renderInstances", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$sheets(VertexConsumer out, List<WeatherEffectRenderer.ColumnInstance> columns, Vec3 camera, float near, int radius, float strength, CallbackInfo ci) {
		if (Sheets.write(out, columns, camera, near, radius, strength, columnSizeX, columnSizeZ)) ci.cancel();
	}
}
