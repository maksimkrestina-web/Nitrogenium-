package dev.nitrogenium.render.light;

import dev.nitrogenium.engine.Format;
import dev.nitrogenium.compat.GamePrograms;
import dev.nitrogenium.render.post.GlProgram;
import dev.nitrogenium.render.post.GlState;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.Map;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL33;

/**
 * The passes of the lighting that fill a texture: the tables of the sky, clouds, corners, the finished solid world,
 * beams of light, and everything that turns light into a picture. Knows OpenGL and the mod's GLSL files, nothing of
 * the game. All methods run between {@link GlState#save} and {@link GlState#restore}.
 */
public final class LightPasses {
	/** Texture units for what the world's own shaders read; far above the units the game uses. */
	static final int SKY = 20, SHADOW_TEST = 22, SHADOW_MAP = 23, CLOUD_SHADOW = 24, NOISE = 25, SCENE = 26, DEPTH = 27, CLOUDS = 28, HEAVEN = 29, STARS = 30, CLOUD_FIELD = 31;
	/** The light table; its last entry is the exposure of the last frame. */
	public static final int TABLE = 21;
	private static final Object[][] SHARED = {{"nitroSkyView", SKY}, {"nitroLightTable", TABLE}, {"nitroShadowTest", SHADOW_TEST},
			{"nitroShadowMap", SHADOW_MAP}, {"nitroCloudShadow", CLOUD_SHADOW}, {"nitroNoise", NOISE}, {"nitroScene", SCENE}, {"nitroDepth", DEPTH}, {"nitroClouds", CLOUDS},
			{"nitroHeaven", HEAVEN}, {"nitroStars", STARS}, {"nitroCloudField", CLOUD_FIELD}};

	/** Every uniform our code brings into the game's own shaders. Versions that sort those by hand take the names from here. */
	public static String[] uniforms() {
		String[] all = new String[SHARED.length + 1];
		all[0] = "NitroFrame";
		for (int i = 0; i < SHARED.length; i++) all[i + 1] = (String) SHARED[i][0];
		return all;
	}

	private static final String[] VIEW = {"clouds", "void", "depth", "corners", "corners_blur", "shafts", "shafts_blur", "shafts_add", "moved", "taau", "final"};
	private static final String[] SCREEN = {"sky_transmittance", "sky_multi", "sky_view", "light_table", "noise3d", "cloud_shadow",
			"bloom_down", "bloom_up", "exposure", "heaven_map", "cloud_field"};

	/** A texture with a framebuffer of its own. */
	static final class Image {
		final int format, base, type, filter;
		int id, fbo, w, h;

		Image(int format, boolean smooth) {
			this.format = format;
			this.base = format == GL30.GL_R8 || format == GL30.GL_R32F || format == GL30.GL_R16F ? GL11.GL_RED : format == GL30.GL_RG16F ? GL30.GL_RG : GL11.GL_RGBA;
			this.type = format == GL30.GL_R8 || format == GL11.GL_RGBA8 ? GL11.GL_UNSIGNED_BYTE : GL11.GL_FLOAT;
			this.filter = smooth ? GL11.GL_LINEAR : GL11.GL_NEAREST;
		}

