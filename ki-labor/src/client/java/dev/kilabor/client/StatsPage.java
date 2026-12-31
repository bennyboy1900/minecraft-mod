package dev.kilabor.client;

import dev.kilabor.lab.Exam;
import dev.kilabor.lab.Group;
import dev.kilabor.lab.Lab;
import dev.kilabor.lab.Masters;
import dev.kilabor.lab.Skill;
import dev.kilabor.lab.Snapshot;
import dev.kilabor.lab.Tournament;
import dev.kilabor.macro.Deed;
import dev.kilabor.macro.Item;
import dev.kilabor.macro.Lore;
import dev.kilabor.mc.Live;
import dev.kilabor.sim.Kit;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** How the bots have developed, and against whom they stand how. */
final class StatsPage {
	private static int tab, skill = -1, measure;
	/** What the simple menu has. */
	private static final int[] FEW = {0, 1, 6, 7};
	private static int genA = 0, genB = -1, kit;
	private static volatile Exam.Score score;
	private static volatile boolean comparing;
	private static float forgetAt = -9;
	private static String compared = "";

	static float mean(Snapshot s) {
		float sum = 0;
		int n = 0;
		for (float v : s.score) if (v >= 0) {
			sum += v;
			n++;
		}
		return n == 0 ? 0 : sum / n;
	}

	void draw(LabScreen t) {
		t.groups(34);
		t.board(10, 54, 462, 231);
		if (!LabScreen.all()) {
			int at = 0;
			for (int i = 0; i < FEW.length; i++) if (FEW[i] == tab) at = i;
			tab = FEW[at];
			t.chips("few", new String[]{"Fortschritt", "Fähigkeiten", "Entdeckungen", "Turnier"}, 18, 60, 446, at, k -> tab = FEW[k]);
		} else t.chips("stats", new String[]{"Lernkurve", "Fähigkeiten", "Gruppen", "Generationen", "Strategien", "Meister", "Wissen", "Turnier"}, 18, 60, 446, tab, k -> tab = k);
		Group g = LabScreen.group();
		switch (tab) {
			case 0 -> curve(t, g);
			case 1 -> skills(t, g);
			case 2 -> groups(t);
			case 3 -> generations(t, g);
			case 4 -> strategy(t, g);
			case 5 -> masters(t, g);
			case 6 -> knowledge(t, g);
			default -> tournament(t);
		}
	}

	private void curve(LabScreen t, Group g) {
		Pen d = t.d;
		t.head("So oft klappt eine Übung", 18, 81);
		List<Float> c = g.curve;
		int n = c.size();
		float[] xs = new float[n], ys = new float[n];
		for (int i = 0; i < n; i++) {
			xs[i] = (i + 1F) * g.every;
			ys[i] = c.get(Math.min(i, c.size() - 1));
		}
		Chart.draw(t, List.of(new Chart.Line("Erfolg", g.config.color, xs, Chart.smooth(ys, Math.min(6, n / 20)))), 16, 92, 220, 150, 0, 1, Look::percent, v -> Look.number(v) + " Versuche");
		t.head("Spielstärke im 1 gegen 1", 246, 81);
		Chart.draw(t, List.of(line(g, s -> s.elo)), 244, 92, 222, 150, 0, 0, v -> Look.number(v), v -> "Generation " + Math.round(v));
		d.wrapped("Die Übungen werden mit der Zeit schwerer. Deshalb kann die linke Kurve auch mal fallen, obwohl die Bots besser werden. Rechts zählen nur die Kämpfe gegeneinander.", 18, 252, 0.85F, 446, Look.GREY);
	}

	private static Chart.Line line(Group g, Function<Snapshot, Float> value) {
		List<Snapshot> all = g.generations.stream().filter(s -> s.number > 0).toList();
		float[] xs = new float[all.size()], ys = new float[xs.length];
		for (int i = 0; i < xs.length; i++) {
			xs[i] = all.get(i).number;
			ys[i] = value.apply(all.get(i));
		}
		return new Chart.Line(g.config.name, g.config.color, xs, ys);
	}

