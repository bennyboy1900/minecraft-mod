package dev.kilabor.client;

import dev.kilabor.lab.Group;
import dev.kilabor.lab.Snapshot;
import dev.kilabor.macro.Milestone;
import dev.kilabor.macro.Quest;
import dev.kilabor.mc.Live;
import dev.kilabor.sim.DuelEnv;
import dev.kilabor.sim.Kit;

import java.util.List;

/** How the chosen group is doing, at one glance. */
final class HomePage {
	private static final String[] PHASES = {"Anfänger", "Fortgeschritten", "Erfahren", "Experte"};
	private static final String[] NEEDS = {
			"Phase 1: probiert zufällig herum und lernt laufen, abbauen und überleben",
			"Phase 2: bewegt sich sicher und baut erste Werkzeuge, oder kämpft schon brauchbar",
			"Phase 3: kommt in der Prüfung weiter als 70 % des Spiels, kämpft und bewegt sich gut",
			"Phase 4: spielt das Spiel in fast jeder Prüfung durch, kämpft stark, beherrscht Bridge, MLG und Clutch"};

	private static final String[] FIGHTER = {
			"Phase 1: probiert zufällig herum und lernt, wie man überhaupt trifft",
			"Phase 2: schlägt die Übungsgegner in jedem zweiten Kampf",
			"Phase 3: schlägt sie mit jedem Kit in drei von vier Kämpfen und gewinnt auch gegen frühere Generationen",
			"Phase 4: beherrscht alle Kits, gewinnt neun von zehn Übungskämpfen"};

	private static String[] needs(Group g) {
		return g.config.quest == Quest.PVP ? FIGHTER : NEEDS;
	}

