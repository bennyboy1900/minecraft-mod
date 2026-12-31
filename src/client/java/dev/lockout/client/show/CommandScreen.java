package dev.lockout.client.show;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Table;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.Wares;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** The desk of a commander: who does what, what coins are spent on, and the map. Heads can be pulled from box to box. */
public final class CommandScreen extends Table {
	private static final List<String> TABS = List.of("army", "shop", "map");
	private static final String[] ICONS = {"armor_stand", "emerald", "filled_map"};
	private static int squad = 1;

	private String tab;
	/** Everybody who goes along when something is clicked. */
	private final Set<Integer> chosen = new HashSet<>();
	private int held = -1;
	private float fromX, fromY;
	/** The box below the mouse, j or s and a number. */
	private String box = "";
	private float turned;

	CommandScreen(String tab) {
		super(WarView.t("desk"), "goat_horn");
		this.tab = tab;
		if (WarView.slot < 3) squad = WarView.slot + 1;
		ClientMatch.send("show_list", "", 1);
	}

	@Override
	protected Component corner() {
		int prep = WarView.data().getIntOr("prep", 0);
		return prep > 0 ? WarView.t("left", Style.time(prep)) : Component.literal(Style.time(ClientMatch.running));
	}

	private void turn(String to) {
		tab = to;
		turned = age;
		chosen.clear();
		held = -1;
		scroll = shown = 0;
	}

	@Override
	protected void table() {
		for (int i = 0; i < 3; i++) {
			String id = TABS.get(i);
			float x = 122 + i * 62;
			pill("tab" + i, Component.empty(), x, 6, 60, 18, tab.equals(id), GREEN, () -> turn(id));
			d.item(ICONS[i], x + 11, 15, 12);
			d.fitted(WarView.t("tab." + id), x + 21, 11.5F, 0.9F, 37, tab.equals(id) ? 0xFFFFFFFF : GREY);
		}
		// What is in the purse stands where the eye goes first.
		d.item("gold_ingot", 318, 15, 13);
		d.text(Component.literal(Integer.toString(WarView.coins())), 327, 10, 1.2F, GOLD);
		switch (tab) {
			case "shop" -> shop();
			case "map" -> map();
			default -> army();
		}
	}

	// ------------------------------------------------------------------ who does what

