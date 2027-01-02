package dev.lockout.client.ui.gamble;

import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.events.EventView;
import dev.lockout.client.ui.BaseScreen;
import dev.lockout.client.ui.Panel;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.events.Gamble;
import dev.lockout.events.Values;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * What the four gambling screens have in common: the dark table, the own pockets at the bottom left, things that are
 * dragged from there onto the table, and the applause. Nothing leaves the pockets before the server says so.
 */
public abstract class GambleScreen extends BaseScreen {
	protected static final int BACK = 0xFF0C1720, BOARD = 0xFF172631, HOLE = 0xFF0B141B, EDGE = 0xFF22364A, GREEN = 0xFF14E62E, GOLD = 0xFFFFC23D, GREY = 0xFF8296A3, TEXT = 0xFFEAF2F6, RED = 0xFFFF4D4D;
	protected static final float W = 436, H = 266, LEFT = 10, TOP = 33, LW = 234, RIGHT = 252, RW = 174, LOW = 152;
	private static final float CELL = 25;
	/** The same width everywhere, and nothing is cut off on small windows. */
	protected static final Random RANDOM = new Random();

	/** @param stack what lay there when it was picked, to notice when it changes */
	protected record Cell(int slot, int count, ItemStack stack) {
		ItemStack staked() {
			return stack.copyWithCount(count);
		}
	}

	protected record Row(ItemStack icon, Component name, String right, int color, String id) {
	}

	private record Zone(int index, float x, float y, float size) {
	}

	private static final class Spark {
		float x, y, vx, vy, age, size;
		final float life, weight;
		final int color;

		Spark(float x, float y, float vx, float vy, float life, float size, float weight, int color) {
			this.x = x;
			this.y = y;
			this.vx = vx;
			this.vy = vy;
			this.life = life;
			this.size = size;
			this.weight = weight;
			this.color = color;
		}
	}

	protected final String event;
	protected final List<Cell> stake = new ArrayList<>();
	private final List<Zone> zones = new ArrayList<>();
	private final List<Spark> sparks = new ArrayList<>();
	/** From GUI units to units of the table. */
	private float scale = 1, left, top;
	private float lastAge;
	/** Seconds since the last frame. */
	protected float step;
	protected float scroll;
	private float listHeight;
	private float listView = 1;
	/** Where the scroll bar is, nowhere if there is none. */
	private float slideX = Float.NaN, slideY, slideHeight, thumbY, thumbHeight, slideGrip;
	private boolean sliding;

	private int carried = -1;
	private int carriedCount;
	private boolean fromTable;
	private float pressX, pressY;

	private Component message;
	private long messageSince;
	private long shaken = -10000;
	private ItemStack prize = ItemStack.EMPTY;
	private long prizeSince;
	private int prizeColor;
	private boolean greatPrize;

	protected GambleScreen(String event) {
		super(Component.translatable("event.lockout." + event));
		this.event = event;
	}

	// ------------------------------------------------------------------ opening and closing

	private static boolean sneaked;

	private static GambleScreen create(String id) {
		return switch (id) {
			case "gamble_upgrade" -> new UpgradeScreen();
			case "gamble_cases" -> new CasesScreen();
			case "gamble_crash" -> new CrashScreen();
			default -> new TradeUpScreen();
		};
	}

	/** The key for sneaking opens the table of the event that is running. */
	public static void tick(Minecraft client) {
		boolean down = client.options.keyShift.isDown(), pressed = down && !sneaked;
		sneaked = down;
		if (!pressed || client.gui.screen() != null || client.player == null || !client.player.isAlive()) return;
		for (EventView.Live l : EventView.live()) if (l.id().startsWith("gamble_") && EventView.active(l.id())) {
			client.gui.setScreen(create(l.id()));
			UiSounds.play(Sounds.GAMBLE_INSERT, 0.8F, 0.6F);
			return;
		}
	}

