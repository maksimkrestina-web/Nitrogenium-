package dev.nitrogenium.render.light;

import dev.nitrogenium.render.light.LightSettings.Look;

import java.util.EnumMap;

/**
 * The weather of a style: what comes down when it rains in the game, how the air, the sky and the wind are then, and what lightning looks
 * like. When it rains is the game's business; only what one sees is another.
 */
final class Storm {
	/** Things that fall: a streak of water, a flake, dust in the wind, ash, a petal or a leaf, a sign, a drawn drop, a light. */
	static final int RAIN = 0, FLAKE = 1, DUST = 2, ASH = 3, PETAL = 4, SIGN = 5, DROP = 6, LIGHT = 7;

	/** What falls: kind, how many, blocks per second (below 0: it rises), length or size, width; how thick, light of its own, how it sways. */
	float[] fall = {RAIN, 5500, 20, 0.85f, 0.014f, 0.40f, 0, 0};
	float[] tint = {0.85f, 0.92f, 1f};
	/** Something else between them: kind, share, blocks per second, size, how thick, light of its own; colour. */
	float[] other = {RAIN, 0, 0, 0, 0, 0};
	float[] otherTint = {1, 1, 1};
	/** Where the game has snow: blocks per second, size, how it sways, how thick; colour. Null: the same as everywhere. */
	float[] snow = {1.5f, 0.105f, 0.6f, 1f};
	float[] snowTint = {1, 1, 1};
	/** Wind in blocks per second: along x and z. */
	float windX = 1.6f, windZ = 0.7f;
	/** How much the sky closes, how much thicker the haze gets, more clouds, how wet the ground is, how bright the picture is. */
	float grey = 1, haze = 3, cover = 0.5f, wet = 1, bright = 1;
	/** Mist then: blocks⁻¹ x 1000, height, how fast its banks run by, 0 to 1. */
	float[] mist = {3f, 20f, 0.2f};
	/** The sky takes this colour, and how much of it. */
	float[] sky = {1, 1, 1, 0};
	/** Lightning: colour, and how often there is a far one, 0 to 1. */
	float[] flash = {0.80f, 0.88f, 1f, 0.35f};
	/** It falls in the desert as well; the wind can be heard; it does not sound like rain. */
	boolean everywhere, howls, silent;

	private static final EnumMap<Look, Storm> ALL = new EnumMap<>(Look.class);
	private static final Storm PLAIN = new Storm();

