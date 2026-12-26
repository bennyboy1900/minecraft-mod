package dev.lockout.client.ui.gamble;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.events.CouncilView;
import dev.lockout.client.events.EventView;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.events.Betting;
import dev.lockout.events.Fortune;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** The betting office: left what somebody risks, items or a piece of oneself, right the question and the own tip. */
public final class BetScreen extends GambleScreen {
	private static final float HIGH = LOW + 110 - TOP;
	private static final int[] DIGITS = {InputConstants.KEY_0, InputConstants.KEY_1, InputConstants.KEY_2, InputConstants.KEY_3, InputConstants.KEY_4, InputConstants.KEY_5, InputConstants.KEY_6, InputConstants.KEY_7, InputConstants.KEY_8, InputConstants.KEY_9};
	private static final int[] PAD = {InputConstants.KEY_NUMPAD0, InputConstants.KEY_NUMPAD1, InputConstants.KEY_NUMPAD2, InputConstants.KEY_NUMPAD3, InputConstants.KEY_NUMPAD4, InputConstants.KEY_NUMPAD5, InputConstants.KEY_NUMPAD6, InputConstants.KEY_NUMPAD7, InputConstants.KEY_NUMPAD8, InputConstants.KEY_NUMPAD9};

	private final int[] stats = new int[Fortune.Stat.values().length];
	private String who = "";
	private int number = -1;
	private boolean typed;
	private boolean placed;
	private boolean passed;
	private boolean shown;
	private long waiting = -10000;
	private int lastSecond = -1;

	private BetScreen() {
		super("betting");
	}

	/** Opens itself and stays until everybody is through. */
	public static void tick(Minecraft client) {
		if (MenuClock.menu("betting") == null || client.player == null || !client.player.isAlive() || client.gui.screen() instanceof BetScreen) return;
		client.gui.setScreen(new BetScreen());
		UiSounds.play(Sounds.GAMBLE_UNLOCK, 1, 0.8F);
	}

	private CompoundTag menu() {
		return MenuClock.menu(event);
	}

