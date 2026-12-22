package dev.lockout.client;

import dev.lockout.Lockout;
import dev.lockout.client.render.LobbyRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** Explains whatever the crosshair rests on, directly below it. */
public final class LobbyHud {
	private LobbyHud() {
	}

	static void init() {
		HudElementRegistry.addLast(Lockout.id("lobby"), LobbyHud::draw);
	}

	private static void draw(GuiGraphicsExtractor g) {
		List<Component> tip = LobbyRenderer.tooltip();
		if (tip == null) return;
		Font font = Minecraft.getInstance().font;
		List<FormattedCharSequence> lines = new ArrayList<>();
		for (Component line : tip) lines.addAll(font.split(line, 190));
		int width = lines.stream().mapToInt(font::width).max().orElse(0) + 12;
		int height = lines.size() * 11 + 8;
		float scale = 0.75F;
		g.pose().pushMatrix();
		g.pose().translate(g.guiWidth() / 2F, Math.min(g.guiHeight() / 2F + 16, g.guiHeight() - height * scale - 6));
		g.pose().scale(scale, scale);
		g.fill(-width / 2, 0, width / 2, height, Style.PANEL);
		g.fill(-width / 2, 0, width / 2, 1, Style.GOLD);
		for (int i = 0; i < lines.size(); i++) {
			g.text(font, lines.get(i), -font.width(lines.get(i)) / 2, 6 + i * 11, i == 0 ? Style.GOLD : Style.WARM, false);
		}
		g.pose().popMatrix();
	}
}
