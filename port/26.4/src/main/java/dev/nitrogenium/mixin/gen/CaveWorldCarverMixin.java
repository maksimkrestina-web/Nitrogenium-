package dev.nitrogenium.mixin.gen;

import dev.nitrogenium.gen.Burrow;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.CarverOutput;
import net.minecraft.world.level.levelgen.carver.CaveWorldCarver;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** See {@link Burrow}. */
@Mixin(CaveWorldCarver.class)
public abstract class CaveWorldCarverMixin {
	@Inject(method = "createTunnel", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$dig(ChunkPos pos, long seed, double x, double y, double z, double wider, double higher, float wide, float turn, float lean, int from, int steps, double high,
			CarverOutput to, WorldCarver.CarveSkipChecker skip, CallbackInfo ci) {
		if (Burrow.off || from != 0) return;
		ci.cancel();
		nitrogenium$follow(Burrow.of(seed, x, y, z, wide, turn, lean, steps), pos, wider, higher, high, to, skip);
	}

	@Unique
	private static void nitrogenium$follow(Burrow b, ChunkPos pos, double wider, double higher, double high, CarverOutput to, WorldCarver.CarveSkipChecker skip) {
		double mx = pos.getMiddleBlockX(), mz = pos.getMiddleBlockZ();
		double[] at = b.at;
		for (int i = 0; i < b.step.length; i++) {
			double x = at[i * 4], z = at[i * 4 + 2];
			if (!WorldCarver.canReach(pos, x, z, b.step[i], b.steps, b.wide)) return;
			double half = at[i * 4 + 3], w = half * wider, far = 16.0 + w * 2.0;
			if (Math.abs(x - mx) > far || Math.abs(z - mz) > far) continue;
			WorldCarver.carveEllipsoid(pos, x, at[i * 4 + 1], z, w, half * high * higher, to, skip);
		}
		if (b.left == null) return;
		nitrogenium$follow(b.left, pos, wider, higher, 1.0, to, skip);
		nitrogenium$follow(b.right, pos, wider, higher, 1.0, to, skip);
	}
}
