package dev.lockout.client.ui.gamble;

import dev.lockout.Sounds;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Panel;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.Casino;
import dev.lockout.market.Goods;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** First the shelf with the six crates, then the reel of the chosen one. */
final class CasesScreen extends GambleScreen {
	private static final float LID = 0.7F, LENGTH = 4.6F, FIELD = 35, MIDDLE = LEFT + LW / 2;
	private static final int LAST = 46;

	private Casino.Crate crate;
	private Casino.Table table;
	private Casino.Table built;
	private List<Row> rows = List.of();
	/** Things on the reel, the prize at place LAST. */
	private final List<ItemStack> reel = new ArrayList<>();
	private float stopAt;
	private int prize = -1;
	private long since;
	private boolean told = true;
	private boolean unlocked;
	private int passed;
	private long waiting = -10000;
	private float hop;
	private double stakeValue;

	CasesScreen() {
		super("gamble_cases");
	}

	@Override
	protected String icon() {
		return "chest";
	}

	private float seconds() {
		return (Util.getMillis() - since) / 1000F;
	}

	@Override
	protected boolean busy() {
		return !told || Util.getMillis() - waiting < 1500;
	}

	@Override
	protected boolean suits(ItemStack stack) {
		return super.suits(stack) && (crate == null ? Casino.CRATES.stream().anyMatch(c -> c.key().equals(Goods.id(stack))) : crate.key().equals(Goods.id(stack)));
	}

	@Override
	protected int room(ItemStack stack) {
		// A key on the shelf leads straight to its crate.
		if (crate == null) Casino.CRATES.stream().filter(c -> c.key().equals(Goods.id(stack))).findFirst().ifPresent(this::choose);
		stake.clear();
		return 1;
	}

	private void choose(Casino.Crate chosen) {
		if (busy()) return;
		crate = chosen;
		stake.clear();
		scroll = 0;
		table = chosen.table(values().all);
		rows = new ArrayList<>();
		// The common things first, the dream at the bottom would never be seen, so it is the other way round.
		for (int i = 0; i < table.prizes().size(); i++) {
			Casino.Prize p = table.prizes().get(i);
			ItemStack stack = Goods.stack(p.item(), p.count());
			rows.add(new Row(stack, stack.getHoverName(), percent(table.chances()[i]), tint(p.value()), Integer.toString(i)));
		}
		prize = -1;
		reel.clear();
		for (int i = 0; i < LAST + 8; i++) reel.add(any());
	}

	private int tint(double value) {
		double times = value / values().all.getOrDefault(crate.key(), 1.0);
		return times >= 10 ? 0xFFFFC23D : times >= 3 ? 0xFFFF6BD6 : times >= 1 ? 0xFF5CB8FF : 0xFF9FB2BE;
	}

	private ItemStack any() {
		// The reel shows the good things more often than they come, like every reel in the world.
		int index = RANDOM.nextInt(3) == 0 ? RANDOM.nextInt(table.prizes().size()) : table.pick(RANDOM.nextDouble());
		Casino.Prize p = table.prizes().get(index);
		return Goods.stack(p.item(), p.count());
	}

	/** The next key goes in by itself as long as there are any. */
	private void reload() {
		if (!stake.isEmpty() || crate == null) return;
		var inventory = minecraft.player.getInventory();
		for (int i = 0; i < 36; i++) if (suits(inventory.getItem(i))) {
			stake.add(new Cell(i, 1, inventory.getItem(i).copy()));
			return;
		}
	}

	private int owned(Casino.Crate c) {
		return minecraft.player.getInventory().countItem(Panel.stack(c.key()).getItem());
	}

	@Override
	protected void answer(String what, CompoundTag tag) {
		waiting = -10000;
		if (!what.equals("gamble_reel") || crate == null) {
			super.answer(what, tag);
			return;
		}
		stakeValue = worth();
		stake.clear();
		prize = tag.getIntOr("index", 0);
		Casino.Prize p = table.prizes().get(prize);
		List<ItemStack> tail = prize >= 0 && reel.size() > LAST ? new ArrayList<>(reel.subList(LAST - 4, LAST + 4)) : List.of();
		reel.clear();
		for (int i = 0; i < LAST + 8; i++) reel.add(i < tail.size() && passed > 0 ? tail.get(i) : any());
		reel.set(LAST, Goods.stack(p.item(), p.count()));
		stopAt = LAST + 0.12F + 0.76F * RANDOM.nextFloat();
		since = Util.getMillis();
		told = false;
		unlocked = false;
		passed = 4;
	}

	@Override
	protected void table() {
		if (built == null && !values().all.isEmpty()) built = Casino.CRATES.getFirst().table(values().all);
		if (crate == null) shelf();
		else reel();
	}

	// ------------------------------------------------------------------ shelf