	private void army() {
		box = "";
		boolean truce = WarView.truce();
		List<WarView.Man> all = WarView.squad(-1);
		chosen.retainAll(all.stream().map(WarView.Man::id).collect(Collectors.toSet()));
		d.fitted(WarView.t("plans"), LEFT + 2, TOP + 5, 0.85F, 44, GREY);
		for (int i = 0; i < Wares.PLANS.size(); i++) {
			String id = Wares.PLANS.get(i);
			pill("plan" + i, WarView.t("plan." + id), LEFT + 48 + i * 60, TOP, 58, 17, false, GREEN, () -> {
				ClientMatch.send("wl_plan", id, 0);
				chosen.clear();
				UiSounds.play(SoundEvents.NOTE_BLOCK_BIT.value(), 1.2F, 0.5F);
			}, WarView.t("plan." + id), WarView.t("plan." + id + ".desc").copy().withColor(GREY));
		}
		Component hint = chosen.isEmpty() ? WarView.t("hint") : WarView.t("hint.chosen", chosen.size());
		d.wrapped(hint, LEFT + 294, TOP + 2, 0.7F, W - LEFT - 294 - 10, chosen.isEmpty() ? GREY : GOLD, false);

		float w = (W - 2 * LEFT - 9) / 4, y = TOP + 21;
		for (int j = 0; j < Wares.JOBS.size(); j++) {
			int job = j;
			String id = Wares.JOBS.get(j);
			float x = LEFT + j % 4 * (w + 3), by = y + j / 4 * 52, h = 50;
			box("j" + j, x, by, w, h, GREEN, WarView.t("job." + id), WarView.t("job." + id + ".desc"));
			d.item(WarView.jobIcon(id), x + 9, by + 8, 12);
			List<WarView.Man> in = all.stream().filter(m -> m.job() == job).toList();
			d.fitted(WarView.t("job." + id), x + 18, by + 4.5F, 0.85F, w - 34, TEXT);
			d.right(Component.literal(Integer.toString(in.size())), x + w - 5, by + 4.5F, 0.85F, in.isEmpty() ? GREY : GREEN);
			// During the fight only the workers still do this.
			heads(in, "j", x + 4, by + 17, w - 8, 30, truce);
		}
		float sy = y + 107, sh = H - sy - 8;
		for (int s = 0; s < 4; s++) {
			float x = LEFT + s * (w + 3);
			int number = s, color = WarView.SQUAD[s];
			box("s" + s, x, sy, w, sh, color, s == 0 ? WarView.t("workers") : WarView.t("squad", s), WarView.t(s == 0 ? "workers.desc" : "squad.desc"));
			List<WarView.Man> in = all.stream().filter(m -> m.squad() == number).toList();
			d.fitted(s == 0 ? WarView.t("workers") : WarView.t("squad", s), x + 5, sy + 5, 0.95F, w - 24, color);
			d.right(Component.literal(Integer.toString(in.size())), x + w - 5, sy + 5, 0.9F, in.isEmpty() ? GREY : TEXT);
			heads(in, "s", x + 4, sy + 17, w - 8, s == 0 ? sh - 22 : sh - 41, true);
			if (s == 0) continue;
			String order = WarView.about(s).getStringOr("order", "defend");
			int at = Wares.ORDERS.indexOf(order);
			float o = widget("order" + s, x + 3, sy + sh - 21, w - 6, 18, b -> {
				UiSounds.click();
				ClientMatch.send("wl_order", Wares.ORDERS.get(Math.floorMod(at + b, Wares.ORDERS.size())), number);
			}, WarView.order(order), WarView.t("order." + order + ".desc").copy().withColor(GREY), WarView.t("order.click").copy().withColor(0x8296A3));
			d.round(x + 3, sy + sh - 21, w - 6, 18, 2, Style.mix(BACK, HOT, o));
			d.item(WarView.orderIcon(order), x + 13, sy + sh - 12, 12);
			d.fitted(WarView.order(order), x + 22, sy + sh - 15.5F, 0.85F, w - 38, TEXT);
			d.right(Component.literal("›"), x + w - 7, sy + sh - 16, 1, Style.mix(GREY, 0xFFFFFFFF, o));
		}
		if (held < 0 || Math.hypot(mx() - fromX, my() - fromY) < 3) return;
		// Hangs on the mouse, and whoever else was chosen hangs on him.
		float hx = mx(), hy = my();
		face(held, hx - 9, hy - 9, 18, false);
		if (chosen.contains(held) && chosen.size() > 1) d.centeredShadowed(Component.literal("×" + chosen.size()), hx + 12, hy + 4, 0.9F, GOLD);
	}

	private void box(String id, float x, float y, float w, float h, int color, Component name, Component text) {
		boolean in = over(x, y, w, h), ready = held >= 0 || !chosen.isEmpty();
		if (in) box = id;
		float o = widget(id, x, y, w, h, b -> {
			if (chosen.isEmpty()) return;
			put(id, chosen);
			chosen.clear();
		}, my() < y + 16 ? new Component[]{name, text.copy().withColor(GREY)} : new Component[0]);
		d.round(x, y, w, h, 3, Style.mix(BOARD, ready ? color : HOT, ready ? 0.28F * o : 0.6F * o));
		if (ready) d.frame(x, y, w, h, Style.alpha(color, 0.25F + 0.6F * o));
		if (id.startsWith("s")) d.rect(x + 3, y, w - 6, 1.5F, color);
	}

