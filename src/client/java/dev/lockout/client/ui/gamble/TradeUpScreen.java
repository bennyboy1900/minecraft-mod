package dev.lockout.client.ui.gamble;

import dev.lockout.Sounds;
import dev.lockout.client.Style;
import dev.lockout.client.events.EventView;
import dev.lockout.client.ui.Panel;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.Casino;
import dev.lockout.events.Gamble;
import dev.lockout.market.Goods;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Five things in, one out. The list of what may come out follows from what is put in. */
final class TradeUpScreen extends GambleScreen {
	private static final float LENGTH = 3.5F, OUT = LEFT + LW - 27, ROW = TOP + 49;

	private Casino.Table table;
	private long built;
	private List<Row> rows = List.of();
	private List<ItemStack> played = List.of();
	private double playedWorth;
	private int index;
	private long since;
	private boolean told = true;
	private int flips;
	private ItemStack shown = ItemStack.EMPTY;
	private long waiting = -10000;

	TradeUpScreen() {
		super("gamble_tradeup");
	}

	@Override
	protected String icon() {
		return "diamond";
	}

	private float seconds() {
		return (Util.getMillis() - since) / 1000F;
	}

	@Override
	protected boolean busy() {
		return !told || Util.getMillis() - waiting < 1500;
	}

	@Override
	protected boolean single() {
		return true;
	}

	@Override
	protected int room(ItemStack stack) {
		return Casino.CONTRACT - stake.size();
	}

	@Override
	protected void answer(String what, CompoundTag tag) {
		waiting = -10000;
		if (!what.equals("gamble_mix") || table == null) {
			super.answer(what, tag);
			return;
		}
		played = staked();
		playedWorth = worth();
		stake.clear();
		index = tag.getIntOr("index", 0);
		since = Util.getMillis();
		told = false;
		flips = 0;
		play(Sounds.GAMBLE_MIX, 1);
	}

	private void build() {
		if (stake.size() < Casino.CONTRACT) {
			table = null;
			rows = List.of();
			built = 0;
			return;
		}
		EventView.Live l = live();
		if (l == null) return;
		long seed = Gamble.seed(staked(), l.data().getIntOr("seed", 0)), key = seed * 31 + Double.hashCode(worth());
		if (key == built && table != null) return;
		built = key;
		scroll = 0;
		// The same sum in the same order as on the server, otherwise the last digit could differ.
		table = Casino.contract(values().pool, staked().stream().mapToDouble(values()::of).sum(), seed);
		rows = new ArrayList<>();
		for (int i = 0; i < table.prizes().size(); i++) {
			Casino.Prize p = table.prizes().get(i);
			ItemStack stack = Goods.stack(p.item(), p.count());
			rows.add(new Row(stack, stack.getHoverName(), percent(table.chances()[i]), p.value() >= worth() ? GOLD : 0xFF9FB2BE, Integer.toString(i)));
		}
	}