	private static Chart.Line exam(Group g, Skill s) {
		List<Snapshot> all = g.generations.stream().filter(k -> k.score[s.ordinal()] >= 0).toList();
		float[] xs = new float[all.size()], ys = new float[xs.length];
		for (int i = 0; i < xs.length; i++) {
			xs[i] = all.get(i).number;
			ys[i] = all.get(i).score[s.ordinal()];
		}
		return new Chart.Line(g.config.name, g.config.color, xs, Chart.smooth(ys, 1));
	}

	private void skills(LabScreen t, Group g) {
		Pen d = t.d;
		if (skill >= 0) {
			Skill s = Skill.values()[skill];
			d.item(s.icon, 26, 87, 14);
			d.text(s.title, 38, 82, 1.1F, Look.TEXT);
			t.button("all", "Alle zeigen", 404, 79, 60, 14, () -> skill = -1);
			List<Chart.Line> lines = new ArrayList<>();
			for (Group o : LabScreen.fighters()) lines.add(exam(o, s));
			Chart.draw(t, lines, 18, 100, 446, 160, 0, 1, Look::percent, v -> "Generation " + Math.round(v));
			d.fitted("Die Prüfung ist für jede Generation und jede Gruppe dieselbe, darum sind die Werte vergleichbar.", 18, 268, 0.75F, 446, Look.GREY);
			return;
		}
		for (Skill s : Skill.values()) {
			int i = s.ordinal();
			float x = 18 + i % 4 * 112, y = 80 + i / 4 * 49, w = 109, h = 46;
			float o = t.spot("sk" + i, x, y, w, h, b -> {
				Sound.click();
				skill = i;
			});
			d.round(x, y, w, h, 2, Look.mix(Look.HOLE, Look.ROW, o));
			d.item(s.icon, x + 9, y + 9, 11);
			d.fitted(s.title, x + 17, y + 6, 0.75F, w - 50, Look.TEXT);
			float v = g.score[i];
			d.right(v < 0 ? "–" : Look.percent(v), x + w - 5, y + 5, 0.95F, v < 0 ? Look.GREY : Look.TEXT);
			Chart.Line l = exam(g, s);
			d.rect(x + 5, y + h - 5, w - 10, 0.5F, 0xFF3A5060);
			if (l.xs().length < 2) {
				d.centered(v < 0 ? "wird nicht geübt" : "", x + w / 2, y + 26, 0.7F, 0xFF5F7380);
				continue;
			}
			float from = l.xs()[0], to = l.xs()[l.xs().length - 1], ox = 0, oy = 0;
			for (int k = 0; k < l.xs().length; k++) {
				float cx = x + 5 + (w - 10) * (l.xs()[k] - from) / (to - from), cy = y + h - 6 - 24 * l.ys()[k];
				if (k > 0) d.line(ox, oy, cx, cy, 1.2F, g.config.color);
				ox = cx;
				oy = cy;
			}
		}
		d.wrapped("Anklicken für die große Ansicht mit allen Gruppen.", 246, 236, 0.75F, 210, Look.GREY);
	}

	private void groups(LabScreen t) {
		String[] names = {"Können", "Spielstärke", "Überlebenszeit", "Schritte"};
		t.chips("measure", names, 18, 80, 240, measure, k -> measure = k);
		List<Group> all = LabScreen.fighters();
		List<Chart.Line> lines = new ArrayList<>();
		for (Group g : all) lines.add(line(g, switch (measure) {
			case 0 -> StatsPage::mean;
			case 1 -> s -> s.elo;
			case 2 -> s -> s.survival / 1200;
			default -> s -> s.milestones;
		}));
		Chart.draw(t, lines, 18, 100, 446, 100, 0, measure == 0 ? 1 : 0, measure == 0 ? Look::percent : measure == 1 ? v -> Look.number(v) : measure == 2 ? v -> Look.one(v) + " min" : Look::one, v -> "Generation " + Math.round(v));
		String[] head = {"Gruppe", "Generation", "Versuche", "Können", "Elo", "Ø Leben", "Durchgespielt", "Phase"};
		float[] x = {18, 150, 205, 262, 305, 352, 418, 464};
		for (int i = 0; i < head.length; i++) if (i == 0) t.d.text(head[i], x[i], 207, 0.7F, Look.GREY);
		else t.d.right(head[i], x[i], 207, 0.7F, Look.GREY);
		t.d.rect(18, 215, 446, 0.5F, Look.EDGE);
		t.scroll("table", 18, 217, 448, 64, y -> {
			for (int k = 0; k < all.size(); k++) {
				Group g = all.get(k);
				float ry = y + k * 13;
				t.d.dot(22, ry + 6, 2.4F, g.config.color);
				String[] v = {g.config.name, Integer.toString(g.last().number), Look.number(g.tries()), Look.percent(g.overall()), Integer.toString(Math.round(g.elo)), g.survival == 0 ? "–" : Look.time(g.survival), Look.number(g.victories), Integer.toString(g.phase())};
				for (int i = 0; i < v.length; i++) if (i == 0) t.d.fitted(v[i], 28, ry + 3, 0.85F, 78, Look.TEXT);
				else t.d.right(v[i], x[i], ry + 3, 0.8F, Look.TEXT);
			}
			return all.size() * 13F;
		});
	}

