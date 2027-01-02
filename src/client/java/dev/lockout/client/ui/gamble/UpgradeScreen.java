package dev.lockout.client.ui.gamble;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lockout.Sounds;
import dev.lockout.client.Style;
import dev.lockout.client.events.EventView;
import dev.lockout.client.ui.Panel;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.Casino;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Left the stake, right the target, between them a wheel whose green part is exactly as wide as the chance. */
final class UpgradeScreen extends GambleScreen {
	private static final float LENGTH = 4.3F, CX = LEFT + LW / 2, CY = TOP + 55;
	private static final int TURNS = 6;
	private static String target = "netherite_ingot";
	/** How many of it somebody wants. */
	private static int amount = 1;

	private String query = "";
	private List<Row> rows = List.of();
	private String rowsFor;
	/** The game that is running or was just decided. */
	private CompoundTag spin;
	private long since;
	private ItemStack played = ItemStack.EMPTY;
	private double playedWorth;
	private int notch;
	private boolean told;
	private long waiting = -10000;

	UpgradeScreen() {
		super("gamble_upgrade");
	}

	@Override
	protected String icon() {
		return "netherite_sword";
	}

	@Override
	protected boolean typing() {
		return true;
	}

	/** The game only hands over letters while somebody has asked for them. Asking again does no harm. */
	@Override
	public void tick() {
		super.tick();
		minecraft.textInputManager().startTextInput(this);
	}

	@Override
	public void removed() {
		minecraft.textInputManager().stopTextInput(this);
		super.removed();
	}

	private float seconds() {
		return (Util.getMillis() - since) / 1000F;
	}

	private boolean spinning() {
		return spin != null && !told;
	}

	@Override
	protected boolean busy() {
		return spinning() || Util.getMillis() - waiting < 1500;
	}

	@Override
	protected int room(ItemStack stack) {
		if (!stake.isEmpty() && !ItemStack.isSameItemSameComponents(stake.getFirst().stack(), stack)) stake.clear();
		return stack.getMaxStackSize() - stake.stream().mapToInt(Cell::count).sum();
	}

	@Override
	protected void answer(String what, CompoundTag tag) {
		waiting = -10000;
		if (!what.equals("gamble_spin")) {
			super.answer(what, tag);
			return;
		}
		played = stack();
		playedWorth = worth();
		stake.clear();
		spin = tag;
		since = Util.getMillis();
		told = false;
		notch = 0;
	}

	private ItemStack stack() {
		return stake.isEmpty() ? ItemStack.EMPTY : stake.getFirst().stack().copyWithCount(stake.stream().mapToInt(Cell::count).sum());
	}

