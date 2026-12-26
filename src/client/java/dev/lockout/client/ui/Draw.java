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

	public void rect(float x, float y, float w, float h, int color) {
		g.fill(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h), color);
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
		g.outline(Math.round(x), Math.round(y), Math.round(w), Math.round(h), color);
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
		rect(x, y, w, h, 0xFF1B1D22);
		rect(x, y, w * Math.clamp(value, 0, 1), h, color);
	}
}
