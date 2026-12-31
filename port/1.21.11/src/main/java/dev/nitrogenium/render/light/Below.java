package dev.nitrogenium.render.light;

import dev.nitrogenium.render.light.LightSettings.Look;

import java.util.EnumMap;

/**
 * The Nether of a style: what colour its air has, what light the sea of lava sends up, how the smoke hangs under the roof and what flies
 * about. The colour of the biome always stays in it: a warped forest is never a crimson one.
 */
final class Below {
	/** Colour of the air (only the colour counts), how much of it takes the place of the biome's, how bright it is. */
	private float[] air = {1, 1, 1, 0, 1};
	/** Light of the fire below, how high it reaches in blocks. */
	private float[] fire = {0.30f, 0.062f, 0.010f, 11f};
	/** How thick the air is, how dark the smoke, how it drifts in banks, how much of the fire lies on things. */
	private float[] smoke = {1f, 1f, 0.6f, 1f};
	/** Colour of the lava, how much its crust stands out. */
	private float[] lava = {1, 1, 1, 1};
	/** What flies about. */
	final Storm sparks = new Storm().falls(Storm.LIGHT, 1700, -1.5f, 0.080f, 0, 1f, 1f, 1f).tint(1f, 0.52f, 0.14f).other(Storm.ASH, 0.45f, 0.35f, 0.050f, 0.65f, 0f, 0.60f, 0.52f, 0.50f)
			.same().wind(0.8f, 0.3f).everywhere();

	private static final EnumMap<Look, Below> ALL = new EnumMap<>(Look.class);
	private static final Below PLAIN = new Below();