	@Override
	protected void table() {
		boolean spinning = spinning(), after = spin != null && told && seconds() < LENGTH + 1.6F;
		// A new stake is worth more than looking at the last game.
		if (spin != null && told && (!after || !stake.isEmpty())) {
			spin = null;
			after = false;
		}
		double worth = spin != null ? playedWorth : worth(), price = values().all.getOrDefault(target, 0.0) * amount, chance = spin != null ? spin.getDoubleOr("chance", 0) : Casino.chance(worth, price);
		boolean won = spin != null && spin.getDoubleOr("roll", 1) < chance;

		// Nobody wants to swap four ingots for a chance at one.
		boolean cheap = spin == null && worth > price;

		board(LEFT, TOP, LW, 112);
		label("stake", LEFT + 9, TOP + 8, 60);
		Component goal = word("target");
		d.right(goal, LEFT + LW - 9, TOP + 8, 0.9F, GREY);
		ItemStack shown = spin != null ? played : stack();
		place(0, LEFT + 14, TOP + 34, 38, shown, shown.isEmpty() ? 0 : GREEN);
		d.centered(Component.literal(number(worth)), LEFT + 33, TOP + 78, 1, worth > 0 ? TEXT : GREY);
		ItemStack prize = Panel.stack(target).copyWithCount(amount);
		// Like the stake on the other side: a click takes some of it away again.
		float hot = widget("target", LEFT + LW - 52, TOP + 34, 38, 38, b -> want(-step()));
		hole(LEFT + LW - 52, TOP + 34, 38, hot, GOLD);
		if (hot("target")) {
			if (amount > 1) tip(prize, word("less"));
			else tip(prize);
		}
		thing(prize, LEFT + LW - 33, TOP + 53, 24 * (after && won ? 1.2F : 1));
		d.centered(Component.literal(number(price)), LEFT + LW - 33, TOP + 78, 1, TEXT);
		wheel((float) chance, spinning, after, won);

		Component line = spinning ? word("spinning") : after ? won ? word("won") : word(spin.getDoubleOr("roll", 1) < chance + 0.03 ? "close" : "lost") : remark(worth <= 0 ? word("drop") : cheap ? word(amount < Casino.MOST ? "too_few" : "hopeless") : word("ready"));
		int color = spinning ? GOLD : after ? won ? GREEN : RED : remarking() ? RED : worth <= 0 ? GREY : cheap ? RED : GREEN;
		d.fittedCentered(line, CX, TOP + 99, 1, LW - 20, color);

		board(RIGHT, TOP, RW, 112);
		search();
		if (!busy()) refresh(worth);
		if (rows.isEmpty()) d.centered(word("nothing"), RIGHT + RW / 2, TOP + 62, 0.9F, GREY);
		String over = list(rows, RIGHT + 6, TOP + 27, RW - 12, 79, target, id -> {
			if (id.equals(target)) want(step());
			else if (!busy()) {
				target = id;
				amount = 1;
			}
		});
		if (over != null) {
			if (over.equals(target)) tip(Panel.stack(over).copyWithCount(amount), word("more"));
			else tip(Panel.stack(over));
		}

		board(RIGHT, LOW, RW, 110);
		label("chance", RIGHT + 10, LOW + 9, 80);
		label("payout", RIGHT + 112, LOW + 9, 54);
		Component odds = Component.literal(percent(chance));
		d.text(odds, RIGHT + 10, LOW + 22, d.fit(odds, 2.6F, 96), chance > 0 ? GREEN : GREY);
		d.text(Component.literal(worth > 0 ? "×" + number(Math.round(price / worth * 100) / 100.0) : "—"), RIGHT + 112, LOW + 26, 1.1F, GOLD);
		big("go", word(spinning ? "spinning" : "upgrade"), RIGHT + 9, LOW + 68, RW - 18, 32, worth() > 0 && !cheap && !busy(), GREEN, () -> {
			waiting = Util.getMillis();
			send("g_up", amount + "*" + target);
		});
	}

	/** Like on the picture everybody knows: the green part starts at the top and runs clockwise. */
	private void wheel(float chance, boolean spinning, boolean after, boolean won) {
		float t = spinning || after ? Math.min(1, seconds() / LENGTH) : 0;
		float eased = 1 - (float) Math.pow(1 - t, 3.6), angle = spin == null ? 0 : (float) ((TURNS + spin.getDoubleOr("roll", 0)) * eased);
		if (spinning) {
			// Every notch clicks, faster at first, then slower and slower.
			int now = (int) (angle * 26);
			if (now != notch) play(Sounds.GAMBLE_TICK, 0.75F + 0.5F * (1 - t));
			notch = now;
			if (seconds() >= LENGTH) {
				told = true;
				if (won) won(Panel.stack(spin.getStringOr("target", target)).copyWithCount(spin.getIntOr("amount", 1)), playedWorth);
				else {
					play(Sounds.GAMBLE_LOSE, 1);
					shake();
					burst(LEFT + 33, TOP + 53, 40, 70, 0xFF6B7A84, 0xFF3C4A54, RED);
				}
			}
		}
		if (after && !won) played = ItemStack.EMPTY;
		int parts = 120;
		float glow = after && won ? 0.5F + 0.5F * Mth.sin(age * 14) : 0;
		d.g.pose().pushMatrix();
		d.g.pose().translate(CX, CY);
		for (int i = 0; i < parts; i++) {
			float at = (i + 0.5F) / parts;
			int color = at < chance ? Style.mix(GREEN, 0xFFFFFFFF, glow) : after && !won ? 0xFF321A20 : HOLE;
			d.g.pose().pushMatrix();
			d.g.pose().rotate(at * Mth.TWO_PI);
			d.g.pose().translate(0, -37);
			d.g.pose().scale(0.1F, 0.1F);
			d.g.fill(-11, -42, 11, 42, color);
			d.g.pose().popMatrix();
		}
		// A sharp end of the green part, whatever the parts of the ring say.
		float edge = Math.max(0.002F, chance);
		if (chance > 0) {
			int half = Math.max(1, Math.round(Math.min(11, chance * Mth.TWO_PI * 370 / 2)));
			d.g.pose().pushMatrix();
			d.g.pose().rotate((edge - half / (Mth.TWO_PI * 370)) * Mth.TWO_PI);
			d.g.pose().translate(0, -37);
			d.g.pose().scale(0.1F, 0.1F);
			d.g.fill(-half, -42, half, 42, Style.mix(GREEN, 0xFFFFFFFF, glow));
			d.g.pose().popMatrix();
		}
		d.g.pose().rotate(angle * Mth.TWO_PI);
		d.g.pose().scale(0.1F, 0.1F);
		int needle = after ? won ? GREEN : RED : 0xFFFFFFFF;
		d.g.fill(-12, -430, 12, -230, 0xFF000000);
		d.g.fill(-8, -426, 8, -234, needle);
		d.g.pose().popMatrix();
		Component odds = Component.literal(percent(chance));
		d.centered(odds, CX, CY - 4, 1, TEXT);
	}

