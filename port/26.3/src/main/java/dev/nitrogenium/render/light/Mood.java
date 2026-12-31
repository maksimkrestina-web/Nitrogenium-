package dev.nitrogenium.render.light;

import dev.nitrogenium.render.light.LightSettings.Look;

import java.util.EnumMap;

/**
 * What a style does beyond the sliders: the colour of its sky by day, at dusk and by night, of the sun, the moon and the
 * shade, and a colour everything leans to. {@link #at} mixes what belongs to the hour and the depth.
 */
final class Mood {
	private static final float[] PLAIN = {1, 1, 1, 1, 1, 1, 1, 0};

	/** Sky: above rgb, at the horizon rgb, brightness, how much of it. */
	private float[] day = PLAIN, dusk = PLAIN, night = PLAIN;
	/** At dusk, round the sun and on the other side of the sky: rgb, how much of it. */
	private float[] near = {1, 1, 1, 0}, back = {1, 1, 1, 0};
	/** Light of the sun by day and of a low one; the shade by day, at dusk and by night. */
	private float[] sun = {1, 1, 1}, low, moon = {1, 1, 1}, shade = {1, 1, 1}, dim, dark, mono = {1, 1, 1, 0};
	/** Clouds by day and at dusk. */
	private float[] clouds = {1, 1, 1, 1, 1, 1};
	/** Factors for haze, glow and lamps; more clouds; wet ground at night; lines of a screen; how much brighter the dark is made. */
	private float haze = 1, glow = 1, lamps = 1, cover, wet, scan, gain;
	/** By day, at dusk and by night: how much brighter the sky is painted than the light it gives. The game's blue is brighter than any sky over such land. */
	private float[] lift = {1, 1, 1};

	private static final EnumMap<Look, Mood> ALL = new EnumMap<>(Look.class);

