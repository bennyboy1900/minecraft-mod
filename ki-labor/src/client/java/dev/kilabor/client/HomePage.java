package dev.kilabor.client;

import dev.kilabor.lab.Group;
import dev.kilabor.lab.Snapshot;
import dev.kilabor.macro.Milestone;
import dev.kilabor.mc.Live;

import java.util.List;

/** How the chosen group is doing, at one glance. */
final class HomePage {
	private static final String[] PHASES = {"Anfänger", "Fortgeschritten", "Erfahren", "Experte"};
	private static final String[] NEEDS = {
			"Phase 1: probiert zufällig herum und lernt laufen, abbauen und überleben",
			"Phase 2: bewegt sich sicher und baut erste Werkzeuge, oder kämpft schon brauchbar",
			"Phase 3: kommt in der Prüfung weiter als 70 % des Spiels, kämpft und bewegt sich gut",
			"Phase 4: spielt das Spiel in fast jeder Prüfung durch, kämpft stark, beherrscht Bridge, MLG und Clutch"};

	void draw(LabScreen t) {
		Pen d = t.d;
		Group g = LabScreen.group();
		t.groups(34);
		// Phase and start.
		t.board(10, 54, 148, 100);
		int phase = g.phase();
		d.text("Phase " + phase, 19, 61, 1.5F, Look.TEXT);
		d.text(PHASES[phase - 1], 19, 77, 0.9F, Look.GREY);
		for (int i = 0; i < 4; i++) {
			float on = t.glide("phase" + g.id + i, i < phase ? 1 : 0);
			d.round(19 + i * 33, 90, 30, 5, 1, Look.HOLE);
			d.round(19 + i * 33, 90, 30 * on, 5, 1, Look.GREEN);
			t.spot("phase" + i, 19 + i * 33, 86, 30, 13, b -> {
			}, NEEDS[i], "Folgt allein aus den Prüfungsergebnissen");
		}
		t.big("run", g.running ? "Training pausieren" : g.samples == 0 ? "Training starten" : "Weiter trainieren", 19, 103, 130, 22, true, g.running ? Look.GOLD : Look.GREEN, () -> {
			if (g.running) LabScreen.lab().stop(g);
			else LabScreen.lab().start(g);
		}, g.running ? "Der Stand wird gespeichert" : "Läuft auch weiter, wenn das Menü zu ist");
		String doing = g.running ? g.doing + " · " + Look.number(g.throughput) + " Entscheidungen/s" : g.samples == 0 ? "Weiß noch gar nichts" : "Pausiert und gespeichert";
		d.fitted(doing, 19, 132, 0.8F, 130, g.running ? Look.GREEN : Look.GREY);
		d.fitted("Generation " + g.last().number + " · " + g.config.bots + " Bots · " + Look.span(g.milliseconds / 1000), 19, 142, 0.8F, 130, Look.GREY);

		float x = 163, w = 75;
		t.tile("Versuche", Look.number(g.tries()), x, 54, w, "Abgeschlossene Versuche in allen Übungen");
		t.tile("Erfolgsquote", Look.percent(g.recent), x + w + 3, 54, w, "Anteil geschaffter Versuche zuletzt.", "Die Übungen werden mit dem Können schwerer,", "deshalb pendelt sie sich um 50 % ein.");
		t.tile("Spielstärke", Math.round(g.elo) + " Elo", x + 2 * (w + 3), 54, w, "Generation 0 hat 1000. Je 400 Punkte mehr", "bedeuten zehnmal so gute Siegchancen im 1 gegen 1.");
		t.tile("Ø Überlebenszeit", g.survival == 0 ? "–" : Look.time(g.survival), x + 3 * (w + 3), 54, w, "Mittlere Dauer eines ganzen Lebens");
		t.tile("PvP-Siege", Look.number(g.duelWins), x, 90, w, "Von " + Look.number(g.duels) + " Kampfteilnahmen");
		t.tile("Durchgespielt", Look.number(g.victories), x + w + 3, 90, w, "Wie oft ein Bot von null bis zum Drachen kam.", "Fast immer in der schnellen Simulation, siehe Statistiken.");
		t.tile("Schnellster Lauf", g.fastest == 0 ? "–" : Look.time(g.fastest), x + 2 * (w + 3), 90, w, "Von null bis zum Drachen, in Spielzeit");
		t.tile("Aus echten Welten", Look.number(g.liveSamples), x + 3 * (w + 3), 90, w, "Erfahrungen aus Arenen, Survival-Welten und Duellen");
		String weak = g.weakness == null ? "Der Trainer sucht nach der ersten Prüfung nach Schwächen." : "Schwächste Fähigkeit: " + g.weakness.title + (g.config.coach ? ". Der Trainer übt sie jetzt häufiger." : ".");
		t.board(x, 126, 309, 28);
		d.item(g.weakness == null ? "spyglass" : g.weakness.icon, x + 15, 140, 16);
		d.wrapped(weak, x + 29, 132 + (d.width(weak, 0.85F) > 272 ? 0 : 4), 0.85F, 272, Look.TEXT);

		// How far they get.
		t.board(10, 158, 462, 46);
		t.head("Weg zum Drachen", 17, 163);
		Milestone[] all = Milestone.values();
		long most = Math.max(1, g.milestones[0]);
		float step = 446F / all.length;
		for (int i = 0; i < all.length; i++) {
			float cx = 18 + step * (i + 0.5F);
			float part = g.milestones[i] / (float) most, bar = t.glide("way" + g.id + i, part);
			boolean reached = g.milestones[i] > 0;
			float o = t.spot("mile" + i, cx - step / 2, 172, step, 30, b -> {
			}, all[i].title, reached ? Look.number(g.milestones[i]) + "× erreicht" : "Noch nie erreicht");
			if (i > 0) d.rect(cx - step + 8, 181.5F, step - 16, 1, reached ? 0xFF137A24 : Look.HOLE);
			d.round(cx - 8, 174, 16, 16, 2, reached ? Look.mix(0xFF17402A, 0xFF1F6A3A, o) : Look.HOLE);
			d.item(all[i].icon, cx, 182, reached ? 12 + o : 10);
			if (!reached) d.round(cx - 8, 174, 16, 16, 2, 0xA00B141B);
			d.rect(cx - 8, 193, 16, 2.5F, Look.HOLE);
			d.rect(cx - 8, 193, 16 * bar, 2.5F, Look.GREEN);
		}

		// The curve and what happened.
		t.board(10, 208, 304, 77);
		t.head("Können über die Generationen (Mittel aller Prüfungen)", 17, 213);
		List<Snapshot> s = g.generations.stream().filter(k -> k.number > 0).toList();
		float[] xs = new float[s.size() + 1], ys = new float[xs.length];
		for (int i = 0; i < s.size(); i++) {
			xs[i + 1] = s.get(i).number;
			ys[i + 1] = StatsPage.mean(s.get(i));
		}
		Chart.draw(t, List.of(new Chart.Line("Können", g.config.color, s.isEmpty() ? new float[0] : xs, s.isEmpty() ? new float[0] : ys)), 16, 222, 292, 60, 0, 1, Look::percent, v -> "Generation " + Math.round(v));
		t.board(318, 208, 154, 77);
		if (Live.busy() && Order.host()) {
			t.head("Gerade in der Welt", 325, 213);
			d.fitted(Live.title, 325, 224, 1, 140, Look.TEXT);
			d.fitted(Live.views.size() + " Bots", 325, 236, 0.85F, 140, Look.GREY);
			t.button("towatch", "Zu den Bots", 325, 252, 68, 16, () -> t.go(Page.WORLDS));
			t.button("tostop", "Beenden", 397, 252, 68, 16, () -> Order.here(p -> Live.stop()));
			return;
		}
		t.head("Ereignisse", 325, 213);
		t.scroll("news", 325, 223, 142, 58, y -> {
			float at = y;
			if (g.news.isEmpty()) at += d.wrapped("Hier steht, wenn etwas zum ersten Mal gelingt.", 325, at, 0.8F, 136, Look.GREY);
			for (String n : g.news) at += d.wrapped(n, 325, at, 0.8F, 136, Look.TEXT) + 3;
			return at - y;
		});
	}
}
