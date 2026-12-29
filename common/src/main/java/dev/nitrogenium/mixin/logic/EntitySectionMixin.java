package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Folk;
import dev.nitrogenium.logic.Housed;
import dev.nitrogenium.logic.Kinds;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Looks for the bodies of a section in a row of numbers. The order and the answers are the game's. */
@Mixin(EntitySection.class)
public abstract class EntitySectionMixin<T extends EntityAccess> implements Housed {
	@Unique
	private final Folk nitrogenium$folk = new Folk();

	@Override
	public Folk nitrogenium$folk() {
		return nitrogenium$folk;
	}

	@Inject(method = "add", at = @At("TAIL"))
	private void nitrogenium$add(T e, CallbackInfo ci) {
		nitrogenium$folk.add(e);
	}

	@Inject(method = "remove", at = @At("RETURN"))
	private void nitrogenium$remove(T e, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ()) nitrogenium$folk.remove(e);
	}

	@SuppressWarnings("unchecked")
	@Inject(method = "getEntities(Lnet/minecraft/world/phys/AABB;Lnet/minecraft/util/AbortableIterationConsumer;)Lnet/minecraft/util/AbortableIterationConsumer$Continuation;", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$find(AABB q, AbortableIterationConsumer<T> to, CallbackInfoReturnable<AbortableIterationConsumer.Continuation> cir) {
		Folk f = nitrogenium$folk;
		if (f.foreign) return;
		double x0 = q.minX, y0 = q.minY, z0 = q.minZ, x1 = q.maxX, y1 = q.maxY, z1 = q.maxZ;
		for (int i = 0, p = 0; i < f.size; i++, p += 6) {
			double[] b = f.box;
			if (b[p] < x1 && b[p + 3] > x0 && b[p + 1] < y1 && b[p + 4] > y0 && b[p + 2] < z1 && b[p + 5] > z0
					&& to.accept((T) f.who[i]).shouldAbort()) {
				cir.setReturnValue(AbortableIterationConsumer.Continuation.ABORT);
				return;
			}
		}
		cir.setReturnValue(AbortableIterationConsumer.Continuation.CONTINUE);
	}

	@SuppressWarnings("unchecked")
	@Inject(method = "getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;Lnet/minecraft/world/phys/AABB;Lnet/minecraft/util/AbortableIterationConsumer;)Lnet/minecraft/util/AbortableIterationConsumer$Continuation;", at = @At("HEAD"), cancellable = true)
	private <U extends T> void nitrogenium$find(EntityTypeTest<T, U> kind, AABB q, AbortableIterationConsumer<? super U> to, CallbackInfoReturnable<AbortableIterationConsumer.Continuation> cir) {
		Folk f = nitrogenium$folk;
		if (f.foreign) return;
		double x0 = q.minX, y0 = q.minY, z0 = q.minZ, x1 = q.maxX, y1 = q.maxY, z1 = q.maxZ;
		Class<?> base = kind.getBaseClass();
		if (!f.may(Kinds.of(base))) {
			cir.setReturnValue(AbortableIterationConsumer.Continuation.CONTINUE);
			return;
		}
		for (int i = 0, p = 0; i < f.size; i++, p += 6) {
			double[] b = f.box;
			if (!(b[p] < x1 && b[p + 3] > x0 && b[p + 1] < y1 && b[p + 4] > y0 && b[p + 2] < z1 && b[p + 5] > z0)) continue;
			EntityAccess e = f.who[i];
			if (!base.isInstance(e)) continue;
			U u = kind.tryCast((T) e);
			if (u != null && to.accept(u).shouldAbort()) {
				cir.setReturnValue(AbortableIterationConsumer.Continuation.ABORT);
				return;
			}
		}
		cir.setReturnValue(AbortableIterationConsumer.Continuation.CONTINUE);
	}
}
