package dev.lockout.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lockout.client.Style;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/** The dark table of the gambling events for everything one only looks at: title bar with a green line, boards, holes, big buttons. All sizes are in units of the table. */
public abstract class Table extends BaseScreen {
	public static final int BACK = 0xFF0C1720, BOARD = 0xFF172631, HOLE = 0xFF0B141B, HOT = 0xFF1D3444, EDGE = 0xFF22364A, GREEN = 0xFF14E62E, GOLD = 0xFFFFC23D, GREY = 0xFF8296A3, TEXT = 0xFFEAF2F6, RED = 0xFFFF4D4D;
	public static final float W = 436, H = 266, LEFT = 10, TOP = 33;

	private final String icon;
	protected float scale = 1, left, top;
	protected String query = "";
	private boolean typing;
	protected float scroll, shown;
	private float most, slideX = Float.NaN, slideY, slideHeight, thumbY, thumbHeight, grip;
	private boolean sliding;

	protected Table(Component title, String icon) {
		super(title);
		this.icon = icon;
	}

	protected abstract void table();

	/** What stands in the title bar next to the cross. */
	protected Component corner() {
		return Component.empty();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		// Whatever is going on behind it stays visible.
		graphics.fill(0, 0, width, height, Style.alpha(0x90060A0E, Style.easeOut(age * 5)));
	}

	protected float mx() {
		return (d.g.mouseX() - left) / scale;
	}

	protected float my() {
		return (d.g.mouseY() - top) / scale;
	}

	@Override
	protected float widget(String id, float x, float y, float w, float h, Panel.Click action, Component... lines) {
		return super.widget(id, left + x * scale, top + y * scale, w * scale, h * scale, action, lines);
	}

	@Override
	protected final void draw() {
		scale = Math.min(Math.min(width / (W + 8), height / (H + 6)), 2);
		left = (width - W * scale) / 2;
		top = (height - H * scale) / 2;
		slideX = Float.NaN;
		d.at(width / 2F, height / 2F, Math.max(0.05F, Style.easeBack(age / 0.3F)), () -> d.at(-W * scale / 2, -H * scale / 2, scale, this::content));
	}

	/** Whether the frame has unfolded. Real models don't grow with it. */
	protected boolean open() {
		return age > 0.3F;
	}

	private void content() {
		d.round(-3, -3, W + 6, H + 6, 4, 0xFF05090D);
		d.round(-2, -2, W + 4, H + 4, 4, EDGE);
		d.round(0, 0, W, H, 3, BACK);
		float size = d.fit(title, 1.2F, 200), w = d.font.width(title) * size;
		d.round(LEFT - 3, 4, 34 + w, 22, 2, BOARD);
		d.item(icon, LEFT + 10, 15, 16);
		d.text(title, LEFT + 23, 10.5F + (1.2F - size) * 4, size, TEXT);
		d.rect(LEFT, 25, 28 + w, 2, GREEN);
		d.rect(0, 28, W, 1, EDGE);
		d.right(corner(), W - 34, 11, 1, GREY);
		float close = widget("close", W - 26, 5, 20, 20, b -> onClose());
		d.round(W - 26, 5, 20, 20, 2, Style.mix(BACK, 0xFF7A2430, close));
		d.centered(Component.literal("✕"), W - 16, 11, 1, Style.mix(GREY, 0xFFFFFFFF, close));
		table();
	}

	// ------------------------------------------------------------------ parts

	/** A dark plate for things that lie directly over the world. */
	public static void plate(Draw d, float x, float y, float w, float h, int line) {
		d.round(x - 1, y - 1, w + 2, h + 2, 3, 0xD005090D);
		d.round(x, y, w, h, 2, 0xF0172631);
		d.rect(x + 2, y + h - 1.5F, w - 4, 1.5F, line == 0 ? EDGE : line);
	}

	protected void board(float x, float y, float w, float h) {
		d.round(x, y, w, h, 3, BOARD);
	}

	protected void hole(float x, float y, float w, float h, float hot, int accent) {
		d.round(x, y, w, h, 2, Style.mix(HOLE, HOT, hot));
		if (accent != 0) d.rect(x + 2, y + h - 2, w - 4, 2, accent);
	}

	/** One of several to choose from, or a small switch. */
	protected void pill(String id, Component label, float x, float y, float w, float h, boolean on, int color, Runnable action, Component... lines) {
		float o = widget(id, x, y, w, h, b -> {
			UiSounds.click();
			action.run();
		}, lines);
		d.round(x, y, w, h, 2, on ? Style.mix(HOLE, color, 0.24F + 0.1F * o) : Style.mix(HOLE, HOT, o));
		if (on) d.rect(x + 2, y + h - 2, w - 4, 2, color);
		d.fittedCentered(label, x + w / 2, y + h / 2 - 4, 0.95F, w - 6, on ? 0xFFFFFFFF : Style.mix(GREY, TEXT, o));
	}

