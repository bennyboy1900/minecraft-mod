package dev.kilabor.client;

import dev.kilabor.mc.Live;
import dev.kilabor.play.Run;
import dev.kilabor.play.RunSession;
import dev.kilabor.play.School;
import dev.kilabor.play.Stage;

import java.util.ArrayList;
import java.util.List;

/** How far they have come: every step of the way with its numbers, and every generation next to the others. */
final class ProgressPage {
	/** What is known about one step. Practice counts on its own, because nobody starts from nothing there. */
	private static final class Step {
		int reached, drilled;
		long sum;
		Run fastest;
	}

	/** One generation in one line. */
	private record Row(int number, List<Run> runs, boolean live, boolean own) {
		List<Run> full() {
			return runs.stream().filter(r -> r.drill == null && r.ticks > 0).toList();
		}
	}

	private final Step[] steps = new Step[Stage.COUNT];
	private final List<Row> rows = new ArrayList<>();
	private int full, drills, deaths;
	private long ticks;
	private float counted = -9;
	/** The step the curve is about, or null for how far they get. */
	private Stage chosen;

	/** All worlds, only picked ones or only random ones. */
	private int which;
	/** Wins, whole runs and ticks to the dragon, in picked worlds and in random ones. */
	private final long[][] kinds = new long[2][3];

	private static String kind(String name, long[] k) {
		return name + (k[1] == 0 ? "noch kein ganzer Lauf" : k[0] + " von " + k[1] + " Läufen" + (k[0] == 0 ? "" : ", im Schnitt nach " + Stage.time((int) (k[2] / k[0]))));
	}

	private void count() {
		rows.clear();
		for (long[] k : kinds) java.util.Arrays.fill(k, 0);
		for (School.Class c : List.copyOf(School.classes())) rows.add(new Row(c.number, c.runs, false, c.own));
		RunSession now = Order.host() ? Live.race() : null;
		if (now != null && now.counts() && !now.over) {
			List<Run> runs = new ArrayList<>(now.past());
			runs.addAll(now.runs());
			rows.add(new Row(School.next(), runs, true, now.free != null));
		}
		for (Row row : rows) for (Run r : row.full()) {
			long[] k = kinds[r.site == null ? 1 : 0];
			k[1]++;
			if (!r.won()) continue;
			k[0]++;
			k[2] += r.at[Stage.DRAGON.ordinal()];
		}
		if (which > 0) {
			rows.replaceAll(w -> new Row(w.number, w.runs.stream().filter(r -> r.site == null == (which == 2)).toList(), w.live, w.own));
			rows.removeIf(w -> w.runs.isEmpty());
		}
		full = drills = deaths = 0;
		ticks = 0;
		for (int i = 0; i < steps.length; i++) steps[i] = new Step();
		for (Row row : rows) for (Run r : row.runs) {
			if (r.ticks <= 0) continue;
			ticks += r.ticks;
			deaths += r.deaths;
			if (r.drill == null) full++;
			else drills++;
			for (int i = 0; i < steps.length; i++) {
				if (r.at[i] < 0) continue;
				Step s = steps[i];
				if (r.drill != null) {
					s.drilled++;
					continue;
				}
				s.reached++;
				s.sum += r.at[i];
				if (s.fastest == null || r.at[i] < s.fastest.at[i]) s.fastest = r;
			}
		}
	}

	void draw(LabScreen t) {
		if (t.age - counted > 0.5F || t.age < counted) {
			counted = t.age;
			count();
		}
		Pen d = t.d;
		Step won = steps[Stage.DRAGON.ordinal()];
		t.tile("Ganze Läufe", Integer.toString(full), 10, 36, 76, "Läufe vom ersten Baum an, in allen Generationen zusammen.", "Dazu kommen " + drills + " Übungen von einzelnen Etappen.");
		t.tile("Drache besiegt", won.reached + "×", 90, 36, 76, full == 0 ? "Noch kein ganzer Lauf" : Look.percent(won.reached / (double) full) + " aller ganzen Läufe", kind("Ausgesuchte Welten: ", kinds[0]), kind("Zufällige Welten: ", kinds[1]));
		double rate = Order.host() && Live.race() != null ? Follow.rate() : 0;
		if (rate > 0) t.tile("Tempo gerade", rate < 200 ? Look.one(rate / 20) + "×" : Math.round(rate / 20) + "×", 170, 36, 76, "So viel schneller als normal läuft das Training im Moment.", "Insgesamt gespielt: " + hours(ticks) + ", gestorben " + deaths + "×.", LabWorld.passive() ? "Esc: zuschauen" : "");
		else t.tile("Gespielte Zeit", hours(ticks), 170, 36, 76, "So lange haben alle Bots zusammen gespielt, in Spielzeit.", "Gestorben sind sie dabei " + deaths + "-mal.");
		best(t, won.fastest);

		t.board(10, 73, 236, 212);
		t.head("In wie vielen Läufen geschafft", 18, 78);
		t.head("Schnellster", 172, 78);
		float y = 90;
		for (Stage s : Stage.values()) {
			step(t, s, steps[s.ordinal()], y);
			y += 19.3F;
		}

		t.board(250, 73, 222, 102);
		t.chips("which", new String[]{"Alle Welten", "Ausgesuchte", "Zufällige"}, 256, 77, 210, which, i -> {
			which = i;
			count();
		});
		curve(t, 258, 95, 208, 77);
		t.board(250, 179, 222, 106);
		classes(t);
	}