	private void heads(List<WarView.Man> in, String row, float x, float y, float w, float h, boolean works) {
		if (in.isEmpty()) return;
		float cell = Math.min(23, h);
		while (cell > 7 && (int) (w / cell) * (int) (h / cell) < in.size()) cell -= 0.5F;
		int columns = (int) (w / cell), size = (int) cell - 2;
		for (int i = 0; i < in.size(); i++) {
			WarView.Man m = in.get(i);
			float hx = x + i % columns * cell, hy = y + i / columns * cell;
			String job = Wares.JOBS.get(m.job());
			boolean fits = Wares.suits(m.role(), job), on = chosen.contains(m.id());
			float o = widget(row + "head" + m.id(), hx, hy, cell - 1, cell - 1, b -> {
				if (b < 0) {
					UiSounds.click();
					minecraft.gui.setScreen(new ShowScreen(m.id()));
					return;
				}
				held = m.id();
				fromX = mx();
				fromY = my();
			}, name(m.id()), ShowView.role(m.role()).copy().withColor(ShowView.team(m.team())), good(m.role()), state(m));
			boolean pale = !works && m.squad() > 0;
			if (on) d.round(hx - 1.5F, hy - 1.5F, size + 3, size + 3, 1, GOLD);
			else if (o > 0) d.round(hx - 1, hy - 1, size + 2, size + 2, 1, Style.alpha(0xFFFFFFFF, o * 0.7F));
			face(m.id(), hx, hy, size, !m.alive() || pale);
			if (row.equals("j") && fits && !pale) {
				d.round(hx + size - 4, hy + size - 4, 5, 5, 1, 0xFF05090D);
				d.rect(hx + size - 3, hy + size - 3, 3, 3, GREEN);
			}
			if (m.alive() && row.equals("s")) {
				d.rect(hx, hy + size - 1.5F, size, 1.5F, 0xFF05090D);
				d.rect(hx, hy + size - 1.5F, size * m.hp(), 1.5F, m.hp() < 0.35F ? RED : GREEN);
			}
		}
	}

	private static Component name(int id) {
		return Component.literal(ShowView.list.getListOrEmpty("names").getStringOr(id, "?"));
	}

	private static Component state(WarView.Man m) {
		int[] data = ShowView.list.getIntArray("data").orElse(new int[0]);
		if (!m.alive()) return WarView.t("back_in", Math.max(1, m.away() / 20)).copy().withColor(RED);
		return (data.length > m.id() * 4 + 3 ? ShowView.state(ShowView.list.getListOrEmpty("states").getStringOr(data[m.id() * 4 + 3] & 255, "wait")) : Component.empty()).copy().withColor(GREY);
	}

	/** What somebody is best at. */
	private static Component good(String role) {
		var jobs = Wares.JOBS.stream().filter(j -> Wares.suits(role, j)).toList();
		if (jobs.isEmpty()) return WarView.t("good.fight").copy().withColor(GOLD);
		var text = Component.empty();
		for (int i = 0; i < jobs.size(); i++) text.append(i > 0 ? ", " : "").append(WarView.t("job." + jobs.get(i)));
		return WarView.t("good", text).copy().withColor(GREEN);
	}

	private void face(int id, float x, float y, int size, boolean out) {
		int[] data = ShowView.list.getIntArray("data").orElse(new int[0]);
		String skin = data.length > id * 4 ? ShowView.list.getListOrEmpty("faces").getStringOr(data[id * 4] >> 4 & 255, "") : "";
		if (skin.isEmpty()) d.round(x, y, size, size, 1, HOLE);
		else ShowView.face(d, skin, x, y, size, out ? 0xFF686868 : -1);
	}

	private void put(String box, Set<Integer> who) {
		if (box.isEmpty() || who.isEmpty()) return;
		ClientMatch.send(box.startsWith("j") ? "wl_job" : "wl_squad", who.stream().map(String::valueOf).collect(Collectors.joining(",")), Integer.parseInt(box.substring(1)));
		UiSounds.play(SoundEvents.ITEM_FRAME_ADD_ITEM, 1.2F, 0.7F);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (held < 0) return super.mouseReleased(event);
		int who = held;
		held = -1;
		if (Math.hypot(mx() - fromX, my() - fromY) < 3) {
			if (!chosen.remove(who)) chosen.add(who);
			UiSounds.click();
			return true;
		}
		if (!box.isEmpty()) {
			put(box, chosen.contains(who) ? Set.copyOf(chosen) : Set.of(who));
			chosen.clear();
		}
		return true;
	}

	// ------------------------------------------------------------------ what coins are spent on

