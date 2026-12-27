package dev.nitrogenium.util.preset;

import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.core.detect.EnvironmentDetector;
import dev.nitrogenium.gui.cryo.CryoButton;
import dev.nitrogenium.gui.cryo.CryoScreen;
import dev.nitrogenium.gui.cryo.CryoTheme;
import dev.nitrogenium.util.Ui;
import dev.nitrogenium.util.shots.Thumbs;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.util.List;

/** Presets of the shaders: the player's own as a code to pass on, one from somebody else, and those kept as files. */
public final class PresetScreen extends CryoScreen {
	private List<Presets.Saved> all;
	private EditBox name;
	private String typed = "";
	private double scroll, wanted, moved;
	private boolean pressed;
	private String said;
	private long saidAt;
	private final long[] clock = new long[1];

	public PresetScreen(Screen parent) {
		super(Component.translatable("nitrogenium.preset.title"), parent);
	}

	private static Component word(String key) {
		return Component.translatable("nitrogenium.preset." + key);
	}

	private void say(String key) {
		said = word(key).getString();
		saidAt = System.currentTimeMillis();
	}

	@Override
	protected void init() {
		Presets.list(minecraft, l -> all = l);
		boolean world = minecraft.level != null, phone = EnvironmentDetector.get().android();
		int w = (width - 16 - 8) / 3, y = HEADER + 6;
		addRenderableWidget(new CryoButton(8, y, w, 20, word("copy_mine"), b -> {
			minecraft.keyboardHandler.setClipboard(Preset.write(NitrogeniumConfig.get().shaders));
			say("copied_long");
		}).primary());
		addRenderableWidget(new CryoButton(12 + w, y, w, 20, word("paste"), b -> {
			String code = Preset.find(minecraft.keyboardHandler.getClipboard());
			if (code == null || Preset.style(code) == null) say("no_code");
			else minecraft.gui.setScreen(new TryScreen(this, code, null));
		}));
		addRenderableWidget(new CryoButton(16 + 2 * w, y, w, 20, word("colors"), b -> minecraft.gui.setScreen(new PaletteScreen(this)))).active = world;
		y = height - 26;
		int side = Math.min(110, width / 4);
		name = field(8, y, Math.min(170, width - 24 - 2 * side), 20, word("name"));
		name.setMaxLength(32);
		name.setValue(typed);
		name.setResponder(s -> typed = s);
		addRenderableWidget(name);
		int x = 8 + Math.min(170, width - 24 - 2 * side) + 4;
		addRenderableWidget(new CryoButton(x, y, side, 20, word("save"), b -> {
			String n = typed.isBlank() ? word("mine").getString() : typed;
			typed = "";
			Presets.save(minecraft, n, this);
		})).active = world;
		addRenderableWidget(new CryoButton(width - 8 - side, y, side, 20, Component.translatable(phone ? "nitrogenium.shots.refresh" : "nitrogenium.shots.open_folder"), b -> {
			if (phone) Presets.list(minecraft, l -> all = l);
			else {
				var folder = Presets.folder(minecraft);
				folder.toFile().mkdirs();
				com.mojang.blaze3d.Blaze3D.openPath(folder);
			}
		}));
	}

	private int columns() {
		return Math.max(2, (width - 16) / 130);
	}

	private int cell() {
		return (width - 16 + 6) / columns() - 6;
	}

	private int row() {
		return cell() * 9 / 16 + 6;
	}

	private int top() {
		return HEADER + 32;
	}

	private int bottom() {
		return height - 32;
	}

	private int most() {
		int n = all == null ? 0 : all.size();
		return Math.max(0, (n + columns() - 1) / columns() * row() - (bottom() - top()));
	}

	private int at(double x, double y) {
		if (all == null || y < top() || y >= bottom()) return -1;
		int i = (int) Math.floor((x - 8) / (cell() + 6)), j = (int) Math.floor((y - top() + scroll) / row()), n = j * columns() + i;
		return i < 0 || i >= columns() || n < 0 || n >= all.size() ? -1 : n;
	}

