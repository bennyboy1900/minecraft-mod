package dev.lockout.client.ui;

import dev.lockout.client.Style;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Drawing helpers for HUD and screens, the flat counterpart of {@link Panel}. */
public final class Draw {
	public final GuiGraphicsExtractor g;
	public final Font font = Minecraft.getInstance().font;

	public Draw(GuiGraphicsExtractor g) {
		this.g = g;
	}

	public int width() {
		return g.guiWidth();
	}

	public int height() {
		return g.guiHeight();
	}

	/** Moves and scales everything drawn by the action around the given point. */
	public void at(float x, float y, float scale, Runnable action) {
		if (scale <= 0.001F) return;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		action.run();
		g.pose().popMatrix();
	}

	/** Between two pixels of the interface there are several of the screen. Whoever moves uses them, so nothing slides in jerks. */
	public void rect(float x, float y, float w, float h, int color) {
		if (w <= 0 || h <= 0) return;
		if (whole(x) && whole(y) && whole(w) && whole(h)) {
			g.fill(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h), color);
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(w, h);
		g.fill(0, 0, 1, 1, color);
		g.pose().popMatrix();
	}

	private static boolean whole(float value) {
		return Math.abs(value - Math.round(value)) < 0.002F;
	}

	/** From one colour above to another below. */
	public void fade(float x, float y, float w, float h, int above, int below) {
		if (w <= 0 || h <= 0) return;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(w, h);
		g.fillGradient(0, 0, 1, 1, above, below);
		g.pose().popMatrix();
	}

	/** The plate everything of the events stands on: soft shadow, corners cut off, a little light from above. */
	public void plate(float x, float y, float w, float h, float alpha) {
		plate(x, y, w, h, 0, alpha);
	}

	/** With a colour it gets a strip of it on the left that shines into the plate. */
	public void plate(float x, float y, float w, float h, int accent, float alpha) {
		if (alpha <= 0.01F || w < 6 || h < 6) return;
		for (int i = 3; i > 0; i--) round(x - i, y - i + 1.5F, w + 2 * i, h + 2 * i, 2 + i / 2, Style.alpha(0xFF000000, 0.07F * alpha));
		rect(x + 1, y, w - 2, 1, Style.alpha(0xF0343843, alpha));
		fade(x + 1, y + 1, w - 2, h - 2, Style.alpha(0xEE23262E, alpha), Style.alpha(0xF0131519, alpha));
		rect(x + 1, y + h - 1, w - 2, 1, Style.alpha(0xF00C0D10, alpha));
		rect(x, y + 1, 1, h - 2, Style.alpha(0xEE1D2027, alpha));
		rect(x + w - 1, y + 1, 1, h - 2, Style.alpha(0xEE1D2027, alpha));
		if ((accent >>> 24) == 0) return;
		float glow = Math.min(26, w / 3);
		for (int i = 0; i < 6; i++) rect(x + 1, y + 1, glow * (6 - i) / 6, h - 2, Style.alpha(accent, 0.032F * alpha));
		rect(x, y + 1, 2, h - 2, Style.alpha(accent, alpha));
		rect(x + 2, y + 1, 0.5F, h - 2, Style.alpha(Style.mix(accent, 0xFFFFFFFF, 0.5F), 0.6F * alpha));
	}

	/** A key of the keyboard with a letter on it. */
	public void key(Component text, float x, float y, float size, boolean down, int color) {
		float w = Math.max(9, font.width(text) + 5), h = 11;
		at(x, y + (down ? size : 0), size, () -> {
			if (!down) round(-w / 2, 1, w, h + 1, 1, 0xFF08090B);
			round(-w / 2, 0, w, h, 1, Style.mix(color, 0xFF000000, 0.35F));
			round(-w / 2 + 1, 0.5F, w - 2, h - 2, 1, color);
			g.text(font, text, Math.round(-font.width(text) / 2F + 0.5F), 1, (color >> 8 & 0xFF) > 0x90 ? 0xFF1A1408 : Style.WARM, false);
		});
	}

	/** Rectangle with corners cut off step by step. */
	public void round(float x, float y, float w, float h, int r, int color) {
		for (int i = 0; i < r; i++) {
			float in = r - i;
			rect(x + in, y + i, w - 2 * in, 1, color);
			rect(x + in, y + h - 1 - i, w - 2 * in, 1, color);
		}
		rect(x, y + r, w, h - 2 * r, color);
	}

