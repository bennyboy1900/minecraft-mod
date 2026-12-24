package dev.lockout.client.ui.gamble;

import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.events.EventView;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.Casino;
import dev.lockout.events.Gamble;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The rocket everybody at the table watches. The longer it flies, the more the things on board are worth, until they are gone. */
final class CrashScreen extends GambleScreen {
	private static final ItemStack ROCKET = new ItemStack(Items.FIREWORK_ROCKET);
	private static final float GX = LEFT + 6, GY = TOP + 6, GW = LW - 12, GH = 88;
	private static final int SLOTS = 5;

	private record Aboard(ItemStack stack, List<String> coins) {
	}

	private CompoundTag read;
	private List<Aboard> mine = List.of();
	private String phase = "";
	private int climbed;
	private double outAt;
	private List<ItemStack> got = List.of();
	private float away;
	private final float[][] stars = new float[46][3];
	private long asked;

	CrashScreen() {
		super("gamble_crash");
		for (float[] star : stars) {
			star[0] = RANDOM.nextFloat();
			star[1] = RANDOM.nextFloat();
			star[2] = 0.3F + 0.7F * RANDOM.nextFloat();
		}
	}

	@Override
	protected String icon() {
		return "firework_rocket";
	}

	@Override
	protected boolean busy() {
		return net.minecraft.util.Util.getMillis() - asked < 600;
	}

	@Override
	protected int room(ItemStack stack) {
		boolean known = stake.stream().anyMatch(c -> ItemStack.isSameItemSameComponents(c.stack(), stack));
		return stake.size() < SLOTS || known ? stack.getMaxStackSize() : 0;
	}

	private CompoundTag data() {
		EventView.Live l = live();
		return l == null || !l.started() ? new CompoundTag() : l.data();
	}

	/** Ticks since the begin of the phase, or below 0 until the launch. */
	private static float since(EventView.Live l) {
		return l == null ? 0 : EventView.now() - l.begin() - l.data().getIntOr("at", 0);
	}

	private static double height(EventView.Live l) {
		return Math.min(50, Casino.multiplier(since(l)));
	}

	private static CompoundTag seat(CompoundTag data) {
		String me = Minecraft.getInstance().player.getUUID().toString();
		for (var t : data.getListOrEmpty("seats")) if (((CompoundTag) t).getStringOr("id", "").equals(me)) return (CompoundTag) t;
		return null;
	}

	private static String times(double x) {
		return String.format(Locale.ROOT, "%.2f", x);
	}

	private ItemStack stack(CompoundTag t) {
		return t.read("item", ItemStack.CODEC, minecraft.level.registryAccess().createSerializationContext(NbtOps.INSTANCE)).orElse(ItemStack.EMPTY);
	}

	private void read(CompoundTag data) {
		if (data == read) return;
		read = data;
		List<Aboard> list = new ArrayList<>();
		for (var entry : data.getListOrEmpty("mine")) {
			CompoundTag t = (CompoundTag) entry;
			list.add(new Aboard(stack(t), t.getListOrEmpty("coins").stream().map(c -> c.asString().orElse("")).toList()));
		}
		mine = list;
	}

	@Override
	protected void answer(String what, CompoundTag tag) {
		asked = 0;
		if (!what.equals("gamble_out")) {
			super.answer(what, tag);
			return;
		}
		outAt = tag.getDoubleOr("x", 1);
		got = tag.getListOrEmpty("items").stream().map(t -> stack((CompoundTag) t)).toList();
		play(Sounds.GAMBLE_CASH, 1);
		if (outAt >= 5) play(Sounds.GAMBLE_JACKPOT, 1);
		burst(RIGHT + RW / 2, LOW + 84, outAt >= 3 ? 110 : 50, 140, GOLD, GREEN, 0xFFFFFFFF);
	}

	private void sendStake(String what) {
		asked = net.minecraft.util.Util.getMillis();
		send(what, "");
	}