	@Override
	protected void drawContent(GuiGraphicsExtractor c, int mouseX, int mouseY, float delta) {
		scroll = CryoTheme.approach((float) scroll, (float) wanted, 20f, CryoTheme.frameDelta(clock));
		Thumbs.pump(minecraft, 3);
		fieldFrame(c, name);
		if (typed.isEmpty() && !name.isFocused()) Ui.text(c, font, CryoTheme.fit(font, word("name").getString(), name.getWidth()), name.getX(), name.getY(), CryoTheme.TEXT_MUTED, false);
		if (all == null || all.isEmpty()) {
			var lines = font.split(all == null ? Component.translatable("nitrogenium.shots.loading") : word("empty"), width - 48);
			panel(c, 12, top(), width - 24, 16 + lines.size() * 11);
			for (int i = 0; i < lines.size(); i++) Ui.text(c, font, lines.get(i), 24, top() + 9 + i * 11, CryoTheme.TEXT_DIM, false);
		} else {
			int cell = cell(), h = cell * 9 / 16, over = at(mouseX, mouseY);
			c.enableScissor(0, top(), width, bottom());
			for (int i = 0; i < all.size(); i++) {
				Presets.Saved s = all.get(i);
				int x = 8 + i % columns() * (cell + 6), y = top() + i / columns() * row() - (int) Math.round(scroll);
				if (y + h < top() || y > bottom()) continue;
				CryoTheme.rounded(c, x, y, cell, h, 0xFF0A0F16);
				Thumbs.Thumb t = Thumbs.get(s.picture(), s.time(), Thumbs.SMALL);
				if (t != null) {
					float k = Math.min((cell - 2f) / t.width(), (h - 2f) / t.height());
					int pw = Math.max(1, Math.round(t.width() * k)), ph = Math.max(1, Math.round(t.height() * k));
					Ui.picture(c, t.id(), x + (cell - pw) / 2, y + (h - ph) / 2, pw, ph, t.width(), t.height());
				}
				c.fill(x + 1, y + h - 14, x + cell - 1, y + h - 1, 0xB0000000 | CryoTheme.OBSIDIAN & 0xffffff);
				Ui.text(c, font, CryoTheme.fit(font, s.author().isEmpty() ? s.name() : s.name() + " \u00b7 " + s.author(), cell - 10), x + 5, y + h - 11, CryoTheme.TEXT, false);
				CryoTheme.outline(c, x, y, cell, h, i == over ? CryoTheme.BORDER_HI : CryoTheme.BORDER);
			}
			c.disableScissor();
		}
		if (said != null && System.currentTimeMillis() - saidAt < 4000) {
			String s = CryoTheme.fit(font, said, width - 40);
			int w = font.width(s) + 16;
			CryoTheme.glass(c, (width - w) / 2, bottom() - 22, w, 18, CryoTheme.PANEL_RAISED, CryoTheme.BORDER_HI);
			Ui.centered(c, font, s, width / 2, bottom() - 17, CryoTheme.TEXT);
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		pressed = true;
		moved = 0;
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent click, double dx, double dy) {
		if (!pressed) return super.mouseDragged(click, dx, dy);
		moved += Math.abs(dx) + Math.abs(dy);
		wanted = scroll = Math.max(0, Math.min(most(), wanted - dy));
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent click) {
		boolean was = pressed;
		pressed = false;
		int i = was && moved < 5 ? at(click.x(), click.y()) : -1;
		if (i >= 0) {
			minecraft.gui.setScreen(new TryScreen(this, all.get(i).code(), all.get(i)));
			return true;
		}
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double sideways, double lines) {
		wanted = Math.max(0, Math.min(most(), wanted - lines * row()));
		return true;
	}
}
