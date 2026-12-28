package dev.nitrogenium.util.preset;

import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.gui.cryo.CryoButton;
import dev.nitrogenium.gui.cryo.CryoTheme;
import dev.nitrogenium.render.light.LightSettings;
import dev.nitrogenium.render.light.LightSettings.Colors;
import dev.nitrogenium.render.light.Lighting;
import dev.nitrogenium.util.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.Random;

/**
 * The player's own colours for the shaders. The world stays in sight between the two sides, and the sky shows the hour the chosen
 * colour belongs to, whatever time it is.
 */
public final class PaletteScreen extends Screen {
	private static final String[] NAMES = {"day_top", "day_low", "dusk_top", "dusk_low", "night_top", "night_low", "sun", "moon", "shade", "water", "clouds"};
	/** Which hour shows it best; -1: the one it is. */
	private static final int[] HOUR = {5000, 5000, 12600, 12600, 18500, 18500, 3000, 18500, 3000, -1, -1};
	private static final Random LUCK = new Random();
	private static int chosen;

	private final Screen parent;
	private int held = -1;

	public PaletteScreen(Screen parent) {
		super(Component.translatable("nitrogenium.palette.title"));
		this.parent = parent;
	}

	private static LightSettings shaders() {
		return NitrogeniumConfig.get().shaders;
	}

	private static Component word(String key) {
		return Component.translatable("nitrogenium.palette." + key);
	}

	// ---------------------------------------------------------------- places

	private int row() {
		return Math.max(13, Math.min(18, (height - 12) / NAMES.length));
	}

	private int wide() {
		return Math.max(96, Math.min(130, width / 4));
	}

	private int right() {
		return width - wide() - 6;
	}

	private static final int BAR = 22;

	private int bar(int i) {
		return 20 + i * BAR;
	}

	@Override
	protected void init() {
		Lighting.hour = HOUR[chosen];
		int x = right(), w = wide(), y = bar(4) + 6;
		int h = Math.max(16, Math.min(20, (height - y - 6) / 4 - 3));
		String[] keys = {"as_style", "surprise", "presets", "done"};
		for (int i = 0; i < 4; i++) {
			int what = i;
			CryoButton b = addRenderableWidget(new CryoButton(x, y + i * (h + 3), w, h, what == 3 ? Component.translatable("gui.done") : word(keys[i]), k -> press(what)));
			if (what == 3) b.primary();
		}
	}

	private void press(int what) {
		LightSettings s = shaders();
		switch (what) {
			case 0 -> {
				s.own.all[chosen] = -1;
				if (s.own.empty()) s.own.on = false;
			}
			case 1 -> Preset.surprise(s, LUCK);
			case 2 -> minecraft.gui.setScreen(parent instanceof PresetScreen p ? p : new PresetScreen(this));
			default -> onClose();
		}
	}

	// ---------------------------------------------------------------- drawing