	static {
		// the sky of the game: its blue above, its pale rim, the band over the sun when it sets, and a night that is dark
		style(Look.NEUTRAL).day(0.13f, 0.34f, 1.00f, 0.38f, 0.60f, 1.00f, 2.00f, 0.88f).dusk(0.16f, 0.20f, 0.42f, 0.32f, 0.30f, 0.42f, 0.90f, 0.85f).night(0.10f, 0.16f, 0.44f, 0.14f, 0.21f, 0.46f, 0.42f, 0.90f)
				.near(1.00f, 0.33f, 0.06f, 0.96f).back(0.50f, 0.46f, 0.66f, 0.15f).low(1.02f, 0.97f, 0.94f).dim(0.98f, 0.98f, 1.05f).clouds(1f, 1f, 1f, 1.00f, 0.95f, 0.97f).lift(2.0f, 0.85f, 0.42f);
		style(Look.WARM).day(0.28f, 0.48f, 0.86f, 1.00f, 0.87f, 0.66f, 1.08f, 0.50f).dusk(0.62f, 0.36f, 0.30f, 1.00f, 0.60f, 0.18f, 1.25f, 0.80f)
				.near(1.00f, 0.44f, 0.04f, 0.85f).back(0.95f, 0.55f, 0.36f, 0.55f).sun(1.05f, 1.00f, 0.92f).low(1.18f, 0.95f, 0.66f).shade(1.02f, 1.00f, 0.97f).dim(1.08f, 0.98f, 0.90f)
				.clouds(1.03f, 1.00f, 0.94f, 1.16f, 0.94f, 0.68f);
		style(Look.COLD).day(0.12f, 0.38f, 0.95f, 0.72f, 0.89f, 1.00f, 1.12f, 0.55f).dusk(0.16f, 0.34f, 0.76f, 0.84f, 0.74f, 0.94f, 1.05f, 0.80f)
				.near(1.00f, 0.66f, 0.62f, 0.60f).back(0.40f, 0.56f, 0.96f, 0.55f).sun(0.98f, 1.00f, 1.04f).low(1.03f, 0.92f, 0.96f).shade(0.96f, 1.00f, 1.06f).dim(0.92f, 0.98f, 1.12f)
				.clouds(0.96f, 1.00f, 1.06f, 1.00f, 0.90f, 1.02f);
		style(Look.CINEMATIC).day(0.08f, 0.42f, 0.66f, 0.80f, 0.91f, 0.84f, 1.02f, 0.55f).dusk(0.04f, 0.34f, 0.44f, 1.00f, 0.52f, 0.20f, 1.05f, 0.85f)
				.near(1.00f, 0.33f, 0.04f, 0.90f).back(0.12f, 0.48f, 0.55f, 0.65f).low(1.18f, 0.86f, 0.58f).shade(0.96f, 1.01f, 1.03f).dim(0.86f, 1.02f, 1.10f).clouds(1.02f, 1.00f, 0.97f, 1.14f, 0.90f, 0.74f);
		style(Look.VIVID).day(0.04f, 0.25f, 1.00f, 0.38f, 0.78f, 1.00f, 1.18f, 0.65f).dusk(0.34f, 0.12f, 0.74f, 1.00f, 0.38f, 0.40f, 1.25f, 0.85f)
				.near(1.00f, 0.55f, 0.04f, 0.85f).back(0.96f, 0.28f, 0.66f, 0.65f).low(1.18f, 0.88f, 0.68f).dim(1.00f, 0.90f, 1.14f).clouds(1.00f, 1.00f, 1.02f, 1.18f, 0.84f, 0.84f);
		style(Look.NOON).day(1.00f, 0.70f, 0.10f, 1.00f, 0.78f, 0.22f, 3.10f, 0.98f).dusk(0.92f, 0.20f, 0.46f, 1.00f, 0.62f, 0.18f, 1.45f, 0.92f)
				.night(0.26f, 0.14f, 0.55f, 0.55f, 0.26f, 0.60f, 1.30f, 0.60f).near(1.00f, 0.72f, 0.10f, 0.70f).back(0.62f, 0.20f, 0.66f, 0.65f).sun(1.05f, 1.00f, 0.88f).low(1.18f, 0.88f, 0.76f)
				.shade(1.02f, 0.86f, 1.16f).dim(1.06f, 0.80f, 1.20f).clouds(1.06f, 0.98f, 0.80f, 1.20f, 0.78f, 0.88f).rest(0.9f, 1.1f, 1.0f, 0.02f, 0f, 0f, 0f);
		style(Look.SUMMER).day(0.03f, 0.22f, 1.00f, 0.36f, 0.68f, 1.00f, 1.10f, 0.80f).dusk(0.24f, 0.19f, 0.88f, 1.00f, 0.48f, 0.42f, 1.20f, 0.85f)
				.night(0.05f, 0.12f, 0.55f, 0.12f, 0.32f, 0.75f, 1.60f, 0.65f).near(1.00f, 0.50f, 0.14f, 0.85f).back(0.88f, 0.40f, 0.86f, 0.65f).sun(1.06f, 1.02f, 0.94f).low(1.16f, 0.90f, 0.78f)
				.shade(0.90f, 0.99f, 1.12f).dim(0.98f, 0.90f, 1.18f).clouds(1.00f, 1.01f, 1.04f, 1.18f, 0.82f, 0.84f).rest(0.6f, 1.15f, 1.05f, 0.09f, 0f, 0f, 0f);
		style(Look.NEON).day(0.34f, 0.44f, 0.85f, 0.78f, 0.60f, 0.88f, 0.90f, 0.50f).dusk(0.20f, 0.07f, 0.78f, 1.00f, 0.18f, 0.64f, 1.25f, 0.92f)
				.night(0.05f, 0.06f, 0.55f, 0.95f, 0.12f, 0.78f, 1.50f, 0.95f).near(1.00f, 0.40f, 0.24f, 0.65f).back(0.22f, 0.24f, 1.00f, 0.75f).low(1.16f, 0.74f, 1.06f).moon(0.75f, 0.85f, 1.35f)
				.shade(0.95f, 0.95f, 1.12f).dim(0.92f, 0.78f, 1.34f).dark(0.95f, 0.75f, 1.40f).clouds(1.03f, 0.96f, 1.08f, 1.16f, 0.66f, 1.18f).rest(1.2f, 1.7f, 1.5f, 0.06f, 0.85f, 0f, 0f);
		style(Look.CODE).day(0.22f, 0.52f, 0.34f, 0.52f, 0.85f, 0.56f, 0.90f, 0.62f).dusk(0.12f, 0.42f, 0.24f, 0.72f, 0.88f, 0.30f, 1.00f, 0.80f)
				.night(0.05f, 0.45f, 0.18f, 0.10f, 0.70f, 0.28f, 1.50f, 0.80f).near(0.86f, 1.00f, 0.22f, 0.70f).back(0.06f, 0.48f, 0.34f, 0.65f).low(0.96f, 1.06f, 0.68f).moon(0.6f, 1.25f, 0.75f)
				.shade(0.88f, 1.08f, 0.94f).clouds(0.94f, 1.03f, 0.95f, 0.94f, 1.06f, 0.76f).mono(0.40f, 1.18f, 0.55f, 0.34f).rest(1.2f, 1.1f, 1.0f, 0.05f, 0f, 0f, 0f);
		// the air is full of rust: brown all day, and blue only where the sun goes down
		style(Look.DUNE).day(0.95f, 0.46f, 0.15f, 1.00f, 0.66f, 0.30f, 1.55f, 0.95f).dusk(0.56f, 0.30f, 0.17f, 0.88f, 0.54f, 0.34f, 1.05f, 0.92f)
				.night(0.10f, 0.14f, 0.34f, 0.34f, 0.27f, 0.34f, 1.20f, 0.60f).near(0.22f, 0.50f, 1.00f, 0.92f).back(0.72f, 0.32f, 0.18f, 0.65f).sun(1.08f, 0.98f, 0.82f).low(0.84f, 0.98f, 1.24f)
				.shade(1.06f, 0.98f, 0.92f).dim(1.14f, 0.95f, 0.82f).clouds(1.08f, 0.94f, 0.76f, 0.96f, 0.95f, 1.02f).rest(2.4f, 1.15f, 1.0f, -0.12f, 0f, 0f, 0f);
		style(Look.BLOOD).day(0.62f, 0.46f, 0.56f, 1.00f, 0.68f, 0.60f, 0.84f, 0.60f).dusk(0.50f, 0.07f, 0.11f, 1.00f, 0.17f, 0.07f, 1.10f, 0.95f)
				.night(0.75f, 0.02f, 0.02f, 1.00f, 0.05f, 0.03f, 0.75f, 1.00f).near(1.00f, 0.09f, 0.02f, 0.90f).back(0.32f, 0.04f, 0.10f, 0.80f).sun(1.05f, 0.97f, 0.94f).low(1.32f, 0.58f, 0.42f)
				.moon(1.90f, 0.20f, 0.10f).shade(1.04f, 0.97f, 0.98f).dim(1.22f, 0.82f, 0.84f).dark(1.60f, 0.50f, 0.42f).clouds(1.05f, 0.95f, 0.93f, 1.30f, 0.60f, 0.52f).rest(1.3f, 1.35f, 1.0f, -0.05f, 0f, 0f, 0f);
		style(Look.DEEP).day(0.10f, 0.56f, 0.82f, 0.60f, 0.96f, 0.88f, 1.15f, 0.60f).dusk(0.05f, 0.34f, 0.60f, 0.98f, 0.76f, 0.40f, 1.15f, 0.80f)
				.near(1.00f, 0.68f, 0.24f, 0.65f).back(0.14f, 0.60f, 0.66f, 0.60f).low(1.12f, 0.98f, 0.74f).dim(0.92f, 1.02f, 1.10f).clouds(0.97f, 1.02f, 1.02f, 1.10f, 0.96f, 0.80f).rest(1.0f, 1.2f, 1.1f, 0f, 0f, 0f, 0f);
		style(Look.STONE).day(0.08f, 0.32f, 0.95f, 0.50f, 0.84f, 0.98f, 1.10f, 0.60f).dusk(0.22f, 0.44f, 0.62f, 0.98f, 0.80f, 0.34f, 1.15f, 0.78f)
				.night(0.05f, 0.18f, 0.40f, 0.14f, 0.45f, 0.42f, 1.50f, 0.55f).near(1.00f, 0.78f, 0.18f, 0.65f).back(0.34f, 0.70f, 0.62f, 0.60f).sun(1.06f, 1.02f, 0.90f).low(1.12f, 1.00f, 0.72f)
				.shade(0.94f, 1.06f, 0.94f).clouds(1.01f, 1.01f, 0.97f, 1.10f, 1.00f, 0.74f).rest(0.75f, 1.05f, 1.0f, -0.02f, 0f, 0f, 0f);
		style(Look.OTHER).day(0.08f, 0.32f, 1.00f, 0.66f, 0.86f, 1.00f, 1.16f, 0.75f).dusk(0.26f, 0.34f, 0.78f, 1.00f, 0.74f, 0.34f, 1.20f, 0.80f)
				.night(0.06f, 0.14f, 0.52f, 0.14f, 0.34f, 0.58f, 1.10f, 0.65f).near(1.00f, 0.58f, 0.12f, 0.80f).back(0.58f, 0.52f, 0.86f, 0.50f).sun(1.06f, 1.01f, 0.90f).low(1.18f, 0.98f, 0.70f)
				.shade(0.96f, 1.00f, 1.05f).dim(1.02f, 0.96f, 1.06f).clouds(1.03f, 1.01f, 0.97f, 1.16f, 0.95f, 0.76f).rest(0.8f, 1.15f, 1.1f, 0.02f, 0f, 0f, 0f);
		style(Look.FILM).dusk(0.42f, 0.40f, 0.46f, 1.00f, 0.66f, 0.36f, 1.15f, 0.60f).near(1.00f, 0.34f, 0.08f, 0.70f).back(0.70f, 0.52f, 0.46f, 0.40f).low(1.14f, 0.92f, 0.72f)
				.clouds(1f, 1f, 1f, 1.10f, 0.94f, 0.80f).mono(1.32f, 0.97f, 0.48f, 0.58f).rest(1.2f, 1.2f, 1.0f, 0f, 0f, 0f, 0f);
		style(Look.CUPRUM).day(0.10f, 0.46f, 0.44f, 1.00f, 0.66f, 0.42f, 1.05f, 0.82f).dusk(0.08f, 0.42f, 0.40f, 1.00f, 0.42f, 0.17f, 1.20f, 0.94f)
				.night(0.02f, 0.26f, 0.24f, 0.62f, 0.30f, 0.16f, 1.60f, 0.88f).near(1.00f, 0.44f, 0.10f, 0.85f).back(0.08f, 0.62f, 0.50f, 0.75f).sun(1.12f, 0.96f, 0.80f).low(1.26f, 0.84f, 0.56f)
				.moon(0.70f, 1.15f, 1.02f).shade(0.90f, 1.05f, 1.02f).clouds(1.06f, 0.98f, 0.90f, 1.22f, 0.84f, 0.62f).rest(1.3f, 1.3f, 1.15f, 0.02f, 0f, 0f, 0f);
		style(Look.NIGHTCAM).mono(0.30f, 1.20f, 0.42f, 1.00f).rest(1.0f, 1.3f, 0.8f, 0f, 0f, 0.30f, 1.70f);
	}