	private void best(LabScreen t, Run won) {
		Pen d = t.d;
		Run r = won != null || which > 0 ? won : School.watchable();
		t.board(250, 36, 222, 33);
		if (r == null) {
			d.fitted("Schnellster Lauf", 258, 42, 0.75F, 200, Look.GREY);
			d.fitted("Noch keiner", 258, 52, 1.1F, 200, Look.TEXT);
			return;
		}
		Stage s = r.far();
		d.fitted(won != null ? "Schnellster Lauf bis zum Drachen" : "Bester Lauf bisher, noch ohne Drachen", 258, 42, 0.75F, 150, Look.GREY);
		d.item(s.icon, 265, 58, 12);
		d.fitted(Stage.time(r.at[s.ordinal()]), 275, 53, 1.15F, 44, Look.GREEN);
		d.fitted(r.name + ", Generation " + r.generation, 321, 54.5F, 0.8F, 92, Look.TEXT);
		boolean kept = School.kept(r);
		t.button("best", "Ansehen", 418, 44, 46, 17, kept, () -> RacePage.watch(t, r, null), kept ? "Mit Zeitleiste: Du kannst zu jedem Schritt springen." : "Von diesem Lauf gibt es keine Aufnahme mehr");
	}

	private void step(LabScreen t, Stage s, Step k, float y) {
		Pen d = t.d;
		int i = s.ordinal();
		float share = full == 0 ? 0 : k.reached / (float) full;
		String mean = k.reached == 0 ? "–" : Stage.time((int) (k.sum / k.reached));
		float o = t.spot("step" + s, 14, y, 156, 18, b -> {
			Sound.click();
			chosen = chosen == s ? null : s;
		}, s.title, full == 0 ? "Noch kein ganzer Lauf" : "In " + k.reached + " von " + full + " ganzen Läufen geschafft", "Im Schnitt nach " + mean, k.drilled == 0 ? "" : "Dazu " + k.drilled + "× beim Üben", "Klick: zeigt rechts, wie sich die Zeit entwickelt");
		d.round(14, y, 156, 18, 2, chosen == s ? Look.CHOSEN : Look.mix(Look.HOLE, Look.HOVER, o));
		d.item(s.icon, 24, y + 9, 13);
		d.fitted(s.title, 34, y + 3, 0.82F, 84, k.reached == 0 ? Look.GREY : Look.TEXT);
		d.right(k.reached + " von " + full, 166, y + 3, 0.78F, k.reached == 0 ? Look.GREY : Look.GREEN);
		d.round(34, y + 12.5F, 132, 3, 1, 0xFF22323D);
		float w = 132 * t.glide("share" + s, share);
		if (w > 1) d.round(34, y + 12.5F, w, 3, 1, Look.GREEN);
		Run r = k.fastest;
		boolean kept = r != null && School.kept(r);
		float h = t.spot("fast" + s, 172, y, 70, 18, b -> {
			if (!kept) return;
			Sound.click();
			RacePage.watch(t, r, s);
		}, r == null ? s.title + ": hat noch keiner geschafft" : r.name + " aus Generation " + r.generation, r == null ? "" : r.world(), r == null ? "" : kept ? "Klick: zeigt dir die Stelle im Spiel" : "Davon gibt es keine Aufnahme mehr");
		d.round(172, y, 70, 18, 2, r == null ? Look.HOLE : Look.mix(Look.ROW, kept ? 0xFF1F6A3A : Look.ROW, h));
		if (r == null) {
			d.centered("–", 207, y + 5.5F, 0.85F, Look.GREY);
			return;
		}
		d.text(Stage.time(r.at[i]), 177, y + 3, 0.85F, Look.TEXT);
		d.text("Ø " + mean, 177, y + 11, 0.62F, Look.GREY);
		if (kept) for (int n = 0; n < 4; n++) d.rect(232 + n, y + 5.5F + n, 1, 7 - 2 * n, Look.GREEN);
	}

