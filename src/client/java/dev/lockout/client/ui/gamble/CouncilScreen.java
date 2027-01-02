package dev.lockout.client.ui.gamble;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.events.CouncilView;
import dev.lockout.client.events.EventView;
import dev.lockout.client.ui.BaseScreen;
import dev.lockout.client.ui.Panel;
import dev.lockout.client.ui.UiSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** Three cards on a red table. One is chosen, for a new rule or for something that nobody may do any more. */
public final class CouncilScreen extends BaseScreen {
	private static final int BACK = 0xFF1D0B0F, BOARD = 0xFF31141A, HOLE = 0xFF140709, EDGE = 0xFF5A222D, RED = 0xFFFF3F53, GREEN = 0xFF63E07A, GREY = 0xFFB08A90, TEXT = 0xFFFBEDED;
	private static final float W = 436, H = 236, CARD_W = 132, CARD_H = 128, TOP = 52;
	private static final int[] KEYS = {InputConstants.KEY_1, InputConstants.KEY_2, InputConstants.KEY_3}, PAD = {InputConstants.KEY_NUMPAD1, InputConstants.KEY_NUMPAD2, InputConstants.KEY_NUMPAD3};

	private final String event;
	private float scale = 1, left, top;
	private int lastSecond = -1;
	private boolean shown;
	private long shownAt;
	/** So that a click is visible before the server has answered. */
	private int clicked = -1;

	private CouncilScreen(String event) {
		super(Component.translatable("event.lockout." + event));
		this.event = event;
	}

	private static String open() {
		for (String id : new String[]{"rule_vote", "bans"}) if (MenuClock.menu(id) != null) return id;
		return null;
	}

	/** Opens itself and stays until everybody has decided. */
	public static void tick(Minecraft client) {
		String event = open();
		if (event == null || client.player == null || !client.player.isAlive() || client.gui.screen() instanceof CouncilScreen) return;
		client.gui.setScreen(new CouncilScreen(event));
		UiSounds.play(Sounds.GAMBLE_UNLOCK, 0.8F, 0.8F);
	}

	private CompoundTag menu() {
		return MenuClock.menu(event);
	}

	@Override
	public void tick() {
		if (menu() == null || minecraft.player == null || !minecraft.player.isAlive()) onClose();
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return menu() == null;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		CompoundTag menu = menu();
		if (menu == null) return super.keyPressed(event);
		for (int i = 0; i < KEYS.length; i++) if (event.key() == KEYS[i] || event.key() == PAD[i]) choose(menu, i);
		return true;
	}

	private void choose(CompoundTag menu, int index) {
		if (menu.getBooleanOr("show", false) || index >= menu.getListOrEmpty("cards").size() || index == choice(menu)) return;
		clicked = index;
		UiSounds.play(Sounds.GAMBLE_INSERT, 0.9F + 0.1F * index, 0.8F);
		ClientMatch.send("event", "vote", index);
	}

	private int choice(CompoundTag menu) {
		int known = menu.getIntOr("choice", -1);
		return clicked >= 0 && !menu.getBooleanOr("show", false) ? clicked : known;
	}

	private MutableComponent word(String key, Object... args) {
		return Component.translatable("event.lockout." + event + "." + key, args);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		graphics.fill(0, 0, width, height, Style.alpha(0xA0140407, Style.easeOut(age * 5)));
	}

	@Override
	protected void draw() {
		CompoundTag menu = menu();
		if (menu == null) return;
		scale = Math.min(Math.min(width / (W + 8), height / (H + 6)), 2);
		left = (width - W * scale) / 2;
		top = (height - H * scale) / 2;
		float in = EventView.calm() ? 1 : Style.easeBack(age / 0.3F);
		d.at(width / 2F, height / 2F, Math.max(0.05F, in), () -> d.at(-W * scale / 2, -H * scale / 2, scale, () -> content(menu)));
	}

	private float area(String id, float x, float y, float w, float h, Panel.Click action) {
		return widget(id, left + x * scale, top + y * scale, w * scale, h * scale, action);
	}

