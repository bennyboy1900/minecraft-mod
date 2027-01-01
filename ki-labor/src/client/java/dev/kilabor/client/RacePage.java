package dev.kilabor.client;

import dev.kilabor.mc.Live;
import dev.kilabor.mc.Session;
import dev.kilabor.play.Brain;
import dev.kilabor.play.Drill;
import dev.kilabor.play.Gene;
import dev.kilabor.play.Genes;
import dev.kilabor.play.Leg;
import dev.kilabor.play.Replay;
import dev.kilabor.play.Run;
import dev.kilabor.play.RunSession;
import dev.kilabor.play.School;
import dev.kilabor.play.Stage;

import java.util.ArrayList;
import java.util.List;

/** Everything about the speedrun. Every number on these pages comes from a run in a real world. */
final class RacePage {
	private static final int[] WORLDS = {1, 2, 3, 4}, BOTS = {1, 2, 3, 4, 6, 8}, MINUTES = {10, 20, 30, 45, 60, 90};
	static final int[] FAST = {10, 20, 40, 100, 1000};
	static final String[] SPEEDS = {"Zeitlupe", "Normal", "2×", "5×", "Vollgas"};
	private Run open;
	private float sure = -9;

	/** Starts the next generation, always in worlds nobody has touched yet. */
	static void start(LabScreen t) {
		String no = LabWorld.enter(() -> Order.here(p -> {
			Live.race(p);
			Follow.wanted = true;
		}));
		if (no != null) t.say(no, Look.GOLD);
	}

	/** The same without watching. */
	private static void rush(LabScreen t) {
		String no = LabWorld.rush();
		if (no != null) t.say(no, Look.GOLD);
	}

	/** Shows a run once more, in a new world from the same seed. */
	static void play(LabScreen t, Run r, Stage from) {
		int at = from == null || r.mark[from.ordinal()] < 0 ? 0 : Replay.before(r.mark[from.ordinal()]);
		String no = LabWorld.enter(() -> Order.here(p -> {
			if (Live.race() == null) Live.speed(20);
			Live.replay(r, at, p);
			Follow.wanted = true;
		}));
		if (no != null) t.say(no, Look.GOLD);
	}

	// ------------------------------------------------------------------ the first page

	void home(LabScreen t) {
		if (Order.host() && Live.replay() != null) replaying(t, Live.replay());
		else if (Order.host() && Live.race() != null) running(t, Live.race());
		else idle(t);
	}

