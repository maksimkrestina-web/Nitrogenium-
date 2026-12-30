package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Haunts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiSection;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

/** Beds and workplaces around a place, in the game's order, from the few sections that have any. */
@Mixin(PoiManager.class)
public abstract class PoiManagerMixin {
	@Inject(method = "getInSquare", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$square(Predicate<Holder<PoiType>> kind, BlockPos at, int r, PoiManager.Occupancy state, CallbackInfoReturnable<Stream<PoiRecord>> cir) {
		int j = Math.floorDiv(r, 16) + 1, cx = at.getX() >> 4, cz = at.getZ() >> 4;
		List<PoiRecord> out = null;
		Predicate<? super PoiRecord> free = state.getTest();
		for (int z = cz - j; z <= cz + j; z++) {
			for (int x = cx - j; x <= cx + j; x++) {
				for (Object o : ((Haunts) this).nitrogenium$column(x, z)) {
					for (Map.Entry<Holder<PoiType>, Set<PoiRecord>> e : ((PoiSection) o).byType.entrySet()) {
						if (!kind.test(e.getKey())) continue;
						for (PoiRecord p : e.getValue()) {
							BlockPos b = p.getPos();
							if (!free.test(p) || Math.abs(b.getX() - at.getX()) > r || Math.abs(b.getZ() - at.getZ()) > r) continue;
							if (out == null) out = new ArrayList<>();
							out.add(p);
						}
					}
				}
			}
		}
		cir.setReturnValue(out == null ? Stream.empty() : out.stream());
	}
}