	static {
		// sun shower: gold in every drop
		of(Look.WARM).falls(RAIN, 2400, 15, 0.55f, 0.015f, 0.55f, 0.10f, 0).tint(1f, 0.84f, 0.55f).other(LIGHT, 0.10f, -0.4f, 0.040f, 0.6f, 1f, 1f, 0.72f, 0.32f)
				.snow(0.9f, 0.13f, 0.8f, 1f, 1f, 0.92f, 0.80f).wind(1f, 0.4f).air(0.40f, 1.6f, 0.16f, 0.8f, 1f).mist(3f, 18f, 0.2f).flash(1f, 0.80f, 0.50f, 0.15f);
		// blizzard, also where the game has rain
		of(Look.COLD).falls(FLAKE, 10000, 3.5f, 0.066f, 0, 0.90f, 0, 0.5f).tint(0.92f, 0.97f, 1f).same().wind(15f, 6f).air(0.92f, 4f, 0.5f, 0f, 1.02f).mist(24f, 48f, 1f)
				.sky(0.72f, 0.84f, 1f, 0.70f).flash(0.70f, 0.86f, 1f, 0.25f).howls().silent();
		// a slow heavy shower
		of(Look.CINEMATIC).falls(RAIN, 6500, 11, 1.5f, 0.013f, 0.48f, 0, 0).tint(0.86f, 0.95f, 1f).wind(2.4f, 0.8f).air(0.90f, 3.5f, 0.4f, 1f, 0.92f).mist(7f, 26f, 0.5f)
				.sky(0.30f, 0.52f, 0.58f, 0.45f).flash(0.70f, 0.88f, 1f, 0.6f);
		// a warm downpour, every drop a lens
		of(Look.VIVID).falls(RAIN, 3800, 17, 0.42f, 0.024f, 0.55f, 0.06f, 0).tint(0.72f, 0.94f, 1f).wind(1.2f, 0.4f).air(0.60f, 1.4f, 0.3f, 1f, 1f).mist(1.5f, 14f, 0.3f)
				.sky(0.12f, 0.52f, 0.80f, 0.55f);
		// slanting rain in hard light
		of(Look.NOIR).falls(RAIN, 8000, 26, 1.5f, 0.012f, 0.62f, 0, 0).tint(1f, 1f, 1f).wind(9f, 3f).air(1f, 2.6f, 0.4f, 1f, 0.90f).mist(9f, 14f, 0.8f).flash(1f, 1f, 1f, 1f);
		// drawn drops
		of(Look.NOON).falls(DROP, 1500, 13, 0.46f, 0.11f, 1f, 1f, 0).tint(0.22f, 0.62f, 1f).snow(1.6f, 0.11f, 0.5f, 1f, 1f, 1f, 1f).wind(1.5f, 0.5f)
				.air(0.30f, 0.6f, 0.25f, 0.4f, 1f).mist(0f, 14f, 0f).flash(1f, 0.92f, 0.35f, 0.3f);
		// rain in the sun, and a rainbow
		of(Look.SUMMER).falls(RAIN, 3600, 18, 0.7f, 0.015f, 0.58f, 0.12f, 0).tint(0.90f, 0.97f, 1f).wind(1.4f, 0.4f).air(0.28f, 1.1f, 0.10f, 1f, 1.02f).mist(0.8f, 14f, 0.3f)
				.flash(0.85f, 0.90f, 1f, 0.2f);
		// drops with the light of signs in them
		of(Look.NEON).falls(RAIN, 6000, 19, 1.0f, 0.014f, 0.75f, 0.85f, 0).tint(1f, 0.22f, 0.82f).other(RAIN, 0.45f, 19, 1.0f, 0.75f, 0.85f, 0.18f, 0.80f, 1f)
				.snow(1.4f, 0.10f, 0.6f, 1f, 0.96f, 0.62f, 1f).wind(1.5f, 0.5f).air(0.80f, 2.6f, 0.4f, 1f, 1f).mist(7f, 16f, 0.5f).sky(0.42f, 0.14f, 0.80f, 0.65f).flash(1f, 0.32f, 0.95f, 0.7f);
		// signs run down in columns
		of(Look.CODE).falls(SIGN, 7000, 6, 0.22f, 0, 1f, 1f, 0).tint(0.22f, 1f, 0.40f).same().wind(0f, 0f).air(0.75f, 1.8f, 0.3f, 0f, 0.90f).mist(4f, 30f, 0.1f)
				.sky(0.10f, 0.52f, 0.22f, 0.70f).flash(0.45f, 1f, 0.55f, 0.4f).silent();
		// the desert gets up
		of(Look.DUNE).falls(DUST, 10000, 1.5f, 0.75f, 0.042f, 0.50f, 0, 0.3f).tint(1f, 0.66f, 0.34f).same().wind(21f, 8f).air(0.30f, 2.2f, -0.3f, 0f, 0.92f).mist(36f, 70f, 1f)
				.sky(0.95f, 0.50f, 0.20f, 0.85f).flash(1f, 0.70f, 0.42f, 0.5f).everywhere().howls().silent();
		// not water
		of(Look.BLOOD).falls(RAIN, 4400, 13, 0.70f, 0.022f, 0.85f, 0, 0).tint(0.62f, 0.012f, 0.016f).other(ASH, 0.12f, 1.2f, 0.050f, 0.9f, 1f, 1f, 0.30f, 0.10f)
				.snow(1.1f, 0.10f, 0.6f, 1f, 0.80f, 0.10f, 0.10f).wind(3.5f, 1.2f).air(0.85f, 2.6f, 0.4f, 1f, 0.90f).mist(9f, 12f, 0.7f).sky(0.80f, 0.07f, 0.05f, 0.80f).flash(1f, 0.12f, 0.08f, 0.9f);
		// what lies below sends its lights up
		of(Look.DEEP).falls(LIGHT, 3000, -1.5f, 0.070f, 0, 0.9f, 1f, 1f).tint(0.42f, 1f, 0.78f).same().wind(0.8f, 0.3f).air(0.65f, 2.2f, 0.3f, 0.6f, 0.94f).mist(13f, 34f, 0.5f)
				.sky(0.10f, 0.55f, 0.58f, 0.70f).flash(0.45f, 1f, 0.90f, 0.5f).silent();
		// the rainy season: water and leaves
		of(Look.STONE).falls(RAIN, 6500, 21, 0.9f, 0.014f, 0.46f, 0, 0).tint(0.84f, 0.96f, 0.92f).other(PETAL, 0.14f, 1.6f, 0.15f, 1f, 0, 0.20f, 0.42f, 0.08f)
				.wind(5.5f, 2f).air(0.85f, 3f, 0.45f, 1f, 0.95f).mist(7f, 14f, 0.8f).flash(0.86f, 1f, 0.90f, 0.5f);
		// petals, and light between them
		of(Look.OTHER).falls(PETAL, 3400, 1.3f, 0.12f, 0, 1f, 0.12f, 1f).tint(1f, 0.62f, 0.76f).other(LIGHT, 0.35f, -0.35f, 0.050f, 0.85f, 1f, 0.72f, 0.80f, 1f).same()
				.wind(2.6f, 1f).air(0.35f, 1.5f, 0.12f, 0.3f, 1f).mist(3.5f, 18f, 0.5f).sky(0.86f, 0.56f, 0.86f, 0.35f).flash(0.86f, 0.74f, 1f, 0.2f).silent();
		of(Look.FILM).falls(RAIN, 4800, 20, 1.0f, 0.014f, 0.52f, 0, 0).tint(1f, 0.96f, 0.86f).wind(3f, 1f).air(1f, 2.6f, 0.4f, 1f, 0.96f).mist(4f, 30f, 0.3f).flash(1f, 0.96f, 0.84f, 0.5f);
		// a camera has a lamp: what is near it burns out
		of(Look.NIGHTCAM).falls(RAIN, 4600, 22, 1.1f, 0.012f, 0.60f, 0.35f, 0).tint(1f, 1f, 1f).wind(2f, 1f).air(1f, 2.6f, 0.4f, 1f, 1f).mist(5f, 16f, 0.5f).flash(1f, 1f, 1f, 0.5f);
		// the green of old metal comes off
		of(Look.CUPRUM).falls(ASH, 3000, 1.0f, 0.055f, 0, 0.95f, 0.15f, 0.8f).tint(0.30f, 0.82f, 0.66f).same().wind(1.2f, 0.4f).air(0.80f, 3f, 0.35f, 0.3f, 0.86f).mist(13f, 26f, 0.6f)
				.sky(0.16f, 0.52f, 0.44f, 0.60f).flash(1f, 0.62f, 0.34f, 0.4f).silent();
	}