	private void idle(LabScreen t) {
		Pen d = t.d;
		int next = School.classes().size(), n = School.lanes();
		Brain brain = School.brain();
		t.board(10, 36, 300, 104);
		d.round(20, 46, 40, 40, 3, Look.HOLE);
		d.item("dragon_head", 40, 66, 30);
		d.fitted("Speedrun zum Enderdrachen", 70, 46, 1.25F, 232, Look.TEXT);
		d.wrapped((n == 1 ? "Ein Bot läuft los, allein in einer frischen Welt." : n + " Bots laufen gleichzeitig los" + (School.worlds() > 1 ? ", verteilt auf " + School.worlds() + " verschiedene Welten." : ", jeder allein in seiner eigenen Welt.")) + (School.scouts() ? " Die Welten sind ausgesucht, damit die Wege kurz sind." : " Die Welten sind zufällig.") + " Wer fertig ist, fängt sofort neu an.", 70, 61, 0.85F, 232, Look.GREY);
		d.fitted(next == 0 ? School.grown() ? "Sie können Minecraft schon spielen. Jetzt lernen sie, was am schnellsten geht." : "Am Anfang können sie fast nichts. Mit jeder Spielminute werden sie besser." : "Bisher " + next + (next == 1 ? " Generation" : " Generationen") + " und " + brain.samples() + " ausgewertete Etappen.", 20, 93, 0.8F, 282, Look.GREY);
		t.button("rush", "Passiv trainieren", 212, 107, 88, 24, () -> rush(t), "Ohne Zuschauen, dafür mit Vollgas: So lernen sie am schnellsten.", "Du siehst dabei nur die Zahlen und kannst jederzeit zuschauen.", "Das Fenster darf im Hintergrund liegen, Minecraft muss nur offen bleiben.");
		t.big("race", "Training starten", 20, 107, 186, 24, true, Look.GREEN, () -> start(t), "Startet Generation " + School.next() + ", und du schaust direkt zu.", "Das Tempo stellst du beim Zuschauen ein.");

		Run best = School.watchable();
		t.board(314, 36, 158, 104);
		t.head("Bester Lauf bisher", 322, 42);
		Run sample = School.sample();
		if (best == null) {
			d.wrapped("Noch keiner. Nach dem ersten fertigen Lauf kannst du ihn hier ansehen und zu jedem Schritt springen.", 322, 54, 0.8F, 142, Look.GREY);
			if (sample != null) t.button("sample", "Beispiel-Lauf ansehen", 322, 117, 142, 16, () -> play(t, sample, null), sample.won() ? "Ein fertiger Lauf bis zum Drachen, der mitgeliefert ist." : "Ein guter Lauf, der mitgeliefert ist.", "Deine eigenen Bots fangen trotzdem von vorn an.");
		} else {
			d.item(best.far().icon, 332, 64, 18);
			d.fitted(best.name + " · Generation " + best.generation, 346, 55, 0.95F, 118, Look.TEXT);
			d.fitted(line(best), 346, 67, 0.85F, 118, Look.GREEN);
			d.wrapped(best.won() ? "Hat das ganze Spiel geschafft!" : "So weit ist noch keiner schneller gekommen.", 322, 81, 0.75F, 142, Look.GREY);
			Run old = School.oldest();
			if (old != null && old != best) t.button("oldest", "Der allererste Lauf", 322, 98, 142, 16, () -> watch(t, old, null), "Zum Vergleich: So haben sie am Anfang gespielt.", old.name + " · " + Genes.HANDS[old.level()]);
			t.button("best", "Ansehen", 322, 117, sample == null ? 142 : 88, 16, () -> watch(t, best, null), "Mit Zeitleiste: Du kannst zu jedem Schritt springen.");
			if (sample != null) t.button("sample", "Beispiel", 413, 117, 51, 16, () -> play(t, sample, null), "Ein guter Lauf, der mitgeliefert ist: " + line(sample));
		}

		t.board(10, 144, 462, 58);
		t.head("Rekorde: schnellste Zeit bis zu jedem Schritt. Ein Klick zeigt dir die Stelle.", 18, 150);
		float step = 446F / Stage.COUNT;
		for (Stage s : Stage.values()) {
			Run r = fastest(s);
			float x = 18 + s.ordinal() * step, w = step - 3, o = t.spot("st" + s, x, 161, w, 36, b -> {
				if (r == null) return;
				Sound.click();
				watch(t, r, s);
			}, s.title, r == null ? "Hat noch keiner geschafft" : r.title() + ": nach " + Stage.time(r.at[s.ordinal()]), r == null ? "" : r.world());
			d.round(x, 161, w, 36, 2, r == null ? Look.HOLE : Look.mix(0xFF17402A, 0xFF1F6A3A, o));
			d.item(s.icon, x + w / 2, 172, 15);
			if (r == null) d.round(x, 161, w, 36, 2, 0x900B141B);
			d.fittedCentered(Stage.time(r == null ? -1 : r.at[s.ordinal()]), x + w / 2, 185, 0.8F, w - 4, r == null ? Look.GREY : Look.TEXT);
		}

		t.board(10, 206, 300, 79);
		chart(t, 18, 211, 286, 72);
		t.board(314, 206, 158, 79);
		if (!School.grown()) {
			hands(t, 314, 206, 158);
			return;
		}
		t.head("Wichtigste Erkenntnisse", 322, 211);
		List<Brain.Insight> found = insights().stream().filter(k -> k.sure() > 0.6F).limit(3).toList();
		if (found.isEmpty()) d.wrapped("Noch nichts Sicheres. Nach ein paar Läufen steht hier, was Zeit spart.", 322, 223, 0.8F, 142, Look.GREY);
		float y = 223;
		for (Brain.Insight k : found) {
			d.item(k.gene().icon, 328, y + 7, 11);
			d.fitted(k.gene().title + ": " + k.gene().word(k.best()), 337, y, 0.78F, 130, Look.TEXT);
			d.fitted("spart bis zu " + Look.one(worst(k)) + " min", 337, y + 9, 0.72F, 130, Look.GREEN);
			y += 20;
		}
		if (!found.isEmpty()) t.spot("more", 314, 206, 158, 79, b -> {
			Sound.click();
			t.go(Page.LEARNED);
		}, "Klicken für alle Erkenntnisse");
	}

	/** One color for each of the four levels. */
	static final int[] HAND = {Look.RED, Look.GOLD, 0xFF6FC3FF, Look.GREEN};

	/** How good they are at each part of the way by now. */
	private static void hands(LabScreen t, float x, float y, float w) {
		Pen d = t.d;
		t.head("Wie gut sie schon sind", x + 8, y + 5);
		float at = y + 16;
		for (Leg l : Leg.values()) {
			int level = School.level(l);
			d.item(l.icon, x + 14, at + 5, 10);
			d.fitted(l.title, x + 22, at + 1, 0.75F, 59, Look.TEXT);
			for (int i = 0; i < 3; i++) {
				float full = i < level ? 1 : i == level ? School.toNext(l) : 0;
				d.round(x + 83 + i * 10, at + 2, 9, 5, 1, Look.HOLE);
				if (full > 0.05F) d.round(x + 83 + i * 10, at + 2, 9 * full, 5, 1, HAND[level]);
			}
			d.right(Genes.HANDS[level], x + w - 7, at + 1, 0.72F, HAND[level]);
			t.spot("hand" + l, x + 6, at - 1, w - 12, 12, b -> {
			}, l.title + ": " + Genes.HANDS[level], level == 3 ? "Besser geht es nicht, ab hier zählt nur noch die Taktik." : "Jede Spielminute auf dieser Etappe zählt, Schaffen zählt extra.", level == 3 ? "" : "Noch " + Math.round(100 - 100 * School.toNext(l)) + " % bis „" + Genes.HANDS[level + 1] + "“");
			at += 12;
		}
	}

	private static float worst(Brain.Insight k) {
		float most = 0;
		for (float m : k.minutes()) most = Math.max(most, m);
		return most;
	}

