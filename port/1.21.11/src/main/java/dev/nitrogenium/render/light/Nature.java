package dev.nitrogenium.render.light;

import dev.nitrogenium.render.light.LightSettings.Look;

import java.util.EnumMap;

/**
 * What makes a style another world and not another colour: the clouds it has, how hard its light is, what hangs in its air and how its
 * water moves. {@link Mood} has the colours. Factors stand beside the player's own settings and never replace them.
 */
final class Nature {
	/** Clouds: how often along the wind and across it (steps of a half: the sky repeats), how torn, how much they tower; how thick in blocks, how much higher, how dark below; 1: drawn. */
	private float[] clouds = {1, 1, 1, 0, 110, 0, 1, 0};
	/** How much more of the sky they cover; light from the land on their bellies. */
	private float cover, under;
	/** The sun, the sky, softness of shadows; light in steps, light that goes round edges, light through leaves; corners. */
	private float[] light = {1, 1, 1, 0, 0, 1, 1};
	/** Beams, the glow round the sun; mist on the ground (blocks⁻¹ x 1000), how high it stands, how patchy, how much of it stays by day. */
	private float[] air = {1, 0, 0, 12, 0.5f, 0.3f};
	/** Height of the waves, how often, how clear; lines of a drawing on it, nets of light below; colour rgb and how much of it. */
	private float[] water = {1, 1, 0, 0, 1, 1, 1, 1, 0};
	/** Lines round things; light that creeps into the film; how bright the picture is. */
	private float[] lens = {0, 0, 1};

	private static final EnumMap<Look, Nature> ALL = new EnumMap<>(Look.class);
	private static final Nature PLAIN = new Nature();

