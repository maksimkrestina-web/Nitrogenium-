package dev.nitrogenium.egg;

import dev.nitrogenium.bench.Benchmark;
import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.film.Film;
import dev.nitrogenium.render.light.LightSettings;
import dev.nitrogenium.util.Ui;
import dev.nitrogenium.util.map.Waypoints;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.File;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Somebody lives in the world, very rarely and always far away. One sees the traces first, then him, and in the end he shows his face
 * and leaves a style of the shaders behind. All of it is a picture: no block, creature or number of the game changes, nothing makes a
 * loud noise, it happens in worlds of one's own only, and the switch for the surprises turns it off.
 * <p>
 * A waypoint with his name calls the next chapter at once.
 */
public final class Cuprum {
	private static final int LIGHT = 1, HERD = 2, FIGURE = 3, PHOTO = 4, FACE = 5, SHADE = 6, WATER = 7;
	private static final int[] STORY = {LIGHT, HERD, FIGURE, SHADE, LIGHT, WATER, FIGURE, PHOTO, FACE};
	/** Hours of play before each of them. */
	private static final double[] HOURS = {3, 4, 5, 6, 7, 8, 9, 10, 12};
	/** Afterwards he is seen once in so many hours. */
	private static final double LATER = 15;
	private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss");
	private static final Random LUCK = new Random();

	static double x, y, z;
	/** What one looks at to see him: his shadow, his picture in the water, usually himself; height of that water. */
	private static double atX, atY, atZ;
	static double water;
	static final Vector3f SUN = new Vector3f();
	private static int what, age, seen, far, ticks;
	private static float shown, wanted, light, gone;
	private static long rest;
	/** Nothing is between him and the eyes of the player. */
	private static boolean free;
	private static boolean called;

	private static final List<Animal> HERDED = new ArrayList<>();
	private static final List<Float> HEADS = new ArrayList<>();

	private Cuprum() {
	}

	// ---------------------------------------------------------------- for the picture

	static boolean visible() {
		return photo == 1 || film || what != 0 && what != HERD && (shown > 0f || light > 0f);
	}

	static float shown() {
		return photo == 1 || film ? 0.9f : what == LIGHT || what == SHADE || what == WATER ? 0f : shown;
	}

	static float shade() {
		return what == SHADE && !film ? shown : 0f;
	}

	static float mirror() {
		return what == WATER && !film ? shown : 0f;
	}

	static float face() {
		return what == FACE ? 1f : 0f;
	}

	static float gone() {
		return gone;
	}

	static float light() {
		return what != LIGHT || photo == 1 ? 0f : light * (0.86f + 0.1f * (float) Math.sin(System.nanoTime() / 1.7e8) + 0.04f * (float) Math.sin(System.nanoTime() / 0.41e8));
	}

	public static void afterWorld(Minecraft client, Matrix4f[] matrices) {
		CuprumView.world(client, matrices);
	}

	public static void afterHand() {
		CuprumView.hand();
	}

	public static void draw() {
		if (!film) CuprumView.draw();
	}

	/** What is going on, for tests. */
	public static String state() {
		return "chapter " + NitrogeniumConfig.get().cuprumStep + ", now " + what + ", age " + age + ", seen " + seen + ", shown " + shown + ", light " + light + ", gone " + gone + String.format(java.util.Locale.ROOT, ", at %.1f %.1f %.1f", x, y, z);
	}

	/** What one has to look at to see him, for tests. */
	public static double[] point() {
		return new double[]{atX, atY, atZ};
	}

	// ---------------------------------------------------------------- the story

	private static int next() {
		int step = NitrogeniumConfig.get().cuprumStep;
		return step < STORY.length ? STORY[step] : step % 2 == 0 ? LIGHT : FIGURE;
	}

	private static boolean due() {
		if (called) return true;
		NitrogeniumConfig cfg = NitrogeniumConfig.get();
		int step = cfg.cuprumStep;
		double hours = step < STORY.length ? HOURS[step] : HOURS[STORY.length - 1] + LATER * (step - STORY.length + 1);
		return cfg.cuprumTime >= hours * 3600 && System.currentTimeMillis() > rest;
	}

