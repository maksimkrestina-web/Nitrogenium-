package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Roll;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.TickingTracker;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** See {@link Roll}. */
@Mixin(DistanceManager.class)
public abstract class DistanceManagerMixin implements Roll.Players {
	@Shadow
	@Final
	private TickingTracker tickingTicketsTracker;

	/** Nobody asks in this version. */
	@Override
	public int nitrogenium$steps() {
		return 0;
	}

	@Override
	public int nitrogenium$moves() {
		return ((Roll.Range) tickingTicketsTracker).nitrogenium$moves();
	}
}