	/** What matters most comes first. */
	private static List<Brain.Insight> insights() {
		List<Brain.Insight> all = new ArrayList<>();
		for (Gene g : Gene.values()) if (g.open()) all.add(School.brain().insight(g));
		all.sort((a, b) -> Float.compare(worst(b) * b.sure(), worst(a) * a.sure()));
		return all;
	}

	// ------------------------------------------------------------------ what they have found out

	private static final String[] SURE = {"noch offen", "Tendenz", "ziemlich sicher", "sicher"};

	void learned(LabScreen t) {
		Pen d = t.d;
		Brain brain = School.brain();
		Genes best = brain.best();
		t.board(10, 36, 150, 249);
		t.head("Wo die Zeit bleibt", 18, 42);
		d.wrapped("So lange brauchen sie im Schnitt für jede Etappe, so wie sie jetzt spielen.", 18, 52, 0.72F, 134, Look.GREY);
		float y = 76, high = 1, sum = 0;
		boolean full = true;
		for (Leg l : Leg.values()) high = Math.max(high, brain.expected(l, best));
		for (Leg l : Leg.values()) {
			float m = brain.expected(l, best);
			if (m < 0) full = false;
			else sum += m;
			d.item(l.icon, 24, y + 8, 12);
			d.fitted(l.title, 34, y, 0.82F, 84, Look.TEXT);
			d.right(m < 0 ? "?" : Look.one(m) + " min", 152, y, 0.82F, m < 0 ? Look.GREY : Look.GREEN);
			d.round(34, y + 11, 118, 4, 1, Look.HOLE);
			if (m > 0) d.round(34, y + 11, Math.max(2, 118 * t.glide("leg" + l, m / high)), 4, 1, Look.GREEN);
			int n = brain.samples(l);
			t.spot("leg" + l, 16, y - 2, 138, 22, b -> {
			}, l.title, n == 0 ? "Noch nie geschafft, deshalb gibt es noch keine Zahl" : "Ausgewertet: " + n + " Versuche", "Wer nicht ankommt, zählt mit " + l.most + " Minuten");
			y += 24;
		}
		d.rect(18, y, 134, 0.5F, Look.GRID);
		d.text("Zusammen", 18, y + 6, 0.9F, Look.TEXT);
		d.right(full ? Look.one(sum) + " min" : "noch unklar", 152, y + 6, 0.9F, full ? Look.GOLD : Look.GREY);
		d.wrapped("Das ist ein Durchschnitt mit allen Fehlversuchen. Ein guter Lauf ist viel schneller.", 18, y + 19, 0.72F, 134, Look.GREY);

		t.board(164, 36, 308, 249);
		t.head("Was sie ausprobiert haben", 172, 42);
		d.wrapped("Jeder Bot trifft diese Entscheidungen anders. Grün ist die beste Wahl bisher. Ein roter Balken zeigt, wie viele Minuten eine andere Wahl den ganzen Lauf langsamer macht.", 172, 52, 0.72F, 292, Look.GREY);
		t.scroll("genes", 172, 76, 294, 204, top -> {
			float at = top;
			for (Brain.Insight k : insights()) {
				Gene g = k.gene();
				float h = 17 + g.size() * 10;
				if (t.visible(at, h)) {
					d.round(172, at, 288, h - 3, 2, Look.HOLE);
					d.item(g.icon, 181, at + 7, 11);
					d.fitted(g.title, 190, at + 3.5F, 0.88F, 150, Look.TEXT);
					int s = java.util.Arrays.stream(k.tries()).sum() < 6 || k.sure() < 0.5F ? 0 : k.sure() < 0.75F ? 1 : k.sure() < 0.93F ? 2 : 3;
					for (int i = 0; i < 3; i++) d.rect(450 - (2 - i) * 5, at + 4, 4, 5, i < s ? Look.GREEN : 0xFF22323D);
					d.right(SURE[s], 436, at + 3.5F, 0.72F, s > 1 ? Look.GREEN : Look.GREY);
					float most = Math.max(1, worst(k));
					for (int v = 0; v < g.size(); v++) {
						float r = at + 14 + v * 10;
						boolean top1 = v == k.best();
						d.fitted(g.word(v), 190, r, 0.75F, 98, top1 && s > 0 ? Look.GREEN : Look.TEXT);
						if (java.util.Arrays.stream(k.tries()).sum() == 0) d.fitted("noch nicht probiert", 292, r, 0.72F, 90, Look.GREY);
						else if (top1) d.fitted(s == 0 ? "bisher vorn" : "am schnellsten", 292, r, 0.72F, 90, Look.GREEN);
						else {
							d.rect(292, r + 1.5F, Math.max(1, 70 * k.minutes()[v] / most), 4, Look.alpha(Look.RED, s == 0 ? 0.45F : 1));
							d.text("+" + Look.one(k.minutes()[v]) + " min", 296 + 70 * k.minutes()[v] / most, r, 0.72F, Look.GREY);
						}
						d.right(k.tries()[v] + "×", 455, r, 0.7F, 0xFF5F7380);
					}
					t.spot("gene" + g, 172, at, 288, h - 3, b -> {
					}, g.title, "Rechts steht, wie oft jede Wahl schon ausprobiert wurde.", s < 2 ? "Die Unterschiede sind noch nicht sicher, sie probieren weiter." : "Die Bots wählen jetzt fast immer „" + g.word(k.best()) + "“.");
				}
				at += h;
			}
			return at - top;
		});
	}