	public static void hud(dev.lockout.client.ui.Draw d) {
		CrashScreen.aboard(d);
	}

	/** Answers of the server. They count even when nobody is looking any more. */
	public static boolean accept(String what, CompoundTag tag) {
		if (!what.startsWith("gamble_")) return false;
		if (what.equals("gamble_values")) Values.client = Values.read(tag);
		else if (Minecraft.getInstance().gui.screen() instanceof GambleScreen screen) screen.answer(what, tag);
		else if (what.equals("gamble_out")) UiSounds.play(Sounds.GAMBLE_CASH, 1, 1);
		return true;
	}

	protected void answer(String what, CompoundTag tag) {
		if (what.equals("gamble_no")) deny("changed");
	}

	protected static Values values() {
		return Values.client;
	}

	protected EventView.Live live() {
		return EventView.get(event);
	}

	/** While something spins nothing may be moved, and the screen stays until it is over. */
	protected abstract boolean busy();

	@Override
	public void tick() {
		if (minecraft.player == null || !minecraft.player.isAlive()) onClose();
		else if (!EventView.active(event) && !busy() && (prize.isEmpty() || Util.getMillis() - prizeSince > 2200)) onClose();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		// The world stays visible, there may be a creeper in it.
		graphics.fill(0, 0, width, height, Style.alpha(0x90060A0E, Style.easeOut(age * 5)));
	}

	// ------------------------------------------------------------------ frame

	protected abstract void table();

	/** What covers the whole table for a moment. */
	protected void above() {
	}

	/** Time that is left, as the title bar shows it. */
	protected int remaining() {
		EventView.Live l = live();
		return l == null ? 0 : Math.max(0, (l.left() + 19) / 20);
	}

	/** False if everybody has to sit here until it is decided. */
	protected boolean closable() {
		return true;
	}

