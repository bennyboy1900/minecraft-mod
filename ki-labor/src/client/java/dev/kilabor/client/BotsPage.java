package dev.kilabor.client;

import dev.kilabor.lab.Bot;
import dev.kilabor.lab.Group;
import dev.kilabor.lab.Skill;
import dev.kilabor.macro.Quest;
import dev.kilabor.mc.Live;
import dev.kilabor.mc.Session;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;

/** Leaderboards, and everything about a single bot. */
final class BotsPage {
	private static final String[] TABS = {"Gesamt", "Survival", "PvP", "Bewegung", "Speedrun"};
	private static int tab;
	static int chosen;

	private static float share(Bot b, Skill... of) {
		long t = 0, w = 0;
		for (Skill s : of) {
			t += b.tries[s.ordinal()];
			w += b.wins[s.ordinal()];
		}
		return t == 0 ? 0 : w / (float) t;
	}

	private static double fast(Bot b) {
		return b.fastest > 0 ? 1e7 - b.fastest : b.steps;
	}

	static ToDoubleFunction<Bot> by(int tab) {
		return switch (tab) {
			case 1 -> b -> b.longest;
			case 2 -> b -> share(b, Skill.DUEL, Skill.TEAM, Skill.FFA);
			case 3 -> b -> share(b, Skill.RUN, Skill.JUMP, Skill.BRIDGE, Skill.MLG, Skill.CLUTCH, Skill.TOWER);
			case 4 -> BotsPage::fast;
			default -> b -> b.tries() == 0 ? 0 : b.wins() / (double) b.tries();
		};
	}

	private static String value(Bot b, int tab) {
		return switch (tab) {
			case 1 -> b.longest == 0 ? "–" : Look.time(b.longest);
			case 4 -> b.fastest > 0 ? Look.time(b.fastest) : b.steps + "/" + LabScreen.group().config.quest.path.size();
			default -> Look.percent(by(tab).applyAsDouble(b));
		};
	}

	void draw(LabScreen t) {
		Pen d = t.d;
		Group g = LabScreen.group();
		t.groups(34);
		Bot[] bots = g.bots;
		if (chosen >= bots.length) chosen = 0;
		t.board(10, 54, 226, 231);
		// Only what a fighter is measured by.
		int[] shown = {0, 2, 3};
		t.chips("rank", new String[]{TABS[0], TABS[2], TABS[3]}, 16, 60, 214, tab == 0 ? 0 : tab == 2 ? 1 : 2, k -> tab = shown[k]);
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < bots.length; i++) order.add(i);
		ToDoubleFunction<Bot> by = by(tab);
		double[] v = new double[bots.length];
		for (int i = 0; i < v.length; i++) v[i] = by.applyAsDouble(bots[i]);
		order.sort((a, b) -> Double.compare(v[b], v[a]));
		double top = Math.max(1e-6, v[order.getFirst()]);
		t.scroll("bots" + tab, 16, 78, 214, 202, y -> {
			for (int k = 0; k < order.size(); k++) {
				int i = order.get(k);
				float ry = y + k * 16;
				if (!t.visible(ry, 15)) continue;
				boolean on = i == chosen;
				float o = t.spot("bot" + i, 16, ry, 209, 15, b -> {
					Sound.click();
					chosen = i;
				});
				d.round(16, ry, 209, 15, 2, on ? Look.CHOSEN : Look.mix(Look.BOARD, Look.HOVER, o));
				d.right(Integer.toString(k + 1), 32, ry + 4, 0.8F, k < 3 ? Look.GOLD : Look.GREY);
				d.fitted(bots[i].name, 38, ry + 4, 0.9F, 48, on ? 0xFFFFFFFF : Look.TEXT);
				float part = tab == 4 ? bots[i].fastest > 0 ? 1 : bots[i].steps / (float) g.config.quest.path.size() : (float) (v[i] / Math.max(top, tab == 1 ? top : 1));
				d.rect(90, ry + 6, 76, 3, Look.HOLE);
				d.rect(90, ry + 6, 76 * Math.clamp(part, 0, 1), 3, g.config.color);
				d.right(value(bots[i], tab), 221, ry + 4, 0.8F, Look.TEXT);
			}
			return order.size() * 16F;
		});

