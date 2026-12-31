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
	private static final List<String> TABS = List.of("jobs", "squads", "shop", "map");
	private static final String[] ICONS = {"iron_pickaxe", "iron_sword", "emerald", "filled_map"};
	private static final float GAP = 4, FOOT = H - 21;
	private static int squad = 1;
	private static Wares.Shelf shelf = Wares.Shelf.GEAR;
	/** The preset that was picked last, until somebody changes something by hand. */
	private static String plan = "balanced";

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
		// Before the fight it is about work, and after that about the squads.
		this.tab = tab.equals("army") ? WarView.truce() ? "jobs" : "squads" : tab;
		if (WarView.slot < 3) squad = WarView.slot + 1;
		ClientMatch.send("show_list", "", 1);
	}

	@Override
	protected Component corner() {
		int prep = WarView.data().getIntOr("prep", 0);
		return prep > 0 ? Component.literal(Style.time(prep)).withColor(GOLD) : Component.literal(Style.time(ClientMatch.running));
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
		for (int i = 0; i < TABS.size(); i++) {
			String id = TABS.get(i);
			float x = 116 + i * 53;
			boolean on = tab.equals(id);
			pill("tab" + i, Component.empty(), x, 6, 51, 18, on, GREEN, () -> turn(id));
			d.item(ICONS[i], x + 10, 15, 12);
			d.fitted(WarView.t("tab." + id), x + 19, 11.5F, 0.85F, 30, on ? 0xFFFFFFFF : GREY);
		}
		d.item("gold_ingot", 336, 15, 13);
		d.text(Component.literal(Integer.toString(WarView.coins())), 344, 10, 1.15F, GOLD);
		box = "";
		List<WarView.Man> all = WarView.squad(-1);
		chosen.retainAll(all.stream().map(WarView.Man::id).collect(Collectors.toSet()));
		switch (tab) {
			case "shop" -> shop();
			case "map" -> map();
			case "squads" -> squads(all);
			default -> jobs(all);
		}
		if (held >= 0 && Math.hypot(mx() - fromX, my() - fromY) >= 3) {
			// Hangs on the mouse, and whoever else was chosen hangs on him.
			float hx = mx(), hy = my();
			face(held, hx - 10, hy - 10, 20, false);
			if (chosen.contains(held) && chosen.size() > 1) d.centeredShadowed(Component.literal("×" + chosen.size()), hx + 13, hy + 5, 0.9F, GOLD);
		}
	}

	/** One line about how it works, and during the truce the button for whoever is done. */
	private void foot(Component how) {
		boolean truce = WarView.truce(), some = !chosen.isEmpty();
		d.fitted(some ? WarView.t("hint.chosen", chosen.size()) : how, LEFT + 2, FOOT + 5, 0.75F, truce ? 260 : W - 2 * LEFT, some ? GOLD : GREY);
		if (!truce) return;
		boolean set = WarView.camp(WarView.side()).getBooleanOr("set", false);
		Component text = set ? WarView.t("ready.wait") : WarView.t("ready");
		if (set) pill("ready", text, W - LEFT - 140, FOOT, 140, 15, true, GREEN, () -> ClientMatch.send("wl_ready", "", 0));
		else big("ready", text, W - LEFT - 140, FOOT, 140, 15, GREEN, () -> ClientMatch.send("wl_ready", "", 0));
	}

	// ------------------------------------------------------------------ who works on what

	private static String planIcon(String id) {
		return switch (id) {
			case "rush" -> "iron_sword";
			case "fort" -> "bricks";
			case "rich" -> "gold_ingot";
			default -> "compass";
		};
	}

	/** What lies in the store of whatever a job brings in, or -1. */
	private static int stock(String job) {
		int[] store = WarView.data().getIntArray("store").orElse(new int[0]);
		if (store.length < 5) return -1;
		return switch (job) {
			case "wood" -> store[0];
			case "iron" -> store[1];
			case "gems" -> store[3];
			default -> -1;
		};
	}

	private void jobs(List<WarView.Man> all) {
		float w = (W - 2 * LEFT - 3 * GAP) / 4, y = TOP;
		for (int i = 0; i < Wares.PLANS.size(); i++) {
			String id = Wares.PLANS.get(i);
			float x = LEFT + i * (w + GAP);
			boolean on = id.equals(plan);
			pill("plan" + i, Component.empty(), x, y, w, 33, on, GOLD, () -> {
				ClientMatch.send("wl_plan", id, 0);
				plan = id;
				chosen.clear();
				UiSounds.play(SoundEvents.NOTE_BLOCK_BIT.value(), 1.2F, 0.5F);
			});
			d.item(planIcon(id), x + 13, y + 16, 17);
			d.fitted(WarView.t("plan." + id), x + 26, y + 5, 0.9F, w - 30, on ? GOLD : TEXT);
			d.wrapped(WarView.t("plan." + id + ".short"), x + 26, y + 15.5F, 0.62F, w - 29, GREY, false);
		}
		y += 33 + GAP;
		float h = (FOOT - 5 - y - GAP) / 2;
		for (int j = 0; j < Wares.JOBS.size(); j++) {
			int job = j;
			String id = Wares.JOBS.get(j);
			float x = LEFT + j % 4 * (w + GAP), by = y + j / 4 * (h + GAP);
			// Whoever hangs on the mouse shows where he would be good.
			boolean fits = held >= 0 && all.stream().anyMatch(m -> m.id() == held && Wares.suits(m.role(), id));
			box("j" + j, x, by, w, h, fits ? GOLD : GREEN);
			List<WarView.Man> in = all.stream().filter(m -> m.job() == job).toList();
			d.round(x + 4, by + 4, 20, 20, 2, HOLE);
			d.item(WarView.jobIcon(id), x + 14, by + 14, 15);
			int stock = stock(id);
			d.fitted(WarView.t("job." + id), x + 28, by + 5, 0.95F, w - (stock < 0 ? 32 : 52), fits ? GOLD : TEXT);
			d.fitted(WarView.t("job." + id + ".short"), x + 28, by + 15.5F, 0.65F, w - 31, GREY);
			if (stock >= 0) d.right(Component.literal(Integer.toString(stock)), x + w - 5, by + 5, 0.85F, GREEN);
			// During the fight only the workers still do this.
			heads(in, "j", x + 5, by + 28, w - 8, h - 31, WarView.truce());
		}
		foot(WarView.t("hint.jobs"));
	}

	// ------------------------------------------------------------------ who goes where

	private void squads(List<WarView.Man> all) {
		float side = 82, w = (W - 2 * LEFT - side - 3 * GAP) / 3, y = TOP, h = FOOT - 5 - TOP;
		for (int s = 1; s < 4; s++) {
			int number = s, color = WarView.SQUAD[s];
			float x = LEFT + (s - 1) * (w + GAP);
			box("s" + s, x, y, w, h, color);
			List<WarView.Man> in = all.stream().filter(m -> m.squad() == number).toList();
			var about = WarView.about(s);
			String order = about.getStringOr("order", "defend");
			d.round(x + 5, y + 6, 18, 18, 3, color);
			d.centered(Component.literal(Integer.toString(s)), x + 14.4F, y + 10.5F, 1.2F, 0xFF10181E);
			d.fitted(WarView.t("squad", s), x + 28, y + 6, 0.95F, w - 62, TEXT);
			int fights = about.getIntOr("fights", 0);
			d.fitted(fights > 0 ? WarView.t("fights") : WarView.t("count", in.size()), x + 28, y + 16, 0.7F, w - 62, fights > 0 ? RED : GREY);
			int armor = about.getIntOr("armor", 0), weapon = about.getIntOr("weapon", 0);
			d.item(armor == 0 ? "leather_chestplate" : Wares.ARMOR.get(armor) + "_chestplate", x + w - 24, y + 15, 13);
			d.item(Wares.WEAPON.get(weapon) + "_sword", x + w - 10, y + 15, 13);
			// Every order is one click away, the one that counts is lit.
			float one = (w - 10 - 4) / 3;
			for (int i = 0; i < Wares.ORDERS.size(); i++) {
				String id = List.of("bed", "defend", "back", "flag0", "flag1", "flag2").get(i);
				float ox = x + 5 + i % 3 * (one + 2), oy = y + 30 + i / 3 * 31;
				pill("order" + s + id, Component.empty(), ox, oy, one, 29, order.equals(id), color, () -> ClientMatch.send("wl_order", id, number), WarView.order(id), WarView.t("order." + id + ".desc").copy().withColor(GREY));
				d.item(WarView.orderIcon(id), ox + one / 2, oy + 10.5F, 14);
				d.fittedCentered(WarView.t("order." + id + ".short"), ox + one / 2, oy + 19.5F, 0.65F, one - 3, order.equals(id) ? 0xFFFFFFFF : GREY);
			}
			if (order.equals("hold") || order.equals("hunt")) d.fittedCentered(WarView.t("now", WarView.order(order)), x + w / 2, y + 93, 0.65F, w - 10, color);
			heads(in, "s", x + 6, y + 102, w - 10, h - 105, true);
		}
		float x = W - LEFT - side;
		List<WarView.Man> in = all.stream().filter(m -> m.squad() == 0).toList();
		box("s0", x, y, side, h, WarView.SQUAD[0]);
		d.item("iron_pickaxe", x + 13, y + 15, 15);
		d.fitted(WarView.t("workers"), x + 24, y + 6, 0.95F, side - 28, TEXT);
		d.fitted(WarView.t("count", in.size()), x + 24, y + 16, 0.7F, side - 28, GREY);
		d.wrapped(WarView.t("workers.desc"), x + 6, y + 32, 0.68F, side - 11, GREY, false);
		heads(in, "s", x + 6, y + 102, side - 10, h - 105, true);
		foot(WarView.t("hint"));
	}

	private void box(String id, float x, float y, float w, float h, int color) {
		boolean in = over(x, y, w, h), ready = held >= 0 || !chosen.isEmpty();
		if (in) box = id;
		float o = widget(id, x, y, w, h, b -> {
			if (chosen.isEmpty()) return;
			put(id, chosen);
			chosen.clear();
		});
		d.round(x, y, w, h, 3, Style.mix(BOARD, ready ? color : HOT, ready ? 0.28F * o : 0.35F * o));
		if (ready) d.frame(x, y, w, h, Style.alpha(color, 0.25F + 0.6F * o));
		if (id.startsWith("s")) d.rect(x + 3, y, w - 6, 1.5F, color);
	}

	private void heads(List<WarView.Man> in, String row, float x, float y, float w, float h, boolean works) {
		if (in.isEmpty()) return;
		if (row.equals("s") && in.size() * 19 <= h + 1) {
			rows(in, x, y, w);
			return;
		}
		float cell = Math.min(24, h);
		while (cell > 7 && (int) (w / cell) * (int) (h / cell) < in.size()) cell -= 0.5F;
		int columns = (int) (w / cell), size = (int) cell - 2;
		for (int i = 0; i < in.size(); i++) {
			WarView.Man m = in.get(i);
			float hx = x + i % columns * cell, hy = y + i / columns * cell;
			String job = Wares.JOBS.get(m.job());
			boolean fits = Wares.suits(m.role(), job), on = chosen.contains(m.id());
			float o = widget(row + "head" + m.id(), hx, hy, cell - 1, cell - 1, b -> grab(m, b), name(m.id()), ShowView.role(m.role()).copy().withColor(ShowView.team(m.team())), good(m.role()), state(m));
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

	/** With room for it everybody gets a line of his own: who he is, what he is, and how he is. */
	private void rows(List<WarView.Man> in, float x, float y, float w) {
		for (int i = 0; i < in.size(); i++) {
			WarView.Man m = in.get(i);
			float ry = y + i * 19;
			float o = widget("shead" + m.id(), x, ry, w, 18, b -> grab(m, b), name(m.id()), ShowView.role(m.role()).copy().withColor(ShowView.team(m.team())), good(m.role()), state(m));
			boolean on = chosen.contains(m.id());
			d.round(x, ry, w, 18, 2, on ? Style.mix(HOLE, GOLD, 0.3F) : Style.mix(HOLE, HOT, o));
			face(m.id(), x + 2, ry + 2, 14, !m.alive());
			d.fitted(name(m.id()), x + 19, ry + 2.5F, 0.75F, w - 22, m.alive() ? TEXT : GREY);
			if (!m.alive()) {
				d.fitted(WarView.t("back_in", Math.max(1, m.away() / 20)), x + 19, ry + 10, 0.6F, w - 22, RED);
				continue;
			}
			d.fitted(ShowView.role(m.role()), x + 19, ry + 9.5F, 0.55F, w - 22, GREY);
			d.rect(x + 19, ry + 15, w - 22, 1.5F, 0xFF05090D);
			d.rect(x + 19, ry + 15, (w - 22) * Math.clamp(m.hp(), 0, 1), 1.5F, m.hp() < 0.35F ? RED : GREEN);
		}
	}

	private void grab(WarView.Man m, int button) {
		if (button < 0) {
			UiSounds.click();
			minecraft.gui.setScreen(new ShowScreen(m.id()));
			return;
		}
		held = m.id();
		fromX = mx();
		fromY = my();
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
		plan = "";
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
		Wares.Shelf[] shelves = Wares.Shelf.values();
		String[] icons = {"iron_chestplate", "beacon", "player_head", "blaze_powder"};
		float w = (W - 2 * LEFT - 3 * GAP) / 4, y = TOP;
		for (int i = 0; i < 4; i++) {
			Wares.Shelf to = shelves[i];
			float x = LEFT + i * (w + GAP);
			pill("shelf" + i, Component.empty(), x, y, w, 22, shelf == to, GOLD, () -> {
				shelf = to;
				turned = age;
			});
			if (to == Wares.Shelf.TROOP) ShowView.face(d, WarView.side() == 1 ? "tr_soldier_blue" : "tr_soldier_red", x + 6, y + 4, 13, -1);
			else d.item(icons[i], x + 13, y + 10.5F, 14);
			d.fitted(WarView.t("shelf." + to.id), x + 25, y + 7, 0.9F, w - 28, shelf == to ? 0xFFFFFFFF : GREY);
		}
		y += 22 + GAP;
		boolean one = shelf == Wares.Shelf.GEAR || shelf == Wares.Shelf.TROOP;
		if (one) {
			d.fitted(WarView.t(shelf == Wares.Shelf.GEAR ? "for" : "into"), LEFT + 4, y + 5.5F, 0.8F, w - 8, GREY);
			for (int s = 1; s <= 3; s++) {
				int which = s;
				float x = LEFT + s * (w + GAP);
				var about = WarView.about(s);
				pill("squad" + s, Component.empty(), x, y, w, 18, squad == s, WarView.SQUAD[s], () -> squad = which);
				d.fitted(WarView.t("squad", s), x + 6, y + 5.5F, 0.85F, 44, WarView.SQUAD[s]);
				int armor = about.getIntOr("armor", 0), weapon = about.getIntOr("weapon", 0);
				d.right(Component.literal(WarView.squad(s).size() + "×"), x + w - 33, y + 5.5F, 0.8F, GREY);
				d.item(armor == 0 ? "leather_chestplate" : Wares.ARMOR.get(armor) + "_chestplate", x + w - 24, y + 9, 12);
				d.item(Wares.WEAPON.get(weapon) + "_sword", x + w - 10, y + 9, 12);
			}
		} else d.fitted(WarView.t(shelf == Wares.Shelf.POWER ? "aim" : "all"), LEFT + 4, y + 5.5F, 0.8F, W - 2 * LEFT - 8, GREY);
		y += 18 + GAP;
		List<Wares.Ware> wares = Wares.of(shelf);
		int columns = wares.size() > 6 ? 4 : 3;
		float cw = (W - 2 * LEFT - (columns - 1) * GAP) / columns, h = (H - 8 - y - GAP) / 2;
		for (int i = 0; i < wares.size(); i++) ware(wares.get(i), LEFT + i % columns * (cw + GAP), y + i / columns * (h + GAP), cw, h, i);
	}

	/** One thing to buy: what it is, what it does, and a button with the price that fills up while there are too few coins. */
	private void ware(Wares.Ware ware, float x, float y, float w, float h, int place) {
		int price = WarView.price(ware, squad), wait = WarView.wait(ware.id());
		boolean done = price < 0, may = !done && WarView.coins() >= price, power = ware.shelf() == Wares.Shelf.POWER, shut = power && WarView.truce();
		int level = ware.id().equals("armor") ? WarView.about(squad).getIntOr("armor", 0) : ware.id().equals("weapon") ? WarView.about(squad).getIntOr("weapon", 0) : WarView.level(ware.id());
		String icon = done ? ware.icon() : ware.id().equals("armor") ? Wares.ARMOR.get(level + 1) + "_chestplate" : ware.id().equals("weapon") ? Wares.WEAPON.get(level + 1) + "_sword" : ware.icon();
		int color = power ? WarView.tone(ware.id()) : ware.shelf() == Wares.Shelf.GEAR || ware.shelf() == Wares.Shelf.TROOP ? WarView.SQUAD[squad] : GREEN;
		float o = widget("ware_" + ware.id(), x, y, w, h, b -> {
			if (power && !shut) {
				// This one needs a place to come down.
				WarView.power = ware.id();
				WarView.pick(4);
				UiSounds.click();
				onClose();
			} else if (done || !may || shut) UiSounds.play(SoundEvents.VILLAGER_NO, 1.2F, 0.5F);
			else ClientMatch.send("wl_buy", ware.id(), squad);
		});
		float in = Style.easeOut((age - turned) * 6 - place * 0.25F);
		if (may && !shut && o > 0) d.round(x - o, y - o, w + 2 * o, h + 2 * o, 3, Style.alpha(color, 0.5F * o));
		d.round(x, y, w, h, 3, Style.mix(BOARD, HOT, may ? o : o * 0.3F));
		d.round(x + 5, y + 5, 24, 24, 3, HOLE);
		d.item(icon, x + 17, y + 17, (18 + 2 * o) * (0.5F + 0.5F * in));
		d.fitted(WarView.t("ware." + ware.id()), x + 34, y + (ware.lasts() ? 7 : 13), 0.95F, w - 38, done ? GREY : TEXT);
		if (ware.lasts()) for (int i = 0; i < ware.levels(); i++) d.rect(x + 34 + i * 9, y + 20, 7, 4, i < level ? GREEN : 0xFF2A4152);
		d.wrapped(WarView.t("ware." + ware.id() + ".desc"), x + 6, y + 34, 0.68F, w - 11, GREY, false);
		float by = y + h - 17, bw = w - 10;
		if (done) {
			d.round(x + 5, by, bw, 13, 2, Style.mix(HOLE, GREEN, 0.15F));
			d.fittedCentered(WarView.t("best"), x + w / 2, by + 3, 0.8F, bw - 4, GREEN);
			return;
		}
		boolean lit = may && !shut && wait == 0;
		d.round(x + 5, by, bw, 13, 2, lit ? Style.mix(HOLE, GOLD, 0.22F + 0.25F * o) : HOLE);
		if (!may) d.rect(x + 5, by + 11.5F, bw * Math.clamp(WarView.coins() / (float) price, 0, 1), 1.5F, 0xFF8A6A2A);
		Component text = wait > 0 ? Component.literal(wait + " s") : Component.literal(Integer.toString(price));
		float half = font.width(text) * 0.9F / 2;
		if (wait == 0) d.item("gold_ingot", x + w / 2 - half - 3, by + 6.5F, 10);
		d.text(text, x + w / 2 - half + (wait == 0 ? 4 : 0), by + 3, 0.9F, lit ? GOLD : GREY);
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
			else if (i == 6) turn(tab.equals("jobs") ? "squads" : "jobs");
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
