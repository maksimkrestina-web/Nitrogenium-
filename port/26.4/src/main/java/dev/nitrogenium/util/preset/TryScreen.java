package dev.nitrogenium.util.preset;

import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.gui.cryo.CryoButton;
import dev.nitrogenium.gui.cryo.CryoTheme;
import dev.nitrogenium.render.light.LightSettings;
import dev.nitrogenium.render.light.Lighting;
import dev.nitrogenium.util.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A preset is tried: one sees the world with it and keeps it or goes back to what one had. */
public final class TryScreen extends Screen {
	private final Screen parent;
	private final String name, author, code;
	private final Presets.Saved saved;
	private final LightSettings before;
	private final boolean secret;
	private boolean kept;
	private long asked;

	/** @param saved null for a code from somewhere */
	public TryScreen(Screen parent, String code, Presets.Saved saved) {
		super(Component.translatable("nitrogenium.preset.try"));
		this.parent = parent;
		this.code = code;
		this.saved = saved;
		name = saved == null ? "" : saved.name();
		author = saved == null ? "" : saved.author();
		before = Presets.copy();
		LightSettings s = NitrogeniumConfig.get().shaders;
		Preset.read(code, s);
		// a style somebody has found stays a secret for who has not
		secret = s.mood == LightSettings.Look.CUPRUM && !NitrogeniumConfig.get().cuprumFound;
		if (secret) s.mood = LightSettings.Look.NEUTRAL;
		Lighting.retry();
	}

	@Override
	protected void init() {
		boolean mine = saved != null;
		int n = mine ? 4 : 3, w = Math.min(110, (width - 12) / n - 4), x = (width - n * (w + 4) + 4) / 2, y = height - 26;
		addRenderableWidget(new CryoButton(x, y, w, 20, Component.translatable("nitrogenium.preset.keep"), b -> {
			kept = true;
			NitrogeniumConfig.save();
			onClose();
		}).primary());
		addRenderableWidget(new CryoButton(x + w + 4, y, w, 20, Component.translatable("nitrogenium.preset.back"), b -> onClose()));
		addRenderableWidget(new CryoButton(x + 2 * (w + 4), y, w, 20, Component.translatable("nitrogenium.preset.copy"), b -> {
			minecraft.keyboardHandler.setClipboard(code);
			b.setMessage(Component.translatable("nitrogenium.preset.copied"));
		}));
		if (mine) addRenderableWidget(new CryoButton(x + 3 * (w + 4), y, w, 20, Component.translatable("nitrogenium.waypoint.delete"), b -> {
			long now = System.currentTimeMillis();
			if (now - asked > 3000) {
				asked = now;
				b.setMessage(Component.translatable("nitrogenium.waypoint.delete_confirm"));
			} else Presets.delete(saved, this::onClose);
		}).danger());
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor c) {
		int mouseX = c.mouseX(), mouseY = c.mouseY();
		float delta = c.partialTicks();
		String s = name.isEmpty() ? Component.translatable("nitrogenium.preset.code").getString() : author.isEmpty() ? name : name + "  \u00b7  " + author;
		if (secret) s += "  \u00b7  " + Component.translatable("nitrogenium.preset.secret").getString();
		s = CryoTheme.fit(font, s, width - 30);
		int w = font.width(s) + 16;
		CryoTheme.glass(c, (width - w) / 2, height - 50, w, 18, CryoTheme.PANEL, CryoTheme.BORDER);
		Ui.centered(c, font, s, width / 2, height - 45, CryoTheme.TEXT);
		Presets.dark(c, font, width / 2, Math.min(300, width - 20));
	}

	@Override
	public void removed() {
		if (!kept) NitrogeniumConfig.get().shaders = before;
		super.removed();
	}

	@Override
	public void onClose() {
		if (!kept) {
			NitrogeniumConfig.get().shaders = before;
			kept = true;
		}
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