	@Override
	protected void table() {
		boolean running = !told;
		if (!running && !busy()) build();
		double worth = running ? playedWorth : worth();
		int count = running ? Casino.CONTRACT : stake.size();
		board(LEFT, TOP, LW, 112);
		label("contract", LEFT + 9, TOP + 8, 140);
		d.right(Component.literal(count + " / " + Casino.CONTRACT), LEFT + LW - 9, TOP + 8, 1, count == Casino.CONTRACT ? GREEN : GREY);
		for (int i = 0; i < Casino.CONTRACT; i++) {
			ItemStack stack = running || i >= stake.size() ? ItemStack.EMPTY : stake.get(i).staked();
			place(i, LEFT + 9 + i * 33, ROW - 15, 30, stack, running || i < stake.size() ? GREEN : 0);
		}
		d.centered(Component.literal("→"), LEFT + 180, ROW - 4, 1.2F, GREY);
		hole(OUT - 17, ROW - 17, 34, 0, running ? GOLD : 0);
		if (!running) d.centered(Component.literal("?"), OUT, ROW - 5, 1.3F, GREY);
		else mix();
		Component line = running ? word("exchanging") : remark(count == Casino.CONTRACT ? word("ready") : word("missing", Casino.CONTRACT - count));
		d.fitted(line, LEFT + 9, TOP + 74, 1, LW - 18, running ? GOLD : remarking() ? RED : count == Casino.CONTRACT ? GREEN : TEXT);
		d.wrapped(word("fill"), LEFT + 9, TOP + 87, 0.85F, LW - 18, GREY, false);

		board(RIGHT, TOP, RW, 112);
		label("rewards", RIGHT + 9, TOP + 8, RW - 18);
		if (rows.isEmpty()) d.centered(Component.literal("?"), RIGHT + RW / 2, TOP + 48, 3, 0xFF2A4150);
		String over = list(rows, RIGHT + 6, TOP + 20, RW - 12, 87, "", null);
		if (over != null) tip(rows.get(Integer.parseInt(over)).icon());

		board(RIGHT, LOW, RW, 110);
		label("stake", RIGHT + 10, LOW + 9, 80);
		label("average", RIGHT + 108, LOW + 9, 58);
		Component value = Component.literal(number(Math.round(worth * 1000) / 1000.0));
		d.text(value, RIGHT + 10, LOW + 22, d.fit(value, 2.4F, 90), TEXT);
		d.text(Component.literal(table == null ? "—" : number(Math.round(table.average() * 100) / 100.0)), RIGHT + 108, LOW + 26, 1.1F, GOLD);
		big("trade", word(running ? "exchanging" : "exchange"), RIGHT + 9, LOW + 68, RW - 18, 32, count == Casino.CONTRACT && !busy(), GREEN, () -> {
			waiting = Util.getMillis();
			send("g_trade", "");
		});
	}

	/** They fly over one after the other, are swallowed, and the answer flickers through until it stays. */
	private void mix() {
		float t = seconds();
		for (int i = 0; i < played.size(); i++) {
			float go = Style.easeInOut((t - 0.1F - i * 0.17F) / 0.55F), x0 = LEFT + 24 + i * 33;
			if (go >= 1) continue;
			float x = Mth.lerp(go, x0, OUT), y = ROW - 34 * Mth.sin(go * (float) Math.PI);
			ItemStack stack = played.get(i);
			d.g.nextStratum();
			d.g.pose().pushMatrix();
			d.g.pose().translate(x, y);
			d.g.pose().rotate(go * Mth.TWO_PI);
			d.g.pose().scale(1.15F * (1 - 0.5F * go * go), 1.15F * (1 - 0.5F * go * go));
			d.g.item(stack, -8, -8);
			d.g.pose().popMatrix();
			if (go > 0 && RANDOM.nextInt(3) == 0) spark(x, y, (RANDOM.nextFloat() - 0.5F) * 20, (RANDOM.nextFloat() - 0.5F) * 20, 0.4F, 1.5F, 30, 0xFF7FE8FF);
		}
		float roll = Math.clamp((t - 1.05F) / (LENGTH - 1.35F), 0, 1);
		if (t > 1.05F) {
			int now = (int) (24 * (1 - Math.pow(1 - roll, 2.6)));
			if (now != flips || shown.isEmpty()) {
				flips = now;
				Casino.Prize p = roll >= 0.97F ? table.prizes().get(index) : table.prizes().get(RANDOM.nextInt(table.prizes().size()));
				shown = Goods.stack(p.item(), p.count());
				UiSounds.play(Sounds.GAMBLE_PLING, 0.9F + 0.35F * roll, 0.9F);
			}
			d.g.nextStratum();
			float shiver = EventView.calm() ? 0 : (1 - roll) * 1.5F * Mth.sin(t * 60);
			thing(shown, OUT + shiver, ROW, 22 + 3 * Mth.sin(t * 9));
		}
		if (t < LENGTH) return;
		told = true;
		shown = ItemStack.EMPTY;
		Casino.Prize p = table.prizes().get(index);
		won(Goods.stack(p.item(), p.count()), playedWorth);
	}
}