	static {
		// the game itself, with light: crisp to the edge of the land, white clouds, blue water
		of(Look.NEUTRAL).clouds(1f, 1f, 0.9f, 0f, 110f, 0f, 0.65f, 0f).light(1f, 1.1f, 1f, 0f, 0f, 1f, 0.9f).air(0.8f, 0.12f, 0f, 12f, 0.5f).water(0.8f, 1f, -0.15f, 0f, 0.8f);
		// a late summer evening: small flocks of clouds, soft light, honey over the meadows, water at rest
		of(Look.WARM).clouds(2f, 1.5f, 0.6f, 0f, 70f, 40f, 0.7f, 0f).cover(0.02f, 0f).light(1.06f, 0.96f, 1.7f, 0f, 0.55f, 1.35f, 0.85f)
				.air(1.5f, 1.1f, 1.6f, 16f, 0.6f).water(0.45f, 0.75f, 0.10f, 0f, 1.0f).lens(0f, 0.15f, 0.92f);
		// frost: threads of ice high up, not a grain of dust, edges like glass
		of(Look.COLD).clouds(0.5f, 2.5f, 1.9f, 0f, 60f, 110f, 0.45f, 0f).cover(0.10f, 0f).light(1.10f, 0.92f, 0.25f, 0f, 0f, 0.7f, 1.0f)
				.air(0.5f, 0.10f, 0f, 12f, 0.5f).water(1.35f, 1.5f, 0.25f, 0f, 0.7f).tint(0.10f, 0.38f, 0.62f, 0.35f);
		// heavy layers, beams through them, water like a mirror
		of(Look.CINEMATIC).clouds(0.5f, 1.5f, 1.1f, 0.15f, 130f, -20f, 1.45f, 0f).cover(0.12f, 0f).light(1.18f, 0.70f, 0.8f, 0f, 0f, 0.9f, 1.0f)
				.air(2.0f, 0.75f, 2.4f, 22f, 0.8f).water(0.30f, 0.5f, -0.15f, 0f, 0.6f).tint(0.05f, 0.30f, 0.34f, 0.45f).lens(0f, 0.10f, 0.78f);
		// holidays: clean air, white heaps, a sea one sees through
		of(Look.VIVID).clouds(1f, 1f, 0.55f, 0.55f, 150f, 0f, 0.55f, 0f).cover(0.02f, 0f).light(1.02f, 1.28f, 0.7f, 0f, 0.25f, 1.25f, 0.6f)
				.air(0.4f, 0.10f, 0f, 12f, 0.5f).water(0.85f, 1.0f, 0.45f, 0f, 1.8f).tint(0.02f, 0.62f, 0.78f, 0.60f);
		// a lamp, a wall and rain on its way
		of(Look.NOIR).clouds(0.5f, 1f, 1.5f, 0.1f, 150f, -50f, 1.9f, 0f).cover(0.24f, 0f).light(1.45f, 0.42f, 0.15f, 0f, 0f, 0.6f, 1.0f)
				.air(2.0f, 0.5f, 5.0f, 12f, 0.9f, 0.45f).water(0.35f, 0.75f, -0.40f, 0f, 0.4f).lens(0f, 0.25f, 0.72f);
		// a drawing: three tones of light, ink round everything, round clouds, lines on the water
		of(Look.NOON).clouds(1f, 1f, 0f, 0.7f, 130f, -10f, 0.7f, 1f).cover(0.0f, 0f).light(1.05f, 1.15f, 0.1f, 1f, 0f, 0.6f, 0.35f)
				.air(0f, 0f, 0f, 12f, 0.5f).water(0.35f, 0.5f, 0.10f, 1f, 0f).tint(0.10f, 0.62f, 0.72f, 0.75f).lens(1f, 0f, 0.92f);
		// a wall of cloud over the sea, blue shade in two tones, glitter
		of(Look.SUMMER).clouds(0.5f, 0.5f, 1.0f, 1f, 420f, -20f, 0.8f, 0.25f).cover(0.02f, 0f).light(1.12f, 1.10f, 0.35f, 0.55f, 0.1f, 1.5f, 0.6f)
				.air(0.6f, 0.30f, 0f, 12f, 0.5f).water(0.95f, 1.0f, 0.30f, 0f, 1.5f).tint(0.03f, 0.42f, 0.80f, 0.55f).lens(0f, 0.10f, 0.98f);
		// a wet town at night: glow in the mist, low flat clouds with its light on them
		of(Look.NEON).clouds(0.5f, 1.5f, 0.8f, 0f, 60f, -50f, 1.3f, 0f).cover(0.10f, 1f).light(0.90f, 0.85f, 1.2f, 0f, 0.3f, 0.8f, 1.0f)
				.air(1.6f, 0.6f, 3.2f, 14f, 0.7f).water(0.20f, 0.75f, -0.30f, 0f, 0.5f).tint(0.10f, 0.06f, 0.42f, 0.70f).lens(0f, 0.35f, 0.88f);
		// light from everywhere and nowhere, a lid on the sky
		of(Look.CODE).clouds(1.5f, 1.5f, 0.5f, 0f, 50f, -30f, 1.2f, 0f).cover(0.30f, 0f).light(0.62f, 1.30f, 2.2f, 0f, 0.7f, 0.5f, 1.0f)
				.air(0.5f, 0.2f, 1.8f, 30f, 0.2f).water(0.15f, 0.5f, -0.45f, 0f, 0.3f).tint(0.04f, 0.26f, 0.12f, 0.75f).lens(0f, 0f, 0.80f);
		// dust: the sun has a wide court, what is far is gone, the river carries sand
		of(Look.DUNE).clouds(0.5f, 3f, 1.7f, 0f, 50f, 70f, 0.4f, 0f).cover(0.0f, 0f).light(0.92f, 1.10f, 2.0f, 0f, 0.35f, 0.8f, 0.9f)
				.air(1.3f, 2.6f, 4.0f, 34f, 0.55f, 0.85f).water(0.55f, 1.0f, -0.62f, 0f, 0.2f).tint(0.58f, 0.36f, 0.16f, 0.80f).lens(0f, 0.15f, 0.88f);
		// torn clouds, black water, red over the ground
		of(Look.BLOOD).clouds(1f, 0.5f, 2.0f, 0.25f, 170f, -40f, 2.1f, 0f).cover(0.10f, 0f).light(1.30f, 0.55f, 0.4f, 0f, 0f, 0.8f, 1.0f)
				.air(1.6f, 1.2f, 4.2f, 9f, 1f, 0.45f).water(0.60f, 0.75f, -0.62f, 0f, 0.2f).tint(0.20f, 0.02f, 0.02f, 0.85f).lens(0f, 0.20f, 0.74f);
		// the bottom of a chasm: shafts of light, layers of haze below, water without colour
		of(Look.DEEP).clouds(1f, 1.5f, 1.2f, 0.2f, 120f, 20f, 0.8f, 0f).cover(0.10f, 0f).light(1.10f, 0.92f, 0.9f, 0f, 0.5f, 1.6f, 0.9f)
				.air(2.0f, 1.0f, 3.4f, 26f, 0.8f, 0.55f).water(0.55f, 0.75f, 0.45f, 0f, 2.2f).tint(0.03f, 0.55f, 0.55f, 0.55f).lens(0f, 0.15f, 0.80f);
		// nobody has cut the green for thousands of years
		of(Look.STONE).clouds(1f, 1f, 1.25f, 0.65f, 190f, 0f, 1.0f, 0f).cover(0.03f, 0f).light(1.14f, 1.02f, 0.5f, 0f, 0.1f, 2.0f, 1.0f)
				.air(1.3f, 0.35f, 1.4f, 10f, 1f).water(1.10f, 1.5f, 0.35f, 0f, 1.6f).tint(0.05f, 0.50f, 0.42f, 0.45f);
		// a village in another world: clean air after rain, white heaps of cloud over the wheat, clear water that somebody has just learnt to call
		of(Look.OTHER).clouds(1f, 1f, 0.75f, 0.85f, 240f, 0f, 0.65f, 0f).cover(0.02f, 0f).light(1.05f, 1.14f, 1.3f, 0f, 0.45f, 1.7f, 0.7f)
				.air(1.4f, 0.45f, 0.8f, 14f, 0.8f).water(0.70f, 1.0f, 0.45f, 0f, 1.8f).tint(0.05f, 0.46f, 0.74f, 0.50f).lens(0f, 0.15f, 0.98f);
		// an old roll: flat light, veiled sky, red round everything bright
		of(Look.FILM).clouds(0.5f, 1f, 0.8f, 0f, 80f, 0f, 0.9f, 0f).cover(0.16f, 0f).light(0.86f, 1.12f, 1.8f, 0f, 0.45f, 1.0f, 0.8f)
				.air(0.8f, 0.9f, 1.2f, 40f, 0.2f).water(0.70f, 0.75f, -0.10f, 0f, 0.6f).lens(0f, 1f, 0.86f);
		of(Look.NIGHTCAM).light(1.2f, 0.9f, 0.6f, 0f, 0f, 1f, 1f).air(0.4f, 0.3f, 0f, 12f, 0.5f);
		of(Look.CUPRUM).clouds(0.5f, 1.5f, 1.3f, 0f, 90f, 0f, 1.5f, 0f).cover(0.10f, 0f).light(1.12f, 0.80f, 0.8f, 0f, 0f, 1.0f, 1.0f)
				.air(1.6f, 1.0f, 3.0f, 14f, 0.8f).water(0.40f, 0.5f, -0.25f, 0f, 0.6f).tint(0.05f, 0.42f, 0.34f, 0.65f).lens(0f, 0.15f, 0.82f);
	}

