package dev.kilabor.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** A dark table of fixed size in the middle of the screen. Whatever lies on it is declared while it is drawn. */
abstract class Table extends Screen {
	static final float W = 480, H = 292;

	interface Click {
		/** @param by 1 for the left and -1 for the right button */
		void run(int by);
	}

	private final Map<String, Float> hover = new HashMap<>(), eased = new HashMap<>(), scrolls = new HashMap<>(), heights = new HashMap<>();
	private String over = "", now = "", scrollable = "", nextScrollable = "";
	private Click click, pending;
	private List<String> tip;
	private long last;
	private String dragging;
	private String typing;
	private StringBuilder typed;
	private Consumer<String> done;
	float frame, age, scale = 1, left, top;
	private String message = "";
	private int messageColor;
	private float messageAge = 99;
	Pen d;

	Table(String title) {
		super(Component.literal(title));
	}

	abstract void table();

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		g.fill(0, 0, width, height, Look.alpha(minecraft.level == null || LabWorld.passive() ? 0xE8060A0E : 0xA0060A0E, Look.out(age * 5)));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		long time = Util.getMillis();
		frame = last == 0 ? 0 : Math.min(0.1F, (time - last) / 1000F);
		last = time;
		age += frame;
		messageAge += frame;
		d = new Pen(g);
		pending = null;
		now = "";
		nextScrollable = "";
		tip = null;
		paint();
		super.extractRenderState(g);
		if (!now.equals(over) && !now.isEmpty()) Sound.hover();
		over = now;
		click = pending;
		scrollable = nextScrollable;
		if (tip != null) {
			List<Component> lines = new ArrayList<>();
			for (String line : tip) lines.add(Component.literal(line));
			g.setComponentTooltipForNextFrame(font, lines, g.mouseX(), g.mouseY());
		}
	}

	/** Where the table stands and how large it is. */
	void paint() {
		scale = Math.min(Math.min(width / (W + 10), height / (H + 8)), 3);
		left = (width - W * scale) / 2;
		top = (height - H * scale) / 2;
		float in = 0.9F + 0.1F * Look.back(age / 0.28F);
		d.at(width / 2F, height / 2F, in, () -> d.at(-W * scale / 2, -H * scale / 2, scale, () -> {
			d.round(-3, -3, W + 6, H + 6, 4, 0xFF05090D);
			d.round(-2, -2, W + 4, H + 4, 4, Look.EDGE);
			d.round(0, 0, W, H, 3, Look.BACK);
			table();
			message(W, H);
		}));
	}

	void message(float w0, float h0) {
		if (messageAge >= 4) return;
		float a = Math.min(1, Math.min(messageAge * 6, (4 - messageAge) * 3)), w = Math.min(w0 - 60, d.width(message, 0.9F) + 24);
		d.round(w0 / 2 - w / 2, h0 - 28 - 4 * a, w, 18, 3, Look.alpha(0xFF05090D, 0.94F * a));
		d.rect(w0 / 2 - w / 2 + 3, h0 - 12 - 4 * a, w - 6, 1, Look.alpha(messageColor, a));
		if (a > 0.1F) d.fittedCentered(message, w0 / 2, h0 - 23 - 4 * a, 0.9F, w - 12, Look.alpha(Look.TEXT, a));
	}

	/** Whether the mouse is on something that can be clicked. */
	boolean hovers() {
		return !over.isEmpty();
	}

	boolean drags() {
		return dragging != null;
	}

	void drag(String id) {
		dragging = id;
	}

	boolean drags(String id) {
		return id.equals(dragging);
	}

	/** The mouse may already move while the first picture is still being drawn. Until then it is nowhere. */
	float mx() {
		return d == null ? -1 : (d.g.mouseX() - left) / scale;
	}

	float my() {
		return d == null ? -1 : (d.g.mouseY() - top) / scale;
	}

	boolean inside(float x, float y, float w, float h) {
		return mx() >= x && mx() < x + w && my() >= y && my() < y + h;
	}

	void say(String text, int color) {
		message = text;
		messageColor = color;
		messageAge = 0;
	}

	void tip(String... lines) {
		tip = List.of(lines);
	}

	/** A place to click. @return from 0 to 1, how much the mouse is on it */
	float spot(String id, float x, float y, float w, float h, Click action, String... lines) {
		boolean on = inside(x, y, w, h) && dragging == null && clip(x, y);
		if (on) {
			now = id;
			pending = action;
			if (lines.length > 0) tip = List.of(lines);
		}
		float v = Math.clamp(hover.getOrDefault(id, 0F) + (on ? 1 : -1) * frame * 8, 0, 1);
		hover.put(id, v);
		return Look.out(v);
	}

	private float[] window;

	private boolean clip(float x, float y) {
		return window == null || inside(window[0], window[1], window[2], window[3]);
	}

	/** Glides towards a value instead of jumping there. */
	float glide(String id, float to) {
		float v = eased.getOrDefault(id, 0F);
		v += (to - v) * Math.min(1, frame * 9);
		if (Math.abs(to - v) < 0.0005F) v = to;
		eased.put(id, v);
		return v;
	}

	void board(float x, float y, float w, float h) {
		d.round(x, y, w, h, 3, Look.BOARD);
	}

	void head(String text, float x, float y) {
		d.text(text, x, y, 0.85F, Look.GREY);
	}

	void button(String id, String label, float x, float y, float w, float h, Runnable action, String... lines) {
		button(id, label, x, y, w, h, true, action, lines);
	}

	void button(String id, String label, float x, float y, float w, float h, boolean ready, Runnable action, String... lines) {
		float o = spot(id, x, y, w, h, b -> {
			if (!ready) return;
			Sound.click();
			action.run();
		}, lines);
		d.round(x, y, w, h, 2, ready ? Look.mix(Look.ROW, Look.HOVER, o) : 0xFF1A2A35);
		if (ready) d.rect(x + 2, y + h - 1, w - 4, 1, Look.mix(0xFF101C25, Look.GREEN, o));
		d.fittedCentered(label, x + w / 2, y + h / 2 - 3.6F, 0.85F, w - 6, ready ? Look.mix(Look.TEXT, 0xFFFFFFFF, o) : 0xFF5F7380);
	}

	/** The one thing to do on a page: large and glowing. */
	void big(String id, String label, float x, float y, float w, float h, boolean ready, int color, Runnable action, String... lines) {
		float o = spot(id, x, y, w, h, b -> {
			if (!ready) return;
			Sound.click();
			action.run();
		}, lines);
		int face = ready ? Look.mix(color, 0xFFFFFFFF, o * 0.25F + 0.05F + 0.05F * (float) Math.sin(age * 4)) : 0xFF22323D;
		if (ready) d.round(x - 1.5F - o, y - 1.5F - o, w + 3 + 2 * o, h + 3 + 2 * o, 3, Look.alpha(color, 0.2F + 0.2F * o));
		d.round(x, y, w, h, 3, face);
		d.rect(x + 3, y + h - 2, w - 6, 2, Look.mix(face, 0xFF000000, 0.25F));
		d.fittedCentered(label, x + w / 2, y + h / 2 - 5, 1.1F, w - 10, ready ? Look.INK : 0xFF6E838F);
	}

	void toggle(String id, String label, float x, float y, float w, boolean on, Consumer<Boolean> set, String... lines) {
		float o = spot(id, x, y, w, 13, b -> {
			Sound.click();
			set.accept(!on);
		}, lines), t = glide("t_" + id, on ? 1 : 0);
		d.round(x, y + 1.5F, 18, 10, 3, Look.mix(Look.HOLE, 0xFF137A24, t));
		d.round(x + 1.5F + 8 * t, y + 3, 7, 7, 2, Look.mix(Look.GREY, 0xFFFFFFFF, Math.max(t, o)));
		d.fitted(label, x + 23, y + 3, 0.85F, w - 24, Look.mix(Look.GREY, Look.TEXT, Math.max(t, o)));
	}

	/** Slides between fixed steps. */
	void slider(String id, String label, String value, float x, float y, float w, int at, int steps, Consumer<Integer> set, String... lines) {
		float o = spot(id, x, y, w, 21, b -> dragging = id, lines);
		if (id.equals(dragging)) {
			int to = Math.clamp(Math.round((mx() - x - 3) / (w - 6) * (steps - 1)), 0, steps - 1);
			if (to != at) set.accept(to);
			o = 1;
		}
		d.fitted(label, x, y + 1, 0.85F, w - d.width(value, 0.85F) - 4, Look.GREY);
		d.right(value, x + w, y + 1, 0.85F, Look.TEXT);
		float t = glide("s_" + id, at / (float) Math.max(1, steps - 1)), px = x + 3 + (w - 6) * t;
		d.round(x, y + 13, w, 3, 1, Look.HOLE);
		d.round(x, y + 13, px - x, 3, 1, Look.mix(0xFF137A24, Look.GREEN, o));
		d.round(px - 3, y + 10.5F, 6, 8, 2, Look.mix(Look.TEXT, 0xFFFFFFFF, o));
	}

	/** One out of several. */
	void chips(String id, String[] names, float x, float y, float w, int at, Consumer<Integer> set) {
		float part = w / names.length;
		d.round(x, y, w, 14, 2, Look.HOLE);
		float t = glide("c_" + id, at);
		d.round(x + part * t + 1, y + 1, part - 2, 12, 2, Look.CHOSEN);
		for (int i = 0; i < names.length; i++) {
			int k = i;
			float o = spot(id + i, x + part * i, y, part, 14, b -> {
				Sound.click();
				set.accept(k);
			});
			d.fittedCentered(names[i], x + part * (i + 0.5F), y + 3.6F, 0.82F, part - 6, i == at ? 0xFFFFFFFF : Look.mix(Look.GREY, Look.TEXT, o));
		}
	}

	/** Something to write in. */
	void field(String id, String value, float x, float y, float w, int most, Consumer<String> set) {
		boolean on = id.equals(typing);
		float o = spot(id, x, y, w, 14, b -> {
			finish();
			typing = id;
			typed = new StringBuilder(value);
			done = set;
			limit = most;
		}, on ? new String[0] : new String[]{"Klicken, um den Namen zu ändern"});
		d.round(x, y, w, 14, 2, on ? 0xFF1D3444 : Look.mix(Look.HOLE, 0xFF1D3444, o));
		if (on) d.rect(x + 2, y + 13, w - 4, 1, Look.GREEN);
		d.fitted((on ? typed.toString() : value) + (on && age % 1 < 0.5F ? "_" : ""), x + 5, y + 3.5F, 0.9F, w - 10, Look.TEXT);
	}

	private int limit = 20;

	private void finish() {
		if (typing == null) return;
		String text = typed.toString().strip();
		typing = null;
		if (!text.isEmpty()) done.accept(text);
	}

	/** Part of the table that can be scrolled. The content gets the y it starts at and returns how high it is. */
	void scroll(String id, float x, float y, float w, float h, java.util.function.Function<Float, Float> content) {
		float full = heights.getOrDefault(id, 0F), most = Math.max(0, full - h), want = Math.clamp(scrolls.getOrDefault(id, 0F), 0, most);
		scrolls.put(id, want);
		float at = glide("y_" + id, want);
		if (inside(x, y, w, h)) nextScrollable = id;
		float[] before = window;
		window = new float[]{x, y, w, h};
		d.g.enableScissor((int) x, (int) y, (int) Math.ceil(x + w), (int) Math.ceil(y + h));
		heights.put(id, content.apply(y - at));
		d.g.disableScissor();
		window = before;
		if (most > 0) {
			float thumb = Math.max(10, h * h / full);
			d.rect(x + w - 2, y, 2, h, Look.HOLE);
			d.rect(x + w - 2, y + (h - thumb) * at / most, 2, thumb, 0xFF3C5A70);
		}
	}

	boolean visible(float y, float h) {
		return window == null || y + h > window[1] && y < window[1] + window[3];
	}

	/** Items that lie above a menu must not react. */
	boolean typing() {
		return typing != null;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		if (super.mouseClicked(e, twice)) return true;
		if (typing != null && !over.equals(typing)) finish();
		if (click == null) return false;
		click.run(e.isRightMouse() ? -1 : 1);
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		if (dragging != null) Sound.click();
		dragging = null;
		return super.mouseReleased(e);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		if (scrollable.isEmpty()) return false;
		scrolls.merge(scrollable, (float) -dy * 24, Float::sum);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (typing != null) {
			int k = e.key();
			if (k == com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE && !typed.isEmpty()) typed.setLength(typed.length() - 1);
			else if (k == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN) finish();
			else if (k == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) typing = null;
			return true;
		}
		return super.keyPressed(e);
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		if (typing == null || !e.isAllowedChatCharacter()) return super.charTyped(e);
		if (typed.length() < limit) typed.append(e.codepointAsString());
		return true;
	}

	@Override
	public void onClose() {
		finish();
		super.onClose();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