	private void shop() {
		board(LEFT, TOP, W - 2 * LEFT, 23);
		d.fitted(WarView.t("for"), LEFT + 7, TOP + 8, 0.85F, 60, GREY);
		for (int s = 1; s <= 3; s++) {
			int which = s;
			float x = LEFT + 70 + (s - 1) * 114;
			var about = WarView.about(s);
			pill("squad" + s, Component.empty(), x, TOP + 3, 111, 17, squad == s, WarView.SQUAD[s], () -> squad = which);
			d.text(WarView.t("squad", s), x + 6, TOP + 8, 0.9F, WarView.SQUAD[s]);
			int armor = about.getIntOr("armor", 0), weapon = about.getIntOr("weapon", 0);
			String metal = Wares.ARMOR.get(armor), blade = Wares.WEAPON.get(weapon);
			d.right(Component.literal(WarView.squad(s).size() + "×"), x + 74, TOP + 8, 0.85F, GREY);
			d.item(armor == 0 ? "leather_chestplate" : metal + "_chestplate", x + 84, TOP + 11.5F, 12);
			d.item(blade + "_sword", x + 100, TOP + 11.5F, 12);
		}
		float w = (W - 2 * LEFT - 9) / 4, y = TOP + 27, h = H - y - 8;
		int column = 0;
		for (Wares.Shelf shelf : Wares.Shelf.values()) {
			float x = LEFT + column * (w + 3);
			board(x, y, w, h);
			d.fittedCentered(WarView.t("shelf." + shelf.id), x + w / 2, y + 4, 0.85F, w - 8, shelf == Wares.Shelf.GEAR ? WarView.SQUAD[squad] : GOLD);
			float ry = y + 14;
			for (Wares.Ware ware : Wares.ALL.values()) {
				if (ware.shelf() != shelf) continue;
				ware(ware, x + 3, ry, w - 6, 22, column);
				ry += 23;
			}
			column++;
		}
	}

	private void ware(Wares.Ware ware, float x, float y, float w, float h, int column) {
		int price = WarView.price(ware, squad), wait = WarView.wait(ware.id());
		boolean done = price < 0, may = !done && WarView.coins() >= price, power = ware.shelf() == Wares.Shelf.POWER;
		int level = ware.id().equals("armor") ? WarView.about(squad).getIntOr("armor", 0) : ware.id().equals("weapon") ? WarView.about(squad).getIntOr("weapon", 0) : WarView.level(ware.id());
		String icon = done ? ware.icon() : ware.id().equals("armor") ? Wares.ARMOR.get(level + 1) + "_chestplate" : ware.id().equals("weapon") ? Wares.WEAPON.get(level + 1) + "_sword" : ware.icon();
		Component name = WarView.t("ware." + ware.id());
		float o = widget("ware_" + ware.id(), x, y, w, h, b -> {
			if (power) {
				// This one needs a place to come down.
				WarView.power = ware.id();
				WarView.pick(4);
				UiSounds.click();
				onClose();
			} else if (done || !may) UiSounds.play(SoundEvents.VILLAGER_NO, 1.2F, 0.5F);
			else ClientMatch.send("wl_buy", ware.id(), squad);
		}, name, WarView.t("ware." + ware.id() + ".desc").copy().withColor(GREY), power ? WarView.t("aim").copy().withColor(GOLD) : done ? WarView.t("best").copy().withColor(GREEN) : Component.empty());
		float in = Math.clamp((age - turned) * 6 - column * 0.4F, 0, 1);
		d.round(x, y, w, h, 2, Style.mix(HOLE, HOT, may ? o : o * 0.3F));
		if (may) d.rect(x, y + 2, 1.5F, h - 4, power ? WarView.tone(ware.id()) : GREEN);
		d.item(icon, x + 12, y + h / 2, (14 + 2 * o) * (0.5F + 0.5F * in));
		d.fitted(name, x + 23, y + 3.5F, 0.8F, w - 26, done ? GREY : TEXT);
		if (done) d.fitted(WarView.t("best"), x + 23, y + 12.5F, 0.75F, w - 26, GREEN);
		else {
			d.item("gold_ingot", x + 27, y + 15.5F, 8);
			d.text(Component.literal(Integer.toString(price)), x + 33, y + 12, 0.85F, may ? GOLD : 0xFFB05048);
			if (power && wait > 0) d.right(Component.literal(wait + " s"), x + w - 4, y + 12, 0.75F, GREY);
		}
		if (ware.lasts()) for (int i = 0; i < ware.levels(); i++) d.rect(x + w - 4 - (ware.levels() - i) * 5, y + 14.5F, 4, 4, i < level ? GREEN : 0xFF2A4152);
	}