	/** Styles that are a joke or a film from one end to the other: they go nearly all the way when the others go half of it. */
	private static float far(Look l) {
		return switch (l) {
			case NOON, NOIR, NIGHTCAM, CUPRUM -> 1.6f;
			case BLOOD, DUNE -> 1.4f;
			case NEON, CODE -> 1.2f;
			default -> 1f;
		};
	}

	/** How much of a style is seen, for {@link Nature} as well. */
	static float share(Look l, double strength) {
		return Math.min(1f, (float) strength * far(l));
	}

	private static Mood mixed;
	private static Look mixedLook;
	private static float mixedShare = -1;

	/** A style, so far away from the game's own look. */
	private static Mood of(Look look, float k) {
		Mood b = ALL.getOrDefault(look, NONE), a = ALL.get(Look.NEUTRAL);
		if (k >= 1f || b == a) return b;
		if (look == mixedLook && k == mixedShare) return mixed;
		Mood m = new Mood();
		m.day = mix(a.day, b.day, k);
		m.dusk = mix(a.dusk, b.dusk, k);
		m.night = mix(a.night, b.night, k);
		m.near = mix(a.near, b.near, k);
		m.back = mix(a.back, b.back, k);
		m.sun = mix(a.sun, b.sun, k);
		m.low = mix(a.low != null ? a.low : a.sun, b.low != null ? b.low : b.sun, k);
		m.moon = mix(a.moon, b.moon, k);
		m.shade = mix(a.shade, b.shade, k);
		m.dim = mix(a.dim != null ? a.dim : a.shade, b.dim != null ? b.dim : b.shade, k);
		m.dark = mix(a.dark != null ? a.dark : a.shade, b.dark != null ? b.dark : b.shade, k);
		m.clouds = mix(a.clouds, b.clouds, k);
		m.mono = b.mono.clone();
		m.mono[3] *= k * k; // one colour over everything is what takes the game out of a picture first
		m.lift = mix(a.lift, b.lift, k);
		m.haze = a.haze + (b.haze - a.haze) * k;
		m.glow = a.glow + (b.glow - a.glow) * k;
		m.lamps = a.lamps + (b.lamps - a.lamps) * k;
		m.cover = b.cover * k;
		m.wet = b.wet * k;
		m.scan = b.scan * k;
		m.gain = b.gain * k;
		mixed = m;
		mixedLook = look;
		mixedShare = k;
		return m;
	}