	/** The head of a player, also of one who is far away. */
	public void face(String id, float x, float y, int size) {
		java.util.UUID who;
		try {
			who = java.util.UUID.fromString(id);
		} catch (IllegalArgumentException e) {
			return;
		}
		var connection = Minecraft.getInstance().getConnection();
		var info = connection == null ? null : connection.getPlayerInfo(who);
		net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(g, info == null ? net.minecraft.client.resources.DefaultPlayerSkin.get(who) : info.getSkin(), Math.round(x), Math.round(y), size);
	}

	public void frame(float x, float y, float w, float h, int color) {
		rect(x, y, w, 1, color);
		rect(x, y + h - 1, w, 1, color);
		rect(x, y + 1, 1, h - 2, color);
		rect(x + w - 1, y + 1, 1, h - 2, color);
	}

	public void card(float x, float y, float w, float h, float hover, int accent, float alpha) {
		rect(x, y, w, h, Style.alpha(Style.mix(Style.CARD, Style.CARD_HOVER, hover), alpha));
		frame(x, y, w, h, Style.alpha(Style.mix(Style.LINE, accent, hover), alpha));
	}

	public void text(Component text, float x, float y, float size, int color) {
		at(x, y, size, () -> g.text(font, text, 0, 0, color, false));
	}

	/** For text directly over the world. */
	public void shadowed(Component text, float x, float y, float size, int color) {
		at(x, y, size, () -> g.text(font, text, 0, 0, color, true));
	}

	public void centered(Component text, float x, float y, float size, int color) {
		text(text, x - font.width(text) * size / 2, y, size, color);
	}

	public void centeredShadowed(Component text, float x, float y, float size, int color) {
		shadowed(text, x - font.width(text) * size / 2, y, size, color);
	}

	public void right(Component text, float x, float y, float size, int color) {
		text(text, x - font.width(text) * size, y, size, color);
	}

	public float fit(Component text, float size, float maxWidth) {
		return Math.min(size, maxWidth / Math.max(1, font.width(text)));
	}

	public void fitted(Component text, float x, float y, float size, float maxWidth, int color) {
		float s = fit(text, size, maxWidth);
		text(text, x, y + (size - s) * 4, s, color);
	}

	public void fittedCentered(Component text, float x, float y, float size, float maxWidth, int color) {
		float s = fit(text, size, maxWidth);
		centered(text, x, y + (size - s) * 4, s, color);
	}

	/** @return height used */
	public float wrapped(Component text, float x, float y, float size, float maxWidth, int color, boolean center) {
		List<FormattedCharSequence> lines = font.split(text, Math.max(20, (int) (maxWidth / size)));
		at(x, y, size, () -> {
			for (int i = 0; i < lines.size(); i++) {
				g.text(font, lines.get(i), center ? -font.width(lines.get(i)) / 2 : 0, i * 10, color, false);
			}
		});
		return lines.size() * 10 * size;
	}

	public void item(ItemStack stack, float x, float y, float size) {
		if (!stack.isEmpty()) at(x, y, size / 16, () -> g.item(stack, -8, -8));
	}

	public void item(String id, float x, float y, float size) {
		item(Panel.stack(id), x, y, size);
	}

	public void bar(float x, float y, float w, float h, float value, int color) {
		bar(x, y, w, h, value, color, 1);
	}

	/** Groove, filling with a light edge on top, and a bright tip where it ends. */
	public void bar(float x, float y, float w, float h, float value, int color, float alpha) {
		float full = w * Math.clamp(value, 0, 1);
		rect(x, y, w, h, Style.alpha(0xFF0B0C0F, 0.85F * alpha));
		if (full <= 0) return;
		rect(x, y, full, h, Style.alpha(color, alpha));
		if (h >= 2) {
			rect(x, y, full, h * 0.35F, Style.alpha(0xFFFFFFFF, 0.28F * alpha));
			rect(x, y + h * 0.75F, full, h * 0.25F, Style.alpha(0xFF000000, 0.22F * alpha));
		}
		if (value < 1) rect(x + Math.max(0, full - 1), y, Math.min(1, full), h, Style.alpha(0xFFFFFFFF, 0.7F * alpha));
	}
}
