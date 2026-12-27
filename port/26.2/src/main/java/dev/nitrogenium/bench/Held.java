package dev.nitrogenium.bench;

import dev.nitrogenium.config.NitrogeniumConfig;
import net.minecraft.client.Minecraft;

/**
 * The player's own settings while something is measured with others: nothing of those reaches the disk, and everything is as it was
 * when the measurement ends, however it ends.
 */
final class Held {
	final NitrogeniumConfig config;
	final int distance, simulation;
	private final int limit;
	private final boolean vsync;
	private final double x, y, z;
	final float yaw, pitch;

	Held(Minecraft client) {
		config = NitrogeniumConfig.get();
		NitrogeniumConfig.save();
		NitrogeniumConfig.holdSaving(true);
		limit = client.options.framerateLimit().get();
		vsync = client.options.enableVsync().get();
		distance = client.options.renderDistance().get();
		simulation = client.options.simulationDistance().get();
		x = client.player.getX();
		y = client.player.getY();
		z = client.player.getZ();
		yaw = client.player.getYRot();
		pitch = client.player.getXRot();
		client.options.framerateLimit().set(260);
		client.options.enableVsync().set(false);
	}

	/** Settings to measure with: the player's, without what changes by itself. */
	NitrogeniumConfig steady() {
		NitrogeniumConfig c = config.copy();
		c.governorEnabled = false;
		c.dynamicResolution = false;
		c.backgroundFpsLimit = 0;
		return c;
	}

	/** Why it cannot go on, or null. */
	static String cancelled(Minecraft client) {
		return client.player == null || client.level == null || !dev.nitrogenium.util.Ui.noScreen(client) ? "nitrogenium.bench.cancelled" : null;
	}

	boolean disturbed(Minecraft client) {
		return client.player.hurtTime > 0 || client.player.distanceToSqr(x, y, z) > 2.25;
	}

	void back(Minecraft client) {
		NitrogeniumConfig.set(config);
		NitrogeniumConfig.holdSaving(false);
		client.options.framerateLimit().set(limit);
		client.options.enableVsync().set(vsync);
		if (!client.options.renderDistance().get().equals(distance)) client.options.renderDistance().set(distance);
		if (!client.options.simulationDistance().get().equals(simulation)) client.options.simulationDistance().set(simulation);
		if (client.player != null) {
			client.player.setYRot(yaw);
			client.player.setXRot(pitch);
		}
		dev.nitrogenium.terrain.Terrain.requestReload();
	}
}
