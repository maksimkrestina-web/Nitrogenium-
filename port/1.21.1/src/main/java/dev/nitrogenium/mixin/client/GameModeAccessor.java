package dev.nitrogenium.mixin.client;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A film with the interface shows it as the player has it, who is a spectator meanwhile. */
@Mixin(MultiPlayerGameMode.class)
public interface GameModeAccessor {
	@Accessor("localPlayerMode")
	void nitrogenium$mode(GameType mode);
}