	private static MutableComponent bet(String key, Object... args) {
		return CouncilView.bet(key, args);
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
	protected boolean closable() {
		return menu() == null;
	}

	@Override
	protected int remaining() {
		return MenuClock.seconds(menu());
	}

	@Override
	protected String icon() {
		return "gold_nugget";
	}

	@Override
	protected boolean busy() {
		return placed || shown || Util.getMillis() - waiting < 1500;
	}

	@Override
	protected int room(ItemStack stack) {
		return stake.size() < Betting.SLOTS ? stack.getMaxStackSize() : 0;
	}

	@Override
	protected void answer(String what, CompoundTag tag) {
		waiting = -10000;
		super.answer(what, tag);
	}

	private double total() {
		double sum = worth();
		for (Fortune.Stat stat : Fortune.Stat.values()) sum += stat.value * stats[stat.ordinal()];
		return sum;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		CompoundTag menu = menu();
		if (menu == null) return super.keyPressed(event);
		if (busy() || live() == null || live().data().getBooleanOr("who", false)) return true;
		if (event.key() == InputConstants.KEY_BACKSPACE) {
			number = Math.max(0, number) / 10;
			typed = true;
		}
		for (int i = 0; i < 10; i++) if (event.key() == DIGITS[i] || event.key() == PAD[i]) {
			// The first digit replaces the suggestion.
			int next = (typed ? Math.max(0, number) : 0) * 10 + i;
			typed = true;
			if (next <= Betting.HIGHEST) number = next;
			UiSounds.play(Sounds.CHANGE, 1.1F, 0.5F);
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		if (!busy() && mx() > RIGHT && live() != null && !live().data().getBooleanOr("who", false)) move((int) Math.signum(dy));
		return true;
	}

	private void move(int by) {
		number = Math.clamp(number + by, 0, Betting.HIGHEST);
		typed = false;
		UiSounds.play(Sounds.CHANGE, by > 0 ? 1.1F : 0.9F, 0.5F);
	}

	private ItemStack stack(CompoundTag tag) {
		return tag.read("item", ItemStack.CODEC, minecraft.level.registryAccess().createSerializationContext(NbtOps.INSTANCE)).orElse(ItemStack.EMPTY);
	}

	// ------------------------------------------------------------------ table

	@Override
	protected void table() {
		CompoundTag menu = menu();
		EventView.Live l = live();
		if (menu == null || l == null) return;
		boolean now = menu.getBooleanOr("placed", false);
		if (now && !placed) {
			stake.clear();
			play(Sounds.GAMBLE_CASH, 1);
			waiting = -10000;
		}
		if (!now && placed) {
			// Everything is back in the pockets, the parts of oneself as well.
			java.util.Arrays.fill(stats, 0);
			waiting = -10000;
		}
		placed = now;
		if (menu.getBooleanOr("show", false) && !shown) play(l.data().contains("result") ? Sounds.GAMBLE_MEH : Sounds.GAMBLE_WIN, 1);
		shown = menu.getBooleanOr("show", false);
		int second = remaining();
		if (!shown && second != lastSecond && second <= 5 && lastSecond > 0) UiSounds.play(Sounds.TICK, 1 + (5 - second) * 0.1F, 0.6F);
		lastSecond = second;
		if (number < 0) number = menu.getIntOr("suggest", 10);
		stakes(menu);
		question(menu, l.data());
	}

	private void stakes(CompoundTag menu) {
		CompoundTag mine = menu.getCompoundOrEmpty("mine");
		board(LEFT, TOP, LW, 112);
		label("stake", LEFT + 9, TOP + 7, 80);
		double worth = placed ? mine.getDoubleOr("worth", 0) : total();
		d.right(word("value", number(worth)), LEFT + LW - 9, TOP + 7, 0.9F, worth > 0 ? GOLD : GREY);
		ListTag items = mine.getListOrEmpty("items");
		for (int i = 0; i < Betting.SLOTS; i++) {
			ItemStack stack = placed ? i < items.size() ? stack((CompoundTag) items.get(i)) : ItemStack.EMPTY : i < stake.size() ? stake.get(i).staked() : ItemStack.EMPTY;
			place(i, LEFT + 16 + i * 43, TOP + 19, 30, stack, stack.isEmpty() ? 0 : GOLD);
		}
		d.fitted(bet("self"), LEFT + 9, TOP + 55, 0.8F, LW - 18, GREY);
		int[] spare = menu.getIntArray("spare").orElse(new int[stats.length]), set = placed ? mine.getIntArray("stats").orElse(stats) : stats;
		for (Fortune.Stat stat : Fortune.Stat.values()) {
			int i = stat.ordinal(), most = i < spare.length ? spare[i] : 0;
			if (!placed) stats[i] = Math.min(stats[i], most);
			float x = LEFT + 8 + i * 44, y = TOP + 66;
			boolean open = !busy() && most > 0;
			Component name = bet("stat." + stat.id);
			float hot = widget("stat" + i, x, y, 42, 40, b -> {
				if (!open) return;
				int next = Math.clamp(stats[i] + b, 0, most);
				if (next == stats[i]) UiSounds.play(Sounds.DENY, 1, 0.5F);
				else UiSounds.play(b > 0 ? Sounds.GAMBLE_INSERT : Sounds.CHANGE, 1, 0.7F);
				stats[i] = next;
			}, name, bet("stat." + stat.id + ".desc", stat.percent()), word("value", number(stat.value)).withColor(GOLD), most > 0 || placed ? bet("stat.how").withColor(GREY) : bet("stat.none").withColor(RED), bet("stat.risk").withColor(GREY));
			round(x, y, 42, 40, 2, set[i] > 0 ? Style.mix(0xFF4A2A1C, 0xFF6A3C26, hot) : Style.mix(HOLE, 0xFF1D3444, open ? hot : 0));
			d.item(stat.icon, x + 21, y + 11, 15);
			d.fittedCentered(name, x + 21, y + 21, 0.75F, 38, most > 0 || placed ? TEXT : GREY);
			d.fittedCentered(set[i] == 0 ? Component.literal("-") : bet("stat." + stat.id + ".n", set[i] * (stat == Fortune.Stat.HEART ? 1 : stat.percent())), x + 21, y + 30, 0.8F, 38, set[i] > 0 ? GOLD : GREY);
		}
	}

	private void question(CompoundTag menu, CompoundTag data) {
		boolean whom = data.getBooleanOr("who", false);
		board(RIGHT, TOP, RW, HIGH);
		round(RIGHT + 7, TOP + 7, 28, 28, 2, HOLE);
		d.item(data.getStringOr("icon", "gold_nugget"), RIGHT + 21, TOP + 21, 20);
		d.wrapped(CouncilView.question(data), RIGHT + 40, TOP + 8, 0.95F, RW - 46, TEXT, false);
		float y = TOP + 52;
		d.fitted(bet(whom ? "tip_who" : "tip_number"), RIGHT + 9, y, 0.8F, RW - 18, GREY);
		if (whom) people(menu, data, y + 11);
		else number(menu, y + 14);
		seats(menu);
		buttons(whom);
	}

	private void people(CompoundTag menu, CompoundTag data, float y) {
		ListTag people = data.getListOrEmpty("people");
		String mine = placed ? menu.getCompoundOrEmpty("mine").getStringOr("whoId", "") : who;
		float h = Math.min(18, 92F / Math.max(1, people.size()));
		for (int i = 0; i < people.size(); i++) {
			CompoundTag p = (CompoundTag) people.get(i);
			String id = p.getStringOr("id", "");
			float ry = y + i * h;
			float hot = widget("who" + i, RIGHT + 7, ry, RW - 14, h - 1, b -> {
				if (busy()) return;
				who = id;
				UiSounds.click();
			});
			boolean on = id.equals(mine);
			round(RIGHT + 7, ry, RW - 14, h - 1, 2, on ? 0xFF1C4A2C : Style.mix(HOLE, 0xFF22394A, busy() ? 0 : hot));
			int face = (int) Math.min(12, h - 4);
			d.face(id, RIGHT + 11, ry + (h - 1 - face) / 2, face);
			d.fitted(Component.literal(p.getStringOr("name", "")), RIGHT + 28, ry + h / 2 - 4.5F, 1, RW - 44, on ? GREEN : TEXT);
		}
	}

	private void number(CompoundTag menu, float y) {
		int shown = placed ? menu.getCompoundOrEmpty("mine").getIntOr("number", 0) : number;
		round(RIGHT + 37, y, RW - 74, 32, 3, HOLE);
		d.rect(RIGHT + 38, y + 30, RW - 76, 2, GREEN);
		d.centered(Component.literal(Integer.toString(shown)), RIGHT + RW / 2, y + 8, 2.2F, placed ? GREEN : TEXT);
		if (placed) return;
		int[] steps = {-10, -1, 1, 10};
		for (int i = 0; i < 4; i++) {
			int by = steps[i];
			float x = RIGHT + 10 + i * 39.5F;
			float hot = widget("step" + i, x, y + 39, 36, 18, b -> {
				if (!busy()) move(by);
			});
			round(x, y + 39, 36, 18, 2, Style.mix(HOLE, 0xFF22394A, hot));
			d.centered(Component.literal((by > 0 ? "+" : "") + by), x + 18, y + 44, 1, TEXT);
		}
		d.fittedCentered(bet("type"), RIGHT + RW / 2, y + 63, 0.75F, RW - 20, GREY);
	}

	/** What the friends risk is there for all to see, on what is not. */
	private void seats(CompoundTag menu) {
		ListTag seats = menu.getListOrEmpty("seats");
		float y = TOP + 158, step = Math.min(34, (RW - 12F) / Math.max(1, seats.size())), x = RIGHT + RW / 2 - seats.size() * step / 2;
		d.rect(RIGHT + 7, y - 4, RW - 14, 1, EDGE);
		for (var entry : seats) {
			CompoundTag s = (CompoundTag) entry;
			boolean done = s.getBooleanOr("done", false), in = s.contains("worth");
			float cx = x + step / 2;
			if (done) d.rect(cx - 7, y, 14, 14, in ? GREEN : GREY);
			d.face(s.getStringOr("id", ""), cx - 6, y + 1, 12);
			d.fittedCentered(in ? Component.literal(number(s.getDoubleOr("worth", 0))) : Component.literal(done ? "-" : ".".repeat(1 + (int) (Util.getMillis() / 350 % 3))), cx, y + 17, 0.8F, step - 2, in ? GOLD : GREY);
			if (mx() >= cx - 8 && mx() < cx + 8 && my() >= y && my() < y + 24) {
				List<Component> lines = new ArrayList<>(List.of(Component.literal(s.getStringOr("name", ""))));
				if (in) lines.addAll(listing(s));
				d.g.setComponentTooltipForNextFrame(font, lines, d.g.mouseX(), d.g.mouseY());
			}
			x += step;
		}
	}

	private List<Component> listing(CompoundTag bet) {
		List<Component> lines = new ArrayList<>();
		for (var item : bet.getListOrEmpty("items")) {
			ItemStack stack = stack((CompoundTag) item);
			lines.add(Component.literal(stack.getCount() + "× ").append(stack.getHoverName()));
		}
		int[] list = bet.getIntArray("stats").orElse(new int[0]);
		for (Fortune.Stat stat : Fortune.Stat.values()) if (stat.ordinal() < list.length && list[stat.ordinal()] > 0) {
			lines.add(bet("stat." + stat.id).append(" ").append(bet("stat." + stat.id + ".n", list[stat.ordinal()] * (stat == Fortune.Stat.HEART ? 1 : stat.percent()))));
		}
		return lines;
	}

	private void buttons(boolean whom) {
		float y = TOP + HIGH - 42;
		if (placed) {
			d.fittedCentered(bet("waiting"), RIGHT + RW / 2, y - 1, 0.85F, RW - 16, GREY);
			big("back", bet("back"), RIGHT + 9, y + 12, RW - 18, 22, true, GOLD, () -> ClientMatch.send("event", "bet_back", 0));
			return;
		}
		boolean tip = !whom || !who.isEmpty(), enough = total() >= Betting.LEAST;
		Component why = !tip ? bet("need_tip") : !enough ? bet("need_stake", Betting.LEAST) : bet("place");
		if (remarking()) why = remark(why);
		big("place", why, RIGHT + 9, y - 2, RW - 18, 24, tip && enough && !busy(), GREEN, () -> {
			StringBuilder parts = new StringBuilder(whom ? who : Integer.toString(number)).append('/');
			boolean first = true;
			for (int i = 0; i < stats.length; i++) if (stats[i] > 0) {
				parts.append(first ? "" : ",").append(i).append(':').append(stats[i]);
				first = false;
			}
			waiting = Util.getMillis();
			send("bet_place", parts.toString());
		});
		float hot = widget("pass", RIGHT + 40, y + 25, RW - 80, 12, b -> {
			if (busy() || passed) return;
			passed = true;
			UiSounds.click();
			ClientMatch.send("event", "bet_pass", 0);
		});
		d.fittedCentered(bet(passed ? "passed" : "pass"), RIGHT + RW / 2, y + 27, 0.85F, RW - 16, Style.mix(GREY, 0xFFFFFFFF, passed ? 0 : hot));
	}

	// ------------------------------------------------------------------ everybody is in

	@Override
	protected void above() {
		if (!shown || live() == null) return;
		CompoundTag data = live().data();
		d.g.nextStratum();
		round(6, 32, W - 12, H - 38, 3, 0xF50A141B);
		boolean off = data.contains("result");
		d.fittedCentered(bet(off ? "off" : "set"), W / 2, 44, 1.8F, W - 40, off ? RED : GREEN);
		d.fittedCentered(off ? bet("why." + data.getCompoundOrEmpty("result").getStringOr("why", "few")) : CouncilView.question(data), W / 2, 66, 1, W - 40, TEXT);
		if (off) return;
		ListTag bets = data.getListOrEmpty("bets");
		float h = Math.min(26, 168F / Math.max(1, bets.size())), y = 84 + (168 - h * bets.size()) / 2;
		for (var entry : bets) {
			CompoundTag b = (CompoundTag) entry;
			round(40, y, W - 80, h - 3, 2, BOARD);
			float mid = y + (h - 3) / 2;
			d.face(b.getStringOr("id", ""), 46, mid - 7, 14);
			d.fitted(Component.literal(b.getStringOr("name", "")), 66, mid - 4.5F, 1.05F, 84, TEXT);
			d.fitted(bet("tips", CouncilView.tip(b)), 154, mid - 4.5F, 1.05F, 96, GREEN);
			float x = 260;
			for (var item : b.getListOrEmpty("items")) {
				thing(stack((CompoundTag) item), x, mid, 14);
				x += 16;
			}
			int[] list = b.getIntArray("stats").orElse(new int[0]);
			for (Fortune.Stat stat : Fortune.Stat.values()) if (stat.ordinal() < list.length && list[stat.ordinal()] > 0 && x < W - 86) {
				d.item(stat.icon, x, mid, 12);
				d.text(Component.literal("-" + list[stat.ordinal()]), x + 3, mid + 1, 0.75F, RED);
				x += 16;
			}
			d.right(Component.literal(number(b.getDoubleOr("worth", 0))), W - 46, mid - 4.5F, 1.05F, GOLD);
			y += h;
		}
	}
}