	/** It has been seen: the next one comes in its time. */
	private static void told() {
		end();
		called = false;
		NitrogeniumConfig cfg = NitrogeniumConfig.get();
		cfg.cuprumStep++;
		// whoever called them one by one does not get the rest at once
		int step = Math.min(cfg.cuprumStep, STORY.length) - 1;
		if (step >= 0) cfg.cuprumTime = Math.max(cfg.cuprumTime, (long) (HOURS[step] * 3600));
		NitrogeniumConfig.save();
	}

	/** Nobody has looked: once more, later. */
	private static void again() {
		end();
		rest = System.currentTimeMillis() + (called ? 5_000 : 600_000);
	}

	private static void end() {
		what = age = seen = far = 0;
		shown = wanted = light = gone = 0f;
		HERDED.clear();
		HEADS.clear();
	}

	/** Leaving the world. */
	public static void leave() {
		end();
		photo = 0;
		film = false;
		consumer = null;
		called = false;
	}

	private static boolean home(Minecraft client) {
		return Eggs.on() && client.player != null && client.level != null && client.hasSingleplayerServer() && !client.getSingleplayerServer().isPublished() && !Film.busy() && !Benchmark.running();
	}

	public static void onTick(Minecraft client) {
		if (!home(client)) {
			if (what != 0) end();
			return;
		}
		ticks++;
		if (ticks % 20 == 0) {
			NitrogeniumConfig cfg = NitrogeniumConfig.get();
			cfg.cuprumTime++;
			if (cfg.cuprumTime % 300 == 0) NitrogeniumConfig.save();
			for (Waypoints.Waypoint p : List.copyOf(Waypoints.all())) {
				if (!"cuprum".equalsIgnoreCase(p.name.strip()) || client.gui.screen() != null) continue;
				Waypoints.remove(p);
				if (cfg.cuprumStep >= STORY.length) { // from the beginning
					cfg.cuprumStep = 0;
					cfg.cuprumFilmed = false;
				}
				if (what != 0) end();
				called = true;
			}
		}
		if (what == 0) {
			skip(client);
			if (ticks % (called ? 20 : 100) == 0 && due()) begin(client, next());
			return;
		}
		age++;
		LocalPlayer p = client.player;
		if (what == HERD) herd(p);
		else watch(client, p);
	}

	/** What this player will hardly meet does not hold up the rest. */
	private static void skip(Minecraft client) {
		NitrogeniumConfig cfg = NitrogeniumConfig.get();
		int step = cfg.cuprumStep, n = next();
		if (step >= STORY.length || ticks % 20 != 0 || !due()) return;
		boolean light = cfg.shaders.enabled && dev.nitrogenium.render.light.Lighting.failure() == null;
		boolean never = n == SHADE && (!light || cfg.shaders.shadows == LightSettings.Shadows.OFF) || n == WATER && !light;
		boolean late = !called && (n == HERD || n == SHADE || n == WATER) && cfg.cuprumTime > (HOURS[step] + 1.5) * 3600;
		if (never || late) cfg.cuprumStep++;
	}

	private static boolean weather(Minecraft client, boolean night) {
		if (client.level.dimension() != Level.OVERWORLD || client.level.isRaining() || !client.level.canSeeSky(client.player.blockPosition().above())) return false;
		long hour = Ui.dayTime(client.level) % 24000L;
		return night ? hour > 13400 && hour < 22600 : hour > 300 && hour < 12900;
	}

	private static void begin(Minecraft client, int which) {
		switch (which) {
			case HERD -> {
				gather(client);
				return;
			}
			case PHOTO -> {
				return; // waits for a screenshot
			}
			case SHADE -> {
				if (!shade(client)) return;
			}
			case WATER -> {
				if (!weather(client, false) || !shore(client)) return;
			}
			case LIGHT -> {
				if (!weather(client, true) || !place(client, 60, 150, called ? 0 : 80, called ? 30 : 180, false)) return;
			}
			case FIGURE -> {
				boolean near = NitrogeniumConfig.get().cuprumStep > 2;
				if (!weather(client, false) || !place(client, near ? 40 : 60, near ? 65 : 110, called ? 0 : 80, called ? 30 : 180, true)) return;
			}
			default -> {
				// this time he does not hide: any place will do if there is no good one
				if (!weather(client, false) || !place(client, 24, 42, called ? 0 : 60, called ? 30 : 180, true) && !place(client, 18, 60, 0, 180, false)) return;
			}
		}
		if (which != SHADE && which != WATER) {
			atX = x;
			atY = y + 1.2;
			atZ = z;
		}
		what = which;
		age = seen = 0;
		wanted = 1f;
	}