	private void generations(LabScreen t, Group g) {
		Pen d = t.d;
		List<Snapshot> kept = LabScreen.kept(g);
		Snapshot a = LabScreen.kept(g, genA), b = genB < 0 ? kept.getLast() : LabScreen.kept(g, genB);
		t.slider("ga", "Erste", "Generation " + a.number, 18, 80, 216, kept.indexOf(a), kept.size(), i -> genA = kept.get(i).number);
		t.slider("gb", "Zweite", "Generation " + b.number, 248, 80, 216, kept.indexOf(b), kept.size(), i -> genB = i == kept.size() - 1 ? -1 : kept.get(i).number);
		// Both values of every skill on one line.
		int first = Live.COLORS[0], second = Live.COLORS[1];
		d.dot(21, 111, 2.2F, first);
		d.text("Generation " + a.number, 26, 108, 0.72F, Look.TEXT);
		d.dot(91, 111, 2.2F, second);
		d.text("Generation " + b.number, 96, 108, 0.72F, Look.TEXT);
		int row = 0;
		for (Skill s : Skill.values()) {
			float va = a.score[s.ordinal()], vb = b.score[s.ordinal()];
			if (vb < 0 && va < 0) continue;
			float y = 119 + row++ * 12.4F, x0 = 104, w = 110, pa = t.glide("da" + s, Math.max(0, va)), pb = t.glide("db" + s, Math.max(0, vb));
			d.fitted(s.title, 18, y, 0.75F, 80, Look.GREY);
			d.rect(x0, y + 3, w, 0.5F, Look.GRID);
			d.rect(x0 + w * Math.min(pa, pb), y + 2.5F, w * Math.abs(pa - pb), 1.5F, 0xFF3C5A70);
			d.dot(x0 + w * pa, y + 3.2F, 2.4F, first);
			d.dot(x0 + w * pb, y + 3.2F, 2.4F, second);
			t.spot("cmp" + s, 18, y - 2, 200, 12, k -> {
			}, s.title, "Generation " + a.number + ": " + (va < 0 ? "ungeübt, wie 0 %" : Look.percent(va)), "Generation " + b.number + ": " + Look.percent(vb));
		}
		t.head("Direkter Vergleich im 1 gegen 1", 248, 108);
		Kit.Preset[] kits = {Kit.Preset.SWORD, Kit.Preset.AXE, Kit.Preset.SHIELD, Kit.Preset.BOW};
		t.chips("ckit", new String[]{"Schwert", "Axt", "Schild", "Bogen"}, 248, 118, 216, kit, k -> kit = k);
		String now = g.id + a.number + "/" + b.number + "/" + kit;
		t.big("fight", comparing ? "Sie kämpfen gerade" : "100 Kämpfe austragen", 248, 138, 216, 22, !comparing && a != b, Look.GREEN, () -> {
			comparing = true;
			score = null;
			compared = now;
			Lab lab = LabScreen.lab();
			Exam.Side sa = new Exam.Side(g, a, g.best(Skill.DUEL)), sb = new Exam.Side(g, b, g.best(Skill.DUEL));
			Thread.ofPlatform().daemon().name("KI-Labor Vergleich").start(() -> {
				try {
					score = Exam.compare(sa, sb, kits[kit], 100, lab.pool(), lab.threads);
				} catch (RuntimeException e) {
					lab.problem = "Vergleich abgebrochen, bitte noch einmal versuchen";
				} finally {
					comparing = false;
				}
			});
		}, "In der Simulation, dauert wenige Sekunden");
		Exam.Score r = score;
		if (r != null && compared.equals(now)) {
			float all = Math.max(1, r.a + r.b + r.draws), wa = 216 * r.a / all, wd = 216 * r.draws / all;
			d.rect(248, 168, Math.max(0, wa - 1), 9, first);
			d.rect(248 + wa, 168, Math.max(0, wd - 1), 9, 0xFF3C5A70);
			d.rect(248 + wa + wd, 168, 216 - wa - wd, 9, second);
			d.text(r.a + " Siege", 248, 181, 0.85F, Look.TEXT);
			d.centered(r.draws + " unentschieden", 356, 181, 0.8F, Look.GREY);
			d.right(r.b + " Siege", 464, 181, 0.85F, Look.TEXT);
			String[][] rows = {{Look.percent(r.hits[0]), "Trefferquote", Look.percent(r.hits[1])}, {Look.percent(r.crits[0]), "Kritische Treffer", Look.percent(r.crits[1])}, {Look.one(r.combo[0]), "Ø längste Combo", Look.one(r.combo[1])}};
			for (int i = 0; i < 3; i++) {
				d.text(rows[i][0], 248, 195 + i * 11, 0.8F, Look.TEXT);
				d.centered(rows[i][1], 356, 195 + i * 11, 0.75F, Look.GREY);
				d.right(rows[i][2], 464, 195 + i * 11, 0.8F, Look.TEXT);
			}
		} else d.wrapped(comparing ? "Einen Moment …" : "Lässt beide Generationen mit gleicher Ausrüstung gegeneinander antreten.", 248, 170, 0.8F, 216, Look.GREY);
		t.button("pin", b.pinned ? "Nicht mehr festhalten" : "Zweite dauerhaft behalten", 248, 246, 106, 15, () -> {
			b.pinned = !b.pinned;
			LabScreen.lab().save(g);
		}, "Alte Generationen werden mit der Zeit ausgedünnt,", "festgehaltene bleiben immer erhalten");
		t.button("restore", "Zur zweiten zurückkehren", 358, 246, 106, 15, b != kept.getLast() && !g.running, () -> {
			g.restore(b);
			LabScreen.lab().save(g);
			t.say("Die Gruppe macht ab Generation " + b.number + " weiter", Look.GREEN);
		}, g.running ? "Erst das Training pausieren" : "Das Training macht mit diesem Stand weiter,", "alle Generationen bleiben erhalten");
		d.fitted(kept.size() + " von " + g.generations.size() + " Generationen sind noch spielbar gespeichert.", 248, 268, 0.72F, 216, Look.GREY);
	}