	private void shelf() {
		board(LEFT, TOP, W - 2 * LEFT, 112);
		label("choose", LEFT + 9, TOP + 7, 200);
		float w = (W - 2 * LEFT - 12) / Casino.CRATES.size();
		for (int i = 0; i < Casino.CRATES.size(); i++) {
			Casino.Crate c = Casino.CRATES.get(i);
			float x = LEFT + 6 + i * w, y = TOP + 19, in = Style.easeBack((age - 0.08F - i * 0.05F) / 0.35F);
			int have = owned(c);
			float o = widget("crate" + i, x + 1, y, w - 2, 88, b -> {
				UiSounds.click();
				choose(c);
				reload();
			});
			round(x + 1, y, w - 2, 88, 3, Style.mix(HOLE, 0xFF1D3444, o));
			d.rect(x + 3, y + 86, w - 6, 2, Style.alpha(c.color(), 0.5F + 0.5F * o));
			if (in > 0.05F) Exhibit.crate(d.g, c.id(), x + w / 2, y + 32 - 3 * o, (w + 2) * in, 28 + (o > 0 ? 24 * o * Mth.sin(age * 2.2F) : 5 * Mth.sin(age * 1.3F + i)), 20, 0.24F * o);
			d.fittedCentered(word("crate." + c.id()), x + w / 2, y + 63, 0.95F, w - 8, c.color());
			d.item(c.key(), x + w / 2 - 9, y + 77, 11);
			d.text(Component.literal("× " + have), x + w / 2, y + 74, 0.9F, have > 0 ? TEXT : GREY);
		}
		board(RIGHT, LOW, RW, 110);
		d.wrapped(word("shelf"), RIGHT + 12, LOW + 14, 1, RW - 24, GREY, false);
		if (remarking()) d.wrapped(remark(Component.empty()), RIGHT + 12, LOW + 80, 1, RW - 24, RED, false);
	}

	// ------------------------------------------------------------------ reel

	private void arrow(String id, String sign, float x, float y, Runnable action) {
		float o = widget(id, x, y, 16, 15, b -> {
			if (busy()) return;
			UiSounds.click();
			action.run();
		});
		round(x, y, 16, 15, 2, Style.mix(HOLE, 0xFF2A475C, o));
		d.centered(Component.literal(sign), x + 8, y + 4, 1, TEXT);
	}

	private void turn(int by) {
		choose(Casino.CRATES.get(Math.floorMod(Casino.CRATES.indexOf(crate) + by, Casino.CRATES.size())));
		reload();
		passed = 0;
	}