	private void content(CompoundTag menu) {
		boolean show = menu.getBooleanOr("show", false), rules = event.equals("rule_vote");
		if (show && !shown) {
			shownAt = Util.getMillis();
			UiSounds.play(rules ? Sounds.GAMBLE_WIN : Sounds.GAMBLE_BOOM, rules ? 1 : 1.3F, 0.7F);
		}
		shown = show;
		d.round(-3, -3, W + 6, H + 6, 4, 0xFF0B0305);
		d.round(-2, -2, W + 4, H + 4, 4, EDGE);
		d.round(0, 0, W, H, 3, BACK);
		float tab = d.font.width(title) * 1.2F;
		d.round(7, 4, 34 + tab, 22, 2, BOARD);
		d.item(rules ? "writable_book" : "barrier", 20, 15, 16);
		d.text(title, 33, 10.5F, 1.2F, TEXT);
		d.rect(10, 25, 28 + tab, 2, RED);
		d.rect(0, 28, W, 1, EDGE);
		if (menu.getIntOr("rounds", 1) > 1) d.text(Component.translatable("event.lockout.rule_vote.round", menu.getIntOr("round", 1), menu.getIntOr("rounds", 1)), 48 + tab, 12, 0.9F, GREY);
		if (!show) {
			int seconds = MenuClock.seconds(menu);
			if (seconds != lastSecond && seconds <= 5 && lastSecond > 0) UiSounds.play(Sounds.TICK, 1 + (5 - seconds) * 0.1F, 0.6F);
			lastSecond = seconds;
			d.item("clock", W - 42, 15, 12);
			d.text(Component.literal(Style.time(seconds * 20)), W - 32, 11, 1, seconds <= 5 ? RED : GREY);
		}
		if (show && !rules) {
			bans();
			return;
		}
		float t = show ? EventView.calm() ? 1 : Style.easeInOut((Util.getMillis() - shownAt) / 450F) : 0;
		int waiting = show || choice(menu) < 0 ? 0 : (int) menu.getListOrEmpty("seats").stream().filter(s -> !((CompoundTag) s).getBooleanOr("done", false)).count();
		d.fittedCentered(show ? word("applies") : waiting > 0 ? word("waiting", waiting) : word("question"), W / 2, 35, 1.2F, W - 30, show ? RED : waiting > 0 ? GREY : TEXT);
		ListTag cards = menu.getListOrEmpty("cards");
		int choice = choice(menu), winner = menu.getIntOr("winner", -1);
		float gap = (W - 20 - 3 * CARD_W) / 2;
		// The winner comes last, so that it lies on top.
		for (int pass = 0; pass < 2; pass++) for (int i = 0; i < cards.size(); i++) {
			boolean won = show && i == winner;
			if (won != (pass == 1)) continue;
			float x = 10 + i * (CARD_W + gap);
			if (won) x = Mth.lerp(t, x, W / 2 - CARD_W / 2);
			if (show && !won && t > 0.95F) continue;
			card(menu, (CompoundTag) cards.get(i), i, x, won ? t : 0, show && !won ? 1 - t : 1, choice == i, show);
		}
		seats(menu, show);
	}

	private void card(CompoundTag menu, CompoundTag card, int index, float x, float grown, float alpha, boolean on, boolean show) {
		String id = card.getStringOr("rule", "");
		float hot = show ? grown : area("card" + index, x, TOP, CARD_W, CARD_H, b -> choose(menu, index)), lift = 2.5F * hot;
		float y = TOP - lift;
		if (on || hot > 0) d.round(x - 2, y - 2, CARD_W + 4, CARD_H + 4, 4, Style.alpha(RED, (on ? 1 : 0.55F * hot) * alpha));
		d.round(x, y, CARD_W, CARD_H, 3, Style.alpha(Style.mix(BOARD, 0xFF54202B, Math.max(hot, on ? 0.7F : 0)), alpha));
		if (alpha < 0.4F) return;
		d.round(x + 6, y + 6, 14, 14, 2, on ? RED : HOLE);
		d.centered(Component.literal(Integer.toString(index + 1)), x + 13.5F, y + 9.5F, 1, TEXT);
		float cx = x + CARD_W / 2;
		d.round(cx - 22, y + 10, 44, 44, 3, HOLE);
		d.item(card.getStringOr("icon", "barrier"), cx, y + 32, 30 + 4 * hot);
		if (event.equals("bans")) d.at(cx + 13, y + 45, 1, () -> d.item("barrier", 0, 0, 13));
		d.fittedCentered(CouncilView.name(event, id), cx, y + 61, 1.15F, CARD_W - 12, TEXT);
		d.wrapped(CouncilView.text(event, id), cx, y + 76, 0.8F, CARD_W - 16, GREY, true);
		if (card.contains("level")) {
			level(card.getIntOr("level", 1), cx, y + CARD_H - 13);
			return;
		}
		ListTag voters = card.getListOrEmpty("voters");
		float size = Math.min(13, (CARD_W - 16) / Math.max(1F, voters.size())), from = cx - voters.size() * size / 2;
		for (int i = 0; i < voters.size(); i++) d.face(voters.get(i).asString().orElse(""), from + i * size, y + CARD_H - 19, 11);
	}