	private void ask(String what) {
		asked = net.minecraft.util.Util.getMillis();
		ClientMatch.send("event", what, Gamble.check(List.of()));
	}

	@Override
	protected void table() {
		EventView.Live l = live();
		CompoundTag data = data();
		read(data);
		String now = data.getStringOr("phase", "wait");
		CompoundTag seat = seat(data);
		boolean fly = now.equals("fly"), boom = now.equals("boom"), later = seat != null && seat.getBooleanOr("later", false), out = seat != null && seat.getDoubleOr("out", 0) > 0,
				aboard = seat != null && !later && !out;
		double x = fly ? height(l) : boom ? data.getDoubleOr("x", 1) : 1;
		if (!now.equals(phase)) {
			boolean first = phase.isEmpty();
			phase = now;
			if (!first) turned(data, aboard, x);
		}
		graph(l, data, now, x);
		Component line = switch (now) {
			case "count" -> word("start_in", Math.max(0, (int) Math.ceil(-since(l) / 20)));
			case "fly" -> later ? word("next_flight") : out ? word("out_at", times(seat.getDoubleOr("out", 1))) : word("players", crew(data));
			case "boom" -> data.getBooleanOr("gone", false) ? word("gone", times(x)) : out ? word("out_at", times(seat.getDoubleOr("out", 1))) : later ? word("next_flight") : word("crashed");
			default -> word(data.getBooleanOr("closed", false) ? "over" : "wait");
		};
		d.fitted(remark(line), LEFT + 9, TOP + 99, 1, LW - 18, remarking() ? RED : out ? GREEN : boom && !data.getBooleanOr("gone", false) ? RED : TEXT);
		stakes(data, x, fly, aboard, out);
		controls(data, now, x, seat, aboard, later, out);
	}

	private static int crew(CompoundTag data) {
		return (int) data.getListOrEmpty("seats").stream().filter(t -> !((CompoundTag) t).getBooleanOr("later", false)).count();
	}