	/** Of two colours with how much of them there is at the end, one that has next to nothing does not lend its white. */
	static float[] mix(float[] a, float[] b, float k) {
		float[] c = new float[a.length];
		for (int i = 0; i < c.length; i++) c[i] = a[i] + (b[i] - a[i]) * k;
		if (a.length == 8 || a.length == 4) {
			int last = a.length - 1;
			float wa = a[last] * (1 - k), wb = b[last] * k;
			if (wa + wb > 1e-4f) for (int i = 0; i < last; i++) c[i] = (a[i] * wa + b[i] * wb) / (wa + wb);
		}
		return c;
	}

	private static Mood style(Look l) {
		Mood m = new Mood();
		ALL.put(l, m);
		return m;
	}

	private Mood day(float... v) {
		day = v;
		return this;
	}

	private Mood dusk(float... v) {
		dusk = v;
		return this;
	}

	private Mood night(float... v) {
		night = v;
		return this;
	}

	private Mood near(float... v) {
		near = v;
		return this;
	}

	private Mood back(float... v) {
		back = v;
		return this;
	}

	/** By day; at dusk as well if nothing else is said. */
	private Mood sun(float... v) {
		sun = v;
		return this;
	}

	private Mood low(float... v) {
		low = v;
		return this;
	}

	private Mood moon(float... v) {
		moon = v;
		return this;
	}