	private void strategy(LabScreen t, Group g) {
		Pen d = t.d;
		int good = Live.COLORS[0], bad = Live.COLORS[1];
		t.head("Was Gewinner im PvP anders machen", 18, 81);
		d.dot(21, 95, 2.2F, good);
		d.text("Gewinner", 26, 92, 0.72F, Look.TEXT);
		d.dot(68, 95, 2.2F, bad);
		d.text("Verlierer", 73, 92, 0.72F, Look.TEXT);
		String[] names = {"Trefferquote", "Kritische Treffer", "Sprint-Treffer", "Schildblocks", "Längste Combo"};
		for (int i = 0; i < 5; i++) {
			float y = 106 + i * 17, a = g.winner[i], b = g.loser[i], most = i < 3 ? 1 : Math.max(1, Math.max(a, b) * 1.15F), x = 98, w = 90;
			d.fitted(names[i], 18, y, 0.75F, 76, Look.GREY);
			d.rect(x, y + 3, w, 0.5F, Look.GRID);
			float pa = t.glide("wa" + i, a / most), pb = t.glide("wb" + i, b / most);
			d.rect(x + w * Math.min(pa, pb), y + 2.5F, w * Math.abs(pa - pb), 1.5F, 0xFF3C5A70);
			d.dot(x + w * pb, y + 3.2F, 2.4F, bad);
			d.dot(x + w * pa, y + 3.2F, 2.4F, good);
			d.right((i < 3 ? Look.percent(a) : Look.one(a)), 218, y, 0.75F, Look.TEXT);
			t.spot("st" + i, 18, y - 3, 202, 15, k -> {
			}, names[i], "Gewinner: " + (i < 3 ? Look.percent(a) : Look.one(a)), "Verlierer: " + (i < 3 ? Look.percent(b) : Look.one(b)));
		}
		int best = 0;
		float gap = -1;
		for (int i = 0; i < 5; i++) {
			float diff = Math.abs(g.winner[i] - g.loser[i]) / Math.max(0.05F, g.winner[i] + g.loser[i]);
			if (diff > gap) {
				gap = diff;
				best = i;
			}
		}
		if (g.duels > 100) d.wrapped("Den größten Unterschied macht gerade: " + names[best] + ".", 18, 194, 0.85F, 200, Look.TEXT);
		else d.wrapped("Dafür müssen sie erst eine Weile kämpfen.", 18, 194, 0.85F, 200, Look.GREY);
		t.head("Gesammelt, alle Leben zusammen", 18, 218);
		Item[] items = {Item.LOG, Item.COBBLE, Item.COAL, Item.IRON, Item.DIAMOND, Item.OBSIDIAN, Item.PEARL};
		String[] icons = {"oak_log", "cobblestone", "coal", "iron_ingot", "diamond", "obsidian", "ender_pearl"};
		for (int i = 0; i < items.length; i++) {
			float x = 24 + i % 4 * 51, y = 238 + i / 4 * 22;
			d.item(icons[i], x, y, 12);
			d.fitted(Look.number(g.resources[items[i].ordinal()]), x + 9, y - 3, 0.75F, 38, Look.TEXT);
		}
		t.head("Wofür sie sich im Survival entscheiden", 240, 81);
		long sum = 0;
		List<Deed> order = new ArrayList<>(List.of(Deed.values()));
		order.sort((a, b) -> Long.compare(g.deeds[b.ordinal()], g.deeds[a.ordinal()]));
		for (long v : g.deeds) sum += v;
		long total = Math.max(1, sum), top = Math.max(1, g.deeds[order.getFirst().ordinal()]);
		t.scroll("deeds", 240, 91, 226, 186, y -> {
			for (int i = 0; i < order.size(); i++) {
				Deed k = order.get(i);
				float ry = y + i * 11, w = 96 * g.deeds[k.ordinal()] / (float) top;
				if (!t.visible(ry, 11)) continue;
				d.fitted(Character.toUpperCase(k.title.charAt(0)) + k.title.substring(1), 240, ry + 1, 0.75F, 88, Look.GREY);
				d.rect(332, ry + 2.5F, w, 4, g.config.color);
				d.right(Look.percent(g.deeds[k.ordinal()] / (double) total), 460, ry + 1, 0.75F, Look.TEXT);
			}
			return order.size() * 11F;
		});
	}