	/** One to three fireballs and a word for how bad it gets. */
	private void level(int level, float cx, float y) {
		Component name = word("level" + level);
		float w = level * 9 + 3 + d.font.width(name) * 0.8F, x = cx - w / 2;
		for (int i = 0; i < level; i++) d.item("fire_charge", x + 4 + i * 9, y + 2, 10);
		d.text(name, x + level * 9 + 3, y - 0.5F, 0.8F, level == 1 ? 0xFFFFC23D : level == 2 ? 0xFFFF8A3D : RED);
	}

	/** Who still has to think. */
	private void seats(CompoundTag menu, boolean show) {
		ListTag seats = menu.getListOrEmpty("seats");
		d.round(10, 190, W - 20, 36, 3, BOARD);
		float step = Math.min(58, (W - 40F) / Math.max(1, seats.size())), x = W / 2 - seats.size() * step / 2;
		for (var entry : seats) {
			CompoundTag s = (CompoundTag) entry;
			boolean done = s.getBooleanOr("done", false);
			float cx = x + step / 2;
			if (done) d.rect(cx - 8, 193, 16, 16, GREEN);
			d.face(s.getStringOr("id", ""), cx - 7, 194, 14);
			if (!done && !show) d.centered(Component.literal(".".repeat(1 + (int) (Util.getMillis() / 350 % 3))), cx + 13, 197, 1, GREY);
			d.fittedCentered(Component.literal(s.getStringOr("name", "")), cx, 212, 0.75F, step - 4, done ? TEXT : GREY);
			x += step;
		}
	}

	/** Everything that is forbidden from now on, one after the other. */
	private void bans() {
		EventView.Live l = EventView.get(event);
		if (l == null) return;
		ListTag bans = new ListTag();
		for (var b : l.data().getListOrEmpty("bans")) if (((CompoundTag) b).getBooleanOr("fresh", false)) bans.add(b.copy());
		d.fittedCentered(word("applies"), W / 2, 36, 1.4F, W - 30, RED);
		int columns = bans.size() > 4 ? 2 : 1, lines = (bans.size() + columns - 1) / columns;
		float w = columns == 1 ? 260 : 203, h = Math.min(38, 172F / Math.max(1, lines)), x0 = W / 2 - (columns * w + (columns - 1) * 10) / 2;
		float y0 = 54 + (172 - lines * h) / 2;
		for (int i = 0; i < bans.size(); i++) {
			float t = EventView.calm() ? 1 : Style.easeBack((Util.getMillis() - shownAt - i * 450) / 260F);
			if (Util.getMillis() - shownAt < i * 450 && !EventView.calm()) continue;
			CompoundTag b = (CompoundTag) bans.get(i);
			float x = x0 + i % columns * (w + 10), y = y0 + i / columns * h, high = h - 4;
			d.at(x + w / 2, y + high / 2, Math.max(0.05F, t), () -> {
				d.round(-w / 2, -high / 2, w, high, 3, BOARD);
				d.rect(-w / 2, -high / 2 + 3, 2, high - 6, RED);
				d.item(b.getStringOr("icon", "barrier"), -w / 2 + 19, 0, Math.min(22, high - 6));
				d.item("barrier", -w / 2 + 27, high / 2 - 9, 10);
				d.fitted(CouncilView.name(event, b.getStringOr("rule", "")), -w / 2 + 37, -10, 1.1F, w - 80, TEXT);
				d.fitted(CouncilView.by(b), -w / 2 + 37, 3, 0.8F, w - 80, GREY);
				for (int k = 0; k < b.getIntOr("level", 1); k++) d.item("fire_charge", w / 2 - 12 - k * 10, 0, 11);
			});
		}
	}
}