	/** The sun is low and behind the player: somebody stands a step behind him, and his shadow lies beside the player's own. */
	private static boolean shade(Minecraft client) {
		LocalPlayer p = client.player;
		Vector3f sun = dev.nitrogenium.render.light.Lighting.sun();
		if (sun == null || sun.y < 0.1f || sun.y > 0.42f || !p.onGround() || client.gui.screen() != null || !client.level.canSeeSky(p.blockPosition().above())) return false;
		double flat = Math.hypot(sun.x, sun.z), sx = sun.x / flat, sz = sun.z / flat;
		Vec3 look = p.getViewVector(1f);
		if (look.x * sx + look.z * sz > -0.6 * Math.hypot(look.x, look.z)) return false;
		double side = LUCK.nextBoolean() ? 1.7 : -1.7, long1 = 2.15 * flat / sun.y;
		for (int turn = 0; turn < 2; turn++, side = -side) {
			x = p.getX() + sx * 1.1 - sz * side;
			z = p.getZ() + sz * 1.1 + sx * side;
			y = p.getY();
			boolean even = true;
			for (double d = 0; d < Math.min(9, long1) && even; d += 1.0) {
				int bx = Mth.floor(x - sx * d), bz = Mth.floor(z - sz * d);
				even = client.level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz) == Mth.floor(y + 0.01);
			}
			if (!even) continue;
			double mid = Math.min(6, long1 * 0.7);
			atX = x - sx * mid;
			atY = y;
			atZ = z - sz * mid;
			SUN.set(sun);
			return true;
		}
		return false;
	}

	/** A place at the other side of water, and the point on the water where one would see him in it. */
	private static boolean shore(Minecraft client) {
		var level = client.level;
		LocalPlayer p = client.player;
		Vec3 eye = p.getEyePosition();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int top = level.getSeaLevel() - 1;
		double sea = top + 0.8889, up = eye.y - sea;
		if (up < 0.8 || up > 14) return false;
		for (int i = 0; i < 200; i++) {
			double way = Math.toRadians(p.getYRot() + (LUCK.nextDouble() - 0.5) * 70), d = 11 + LUCK.nextDouble() * 24;
			int bx = Mth.floor(eye.x - Math.sin(way) * d), bz = Mth.floor(eye.z + Math.cos(way) * d);
			if (!level.getChunkSource().hasChunk(bx >> 4, bz >> 4)) continue;
			int by = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
			if (by < sea || by > sea + 3 || !level.getBlockState(pos.set(bx, by - 1, bz)).getFluidState().isEmpty()) continue;
			double k = up / (up + by + 1.4 - sea), mx = eye.x + (bx + 0.5 - eye.x) * k, mz = eye.z + (bz + 0.5 - eye.z) * k;
			boolean wet = true;
			for (int c = 0; c < 5 && wet; c++) {
				pos.set(Mth.floor(mx + (c == 1 ? 1 : c == 2 ? -1 : 0)), top, Mth.floor(mz + (c == 3 ? 1 : c == 4 ? -1 : 0)));
				wet = level.getBlockState(pos).getFluidState().is(FluidTags.WATER) && level.getBlockState(pos.move(0, 1, 0)).isAir();
			}
			if (!wet || !open(client, eye, mx, sea + 0.1, mz)) continue;
			x = bx + 0.5;
			y = by;
			z = bz + 0.5;
			atX = mx;
			atY = sea;
			atZ = mz;
			water = sea;
			return true;
		}
		return false;
	}

	/** A place on the ground that can be seen from here, so many degrees beside where one looks; {@code high}: rather on a hill. */
	private static boolean place(Minecraft client, int from, int to, int beside, int most, boolean high) {
		var level = client.level;
		LocalPlayer p = client.player;
		Vec3 eye = p.getEyePosition();
		to = Math.min(to, client.options.getEffectiveRenderDistance() * 16 - 14);
		if (to <= from) from = to * 3 / 4;
		double best = -1e9;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int i = 0; i < 160; i++) {
			double way = Math.toRadians(p.getYRot() + (LUCK.nextBoolean() ? 1 : -1) * (beside + LUCK.nextDouble() * (most - beside))), d = from + LUCK.nextDouble() * (to - from);
			int bx = Mth.floor(eye.x - Math.sin(way) * d), bz = Mth.floor(eye.z + Math.cos(way) * d);
			if (!level.getChunkSource().hasChunk(bx >> 4, bz >> 4)) continue;
			int by = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
			var ground = level.getBlockState(pos.set(bx, by - 1, bz));
			if (!ground.getFluidState().isEmpty() || ground.is(BlockTags.LEAVES) || !ground.isCollisionShapeFullBlock(level, pos)) continue;
			double score = LUCK.nextDouble() * 4 + (high ? by - eye.y : 0);
			if (score <= best || Math.abs(by - eye.y) > d * 0.5) continue;
			if (!open(client, eye, bx + 0.5, by + 1.6, bz + 0.5) || high && !open(client, eye, bx + 0.5, by + 0.6, bz + 0.5)) continue;
			best = score;
			x = bx + 0.5;
			y = by;
			z = bz + 0.5;
		}
		return best > -1e9;
	}

	private static boolean open(Minecraft client, Vec3 eye, double x, double y, double z) {
		return client.level.clip(new ClipContext(eye, new Vec3(x, y, z), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, client.player)).getType() == HitResult.Type.MISS;
	}

	/** Degrees between where one looks and that place. */
	private static double beside(LocalPlayer p) {
		Vec3 to = new Vec3(atX, atY, atZ).subtract(p.getEyePosition()).normalize();
		return Math.toDegrees(Math.acos(Math.clamp(to.dot(p.getViewVector(1f)), -1, 1)));
	}

	private static double beside(LocalPlayer p, double x, double y, double z) {
		Vec3 to = new Vec3(x, y, z).subtract(p.getEyePosition()).normalize();
		return Math.toDegrees(Math.acos(Math.clamp(to.dot(p.getViewVector(1f)), -1, 1)));
	}

	private static void watch(Minecraft client, LocalPlayer p) {
		double dx = x - p.getX(), dz = z - p.getZ(), d = Math.sqrt(dx * dx + dz * dz), side = beside(p);
		if (age == 1) far = (int) d;
		if (age % 4 == 1) free = what == SHADE || what == WATER ? open(client, p.getEyePosition(), atX, atY + 0.15, atZ) : open(client, p.getEyePosition(), x, y + 1.6, z);
		if (free && side < 30 && client.gui.screen() == null) seen++;

		if (what == FACE) {
			if (gone > 0f || d < 10 && free) {
				if (gone == 0f) Ui.sound(client, SoundEvents.AMETHYST_BLOCK_CHIME, 0.6f, 1f);
				gone += 1 / 56f;
				if (gone >= 1f) thanks(client);
				return;
			}
			shown = Math.min(1f, shown + 0.1f);
			if (d > 110 || age > 20 * 600) again();
			return;
		}
		// he is gone when one comes nearer, and when one looks away after having looked at him
		boolean near = what == SHADE ? d > 6 || seen > 90 || beside(p, x, y + 1, z) < 65 : what == WATER ? d < Math.min(9, far * 0.6) : d < Math.max(24, far * 0.6);
		if (near || seen > 30 && side > 75 || age > 20 * 480 || d > Math.max(12, far * 1.8)) wanted = 0f;
		if (what == LIGHT) {
			light += ((free ? wanted : 0f) - light) * 0.3f;
			if (light < 0.02f && wanted == 0f) light = 0f;
			if (!client.level.isRaining() && Ui.dayTime(client.level) % 24000L > 23000L) wanted = 0f;
		} else {
			shown = wanted > 0f ? Math.min(0.9f, shown + 0.15f) : Math.max(0f, shown - 0.15f);
		}
		if (wanted == 0f && shown == 0f && light == 0f) {
			if (seen > 20) told();
			else again();
		}
	}

	private static void thanks(Minecraft client) {
		NitrogeniumConfig.get().cuprumFound = true;
		told();
		Ui.chat(client, Component.translatable("nitrogenium.cuprum.thanks"));
		Ui.chat(client, Component.translatable("nitrogenium.cuprum.style"));
	}

	// ---------------------------------------------------------------- the animals

	private static void gather(Minecraft client) {
		LocalPlayer p = client.player;
		if (client.gui.screen() != null) return;
		List<Animal> all = client.level.getEntitiesOfClass(Animal.class, p.getBoundingBox().inflate(14), a -> !a.isVehicle() && !a.isSleeping() && p.hasLineOfSight(a));
		all.removeIf(a -> a.getEyePosition().subtract(p.getEyePosition()).normalize().dot(p.getViewVector(1f)) < 0.45);
		if (all.size() < 2) return;
		HERDED.addAll(all);
		for (Animal a : all) HEADS.add(a.yHeadRot);
		// they look past the player at something that is not there
		double way = Math.toRadians(p.getYRot() + (LUCK.nextBoolean() ? 1 : -1) * (55 + LUCK.nextInt(50)));
		x = p.getX() - Math.sin(way) * 70;
		z = p.getZ() + Math.cos(way) * 70;
		y = p.getY();
		what = HERD;
		age = 0;
	}

	private static void herd(LocalPlayer p) {
		int length = 64;
		float k = Math.min(1f, Math.min(age / 5f, (length - age) / 8f));
		for (int i = 0; i < HERDED.size(); i++) {
			Animal a = HERDED.get(i);
			if (a.isRemoved() || a.hurtTime > 0) continue;
			float to = (float) Math.toDegrees(Math.atan2(-(x - a.getX()), z - a.getZ()));
			// a neck does not turn all the way round
			to = a.yBodyRot + Math.clamp(Mth.wrapDegrees(to - a.yBodyRot), -78f, 78f);
			a.yHeadRot = Mth.rotLerp(Math.max(0f, k), HEADS.get(i), to);
			a.setXRot(a.getXRot() * (1f - k));
		}
		if (age >= length) told();
	}

	// ---------------------------------------------------------------- one picture of a film

	private static boolean film;

	/** Once, and only for somebody who has seen him already. */
	public static boolean wantsFilm() {
		NitrogeniumConfig cfg = NitrogeniumConfig.get();
		return Eggs.on() && !cfg.cuprumFilmed && cfg.cuprumStep >= 3;
	}

	/** Before the world is drawn for a film, the player stands where the camera is: may he be in this picture? */
	public static void inFilm(Minecraft client) {
		if (what != 0) end();
		film = weather(client, false) && place(client, 16, 34, 0, 16, false);
	}

	public static boolean filmed() {
		return film;
	}

	/** Into the picture that is being drawn. */
	public static void drawFilmed() {
		CuprumView.draw();
		film = false;
	}

	public static void filmShown() {
		NitrogeniumConfig.get().cuprumFilmed = true;
		NitrogeniumConfig.save();
	}

	// ---------------------------------------------------------------- the photo

	/** 0: no; 1: this frame shows him and is saved after it. */
	private static int photo;
	private static File folder;
	private static Consumer<Component> consumer;
	private static boolean own;

	/** A screenshot is taken. True: it comes a frame later, with somebody in it; the one without him lies beside it. */
	public static boolean photograph(File where, RenderTarget picture, Consumer<Component> say) {
		Minecraft client = Minecraft.getInstance();
		if (own || photo != 0 || what != 0 || client.gui.screen() != null || !home(client) || next() != PHOTO || !due() || !weather(client, false)) return false;
		int side = Math.min(30, client.options.fov().get() / 3);
		if (Math.abs(client.player.getXRot()) > 25 || !client.options.getCameraType().isFirstPerson() || !place(client, 24, 44, 0, side, false) && !place(client, 44, 70, 0, side, false)) return false;
		Screenshot.grab(where, NAME.format(LocalDateTime.now()) + "-clean.png", picture, 1, c -> { });
		folder = where;
		consumer = say;
		photo = 1;
		return true;
	}

	private static boolean drawn;

	/** Beginning of a frame. */
	public static void onFrame(Minecraft client) {
		if (photo == 0) return;
		if (!drawn) {
			drawn = true;
			return;
		}
		drawn = false;
		photo = 0;
		if (consumer == null || client.level == null) return;
		own = true;
		try {
			Screenshot.grab(folder, client.gameRenderer.mainRenderTarget(), consumer);
		} finally {
			own = false;
			consumer = null;
		}
		told();
	}
}