	void draw(LabScreen t) {
		Pen d = t.d;
		Group g = LabScreen.group();
		t.groups(34);
		// Phase and start.
		t.board(10, 54, 148, 100);
		Quest q = g.config.quest;
		boolean pvp = q == Quest.PVP;
		int phase = g.phase();
		d.text("Phase " + phase, 19, 61, 1.5F, Look.TEXT);
		d.text(PHASES[phase - 1], 19, 77, 0.9F, Look.GREY);
		for (int i = 0; i < 4; i++) {
			float on = t.glide("phase" + g.id + i, i < phase ? 1 : 0);
			d.round(19 + i * 33, 90, 30, 5, 1, Look.HOLE);
			d.round(19 + i * 33, 90, 30 * on, 5, 1, Look.GREEN);
			t.spot("phase" + i, 19 + i * 33, 86, 30, 13, b -> {
			}, needs(g)[i], "Folgt allein aus den Prüfungsergebnissen");
		}
		t.big("run", g.running ? "Training pausieren" : g.samples == 0 ? "Training starten" : "Weiter trainieren", 19, 103, 130, 22, true, g.running ? Look.GOLD : Look.GREEN, () -> {
			if (g.running) LabScreen.lab().stop(g);
			else LabScreen.lab().start(g);
		}, g.running ? "Der Stand wird gespeichert" : "Läuft auch weiter, wenn das Menü zu ist");
		if (!LabScreen.all()) {
			d.fitted(g.running ? "Trainiert gerade" : g.samples == 0 ? g.elo > 1001 ? "Kann schon kämpfen, wird weiter besser" : "Weiß noch gar nichts" : "Pausiert und gespeichert", 19, 132, 0.8F, 130, g.running ? Look.GREEN : Look.GREY);
			d.fitted("Geübt: " + Look.span(g.milliseconds / 1000) + " · " + g.config.bots + " Bots", 19, 142, 0.8F, 130, Look.GREY);
			card(t, 163, q.icon, "Zuschauen", pvp ? "Zwei Bots kämpfen in normalem Tempo. Die Kamera folgt dem Besten." : "Ein Bot spielt „" + LabScreen.brief(q) + "“ in normalem Tempo. Die Kamera folgt ihm.", "Bot zuschauen", () -> Watch.goal(t));
			card(t, 319, "iron_sword", "Selbst kämpfen", "Tritt im 1 gegen 1 gegen einen deiner Bots an.", "Gegner aussuchen", () -> t.go(Page.DUEL));
			lower(t, g, pvp);
			return;
		}
		String doing = g.running ? g.doing + " · " + Look.number(g.throughput) + " Entscheidungen/s" : g.samples == 0 ? g.elo > 1001 ? "Kann schon kämpfen, wird weiter besser" : "Weiß noch gar nichts" : "Pausiert und gespeichert";
		d.fitted(doing, 19, 132, 0.8F, 130, g.running ? Look.GREEN : Look.GREY);
		d.fitted("Generation " + g.last().number + " · " + g.config.bots + " Bots · " + Look.span(g.milliseconds / 1000), 19, 142, 0.8F, 130, Look.GREY);

		float x = 163, w = 75;
		t.tile("Versuche", Look.number(g.tries()), x, 54, w, "Abgeschlossene Versuche in allen Übungen");
		t.tile("Zuletzt geschafft", Look.percent(g.recent), x + w + 3, 54, w, "Anteil geschaffter Versuche zuletzt.", "Die Übungen werden mit dem Können schwerer,", "deshalb pendelt sie sich um 50 % ein.");
		t.tile("Spielstärke", Math.round(g.elo) + " Elo", x + 2 * (w + 3), 54, w, "Generation 0 hat 1000. Je 400 Punkte mehr", "bedeuten zehnmal so gute Siegchancen im 1 gegen 1.");
		if (pvp) t.tile("Übungskämpfe", Look.percent(g.arts()), x + 3 * (w + 3), 54, w, "Siege gegen fest programmierte Übungsgegner,", "im Mittel über alle Kits");
		else t.tile("Ø Überlebenszeit", g.survival == 0 ? "–" : Look.time(g.survival), x + 3 * (w + 3), 54, w, "Mittlere Dauer eines ganzen Lebens");
		t.tile("PvP-Siege", Look.number(g.duelWins), x, 90, w, "Von " + Look.number(g.duels) + " Kampfteilnahmen");
		if (pvp) {
			t.tile("Kits gemeistert", kits(g) + " von " + DuelEnv.ARTS.length, x + w + 3, 90, w, "Mit so vielen Kits gewinnt der Bot mindestens", "drei von vier Übungskämpfen");
			t.tile("Längste Combo", combo(g) + " Treffer", x + 2 * (w + 3), 90, w, "Von allen Bots der Gruppe");
		} else {
			t.tile(q.win, Look.number(g.victories), x + w + 3, 90, w, "Wie oft ein Bot von null bis ans Ziel kam.", "Fast immer in der schnellen Simulation, siehe Statistiken.");
			t.tile("Schnellster Lauf", g.fastest == 0 ? "–" : Look.time(g.fastest), x + 2 * (w + 3), 90, w, "Von null bis ans Ziel, in Spielzeit");
		}
		t.tile("Aus echten Welten", Look.number(g.liveSamples), x + 3 * (w + 3), 90, w, "Erfahrungen aus Arenen, Survival-Welten und Duellen");
		String weak = g.weakness == null ? "Der Trainer sucht nach der ersten Prüfung nach Schwächen." : "Schwächste Fähigkeit: " + g.weakness.title + (g.config.coach ? ". Der Trainer übt sie jetzt häufiger." : ".");
		t.board(x, 126, 309, 28);
		d.item(g.weakness == null ? "spyglass" : g.weakness.icon, x + 15, 140, 16);
		d.wrapped(weak, x + 29, 132 + (d.width(weak, 0.85F) > 272 ? 0 : 4), 0.85F, 272, Look.TEXT);

		lower(t, g, pvp);
	}

	private static void card(LabScreen t, float x, String icon, String title, String text, String label, Runnable action) {
		t.board(x, 54, 153, 100);
		t.d.round(x + 8, 62, 26, 26, 3, Look.HOLE);
		t.d.item(icon, x + 21, 75, 19);
		t.d.fitted(title, x + 41, 71, 1.15F, 106, Look.TEXT);
		t.d.wrapped(text, x + 8, 94, 0.8F, 138, Look.GREY);
		t.big("card" + title, label, x + 8, 126, 137, 21, true, Look.GREEN, action);
	}

