package dev.nitrogenium.gametest;

import dev.nitrogenium.gametest.harness.ClientGameTestContext;
import dev.nitrogenium.gametest.harness.TestSingleplayerContext;

import java.util.Locale;

/** Signs, chests and animals while another mod is said to hide things behind walls. */
public class LightPort {
	private static void say(String s, Object... a) {
		System.out.println("[Light] " + String.format(Locale.ROOT, s, a));
	}

	public void runTest(ClientGameTestContext c) {
		say("entityculling there: %s", net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("entityculling"));
		say("mark on block entities: %s", dev.nitrogenium.cull.Hideable.class.isAssignableFrom(net.minecraft.world.level.block.entity.SignBlockEntity.class));
		try (TestSingleplayerContext world = c.createWorld("nitro-light-7")) {
			TestSingleplayerContext.Server server = world.getServer();
			for (String s : new String[]{"time set 5000", "gamemode spectator @a", "tp @a -270 151 370 0 20"}) server.runCommand(s);
			c.waitTicks(60);
			server.runCommand("fill -280 149 365 -260 149 385 stone");
			for (int k = 0; k < 6; k++) {
				server.runCommand("setblock " + (-275 + k * 2) + " 150 378 oak_sign");
				server.runCommand("setblock " + (-275 + k * 2) + " 150 380 chest");
				server.runCommand("summon cow " + (-275 + k * 2) + " 150 382");
			}
			server.runCommand("fill -272 150 376 -268 153 376 stone");
			for (int k = 0; k < 6; k++) {
				c.waitTicks(30);
				server.runCommand("tp @a " + (-272 + k) + " 151 370 " + (k * 5) + " 15");
			}
			c.waitTicks(40);
			c.takeScreenshot("00-signs");
			say("alive");
		}
		say("end");
	}
}