	/** Only what has been recorded can be seen. */
	static void watch(Run r, Stage s) {
		int at = s == null || r.mark[s.ordinal()] < 0 ? 0 : Replay.before(r.mark[s.ordinal()]);
		Follow.stop();
		Order.here(p -> {
			Live.replay(r, at, p);
			Follow.wanted = true;
		});
	}

	static void watch(LabScreen t, Run r, Stage s) {
		if (School.kept(r)) play(t, r, s);
		else t.say("Von diesem Lauf gibt es keine Aufnahme mehr", Look.GOLD);
	}

	private static Run fastest(Stage s) {
		return School.fastest(s);
	}

	static String line(Run r) {
		if (r.drill != null) {
			int t = r.drill.to == Stage.PEARLS ? Math.max(r.at[Stage.RODS.ordinal()], r.at[Stage.PEARLS.ordinal()]) : r.at[r.drill.to.ordinal()];
			boolean done = t >= 0 && (r.drill.to != Stage.PEARLS || r.at[Stage.RODS.ordinal()] >= 0 && r.at[Stage.PEARLS.ordinal()] >= 0);
			return "Übung " + r.drill.title + (done ? ": geschafft in " + Stage.time(t) : ": nicht geschafft");
		}
		Stage s = r.far();
		return s == null ? "Noch kein Schritt geschafft" : s.title + " nach " + Stage.time(r.at[s.ordinal()]);
	}

	/** Minutes to the dragon as they would take now, or as long as nobody knows that, how far they get. */
	private void chart(LabScreen t, float x, float y, float w, float h) {
		List<School.Class> all = School.classes();
		List<School.Class> known = all.stream().filter(c -> c.expected > 0).toList();
		if (known.size() > 1) {
			t.head("So schnell wären sie am Drachen (Minuten, weniger ist besser)", x, y);
			float[] xs = new float[known.size()], ys = new float[xs.length];
			for (int i = 0; i < xs.length; i++) {
				xs[i] = known.get(i).number;
				ys[i] = known.get(i).expected;
			}
			Chart.draw(t, List.of(new Chart.Line("Geschätzte Zeit", Look.GREEN, xs, ys)), x - 2, y + 10, w, h - 12, 0, 0, v -> Look.one(v), v -> "Generation " + Math.round(v));
			return;
		}
		t.head("So weit kommt jede Generation (von 10 Schritten)", x, y);
		float[] xs = new float[all.size()], best = new float[xs.length], mean = new float[xs.length];
		for (int i = 0; i < xs.length; i++) {
			School.Class c = all.get(i);
			xs[i] = c.number;
			List<Run> runs = c.full();
			for (Run r : runs) {
				float v = r.far() == null ? 0 : r.far().ordinal() + 1;
				best[i] = Math.max(best[i], v);
				mean[i] += v / runs.size();
			}
		}
		if (xs.length < 2) {
			t.d.fittedCentered(xs.length == 0 ? "Hier siehst du, wie sie besser werden." : "Ab der zweiten Generation siehst du hier, wie sie besser werden.", x + w / 2, y + h / 2, 0.85F, w - 10, Look.GREY);
			return;
		}
		Chart.draw(t, List.of(new Chart.Line("Der Beste", Look.GREEN, xs, best), new Chart.Line("Durchschnitt", 0xFF338CED, xs, mean)), x - 2, y + 10, w, h - 12, 0, Stage.COUNT, v -> Integer.toString((int) Math.round(v)), v -> "Generation " + Math.round(v));
	}

	// ------------------------------------------------------------------ while something is going on

	private static int speed() {
		return Live.server() == null ? 20 : Math.round(Live.server().tickRateManager().tickrate());
	}

	static void pace(int i) {
		LabWorld.pace = FAST[i];
		Order.here(p -> Live.speed(FAST[i]));
	}

	static int chip() {
		int rate = speed(), k = 0;
		while (k < FAST.length - 1 && FAST[k] < rate) k++;
		return k;
	}

	private void row(LabScreen t, String name, String way, int[] at, float x, float y, float step) {
		for (int i = 0; i < Stage.COUNT; i++) {
			Stage s = Stage.values()[i];
			float sx = x + i * step;
			boolean on = way.charAt(i) == '+';
			t.d.round(sx, y, step - 2, 20, 2, on ? 0xFF1F6A3A : Look.HOLE);
			t.d.item(s.icon, sx + (step - 2) / 2, y + 7, 11);
			if (!on) t.d.round(sx, y, step - 2, 20, 2, 0x900B141B);
			if (on) t.d.fittedCentered(Stage.time(at[i]), sx + (step - 2) / 2, y + 13.5F, 0.6F, step - 3, Look.TEXT);
			t.spot("row" + name + i, sx, y, step - 2, 20, b -> {
			}, s.title, on ? "nach " + Stage.time(at[i]) : "noch nicht geschafft");
		}
	}