	static {
		// embers of a hearth: gold in the air, soft smoke
		of(Look.WARM).air(1f, 0.44f, 0.12f, 0.55f, 1.1f).fire(0.50f, 0.150f, 0.018f, 14f).smoke(0.8f, 0.8f, 0.8f, 1.3f).lava(1.25f, 1.12f, 0.8f, 0.9f)
				.sparks.falls(Storm.LIGHT, 1600, -0.9f, 0.060f, 0, 0.95f, 1f, 1f).tint(1f, 0.70f, 0.26f).other(Storm.ASH, 0.15f, 0.3f, 0.045f, 0.5f, 0f, 0.8f, 0.66f, 0.5f);
		// the fire has gone out: ash like snow, only the lava is still warm
		of(Look.COLD).air(0.42f, 0.62f, 1f, 0.72f, 1.1f).fire(0.10f, 0.115f, 0.15f, 12f).smoke(1.05f, 0.8f, 0.8f, 0.7f).lava(1.15f, 0.95f, 0.8f, 1.2f)
				.sparks.falls(Storm.FLAKE, 3200, 0.9f, 0.060f, 0, 0.90f, 0.35f, 0.9f).tint(0.80f, 0.90f, 1f).other(Storm.LIGHT, 0.08f, -1.4f, 0.050f, 0.9f, 1f, 1f, 0.55f, 0.20f);
		// one light and a lot of dark: the fire against cold smoke
		of(Look.CINEMATIC).air(0.16f, 0.62f, 0.74f, 0.80f, 0.9f).fire(0.55f, 0.150f, 0.020f, 9f).smoke(1.1f, 1.6f, 1f, 1.5f).lava(1.45f, 1.15f, 0.85f, 1.3f)
				.sparks.falls(Storm.LIGHT, 900, -2.0f, 0.050f, 0, 0.95f, 1f, 1f).tint(1f, 0.50f, 0.16f).other(Storm.ASH, 0.5f, 0.5f, 0.045f, 0.7f, 0f, 0.42f, 0.50f, 0.52f);
		// clear air, all colours at full
		of(Look.VIVID).air(1f, 0.16f, 0.20f, 0.45f, 1.2f).fire(0.50f, 0.130f, 0.016f, 12f).smoke(0.55f, 0.5f, 0.4f, 1.3f).lava(1.25f, 1.12f, 0.75f, 1f)
				.sparks.falls(Storm.LIGHT, 1300, -1.6f, 0.060f, 0, 1f, 1f, 1f).tint(1f, 0.58f, 0.10f).other(Storm.ASH, 0.1f, 0.4f, 0.045f, 0.5f, 0f, 0.6f, 0.5f, 0.5f);
		// white fire, black smoke
		of(Look.NOIR).air(1f, 1f, 1f, 1f, 0.8f).fire(0.42f, 0.42f, 0.42f, 10f).smoke(1.25f, 2.0f, 1f, 1.3f).lava(1.7f, 1.7f, 1.7f, 1.5f)
				.sparks.falls(Storm.ASH, 2600, 0.8f, 0.060f, 0, 0.85f, 0.25f, 0.9f).tint(0.75f, 0.75f, 0.75f).other(Storm.LIGHT, 0.12f, -1.8f, 0.050f, 1f, 1f, 1f, 1f, 1f);
		// a drawing: flat bright air, no smoke, fat sparks
		of(Look.NOON).air(1f, 0.50f, 0.06f, 0.95f, 2.2f).fire(0.62f, 0.28f, 0.02f, 12f).smoke(0.6f, 0.15f, 0f, 1f).lava(1.35f, 1.25f, 0.6f, 0.6f)
				.sparks.falls(Storm.LIGHT, 420, -2.2f, 0.17f, 0, 1f, 1f, 0.6f).tint(1f, 0.84f, 0.20f).other(Storm.LIGHT, 0.4f, -2.2f, 0.13f, 1f, 1f, 1f, 0.36f, 0.14f);
		// the evening of a painted film: rose above, orange below
		of(Look.SUMMER).air(1f, 0.20f, 0.44f, 0.90f, 1.9f).fire(0.62f, 0.20f, 0.06f, 13f).smoke(0.60f, 0.35f, 0.7f, 1.3f).lava(1.3f, 1.15f, 0.95f, 0.8f)
				.sparks.falls(Storm.LIGHT, 1500, -1.0f, 0.070f, 0, 1f, 1f, 1f).tint(1f, 0.66f, 0.36f).other(Storm.LIGHT, 0.3f, -0.6f, 0.050f, 0.9f, 1f, 1f, 0.46f, 0.72f);
		// a town that burns in the wrong colours
		of(Look.NEON).air(0.62f, 0.16f, 1f, 0.80f, 1.1f).fire(0.40f, 0.055f, 0.30f, 16f).smoke(1f, 0.9f, 0.9f, 1.4f).lava(1.3f, 0.55f, 1.6f, 1.2f)
				.sparks.falls(Storm.LIGHT, 1500, -1.8f, 0.055f, 0, 1f, 1f, 1f).tint(1f, 0.24f, 0.80f).other(Storm.LIGHT, 0.45f, -1.8f, 0.055f, 1f, 1f, 0.20f, 0.86f, 1f);
		// signs rise where others have sparks
		of(Look.CODE).air(0.20f, 1f, 0.42f, 0.85f, 1f).fire(0.03f, 0.22f, 0.07f, 18f).smoke(1f, 1.1f, 0.4f, 1f).lava(0.42f, 1.25f, 0.75f, 1.2f)
				.sparks.falls(Storm.SIGN, 3000, 3.5f, 0.20f, 0, 0.9f, 1f, 0f).tint(0.24f, 1f, 0.42f).wind(0f, 0f);
		// sand storm under a roof
		of(Look.DUNE).air(1f, 0.46f, 0.16f, 0.80f, 1.5f).fire(0.46f, 0.17f, 0.035f, 16f).smoke(1.35f, 0.6f, 1f, 1.1f).lava(1.3f, 1.15f, 0.8f, 1f)
				.sparks.falls(Storm.DUST, 4200, 0.6f, 0.55f, 0.034f, 0.42f, 0.1f, 0.3f).tint(0.95f, 0.60f, 0.32f).other(Storm.LIGHT, 0.06f, -1.0f, 0.050f, 0.9f, 1f, 1f, 0.58f, 0.20f).wind(9f, 3.5f);
		// red to the bone
		of(Look.BLOOD).air(1f, 0.05f, 0.04f, 0.85f, 1f).fire(0.44f, 0.030f, 0.012f, 14f).smoke(1.15f, 1.5f, 1f, 1.5f).lava(1.35f, 0.60f, 0.45f, 1.4f)
				.sparks.falls(Storm.LIGHT, 1500, -2.0f, 0.050f, 0, 1f, 1f, 1f).tint(1f, 0.16f, 0.06f).other(Storm.ASH, 0.5f, 0.6f, 0.055f, 0.8f, 0f, 0.36f, 0.05f, 0.05f);
		// the last floor of the chasm: a glow that is not fire
		of(Look.DEEP).air(0.10f, 0.72f, 0.80f, 0.85f, 1.1f).fire(0.03f, 0.21f, 0.20f, 20f).smoke(1f, 1.2f, 0.9f, 1.2f).lava(1.2f, 1.0f, 0.9f, 1.1f)
				.sparks.falls(Storm.LIGHT, 2000, -0.8f, 0.085f, 0, 1f, 1f, 1f).tint(0.40f, 1f, 0.82f).other(Storm.LIGHT, 0.2f, -0.8f, 0.060f, 0.9f, 1f, 1f, 0.70f, 0.40f);
		// moss and fumes
		of(Look.STONE).air(0.52f, 0.85f, 0.22f, 0.65f, 1.1f).fire(0.36f, 0.13f, 0.018f, 9f).smoke(1.1f, 1.1f, 1f, 1f).lava(1.15f, 1.08f, 0.8f, 1.6f)
				.sparks.falls(Storm.ASH, 1600, 0.6f, 0.065f, 0, 0.85f, 0f, 1f).tint(0.62f, 0.66f, 0.52f).other(Storm.LIGHT, 0.25f, -1.4f, 0.050f, 0.9f, 1f, 1f, 0.60f, 0.20f);
		// burning petals
		of(Look.OTHER).air(0.62f, 0.32f, 1f, 0.85f, 1.6f).fire(0.46f, 0.13f, 0.20f, 14f).smoke(0.8f, 0.5f, 0.9f, 1.3f).lava(1.3f, 1.0f, 1.1f, 0.9f)
				.sparks.falls(Storm.PETAL, 1300, -0.7f, 0.12f, 0, 1f, 0.8f, 1f).tint(1f, 0.46f, 0.36f).other(Storm.LIGHT, 0.5f, -0.6f, 0.050f, 0.95f, 1f, 0.86f, 0.66f, 1f);
		of(Look.FILM).air(1f, 0.66f, 0.36f, 0.70f, 1.1f).fire(0.34f, 0.17f, 0.07f, 18f).smoke(1f, 0.8f, 0.7f, 1f).lava(1.3f, 1.2f, 1f, 1f)
				.sparks.falls(Storm.LIGHT, 900, -1.5f, 0.055f, 0, 0.95f, 1f, 1f).tint(1f, 0.76f, 0.46f).other(Storm.ASH, 0.6f, 0.4f, 0.050f, 0.7f, 0f, 0.7f, 0.62f, 0.52f);
		of(Look.NIGHTCAM).air(1f, 1f, 1f, 1f, 1f).fire(0.30f, 0.30f, 0.30f, 14f).smoke(1.2f, 1.2f, 0.8f, 1f).lava(1.6f, 1.6f, 1.6f, 1f)
				.sparks.falls(Storm.ASH, 2200, 0.5f, 0.055f, 0, 0.8f, 0.5f, 1f).tint(1f, 1f, 1f);
		of(Look.CUPRUM).air(0.24f, 0.86f, 0.66f, 0.85f, 1f).fire(0.40f, 0.14f, 0.045f, 9f).smoke(1.1f, 1.4f, 1f, 1.2f).lava(1.25f, 0.95f, 0.7f, 1.4f)
				.sparks.falls(Storm.ASH, 1800, 0.7f, 0.055f, 0, 0.9f, 0.15f, 0.9f).tint(0.32f, 0.80f, 0.64f).other(Storm.LIGHT, 0.2f, -1.6f, 0.050f, 0.9f, 1f, 1f, 0.52f, 0.24f);
	}

	private static Below of(Look l) {
		Below b = new Below();
		ALL.put(l, b);
		return b;
	}

	private Below air(float... v) {
		air = v;
		return this;
	}

	private Below fire(float... v) {
		fire = v;
		return this;
	}

	private Below smoke(float... v) {
		smoke = v;
		return this;
	}

	private Below lava(float... v) {
		lava = v;
		return this;
	}

	static Below at(Look look) {
		return look == null ? PLAIN : ALL.getOrDefault(look, PLAIN);
	}

	/** Its lines of the frame block (see frame.glsl). {@code thick}: the player's own setting for haze. */
	void put(float thick) {
		float luma = Math.max(0.05f, 0.2126f * air[0] + 0.7152f * air[1] + 0.0722f * air[2]) / air[4];
		FrameBlock.put(air[0] / luma, air[1] / luma, air[2] / luma, air[3]);
		FrameBlock.put(fire[0], fire[1], fire[2], fire[3]);
		FrameBlock.put(smoke[0] * (0.4f + 0.6f * thick), smoke[1], smoke[2], smoke[3]);
		FrameBlock.put(lava[0], lava[1], lava[2], lava[3]);
	}
}