	private static Storm of(Look l) {
		Storm s = new Storm();
		ALL.put(l, s);
		return s;
	}

	private Storm falls(float... v) {
		fall = v;
		return this;
	}

	private Storm tint(float... v) {
		tint = v;
		return this;
	}

	private Storm other(float... v) {
		System.arraycopy(v, 0, other = new float[6], 0, 6);
		System.arraycopy(v, 6, otherTint = new float[3], 0, 3);
		return this;
	}

	private Storm snow(float... v) {
		System.arraycopy(v, 0, snow = new float[4], 0, 4);
		System.arraycopy(v, 4, snowTint = new float[3], 0, 3);
		return this;
	}

	/** Snow or rain, it makes no difference here. */
	private Storm same() {
		snow = null;
		return this;
	}

	private Storm wind(float x, float z) {
		windX = x;
		windZ = z;
		return this;
	}

	private Storm air(float grey, float haze, float cover, float wet, float bright) {
		this.grey = grey;
		this.haze = haze;
		this.cover = cover;
		this.wet = wet;
		this.bright = bright;
		return this;
	}

	private Storm mist(float... v) {
		mist = v;
		return this;
	}

	private Storm sky(float... v) {
		sky = v;
		return this;
	}

	private Storm flash(float... v) {
		flash = v;
		return this;
	}

	private Storm everywhere() {
		everywhere = true;
		return this;
	}

	private Storm howls() {
		howls = true;
		return this;
	}

	private Storm silent() {
		silent = true;
		return this;
	}

	static Storm at(Look look) {
		return look == null ? PLAIN : ALL.getOrDefault(look, PLAIN);
	}

	/** The sky of the style becomes that of its storm. */
	void paint(Mood.Now mood, float rain) {
		float k = sky[3] * rain, luma = 0.2126f * sky[0] + 0.7152f * sky[1] + 0.0722f * sky[2];
		if (k <= 0f) return;
		float all = 1f - (1f - mood.top[3]) * (1f - k), w = k / Math.max(all, 1e-4f);
		for (float[] to : new float[][] {mood.top, mood.low}) {
			for (int i = 0; i < 3; i++) to[i] = to[i] * (1f - w) + sky[i] / Math.max(luma, 0.05f) * w;
			to[3] = all;
		}
		mood.near[3] *= 1f - 0.7f * k;
		mood.back[3] *= 1f - 0.7f * k;
	}
}
