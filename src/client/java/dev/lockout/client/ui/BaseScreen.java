package dev.lockout.client.ui;

import dev.lockout.client.Style;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Screen whose widgets are declared while drawing, like on the lobby walls. Never pauses the game. */
public abstract class BaseScreen extends Screen {
	private final Map<String, Float> hover = new HashMap<>();
	private String hovered = "";
	private String drawing = "";
	private Panel.Click click;
	private Panel.Click pending;
	private List<Component> tip;
	private long last;
	/** Seconds since the last picture. */
	protected float frame;
	protected Draw d;
	protected float age;

	protected BaseScreen(Component title) {
		super(title);
	}

	protected abstract void draw();

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		graphics.fill(0, 0, width, height, Style.alpha(0xD00B0C0F, Style.easeOut(age * 5)));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		long now = Util.getMillis();
		frame = last == 0 ? 0 : Math.min(0.1F, (now - last) / 1000F);
		last = now;
		age += frame;
		d = new Draw(graphics);
		pending = null;
		drawing = "";
		tip = null;
		draw();
		super.extractRenderState(graphics);
		if (!drawing.equals(hovered) && !drawing.isEmpty()) UiSounds.hover();
		hovered = drawing;
		click = pending;
		if (tip != null) graphics.setComponentTooltipForNextFrame(font, tip, graphics.mouseX(), graphics.mouseY());
	}

	protected float widget(String id, float x, float y, float w, float h, Panel.Click action, Component... lines) {
		boolean over = d.g.mouseX() >= x && d.g.mouseX() < x + w && d.g.mouseY() >= y && d.g.mouseY() < y + h;
		if (over) {
			drawing = id;
			pending = action;
			if (lines.length > 0) tip = List.of(lines);
		}
		float value = Math.clamp(hover.getOrDefault(id, 0F) + (over ? 1 : -1) * frame * 8, 0, 1);
		hover.put(id, value);
		return Style.easeOut(value);
	}

	/** Whether the mouse is on this one, and on nothing that lies over it so far. */
	protected boolean hot(String id) {
		return drawing.equals(id);
	}

	/** A labelled button that reacts to hovering. */
	protected void button(String id, Component label, float x, float y, float w, float h, int accent, Runnable action, Component... lines) {
		float o = widget(id, x, y, w, h, b -> {
			UiSounds.click();
			action.run();
		}, lines);
		d.card(x, y, w, h, o, accent, 1);
		d.rect(x, y + h - 2, w, 2, Style.alpha(accent, 0.45F + 0.55F * o));
		d.fittedCentered(label, x + w / 2, y + h / 2 - 4.5F, 1, w - 8, Style.mix(Style.WARM, 0xFFFFFFFF, o));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) return true;
		if (click == null) return false;
		click.run(event.isRightMouse() ? -1 : 1);
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
