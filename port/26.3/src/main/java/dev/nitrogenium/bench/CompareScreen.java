package dev.nitrogenium.bench;

import dev.nitrogenium.Nitrogenium;
import dev.nitrogenium.config.NitrogeniumConfig;
import dev.nitrogenium.core.detect.EnvironmentDetector;
import dev.nitrogenium.gfx.Snap;
import dev.nitrogenium.gui.cryo.CryoButton;
import dev.nitrogenium.gui.cryo.CryoScreen;
import dev.nitrogenium.gui.cryo.CryoTheme;
import dev.nitrogenium.util.IoExecutor;
import dev.nitrogenium.util.Ui;
import dev.nitrogenium.util.shots.Shots;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Two pictures of one place on one: on the left the game with the mod switched off, on the right as the player has it. The line
 * between them can be moved. What is saved is the screen itself without its buttons.
 */
public final class CompareScreen extends CryoScreen {
	private static final int ROW = 38;
	private static CompareScreen open;
	private float line = 0.5f;
	/** Frames since the buttons were taken away for the picture; -1: they are there. */
	private int clean = -1;
	private Component said;
	private long saidAt;
	private CryoButton save, done, again;

	public CompareScreen(Screen parent) {
		super(Component.translatable("nitrogenium.compare.title"), parent);
	}

	private int wide() {
		return Math.min(340, width - 16);
	}

	private static Component about() {
		return Component.translatable(Minecraft.getInstance().level == null ? "nitrogenium.tune.no_world" : "nitrogenium.compare.about");
	}

	private int top() {
		return HEADER + 10 + font.split(about(), wide() - 16).size() * 10 + 10;
	}

	@Override
	protected void init() {
		open = this;
		Minecraft mc = Minecraft.getInstance();
		if (Compare.shown() == null) {
			int w = wide(), x = (width - w) / 2, at = top();
			for (boolean speed : new boolean[] {true, false}) {
				CryoButton go = addRenderableWidget(new CryoButton(x + 8, at + 8, 104, 20, Component.translatable(speed ? "nitrogenium.compare.speed" : "nitrogenium.compare.look"), b -> Compare.start(mc, speed)).primary());
				go.active = mc.level != null;
				at += ROW;
			}
			addRenderableWidget(new CryoButton(x, height - 28, w, 20, Component.translatable("gui.cancel"), b -> onClose()));
			save = done = again = null;
			return;
		}
		int w = Math.min(330, width - 16), part = (w - 12) / 3, x = (width - w) / 2, y = height - 52;
		save = addRenderableWidget(new CryoButton(x, y, part, 20, Component.translatable("nitrogenium.compare.save"), b -> clean = 0).primary());
		again = addRenderableWidget(new CryoButton(x + part + 6, y, part, 20, Component.translatable("nitrogenium.compare.again"), b -> Compare.again(mc)));
		done = addRenderableWidget(new CryoButton(x + 2 * (part + 6), y, w - 2 * (part + 6), 20, Component.translatable("gui.done"), b -> onClose()));
	}

	@Override
	public void removed() {
		if (open == this) open = null;
		super.removed();
	}

	@Override
	public void onClose() {
		Minecraft mc = Minecraft.getInstance();
		Compare.forget(mc);
		super.onClose();
	}

	@Override
	protected boolean whole() {
		return Compare.shown() != null;
	}