	private static Nature of(Look l) {
		Nature n = new Nature();
		ALL.put(l, n);
		return n;
	}

	private Nature clouds(float... v) {
		clouds = v;
		return this;
	}

	private Nature cover(float cover, float under) {
		this.cover = cover;
		this.under = under;
		return this;
	}

	private Nature light(float... v) {
		light = v;
		return this;
	}

	private Nature air(float... v) {
		System.arraycopy(v, 0, air, 0, v.length);
		return this;
	}

	private Nature water(float... v) {
		System.arraycopy(v, 0, water, 0, 5);
		return this;
	}

	private Nature tint(float... v) {
		System.arraycopy(v, 0, water, 5, 4);
		return this;
	}

	private Nature lens(float... v) {
		System.arraycopy(v, 0, lens, 0, v.length);
		return this;
	}

	private static Nature mixed;
	private static Look mixedLook;
	private static float mixedShare = -1;

	/** A style as far away from the game's own look as the player wants it, see {@link Mood}. */
	static Nature at(Look look, double strength) {
		if (look == null) return PLAIN;
		Nature b = ALL.getOrDefault(look, PLAIN), a = ALL.get(Look.NEUTRAL);
		float k = Mood.share(look, strength);
		if (k >= 1f || a == b) return b;
		if (look == mixedLook && k == mixedShare) return mixed;
		Nature m = new Nature();
		// the shape of its clouds is what one knows a style by, and takes nothing from the game
		m.clouds = lerp(a.clouds, b.clouds, 0.5f + 0.5f * k);
		m.clouds[0] = b.clouds[0];
		m.clouds[1] = b.clouds[1];
		m.cover = b.cover * k;
		m.under = b.under * k;
		m.light = lerp(a.light, b.light, k);
		m.air = lerp(a.air, b.air, k);
		m.water = lerp(a.water, b.water, k);
		for (int i = 5; i < 8; i++) m.water[i] = b.water[i];
		m.lens = lerp(a.lens, b.lens, k);
		mixed = m;
		mixedLook = look;
		mixedShare = k;
		return m;
	}