	private void reel() {
		float t = told ? prize >= 0 ? 1 : 0 : Math.clamp((seconds() - LID) / LENGTH, 0, 1);
		boolean running = !told;
		board(LEFT, TOP, LW, 112);
		arrow("shelf", "«", LEFT + 6, TOP + 5, () -> crate = null);
		if (crate == null) return;
		arrow("before", "‹", LEFT + 25, TOP + 5, () -> turn(-1));
		arrow("next", "›", LEFT + LW - 22, TOP + 5, () -> turn(1));
		d.fittedCentered(word("crate." + crate.id()), MIDDLE, TOP + 8, 1.15F, 130, crate.color());

		// The strip: slows down for a long time and stops anywhere on the field, not always in the middle.
		float eased = 1 - (float) Math.pow(1 - t, 4), at = prize < 0 ? 4.5F : Mth.lerp(eased, 4.5F, stopAt);
		if (told && prize < 0) at += 0;
		float y = TOP + 23, h = 40;
		round(LEFT + 6, y, LW - 12, h, 2, HOLE);
		d.g.enableScissor((int) LEFT + 7, (int) y, (int) (LEFT + LW - 7), (int) (y + h));
		int first = Math.max(0, (int) at - 4), middle = (int) at;
		hop = Math.max(0, hop - step * 9);
		for (int i = first; i <= Math.min(reel.size() - 1, middle + 4); i++) {
			float x = MIDDLE + (i - at) * FIELD;
			ItemStack stack = reel.get(i);
			int color = tint(values().of(stack));
			boolean on = i == middle && (running || prize >= 0);
			float size = 21 + (on ? 3 + (running ? 3 * hop : 0) : 0);
			d.at(x, y, 1, () -> {
				d.rect(1, 3, FIELD - 2, h - 6, on ? 0xFF20394A : 0xFF14222D);
				d.rect(1, h - 5, FIELD - 2, 2, color);
				d.g.fillGradient(1, (int) h - 19, (int) FIELD - 1, (int) h - 5, Style.alpha(color, 0), Style.alpha(color, 0.3F));
			});
			thing(stack, x + FIELD / 2, y + h / 2 - 1, size);
		}
		d.g.disableScissor();
		d.g.nextStratum();
		// The strip gets darker towards both ends.
		for (int i = 0; i < 24; i++) {
			d.rect(LEFT + 6 + i, y, 1, h, Style.alpha(BOARD, 0.9F * (1 - i / 24F)));
			d.rect(LEFT + LW - 7 - i, y, 1, h, Style.alpha(BOARD, 0.9F * (1 - i / 24F)));
		}
		d.rect(MIDDLE - 0.5F, y - 3, 2, h + 6, GOLD);
		round(MIDDLE - 3, y - 5, 7, 5, 1, GOLD);
		round(MIDDLE - 3, y + h, 7, 5, 1, GOLD);
		if (running) progress(t, middle);

		float ky = TOP + 77;
		ItemStack key = stake.isEmpty() ? ItemStack.EMPTY : stake.getFirst().staked();
		place(0, LEFT + 8, ky, 29, key, key.isEmpty() ? 0 : GREEN);
		if (key.isEmpty() && !running) {
			d.at(LEFT + 22.5F, ky + 14.5F, 1.1F, () -> d.g.item(Panel.stack(crate.key()), -8, -8));
			d.g.nextStratum();
			d.rect(LEFT + 9, ky + 1, 27, 27, Style.alpha(HOLE, 0.7F));
		}
		Component name = Panel.stack(crate.key()).getHoverName();
		boolean can = owned(crate) > 0;
		Component line = running ? word("opening") : remark(!key.isEmpty() ? word("ready") : can ? word("key", name) : word("no_key", name));
		d.fitted(line, LEFT + 43, ky + 11, 1, 118, running ? GOLD : remarking() ? RED : !key.isEmpty() ? GREEN : can ? GREY : RED);
		float open = running ? Style.easeBack(seconds() / LID) : presenting() ? 1 : 0, shiver = running && seconds() < 0.25F ? Mth.sin(age * 70) * 4 : 0;
		if (open > 0) for (int i = 0; i < 5; i++) {
			d.g.pose().pushMatrix();
			d.g.pose().translate(LEFT + LW - 34, ky + 12);
			d.g.pose().rotate((i - 2) * 0.42F + 0.06F * Mth.sin(age * 3 + i));
			d.g.fillGradient(-4, -26, 4, 0, Style.alpha(crate.color(), 0), Style.alpha(crate.color(), 0.5F * Math.min(1, open)));
			d.g.pose().popMatrix();
		}
		Exhibit.crate(d.g, crate.id(), LEFT + LW - 34, ky + 15, 43, 26 + shiver + 6 * Mth.sin(age * 1.4F), 22, Math.max(0, open));

		board(RIGHT, TOP, RW, 112);
		label("contents", RIGHT + 9, TOP + 8, 100);
		String over = list(rows, RIGHT + 6, TOP + 20, RW - 12, 87, told && prize >= 0 ? Integer.toString(prize) : "", null);
		if (over != null) tip(rows.get(Integer.parseInt(over)).icon());

		board(RIGHT, LOW, RW, 110);
		label("price", RIGHT + 10, LOW + 9, 80);
		label("average", RIGHT + 108, LOW + 9, 58);
		d.item(crate.key(), RIGHT + 18, LOW + 29, 16);
		d.fitted(Component.literal("1× ").append(name), RIGHT + 29, LOW + 25, 1, 74, TEXT);
		d.text(Component.literal(number(Math.round(table.average() * 100) / 100.0)), RIGHT + 108, LOW + 25, 1.1F, GOLD);
		d.fitted(word("owned", owned(crate)), RIGHT + 10, LOW + 47, 0.9F, RW - 20, GREY);
		big("open", word(running ? "opening" : "open"), RIGHT + 9, LOW + 68, RW - 18, 32, !key.isEmpty() && !busy(), GREEN, () -> {
			waiting = Util.getMillis();
			send("g_open", crate.id());
		});
	}

	private void progress(float t, int middle) {
		if (!unlocked) {
			unlocked = true;
			play(Sounds.GAMBLE_UNLOCK, 1);
		}
		if (middle != passed) {
			passed = middle;
			hop = 1;
			// Soft and even, only the last few get a little higher.
			int left = LAST - middle;
			UiSounds.play(Sounds.GAMBLE_PLING, left < 8 ? 1 + (8 - left) * 0.045F : 1, left < 8 ? 1 : 0.7F);
			spark(MIDDLE, TOP + 24, (RANDOM.nextFloat() - 0.5F) * 40, -20 - RANDOM.nextFloat() * 20, 0.35F, 1.5F, 120, GOLD);
		}
		// A breath of silence before it is official.
		if (seconds() < LID + LENGTH + 0.25F) return;
		told = true;
		won(reel.get(LAST), stakeValue);
		reload();
	}
}