	@Override
	protected void drawContent(GuiGraphicsExtractor c, int mouseX, int mouseY, float delta) {
		Compare.Shown s = Compare.shown();
		if (s == null) {
			int w = wide(), x = (width - w) / 2, at = top();
			var text = font.split(about(), w - 16);
			for (int i = 0; i < text.size(); i++) Ui.text(c, font, text.get(i), x + 8, HEADER + 10 + i * 10, CryoTheme.TEXT, false);
			for (boolean speed : new boolean[] {true, false}) {
				panel(c, x, at, w, ROW - 4);
				var lines = font.split(Component.translatable(speed ? "nitrogenium.compare.speed.desc" : "nitrogenium.compare.look.desc"), w - 128);
				int n = Math.min(3, lines.size());
				for (int i = 0; i < n; i++) Ui.text(c, font, lines.get(i), x + 120, at + (ROW - 4 - n * 10) / 2 + 1 + i * 10, CryoTheme.TEXT_DIM, false);
				at += ROW;
			}
			return;
		}
		if (clean >= 0) clean++;
		boolean buttons = clean < 0;
		for (CryoButton b : new CryoButton[] {save, again, done}) if (b != null) Ui.show(b, buttons);

		int cut = Math.max(1, Math.min(width - 1, Math.round(width * line)));
		float part = cut / (float) width;
		int left = Math.max(1, Math.min(s.width() - 1, Math.round(s.width() * part)));
		c.fill(0, 0, width, height, 0xFF000000);
		Ui.part(c, s.off(), 0, 0, 0f, 0f, cut, height, left, s.height(), s.width(), s.height(), 0xFFFFFFFF);
		Ui.part(c, s.on(), cut, 0, left, 0f, width - cut, height, s.width() - left, s.height(), s.width(), s.height(), 0xFFFFFFFF);
		c.fill(cut - 1, 0, cut + 1, height, 0xFFFFFFFF);
		if (buttons) {
			CryoTheme.glass(c, cut - 7, height / 2 - 12, 14, 24, CryoTheme.PANEL_HOVER, 0xFFFFFFFF);
			c.fill(cut - 3, height / 2 - 5, cut - 2, height / 2 + 5, CryoTheme.ICE);
			c.fill(cut + 2, height / 2 - 5, cut + 3, height / 2 + 5, CryoTheme.ICE);
		}
		card(c, 8, false, s.fpsOff(), Component.translatable("nitrogenium.compare.off"), 0xFFCBD5E1);
		card(c, width - 8, true, s.fpsOn(), Component.translatable("nitrogenium.compare.on"), CryoTheme.ICE);
		// where the sides show different things, a percentage would say nothing
		if (s.same()) {
			double by = (s.fpsOn() / Math.max(1, s.fpsOff()) - 1) * 100;
			if (Math.abs(by) >= 1) {
				String t = String.format(java.util.Locale.ROOT, "%+.0f%%", by);
				int w = font.width(t) * 2 + 14;
				CryoTheme.glass(c, width / 2 - w / 2, 10, w, 24, 0xE00B1017, by > 0 ? CryoTheme.EMERALD : CryoTheme.ROSE);
				Ui.push(c);
				Ui.move(c, width / 2f - font.width(t), 14.5f);
				Ui.grow(c, 2f, 2f);
				Ui.text(c, font, t, 0, 0, by > 0 ? CryoTheme.EMERALD : CryoTheme.ROSE, true);
				Ui.pop(c);
			}
		}
		var about = font.split(Component.literal(s.about()), width - 16);
		int lines = Math.min(2, about.size()), foot = height - 6 - lines * 10;
		c.fill(0, foot, width, height, 0xB0000000);
		for (int i = 0; i < lines; i++) Ui.text(c, font, about.get(i), (width - font.width(about.get(i))) / 2, foot + 4 + i * 10, 0xFFE2E8F0, false);
		if (said != null && buttons) {
			if (System.currentTimeMillis() - saidAt > 5000) said = null;
			else {
				int w = font.width(said) + 16;
				CryoTheme.glass(c, (width - w) / 2, height - 74, w, 18, 0xE00B1017, CryoTheme.BORDER_HI);
				Ui.centered(c, font, said, width / 2, height - 69, CryoTheme.TEXT);
			}
		}
	}

	/** Name of a side and its frame rate; {@code at}: its left edge, or the right one. */
	private void card(GuiGraphicsExtractor c, int at, boolean right, double fps, Component name, int color) {
		String n = Integer.toString((int) Math.round(fps));
		int w = Math.max(font.width(name), Math.round(font.width(n) * 3f) + 6 + font.width("FPS")) + 16, x = right ? at - w : at;
		CryoTheme.glass(c, x, 10, w, 46, 0xC80B1017, CryoTheme.alpha(color, 0xA0));
		Ui.text(c, font, name, x + 8, 16, color, true);
		Ui.push(c);
		Ui.move(c, x + 8, 28);
		Ui.grow(c, 3f, 3f);
		Ui.text(c, font, n, 0, 0, 0xFFFFFFFF, true);
		Ui.pop(c);
		Ui.text(c, font, "FPS", x + 8 + Math.round(font.width(n) * 3f) + 3, 42, CryoTheme.TEXT_DIM, true);
	}

	/** Beginning of a frame: the one before is still there, and it had no buttons. */
	static void onFrame() {
		if (open != null && open.clean > 2) open.photograph();
	}

	private void photograph() {
		clean = -1;
		Minecraft mc = Minecraft.getInstance();
		Path folder = mc.gameDirectory.toPath().resolve("screenshots");
		String name = "nitrogenium-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss")) + ".png";
		try {
			Snap.take(mc, image -> IoExecutor.submit(() -> {
				Component result;
				try (image) {
					Files.createDirectories(folder);
					Path file = folder.resolve(name);
					image.writeToFile(file);
					boolean gallery = EnvironmentDetector.get().android() && NitrogeniumConfig.get().screenshotsToGallery && Shots.copy(file);
					result = Component.translatable(gallery ? "nitrogenium.shots.in_gallery" : "nitrogenium.compare.saved", name);
				} catch (IOException | RuntimeException e) {
					Nitrogenium.LOGGER.warn("[Nitrogenium] The comparison cannot be saved: {}", e.toString());
					result = Component.translatable("nitrogenium.compare.failed");
				}
				Component text = result;
				mc.execute(() -> {
					said = text;
					saidAt = System.currentTimeMillis();
				});
			}));
		} catch (RuntimeException e) {
			Nitrogenium.LOGGER.warn("[Nitrogenium] No picture of the comparison: {}", e.toString());
			said = Component.translatable("nitrogenium.compare.failed");
			saidAt = System.currentTimeMillis();
		}
	}

	// ---------------------------------------------------------------- hands

	private boolean held;

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		if (Compare.shown() == null) return false;
		held = true;
		line = (float) Math.max(0.02, Math.min(0.98, click.x() / width));
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent click, double dx, double dy) {
		if (!held) return super.mouseDragged(click, dx, dy);
		line = (float) Math.max(0.02, Math.min(0.98, click.x() / width));
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent click) {
		held = false;
		return super.mouseReleased(click);
	}

	@Override
	public boolean isPauseScreen() {
		return true;
	}
}