	private void running(LabScreen t, RunSession race) {
		Pen d = t.d;
		List<Session.View> all = Live.racers;
		List<Run> runs = race.runs();
		t.board(10, 36, 462, 249);
		d.fitted(race.title(), 18, 44, 1.35F, 230, Look.TEXT);
		d.fitted(!race.started() ? "Die Welt wird gerade gebaut. Gleich geht es für alle gleichzeitig los." : race.over ? !race.counts() ? "Vorbei. Diese Runde zählt nicht fürs Training." : "Vorbei. Alles Gelernte geht in die nächste Generation." : (race.free != null && race.free.crowd() ? "Alle in einer Welt, jeder spielt für sich. " : "Jeder allein in seiner eigenen Welt, " + (race.past().size() + runs.size()) + " Versuche bisher. ") + (race.left() == 0 ? "Nachspielzeit, ein ganzer Lauf ist noch unterwegs." : "Noch " + Stage.time(race.left()) + " bis zum Ende."), 18, 59, 0.8F, 270, Look.GREY);
		if (!runs.isEmpty()) d.right(runs.getFirst().site == null ? "Zufällige Welt" : race.worlds() > 1 ? "Ausgesuchte Welten, kurze Wege" : "Ausgesuchte Welt, kurze Wege", 464, 59, 0.72F, runs.getFirst().site == null ? Look.GREY : Look.GOLD);
		t.toggle("mark", "Bot markieren", 300, 43, 90, Live.highlight, v -> Live.highlight = v, "Leuchtet, auch durch Wände");
		t.button("end", "Training beenden", 392, 42, 72, 16, () -> LabWorld.leave(t.minecraft()), "Speichert und geht zurück ins Hauptmenü.", "Was sie bis jetzt geschafft haben, zählt.");
		t.scroll("bots", 18, 72, 446, 138, y -> {
			for (int i = 0; i < runs.size() && i < all.size(); i++) {
				Run r = runs.get(i);
				Session.View v = all.get(i);
				float ry = y + i * 34;
				if (!t.visible(ry, 32)) continue;
				int k = i;
				float o = t.spot("bot" + i, 18, ry, 440, 31, b -> {
					LabWorld.wake();
					Follow.wanted = false;
					Follow.director = false;
					Follow.start(k);
					Deck.show();
				}, "Klicken, um zuzuschauen");
				d.round(18, ry, 440, 31, 2, Follow.bot() == k ? Look.CHOSEN : Look.mix(Look.HOLE, Look.HOVER, o));
				d.fitted(r.name + (r.drill == null ? "" : " übt " + r.drill.title), 24, ry + 4, 0.95F, 104, r.drill == null ? Look.TEXT : Look.GOLD);
				d.fitted(v.doing(), 24, ry + 15, 0.75F, 106, v.dead() ? Look.GOLD : Look.GREEN);
				d.bar(24, ry + 25, 100, 2, v.health(), Look.RED);
				row(t, "b" + i, v.way(), r.at, 134, ry + 5.5F, 29);
				d.right(r.deaths + "×", 455, ry + 5, 0.75F, Look.GREY);
				d.item("skeleton_skull", 449, ry + 21, 8);
			}
			return runs.size() * 34F;
		});
		pace(t, 216);
		buttons(t, 240);
	}

	private void pace(LabScreen t, float y) {
		t.chips("fast", SPEEDS, 18, y, 446, chip(), RacePage::pace);
	}

	private void buttons(LabScreen t, float y) {
		t.big("follow", LabWorld.passive() ? "Zuschauen" : "Weiter zuschauen", 18, y, 170, 24, true, Look.GREEN, () -> {
			if (LabWorld.passive()) {
				t.onClose();
				return;
			}
			t.minecraft().gui.setScreen(null);
			if (Follow.bot() < 0) Follow.wanted = true;
			else Deck.show();
		});
		boolean count = Live.race() != null && Live.race().free == null;
		t.button("rush", LabWorld.passive() ? "Läuft passiv" : "Passiv trainieren", 196, y + 2, 126, 20, count && !LabWorld.passive(), () -> rush(t), "Ohne Bild und mit Vollgas: So lernen sie am schnellsten.");
		t.button("fly", "Selbst herumfliegen", 330, y + 2, 134, 20, () -> {
			LabWorld.wake();
			Follow.wanted = false;
			Follow.deck = false;
			t.minecraft().gui.setScreen(null);
			Follow.stop();
		}, "Als Zuschauer durch die Welt fliegen. " + Follow.WATCH.getTranslatedKeyMessage().getString() + " bringt dich zurück zum Bot.");
	}