		/** True if the texture was made anew: it holds nothing. */
		boolean ensure(int width, int height) {
			if (id != 0 && w == width && h == height) return false;
			if (id == 0) {
				id = GL11.glGenTextures();
				fbo = GL30.glGenFramebuffers();
			}
			w = width;
			h = height;
			GlState.bindTex(0, id);
			GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, format, w, h, 0, base, type, (ByteBuffer) null);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
			GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
			GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, id, 0);
			int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
			if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
				throw new IllegalStateException("the graphics driver cannot draw into format 0x" + Integer.toHexString(format));
			}
			GL11.glClearColor(0f, 0f, 0f, 0f);
			GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
			return true;
		}

		void output() {
			GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
			GL11.glViewport(0, 0, w, h);
		}

		void delete() {
			if (id == 0) return;
			GL30.glDeleteFramebuffers(fbo);
			GL11.glDeleteTextures(id);
			id = fbo = w = h = 0;
		}
	}

	private final Map<String, GlProgram> programs = new LinkedHashMap<>();
	private GlProgram map, blocks, land;

	private final Image transmittance = new Image(GL30.GL_RGBA16F, true), multi = new Image(GL30.GL_RGBA16F, true);
	private final Image sky = new Image(GL30.GL_RGBA16F, true), table = new Image(GL30.GL_RGBA16F, false);
	private final Image cloudShadow = new Image(GL30.GL_R8, true);
	/** Distance along the view: of the solid world, and of everything. */
	private final Image depth = new Image(GL30.GL_R32F, false), lastDepth = new Image(GL30.GL_R32F, false);
	private final Image rawCorners = new Image(GL30.GL_R16F, true), corners = new Image(GL30.GL_R16F, true);
	private final Image clouds = new Image(GL30.GL_RGBA16F, true), beams = new Image(GL30.GL_RGBA16F, false), calmBeams = new Image(GL30.GL_RGBA16F, false);
	/** Where clouds can be. */
	private final Image cloudField = new Image(GL30.GL_R16F, true);
	/** The solid world with sky and air: what water and glass show. */
	private final Image scene = new Image(GL30.GL_RGBA16F, true);
	private final Image[] history = {new Image(GL30.GL_RGBA16F, true), new Image(GL30.GL_RGBA16F, true)};
	/** Where everything small was a frame ago; the same of that frame. */
	private final Image[] moved = {new Image(GL30.GL_RGBA16F, false), new Image(GL30.GL_RGBA16F, false)};
	private final Image[] exposure = {new Image(GL30.GL_RG16F, false), new Image(GL30.GL_RG16F, false)};
	private Image[] down = {}, up = {};
	/** The finished picture of a world drawn smaller than the window. */
	private final Image small = new Image(GL11.GL_RGBA8, true);
	/** One white texel: no corners, nothing in front of the picture. */
	private final Image white = new Image(GL11.GL_RGBA8, false);
	/** One texel that adds nothing and hides nothing: a sky without clouds. */
	private final Image noClouds = new Image(GL11.GL_RGBA8, false);

	/** The far lights of the sky in every direction, with smaller copies of itself. */
	private final Image heaven = new Image(GL30.GL_RGBA16F, true);
	private static final int TILES = 4;
	private int heavenKey = -1, heavenTile, stars, starLines;

	private int noise, noDepth, targetFbo, atlasSampler, testSampler, plainSampler;
	private int historyAt, exposureAt;
	private int width, height;

	/** Compiles everything and fills the tables that never change. Throws with the driver's words if something fails. */
	void create(String defines, int scene) throws IOException {
		delete();
		this.defines = defines;
		String view = ShaderFiles.source("view.vsh"), screen = ShaderFiles.source("screen.vsh");
		try {
			// all at once: drivers that compile in the background then work on all of them
			beginSolid(scene);
			for (String n : VIEW) programs.put(n, GlProgram.begin(n, view, ShaderFiles.withDefines(ShaderFiles.source(n + ".fsh"), defines)));
			for (String n : SCREEN) programs.put(n, GlProgram.begin(n, screen, ShaderFiles.withDefines(ShaderFiles.source(n + ".fsh"), defines)));
			programs.put("weather", GlProgram.begin("weather", ShaderFiles.withDefines(ShaderFiles.source("weather.vsh"), defines), ShaderFiles.withDefines(ShaderFiles.source("weather.fsh"), defines)));
			map = GlProgram.begin("shadow_map", ShaderFiles.withDefines(ShaderFiles.source("shadow_map.vsh"), defines), ShaderFiles.source("shadow_map.fsh"));
			programs.put("shadow_map", map);
			blocks = GlProgram.begin("shadow_blocks", ShaderFiles.withDefines(ShaderFiles.source("shadow_blocks.vsh"), defines + Format.WIDE.shader(false)),
					ShaderFiles.source("shadow_map.fsh"), Format.ATTRIBUTES);
			programs.put("shadow_blocks", blocks);
			land = GlProgram.begin("shadow_far", ShaderFiles.withDefines(ShaderFiles.source("shadow_far.vsh"), defines), ShaderFiles.source("shadow_far.fsh"));
			programs.put("shadow_far", land);
			for (GlProgram p : programs.values()) {
				p.finish();
				connect(p.id, false);
			}
			solid(scene);
			targetFbo = GL30.glGenFramebuffers();
			atlasSampler = sampler(GL11.GL_NEAREST, false);
			testSampler = sampler(GL11.GL_LINEAR, true);
			plainSampler = sampler(GL11.GL_NEAREST, false);
			tables();
		} catch (Throwable t) {
			delete();
			throw t;
		}
	}

	/** The program that finishes the solid world, made for one style and one world (see {@link #scene}); and the one that takes its place soon. */
	private GlProgram solid, nextSolid;
	private int solidFor = -1, nextFor = -1;
	private String defines = "";

	/** What the sky has to know before it is compiled: a program that does not have to ask is far smaller, and the card draws more points at once with it. */
	static int scene(LightSettings.Look look, boolean heaven, int dimension) {
		return (heaven ? look.ordinal() : 31) | dimension << 5;
	}

	private void beginSolid(int scene) throws IOException {
		if (nextSolid != null) nextSolid.delete();
		nextSolid = null;
		int look = scene & 31;
		String known = "#define NITRO_PLACE " + (scene >> 5) + ".0\n" + (look < 31 ? "#define NITRO_LOOK " + look + "\n" : "");
		nextSolid = GlProgram.begin("solid", ShaderFiles.source("view.vsh"), ShaderFiles.withDefines(ShaderFiles.source("solid.fsh"), defines + known));
		nextFor = scene;
	}

	/** After a change of the style the last one stays for the moment the driver needs. */
	private GlProgram solid(int scene) throws IOException {
		if (scene != (nextSolid != null ? nextFor : solidFor)) beginSolid(scene);
		if (nextSolid != null && (solid == null || nextSolid.ready())) {
			nextSolid.finish();
			connect(nextSolid.id, false);
			if (solid != null) solid.delete();
			solid = nextSolid;
			solidFor = nextFor;
			nextSolid = null;
		}
		return solid;
	}

	private static int sampler(int filter, boolean compare) {
		int s = GL33.glGenSamplers();
		GL33.glSamplerParameteri(s, GL11.GL_TEXTURE_MIN_FILTER, filter);
		GL33.glSamplerParameteri(s, GL11.GL_TEXTURE_MAG_FILTER, filter);
		GL33.glSamplerParameteri(s, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
		GL33.glSamplerParameteri(s, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
		if (compare) {
			GL33.glSamplerParameteri(s, GL14.GL_TEXTURE_COMPARE_MODE, GL30.GL_COMPARE_REF_TO_TEXTURE);
			GL33.glSamplerParameteri(s, GL14.GL_TEXTURE_COMPARE_FUNC, GL11.GL_LEQUAL);
		}
		return s;
	}

	/**
	 * Points a program (ours, or one of the game's with our code in it) at the frame block and the shared textures.
	 * Leaves the bound program as it was.
	 */
	static void connect(int program, boolean game) {
		int block = GL31.glGetUniformBlockIndex(program, game ? GamePrograms.linkedName("NitroFrame") : "NitroFrame");
		if (block == GL31.GL_INVALID_INDEX && game) return;
		// a pass that needs nothing of the frame has its textures all the same
		if (block != GL31.GL_INVALID_INDEX) {
			FrameBlock.ensure();
			GL31.glUniformBlockBinding(program, block, FrameBlock.BINDING);
		}
		int before = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
		GL20.glUseProgram(program);
		for (Object[] s : SHARED) {
			int loc = GL20.glGetUniformLocation(program, game ? GamePrograms.linkedName((String) s[0]) : (String) s[0]);
			if (loc >= 0) GL20.glUniform1i(loc, (Integer) s[1]);
		}
		// the one that was bound may have been deleted a moment ago (all shaders are compiled again)
		GL20.glUseProgram(before != 0 && GL20.glIsProgram(before) ? before : 0);
	}

	private void tables() {
		white.ensure(1, 1);
		GL11.glClearColor(1f, 1f, 1f, 1f);
		GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
		GL11.glClearColor(0f, 0f, 0f, 0f);

		noClouds.ensure(1, 1);
		GL11.glClearColor(0f, 0f, 0f, 1f);
		GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
		GL11.glClearColor(0f, 0f, 0f, 0f);

		transmittance.ensure(256, 64);
		run("sky_transmittance", transmittance);
		multi.ensure(32, 32);
		GlProgram p = use("sky_multi");
		input(p, "Transmittance", 0, transmittance.id);
		multi.output();
		GlState.draw();

		// noise for the clouds: slices are drawn into a flat texture and copied into the solid one
		Image slice = new Image(GL11.GL_RGBA8, false);
		slice.ensure(64, 64);
		noise = GL11.glGenTextures();
		GL13.glActiveTexture(GL13.GL_TEXTURE0 + NOISE);
		GL11.glBindTexture(GL12.GL_TEXTURE_3D, noise);
		GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL11.GL_RGBA8, 64, 64, 64, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
		for (int k : new int[]{GL11.GL_TEXTURE_WRAP_S, GL11.GL_TEXTURE_WRAP_T, GL12.GL_TEXTURE_WRAP_R}) {
			GL11.glTexParameteri(GL12.GL_TEXTURE_3D, k, GL11.GL_REPEAT);
		}
		GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		p = use("noise3d");
		for (int z = 0; z < 64; z++) {
			slice.output();
			p.set("Slice", (z + 0.5f) / 64f);
			GlState.draw();
			GL12.glCopyTexSubImage3D(GL12.GL_TEXTURE_3D, 0, 0, 0, z, 0, 0, 64, 64);
		}
		slice.delete();
		cloudField.ensure(512, 512);
		run("cloud_field", cloudField);
		GlState.bindTex(0, cloudField.id);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);

		// stands in for the shadow maps while there are none
		noDepth = GL11.glGenTextures();
		GL13.glActiveTexture(GL13.GL_TEXTURE0 + SHADOW_MAP);
		GL11.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, noDepth);
		GL12.glTexImage3D(GL30.GL_TEXTURE_2D_ARRAY, 0, GL14.GL_DEPTH_COMPONENT24, 1, 1, 1, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_UNSIGNED_INT, (ByteBuffer) null);
		GL11.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
		GL11.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);

		sky.ensure(128, 128);
		table.ensure(9, 1);
		cloudShadow.ensure(256, 256);
		exposure[0].ensure(1, 1);
		exposure[1].ensure(1, 1);
		GL13.glActiveTexture(GL13.GL_TEXTURE0);
	}

	/** Makes every texture that depends on the size of the picture. True if the last frame is gone. */
	boolean resize(int w, int h) {
		width = w;
		height = h;
		boolean fresh = depth.ensure(w, h);
		lastDepth.ensure(w, h);
		scene.ensure(w, h);
		int hw = Math.max(1, w / 2), hh = Math.max(1, h / 2);
		beams.ensure(hw, hh);
		calmBeams.ensure(hw, hh);
		// where few points are drawn half of them are too few for the edge of a cloud
		int cw = Math.min(w, Math.max(hw, 480));
		clouds.ensure(cw, Math.max(1, h * cw / w));
		rawCorners.ensure(hw, hh);
		corners.ensure(hw, hh);
		int levels = 0;
		for (int a = hw, b = hh; Math.min(a, b) >= 6 && levels < 7; a /= 2, b /= 2) levels++;
		if (down.length != levels) {
			for (Image i : down) i.delete();
			for (Image i : up) i.delete();
			down = new Image[levels];
			up = new Image[levels];
			for (int i = 0; i < levels; i++) {
				down[i] = new Image(GL30.GL_RGBA16F, true);
				up[i] = new Image(GL30.GL_RGBA16F, true);
			}
		}
		for (int i = 0, a = hw, b = hh; i < levels; i++, a /= 2, b /= 2) {
			down[i].ensure(a, b);
			up[i].ensure(a, b);
		}
		return fresh;
	}

	/** Puts the textures the world's shaders read onto their units. */
	void share() {
		put(SKY, GL11.GL_TEXTURE_2D, sky.id, 0);
		put(TABLE, GL11.GL_TEXTURE_2D, table.id, 0);
		int maps = SunShadows.texture() != 0 ? SunShadows.texture() : noDepth;
		put(SHADOW_TEST, GL30.GL_TEXTURE_2D_ARRAY, maps, testSampler);
		put(SHADOW_MAP, GL30.GL_TEXTURE_2D_ARRAY, maps, plainSampler);
		put(CLOUD_SHADOW, GL11.GL_TEXTURE_2D, cloudShadow.id, 0);
		put(NOISE, GL12.GL_TEXTURE_3D, noise, 0);
		put(SCENE, GL11.GL_TEXTURE_2D, scene.id, 0);
		put(DEPTH, GL11.GL_TEXTURE_2D, depth.id, 0);
		put(CLOUDS, GL11.GL_TEXTURE_2D, noClouds.id, 0);
		put(HEAVEN, GL11.GL_TEXTURE_2D, heaven.id != 0 ? heaven.id : noClouds.id, 0);
		put(CLOUD_FIELD, GL11.GL_TEXTURE_2D, cloudField.id, 0);
		put(STARS, GL11.GL_TEXTURE_2D, stars != 0 ? stars : noClouds.id, 0);
		GL13.glActiveTexture(GL13.GL_TEXTURE0);
	}

	private static void put(int unit, int target, int texture, int sampler) {
		GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
		GL11.glBindTexture(target, texture);
		GL33.glBindSampler(unit, sampler);
	}

	private GlProgram use(String name) {
		GlProgram p = programs.get(name);
		GL20.glUseProgram(p.id);
		return p;
	}

	private static void input(GlProgram p, String name, int unit, int texture) {
		GlState.bindTex(unit, texture);
		p.set(name, unit);
	}

	private void run(String name, Image target) {
		use(name);
		target.output();
		GlState.draw();
	}

	// ---------------------------------------------------------------- before the world

	/** The sky in every direction. {@code sun}, {@code moon}: their light above the air. */
	void sky(float[] sun, float[] moon, float overcast, Mood.Now mood) {
		GlProgram p = use("sky_view");
		input(p, "Transmittance", 0, transmittance.id);
		input(p, "Multi", 1, multi.id);
		p.set("SunPower", sun[0], sun[1], sun[2]);
		p.set("MoonPower", moon[0], moon[1], moon[2]);
		p.set("Overcast", overcast);
		paint(p, "PaintTop", mood.top);
		paint(p, "PaintLow", mood.low);
		paint(p, "PaintNear", mood.near);
		paint(p, "PaintBack", mood.back);
		sky.output();
		GlState.draw();
	}

	private static void paint(GlProgram p, String name, float[] c) {
		p.set(name, c[0], c[1], c[2], c[3]);
	}

	/** What the sky and the sun give a face, for each direction. */
	void light(float[] sun, float[] moon, float overcast, float[] shade) {
		GlProgram p = use("light_table");
		input(p, "Transmittance", 0, transmittance.id);
		input(p, "Exposure", 1, exposure[exposureAt].id);
		p.set("SunPower", sun[0], sun[1], sun[2]);
		p.set("MoonPower", moon[0], moon[1], moon[2]);
		p.set("Overcast", overcast);
		p.set("Shade", shade[0], shade[1], shade[2]);
		table.output();
		GlState.draw();
	}

	/**
	 * Draws the far lights of a style, or those of the End: one piece per frame, for it is much at once.
	 *
	 * @return whether they are all there
	 */
	boolean heaven(int style, boolean end, int size) {
		int key = style * 2 + (end ? 1 : 0) | size << 8;
		if (key != heavenKey) {
			heavenKey = key;
			heavenTile = 0;
			heaven.ensure(size, size);
			Constellations c = Constellations.make(style == LightSettings.Look.CUPRUM.ordinal());
			if (stars == 0) stars = GL11.glGenTextures();
			GlState.bindTex(0, stars);
			var data = org.lwjgl.system.MemoryUtil.memAllocFloat(c.picture().length);
			try {
				data.put(c.picture()).flip();
				upload(() -> GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA32F, Constellations.WIDTH, Constellations.HEIGHT, 0, GL11.GL_RGBA, GL11.GL_FLOAT, data));
			} finally {
				org.lwjgl.system.MemoryUtil.memFree(data);
			}
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
			starLines = c.lineCount();
		}
		if (heavenTile >= TILES * TILES) return true;
		GlProgram p = use("heaven_map");
		input(p, "Stars", 0, stars);
		p.set("Size", (float) size);
		p.set("Style", style);
		p.set("Place", end ? 1 : 0);
		p.set("Lines", starLines);
		p.set("Heart", SkyState.HEART.x, SkyState.HEART.y, SkyState.HEART.z);
		direction(p, "Core", Constellations.CORE);
		direction(p, "Pole", Constellations.POLE);
		direction(p, "Zenith", Constellations.ZENITH);
		heaven.output();
		int part = size / TILES;
		GL11.glViewport(heavenTile % TILES * part, heavenTile / TILES * part, part, part);
		GlState.draw();
		if (++heavenTile < TILES * TILES) return false;
		GlState.bindTex(0, heaven.id);
		GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
		return true;
	}

	/** Hands a picture to the card: the game leaves its own way of reading them behind. */
	static void upload(Runnable picture) {
		int[] ways = {GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_ROWS, GL11.GL_UNPACK_SKIP_PIXELS, GL11.GL_UNPACK_ALIGNMENT}, before = new int[4];
		for (int i = 0; i < 4; i++) {
			before[i] = GL11.glGetInteger(ways[i]);
			GL11.glPixelStorei(ways[i], i == 3 ? 4 : 0);
		}
		int buffer = GL11.glGetInteger(org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
		if (buffer != 0) org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER, 0);
		try {
			picture.run();
		} finally {
			for (int i = 0; i < 4; i++) GL11.glPixelStorei(ways[i], before[i]);
			if (buffer != 0) org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER, buffer);
		}
	}

	private static void direction(GlProgram p, String name, double[] d) {
		p.set(name, (float) d[0], (float) d[1], (float) d[2]);
	}

	void cloudShadow() {
		run("cloud_shadow", cloudShadow);
	}

	/** The program the shadow maps are drawn with; its atlas is read through a sharp sampler. */
	GlProgram shadowProgram() {
		return map;
	}

	/** The same for the blocks of the world, which come from the engine. */
	GlProgram blockShadowProgram() {
		return blocks;
	}

	/** And for the land behind the game's chunks. */
	GlProgram farShadowProgram() {
		return land;
	}

	void sharpAtlas(boolean on) {
		GL33.glBindSampler(0, on ? atlasSampler : 0);
	}

	// ---------------------------------------------------------------- between solid and see-through things

	/** Finishes the solid world in {@code color}: corners, sky, clouds, air. Water then reads the result. */
	void finishSolid(int color, int depthBuffer, boolean withCorners, boolean withClouds, int which) throws IOException {
		readDepth(depthBuffer, depth);
		GlProgram p;
		if (withCorners) {
			p = use("corners");
			input(p, "Depth", 0, depth.id);
			rawCorners.output();
			GlState.draw();
			p = use("corners_blur");
			input(p, "Corners", 0, rawCorners.id);
			p.set("Texel", 1f / corners.w, 1f / corners.h);
			corners.output();
			GlState.draw();
		}
		// in the End gas takes the place of the clouds
		boolean gas = !withClouds && (which & 31) < 31 && which >> 5 == 2;
		if (withClouds || gas) {
			p = use(gas ? "void" : "clouds");
			input(p, "Depth", 0, depth.id);
			clouds.output();
			GlState.draw();
		}
		p = solid(which);
		GL20.glUseProgram(p.id);
		input(p, "Color", 0, color);
		input(p, "Depth", 1, depth.id);
		input(p, "Corners", 2, withCorners ? corners.id : white.id);
		input(p, "Clouds", 3, withClouds || gas ? clouds.id : noClouds.id);
		p.set("HalfTexel", 1f / corners.w, 1f / corners.h);
		input(p, "Moon", 4, MoonPicture.texture(net.minecraft.client.Minecraft.getInstance()));
		scene.output();
		GlState.draw();
		put(CLOUDS, GL11.GL_TEXTURE_2D, withClouds ? clouds.id : noClouds.id, 0);
		GL13.glActiveTexture(GL13.GL_TEXTURE0);
		target(GL30.GL_DRAW_FRAMEBUFFER, color);
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, scene.fbo);
		GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
	}

	private void readDepth(int depthBuffer, Image to) {
		GlProgram p = use("depth");
		input(p, "Depth", 0, depthBuffer);
		to.output();
		GlState.draw();
	}

	private void target(int point, int color) {
		GL30.glBindFramebuffer(point, targetFbo);
		GL30.glFramebufferTexture2D(point, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, color, 0);
	}

	// ---------------------------------------------------------------- after the world

	/** Beams of light are added to {@code color}. Without them only the depth of the finished world is kept. */
	void beams(int color, int depthBuffer, float strength) {
		readDepth(depthBuffer, lastDepth);
		if (strength <= 0f) return;
		GlProgram p = use("shafts");
		input(p, "Depth", 0, lastDepth.id);
		p.set("Strength", strength);
		beams.output();
		GlState.draw();
		p = use("shafts_blur");
		input(p, "Shafts", 0, beams.id);
		calmBeams.output();
		GlState.draw();
		p = use("shafts_add");
		input(p, "Shafts", 0, calmBeams.id);
		input(p, "Depth", 1, lastDepth.id);
		p.set("HalfTexel", 1f / beams.w, 1f / beams.h);
		target(GL30.GL_FRAMEBUFFER, color);
		GL11.glViewport(0, 0, width, height);
		GlState.add();
		GlState.draw();
		GlState.replace();
	}

	/**
	 * Puts a picture of w by h points together from this frame and the ones before, each of which knows other points of it.
	 *
	 * @param known whether the last picture shows the same place
	 * @param turn  how far the stars have moved around the pole since then
	 * @return the texture with the result
	 */
	int average(int color, int depthBuffer, boolean known, float turn, int w, int h) {
		int at = historyAt ^ 1;
		Image now = history[at], before = history[historyAt];
		boolean lost = now.ensure(w, h);
		lost |= before.ensure(w, h);
		boolean first = moved[at].ensure(width, height);
		first |= moved[historyAt].ensure(width, height);
		GlProgram p = use("moved");
		input(p, "Depth", 0, lastDepth.id);
		input(p, "HandDepth", 1, depthBuffer);
		input(p, "Before", 2, moved[historyAt].id);
		p.set("First", first ? 1f : 0f);
		p.set("Turn", turn);
		moved[at].output();
		GlState.draw();
		p = use("taau");
		input(p, "Current", 0, color);
		input(p, "History", 1, before.id);
		input(p, "Moved", 2, moved[at].id);
		p.set("Keep", lost || !known ? 0f : 1f);
		now.output();
		GlState.draw();
		historyAt = at;
		return now.id;
	}

	void dropHistory() {
		history[0].delete();
		history[1].delete();
		moved[0].delete();
		moved[1].delete();
	}

	/** Glow of bright things and the exposure. {@code step}: how far the eye adapts this frame. Returns the glow. */
	int glow(int picture, float step, float adapt) {
		GlProgram p = use("bloom_down");
		int src = picture, w = width, h = height;
		for (int i = 0; i < down.length; i++) {
			input(p, "Source", 0, src);
			p.set("Texel", 1f / w, 1f / h);
			p.set("First", i == 0 ? 1 : 0);
			down[i].output();
			GlState.draw();
			src = down[i].id;
			w = down[i].w;
			h = down[i].h;
		}
		if (down.length == 0) return picture;
		p = use("exposure");
		input(p, "Small", 0, down[Math.min(4, down.length - 1)].id);
		input(p, "Before", 1, exposure[exposureAt].id);
		p.set("Step", step);
		p.set("Adapt", adapt);
		exposureAt ^= 1;
		exposure[exposureAt].output();
		GlState.draw();
		p = use("bloom_up");
		Image low = down[down.length - 1];
		for (int i = down.length - 2; i >= 0; i--) {
			input(p, "Source", 0, low.id);
			input(p, "Base", 1, down[i].id);
			p.set("Texel", 1f / low.w, 1f / low.h);
			p.set("Wide", 0.62f);
			up[i].output();
			GlState.draw();
			low = up[i];
		}
		return low.id;
	}

	/** A texture for the picture where the world is drawn smaller than the window. */
	int small() {
		small.ensure(width, height);
		return small.id;
	}

	/** Light becomes a picture: exposure, colours, sharpening, written into {@code out}. Both have w by h points. */
	void picture(int picture, int glow, int out, int w, int h, float[] grade, float[] lens, float[] shadows, float[] highlights, float[] mono, float scan, float film) {
		GlProgram p = use("final");
		input(p, "Picture", 0, picture);
		input(p, "Glow", 1, glow);
		input(p, "Exposure", 2, exposure[exposureAt].id);
		p.set("Grade", grade[0], grade[1], grade[2], grade[3]);
		p.set("Lens", lens[0], lens[1], lens[2], lens[3]);
		p.set("Tones", shadows[0], shadows[1], shadows[2], shadows[3]);
		p.set("Lights", highlights[0], highlights[1], highlights[2], highlights[3]);
		p.set("Mono", mono[0], mono[1], mono[2], mono[3]);
		p.set("Scan", scan);
		p.set("Film", film);
		p.set("Size", (float) w, (float) h);
		target(GL30.GL_FRAMEBUFFER, out);
		GL11.glViewport(0, 0, w, h);
		GlState.draw();
	}

	/**
	 * What falls out of the sky, over the finished picture: this way it stays sharp at any render scale and leaves no trail.
	 *
	 * @param seconds 0 to 64, see {@code weather.vsh}; @param hand the depth buffer as the hand has left it
	 */
	void weather(net.minecraft.client.Minecraft client, Storm storm, boolean below, float seconds, int hand, int out, int w, int h, float[] grade, float[] shadows, float[] highlights, float[] mono,
			LightSettings.Detail detail) {
		var at = client.gameRenderer.getMainCamera().getPosition();
		int land = below ? noClouds.id : Rainfall.texture(client, at.x, at.z); // no roof matters under the great roof
		float much = new float[] {0.35f, 0.6f, 1f, 1.5f}[detail.ordinal()];
		boolean water = !below && (storm.fall[0] == Storm.RAIN || storm.fall[0] == Storm.DROP);
		int drops = Math.round(storm.fall[1] * much), dry = storm.snow == null ? drops : Math.round(drops * (1f - Rainfall.snowy)), splashes = water ? Math.round(420 * much) : 0;
		GlProgram p = use("weather");
		input(p, "Depth", 0, lastDepth.id);
		input(p, "HandDepth", 1, hand);
		input(p, "Exposure", 2, exposure[exposureAt].id);
		input(p, "Heights", 3, land);
		p.set("Time", seconds);
		p.set("Main", storm.fall[0], storm.fall[2], storm.fall[3], storm.fall[4]);
		p.set("More", storm.fall[5], storm.fall[6], storm.fall[7], below ? 2f : storm.everywhere ? 1f : 0f);
		p.set("Tint", storm.tint[0], storm.tint[1], storm.tint[2], storm.other[1]);
		p.set("Other", storm.other[0], storm.other[2], storm.other[3], storm.other[4]);
		p.set("OtherTint", storm.otherTint[0], storm.otherTint[1], storm.otherTint[2], storm.other[5]);
		float[] snow = storm.snow;
		p.set("Snow", snow == null ? 0f : snow[0], snow == null ? 0f : snow[1], snow == null ? 0f : snow[2], snow == null ? 0f : snow[3]);
		p.set("SnowTint", storm.snowTint[0], storm.snowTint[1], storm.snowTint[2], dry);
		p.set("Splash", (float) drops, storm.fall[0] == Storm.DROP ? 0.26f : 0.11f);
		p.set("Grade", grade[0], grade[1], grade[2], grade[3]);
		p.set("Tones", shadows[0], shadows[1], shadows[2], shadows[3]);
		p.set("Lights", highlights[0], highlights[1], highlights[2], highlights[3]);
		p.set("Mono", mono[0], mono[1], mono[2], mono[3]);
		target(GL30.GL_FRAMEBUFFER, out);
		GL11.glViewport(0, 0, w, h);
		GlState.over();
		GL14.glBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
		GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, (drops + splashes) * 6);
		GlState.replace();
	}

	/** The game's textures may be made anew at any time: none stays attached between frames. */
	void letGo() {
		target(GL30.GL_FRAMEBUFFER, 0);
	}

	/** Frees everything; {@link #create} starts again. */
	void delete() {
		MoonPicture.delete();
		Rainfall.delete();
		for (GlProgram p : programs.values()) p.delete();
		programs.clear();
		map = null;
		if (solid != null) solid.delete();
		if (nextSolid != null) nextSolid.delete();
		solid = nextSolid = null;
		solidFor = nextFor = -1;
		for (Image i : new Image[]{transmittance, multi, sky, table, cloudShadow, cloudField, depth, lastDepth, rawCorners, corners, clouds, beams, calmBeams, scene,
				history[0], history[1], moved[0], moved[1], exposure[0], exposure[1], white, noClouds, small, heaven}) i.delete();
		for (Image i : down) i.delete();
		for (Image i : up) i.delete();
		down = new Image[0];
		up = new Image[0];
		if (noise != 0) GL11.glDeleteTextures(noise);
		if (noDepth != 0) GL11.glDeleteTextures(noDepth);
		if (stars != 0) GL11.glDeleteTextures(stars);
		stars = 0;
		heavenKey = -1;
		if (targetFbo != 0) GL30.glDeleteFramebuffers(targetFbo);
		for (int s : new int[]{atlasSampler, testSampler, plainSampler}) if (s != 0) GL33.glDeleteSamplers(s);
		noise = noDepth = targetFbo = atlasSampler = testSampler = plainSampler = 0;
		SunShadows.release();
	}
}
