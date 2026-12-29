package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Folk;
import dev.nitrogenium.logic.Housed;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.core.SectionPos;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Goes straight to the few sections around a box; the game walks a sorted tree for them. The order stays the same. */
@Mixin(EntitySectionStorage.class)
public abstract class EntitySectionStorageMixin<T extends EntityAccess> implements Folk.Town {
	@Shadow
	@Final
	private Long2ObjectMap<EntitySection<T>> sections;
	@Unique
	private int nitrogenium$hard;

	@Override
	public int nitrogenium$hard() {
		return nitrogenium$hard;
	}

	@Override
	public void nitrogenium$hard(int more) {
		nitrogenium$hard += more;
	}

	@Inject(method = "createSection", at = @At("RETURN"))
	private void nitrogenium$create(long at, CallbackInfoReturnable<EntitySection<T>> cir) {
		((Housed) cir.getReturnValue()).nitrogenium$folk().town = this;
	}

	@Override
	public boolean nitrogenium$hardIn(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		int x0 = Mth.floor(minX - 2.0) >> 4, y0 = Mth.floor(minY - 4.0) >> 4, z0 = Mth.floor(minZ - 2.0) >> 4;
		int x1 = Mth.floor(maxX + 2.0) >> 4, y1 = Mth.floor(maxY) >> 4, z1 = Mth.floor(maxZ + 2.0) >> 4;
		if ((long) (x1 - x0 + 1) * (y1 - y0 + 1) * (z1 - z0 + 1) > 256) return true;
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				for (int y = y0; y <= y1; y++) {
					EntitySection<T> s = sections.get(SectionPos.asLong(x, y, z));
					if (s != null && ((Housed) s).nitrogenium$folk().hard != 0) return true;
				}
			}
		}
		return false;
	}

	@Inject(method = "forEachAccessibleNonEmptySection", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$near(AABB q, AbortableIterationConsumer<EntitySection<T>> to, CallbackInfo ci) {
		int x0 = SectionPos.posToSectionCoord(q.minX - 2.0), y0 = SectionPos.posToSectionCoord(q.minY - 4.0), z0 = SectionPos.posToSectionCoord(q.minZ - 2.0);
		int x1 = SectionPos.posToSectionCoord(q.maxX + 2.0), y1 = SectionPos.posToSectionCoord(q.maxY + 0.0), z1 = SectionPos.posToSectionCoord(q.maxZ + 2.0);
		int nz = z1 - z0 + 1, ny = y1 - y0 + 1;
		long cells = (long) (x1 - x0 + 1) * nz * ny;
		if (x1 < x0 || nz <= 0 || ny <= 0 || cells > 128 && cells > sections.size()) return;
		ci.cancel();
		// the tree is sorted by the packed position, where numbers below zero come after the others
		int zs = z0 < 0 && z1 >= 0 ? -z0 : 0, ys = y0 < 0 && y1 >= 0 ? -y0 : 0;
		for (int x = x0; x <= x1; x++) {
			for (int k = 0; k < nz; k++) {
				int z = z0 + (k + zs < nz ? k + zs : k + zs - nz);
				for (int l = 0; l < ny; l++) {
					EntitySection<T> s = sections.get(SectionPos.asLong(x, y0 + (l + ys < ny ? l + ys : l + ys - ny), z));
					if (s != null && !s.isEmpty() && s.getStatus().isAccessible() && to.accept(s).shouldAbort()) return;
				}
			}
		}
	}
}
