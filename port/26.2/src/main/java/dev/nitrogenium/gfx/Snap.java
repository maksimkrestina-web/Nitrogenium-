package dev.nitrogenium.gfx;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

import java.util.function.Consumer;

/** What is on the window at the moment as an image; who takes it has to close it. */
public final class Snap {
	private Snap() {
	}

	public static void take(Minecraft client, Consumer<NativeImage> then) {
		Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), then);
	}
}