	// ------------------------------------------------------------------ the map

	private void map() {
		float size = H - TOP - 8, x = LEFT, y = TOP;
		board(x, y, size, size);
		float px = x + 3, py = y + 3, ps = size - 6;
		WarView.map(d, px, py, ps, age);
		float o = widget("map", px, py, ps, ps, b -> {
			int[] mid = WarView.data().getIntArray("mid").orElse(new int[]{0, 0, 64});
			String at = Math.round(((mx() - px) / ps * 2 - 1) * mid[2]) + ":" + Math.round(((my() - py) / ps * 2 - 1) * mid[2]);
			if (b > 0) ClientMatch.send("wl_map", at, squad);
			else {
				ClientMatch.send("wl_fly", at, 0);
				onClose();
			}
		});
		if (o > 0 && over(px, py, ps, ps)) {
			int color = squad == 0 ? 0xFFFFFFFF : WarView.SQUAD[squad];
			d.frame(mx() - 5, my() - 5, 10, 10, color);
		}
		float rx = x + size + 6, rw = W - LEFT - rx;
		board(rx, y, rw, 64);
		d.text(WarView.t("who"), rx + 8, y + 6, 0.85F, GREY);
		float half = (rw - 16 - 4) / 2;
		for (int s = 0; s < 4; s++) {
			int which = (s + 1) % 4;
			pill("who" + which, which == 0 ? WarView.t("everybody") : WarView.t("squad", which), rx + 8 + s % 2 * (half + 4), y + 17 + s / 2 * 21, half, 18, squad == which, which == 0 ? 0xFFFFFFFF : WarView.SQUAD[which], () -> squad = which);
		}
		board(rx, y + 68, rw, 116);
		d.text(WarView.t("what"), rx + 8, y + 74, 0.85F, GREY);
		String now = squad == 0 ? "" : WarView.about(squad).getStringOr("order", "");
		for (int i = 0; i < Wares.ORDERS.size(); i++) {
			String id = Wares.ORDERS.get(i);
			float bx = rx + 8 + i % 2 * (half + 4), by = y + 86 + i / 2 * 32;
			pill("map_order" + i, Component.empty(), bx, by, half, 29, now.equals(id), squad == 0 ? 0xFFFFFFFF : WarView.SQUAD[squad], () -> ClientMatch.send("wl_order", id, squad), WarView.order(id), WarView.t("order." + id + ".desc").copy().withColor(GREY));
			d.item(WarView.orderIcon(id), bx + 13, by + 14.5F, 15);
			boolean two = font.width(WarView.order(id)) * 0.8F > half - 27;
			d.wrapped(WarView.order(id), bx + 24, by + (two ? 6 : 11), 0.8F, half - 27, TEXT, false);
		}
		board(rx, y + 188, rw, size - 188);
		d.wrapped(WarView.t("map.how"), rx + 8, y + 194, 0.75F, rw - 16, GREY, false);
	}

	// ------------------------------------------------------------------ keys

	@Override
	public boolean keyPressed(KeyEvent event) {
		for (int i = 0; i < 9; i++) {
			if (!minecraft.options.keyHotbarSlots[i].matches(event)) continue;
			if (i < 3) squad = i + 1;
			else if (i == 5) turn("shop");
			else if (i == 6) turn("army");
			else if (i == 7) turn("map");
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void tick() {
		if (!WarView.commands() || !ShowView.watching()) onClose();
	}

	@Override
	public void removed() {
		super.removed();
		ClientMatch.send("show_list", "", 0);
	}
}