	private void lower(LabScreen t, Group g, boolean pvp) {
		Pen d = t.d;
		Quest q = g.config.quest;
		t.board(10, 158, 462, 46);
		t.head(q.way, 17, 163);
		if (pvp) arts(t, g);
		else way(t, g);

		// The curve and what happened.
		t.board(10, 208, 304, 77);
		t.head(LabScreen.all() ? "Können über die Generationen (Mittel aller Prüfungen)" : "So gut sind sie geworden", 17, 213);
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
			t.button("towatch", "Zu den Bots", 325, 252, 68, 16, () -> {
				t.minecraft().gui.setScreen(null);
				Follow.wanted = true;
			});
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

	private static int kits(Group g) {
		int n = 0;
		for (Kit.Preset p : DuelEnv.ARTS) if (g.art[p.ordinal()] >= 0.75F) n++;
		return n;
	}

	private static int combo(Group g) {
		int best = 0;
		for (var b : g.bots) best = Math.max(best, b.bestCombo);
		return best;
	}

	/** How well it fights with each of the kits. */
	private void arts(LabScreen t, Group g) {
		Pen d = t.d;
		d.right("Siege gegen Übungsgegner in letzter Zeit", 465, 163, 0.8F, Look.GREY);
		float step = 450F / DuelEnv.ARTS.length;
		for (int i = 0; i < DuelEnv.ARTS.length; i++) {
			Kit.Preset p = DuelEnv.ARTS[i];
			int k = p.ordinal();
			float v = g.art[k], x = 16 + step * i, o = t.spot("art" + k, x, 171, step - 2, 31, b -> {
			}, p.title, v < 0 ? "Noch nicht gemessen" : "Gewinnt " + Look.percent(v) + " der Übungskämpfe", Look.number(g.artFights[k]) + " Kämpfe damit trainiert");
			d.round(x, 172, step - 2, 29, 2, Look.mix(Look.HOLE, Look.HOVER, o * 0.6F));
			d.item(p.icon, x + 11, 183, 14);
			d.right(v < 0 ? "–" : Look.percent(v), x + step - 5, 179.5F, 0.75F, Look.TEXT);
			d.bar(x + 3, 195, step - 8, 3, t.glide("artbar" + g.id + k, Math.max(0, v)), v >= 0.75F ? Look.GREEN : Look.GOLD);
		}
	}

	/** How far they get, and which of the steps they really take on the way. */
	private void way(LabScreen t, Group g) {
		Pen d = t.d;
		if (LabScreen.all()) d.right(route(g), 465, 163, 0.8F, Look.GREY);
		List<Milestone> all = g.config.quest.path;
		long most = Math.max(1, g.milestones[0]);
		float step = 450F / all.size(), size = Math.min(15, step - 1.5F), half = size / 2;
		for (int i = 0; i < all.size(); i++) {
			Milestone m = all.get(i);
			int k = m.ordinal();
			float cx = 16 + step * (i + 0.5F);
			long passed = g.milestones[k] + g.skipped[k];
			boolean reached = g.milestones[k] > 0, usual = passed == 0 || g.habit[k] >= 0.5F;
			float bar = t.glide("way" + g.id + k, passed / (float) most), share = t.glide("habit" + g.id + k, g.habit[k]);
			float o = t.spot("mile" + k, cx - step / 2, 172, step, 30, b -> {
			}, m.title, passed == 0 ? "Noch nie so weit gekommen" : Look.number(g.milestones[k]) + "× gemacht, " + Look.number(g.skipped[k]) + "× ausgelassen", passed == 0 ? "" : usual ? Look.percent(g.habit[k]) + " machen diesen Schritt zuletzt" : "Zuletzt lassen ihn " + Look.percent(1 - g.habit[k]) + " aus, es geht auch ohne");
			if (i > 0 && step > size + 1) d.rect(cx - step + half, 181.5F, step - size, 1, passed > 0 ? 0xFF137A24 : Look.HOLE);
			d.round(cx - half, 182 - half, size, size, 2, passed > 0 && usual ? Look.mix(0xFF17402A, 0xFF1F6A3A, o) : Look.HOLE);
			d.item(m.icon, cx, 182, (reached && usual ? 0.75F : 0.62F) * size + o);
			if (passed == 0) d.round(cx - half, 182 - half, size, size, 2, 0xA00B141B);
			else if (!usual) {
				d.round(cx - half, 182 - half, size, size, 2, 0x900B141B);
				d.rect(cx - size / 3, 181.5F, size / 1.5F, 1.2F, Look.GOLD);
			}
			d.rect(cx - half, 193, size, 2.5F, Look.HOLE);
			d.rect(cx - half, 193, size * bar, 2.5F, Look.mix(Look.GOLD, Look.GREEN, passed == 0 ? 1 : share));
		}
	}

	/** How they get into the Nether these days, in words. */
	private static String route(Group g) {
		int[] ways = {Milestone.OBSIDIAN.ordinal(), Milestone.CAST.ordinal(), Milestone.RUIN.ordinal()};
		String[] names = {"mit Diamanten", "gegossen", "Ruine repariert"};
		int best = -1;
		float sum = 0;
		for (int i = 0; i < 3; i++) {
			float v = g.habit[ways[i]];
			sum += v;
			if (v > 0 && (best < 0 || v > g.habit[ways[best]])) best = i;
		}
		if (best < 0 || g.milestones[Milestone.NETHER.ordinal()] == 0) return "Gold durchgestrichen: meist ausgelassen";
		int armor = Milestone.ARMOR.ordinal();
		return "Portal meist " + names[best] + " (" + Look.percent(g.habit[ways[best]] / sum) + ") · Rüstung: " + Look.percent(g.habit[armor]);
	}
}