	/** The big one that glows. */
	protected void big(String id, Component label, float x, float y, float w, float h, int color, Runnable action) {
		float o = widget(id, x, y, w, h, b -> {
			UiSounds.click();
			action.run();
		});
		float pulse = 0.06F + 0.06F * (float) Math.sin(age * 4);
		int face = Style.mix(color, 0xFFFFFFFF, o * 0.25F + pulse);
		d.round(x - 1.5F - o, y - 1.5F - o, w + 3 + 2 * o, h + 3 + 2 * o, 3, Style.alpha(color, 0.22F + 0.2F * o));
		d.round(x, y, w, h, 3, face);
		d.rect(x + 3, y + h - 2, w - 6, 2, Style.mix(face, 0xFF000000, 0.25F));
		d.fittedCentered(label, x + w / 2, y + h / 2 - 5, 1.1F, w - 10, 0xFF04180A);
	}

	protected void thing(ItemStack stack, float cx, float cy, float size) {
		if (stack.isEmpty() || size < 0.5F) return;
		d.at(cx, cy, size / 16, () -> {
			d.g.item(stack, -8, -8);
			d.g.itemDecorations(font, stack, -8, -8);
		});
	}

	protected boolean over(float x, float y, float w, float h) {
		return mx() >= x && mx() < x + w && my() >= y && my() < y + h;
	}

	// ------------------------------------------------------------------ looking for something

	protected void search(float x, float y, float w) {
		float o = widget("search", x, y, w, 17, b -> type(true));
		d.round(x, y, w, 17, 2, Style.mix(HOLE, HOT, o));
		if (typing) d.rect(x + 2, y + 15, w - 4, 2, GREEN);
		boolean blink = typing && Util.getMillis() / 500 % 2 == 0;
		Component text = query.isEmpty() && !typing ? Component.translatable("event.lockout.gamble.search") : Component.literal(query + (blink ? "_" : ""));
		d.fitted(text, x + 6, y + 5, 0.95F, w - 22, query.isEmpty() && !typing ? GREY : TEXT);
		if (query.isEmpty()) return;
		float c = widget("clear", x + w - 16, y, 16, 17, b -> look(""));
		d.centered(Component.literal("✕"), x + w - 8, y + 5, 0.9F, Style.mix(GREY, 0xFFFFFFFF, c));
	}

	private void type(boolean on) {
		typing = on;
		// The game only hands over letters while somebody has asked for them.
		if (on) minecraft.textInputManager().startTextInput(this);
		else minecraft.textInputManager().stopTextInput(this);
	}

	private void look(String text) {
		query = text;
		scroll = shown = 0;
		searched();
	}

	/** The words in the search have changed. */
	protected void searched() {
	}

	// ------------------------------------------------------------------ scrolling

	/** Opens a window onto something higher than the window. @return how far it is scrolled */
	protected float view(float x, float y, float w, float h, float full) {
		most = Math.max(0, full - h);
		boolean bar = most > 0;
		if (bar) {
			slideX = x + w - 4;
			slideY = y;
			slideHeight = h;
			thumbHeight = Math.max(10, h * h / full);
			if (sliding) scroll = Math.clamp((my() - grip - y) / Math.max(1, h - thumbHeight), 0, 1) * most;
		}
		scroll = Math.clamp(scroll, 0, most);
		shown += (scroll - shown) * (sliding ? 1 : Math.min(1, frame * 18));
		if (Math.abs(shown - scroll) < 0.3F) shown = scroll;
		shown = Math.clamp(shown, 0, most);
		if (bar) {
			thumbY = y + shown / most * (h - thumbHeight);
			d.round(x + w - 4, y, 3, h, 1, HOLE);
			d.round(x + w - 4, thumbY, 3, thumbHeight, 1, sliding || onSlider(mx(), my()) ? 0xFF8FB0C4 : 0xFF4B6373);
		}
		d.g.enableScissor((int) x, (int) y, (int) (x + w - (bar ? 6 : 0)), (int) (y + h));
		return shown;
	}

	private boolean onSlider(float x, float y) {
		return x >= slideX - 3 && x < slideX + 7 && y >= slideY && y < slideY + slideHeight;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		scroll = Math.clamp(scroll - (float) dy * 32, 0, most);
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		float x = (float) (event.x() - left) / scale, y = (float) (event.y() - top) / scale;
		if (event.isLeftMouse() && onSlider(x, y)) {
			grip = y >= thumbY && y < thumbY + thumbHeight ? y - thumbY : thumbHeight / 2;
			sliding = true;
			return true;
		}
		if (typing) type(false);
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (!sliding) return super.mouseReleased(event);
		sliding = false;
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (!typing) return super.charTyped(event);
		if (query.length() < 24 && event.isAllowedChatCharacter()) look(query + event.codepointAsString());
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (typing) {
			if (event.key() == InputConstants.KEY_BACKSPACE && !query.isEmpty()) look(query.substring(0, query.length() - 1));
			else if (event.key() == InputConstants.KEY_ESCAPE || event.key() == InputConstants.KEY_RETURN) type(false);
			return true;
		}
		if (minecraft.options.keyInventory.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void removed() {
		if (typing) type(false);
		super.removed();
	}
}
