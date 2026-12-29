package dev.nitrogenium.gametest;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;

/** Makes a small world with a bit of everything, or only opens one and lets it be written again. */
public class LightPort implements ModInitializer {
	public static final java.util.concurrent.atomic.AtomicLong SEED = new java.util.concurrent.atomic.AtomicLong();
	public static volatile boolean seeded;

	private static void say(String s) {
		System.out.println("[Logic] " + s);
	}

	@Override
	public void onInitialize() {
		say("arguments " + java.util.Arrays.toString(ProcessHandle.current().info().arguments().map(a -> java.util.Arrays.copyOfRange(a, Math.max(0, a.length - 4), a.length)).orElse(new String[0])) + " " + java.util.Arrays.toString(net.fabricmc.loader.api.FabricLoader.getInstance().getLaunchArguments(false)));
		if (Boolean.getBoolean("old.make")) ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			Thread t = new Thread(() -> {
				try {
					make(s);
				} catch (Throwable e) {
					e.printStackTrace(System.out);
					say("FAILED " + e);
				}
				s.halt(false);
			}, "maker");
			t.setDaemon(true);
			t.start();
		});
		else ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			say("opened after " + (System.currentTimeMillis() - java.lang.management.ManagementFactory.getRuntimeMXBean().getStartTime()) + " ms");
			s.halt(false);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> say("stopped"));
	}

	private static void run(MinecraftServer s, String... commands) {
		s.submit(() -> {
			for (String c : commands) s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), c);
		}).join();
	}

	private static void make(MinecraftServer s) throws Exception {
		run(s, "gamerule doMobSpawning false", "gamerule randomTickSpeed 0", "forceload add 0 0 79 79", "execute in minecraft:the_nether run forceload add 0 0 47 47", "execute in minecraft:the_end run forceload add 0 0 47 47");
		Thread.sleep(25000);
		String[] items = {"diamond_sword\",count:1,components:{\"minecraft:enchantments\":{levels:{\"minecraft:sharpness\":5}},\"minecraft:custom_name\":'{\"text\":\"Old one\",\"color\":\"red\"}'}", "potion\",count:1,components:{\"minecraft:potion_contents\":{potion:\"minecraft:swiftness\"}}",
				"written_book\",count:1,components:{\"minecraft:written_book_content\":{title:{raw:\"T\"},author:\"A\",pages:[{raw:'{\"text\":\"one\"}'},{raw:'\"two\"'}]}}", "leather_helmet\",count:1,components:{\"minecraft:dyed_color\":{rgb:123456},\"minecraft:damage\":7}",
				"bundle\",count:1,components:{\"minecraft:bundle_contents\":[{id:\"minecraft:apple\",count:3}]}", "firework_rocket\",count:9,components:{\"minecraft:fireworks\":{flight_duration:2b,explosions:[{shape:\"star\",colors:[I;1,2]}]}}", "player_head\",count:1,components:{\"minecraft:profile\":\"Steve\"}", "stone\",count:64", "chain\",count:5", "short_grass\",count:2"};
		StringBuilder in = new StringBuilder();
		for (int i = 0; i < items.length; i++) in.append(i == 0 ? "" : ",").append("{Slot:").append(i).append("b,id:\"minecraft:").append(items[i]).append("}");
		for (int k = 0; k < 6; k++) {
			String at = (4 + k * 11) + " 120 " + (6 + k * 9);
			run(s, "fill " + (2 + k * 11) + " 118 " + (4 + k * 9) + " " + (8 + k * 11) + " 118 " + (10 + k * 9) + " minecraft:stone",
					"setblock " + at + " minecraft:chest[facing=east]{Items:[" + in + "],CustomName:'{\"text\":\"Box\"}'}",
					"setblock " + (5 + k * 11) + " 119 " + (6 + k * 9) + " minecraft:oak_sign{front_text:{messages:['{\"text\":\"a\"}','{\"text\":\"b\",\"bold\":true}','\"c\"','\"\"']}}",
					"setblock " + (6 + k * 11) + " 119 " + (6 + k * 9) + " minecraft:campfire{Items:[{Slot:0b,id:\"minecraft:beef\",count:1}]}",
					"setblock " + (7 + k * 11) + " 119 " + (6 + k * 9) + " minecraft:spawner{SpawnData:{entity:{id:\"minecraft:zombie\"}}}",
					"setblock " + (3 + k * 11) + " 119 " + (8 + k * 9) + " minecraft:jukebox{RecordItem:{id:\"minecraft:music_disc_cat\",count:1}}",
					"setblock " + (4 + k * 11) + " 119 " + (8 + k * 9) + " minecraft:beehive{bees:[{entity_data:{id:\"minecraft:bee\"},ticks_in_hive:1,min_ticks_in_hive:2}]}",
					"setblock " + (6 + k * 11) + " 119 " + (8 + k * 9) + " minecraft:chain", "setblock " + (7 + k * 11) + " 119 " + (8 + k * 9) + " minecraft:water_cauldron[level=2]");
			String here = " " + (5 + k * 11) + " 119 " + (9 + k * 9) + " ";
			run(s, "summon minecraft:zombie" + here + "{NoAI:1b,PersistenceRequired:1b,HandItems:[{id:\"minecraft:" + items[0] + "},{}],ArmorItems:[{},{},{id:\"minecraft:iron_chestplate\",count:1},{id:\"minecraft:" + items[3] + "}],HandDropChances:[1.0f,0.1f]}",
					"summon minecraft:horse" + here + "{NoAI:1b,Tame:1b,Variant:3,SaddleItem:{id:\"minecraft:saddle\",count:1},body_armor_item:{id:\"minecraft:iron_horse_armor\",count:1}}",
					"summon minecraft:villager" + here + "{NoAI:1b,VillagerData:{level:3,profession:\"minecraft:librarian\",type:\"minecraft:desert\"},Offers:{Recipes:[{buy:{id:\"minecraft:emerald\",count:3},sell:{id:\"minecraft:" + items[0] + "},maxUses:4}]}}",
					"summon minecraft:armor_stand" + here + "{ArmorItems:[{},{},{},{id:\"minecraft:" + items[3] + "}]}", "summon minecraft:item" + here + "{Item:{id:\"minecraft:" + items[1] + "},Age:-32768s}",
					"summon minecraft:chest_minecart" + here + "{Items:[" + in + "]}", "summon minecraft:pig" + here + "{NoAI:1b,Saddle:1b}", "summon minecraft:text_display" + here + "{text:'{\"text\":\"hello\"}'}", "summon minecraft:wolf" + here + "{NoAI:1b,CollarColor:3b}",
					"summon minecraft:falling_block" + here + "{BlockState:{Name:\"minecraft:sand\"},Time:1,NoGravity:1b}", "summon minecraft:painting" + here + "{variant:\"minecraft:kebab\",facing:0b}");
		}
		run(s, "scoreboard objectives add old dummy {\"text\":\"Old\"}", "team add red {\"text\":\"Red\"}", "bossbar add old:bar {\"text\":\"Bar\"}", "tick freeze");
		Thread.sleep(2000);
		run(s, "save-all flush");
		Thread.sleep(2000);
		say("made");
	}
}
