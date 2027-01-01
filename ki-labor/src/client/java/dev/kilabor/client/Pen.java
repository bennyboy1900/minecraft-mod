package dev.kilabor.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Draws the few shapes that all screens are made of. */
final class Pen {
	private static final Map<String, ItemStack> ITEMS = new HashMap<>();
	final GuiGraphicsExtractor g;
	final Font font = Minecraft.getInstance().font;

	Pen(GuiGraphicsExtractor g) {
		this.g = g;
	}

	void at(float x, float y, float scale, Runnable action) {
		if (scale <= 0.001F) return;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		action.run();
		g.pose().popMatrix();
	}

	void rect(float x, float y, float w, float h, int color) {
		if (w <= 0 || h <= 0 || color >>> 24 == 0) return;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(w, h);
		g.fill(0, 0, 1, 1, color);
		g.pose().popMatrix();
	}

	/** Rectangle with corners cut off step by step. */
	void round(float x, float y, float w, float h, int r, int color) {
		for (int i = 0; i < r; i++) {
			float in = r - i;
			rect(x + in, y + i, w - 2 * in, 1, color);
			rect(x + in, y + h - 1 - i, w - 2 * in, 1, color);
		}
		rect(x, y + r, w, h - 2 * r, color);
	}

	/** Straight line of any direction. */
	void line(float x1, float y1, float x2, float y2, float thick, int color) {
		float dx = x2 - x1, dy = y2 - y1, len = (float) Math.sqrt(dx * dx + dy * dy);
		if (len < 0.01F) return;
		g.pose().pushMatrix();
		g.pose().translate(x1, y1);
		g.pose().rotate((float) Math.atan2(dy, dx));
		g.pose().translate(-thick * 0.25F, -thick / 2);
		g.pose().scale(len + thick * 0.5F, thick);
		g.fill(0, 0, 1, 1, color);
		g.pose().popMatrix();
	}

	void dot(float x, float y, float r, int color) {
		rect(x - r, y - r / 2, 2 * r, r, color);
		rect(x - r / 2, y - r, r, 2 * r, color);
		rect(x - r * 0.8F, y - r * 0.8F, r * 1.6F, r * 1.6F, color);
	}

	float width(String text, float size) {
		return font.width(text) * size;
	}

	void text(String text, float x, float y, float size, int color) {
		at(x, y, size, () -> g.text(font, text, 0, 0, color, false));
	}

	void shadowed(String text, float x, float y, float size, int color) {
		at(x, y, size, () -> g.text(font, text, 0, 0, color, true));
	}

	void right(String text, float x, float y, float size, int color) {
		text(text, x - width(text, size), y, size, color);
	}

	void centered(String text, float x, float y, float size, int color) {
		text(text, x - width(text, size) / 2, y, size, color);
	}

	/** Gets smaller until it fits, and is cut off before it becomes unreadable. */
	void fitted(String text, float x, float y, float size, float max, int color) {
		float s = Math.max(size * 0.72F, Math.min(size, max / Math.max(1, font.width(text))));
		text(cut(text, max / s), x, y + (size - s) * 4, s, color);
	}

	void fittedCentered(String text, float x, float y, float size, float max, int color) {
		float s = Math.max(size * 0.72F, Math.min(size, max / Math.max(1, font.width(text))));
		centered(cut(text, max / s), x, y + (size - s) * 4, s, color);
	}

	private String cut(String text, float max) {
		if (font.width(text) <= max + 1) return text;
		return font.plainSubstrByWidth(text, (int) max - font.width("…")) + "…";
	}

	/** @return the height it takes */
	float wrapped(String text, float x, float y, float size, float max, int color) {
		List<FormattedCharSequence> lines = font.split(Component.literal(text), Math.max(20, (int) (max / size)));
		at(x, y, size, () -> {
			for (int i = 0; i < lines.size(); i++) g.text(font, lines.get(i), 0, i * 10, color, false);
		});
		return lines.size() * 10 * size;
	}

	/** An item, its middle at this place. */
	void item(String id, float x, float y, float size) {
		ItemStack s = ITEMS.get(id);
		if (s == null) {
			try {
				s = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id)));
			} catch (RuntimeException e) {
				// Before the first world is open the game does not know yet what its items are like.
				icon(id, x, y, size);
				return;
			}
			ITEMS.put(id, s);
		}
		ItemStack stack = s;
		at(x, y, size / 16, () -> g.item(stack, -8, -8));
	}

	/** Exactly this one with its number, its wear and its shine. */
	void stack(ItemStack stack, float x, float y, float size) {
		if (stack.isEmpty()) return;
		at(x, y, size / 16, () -> {
			g.item(stack, -8, -8);
			g.itemDecorations(font, stack, -8, -8);
		});
	}

	/** The picture of an item without the item itself. Those that are models in the game get a matching part of their texture. */
	private void icon(String id, float x, float y, float size) {
		switch (id) {
			case "shield" -> part("textures/entity/shield/shield_base_nopattern.png", x, y, size / 24, 1, 1, 12, 22, 64, 64);
			case "wither_skeleton_skull" -> part("textures/entity/skeleton/wither_skeleton.png", x, y, size / 10, 8, 8, 8, 8, 64, 32);
			case "skeleton_skull" -> part("textures/entity/skeleton/skeleton.png", x, y, size / 10, 8, 8, 8, 8, 64, 32);
			case "dragon_head" -> part("textures/entity/enderdragon/dragon.png", x, y, size / 18, 128, 46, 16, 16, 256, 256);
			case "crafting_table", "furnace" -> part("textures/block/" + id + "_front.png", x, y, size / 18, 0, 0, 16, 16, 16, 16);
			case "scaffolding" -> part("textures/block/scaffolding_side.png", x, y, size / 18, 0, 0, 16, 16, 16, 16);
			case "target" -> part("textures/block/target_top.png", x, y, size / 18, 0, 0, 16, 16, 16, 16);
			case "white_banner" -> part("textures/item/bell.png", x, y, size / 16, 0, 0, 16, 16, 16, 16);
			default -> {
				String flat = "textures/item/" + id + ".png", block = "textures/block/" + id + ".png";
				var all = Minecraft.getInstance().getResourceManager();
				if (all.getResource(Identifier.withDefaultNamespace(flat)).isPresent()) part(flat, x, y, size / 16, 0, 0, 16, 16, 16, 16);
				else if (all.getResource(Identifier.withDefaultNamespace(block)).isPresent()) part(block, x, y, size / 16, 0, 0, 16, 16, 16, 16);
				else dot(x, y, size / 5, Look.GREY);
			}
		}
	}

	private void part(String texture, float x, float y, float scale, int u, int v, int w, int h, int all, int high) {
		at(x, y, scale, () -> g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, Identifier.withDefaultNamespace(texture), -w / 2, -h / 2, u, v, w, h, all, high));
	}

	void bar(float x, float y, float w, float h, float value, int color) {
		rect(x, y, w, h, Look.HOLE);
		float full = w * Math.clamp(value, 0, 1);
		rect(x, y, full, h, color);
		rect(x, y, full, Math.max(0.5F, h * 0.25F), Look.alpha(0xFFFFFFFF, 0.25F));
	}
}