	private void turned(CompoundTag data, boolean aboard, double x) {
		switch (phase) {
			case "fly" -> {
				play(Sounds.GAMBLE_LAUNCH, 1);
				climbed = 0;
				got = List.of();
				for (int i = 0; i < 40; i++) spark(GX + 22 + RANDOM.nextFloat() * 8, GY + GH - 8, (RANDOM.nextFloat() - 0.5F) * 110, -RANDOM.nextFloat() * 25, 0.8F, 3, 10, 0xFFB9C4CC);
			}
			case "boom" -> {
				away = 0;
				if (data.getBooleanOr("gone", false)) return;
				float[] tip = tip(x, Math.log(Math.max(1, x)) / 0.0075);
				play(Sounds.GAMBLE_BOOM, 1);
				burst(tip[0], tip[1], 170, 170, 0xFFFF5A36, 0xFFFFB02E, 0xFFFFF0B0, 0xFFD8232A, 0xFFFFFFFF);
				if (aboard) shake();
			}
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ flight

	private static double wide(double ticks) {
		return Math.max(150, ticks * 1.22);
	}

	private static double high(double x) {
		return Math.max(2, 1 + (x - 1) * 1.45);
	}

	/** Where the rocket is on the screen, and which way it points. */
	private float[] tip(double x, double ticks) {
		return point(ticks, wide(ticks), high(x));
	}

	private float[] point(double ticks, double wide, double high) {
		double y = (Math.exp(0.0075 * ticks) - 1) / (high - 1);
		return new float[]{(float) (GX + 26 + ticks / wide * (GW - 44)), (float) (GY + GH - 14 - y * (GH - 34))};
	}

	private void graph(EventView.Live l, CompoundTag data, String now, double x) {
		boolean fly = now.equals("fly"), boom = now.equals("boom"), gone = boom && data.getBooleanOr("gone", false);
		double ticks = fly ? Math.max(0, since(l)) : boom ? Math.log(Math.max(1, x)) / 0.0075 : 0;
		board(LEFT, TOP, LW, 112);
		round(GX, GY, GW, GH, 2, HOLE);
		float up = Math.min(1, (float) Math.log(Math.max(1, x)) / 2.6F);
		// The higher, the darker: from the evening sky into space.
		d.g.fillGradient((int) GX + 1, (int) GY + 1, (int) (GX + GW - 1), (int) (GY + GH - 1), Style.mix(0xFF10243A, 0xFF05040F, up), Style.mix(0xFF2A4560, 0xFF160C2E, up));
		d.g.enableScissor((int) GX, (int) GY, (int) (GX + GW), (int) (GY + GH));
		float speed = fly ? 0.05F + 0.35F * up : boom ? 0.01F : 0.006F;
		for (float[] star : stars) {
			star[1] += speed * star[2] * step;
			if (star[1] > 1) {
				star[1] -= 1;
				star[0] = RANDOM.nextFloat();
			}
			float length = fly ? 1 + 7 * up * star[2] : 1;
			d.at(GX + star[0] * GW, GY + star[1] * GH, 1, () -> d.rect(0, 0, 1, length, Style.alpha(0xFFFFFFFF, 0.2F + 0.5F * star[2])));
		}
		double wide = wide(ticks), high = high(x);
		// Lines at round numbers, as many as fit.
		double gap = high < 3 ? 0.5 : high < 7 ? 1 : high < 16 ? 3 : high < 40 ? 10 : 20;
		for (double line = 1 + gap; line < high * 1.2; line += gap) {
			float y = point(Math.log(line) / 0.0075, wide, high)[1];
			if (y < GY + 3) break;
			d.at(GX, y, 1, () -> d.rect(0, 0, GW, 1, 0x20BFE0FF));
			d.right(Component.literal(number(line) + "×"), GX + GW - 3, y - 7, 0.7F, 0x90BFE0FF);
		}
		int color = boom && !gone ? RED : x >= 10 ? 0xFFFF6BD6 : x >= 3 ? GOLD : GREEN;
		float[] tip = point(ticks, wide, high), base = point(0, wide, high);
		if (fly || boom) {
			float before = base[1];
			for (float px = base[0]; px < tip[0]; px++) {
				double at = (px - base[0]) / (GW - 44) * wide;
				float y = point(at, wide, high)[1], from = before;
				before = y;
				d.at(px, y, 1, () -> {
					d.g.fillGradient(0, 0, 1, (int) (GY + GH - y), Style.alpha(color, 0.32F), Style.alpha(color, 0.02F));
					d.rect(0, -1, 1, Math.max(2, from - y + 2), color);
				});
			}
		}
		rocket(l, now, tip, ticks, wide, high, gone);
		d.g.disableScissor();
		d.g.nextStratum();
		if (now.equals("count")) {
			float left = -since(l) / 20;
			int second = Math.max(1, (int) Math.ceil(left));
			if (second != climbed && second <= 3) UiSounds.play(Sounds.TICK, 0.9F + (3 - second) * 0.15F, 0.6F);
			climbed = second;
			float pop = 1 + 0.5F * (1 - Style.easeOut((second - left) * 3));
			d.centeredShadowed(Component.literal(Integer.toString(second)), GX + GW / 2, GY + GH / 2 - 14 * pop, 3.4F * pop, TEXT);
			return;
		}
		if (fly) {
			// Plings that climb with it.
			int note = (int) (ticks / 9);
			if (note != climbed) UiSounds.play(Sounds.GAMBLE_CLIMB, (float) Math.min(2, 0.6 * Math.pow(2, ticks / 330)), 0.8F);
			climbed = note;
		}
		float beat = fly && !EventView.calm() ? 1 + 0.03F * Mth.sin(age * 9) : 1;
		d.centeredShadowed(Component.literal(times(x) + "×"), GX + GW * 0.42F, GY + 20, 3 * beat, fly || boom ? color : TEXT);
		if (boom) d.centeredShadowed(word(gone ? "away" : "crashed"), GX + GW * 0.42F, GY + 48, 1.2F, gone ? GREEN : RED);
	}

	private void rocket(EventView.Live l, String now, float[] tip, double ticks, double wide, double high, boolean gone) {
		boolean fly = now.equals("fly");
		if (now.equals("boom") && !gone) return;
		float x = tip[0], y = tip[1] - 4, turn = 0;
		if (fly || gone) {
			float[] next = point(ticks + 4, wide, high);
			// It starts straight up and leans into the curve.
			float lean = (float) Math.toDegrees(Math.atan2(next[0] - tip[0], tip[1] - next[1]));
			turn = lean * Style.easeInOut((float) ticks / 45);
			if (gone) {
				away += step;
				float far = away * away * 260;
				x += Mth.sin(turn * Mth.DEG_TO_RAD) * far;
				y -= Mth.cos(turn * Mth.DEG_TO_RAD) * far;
				if (far > 260) return;
			}
			float back = 14, fx = x - Mth.sin(turn * Mth.DEG_TO_RAD) * back, fy = y + Mth.cos(turn * Mth.DEG_TO_RAD) * back;
			int flames = EventView.calm() ? 1 : 3;
			for (int i = 0; i < flames; i++) {
				float spread = (RANDOM.nextFloat() - 0.5F) * 26, v = 50 + RANDOM.nextFloat() * 50;
				spark(fx, fy, -Mth.sin(turn * Mth.DEG_TO_RAD) * v + spread, Mth.cos(turn * Mth.DEG_TO_RAD) * v + spread * 0.3F, 0.25F + 0.25F * RANDOM.nextFloat(), 2 + RANDOM.nextInt(2), 0,
						new int[]{0xFFFFF1B8, 0xFFFFB02E, 0xFFFF6A2A, 0xFF8894A0}[RANDOM.nextInt(4)]);
			}
			if (!EventView.calm()) {
				x += (RANDOM.nextFloat() - 0.5F) * 1.2F;
				y += (RANDOM.nextFloat() - 0.5F) * 1.2F;
			}
		} else if (now.equals("count") && -since(l) < 40) {
			x += EventView.calm() ? 0 : (RANDOM.nextFloat() - 0.5F) * 1.6F;
			if (RANDOM.nextInt(2) == 0) spark(x, y + 10, (RANDOM.nextFloat() - 0.5F) * 60, -4, 0.7F, 3, 0, 0xFF9AA8B2);
		}
		Exhibit.item(d.g, ROCKET, x, y, 60, fly || gone ? age * 260 % 360 : 24 * Mth.sin(age), turn);
	}

	// ------------------------------------------------------------------ right side

	private void slots(List<ItemStack> stacks, float y, boolean stakes) {
		for (int i = 0; i < SLOTS; i++) {
			float sx = RIGHT + 9 + i * 31.5F;
			ItemStack stack = i < stacks.size() ? stacks.get(i) : ItemStack.EMPTY;
			if (stakes) place(i, sx, y, 29, stack, stack.isEmpty() ? 0 : GREEN);
			else {
				hole(sx, y, 29, 0, stack.isEmpty() ? 0 : GOLD);
				thing(stack, sx + 14.5F, y + 14, 18);
				if (!stack.isEmpty() && mx() >= sx && mx() < sx + 29 && my() >= y && my() < y + 29) tip(stack);
			}
		}
	}

	private void stakes(CompoundTag data, double x, boolean fly, boolean aboard, boolean out) {
		board(RIGHT, TOP, RW, 112);
		boolean riding = !mine.isEmpty();
		List<ItemStack> bet = riding ? mine.stream().map(Aboard::stack).toList() : staked();
		double worth = riding ? bet.stream().mapToDouble(values()::of).sum() : worth();
		d.fitted(word(riding ? "engaged" : "bet").append(" · " + number(Math.round(worth * 100) / 100.0)), RIGHT + 9, TOP + 8, 0.9F, RW - 18, GREY);
		slots(bet, TOP + 19, !riding);
		label("now", RIGHT + 9, TOP + 58, 90);
		List<ItemStack> now = new ArrayList<>();
		if (out) now.addAll(got);
		else if (riding && (!phase.equals("boom") || data.getBooleanOr("gone", false))) for (Aboard a : mine) now.addAll(values().payout(a.stack, fly && aboard ? x : 1, a.coins));
		// The own things first, the small change behind them.
		now.sort(java.util.Comparator.comparingDouble(s -> -values().of(s)));
		slots(now, TOP + 69, false);
		if (now.size() > SLOTS) d.right(Component.literal("+" + (now.size() - SLOTS)), RIGHT + RW - 9, TOP + 58, 0.9F, GOLD);
	}

	private void controls(CompoundTag data, String now, double x, CompoundTag seat, boolean aboard, boolean later, boolean out) {
		board(RIGHT, LOW, RW, 110);
		boolean fly = now.equals("fly"), boom = now.equals("boom"), closed = data.getBooleanOr("closed", false);
		label("stake", RIGHT + 10, LOW + 9, 70);
		double worth = seat != null ? seat.getDoubleOr("worth", 0) : worth();
		Component value = Component.literal(number(Math.round(worth * 100) / 100.0));
		d.text(value, RIGHT + 10, LOW + 22, d.fit(value, 2.2F, 70), TEXT);
		label("table", RIGHT + 90, LOW + 9, 76);
		// Who sits here, and who got out in time.
		var seats = data.getListOrEmpty("seats");
		if (seats.isEmpty()) d.text(word("players", 0), RIGHT + 90, LOW + 22, 0.85F, GREY);
		for (int i = 0; i < Math.min(4, seats.size()); i++) {
			CompoundTag s = (CompoundTag) seats.get(i);
			double got = s.getDoubleOr("out", 0);
			boolean waits = s.getBooleanOr("later", false);
			String right = got > 0 ? "×" + times(got) : waits ? "..." : boom ? "✕" : number(Math.round(s.getDoubleOr("worth", 0) * 10) / 10.0);
			float room = 74 - font.width(right) * 0.8F;
			d.at(RIGHT + 90, LOW + 21 + i * 10, 0.8F, () -> d.g.text(font, cut(Component.literal(s.getStringOr("name", "")), room), 0, 0, TEXT, false));
			d.right(Component.literal(right), RIGHT + RW - 8, LOW + 21 + i * 10, 0.8F, got > 0 ? GREEN : boom && !waits ? RED : GOLD);
		}
		float bx = RIGHT + 9, by = LOW + 68, bw = RW - 18;
		if (aboard && fly) big("out", word("out", times(x)), bx, by, bw, 32, true, GOLD, () -> ask("g_out"));
		else if (aboard && !boom || later) big("back", word("withdraw"), bx, by, bw, 32, true, 0xFF8FA6B5, () -> ask("g_back"));
		else big("bet", word(closed ? "over" : fly || boom ? "place_later" : "place"), bx, by, bw, 32, !stake.isEmpty() && !closed && !busy(), GREEN, () -> sendStake("g_bet"));
	}

	/** Somebody closed the screen with things still on the rocket. */
	static void aboard(Draw d) {
		EventView.Live l = EventView.get("gamble_crash");
		if (l == null || !l.started() || Minecraft.getInstance().gui.screen() != null || !l.data().getStringOr("phase", "").equals("fly")) return;
		CompoundTag seat = seat(l.data());
		if (seat == null || seat.getBooleanOr("later", false) || seat.getDoubleOr("out", 0) > 0) return;
		d.centeredShadowed(word("engaged").append("  ×" + times(height(l))), d.width() / 2F, d.height() / 2F + 24, 1.3F, GOLD);
	}
}