	private void replaying(LabScreen t, Replay r) {
		Pen d = t.d;
		t.board(10, 36, 462, 249);
		d.fitted(r.run.title(), 18, 44, 1.35F, 340, Look.TEXT);
		d.fitted("Aufnahme eines echten Laufs. " + line(r.run) + ", " + r.run.deaths + "× gestorben.", 18, 59, 0.85F, 340, Look.GREY);
		if (Live.race() != null) t.button("end", "Zurück zum Training", 372, 42, 92, 16, () -> {
			t.minecraft().gui.setScreen(null);
			Deck.live();
		});
		else t.button("end", "Schließen", 392, 42, 72, 16, () -> LabWorld.leave(t.minecraft()), "Zurück ins Hauptmenü");
		t.head("Direkt zu einem Schritt springen", 18, 78);
		float step = 446F / Stage.COUNT;
		for (Stage s : Stage.values()) {
			int i = s.ordinal(), mark = r.run.mark[i];
			float x = 18 + i * step, w = step - 3, o = t.spot("go" + s, x, 89, w, 44, b -> {
				if (mark < 0) return;
				Sound.click();
				r.jump(Replay.before(mark));
				t.minecraft().gui.setScreen(null);
				if (Follow.bot() < 0) Follow.wanted = true;
				else Deck.show();
			}, s.title, mark < 0 ? "So weit kam dieser Lauf nicht" : "Fängt 15 Sekunden vorher an");
			d.round(x, 89, w, 44, 2, mark < 0 ? Look.HOLE : Look.mix(r.now() >= mark ? 0xFF1F6A3A : 0xFF17402A, Look.HOVER, o * 0.6F));
			d.item(s.icon, x + w / 2, 102, 17);
			if (mark < 0) d.round(x, 89, w, 44, 2, 0x900B141B);
			d.fittedCentered(Stage.time(r.run.at[i]), x + w / 2, 120, 0.8F, w - 4, mark < 0 ? Look.GREY : Look.TEXT);
		}
		int parts = 200;
		t.slider("time", "Stelle im Lauf", Stage.time(r.now()) + " von " + Stage.time(r.length()), 18, 144, 446, r.now() * parts / Math.max(1, r.length()), parts + 1, i -> r.jump((int) ((long) i * r.length() / parts)));
		t.button("pause", r.paused ? "Weiter" : "Pause", 18, 176, 140, 18, () -> r.paused = !r.paused);
		t.button("back", "Schritt zurück", 171, 176, 140, 18, () -> r.step(-1));
		t.button("on", "Nächster Schritt", 324, 176, 140, 18, () -> r.step(1));
		t.head("So hat er gespielt", 18, 202);
		float gy = 212;
		int g = 0;
		for (String w : r.run.genes.words()) {
			d.fitted("• " + w, 18 + g % 3 * 150, gy + g / 3 * 10, 0.72F, 146, Look.TEXT);
			if (++g >= 9) break;
		}
		buttons(t, 246);
	}

	// ------------------------------------------------------------------ all generations

	void classes(LabScreen t) {
		Pen d = t.d;
		List<School.Class> all = new ArrayList<>(School.classes()).reversed();
		t.board(10, 36, 312, 249);
		d.fitted("Jede Zeile ist ein Versuch. Gold ist der beste, grau sind Übungen.", 18, 42, 0.85F, 290, Look.GREY);
		if (all.isEmpty()) d.wrapped("Noch keine. Starte das Training auf der Übersicht.", 18, 56, 0.9F, 296, Look.GREY);
		if (open == null && !all.isEmpty()) open = all.getFirst().best();
		t.scroll("classes", 18, 53, 298, 228, y -> {
			float at = y;
			for (School.Class c : all) {
				d.fitted("Generation " + c.number, 18, at + 3, 0.95F, 120, Look.TEXT);
				Run top = c.best();
				d.right("Bester: " + line(top), 310, at + 4, 0.75F, Look.GREY);
				at += 14;
				for (Run r : c.runs) {
					float ry = at;
					at += 16;
					if (!t.visible(ry, 16)) continue;
					float o = t.spot("run" + r.id, 18, ry, 292, 14, b -> {
						Sound.click();
						open = r;
					});
					d.round(18, ry, 292, 14, 2, open == r ? Look.CHOSEN : Look.mix(Look.HOLE, Look.HOVER, o));
					d.fitted(r.name, 23, ry + 4, 0.8F, 52, r.drill == null ? Look.TEXT : Look.GREY);
					if (r.drill == null) for (Stage s : Stage.values()) {
						boolean on = r.at[s.ordinal()] >= 0;
						d.rect(78 + s.ordinal() * 9, ry + 5, 7, 4, on ? Look.GREEN : 0xFF22323D);
					}
					d.fitted(line(r), 172, ry + 4, 0.75F, 134, r == top ? Look.GOLD : Look.GREY);
				}
				at += 5;
			}
			return at - y;
		});
		t.board(326, 36, 146, 249);
		if (open == null) return;
		Run r = open;
		d.fitted(r.name, 334, 43, 1.2F, 130, Look.TEXT);
		d.fitted(r.drill != null ? "Übte nur die Etappe " + r.drill.title : "Gen. " + r.generation + ", " + r.deaths + "× gestorben" + (r.quit ? ", aufgegeben" : ""), 334, 57, 0.8F, 130, Look.GREY);
		d.fitted(r.site == null ? "Zufällige Welt" : "Ausgesuchte Welt mit kurzen Wegen", 334, 66, 0.72F, 130, r.site == null ? Look.GREY : Look.GOLD);
		float y = 77;
		for (Stage s : Stage.values()) {
			int v = r.at[s.ordinal()];
			d.item(s.icon, 339, y + 3.5F, 9);
			d.fitted(s.title, 347, y, 0.8F, 80, v < 0 ? 0xFF5F7380 : Look.TEXT);
			d.right(Stage.time(v), 464, y, 0.8F, v < 0 ? 0xFF5F7380 : Look.GREEN);
			y += 11;
		}
		y += 4;
		t.head("So hat er gespielt", 334, y);
		y += 11;
		for (String w : r.genes.words()) {
			y += d.wrapped("• " + w, 334, y, 0.72F, 130, Look.TEXT) + 1;
			if (y > 262) break;
		}
		t.button("watch", School.kept(r) ? "Ansehen" : r.drill != null ? "Ohne Aufnahme" : "Aufnahme gelöscht", 334, 266, 130, 15, School.kept(r), () -> play(t, r, null), School.kept(r) ? "Mit Zeitleiste zum Springen" : r.drill != null ? "Übungen werden nicht aufgenommen" : "Behalten werden Rekorde und die letzten acht Läufe");
	}