	/** By day; at dusk and by night as well if nothing else is said. */
	private Mood shade(float... v) {
		shade = v;
		return this;
	}

	private Mood dim(float... v) {
		dim = v;
		return this;
	}

	private Mood dark(float... v) {
		dark = v;
		return this;
	}

	private Mood clouds(float... v) {
		clouds = v;
		return this;
	}

	private Mood lift(float... v) {
		lift = v;
		return this;
	}

	private Mood mono(float... v) {
		mono = v;
		return this;
	}

	private void rest(float haze, float glow, float lamps, float cover, float wet, float scan, float gain) {
		this.haze = haze;
		this.glow = glow;
		this.lamps = lamps;
		this.cover = cover;
		this.wet = wet;
		this.scan = scan;
		this.gain = gain;
	}

	// ---------------------------------------------------------------- the mood of a frame

	/** What the shaders get. */
	static final class Now {
		final float[] top = new float[4], low = new float[4], near = {1, 1, 1, 0}, back = {1, 1, 1, 0}, sun = {1, 1, 1}, moon = {1, 1, 1}, shade = {1, 1, 1}, mono = {1, 1, 1, 0}, water = {1, 1, 1, 0}, clouds = {1, 1, 1, 0};
		float haze = 1, glow = 1, lamps = 1, cover, wet, scan, exposure = 1, colour = 1;
	}

