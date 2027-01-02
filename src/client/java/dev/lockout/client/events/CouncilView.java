package dev.lockout.client.events;

import dev.lockout.Sounds;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.client.ui.gamble.GambleScreen;
import dev.lockout.events.Bans;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** What the votes have led to: rules and bans at the top of the screen, keys that no longer do anything, and the bets. */
public final class CouncilView {
	private static final int RED = 0xFFFF4356, DARK = 0xE6240F14;
	private static final float FLATTEST = 10;
	private static CompoundTag seen;
	private static Set<String> bans = Set.of();
	private static String tried = "";
	private static long triedAt = -10000;
	private static int slot = -1;

	private CouncilView() {
	}

	public static void init() {
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (!level.isClientSide() || current().isEmpty() || !Bans.forbids(CouncilView::banned, player.getItemInHand(hand))) return InteractionResult.PASS;
			tried(banned("eat") && player.getItemInHand(hand).has(net.minecraft.core.component.DataComponents.CONSUMABLE) ? "eat" : banned("use") ? "use" : "shoot");
			return InteractionResult.FAIL;
		});
	}

	static void clear() {
		seen = null;
		bans = Set.of();
		slot = -1;
		triedAt = -10000;
	}

	static boolean accept(String what) {
		if (!what.equals("ban_tried")) return false;
		for (String id : List.of("chest", "door", "craft")) if (banned(id)) tried(id);
		return true;
	}

	// ------------------------------------------------------------------ bans

	private static Set<String> current() {
		if (!ClientMatch.present || ClientMatch.halted || !ClientMatch.isEvents() || !EventView.active("bans")) return Set.of();
		if (seen != ClientMatch.raw) {
			seen = ClientMatch.raw;
			Set<String> set = new HashSet<>();
			for (var entry : EventView.get("bans").data().getListOrEmpty("bans")) set.add(((CompoundTag) entry).getStringOr("rule", ""));
			bans = set;
		}
		return bans;
	}

	public static boolean banned(String id) {
		return current().contains(id);
	}

	/** Shows which ban was in the way. */
	private static void tried(String id) {
		long now = Util.getMillis();
		if (now - triedAt < 700) return;
		tried = id;
		triedAt = now;
		UiSounds.play(Sounds.DENY, 1, 0.5F);
	}

	private static boolean drop(String id, boolean pressed) {
		if (!pressed || !banned(id)) return pressed;
		tried(id);
		return false;
	}

	public static Input keys(Input in) {
		if (current().isEmpty()) return in;
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null) return in;
		boolean f = drop("forward", in.forward()), b = drop("back", in.backward()), l = drop("left", in.left()), r = drop("right", in.right());
		// Nobody has to drown because of it.
		boolean jump = player.isInWater() || player.isInLava() ? in.jump() : drop("jump", in.jump());
		boolean free = client.gui.screen() == null || client.gui.screen() instanceof AbstractContainerScreen<?>;
		if (banned("stand") && free && !f && !b && !l && !r) {
			f = !banned("forward");
			r = !f && !banned("right");
			l = !f && !r && !banned("left");
			b = !f && !r && !l && !banned("back");
		}
		return new Input(f, b, l, r, jump, drop("sneak", in.shift()), in.sprint() && !banned("sprint"));
	}

	/** Asked for every key the game looks at. */
	static boolean blocks(KeyMapping key, boolean pressed) {
		if (current().isEmpty()) return false;
		var options = Minecraft.getInstance().options;
		String ban = null;
		if (key == options.keyAttack) {
			HitResult aim = Minecraft.getInstance().hitResult;
			ban = aim == null ? null : aim.getType() == HitResult.Type.ENTITY ? "hit" : aim.getType() == HitResult.Type.BLOCK ? "break" : null;
		} else if (key == options.keyUse) ban = "use";
		else if (key == options.keyDrop) ban = "drop";
		else if (key == options.keyInventory) ban = "inventory";
		else for (KeyMapping number : options.keyHotbarSlots) if (key == number) ban = "slot";
		if (ban == null || !banned(ban)) return false;
		if (pressed) tried(ban);
		return true;
	}

	/** Mouse to the side: heads only turn to the right. */
	public static double turn(double x) {
		if (x >= 0 || !banned("turn")) return x;
		if (x < -4) tried("turn");
		return 0;
	}

	public static void look(LocalPlayer player) {
		if (current().isEmpty()) return;
		float pitch = player.getXRot(), low = banned("look_up") ? 0 : -90, high = banned("look_down") ? FLATTEST : 90;
		if (pitch >= low && pitch <= high) return;
		tried(pitch < low ? "look_up" : "look_down");
		player.setXRot(Math.clamp(pitch, low, high));
	}

	public static void tick(Minecraft client) {
		if (client.player == null || !banned("slot")) {
			slot = -1;
			return;
		}
		int now = client.player.getInventory().getSelectedSlot();
		if (slot < 0) slot = now;
		if (now == slot) return;
		client.player.getInventory().setSelectedSlot(slot);
		tried("slot");
	}

	// ------------------------------------------------------------------ rules and bans at the top

	public static Component name(String event, String rule) {
		return Component.translatable("event.lockout." + event + ".r." + rule);
	}

	public static Component text(String event, String rule) {
		return Component.translatable("event.lockout." + event + ".r." + rule + ".desc");
	}

	/** Left is the list of events, so the cards share what is left of the row. */
	static void draw(Draw d, EventView.Live l) {
		boolean ban = l.id().equals("bans");
		draw(d, l, l.id(), ban ? l.data().getListOrEmpty("bans") : rules());
	}

	private static ListTag rules() {
		return ClientMatch.raw.getCompoundOrEmpty("events").getListOrEmpty("rules");
	}

	/** Rules outlive their vote. Then only their pictures stay, at the edge, until somebody wants to read them. */
	static void kept(Draw d) {
		ListTag list = rules();
		if (list.isEmpty() || ClientMatch.halted || CameraRig.onStage() || EventView.active("rule_vote")) return;
		if (EventsHud.details()) {
			draw(d, null, "rule_vote", list);
			return;
		}
		int rows = Math.max(1, (int) ((d.height() - 58 - 50) / 16));
		for (int i = 0; i < list.size(); i++) {
			float x = d.width() - 18 - i / rows * 16, y = 58 + i % rows * 16;
			d.round(x, y, 14, 14, 2, DARK);
			d.rect(x + 2, y + 13, 10, 1, RED);
			d.item(((CompoundTag) list.get(i)).getStringOr("icon", "barrier"), x + 7, y + 6.5F, 10);
		}
	}

	private static void draw(Draw d, EventView.Live l, String event, ListTag list) {
		if (list.isEmpty() || ClientMatch.halted || CameraRig.onStage()) return;
		boolean ban = event.equals("bans");
		float from = 134, room = d.width() - from - 6, w = 88, h = ban ? 21 : 17, gap = 3;
		int row = Math.max(1, Math.min(list.size(), (int) ((room + gap) / (w + gap))));
		if (row == 1) w = Math.min(w, room);
		float mid = Math.max(from + (row * (w + gap) - gap) / 2, d.width() / 2F);
		mid = Math.min(mid, d.width() - 6 - (row * (w + gap) - gap) / 2);
		float y = 5;
		for (int i = 0; i < list.size(); i++) {
			CompoundTag t = (CompoundTag) list.get(i);
			String id = t.getStringOr("rule", "");
			int inRow = Math.min(row, list.size() - i / row * row);
			float x = mid - (inRow * (w + gap) - gap) / 2 + i % row * (w + gap);
			y = 5 + i / row * (h + gap);
			// The list below says it all.
			if (!ban && EventsHud.details()) break;
			float hot = id.equals(tried) ? Math.max(0, 1 - (Util.getMillis() - triedAt) / 600F) : 0;
			if (hot > 0 && !EventView.calm()) x += Mth.sin(hot * 26) * 3 * hot;
			d.round(x, y, w, h, 2, Style.mix(DARK, 0xFFB0202F, hot));
			d.rect(x + 2, y + h - 1, w - 4, 1, RED);
			d.item(t.getStringOr("icon", "barrier"), x + 10, y + h / 2, 12);
			if (ban) d.item("barrier", x + 14, y + h / 2 + 4, 7);
			d.fitted(name(event, id), x + 20, y + (ban ? 3.5F : 5), 0.8F, w - 24, 0xFFFFF0F0);
			if (ban) d.fitted(by(t), x + 20, y + 12.5F, 0.65F, w - 24, 0xFFD79AA2);
		}
		// Whoever holds the key of the player list reads what the rules mean.
		if (!ban && EventsHud.details()) {
			// The cards of the events open on the left at the same time.
			float wide = Math.min(230, d.width() - 196), top = 5, middle = Math.max(mid, 190 + wide / 2), high = 0;
			for (var t : list) high += lines(d, event, (CompoundTag) t, wide) + 3;
			// A whole round can bring more rules than fit under each other.
			float small = Math.clamp((d.height() - top - 4) / high, 0.4F, 1);
			d.at(middle, top, small, () -> {
				float at = 0;
				for (var entry : list) {
					CompoundTag t = (CompoundTag) entry;
					String id = t.getStringOr("rule", "");
					float tall = lines(d, event, t, wide);
					d.round(-wide / 2, at, wide, tall, 2, DARK);
					d.rect(-wide / 2, at + 2, 1, tall - 4, RED);
					d.item(t.getStringOr("icon", "barrier"), 12 - wide / 2, at + 11, 13);
					d.fitted(name(event, id), 23 - wide / 2, at + 4, 0.85F, wide - 28, 0xFFFFF0F0);
					d.wrapped(text(event, id), 23 - wide / 2, at + 14, 0.8F, wide - 28, 0xFFD9C4C6, false);
					at += tall + 3;
				}
			});
			return;
		}
		if (l == null || ban && !l.data().getBooleanOr("more", false)) return;
		int every = Math.max(1, l.data().getIntOr("every", 600)), left = every - Math.max(0, ClientMatch.running - l.begin()) % every;
		if (l.left() > left + 10) d.centeredShadowed(Component.translatable("event.lockout.rule_vote.next", (left + 19) / 20), mid, y + h + 3, 0.7F, 0xFFD79AA2);
	}

	private static float lines(Draw d, String event, CompoundTag rule, float wide) {
		return d.font.split(text(event, rule.getStringOr("rule", "")), (int) ((wide - 28) / 0.8F)).size() * 8.5F + 17;
	}

	public static MutableComponent by(CompoundTag tag) {
		List<String> names = new ArrayList<>();
		for (var n : tag.getListOrEmpty("by")) names.add(n.asString().orElse(""));
		return Component.translatable("event.lockout.bans.by", String.join(", ", names));
	}

	// ------------------------------------------------------------------ bets

	public static MutableComponent bet(String key, Object... args) {
		return Component.translatable("event.lockout.betting." + key, args);
	}

	public static Component question(CompoundTag data) {
		return bet("q." + data.getStringOr("question", ""), data.getIntOr("seconds", 180));
	}

	/** A number with its unit, like 12 jumps. */
	private static Component amount(CompoundTag data, double value) {
		return bet("n." + data.getStringOr("count", ""), number(data, value));
	}

	private static String number(CompoundTag data, double value) {
		return data.getStringOr("count", "").equals("hurt") && value % 1 > 0.01 && data.getBooleanOr("who", false) ? String.format(java.util.Locale.ROOT, "%.1f", value) : Long.toString(Math.round(value));
	}

	/** On whom or on what somebody has bet. */
	public static Component tip(CompoundTag bet) {
		return Component.literal(bet.contains("number") ? Integer.toString(bet.getIntOr("number", 0)) : bet.getStringOr("who", "?"));
	}

	static void bets(Draw d, EventView.Live l) {
		CompoundTag data = l.data();
		if (ClientMatch.halted || CameraRig.onStage() || data.getListOrEmpty("bets").isEmpty()) return;
		if (data.contains("result")) {
			result(d, data);
			return;
		}
		boolean who = data.getBooleanOr("who", false);
		// Below the announcements, which come in the meantime as well.
		float w = 132, x = d.width() - w - 5, y = d.height() * 0.25F + 26;
		List<CompoundTag> people = sorted(data.getListOrEmpty("people"));
		ListTag bets = data.getListOrEmpty("bets");
		int lines = d.font.split(question(data), (int) ((w - 26) / 0.75F)).size();
		int counts = who ? Math.min(6, people.size()) : 0;
		float h = 10 + lines * 7.5F + (who ? counts * 11 : 14) + 5 + bets.size() * 11 + 4;
		d.round(x, y, w, h, 2, Style.PANEL);
		d.item(data.getStringOr("icon", "gold_nugget"), x + 11, y + 11, 14);
		d.wrapped(question(data), x + 22, y + 5, 0.75F, w - 26, Style.WARM, false);
		int left = data.getIntOr("result_at", 0) - ClientMatch.running;
		float cy = y + 8 + lines * 7.5F;
		d.bar(x + 4, cy, w - 8, 1.5F, left / (20F * Math.max(1, data.getIntOr("seconds", 180))), left < 200 ? Style.BAD : Style.GOLD);
		cy += 4;
		if (who) for (int i = 0; i < counts; i++) {
			CompoundTag p = people.get(i);
			d.face(p.getStringOr("id", ""), x + 5, cy, 8);
			d.fitted(Component.literal(p.getStringOr("name", "")), x + 16, cy + 1, 0.8F, w - 56, i == 0 && p.getDoubleOr("count", 0) > 0 ? Style.GOLD : Style.WARM);
			d.right(Component.literal(number(data, p.getDoubleOr("count", 0))), x + w - 5, cy + 1, 0.8F, Style.WARM);
			cy += 11;
		}
		else {
			d.fittedCentered(amount(data, data.getDoubleOr("sum", 0)), x + w / 2, cy + 2, 1.1F, w - 10, Style.GOLD);
			cy += 14;
		}
		d.rect(x + 4, cy + 1, w - 8, 1, Style.LINE);
		cy += 4;
		for (var entry : bets) {
			CompoundTag b = (CompoundTag) entry;
			d.face(b.getStringOr("id", ""), x + 5, cy, 8);
			d.fitted(bet("on", b.getStringOr("name", ""), tip(b)), x + 16, cy + 1, 0.75F, w - 21, Style.MUTED);
			cy += 11;
		}
	}

	private static List<CompoundTag> sorted(ListTag people) {
		List<CompoundTag> list = new ArrayList<>();
		people.forEach(p -> list.add((CompoundTag) p));
		list.sort((a, b) -> Double.compare(b.getDoubleOr("count", 0), a.getDoubleOr("count", 0)));
		return list;
	}

	/** What came out, and who was how close. */
	private static void result(Draw d, CompoundTag data) {
		CompoundTag result = data.getCompoundOrEmpty("result");
		ListTag rows = result.getListOrEmpty("rows");
		boolean who = data.getBooleanOr("who", false);
		float w = Math.min(250, d.width() - 146), x = Math.max(134, d.width() / 2F - w / 2), y = 26, h = 45 + rows.size() * 15 + (result.contains("why") ? 12 : 0);
		d.round(x - 1, y - 1, w + 2, h + 2, 3, Style.GOLD);
		d.round(x, y, w, h, 3, 0xF2101820);
		d.fittedCentered(question(data), x + w / 2, y + 6, 0.8F, w - 12, Style.MUTED);
		Component outcome;
		List<CompoundTag> people = sorted(data.getListOrEmpty("people"));
		if (!who) outcome = amount(data, data.getDoubleOr("sum", 0));
		else {
			double most = people.isEmpty() ? 0 : people.getFirst().getDoubleOr("count", 0);
			List<String> names = new ArrayList<>();
			for (CompoundTag p : people) if (most > 0 && p.getDoubleOr("count", 0) == most) names.add(p.getStringOr("name", ""));
			outcome = names.isEmpty() ? bet("no_one") : data.getStringOr("count", "").equals("deaths") ? Component.literal(String.join(", ", names)) : Component.literal(String.join(", ", names) + ": ").append(amount(data, most));
		}
		d.fittedCentered(outcome, x + w / 2, y + 19, 1.6F, w - 16, Style.GOLD);
		float cy = y + 42;
		String own = Minecraft.getInstance().player.getUUID().toString();
		for (var entry : rows) {
			CompoundTag r = (CompoundTag) entry;
			boolean right = r.getBooleanOr("right", false);
			if (r.getStringOr("id", "").equals(own)) d.rect(x + 4, cy - 2, w - 8, 13, 0x28FFFFFF);
			d.face(r.getStringOr("id", ""), x + 8, cy, 9);
			d.fitted(bet("on", r.getStringOr("name", ""), tip(r)), x + 21, cy + 1, 0.9F, w * 0.48F, right ? 0xFF7BEA8C : Style.WARM);
			Component off = right ? bet(who ? "right" : r.getDoubleOr("off", 0) < 0.5 ? "exact" : "off.by", Math.round(r.getDoubleOr("off", 0))) : bet(who ? "wrong" : "off.by", Math.round(r.getDoubleOr("off", 0)));
			d.right(off, x + w - 50, cy + 1, 0.75F, Style.MUTED);
			double gained = r.getDoubleOr("gained", 0);
			d.right(Component.literal(gained == 0 ? "±0" : (gained > 0 ? "+" : "-") + GambleScreen.number(Math.round(Math.abs(gained) * 10) / 10.0)), x + w - 8, cy + 1, 0.9F, gained > 0 ? 0xFF7BEA8C : gained < 0 ? Style.BAD : Style.MUTED);
			cy += 15;
		}
		if (result.contains("why")) d.fittedCentered(bet("why." + result.getStringOr("why", "")), x + w / 2, cy + 1, 0.85F, w - 12, Style.WARM);
	}
}