	// ------------------------------------------------------------------ target

	private int step() {
		return minecraft.hasShiftDown() ? 10 : 1;
	}

	private void want(int more) {
		int wanted = Math.clamp(amount + more, 1, Casino.MOST);
		if (busy() || wanted == amount) {
			deny(null);
			return;
		}
		amount = wanted;
		UiSounds.play(more > 0 ? Sounds.GAMBLE_INSERT : Sounds.CHANGE, 0.95F, 0.7F);
	}

	private void search() {
		round(RIGHT + 6, TOP + 6, RW - 12, 17, 2, HOLE);
		boolean blink = Util.getMillis() / 500 % 2 == 0;
		if (query.isEmpty()) d.text(word("search"), RIGHT + 12, TOP + 11, 0.95F, GREY);
		d.text(Component.literal(query + (blink ? "_" : "")), RIGHT + 12, TOP + 11, 0.95F, TEXT);
		if (query.isEmpty()) return;
		float o = widget("clear", RIGHT + RW - 21, TOP + 7, 14, 15, b -> type(""));
		d.centered(Component.literal("✕"), RIGHT + RW - 14, TOP + 11, 0.9F, Style.mix(GREY, 0xFFFFFFFF, o));
	}

	private void type(String text) {
		query = text;
		scroll = 0;
	}

	private void refresh(double worth) {
		String key = query + "|" + Math.round(worth * 1000) + "|" + amount + "*" + target;
		if (key.equals(rowsFor)) return;
		rowsFor = key;
		String wanted = query.toLowerCase(Locale.ROOT).strip();
		List<Row> list = new ArrayList<>(), cheaper = new ArrayList<>();
		// The pool is sorted by value, so the best chance comes first.
		for (Casino.Good good : values().pool) {
			boolean several = wanted.isEmpty() && good.value() < worth * 1.02;
			if (several && good.value() * Casino.MOST < worth * 1.02) continue;
			ItemStack stack = Panel.stack(good.id());
			if (!wanted.isEmpty() && !stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(wanted) && !good.id().contains(wanted.replace(' ', '_'))) continue;
			int count = good.id().equals(target) ? amount : 1;
			double value = good.value() * count;
			(several ? cheaper : list).add(new Row(stack.copyWithCount(count), stack.getHoverName(), worth > 0 ? percent(Casino.chance(worth, value)) : number(value), worth > 0 ? GREEN : GOLD, good.id()));
		}
		// Without a stake there are no chances yet, then the good things are what one wants to see.
		if (worth <= 0) java.util.Collections.reverse(list);
		// What only pays off in numbers comes last, the dearest of it first.
		list.addAll(cheaper.reversed());
		rows = list;
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (query.length() < 24 && event.isAllowedChatCharacter()) type(query + event.codepointAsString());
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_BACKSPACE) {
			if (!query.isEmpty()) type(query.substring(0, query.length() - 1));
			return true;
		}
		return super.keyPressed(event);
	}
}
