package dev.nitrogenium.mixin.gen;

import com.mojang.serialization.Codec;
import dev.nitrogenium.gen.Burrow;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.carver.CarvingContext;
import net.minecraft.world.level.levelgen.carver.CaveCarverConfiguration;
import net.minecraft.world.level.levelgen.carver.CaveWorldCarver;
import net.minecraft.world.level.levelgen.carver.NetherWorldCarver;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** See {@link Burrow}. */
@Mixin(CaveWorldCarver.class)
public abstract class CaveWorldCarverMixin extends WorldCarver<CaveCarverConfiguration> {
	private CaveWorldCarverMixin(Codec<CaveCarverConfiguration> codec) {
		super(codec);
	}

	@Inject(method = "createTunnel", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$dig(CarvingContext context, CaveCarverConfiguration cave, ChunkAccess chunk, Function<BlockPos, Holder<Biome>> biomes, long seed, Aquifer water, double x, double y, double z,
			double wider, double higher, float wide, float turn, float lean, int from, int steps, double high, CarvingMask mask, WorldCarver.CarveSkipChecker skip, CallbackInfo ci) {
		if (Burrow.off || from != 0 || ((Object) this).getClass() != CaveWorldCarver.class && ((Object) this).getClass() != NetherWorldCarver.class) return;
		ci.cancel();
		nitrogenium$follow(Burrow.of(seed, x, y, z, wide, turn, lean, steps), context, cave, chunk, biomes, water, wider, higher, high, mask, skip);
	}

	@Unique
	private void nitrogenium$follow(Burrow b, CarvingContext context, CaveCarverConfiguration cave, ChunkAccess chunk, Function<BlockPos, Holder<Biome>> biomes, Aquifer water, double wider, double higher, double high, CarvingMask mask, WorldCarver.CarveSkipChecker skip) {
		ChunkPos pos = chunk.getPos();
		double mx = pos.getMiddleBlockX(), mz = pos.getMiddleBlockZ();
		double[] at = b.at;
		for (int i = 0; i < b.step.length; i++) {
			double x = at[i * 4], z = at[i * 4 + 2];
			if (!canReach(pos, x, z, b.step[i], b.steps, b.wide)) return;
			double half = at[i * 4 + 3], w = half * wider, far = 16.0 + w * 2.0;
			if (Math.abs(x - mx) > far || Math.abs(z - mz) > far) continue;
			carveEllipsoid(context, cave, chunk, biomes, water, x, at[i * 4 + 1], z, w, half * high * higher, mask, skip);
		}
		if (b.left == null) return;
		nitrogenium$follow(b.left, context, cave, chunk, biomes, water, wider, higher, 1.0, mask, skip);
		nitrogenium$follow(b.right, context, cave, chunk, biomes, water, wider, higher, 1.0, mask, skip);
	}
}