	// ------------------------------------------------------------------ a round of one's own

	private static final int[] MANY = {1, 2, 4, 8, 25, 50, 100, 300};
	private int many = 2, length = 2, part;

	void free(LabScreen t) {
		if (Order.host() && Live.race() != null) {
			running(t, Live.race());
			return;
		}
		Pen d = t.d;
		boolean crowd = MANY[many] > dev.kilabor.play.Lane.MOST;
		t.board(10, 36, 462, 249);
		d.fitted("Eigene Runde", 18, 44, 1.35F, 440, Look.TEXT);
		d.fitted("Immer in einer neuen, zufälligen Welt. Zählt voll als Training und steht als Generation im Fortschritt.", 18, 60, 0.85F, 446, Look.GREY);
		t.head("Wie viele Bots?", 18, 80);
		t.chips("many", names(MANY), 18, 90, 446, many, i -> many = i);
		d.wrapped(crowd ? "Alle in einer Welt, aber mit Abstand: Jeder startet an seinem eigenen Platz und spielt nur für sich." + (MANY[many] >= 100 ? " So viele Bots sind extrem viel Rechenarbeit, das Spiel läuft dann in Zeitlupe." : "")
				: "Jeder bekommt eine eigene Kopie derselben Welt. Keiner kann dem anderen etwas wegnehmen.", 18, 108, 0.8F, 446, crowd && MANY[many] >= 100 ? Look.GOLD : Look.GREY);
		t.head("Sie spielen so gut, wie dein Training sie bis jetzt gemacht hat.", 18, 132);
		t.head("Welcher Teil des Spiels?", 18, 150);
		String[] parts = new String[Drill.values().length + 1];
		parts[0] = "Alles";
		for (Drill k : Drill.values()) parts[k.ordinal() + 1] = k.title;
		t.chips("part", parts, 18, 160, 446, crowd ? 0 : part, i -> part = i);
		d.fitted(crowd ? "Mit so vielen Bots geht nur das ganze Spiel." : part == 0 ? "Vom ersten Baum bis zum Drachen." : Drill.values()[part - 1].about + ". Die Ausrüstung haben sie dabei.", 18, 178, 0.8F, 446, Look.GREY);
		t.head("Wie lange, in Spielminuten?", 18, 196);
		t.chips("length", names(MINUTES), 18, 206, 446, length, i -> length = i);
		t.big("free", "Runde starten", 18, 240, 446, 28, true, Look.GREEN, () -> {
			var round = new RunSession.Free(MANY[many], crowd, -1, MINUTES[length], crowd || part == 0 ? null : Drill.values()[part - 1]);
			String no = LabWorld.enter(() -> Order.here(p -> {
				Live.race(p, round);
				Follow.wanted = true;
			}));
			if (no != null) t.say(no, Look.GOLD);
		}, "Öffnet eine neue Welt und du schaust direkt zu");
	}

	// ------------------------------------------------------------------ settings