	/** Whoever came first in something, and what the others take over from it. */
	private void masters(LabScreen t, Group g) {
		Pen d = t.d;
		t.head("Platz 1 in jeder Fähigkeit", 18, 81);
		for (Skill s : Skill.values()) {
			int i = s.ordinal();
			float x = 18 + i % 2 * 150, y = 91 + i / 2 * 26;
			Masters.Run r = g.masters.first(s);
			d.round(x, y, 147, 24, 2, Look.HOLE);
			d.item(s.icon, x + 12, y + 12, 14);
			d.fitted(s.title, x + 25, y + 4, 0.7F, 118, Look.GREY);
			if (r == null) {
				d.fitted("Noch niemand", x + 25, y + 13, 0.8F, 118, 0xFF5F7380);
				continue;
			}
			d.fitted(r.who, x + 25, y + 13, 0.9F, 60, Look.GOLD);
			d.right("Generation " + r.generation, x + 142, y + 14, 0.68F, Look.TEXT);
			if (r.idea) d.right("neue Idee", x + 142, y + 4.5F, 0.65F, Look.GREEN);
			int n = g.masters.count(s);
			t.spot("master" + i, x, y, 147, 24, k -> {
			}, s.title + ": " + r.who, r.steps + " Entscheidungen gespeichert" + (s.brain == dev.kilabor.lab.Brain.FIGHT && s != Skill.BOSS || s.brain == dev.kilabor.lab.Brain.PLAN ? "" : ", Schwierigkeit " + Math.round(r.level * 100) + " %"), n == 1 ? "Ein Versuch dient als Vorbild" : "Die " + n + " besten Versuche dienen als Vorbild");
		}
		t.head("So entwickeln sie sich weiter", 328, 81);
		float y = 93;
		y += d.wrapped("Die besten Versuche werden Schritt für Schritt gespeichert. Beim Lernen schauen sich alle anderen ab, was dort funktioniert hat.", 328, y, 0.8F, 138, Look.TEXT) + 6;
		y += d.wrapped("In " + g.config.ideas + " von 100 Versuchen folgt ein Bot absichtlich einem ungewöhnlichen Einfall. Geht es schief, zählt es nicht. Klappt es besser als bisher, wird es zum Vorbild.", 328, y, 0.8F, 138, Look.TEXT) + 8;
		String[][] rows = {{"Ausprobiert", Look.number(g.experiments.get())}, {"Davon übernommen", Look.number(g.masters.ideas)}};
		for (String[] r : rows) {
			d.text(r[0], 328, y, 0.8F, Look.GREY);
			d.right(r[1], 466, y, 0.85F, Look.TEXT);
			y += 12;
		}
		if (!g.config.copyBest) d.wrapped("Unter „Training“ ist „Vom Ersten lernen“ gerade ausgeschaltet.", 328, y + 4, 0.75F, 138, Look.GOLD);
	}