		Bot b = bots[chosen];
		boolean all = LabScreen.all();
		t.board(240, 54, 232, 231);
		d.text(b.name, 249, 61, 1.5F, Look.TEXT);
		String family = b.parent >= 0 && b.parent < bots.length ? "Nachkomme von " + bots[b.parent].name + ", seit Generation " + b.born : "Aus der ersten Generation";
		if (all) d.fitted(family + (b.children > 0 ? " · " + b.children + " Nachkommen" : ""), 249, 77, 0.75F, 214, Look.GREY);
		String[][] rows = !all ? new String[][]{{"Versuche", Look.number(b.tries())}, {"Geschafft", b.tries() == 0 ? "–" : Look.percent(b.wins() / (double) b.tries())},
				{"PvP-Siege", Look.number(b.kills)}, {"Trefferquote", b.swings == 0 ? "–" : Look.percent(b.hits / (double) b.swings)},
				{"Längste Combo", b.bestCombo + " Treffer"}, {"Längstes Leben", b.longest == 0 ? "–" : Look.time(b.longest)}} : new String[][]{
				{"Versuche", Look.number(b.tries())}, {"Geschafft", b.tries() == 0 ? "–" : Look.percent(b.wins() / (double) b.tries())},
				{"PvP-Siege", Look.number(b.kills)}, {"Trefferquote", b.swings == 0 ? "–" : Look.percent(b.hits / (double) b.swings)},
				{"Kritische Treffer", b.hits == 0 ? "–" : Look.percent(b.crits / (double) b.hits)}, {"Sprint-Treffer (W-Tap)", b.hits == 0 ? "–" : Look.percent(b.sprintHits / (double) b.hits)},
				{"Längste Combo", b.bestCombo + " Treffer"}, {"Schildblocks", Look.number(b.blocks)},
				{"Schaden gegeben/genommen", b.taken == 0 ? "–" : Look.one(b.dealt / b.taken) + " zu 1"}, {"Schnellste Brücke", b.bridge == 0 ? "–" : Look.one(b.bridge) + " Blöcke/s"},
				{"Längstes Leben", b.longest == 0 ? "–" : Look.time(b.longest)}, {"Weitester Schritt", b.steps == 0 ? "–" : g.config.quest.path.get(Math.min(b.steps, g.config.quest.path.size()) - 1).title}};
		for (int i = 0; i < rows.length; i++) {
			float x = 249 + i % 2 * 110, y = (all ? 90 : 92) + i / 2 * (all ? 13 : 17), w = 104;
			d.fitted(rows[i][0], x, y, 0.72F, w - d.width(rows[i][1], 0.75F) - 4, Look.GREY);
			d.right(rows[i][1], x + w, y, 0.75F, Look.TEXT);
		}
		if (all) t.head("Charakter (vererbbar)", 249, 172);
		if (all) for (int i = 0; i < b.genes.length; i++) {
			float x = 249 + i % 2 * 110, y = 183 + i / 2 * 11, v0 = t.glide("gene" + i, b.genes[i] / 2);
			t.spot("gene" + i, x, y - 2, 104, 11, k -> {
			}, "Ein Eingang aller Netze. Was er bewirkt, entsteht erst beim Lernen,", "der Name ist nur eine Merkhilfe.");
			d.text("Gen " + (char) ('A' + i), x, y, 0.72F, Look.GREY);
			d.rect(x + 32, y + 2, 70, 2, Look.HOLE);
			d.rect(x + 67, y, 0.5F, 6, 0xFF3C5A70);
			d.rect(v0 < 0 ? x + 67 + 35 * v0 : x + 67, y + 2, 35 * Math.abs(v0), 2, g.config.color);
		}
		t.head(all ? "Leistung gegenüber der Gruppe, je Generation" : "So gut war er im Vergleich zu den anderen", 249, all ? 219 : 150);
		float[] xs = new float[b.past.length];
		int from = g.last().number - xs.length + 1;
		for (int i = 0; i < xs.length; i++) xs[i] = from + i;
		Chart.draw(t, List.of(new Chart.Line("Leistung", g.config.color, xs, b.past)), 246, all ? 226 : 160, 220, all ? 38 : 98, 0, 0, Look::one, v1 -> "Generation " + Math.round(v1));
		int at = -1;
		List<Session.View> live = Live.views;
		if (Live.group == g && !Live.duel) for (int i = 0; i < live.size() && at < 0; i++) if (live.get(i).bot() == chosen) at = i;
		int index = at;
		t.button("watch", at >= 0 ? "Zuschauen" : "Beim Üben zuschauen", 249, 266, 104, 15, () -> {
			if (index >= 0) {
				t.minecraft().gui.setScreen(null);
				Follow.start(index);
			} else t.go(Page.WORLDS);
		});
		t.button("fight", "Gegen " + b.name + " kämpfen", 359, 266, 104, 15, () -> t.go(Page.DUEL));
	}
}
