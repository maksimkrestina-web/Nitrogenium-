package dev.nitrogenium.mixin.client;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The open screen without telling it that it is closed: a film is drawn without it, the frame after that with it again. */
@Mixin(Gui.class)
public interface GuiAccessor {
	@Accessor("screen")
	void nitrogenium$screen(Screen screen);
}