	/** What the group has found out by itself. What is missing stays a question mark, also for the player. */
	private void knowledge(LabScreen t, Group g) {
		Pen d = t.d;
		List<Lore.Find> finds = g.lore.finds;
		int all = Lore.secrets(g.config.quest), n = Math.min(all, finds.size());
		t.head("Selbst herausgefunden: " + n + " von " + all, 18, 81);
		d.bar(18, 91, 292, 3, n / (float) all, g.config.color);
		t.scroll("lore", 18, 98, 300, 180, y -> {
			for (int i = 0; i < all; i++) {
				float x = 18 + i % 2 * 147, ry = y + i / 2 * 22;
				if (!t.visible(ry, 22)) continue;
				d.round(x, ry, 144, 20, 2, Look.HOLE);
				if (i >= n) {
					d.centered("?", x + 11, ry + 6, 1, 0xFF4A5F6C);
					d.fitted("Noch unbekannt", x + 23, ry + 6.5F, 0.75F, 116, 0xFF5F7380);
					continue;
				}
				Lore.Find f = finds.get(i);
				d.item(Lore.icon(f.what()), x + 11, ry + 10, 13);
				d.fitted(Lore.title(f.what()), x + 23, ry + 3.5F, 0.75F, 117, Look.TEXT);
				d.fitted(f.who() + ", Generation " + f.generation(), x + 23, ry + 12, 0.62F, 117, Look.GREY);
				t.spot("lore" + i, x, ry, 144, 20, k -> {
				}, Lore.title(f.what()), "Entdeckt von " + f.who() + " in Generation " + f.generation(), "nach " + Look.number(f.attempts()) + " Versuchen der Gruppe");
			}
			return (all + 1) / 2 * 22F;
		});
		t.head("Hat nicht funktioniert", 328, 81);
		d.fitted(Look.number(g.lore.failures) + " Sackgassen gemerkt", 328, 91, 0.72F, 138, Look.GREY);
		float y = 103;
		for (String m : g.lore.misses) {
			if (y > 220) break;
			d.fitted(m, 328, y, 0.72F, 138, Look.TEXT);
			y += 10;
		}
		if (g.lore.failures == 0) d.wrapped("Noch nichts ausprobiert.", 328, y, 0.8F, 138, Look.GREY);
		d.wrapped("Die Gruppe beginnt ohne Wissen. Was einer entdeckt, können danach alle.", 328, 238, 0.75F, 138, Look.GREY);
		boolean sure = t.age - forgetAt < 3;
		t.button("forget", sure ? "Wirklich alles vergessen?" : "Alles vergessen", 328, 262, 138, 15, () -> {
			if (sure) {
				g.lore.clear();
				LabScreen.lab().save(g);
				t.say(g.config.name + " weiß wieder gar nichts", Look.GREEN);
				forgetAt = -9;
			} else forgetAt = t.age;
		}, "Löscht nur das Wissen über die Welt.", "Kämpfen und Bewegen bleiben gelernt.");
	}

