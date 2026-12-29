package dev.nitrogenium.mixin.logic;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.nitrogenium.logic.Circuit;
import dev.nitrogenium.logic.Near;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** A block is told to look at its neighbour; most have no shape to change, and dust mostly has the right one. */
@Mixin(targets = "net.minecraft.world.level.redstone.CollectingNeighborUpdater$ShapeUpdate")
public abstract class ShapeUpdateMixin {
	@Shadow
	@Final
	private Direction direction;
	@Shadow
	@Final
	private BlockPos pos;

	@WrapMethod(method = "runNext")
	private boolean nitrogenium$look(Level level, Operation<Boolean> original) {
		if (!(level instanceof ServerLevel s) || !s.getServer().isSameThread()) return original.call(level);
		if (((Near) level).nitrogenium$current().settled(pos, direction)) return false;
		int before = Circuit.structure;
		boolean more = original.call(level);
		if (Circuit.structure == before) ((Near) level).nitrogenium$current().settle(pos, direction);
		return more;
	}
}