	private static float[] lerp(float[] a, float[] b, float k) {
		float[] c = new float[a.length];
		for (int i = 0; i < c.length; i++) c[i] = a[i] + (b[i] - a[i]) * k;
		return c;
	}

	// ---- factors for numbers that are there already

	float sun() { return light[0]; }

	float sky() { return light[1]; }

	float softness() { return light[2]; }

	float leaves() { return light[5]; }

	float corners() { return light[6]; }

	float beams() { return air[0]; }

	float cover() { return cover; }

	float thick() { return clouds[4]; }

	float lift() { return clouds[5]; }

	float waves() { return water[0]; }

	float clearer() { return water[2]; }

	/** Lines round things. */
	float ink() { return lens[0]; }

	/** Light of the film round what is bright. */
	float film() { return lens[1]; }

	/** How bright the picture is. */
	float exposure() { return lens[2]; }

	/**
	 * The four lines at the end of the frame block (see frame.glsl). {@code rain}: a closed cover has no towers and no drawing.
	 * {@code up}: height of the sun; the mist lifts when it stands high. {@code stormy}: how much of the style's own weather there is.
	 */
	void put(float rain, float up, Storm storm, float stormy) {
		float mist = air[2] * 0.001f * (1f - (1f - air[5]) * SkyState.smooth(0.10f, 0.50f, up) * (1f - rain)), high = air[3];
		if (storm != null && stormy > 0f) { // the storm brings its own
			mist += (storm.mist[0] * 0.001f - mist) * stormy;
			high += (storm.mist[1] - high) * stormy;
		}
		FrameBlock.put(clouds[0], clouds[1], clouds[2] * (1f - 0.4f * rain), clouds[3] * (1f - rain));
		FrameBlock.put(clouds[6], clouds[7], under, air[1]);
		FrameBlock.put(light[3], light[4], mist, high);
		FrameBlock.put(water[1], water[3], water[4], storm != null ? Math.max(air[4], stormy * 0.6f) : air[4]);
	}

	/** Colour of the water where the player has chosen none. */
	float[] tint() {
		return new float[] {water[5], water[6], water[7], water[8]};
	}
}
