package dev.kilabor.client;

import dev.kilabor.life.Academy;
import dev.kilabor.life.School;
import dev.kilabor.life.Task;

import java.util.List;

/** How far they have come: every step of a whole run with its numbers, and the generations next to each other. */
final class ProgressPage {
	/** What the curve is about, or null for everything together. */
	private Task chosen;

	void draw(LabScreen t) {
		Pen d = t.d;
		School.Report r = Academy.report();
		t.tile("Generation", Integer.toString(Academy.generation()), 10, 36, 76, "Eine Generation sind rund 130.000 Entscheidungen.", "Trainiert seit " + Look.span(Academy.seconds()));
		t.tile("Gespielte Zeit", Look.span(Academy.played()), 90, 36, 76, "So lange haben alle Bots zusammen gespielt, in Spielzeit.");
		t.tile("Tempo gerade", Academy.running() ? Math.round(Academy.speed() * 3 / 20) + "×" : "Pause", 170, 36, 76, "So viel schneller als normal läuft das Training im Moment.", Math.round(Academy.speed()) + " Entscheidungen pro Sekunde");
		t.board(250, 36, 222, 33);
		int far = -1;
		for (int i = 0; i < Task.RUN.length; i++) if (r.passed[i] > 0) far = i;
		d.fitted("So weit kam der beste ganze Lauf", 258, 42, 0.75F, 200, Look.GREY);
		if (far < 0) d.fitted("Noch kein Schritt geschafft", 258, 52, 1.1F, 200, Look.TEXT);
		else {
			d.item(Task.RUN[far].icon, 265, 58, 12);
			d.fitted(Task.RUN[far].title, 275, 53, 1.15F, 100, Look.GREEN);
			d.right("nach " + Follow.time(r.fastest[far]), 464, 54.5F, 0.9F, Look.TEXT);
		}

		t.board(10, 73, 236, 212);
		t.head("Schaffen so viele ganze Läufe", 18, 78);
		t.head("Schnellster", 190, 78);
		float y = 90;
		for (int i = 0; i < Task.RUN.length; i++) {
			Task s = Task.RUN[i];
			float v = r.lately[i], o = t.spot("step" + s, 14, y, 228, 18, b -> {
				Sound.click();
				chosen = chosen == s ? null : s;
			}, s.title + ": " + s.words, "Insgesamt " + r.passed[i] + " von " + r.runs + " ganzen Läufen", "Jeder fängt ohne alles in einer neuen Übungswelt an", "Klick: zeigt rechts, wie sich das entwickelt hat");
			d.round(14, y, 228, 18, 2, chosen == s ? Look.CHOSEN : Look.mix(Look.HOLE, Look.HOVER, o));
			d.item(s.icon, 24, y + 9, 13);
			d.fitted(s.title, 34, y + 3, 0.82F, 84, r.passed[i] == 0 ? Look.GREY : Look.TEXT);
			d.right(r.passed[i] == 0 ? "noch nie" : v < 0.01F ? "unter 1 %" : Math.round(100 * v) + " %", 180, y + 3, 0.78F, r.passed[i] == 0 ? Look.GREY : Look.GREEN);
			d.round(34, y + 12.5F, 146, 3, 1, 0xFF22323D);
			float w = 146 * t.glide("share" + s, v);
			if (w > 1) d.round(34, y + 12.5F, w, 3, 1, Look.GREEN);
			d.right(Follow.time(r.fastest[i]), 236, y + 5.5F, 0.85F, r.fastest[i] == 0 ? Look.GREY : Look.TEXT);
			y += 19.3F;
		}

		t.board(250, 73, 222, 102);
		if (chosen == null) RacePage.curve(t, null, 258, 79, 208, 92);
		else {
			t.button("all", "Zurück", 430, 77, 36, 11, () -> chosen = null);
			share(t, chosen, 258, 79, 208, 92);
		}
		t.board(250, 179, 222, 106);
		classes(t);
	}

	/** In how many whole runs they got there. */
	private static void share(LabScreen t, Task of, float x, float y, float w, float h) {
		List<Academy.Gen> all = Academy.history();
		t.head(of.title + " in ganzen Läufen", x, y);
		if (all.size() < 2) return;
		int step = Math.max(1, all.size() / 200), n = (all.size() - 1) / step + 1;
		float[] xs = new float[n], ys = new float[n];
		for (int i = 0; i < n; i++) {
			Academy.Gen g = all.get(all.size() - 1 - (n - 1 - i) * step);
			xs[i] = g.number();
			ys[i] = 100 * g.lately()[of.step];
		}
		Chart.draw(t, List.of(new Chart.Line("Geschafft", Look.GREEN, xs, ys)), x - 2, y + 10, w, h - 12, 0, 100, v -> Math.round(v) + " %", v -> "Generation " + Math.round(v));
	}

	/** One line for each, the newest on top. The fuller a box, the more of them got there. */
	private void classes(LabScreen t) {
		Pen d = t.d;
		List<Academy.Gen> all = Academy.history();
		t.head("Generationen", 258, 184);
		if (all.isEmpty()) {
			d.wrapped("Noch keine. Starte das Training auf der Übersicht.", 258, 200, 0.82F, 200, Look.GREY);
			return;
		}
		for (int i = 0; i < Task.RUN.length; i++) d.item(Task.RUN[i].icon, 325 + i * 11, 188, 8);
		d.right("Können", 462, 184, 0.72F, Look.GREY);
		t.scroll("rows", 258, 196, 210, 85, top -> {
			int size = all.size();
			for (int n = 0; n < size; n++) {
				float y = top + n * 13;
				if (!t.visible(y, 13)) continue;
				Academy.Gen g = all.get(size - 1 - n);
				float o = t.spot("row" + g.number(), 258, y, 206, 12, b -> {
					Sound.click();
					t.go(Page.CLASSES);
				}, "Generation " + g.number(), "nach " + Look.span(g.seconds()) + " Training", "Klick: frühere Generationen ansehen");
				d.round(258, y, 206, 12, 2, Look.mix(Look.HOLE, Look.HOVER, o));
				d.fitted("Gen. " + g.number(), 262, y + 3, 0.78F, 54, n == 0 ? Look.GOLD : Look.TEXT);
				for (int i = 0; i < Task.RUN.length; i++) {
					float x = 320.5F + i * 11, v = g.lately()[i];
					d.round(x, y + 2, 9, 8, 1, 0xFF22323D);
					if (v > 0.005F) d.round(x, y + 2, 9, 8, 1, Look.mix(0xFF17402A, Look.GREEN, v));
				}
				d.right(Math.round(100 * g.skill()) + " %", 460, y + 3, 0.78F, Look.GREY);
			}
			return size * 13F;
		});
	}
}