	private static final Now NOW = new Now();
	private static final Mood NONE = new Mood();
	/** Colours of the deep, from the light above to the bottom: height, rgb, how much of it. */
	private static final float[][] DEPTHS = {{70, 1.05f, 1.02f, 0.80f, 0.10f}, {40, 0.60f, 1.14f, 0.90f, 0.34f}, {10, 0.26f, 1.02f, 1.75f, 0.56f}, {-25, 0.34f, 0.72f, 2.60f, 0.64f}, {-60, 0.95f, 0.50f, 2.90f, 0.70f}};

	/**
	 * @param up height of the sun, -1 to 1; @param y of the camera; @param eyeSky light of the sky at the eye, 0 to 1; @param dimension as in {@link SkyState}
	 */
	static Now at(Look look, double strength, LightSettings.Colors own, float up, float rain, float y, float eyeSky, int dimension) {
		if (look == Look.CUSTOM) look = Look.NEUTRAL;
		float share = look == null ? 0f : share(look, strength);
		Mood m = look == null ? NONE : of(look, share);
		Now n = NOW;
		float dark = 1f - SkyState.smooth(-0.16f, 0.05f, up), low = 1f - SkyState.smooth(0.06f, 0.40f, Math.abs(up));
		boolean mine = own != null && own.on;
		float[] day = m.day, dusk = m.dusk, night = m.night;
		if (mine) {
			day = sky(day, own.all[0], own.all[1], (float) own.strength);
			dusk = sky(dusk, own.all[2], own.all[3], (float) own.strength);
			night = sky(night, own.all[4], own.all[5], (float) own.strength);
		}
		// a style without colours of its own must not lend its white to one that has them
		float[] a = new float[8];
		float w0 = (1f - low) * (1f - dark), w1 = low * (1f - dark), w2 = dark, all = w0 * day[7] + w1 * dusk[7] + w2 * night[7];
		for (int i = 0; i < 7; i++) a[i] = all < 1e-4f ? 1f : (w0 * day[7] * day[i] + w1 * dusk[7] * dusk[i] + w2 * night[7] * night[i]) / all;
		a[7] = all;
		float much = a[7] * (1f - 0.45f * rain);
		paint(n.top, a[0], a[1], a[2], a[6], much);
		paint(n.low, a[3], a[4], a[5], a[6], much);
		// colours the player has chosen for the dusk are not painted over
		float free = mine && (own.all[2] >= 0 || own.all[3] >= 0) ? 1f - (float) own.strength : 1f;
		paint(n.near, m.near[0], m.near[1], m.near[2], 0.86f, m.near[3] * w1 * free * (1f - 0.75f * rain));
		paint(n.back, m.back[0], m.back[1], m.back[2], 1.05f, m.back[3] * w1 * free * (1f - 0.75f * rain));
		float[] lowSun = m.low != null ? m.low : m.sun, dim = m.dim != null ? m.dim : m.shade, black = m.dark != null ? m.dark : m.shade;
		float lift = 1f + (w0 * m.lift[0] + w1 * m.lift[1] + w2 * m.lift[2] - 1f) * much;
		for (int i = 0; i < 3; i++) {
			n.sun[i] = m.sun[i] + (lowSun[i] - m.sun[i]) * low;
			n.moon[i] = m.moon[i];
			n.shade[i] = (w0 * m.shade[i] + w1 * dim[i] + w2 * black[i]) / lift;
			n.clouds[i] = w0 * m.clouds[i] + w1 * m.clouds[i + 3] + w2;
		}
		n.clouds[3] = 0f;
		tint(n.water, -1);
		if (mine) {
			if (own.all[LightSettings.Colors.SUN] >= 0) tint(n.sun, own.all[LightSettings.Colors.SUN]);
			if (own.all[LightSettings.Colors.MOON] >= 0) tint(n.moon, own.all[LightSettings.Colors.MOON]);
			if (own.all[LightSettings.Colors.SHADE] >= 0) tint(n.shade, own.all[LightSettings.Colors.SHADE]);
			tint(n.water, own.all[LightSettings.Colors.WATER]);
			if (own.all[LightSettings.Colors.CLOUDS] >= 0) tint(n.clouds, own.all[LightSettings.Colors.CLOUDS]);
		}
		System.arraycopy(m.mono, 0, n.mono, 0, 4);
		if (look == Look.DEEP) {
			deep(n.mono, dimension == 0 ? y : dimension == 2 ? 10f : dimension == 1 ? 34f : -40f);
			n.mono[3] *= share;
		}
		n.haze = m.haze;
		n.glow = m.glow;
		n.lamps = m.lamps;
		n.cover = m.cover;
		n.wet = m.wet * dark * (dimension == 0 ? 1f : 0f);
		n.scan = m.scan;
		float hidden = dimension == 0 ? Math.max(dark, 1f - eyeSky) : 0.7f;
		// dark land in front of a low sun must not make its sky pale
		float dusky = dimension == 0 ? w1 * eyeSky * (1f - rain) : 0f;
		n.exposure = (1f + m.gain * hidden) * (1f - 0.30f * dusky);
		n.colour = 1f + 0.20f * dusky;
		return n;
	}