	void rules(LabScreen t) {
		Pen d = t.d;
		t.board(10, 36, 262, 249);
		t.head("Bots je Welt", 18, 41);
		t.chips("bots", names(BOTS), 18, 50, 142, TrainingPage.at(BOTS, School.bots()), i -> School.bots(BOTS[i]));
		t.head("Welten nebeneinander", 168, 41);
		t.chips("worlds", names(WORLDS), 168, 50, 96, School.worlds() - 1, i -> School.worlds(WORLDS[i]));
		int sum = School.lanes();
		d.fitted(sum == 1 ? "Ein Bot trainiert." : sum + " Bots trainieren gleichzeitig" + (School.bots() * School.worlds() > sum ? " (mehr geht nicht)." : ".") + (sum > 8 ? " Das braucht einen sehr starken PC." : sum > 4 ? " Mehr lernen schneller, brauchen aber mehr Leistung." : " Das passt für die meisten PCs."), 18, 67, 0.72F, 246, sum > 8 ? Look.GOLD : Look.GREY);
		t.head("Wie lange läuft eine Generation? (Spielminuten)", 18, 78);
		t.chips("time", names(MINUTES), 18, 87, 246, TrainingPage.at(MINUTES, School.minutes()), i -> School.minutes(MINUTES[i]));
		d.fitted("Wer danach noch unterwegs zum Drachen ist, darf zu Ende spielen.", 18, 104, 0.72F, 246, Look.GREY);
		t.toggle("drills", "Ein Teil der Bots übt nur einzelne Etappen", 18, 112, 246, School.drills(), School::drills);
		d.fitted(School.drills() ? "Am Anfang jeder zweite, später jeder vierte. Alle anderen spielen ganze Läufe." : "Alle spielen immer vom Anfang bis zum Drachen. Das Lernen dauert länger.", 18, 124, 0.72F, 246, Look.GREY);
		t.toggle("auto", "Nächste Generation startet von selbst", 18, 133, 246, School.auto(), School::auto);
		t.toggle("wander", "Immer neue Welten", 18, 147, 120, School.wander(), School::wander, "An: Jede Generation bekommt eine neue Welt.", "Aus: Immer dieselbe Welt.");
		t.toggle("scout", "Gute Welten aussuchen", 144, 147, 120, School.scouts(), v -> {
			if (v && !School.wander()) School.wander(true);
			School.scouts(v);
		}, "An: Dorf, Festung und Stronghold liegen nah beieinander.", "Echte Speedrunner starten auch neu, bis die Welt passt.", "Eigene Runden laufen immer in zufälligen Welten.");
		d.fitted(School.scouts() ? "Kurze Wege: Vor jeder Generation sucht das Labor Welten mit guter Lage aus." : School.wander() ? "Ganz zufällige Welten: So lernen sie Minecraft, aber die Wege sind oft weit." : "Immer dieselbe Welt: Sie merken sich, wo Lava, Festung und Stronghold sind.", 18, 159, 0.72F, 246, Look.GREY);
		t.toggle("easy", "Leichte Schwierigkeit", 18, 168, 246, School.easy(), School::easy);
		d.fitted(School.easy() ? "Wie bei echten Speedrun-Rekorden: Monster machen weniger Schaden." : "Normal: Monster machen vollen Schaden, die Bots sterben öfter.", 18, 180, 0.72F, 246, Look.GREY);
		t.toggle("night", "Es wird Nacht", 18, 189, 120, School.night(), School::night);
		t.toggle("mercy", "Nach Tod weiterspielen", 144, 189, 120, School.mercy(), School::mercy, "An: Wer stirbt, behält seine Sachen und macht nach 20 Sekunden", "am letzten sicheren Ort weiter. So kommt fast jeder zum Drachen.", "Jeder Tod zählt beim Vergleich wie 3 Minuten mehr.", "Aus: Wer stirbt, fängt ohne alles am Start wieder an.");
		t.toggle("know", "Mit Vorwissen starten", 18, 203, 120, School.know(), v -> {
			School.know(v);
			t.say(v ? "Das Vorwissen ist dabei" : "Jetzt zählt nur, was deine Bots selbst herausgefunden haben", Look.GREEN);
		});
		d.fitted(School.know() ? "Vorwissen: Welche Taktik gut ist, steht aus " + School.given() + " Etappen schon fest." : "Ohne Vorwissen: Welche Taktik gut ist, finden sie ganz allein heraus.", 18, 215, 0.72F, 246, Look.GREY);
		boolean really = t.age - sure < 4;
		t.button("move", "Andere Welt", 18, 224, 78, 15, () -> {
			School.move();
			t.say("Die nächste Generation läuft in einer anderen Welt", Look.GREEN);
		}, "Was sie gelernt haben, bleibt.");
		t.button("forget", really ? "Wirklich?" : "Alles vergessen", 101, 224, 78, 15, () -> {
			if (t.age - sure < 4) {
				School.forget();
				open = null;
				sure = -9;
				t.say("Alles vergessen", Look.GREEN);
			} else sure = t.age;
		}, "Löscht alles Gelernte und alle Generationen. Die Aufnahmen bleiben.");
		Wipe.button(t, 184, 224, 80);
		String k = Follow.OPEN.getTranslatedKeyMessage().getString(), u = Follow.WATCH.getTranslatedKeyMessage().getString(), a = Follow.LAST.getTranslatedKeyMessage().getString(), b = Follow.NEXT.getTranslatedKeyMessage().getString();
		d.wrapped("Tasten beim Zuschauen: Leertaste Pause · Pfeile 10 Sekunden · " + a + " und " + b + " anderer Bot oder anderes Kapitel · Mausrad Abstand · Maus ziehen dreht die Kamera · " + u + " frei fliegen · " + k + " Menü", 18, 244, 0.75F, 246, Look.GREY);
		if (Wipe.draw(t, 276, 36, 196, 249)) return;
		t.board(276, 36, 196, 249);
		t.head("So funktioniert es", 284, 43);
		String[] lines = {
				"Zuerst üben sie Laufen, Bauen und Kämpfen, jede Etappe für sich: vom Anfänger bis zum Profi. Danach lernen sie Taktik: Wie viele Betten braucht man? Lohnt sich eine Rüstung?",
				"Jeder Bot probiert eine andere Mischung aus. Nach jedem Versuch wird für jede Etappe einzeln gemessen, wie lange sie gedauert hat. So merkt das Training auch an einem verpatzten Lauf, dass der Anfang gut war.",
				"Was oft Zeit spart, wird häufiger gewählt. Was noch unsicher ist, wird weiter getestet. Der erste Bot spielt immer so, wie es nach aktuellem Wissen am besten ist.",
				"Wer stirbt, macht am letzten sicheren Ort weiter. Das kostet ihn beim Vergleich 3 Minuten. Wer hoffnungslos zurückliegt, fängt neu an.",
				"Alle Zahlen kommen aus echten Läufen in echten Welten. Pech gibt es trotzdem, deshalb ist nicht jeder Lauf besser als der letzte."};
		float y = 56;
		for (String line : lines) y += d.wrapped(line, 284, y, 0.8F, 180, Look.TEXT) + 6;
	}

	static String[] names(int[] all) {
		String[] s = new String[all.length];
		for (int i = 0; i < s.length; i++) s[i] = Integer.toString(all[i]);
		return s;
	}
}