	private void curve(LabScreen t, float x, float y, float w, float h) {
		List<Row> known = rows.stream().filter(r -> !r.full().isEmpty() && (chosen == null || r.full().stream().anyMatch(f -> f.at[chosen.ordinal()] >= 0))).toList();
		t.head(chosen == null ? "So weit kommen sie (von 10 Schritten)" : chosen.title + ": Minuten bis dahin, weniger ist besser", x, y);
		if (chosen != null) t.button("all", "Zurück", x + w - 34, y - 2, 34, 11, () -> chosen = null);
		if (known.size() < 2) {
			t.d.wrapped(chosen == null ? "Ab der zweiten Generation siehst du hier die Kurve, wie sie besser werden." : "Dafür müssen das mindestens zwei Generationen geschafft haben.", x, y + 34, 0.82F, w - 6, Look.GREY);
			return;
		}
		float[] xs = new float[known.size()], top = new float[xs.length], mean = new float[xs.length];
		for (int i = 0; i < xs.length; i++) {
			xs[i] = known.get(i).number;
			int n = 0;
			if (chosen != null) top[i] = Float.MAX_VALUE;
			for (Run r : known.get(i).full()) {
				float v = chosen == null ? r.far() == null ? 0 : r.far().ordinal() + 1 : r.at[chosen.ordinal()] / 1200F;
				if (v < 0) continue;
				top[i] = chosen == null ? Math.max(top[i], v) : Math.min(top[i], v);
				mean[i] += v;
				n++;
			}
			mean[i] /= Math.max(1, n);
		}
		Chart.draw(t, List.of(new Chart.Line("Der Beste", Look.GREEN, xs, top), new Chart.Line("Durchschnitt", 0xFF338CED, xs, mean)), x - 2, y + 11, w, h - 12, 0, chosen == null ? Stage.COUNT : 0, v -> chosen == null ? Integer.toString((int) Math.round(v)) : Look.one(v), v -> "Generation " + Math.round(v));
	}

	/** One line for each, the newest on top. The fuller a box, the more of them got there. */
	private void classes(LabScreen t) {
		Pen d = t.d;
		t.head("Generationen", 258, 184);
		if (rows.isEmpty()) {
			d.wrapped("Noch keine. Starte das Training auf der Übersicht.", 258, 200, 0.82F, 200, Look.GREY);
			return;
		}
		for (Stage s : Stage.values()) d.item(s.icon, 325 + s.ordinal() * 11, 188, 8);
		d.right("Läufe", 462, 184, 0.72F, Look.GREY);
		t.scroll("rows", 258, 196, 210, 85, top -> {
			for (int n = 0; n < rows.size(); n++) {
				Row row = rows.get(rows.size() - 1 - n);
				float y = top + n * 13;
				if (!t.visible(y, 13)) continue;
				List<Run> all = row.full();
				float o = t.spot("row" + row.number, 258, y, 206, 12, b -> {
					Sound.click();
					t.go(Page.CLASSES);
				}, "Generation " + row.number + (row.own ? ", eigene Runde" : "") + (row.live ? ", läuft gerade" : ""), all.size() + " ganze Läufe und " + (row.runs.size() - all.size()) + " Übungen", "Klick: jeder Lauf einzeln");
				d.round(258, y, 206, 12, 2, Look.mix(Look.HOLE, Look.HOVER, o));
				d.fitted("Gen. " + row.number + (row.live ? " läuft" : row.own ? " eigene" : ""), 262, y + 3, 0.78F, 54, row.live ? Look.GOLD : Look.TEXT);
				for (Stage s : Stage.values()) {
					long got = all.stream().filter(r -> r.at[s.ordinal()] >= 0).count();
					float x = 320.5F + s.ordinal() * 11;
					d.round(x, y + 2, 9, 8, 1, 0xFF22323D);
					if (got > 0) d.round(x, y + 2, 9, 8, 1, Look.mix(0xFF17402A, Look.GREEN, got / (float) all.size()));
				}
				d.right(Integer.toString(all.size()), 460, y + 3, 0.78F, Look.GREY);
			}
			return rows.size() * 13F;
		});
	}

	private static String hours(long ticks) {
		long m = ticks / 1200;
		return m < 60 ? m + " min" : m / 60 + " h " + m % 60 + " min";
	}
}