	private static final List<Kit.Preset> cups = List.of(Kit.Preset.ALL, Kit.Preset.MACE, Kit.Preset.SPEAR_MACE, Kit.Preset.SPEAR, Kit.Preset.CART, Kit.Preset.TOTEM, Kit.Preset.SWORD, Kit.Preset.SHIELD, Kit.Preset.AXE, Kit.Preset.BOW, Kit.Preset.FULL, Kit.Preset.FISTS);
	private static int cup;

	private void tournament(LabScreen t) {
		Pen d = t.d;
		Lab lab = LabScreen.lab();
		Tournament now = lab.tournament;
		boolean busy = now != null && now.champion == null && now.problem.isEmpty();
		List<Exam.Side> all = new ArrayList<>(lab.champions());
		boolean alone = all.size() < 3;
		if (alone) {
			// With few groups their earlier generations fill the table.
			for (Group g : lab.groups) {
				List<Snapshot> kept = LabScreen.kept(g);
				int want = 8 / lab.groups.size();
				for (int i = 1; i < want && kept.size() > want; i++) all.add(new Exam.Side(g, kept.get((kept.size() - 1) * (want - i) / want), g.best(Skill.DUEL)));
			}
		}
		t.big("cup", busy ? "Das Turnier läuft" : "Turnier starten", 18, 80, 130, 22, !busy && all.size() > 1, Look.GOLD, () -> lab.tournament(all, cups.get(cup), 40), "K.-o.-System, je 40 Kämpfe pro Paarung");
		t.slider("cupkit", "Kit für alle", cups.get(cup).title, 156, 92, 180, cup, cups.size(), i -> cup = i);
		d.wrapped(alone ? "Es treten auch frühere Generationen an. Ab drei Gruppen spielt jede mit ihrem besten Bot." : "Jede Gruppe schickt ihren besten Bot.", 156, 80, 0.8F, 300, Look.GREY);
		if (now == null) return;
		if (!now.problem.isEmpty()) d.text(now.problem, 18, 112, 0.85F, Look.GOLD);
		int rounds = now.rounds.size();
		float w = Math.min(130, 446F / Math.max(1, rounds + (now.champion == null ? 0 : 1)) - 6);
		for (int r = 0; r < rounds; r++) {
			var pairs = now.rounds.get(r);
			float part = 164F / pairs.size();
			for (int i = 0; i < pairs.size(); i++) {
				Tournament.Pair p = pairs.get(i);
				float x = 18 + r * (w + 6), y = 112 + part * (i + 0.5F) - 14;
				d.round(x, y, w, 28, 2, Look.HOLE);
				for (int k = 0; k < 2; k++) {
					Exam.Side s = k == 0 ? p.a : p.b;
					float ry = y + 2 + k * 13;
					if (s == null) {
						d.text("Freilos", x + 12, ry + 3, 0.75F, 0xFF5F7380);
						continue;
					}
					boolean won = p.winner == s;
					if (won) d.round(x + 1, ry - 1, w - 2, 13, 1, Look.CHOSEN);
					d.dot(x + 6, ry + 5.5F, 2, s.group().config.color);
					d.fitted(s.name(), x + 12, ry + 2.5F, 0.78F, w - 32, won || p.winner == null ? Look.TEXT : Look.GREY);
					if (p.score != null) d.right(Integer.toString(k == 0 ? p.score.a : p.score.b), x + w - 5, ry + 2.5F, 0.8F, Look.TEXT);
				}
			}
		}
		if (now.champion != null) {
			float x = 18 + rounds * (w + 6);
			d.item("totem_of_undying", x + w / 2, 176, 26 + 2 * (float) Math.sin(t.age * 3));
			d.fittedCentered(now.champion.name(), x + w / 2, 194, 1, w, Look.GOLD);
			d.fittedCentered("gewinnt das Turnier", x + w / 2, 206, 0.75F, w, Look.GREY);
		}
	}
}