	@Override
	public void extractBackground(GuiGraphicsExtractor c) {
		int mouseX = c.mouseX(), mouseY = c.mouseY();
		float delta = c.partialTicks();
		Colors own = shaders().own;
		int row = row(), w = wide();
		CryoTheme.glass(c, 4, 4, w + 4, row * NAMES.length + 4, CryoTheme.PANEL, CryoTheme.BORDER);
		for (int i = 0; i < NAMES.length; i++) {
			int y = 6 + i * row;
			boolean over = mouseX >= 6 && mouseX < 6 + w && mouseY >= y && mouseY < y + row;
			if (i == chosen || over) CryoTheme.rounded(c, 6, y, w, row, i == chosen ? CryoTheme.PANEL_HOVER : CryoTheme.PANEL_RAISED);
			int s = row - 5, color = own.on ? own.all[i] : -1;
			if (color >= 0) c.fill(9, y + 2, 9 + s, y + 2 + s, 0xFF000000 | color);
			else c.fill(9 + s / 2 - 2, y + 2 + s / 2, 9 + s / 2 + 3, y + 3 + s / 2, CryoTheme.TEXT_MUTED); // the style decides
			CryoTheme.outline(c, 8, y + 1, s + 2, s + 2, i == chosen ? CryoTheme.BORDER_HI : CryoTheme.BORDER);
			Ui.text(c, font, CryoTheme.fit(font, word(NAMES[i]).getString(), w - s - 10), 13 + s, y + (row - 8) / 2, i == chosen ? CryoTheme.TEXT : CryoTheme.TEXT_DIM, false);
		}
		int x = right();
		CryoTheme.glass(c, x - 2, 4, w + 4, bar(4) - 2, CryoTheme.PANEL, CryoTheme.BORDER);
		Presets.dark(c, font, width / 2, Math.max(90, Math.min(300, width - 2 * w - 28)));
		float[] now = hsb();
		for (int i = 0; i < 4; i++) {
			int y = bar(i), n = Math.min(w - 6, 64);
			Ui.text(c, font, CryoTheme.fit(font, word(i == 0 ? "hue" : i == 1 ? "saturation" : i == 2 ? "brightness" : "strength").getString(), w - 6), x + 3, y - 10, CryoTheme.TEXT_DIM, false);
			for (int k = 0; k < n; k++) {
				float t = (k + 0.5f) / n;
				int color = i == 0 ? Preset.hsb(t, 0.85f, 1f) : i == 1 ? Preset.hsb(now[0], t, Math.max(0.4f, now[2])) : i == 2 ? Preset.hsb(now[0], now[1], t) : Preset.hsb(now[0], now[1] * t, 0.25f + 0.65f * t);
				c.fill(x + 3 + k * (w - 6) / n, y, x + 3 + (k + 1) * (w - 6) / n, y + 8, 0xFF000000 | color);
			}
			float at = i < 3 ? now[i] : (float) own.strength;
			int mark = x + 3 + Math.round(at * (w - 7));
			c.fill(mark - 1, y - 1, mark + 2, y + 9, 0xFF000000);
			c.fill(mark, y, mark + 1, y + 8, 0xFFFFFFFF);
		}
	}

	private float[] last = {0.58f, 0.6f, 0.9f};

	/** The chosen colour; for one that is not set, where the sliders were last. */
	private float[] hsb() {
		Colors own = shaders().own;
		int color = own.on ? own.all[chosen] : -1;
		if (color >= 0 && Preset.hsb(last[0], last[1], last[2]) != color) last = Preset.hsb(color);
		return last;
	}

	// ---------------------------------------------------------------- hands

	private void slide(double x) {
		float t = (float) Math.max(0, Math.min(1, (x - right() - 3) / (wide() - 6)));
		LightSettings s = shaders();
		if (!s.own.on) {
			// what an earlier palette has left does not come back by itself
			s.own.on = true;
			s.own.all = Colors.none();
		}
		s.look = LightSettings.Look.CUSTOM;
		if (held == 3) {
			s.own.strength = t;
			return;
		}
		float[] c = hsb();
		c[held] = held == 0 ? Math.min(0.999f, t) : t;
		last = c;
		s.own.all[chosen] = Preset.hsb(c[0], c[1], c[2]);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		double x = click.x(), y = click.y();
		if (x < 8 + wide() && y >= 6 && y < 6 + row() * NAMES.length) {
			chosen = (int) (y - 6) / row();
			Lighting.hour = HOUR[chosen];
			return true;
		}
		if (x >= right() - 2) for (int i = 0; i < 4; i++) if (y >= bar(i) - 10 && y < bar(i) + 12) {
			held = i;
			slide(x);
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent click, double dx, double dy) {
		if (held < 0) return super.mouseDragged(click, dx, dy);
		slide(click.x());
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent click) {
		held = -1;
		return super.mouseReleased(click);
	}

	@Override
	public void removed() {
		Lighting.hour = -1;
		NitrogeniumConfig.save();
		super.removed();
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