	/** Small part of the title bar for the icon. */
	protected abstract String icon();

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
		step = age - lastAge;
		lastAge = age;
		scale = Math.min(Math.min(width / (W + 8), height / (H + 6)), 2);
		left = (width - W * scale) / 2;
		top = (height - H * scale) / 2;
		zones.clear();
		check();
		float in = EventView.calm() ? 1 : Style.easeBack(age / 0.3F);
		float shake = (Util.getMillis() - shaken) / 300F;
		float dx = shake < 1 && !EventView.calm() ? Mth.sin(shake * 22) * 4 * (1 - shake) : 0;
		d.at(width / 2F + dx, height / 2F, Math.max(0.05F, in), () -> d.at(-W * scale / 2, -H * scale / 2, scale, this::content));
	}

	private void content() {
		round(-3, -3, W + 6, H + 6, 4, 0xFF05090D);
		round(-2, -2, W + 4, H + 4, 4, EDGE);
		round(0, 0, W, H, 3, BACK);
		// Title bar with the green line of the tab.
		round(LEFT - 3, 4, 34 + d.font.width(title) * 1.2F, 22, 2, BOARD);
		d.item(icon(), LEFT + 10, 15, 16);
		d.text(title, LEFT + 23, 10.5F, 1.2F, TEXT);
		d.rect(LEFT, 25, 28 + d.font.width(title) * 1.2F, 2, GREEN);
		d.rect(0, 28, W, 1, EDGE);
		int seconds = remaining();
		Component time = Component.literal(Style.time(seconds * 20));
		d.item("clock", W - 66, 15, 12);
		d.text(time, W - 56, 11, 1, seconds <= 10 ? RED : GREY);
		if (closable()) {
			float close = widget("close", W - 26, 5, 20, 20, b -> onClose());
			round(W - 26, 5, 20, 20, 2, Style.mix(BACK, 0xFF7A2430, close));
			d.centered(Component.literal("✕"), W - 16, 11, 1, Style.mix(GREY, 0xFFFFFFFF, close));
		}
		slideX = Float.NaN;
		table();
		pockets();
		above();
		sparks();
		prize();
		carried();
	}

	/** Rectangle with corners cut off step by step. */
	protected void round(float x, float y, float w, float h, int r, int color) {
		d.round(x, y, w, h, r, color);
	}

	protected void board(float x, float y, float w, float h) {
		round(x, y, w, h, 3, BOARD);
	}

	protected static MutableComponent word(String key, Object... args) {
		return Component.translatable("event.lockout.gamble." + key, args);
	}

	protected void label(String key, float x, float y, float width) {
		d.fitted(word(key), x, y, 0.9F, width, GREY);
	}

	public static String number(double value) {
		if (value >= 1000) return String.format(Locale.ROOT, "%.0f", value);
		String text = String.format(Locale.ROOT, value >= 100 ? "%.1f" : value >= 0.1 || value == 0 ? "%.2f" : "%.3f", value);
		return text.contains(".") ? text.replaceAll("0+$", "").replaceAll("\\.$", "") : text;
	}

	protected static String percent(double part) {
		double p = part * 100;
		return String.format(Locale.ROOT, p >= 10 ? "%.1f%%" : p >= 0.1 ? "%.2f%%" : "%.3f%%", p);
	}

	protected void hole(float x, float y, float size, float hot, int accent) {
		round(x, y, size, size, 2, Style.mix(HOLE, 0xFF1D3444, hot));
		if (accent != 0) d.rect(x + 1, y + size - 2, size - 2, 2, accent);
	}

	/** An item with its number, centred. */
	protected void thing(ItemStack stack, float cx, float cy, float size) {
		if (stack.isEmpty() || size < 0.5F) return;
		d.at(cx, cy, size / 16, () -> {
			d.g.item(stack, -8, -8);
			d.g.itemDecorations(font, stack, -8, -8);
		});
	}

	/** The big green button. */
	protected void big(String id, Component label, float x, float y, float w, float h, boolean ready, int color, Runnable action) {
		float o = widget(id, x, y, w, h, b -> {
			if (ready) action.run();
			else UiSounds.play(Sounds.DENY, 1, 0.6F);
		});
		float pulse = ready ? 0.06F + 0.06F * Mth.sin(age * 4) : 0;
		int face = ready ? Style.mix(color, 0xFFFFFFFF, o * 0.25F + pulse) : 0xFF22323D;
		if (ready) round(x - 1.5F - o, y - 1.5F - o, w + 3 + 2 * o, h + 3 + 2 * o, 3, Style.alpha(color, 0.22F + 0.2F * o));
		round(x, y, w, h, 3, face);
		d.rect(x + 3, y + h - 2, w - 6, 2, Style.mix(face, 0xFF000000, 0.25F));
		d.fittedCentered(label, x + w / 2, y + h / 2 - 5.5F, 1.2F, w - 12, ready ? 0xFF04180A : 0xFF6E838F);
	}

	// ------------------------------------------------------------------ list on the right

	/** @return the id of the row under the mouse, or null */
	protected String list(List<Row> rows, float x, float y, float w, float h, String chosen, java.util.function.Consumer<String> choose) {
		float row = 18;
		listHeight = rows.size() * row;
		listView = h;
		boolean bar = listHeight > h;
		float thumb = Math.max(8, h * h / listHeight), way = h - thumb, most = Math.max(0, listHeight - h);
		// The bar follows the mouse as long as the button is held, wherever the mouse goes.
		if (bar && sliding) slide(my());
		scroll = Math.clamp(scroll, 0, most);
		slideX = bar ? x + w - 4 : Float.NaN;
		slideY = y;
		slideHeight = h;
		thumbY = bar ? y + scroll / most * way : y;
		thumbHeight = thumb;
		String over = null;
		float rw = w - (bar ? 6 : 0);
		d.g.enableScissor((int) x, (int) y, (int) (x + w), (int) (y + h));
		for (int i = 0; i < rows.size(); i++) {
			float ry = y + i * row - scroll;
			if (ry < y - row || ry > y + h) continue;
			Row r = rows.get(i);
			boolean inside = !sliding && mx() >= x && mx() < x + rw && my() >= Math.max(y, ry) && my() < Math.min(y + h, ry + row - 1), on = r.id.equals(chosen);
			if (inside) over = r.id;
			float hot = inside && choose != null ? widget("row_" + r.id, x, ry, rw, row - 1, b -> {
				UiSounds.click();
				choose.accept(r.id);
			}) : inside ? 1 : 0;
			if (on || hot > 0) round(x, ry, rw, row - 1, 2, on ? 0xFF1C4A2C : Style.alpha(0xFF22394A, hot));
			thing(r.icon, x + 10, ry + 8.5F, 14);
			d.at(x + 21, ry + 4.5F, 0.95F, () -> d.g.text(font, cut(r.name, rw - 26 - font.width(r.right) * 0.95F), 0, 0, on ? GREEN : TEXT, false));
			d.right(Component.literal(r.right), x + rw - 3, ry + 4.5F, 0.95F, r.color);
		}
		d.g.disableScissor();
		if (bar) {
			round(x + w - 4, y, 3, h, 1, HOLE);
			round(x + w - 4, thumbY, 3, thumb, 1, sliding || onSlider(mx(), my()) ? 0xFF8FB0C4 : 0xFF4B6373);
		}
		return over;
	}

	private void slide(float y) {
		scroll = Math.clamp((y - slideGrip - slideY) / Math.max(1, slideHeight - thumbHeight), 0, 1) * Math.max(0, listHeight - listView);
	}

	/** A bit wider than it looks, a bar of three pixels is hard to hit. */
	private boolean onSlider(float x, float y) {
		return x >= slideX - 3 && x < slideX + 7 && y >= slideY && y < slideY + slideHeight;
	}

	protected String cut(Component name, float room) {
		String text = name.getString();
		int most = (int) (room / 0.95F);
		return font.width(text) <= most ? text : font.plainSubstrByWidth(text, Math.max(0, most - font.width("..."))) + "...";
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		scroll = Math.clamp(scroll - (float) dy * 18, 0, Math.max(0, listHeight - listView));
		return true;
	}

	// ------------------------------------------------------------------ pockets and stake

	private ItemStack pocket(int slot) {
		return minecraft.player.getInventory().getItem(slot);
	}

	private int free(int slot) {
		int count = pocket(slot).getCount();
		for (Cell c : stake) if (c.slot == slot) count -= c.count;
		return count;
	}

	/** Whether this may be put in at all, however full the table is. */
	protected boolean suits(ItemStack stack) {
		return Values.takes(stack) && values().each(stack) > 0;
	}

	/** How many more of it fit on the table. */
	protected abstract int room(ItemStack stack);

	/** One cell for each piece instead of one for all. */
	protected boolean single() {
		return false;
	}

	/** The pockets go on changing while the screen is open. */
	private void check() {
		stake.removeIf(c -> !ItemStack.isSameItemSameComponents(pocket(c.slot), c.stack));
		for (int i = stake.size() - 1; i >= 0; i--) if (free(stake.get(i).slot) < 0) stake.remove(i);
	}

	private void put(int slot, int wanted) {
		ItemStack stack = pocket(slot);
		if (busy() || !suits(stack)) {
			deny(busy() ? null : "refused");
			return;
		}
		int count = Math.min(Math.min(wanted, free(slot)), room(stack));
		if (count <= 0) {
			deny(null);
			return;
		}
		if (single()) for (int i = 0; i < count; i++) stake.add(new Cell(slot, 1, stack.copy()));
		else {
			int before = -1;
			for (int i = 0; i < stake.size(); i++) if (stake.get(i).slot == slot) before = i;
			if (before >= 0) stake.set(before, new Cell(slot, stake.get(before).count + count, stack.copy()));
			else stake.add(new Cell(slot, count, stack.copy()));
		}
		UiSounds.play(Sounds.GAMBLE_INSERT, 0.95F + 0.1F * RANDOM.nextFloat(), 0.7F);
	}

	private void back(int index, int count) {
		if (busy() || index >= stake.size()) return;
		Cell c = stake.get(index);
		if (count >= c.count) stake.remove(index);
		else stake.set(index, new Cell(c.slot, c.count - count, c.stack));
		UiSounds.play(Sounds.CHANGE, 0.9F, 0.7F);
	}

	protected List<ItemStack> staked() {
		return stake.stream().map(Cell::staked).toList();
	}

	protected double worth() {
		double sum = 0;
		for (Cell c : stake) sum += values().each(c.stack) * c.count;
		return sum;
	}

	/** Tells the server to go. */
	protected void send(String what, String target) {
		StringBuilder code = new StringBuilder();
		for (Cell c : stake) code.append(code.isEmpty() ? "" : ",").append(c.slot).append(':').append(c.count);
		ClientMatch.send("event", what + (stake.isEmpty() ? "" : " " + code) + (target.isEmpty() ? "" : " " + target), Gamble.check(staked()));
	}

	/** Draws a place for a stake and makes it react to the mouse. */
	protected void place(int index, float x, float y, float size, ItemStack shown, int accent) {
		boolean over = mx() >= x && mx() < x + size && my() >= y && my() < y + size;
		hole(x, y, size, over || carried >= 0 && !fromTable && shown.isEmpty() ? 1 : 0, accent);
		boolean away = fromTable && carried == index;
		if (!away) thing(shown, x + size / 2, y + size / 2, size * 0.62F);
		if (index < stake.size()) zones.add(new Zone(index, x, y, size));
		if (over && !shown.isEmpty() && carried < 0) tip(shown);
	}

	protected void tip(ItemStack stack, Component... hints) {
		List<Component> lines = new ArrayList<>();
		lines.add(stack.getHoverName());
		// In the lists even things have a value that can't be put in here.
		if (Values.takes(stack) && values().each(stack) > 0) lines.add(word("value", number(values().of(stack)) + (stack.getCount() > 1 ? "  (" + stack.getCount() + " × " + number(values().each(stack)) + ")" : "")).withColor(GOLD));
		else lines.add(word("refused").withColor(RED));
		for (Component hint : hints) lines.add(hint.copy().withColor(GREY));
		d.g.setComponentTooltipForNextFrame(font, lines, d.g.mouseX(), d.g.mouseY());
	}

	private static float slotX(int slot) {
		return LEFT + 4 + slot % 9 * CELL;
	}

	private static float slotY(int slot) {
		return slot < 9 ? LOW + 3 * CELL + 7 : LOW + 3 + (slot / 9 - 1) * CELL;
	}

	private int slotAt(float x, float y) {
		for (int i = 0; i < 36; i++) if (x >= slotX(i) && x < slotX(i) + CELL && y >= slotY(i) && y < slotY(i) + CELL) return i;
		return -1;
	}

	private void pockets() {
		round(LEFT, LOW, LW, 4 * CELL + 10, 3, 0xFF0F1D27);
		int over = slotAt(mx(), my());
		for (int i = 0; i < 36; i++) {
			float x = slotX(i), y = slotY(i);
			d.rect(x + 0.5F, y + 0.5F, CELL - 1, CELL - 1, i == over ? 0xFF1D3444 : HOLE);
			ItemStack stack = pocket(i);
			if (stack.isEmpty()) continue;
			int count = free(i) - (carried == i && !fromTable ? carriedCount : 0);
			boolean fine = suits(stack);
			if (count > 0) thing(stack.copyWithCount(count), x + CELL / 2, y + CELL / 2, i == over && fine ? 18 : 16);
			else d.at(x + CELL / 2, y + CELL / 2, 1, () -> d.g.item(stack, -8, -8));
			if (count <= 0 || !fine) {
				d.g.nextStratum();
				d.rect(x + 1, y + 1, CELL - 2, CELL - 2, Style.alpha(HOLE, 0.72F));
			}
			if (i == over && carried < 0) tip(stack);
		}
	}

	private void carried() {
		if (carried < 0) return;
		ItemStack stack = fromTable ? carried < stake.size() ? stake.get(carried).staked() : ItemStack.EMPTY : pocket(carried);
		if (stack.isEmpty() || Math.hypot(mx() - pressX, my() - pressY) < 3) return;
		d.g.nextStratum();
		thing(stack.copyWithCount(fromTable ? stack.getCount() : Math.min(carriedCount, stack.getCount())), mx(), my(), 20);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		float x = (float) (event.x() - left) / scale, y = (float) (event.y() - top) / scale;
		boolean one = event.isRightMouse();
		int slot = slotAt(x, y);
		pressX = x;
		pressY = y;
		if (event.isLeftMouse() && onSlider(x, y)) {
			// Next to the thumb: it jumps there and is held in the middle.
			slideGrip = y >= thumbY && y < thumbY + thumbHeight ? y - thumbY : thumbHeight / 2;
			sliding = true;
			slide(y);
			return true;
		}
		if (slot >= 0) {
			if (!pocket(slot).isEmpty() && free(slot) > 0) {
				carried = slot;
				carriedCount = one ? 1 : free(slot);
				fromTable = false;
			}
			return true;
		}
		for (Zone z : zones) if (x >= z.x && x < z.x + z.size && y >= z.y && y < z.y + z.size) {
			if (one) back(z.index, 1);
			else if (!busy()) {
				carried = z.index;
				fromTable = true;
			}
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (sliding) {
			sliding = false;
			return true;
		}
		if (carried < 0) return super.mouseReleased(event);
		float x = (float) (event.x() - left) / scale, y = (float) (event.y() - top) / scale;
		boolean click = Math.hypot(x - pressX, y - pressY) < 5, onTable = y >= TOP && y < LOW - 4 && x >= 0 && x < W;
		int slot = carried, count = carriedCount;
		carried = -1;
		if (fromTable) {
			if (click || !onTable) back(slot, Integer.MAX_VALUE);
		} else if (click || onTable) put(slot, single() && !event.hasShiftDown() ? 1 : count);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (!typing() && minecraft.options.keyInventory.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	protected boolean typing() {
		return false;
	}

	// ------------------------------------------------------------------ show

	protected void deny(String key) {
		UiSounds.play(Sounds.DENY, 1, 0.6F);
		if (key != null) tell(word(key));
	}

	protected void tell(Component text) {
		message = text;
		messageSince = Util.getMillis();
	}

	/** A short remark in place of the usual line. */
	protected Component remark(Component usual) {
		return message != null && Util.getMillis() - messageSince < 1800 ? message : usual;
	}

	protected boolean remarking() {
		return message != null && Util.getMillis() - messageSince < 1800;
	}

	protected void shake() {
		shaken = Util.getMillis();
	}

	protected void spark(float x, float y, float vx, float vy, float life, float size, float weight, int color) {
		if (sparks.size() < 500) sparks.add(new Spark(x, y, vx, vy, life, size, weight, color));
	}

	protected void burst(float x, float y, int count, float speed, int... colors) {
		if (EventView.calm()) count /= 4;
		for (int i = 0; i < count; i++) {
			double angle = RANDOM.nextDouble() * Math.PI * 2;
			float v = speed * (0.25F + 0.75F * RANDOM.nextFloat());
			spark(x, y, (float) Math.cos(angle) * v, (float) Math.sin(angle) * v, 0.5F + RANDOM.nextFloat() * 0.9F, 1 + RANDOM.nextInt(3), 90, colors[RANDOM.nextInt(colors.length)]);
		}
	}

	private void sparks() {
		if (sparks.isEmpty()) return;
		d.g.nextStratum();
		sparks.removeIf(s -> s.age >= s.life);
		for (Spark s : sparks) {
			s.age += step;
			s.vy += s.weight * step;
			s.x += s.vx * step;
			s.y += s.vy * step;
			float t = s.age / s.life;
			if (s.x > -4 && s.x < W + 4 && s.y > 0 && s.y < H) d.at(s.x, s.y, s.size * (1 - t * 0.6F), () -> d.rect(0, 0, 1, 1, Style.alpha(s.color, 1 - t * t)));
		}
	}

	/** Shows what came out in the middle of the table, as loud as it deserves. */
	protected void won(ItemStack stack, double stakeValue) {
		double value = values().of(stack);
		prize = stack;
		prizeSince = Util.getMillis();
		greatPrize = value >= 50 && value >= 3 * stakeValue;
		boolean good = value >= stakeValue;
		prizeColor = greatPrize ? 0xFFFFD23D : good ? GREEN : 0xFF7F96A5;
		play(greatPrize ? Sounds.GAMBLE_JACKPOT : good ? Sounds.GAMBLE_WIN : Sounds.GAMBLE_MEH, 1);
		if (good) burst(LEFT + LW / 2, TOP + 56, greatPrize ? 160 : 60, greatPrize ? 190 : 120, prizeColor, 0xFFFFFFFF, GOLD);
	}

	protected boolean presenting() {
		return !prize.isEmpty();
	}

	protected static void play(SoundEvent sound, float pitch) {
		UiSounds.play(sound, pitch, 1);
	}

	private void prize() {
		if (prize.isEmpty()) return;
		float t = (Util.getMillis() - prizeSince) / 1000F, length = greatPrize ? 3 : 2;
		if (t > length) {
			prize = ItemStack.EMPTY;
			return;
		}
		float in = Style.easeBack(t / 0.35F), out = Style.easeInOut((t - length + 0.3F) / 0.3F);
		float cx = LEFT + LW / 2, cy = TOP + 50;
		d.g.nextStratum();
		round(LEFT, TOP, LW, 112, 3, Style.alpha(0xFF0A141B, 0.93F * Math.min(1, t * 6) * (1 - out)));
		if (out >= 1) return;
		if (!EventView.calm()) d.g.enableScissor((int) LEFT, (int) TOP, (int) (LEFT + LW), (int) TOP + 112);
		if (!EventView.calm()) for (int i = 0; i < 12; i++) {
			d.g.pose().pushMatrix();
			d.g.pose().translate(cx, cy);
			d.g.pose().rotate(i * Mth.TWO_PI / 12 + t * 0.7F);
			d.g.fillGradient(-5, -130, 5, -14, Style.alpha(prizeColor, 0), Style.alpha(prizeColor, 0.32F * (1 - out)));
			d.g.pose().popMatrix();
		}
		if (!EventView.calm()) d.g.disableScissor();
		d.g.nextStratum();
		float size = 44 * in * (1 - out) * (1 + 0.04F * Mth.sin(t * 6));
		if (size > 1) d.at(cx, cy - 2, size / 16, () -> d.g.item(prize, -8, -8));
		Component name = Component.literal((prize.getCount() > 1 ? prize.getCount() + "× " : "")).append(prize.getHoverName());
		d.g.nextStratum();
		if (t > 0.15F) {
			d.fittedCentered(name, cx, TOP + 82, 1.4F, LW - 20, Style.alpha(prizeColor, 1 - out));
			d.centered(word("value", number(values().of(prize))), cx, TOP + 97, 0.9F, Style.alpha(GOLD, 1 - out));
		}
	}
}
