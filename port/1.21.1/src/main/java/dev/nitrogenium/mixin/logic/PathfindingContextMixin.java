package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Road;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** See {@link Road}. Goes before others that look at the block first and then ask who knows it. */
@Mixin(value = PathfindingContext.class, priority = 500)
public abstract class PathfindingContextMixin implements Road.Traveller {
	@Shadow
	@Final
	private CollisionGetter level;
	@Unique
	private Road nitrogenium$road;

	@Override
	public Road nitrogenium$road() {
		Road r = nitrogenium$road;
		return r != null ? r : (nitrogenium$road = new Road(level));
	}

	@Inject(method = "getPathTypeFromState", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$kind(int x, int y, int z, CallbackInfoReturnable<PathType> cir) {
		PathType t = nitrogenium$road().at(x, y, z);
		if (t != null) cir.setReturnValue(t);
	}
}
