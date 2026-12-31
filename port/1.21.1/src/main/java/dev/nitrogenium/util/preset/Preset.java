package dev.nitrogenium.util.preset;

import dev.nitrogenium.render.light.LightSettings;
import dev.nitrogenium.render.light.LightSettings.Colors;
import dev.nitrogenium.render.light.LightSettings.Look;

import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.function.ToDoubleFunction;

/**
 * How the shaders look as a short text to pass on: colours, light, sky, water. Only what differs from the usual is in it, as plain
 * numbers, and each is brought into its limits when it is read, so a code can never do any harm. What costs frames (shadows,
 * resolution, effects) is not in it: a style made on a fast computer is as fast as before on a slow one.
 */
public final class Preset {
	public static final String START = "NITRO1-";
	private static final int LONGEST = 400;

	private record Value(int id, double min, double max, ToDoubleFunction<LightSettings> get, BiConsumer<LightSettings, Double> set) {
	}

	/** The numbers of the fields are part of every code out there: never change or reuse one. */
	private static final Value[] VALUES = {
			new Value(1, 0.4, 1.8, s -> s.sunLight, (s, v) -> s.sunLight = v),
			new Value(2, 0.4, 1.8, s -> s.skyLight, (s, v) -> s.skyLight = v),
			new Value(3, 0.3, 2, s -> s.lampLight, (s, v) -> s.lampLight = v),
			new Value(4, 0, 1, s -> s.cloudCover, (s, v) -> s.cloudCover = v),
			new Value(5, 160, 400, s -> s.cloudHeight, (s, v) -> s.cloudHeight = v),
			new Value(6, 0, 3, s -> s.haze, (s, v) -> s.haze = v),
			new Value(7, 0, 2, s -> s.waves, (s, v) -> s.waves = v),
			new Value(8, 0, 1, s -> s.clarity, (s, v) -> s.clarity = v),
			new Value(9, 0, 2, s -> s.windLeaves, (s, v) -> s.windLeaves = v),
			new Value(10, 0, 2, s -> s.windPlants, (s, v) -> s.windPlants = v),
			new Value(11, 0, 2, s -> s.glow, (s, v) -> s.glow = v),
			new Value(12, -2, 2, s -> s.exposure, (s, v) -> s.exposure = v),
			new Value(13, 0, 1, s -> s.adaptation, (s, v) -> s.adaptation = v),
			new Value(14, 0.7, 1.4, s -> s.contrast, (s, v) -> s.contrast = v),
			new Value(15, 0, 1.6, s -> s.saturation, (s, v) -> s.saturation = v),
			new Value(16, -1, 1, s -> s.warmth, (s, v) -> s.warmth = v),
			new Value(17, 0, 360, s -> s.shadowHue, (s, v) -> s.shadowHue = v),
			new Value(18, 0, 1, s -> s.shadowTone, (s, v) -> s.shadowTone = v),
			new Value(19, 0, 360, s -> s.highlightHue, (s, v) -> s.highlightHue = v),
			new Value(20, 0, 1, s -> s.highlightTone, (s, v) -> s.highlightTone = v),
			new Value(21, 0, 1, s -> s.vignette, (s, v) -> s.vignette = v),
			new Value(22, 0, 1, s -> s.grain, (s, v) -> s.grain = v),
			new Value(23, 0, 1, s -> s.own.strength, (s, v) -> s.own.strength = v),
			new Value(24, 0, 1, s -> s.styleStrength, (s, v) -> s.styleStrength = v)};
	private static final int STYLE = 60, COLOR = 40;
	/** The same holds for the order of the styles. */
	private static final Look[] STYLES = {Look.NEUTRAL, Look.WARM, Look.COLD, Look.CINEMATIC, Look.VIVID, Look.NOIR, Look.NOON, Look.SUMMER, Look.NEON,
			Look.CODE, Look.DUNE, Look.BLOOD, Look.DEEP, Look.STONE, Look.OTHER, Look.FILM, Look.NIGHTCAM, Look.CUPRUM};

	private Preset() {
	}

	private static int step(Value f, double v) {
		return (int) Math.round((Math.max(f.min, Math.min(f.max, v)) - f.min) / (f.max - f.min) * 250);
	}

	public static String write(LightSettings s) {
		ByteArrayOutputStream o = new ByteArrayOutputStream();
		LightSettings usual = new LightSettings();
		int style = java.util.Arrays.asList(STYLES).indexOf(s.mood);
		if (style > 0) {
			o.write(STYLE);
			o.write(style);
		}
		for (Value f : VALUES) {
			int v = step(f, f.get.applyAsDouble(s));
			if (v == step(f, f.get.applyAsDouble(usual))) continue;
			o.write(f.id);
			o.write(v);
		}
		if (s.own.on) {
			for (int i = 0; i < Colors.COUNT; i++) {
				int c = s.own.all[i];
				if (c < 0) continue;
				o.write(COLOR + i);
				o.write(c >> 16);
				o.write(c >> 8);
				o.write(c);
			}
		}
		byte[] b = o.toByteArray(), all = new byte[b.length + 2];
		int sum = sum(b, b.length);
		all[0] = (byte) (sum >> 8);
		all[1] = (byte) sum;
		System.arraycopy(b, 0, all, 2, b.length);
		return START + Base64.getUrlEncoder().withoutPadding().encodeToString(all);
	}

	private static int sum(byte[] b, int n) {
		int c = 0xFFFF;
		for (int i = 0; i < n; i++) {
			c ^= (b[i] & 255) << 8;
			for (int k = 0; k < 8; k++) c = (c & 0x8000) != 0 ? c << 1 ^ 0x1021 : c << 1;
		}
		return c & 0xFFFF;
	}

