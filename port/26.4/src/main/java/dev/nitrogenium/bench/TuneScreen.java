package dev.nitrogenium.bench;

import dev.nitrogenium.bench.Tuning.Goal;
import dev.nitrogenium.config.NitrogeniumConfig.DrawWay;
import dev.nitrogenium.gui.cryo.CryoButton;
import dev.nitrogenium.gui.cryo.CryoScreen;
import dev.nitrogenium.gui.cryo.CryoTheme;
import dev.nitrogenium.render.light.LightSettings.Preset;
import dev.nitrogenium.util.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Asks what matters more, and after the search says what was found, with a way back. */
public final class TuneScreen extends CryoScreen {
	private static final int ROW = 38;

	public TuneScreen(Screen parent) {
		super(Component.translatable("nitrogenium.tune.title"), parent);
	}

	private int wide() {
		return Math.min(340, width - 16);
	}

	private int top() {
		return HEADER + 10 + font.split(Component.translatable(Tune.found() == null ? "nitrogenium.tune.about" : "nitrogenium.tune.found"), wide() - 16).size() * 10 + 10;
	}

	@Override
	protected void init() {
		Minecraft mc = Minecraft.getInstance();
		int w = wide(), x = (width - w) / 2, y = height - 28;
		if (Tune.found() == null) {
			int at = top();
			for (Goal g : Goal.values()) {
				CryoButton b = addRenderableWidget(new CryoButton(x + 8, at + 8, 104, 20, Component.translatable("nitrogenium.tune.goal." + g.name().toLowerCase(Locale.ROOT)), k -> Tune.start(mc, g)));
				if (g == Goal.BALANCED) b.primary();
				b.active = mc.level != null;
				at += ROW;
			}
			if (Tune.canGoBack()) {
				int half = (w - 6) / 2;
				addRenderableWidget(new CryoButton(x, y, half, 20, Component.translatable("nitrogenium.tune.back"), b -> back(mc)));
				addRenderableWidget(new CryoButton(x + half + 6, y, half, 20, Component.translatable("nitrogenium.choice.later"), b -> onClose()));
			} else {
				addRenderableWidget(new CryoButton(x, y, w, 20, Component.translatable("nitrogenium.choice.later"), b -> onClose()));
			}
			return;
		}
		int part = (w - 12) / 3;
		addRenderableWidget(new CryoButton(x, y, part, 20, Component.translatable("nitrogenium.tune.keep"), b -> onClose()).primary());
		addRenderableWidget(new CryoButton(x + part + 6, y, part, 20, Component.translatable("nitrogenium.tune.back"), b -> back(mc)));
		addRenderableWidget(new CryoButton(x + 2 * (part + 6), y, w - 2 * (part + 6), 20, Component.translatable("nitrogenium.tune.other"), b -> {
			Tune.forget();
			rebuildWidgets();
		}));
	}

	private void back(Minecraft mc) {
		Tune.goBack(mc);
		Ui.overlay(mc, Component.translatable("nitrogenium.tune.went_back"));
		onClose();
	}

	@Override
	public void onClose() {
		Tune.forget();
		super.onClose();
	}

	@Override
	protected void drawContent(GuiGraphicsExtractor c, int mouseX, int mouseY, float delta) {
		int w = wide(), x = (width - w) / 2, y = HEADER + 6;
		Tune.Found f = Tune.found();
		if (f == null) {
			y = words(c, Component.translatable(Minecraft.getInstance().level == null ? "nitrogenium.tune.no_world" : "nitrogenium.tune.about"), x + 8, y + 4, w - 16, CryoTheme.TEXT);
			int at = top();
			for (Goal g : Goal.values()) {
				panel(c, x, at, w, ROW - 4);
				var lines = font.split(Component.translatable("nitrogenium.tune.goal." + g.name().toLowerCase(Locale.ROOT) + ".desc"), w - 128);
				int n = Math.min(3, lines.size());
				for (int i = 0; i < n; i++) Ui.text(c, font, lines.get(i), x + 120, at + (ROW - 4 - n * 10) / 2 + 1 + i * 10, CryoTheme.TEXT_DIM, false);
				at += ROW;
			}
			return;
		}
		panel(c, x, y, w, 40);
		Ui.push(c);
		Ui.move(c, x + 12, y + 9);
		Ui.grow(c, 2.6f, 2.6f);
		String fps = Integer.toString(f.fps());
		Ui.text(c, font, fps, 0, 0, f.fps() >= 55 ? CryoTheme.EMERALD : f.fps() >= 30 ? CryoTheme.AMBER : CryoTheme.ROSE, true);
		Ui.pop(c);
		int tx = x + 22 + Math.round(font.width(fps) * 2.6f);
		words(c, Component.translatable("nitrogenium.tune.found"), tx, y + 11, x + w - 8 - tx, CryoTheme.TEXT);
		y += 46;
		List<String[]> rows = new ArrayList<>();
		rows.add(new String[] {"nitrogenium.option.shader_quality", f.setup().shaders() == Preset.OFF ? I18n.get("options.off") : Tune.quality(f.setup().shaders()).getString()});
		rows.add(new String[] {"nitrogenium.option.render_scale", f.setup().scale() + " %"});
		rows.add(new String[] {"options.renderDistance", I18n.get("nitrogenium.tune.chunks", f.distance())});
		if (f.land()) rows.add(new String[] {"nitrogenium.option.far_distance", f.setup().far() == 0 ? I18n.get("options.off") : I18n.get("nitrogenium.tune.chunks", f.setup().far())});
		if (f.setup().way() != null) rows.add(new String[] {"nitrogenium.tune.drawn_by", I18n.get(f.setup().way() == DrawWay.GAME ? "nitrogenium.tune.by_game" : "nitrogenium.tune.by_mod")});
		panel(c, x, y, w, rows.size() * 14 + 8);
		for (int i = 0; i < rows.size(); i++) {
			String[] r = rows.get(i);
			int at = y + 8 + i * 14;
			Ui.text(c, font, CryoTheme.fit(font, I18n.get(r[0]), w / 2), x + 10, at, CryoTheme.TEXT_DIM, false);
			Ui.text(c, font, r[1], x + w - 10 - font.width(r[1]), at, CryoTheme.TEXT, false);
		}
		words(c, Component.translatable("nitrogenium.tune.note"), x + 8, y + rows.size() * 14 + 16, w - 16, CryoTheme.TEXT_MUTED);
	}

	private int words(GuiGraphicsExtractor c, Component text, int x, int y, int w, int color) {
		var lines = font.split(text, w);
		for (int i = 0; i < lines.size(); i++) Ui.text(c, font, lines.get(i), x, y + i * 10, color, false);
		return y + lines.size() * 10;
	}

	@Override
	public boolean isPauseScreen() {
		return true;
	}
}