	/** The player's colours for one part of the day over those of the style. One that is missing follows the other. */
	private static float[] sky(float[] style, int top, int low, float strength) {
		if (top < 0 && low < 0) return style;
		float[] a = new float[8], h = linear(top >= 0 ? top : low), l = linear(low >= 0 ? low : top);
		boolean has = style[7] > 0.05f;
		for (int i = 0; i < 3; i++) {
			a[i] = top < 0 && has ? style[i] : h[i];
			// nearer to white at the horizon, as air is
			a[i + 3] = low >= 0 ? l[i] : has ? style[i + 3] : l[i] + (Math.max(l[0], Math.max(l[1], l[2])) - l[i]) * 0.45f;
		}
		int c = top >= 0 ? top : low;
		float value = Math.max(c >> 16 & 255, Math.max(c >> 8 & 255, c & 255)) / 255f;
		a[6] = 0.35f + 0.95f * value;
		a[7] = strength;
		return a;
	}

	private static float[] linear(int rgb) {
		float[] a = new float[3];
		for (int i = 0; i < 3; i++) a[i] = (float) Math.pow((rgb >> 16 - i * 8 & 255) / 255.0, 2.2);
		return a;
	}

	/** A factor for light that makes it that colour and leaves it about as bright. */
	private static void tint(float[] to, int rgb) {
		if (to.length > 3) to[3] = rgb < 0 ? 0f : 1f;
		if (rgb < 0) {
			to[0] = to[1] = to[2] = 1f;
			return;
		}
		float[] c = linear(rgb);
		float k = 1f / Math.max(0.03f, 0.2126f * c[0] + 0.7152f * c[1] + 0.0722f * c[2]);
		for (int i = 0; i < 3; i++) to[i] = Math.min(3.2f, 0.12f + 0.88f * c[i] * k);
	}

	/** A colour that changes no brightness by itself. */
	private static void paint(float[] to, float r, float g, float b, float bright, float much) {
		float k = bright / Math.max(0.02f, 0.2126f * r + 0.7152f * g + 0.0722f * b);
		to[0] = r * k;
		to[1] = g * k;
		to[2] = b * k;
		to[3] = much;
	}

	private static void deep(float[] to, float y) {
		int i = 0;
		while (i < DEPTHS.length - 2 && y < DEPTHS[i + 1][0]) i++;
		float[] a = DEPTHS[i], b = DEPTHS[i + 1];
		float t = Math.max(0f, Math.min(1f, (a[0] - y) / (a[0] - b[0])));
		for (int k = 0; k < 4; k++) to[k] = a[k + 1] + (b[k + 1] - a[k + 1]) * t;
	}
}