	/** The code inside of any text (a message it was copied with), or null if there is none. */
	public static String find(String text) {
		if (text == null) return null;
		int i = text.indexOf(START);
		if (i < 0) return null;
		int j = i + START.length();
		while (j < text.length() && j - i < LONGEST && (Character.isLetterOrDigit(text.charAt(j)) && text.charAt(j) < 128 || text.charAt(j) == '-' || text.charAt(j) == '_')) j++;
		return text.substring(i, j);
	}

	/** Puts a code into {@code s}; what costs frames stays as it is. False: this is no code, and nothing has changed. */
	public static boolean read(String code, LightSettings s) {
		code = find(code);
		if (code == null) return false;
		byte[] all;
		try {
			all = Base64.getUrlDecoder().decode(code.substring(START.length()));
		} catch (IllegalArgumentException e) {
			return false;
		}
		if (all.length < 2) return false;
		byte[] b = java.util.Arrays.copyOfRange(all, 2, all.length);
		if (sum(b, b.length) != ((all[0] & 255) << 8 | all[1] & 255)) return false;
		// first look whether all of it can be understood
		for (int i = 0; i < b.length; ) {
			int id = b[i];
			i += id >= COLOR && id < COLOR + Colors.COUNT ? 4 : 2;
			if (i > b.length) return false;
		}
		LightSettings usual = new LightSettings();
		for (Value f : VALUES) f.set.accept(s, f.get.applyAsDouble(usual));
		Look style = Look.NEUTRAL;
		s.own.all = Colors.none();
		for (int i = 0; i < b.length; ) {
			int id = b[i++];
			if (id >= COLOR && id < COLOR + Colors.COUNT) {
				s.own.all[id - COLOR] = (b[i] & 255) << 16 | (b[i + 1] & 255) << 8 | b[i + 2] & 255;
				i += 3;
				continue;
			}
			int v = b[i++] & 255;
			if (id == STYLE) style = v < STYLES.length ? STYLES[v] : Look.NEUTRAL;
			for (Value f : VALUES) if (f.id == id) f.set.accept(s, Math.round((f.min + Math.min(250, v) / 250.0 * (f.max - f.min)) * 1000) / 1000.0);
		}
		s.mood = style;
		s.look = Look.CUSTOM;
		s.own.on = !s.own.empty();
		s.enabled = true;
		s.version = LightSettings.VERSION;
		s.sanitize();
		return true;
	}

	/** The style a code is built on. */
	public static Look style(String code) {
		LightSettings s = new LightSettings();
		return read(code, s) ? s.mood : null;
	}

	/** Colours that go together: a few neighbours on the wheel and one from the other side. */
	public static void surprise(LightSettings s, Random luck) {
		float h = luck.nextFloat(), step = 0.06f + luck.nextFloat() * 0.07f;
		boolean other = luck.nextInt(3) > 0;
		float low = other ? h + 0.42f + luck.nextFloat() * 0.16f : h + step;
		int[] c = Colors.none();
		c[0] = hsb(h, 0.45f + 0.4f * luck.nextFloat(), 0.75f + 0.25f * luck.nextFloat());
		c[1] = hsb(low, 0.25f + 0.3f * luck.nextFloat(), 1f);
		c[2] = hsb(h + step, 0.5f + 0.3f * luck.nextFloat(), 0.6f + 0.3f * luck.nextFloat());
		c[3] = hsb(low + step * 0.5f, 0.6f + 0.35f * luck.nextFloat(), 1f);
		c[4] = hsb(h - step, 0.6f + 0.3f * luck.nextFloat(), 0.35f + 0.35f * luck.nextFloat());
		c[5] = hsb(low, 0.45f + 0.4f * luck.nextFloat(), 0.6f + 0.35f * luck.nextFloat());
		c[Colors.SUN] = hsb(low, 0.10f + 0.16f * luck.nextFloat(), 1f);
		c[Colors.MOON] = hsb(h, 0.2f + 0.25f * luck.nextFloat(), 1f);
		c[Colors.SHADE] = hsb(h, 0.10f + 0.15f * luck.nextFloat(), 1f);
		if (luck.nextBoolean()) c[Colors.WATER] = hsb(h + (luck.nextFloat() - 0.5f) * 0.15f, 0.5f + 0.35f * luck.nextFloat(), 0.8f);
		if (luck.nextInt(3) == 0) c[Colors.CLOUDS] = hsb(low, 0.12f + 0.2f * luck.nextFloat(), 1f);
		s.own.all = c;
		s.own.strength = 0.6 + 0.35 * luck.nextFloat();
		s.own.on = true;
		s.look = Look.CUSTOM;
	}

	/** Hue (any number, whole ones are the same), saturation and brightness 0..1 as 0xRRGGBB. */
	public static int hsb(float h, float s, float b) {
		h = (h - (float) Math.floor(h)) * 6f;
		int c = 0;
		for (int i = 0; i < 3; i++) {
			float t = (h + (i == 0 ? 0f : i == 1 ? 4f : 2f)) % 6f, k = Math.max(0f, Math.min(1f, Math.abs(t - 3f) - 1f));
			c = c << 8 | Math.round(255f * b * (1f + (k - 1f) * s));
		}
		return c;
	}

	/** The other way round. */
	public static float[] hsb(int rgb) {
		float r = (rgb >> 16 & 255) / 255f, g = (rgb >> 8 & 255) / 255f, b = (rgb & 255) / 255f, hi = Math.max(r, Math.max(g, b)), lo = Math.min(r, Math.min(g, b)), d = hi - lo;
		float h = d == 0f ? 0f : hi == r ? (g - b) / d : hi == g ? 2f + (b - r) / d : 4f + (r - g) / d;
		return new float[]{(h / 6f + 1f) % 1f, hi == 0f ? 0f : d / hi, hi};
	}
}
