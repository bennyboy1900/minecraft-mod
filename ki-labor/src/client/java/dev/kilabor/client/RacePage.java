package dev.kilabor.client;

import dev.kilabor.mc.Live;
import dev.kilabor.mc.Session;
import dev.kilabor.play.Replay;
import dev.kilabor.play.Run;
import dev.kilabor.play.RunSession;
import dev.kilabor.play.School;
import dev.kilabor.play.Stage;

import java.util.ArrayList;
import java.util.List;

/** Everything about the speedrun. Every number on these pages comes from a run in a real world. */
final class RacePage {
	private static final int[] BOTS = {1, 2, 3, 4, 6, 8}, MINUTES = {10, 20, 30, 45, 60, 90};
	static final int[] FAST = {10, 20, 40, 100, 1000};
	static final String[] SPEEDS = {"Zeitlupe", "Normal", "2×", "5×", "Vollgas"};
	private Run open;
	private float sure = -9;

	/** Starts the next generation, always in worlds nobody has touched yet. */
	static void start(LabScreen t) {
		String no = LabWorld.fresh(School.seed(), School.bots(), () -> Order.here(p -> {
			Live.race(p);
			Follow.wanted = true;
		}));
		if (no != null) t.say(no, Look.GOLD);
	}

	/** Shows a run once more, in a new world from the same seed. */
	static void play(LabScreen t, Run r, Stage from) {
		int at = from == null || r.mark[from.ordinal()] < 0 ? 0 : Replay.before(r.mark[from.ordinal()]);
		String no = LabWorld.fresh(r.seed, 1, () -> Order.here(p -> {
			Live.speed(20);
			Live.replay(r, at, p);
			Follow.wanted = true;
		}));
		if (no != null) t.say(no, Look.GOLD);
	}

	// ------------------------------------------------------------------ the first page

	void home(LabScreen t) {
		if (Order.host() && Live.race() != null) running(t, Live.race());
		else if (Order.host() && Live.replay() != null) replaying(t, Live.replay());
		else idle(t);
	}

	private void idle(LabScreen t) {
		Pen d = t.d;
		int next = School.next(), n = School.bots();
		Run best = School.champion();
		t.board(10, 36, 300, 104);
		d.round(20, 46, 40, 40, 3, Look.HOLE);
		d.item("dragon_head", 40, 66, 30);
		d.fitted("Speedrun zum Enderdrachen", 70, 46, 1.25F, 232, Look.TEXT);
		d.wrapped(n == 1 ? "Ein Bot läuft in einer frischen Welt los." : n + " Bots laufen gleichzeitig los. Jeder ist allein in seiner eigenen, frischen Kopie derselben Welt.", 70, 61, 0.85F, 232, Look.GREY);
		d.fitted(next == 0 ? "Den Weg zum Drachen kennen sie schon. Was am schnellsten geht, lernen sie jetzt." : "Die Besten aus " + (next == 1 ? "Generation 0" : "den Generationen 0 bis " + (next - 1)) + " geben ihr Können weiter.", 20, 93, 0.8F, 282, Look.GREY);
		t.big("race", "Generation " + next + " starten", 20, 107, 280, 24, true, Look.GREEN, () -> start(t), "Öffnet eine neue Welt und du schaust direkt zu");

		t.board(314, 36, 158, 104);
		t.head("Das wissen sie schon", 322, 42);
		float y = 54;
		if (best == null) d.wrapped("Wie man Minecraft durchspielt. Nach der ersten Generation steht hier, wie der Beste es macht.", 322, y, 0.8F, 142, Look.GREY);
		else {
			List<String> found = School.memo().words();
			y += d.wrapped(found.isEmpty() ? School.wander() ? "Neue Map, alles muss erst gefunden werden" : "Auf dieser Map noch nichts gefunden" : "Gefunden: " + String.join(", ", found), 322, y, 0.8F, 142, found.isEmpty() ? Look.GREY : Look.GREEN) + 3;
			// First what they have learned from their own mistakes.
			for (String w : School.lessons()) {
				if (y > 104) break;
				y += d.wrapped(w, 322, y, 0.75F, 142, Look.GREEN) + 2;
			}
			for (String w : best.genes.words()) {
				if (y > 130) break;
				d.fitted("• " + w, 322, y, 0.75F, 142, Look.TEXT);
				y += 10;
			}
		}

		t.board(10, 144, 462, 58);
		t.head("Schnellste Zeit bis zu jedem Schritt (Klick spielt den Lauf im Spiel ab)", 18, 150);
		float step = 446F / Stage.COUNT;
		for (Stage s : Stage.values()) {
			Run r = fastest(s);
			float x = 18 + s.ordinal() * step, w = step - 3, o = t.spot("st" + s, x, 161, w, 36, b -> {
				if (r == null) return;
				Sound.click();
				watch(t, r, s);
			}, s.title, r == null ? "Noch keiner war so weit" : r.title() + ": " + Stage.time(r.at[s.ordinal()]));
			d.round(x, 161, w, 36, 2, r == null ? Look.HOLE : Look.mix(0xFF17402A, 0xFF1F6A3A, o));
			d.item(s.icon, x + w / 2, 172, 15);
			if (r == null) d.round(x, 161, w, 36, 2, 0x900B141B);
			d.fittedCentered(Stage.time(r == null ? -1 : r.at[s.ordinal()]), x + w / 2, 185, 0.8F, w - 4, r == null ? Look.GREY : Look.TEXT);
		}

		t.board(10, 206, 300, 79);
		t.head("So weit kommt jede Generation", 18, 211);
		chart(t, 16, 220, 288, 62);
		t.board(314, 206, 158, 79);
		t.head("Bester Lauf", 322, 211);
		if (best == null) d.wrapped("Noch keiner.", 322, 223, 0.85F, 142, Look.GREY);
		else {
			d.fitted(best.name, 322, 222, 1.2F, 142, Look.TEXT);
			d.fitted(line(best), 322, 236, 0.85F, 142, Look.GREEN);
			t.button("best", "Im Spiel anschauen", 322, 249, 142, 15, School.kept(best), () -> watch(t, best, null));
		}
		Run sample = School.sample();
		if (sample != null) t.button("sample", "Beispiel: " + (sample.at[Stage.DRAGON.ordinal()] >= 0 ? "Lauf bis zum Drachen" : "ein guter Lauf"), 322, 267, 142, 15, () -> play(t, sample, null), "Diesen Lauf hat ein fertiger Speedrunner vorher aufgenommen.", "Deine Bots müssen da erst hinkommen.");
	}

	/** Only what has been recorded can be seen. */
	private void watch(LabScreen t, Run r, Stage s) {
		if (School.kept(r)) play(t, r, s);
		else t.say("Von diesem Lauf gibt es keine Aufnahme mehr", Look.GOLD);
	}

	private static Run fastest(Stage s) {
		return School.fastest(s);
	}

	static String line(Run r) {
		Stage s = r.far();
		return s == null ? "Noch kein Schritt geschafft" : s.title + " nach " + Stage.time(r.at[s.ordinal()]);
	}

	/** Steps the best and the average one of each generation got done. */
	private void chart(LabScreen t, float x, float y, float w, float h) {
		List<School.Class> all = School.classes();
		float[] xs = new float[all.size()], best = new float[xs.length], mean = new float[xs.length];
		for (int i = 0; i < xs.length; i++) {
			School.Class c = all.get(i);
			xs[i] = c.number;
			for (Run r : c.runs) {
				float v = r.far() == null ? 0 : r.far().ordinal() + 1;
				best[i] = Math.max(best[i], v);
				mean[i] += v / c.runs.size();
			}
		}
		if (xs.length < 2) {
			t.d.fittedCentered(xs.length == 0 ? "Hier siehst du, wie sie besser werden." : "Ab der zweiten Generation siehst du hier, wie sie besser werden.", x + w / 2, y + h / 2 - 6, 0.85F, w - 10, Look.GREY);
			return;
		}
		Chart.draw(t, List.of(new Chart.Line("Bester", Look.GREEN, xs, best), new Chart.Line("Durchschnitt", 0xFF338CED, xs, mean)), x, y, w, h, 0, Stage.COUNT, v -> Integer.toString((int) Math.round(v)), v -> "Generation " + Math.round(v));
	}

	// ------------------------------------------------------------------ while something is going on

	private static int speed() {
		return Live.server() == null ? 20 : Math.round(Live.server().tickRateManager().tickrate());
	}

	private static int chip() {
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
		List<Session.View> all = Live.views;
		List<Run> runs = race.runs();
		t.board(10, 36, 462, 249);
		d.fitted(race.title(), 18, 44, 1.35F, 230, Look.TEXT);
		d.fitted(!race.started() ? "Die Welt wird gerade gebaut. Gleich geht es für alle gleichzeitig los." : race.over ? race.free != null ? "Vorbei. Diese Runde zählt nicht fürs Training." : "Vorbei. Das Können der Besten geht in die nächste Generation." : (race.free != null && race.free.crowd() ? "Alle in einer Welt, jeder spielt für sich. Noch " : "Jeder allein in seiner eigenen Welt. Noch ") + Stage.time(race.left()) + " bis zum Ende.", 18, 59, 0.8F, 270, Look.GREY);
		t.toggle("mark", "Bot markieren", 300, 43, 90, Live.highlight, v -> Live.highlight = v, "Leuchtet, auch durch Wände");
		t.button("end", race.over || race.free != null ? "Beenden" : "Jetzt auswerten", 392, 42, 72, 16, () -> {
			Follow.stop();
			LabWorld.cancel();
			Order.here(p -> Live.stop());
		}, "Hört auf. Was sie bis jetzt geschafft haben, zählt.");
		t.scroll("bots", 18, 72, 446, 138, y -> {
			for (int i = 0; i < runs.size() && i < all.size(); i++) {
				Run r = runs.get(i);
				Session.View v = all.get(i);
				float ry = y + i * 34;
				if (!t.visible(ry, 32)) continue;
				int k = i;
				float o = t.spot("bot" + i, 18, ry, 440, 31, b -> {
					t.minecraft().gui.setScreen(null);
					Follow.start(k);
				}, "Klicken, um zuzuschauen");
				d.round(18, ry, 440, 31, 2, Follow.bot() == k ? Look.CHOSEN : Look.mix(Look.HOLE, Look.HOVER, o));
				d.fitted(r.name, 24, ry + 4, 0.95F, 96, Look.TEXT);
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
		t.chips("fast", SPEEDS, 18, y, 446, chip(), i -> {
			LabWorld.pace = FAST[i];
			Order.here(p -> Live.speed(FAST[i]));
		});
	}

	private void buttons(LabScreen t, float y) {
		t.big("follow", "Weiter zuschauen", 18, y, 268, 24, true, Look.GREEN, () -> {
			t.minecraft().gui.setScreen(null);
			if (Follow.bot() < 0) Follow.wanted = true;
		});
		t.button("fly", "Selbst herumfliegen", 296, y + 2, 168, 20, () -> {
			t.minecraft().gui.setScreen(null);
			Follow.stop();
		}, "Als Zuschauer durch die Welt fliegen. " + Follow.WATCH.getTranslatedKeyMessage().getString() + " bringt dich zurück zum Bot.");
	}

	private void replaying(LabScreen t, Replay r) {
		Pen d = t.d;
		t.board(10, 36, 462, 249);
		d.fitted(r.run.title(), 18, 44, 1.35F, 340, Look.TEXT);
		d.fitted("Aufnahme eines echten Laufs. " + line(r.run) + ", " + r.run.deaths + "× gestorben.", 18, 59, 0.85F, 340, Look.GREY);
		t.button("end", "Schließen", 392, 42, 72, 16, () -> {
			Follow.stop();
			Order.here(p -> Live.stop());
		});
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
		pace(t, 210);
		buttons(t, 238);
	}

	// ------------------------------------------------------------------ the best runs

	void best(LabScreen t) {
		Pen d = t.d;
		t.board(10, 36, 462, 249);
		d.fitted("Beste Läufe", 18, 43, 1.25F, 200, Look.TEXT);
		d.fitted("Ein Klick, und du siehst ihn im Spiel, kurz bevor er den Schritt schafft.", 104, 47, 0.8F, 360, Look.GREY);
		t.head("Schritt", 18, 62);
		t.head("Am schnellsten", 140, 62);
		t.head("Als Erster überhaupt", 304, 62);
		t.scroll("records", 18, 73, 446, 206, y -> {
			for (Stage s : Stage.values()) {
				float ry = y + s.ordinal() * 25;
				if (!t.visible(ry, 24)) continue;
				d.round(18, ry, 440, 22, 2, Look.HOLE);
				d.item(s.icon, 30, ry + 11, 15);
				d.fitted(s.title, 44, ry + 7.5F, 0.9F, 92, Look.TEXT);
				record(t, "f" + s, School.fastest(s), s, 140, ry);
				record(t, "e" + s, School.first(s), s, 304, ry);
			}
			return Stage.COUNT * 25F;
		});
	}

	private void record(LabScreen t, String id, Run r, Stage s, float x, float y) {
		Pen d = t.d;
		if (r == null) {
			d.fitted("Noch keiner", x + 5, y + 7.5F, 0.85F, 140, Look.GREY);
			return;
		}
		float o = t.spot(id, x, y + 2, 152, 18, b -> {
			Sound.click();
			play(t, r, s);
		}, "Im Spiel anschauen");
		d.round(x, y + 2, 152, 18, 2, Look.mix(Look.ROW, 0xFF1F6A3A, o));
		for (int i = 0; i < 4; i++) d.rect(x + 6 + i, y + 7.5F + i, 1, 7 - 2 * i, Look.GREEN);
		d.fitted(Stage.time(r.at[s.ordinal()]), x + 15, y + 7.5F, 0.9F, 34, Look.TEXT);
		d.fitted(r.name + " · Gen. " + r.generation, x + 52, y + 8, 0.8F, 96, Look.GREY);
	}

	// ------------------------------------------------------------------ all generations

	void classes(LabScreen t) {
		Pen d = t.d;
		List<School.Class> all = new ArrayList<>(School.classes()).reversed();
		t.board(10, 36, 312, 249);
		t.head("Alle Generationen, jede Zeile ein echter Lauf", 18, 42);
		if (all.isEmpty()) d.wrapped("Noch keine. Starte die erste auf der Übersicht.", 18, 56, 0.9F, 296, Look.GREY);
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
					d.fitted(r.name, 23, ry + 4, 0.8F, 52, Look.TEXT);
					for (Stage s : Stage.values()) {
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
		d.fitted("Generation " + r.generation + ", " + r.deaths + "× gestorben", 334, 57, 0.8F, 130, Look.GREY);
		float y = 70;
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
		t.button("watch", School.kept(r) ? "Im Spiel anschauen" : "Aufnahme gelöscht", 334, 266, 130, 15, School.kept(r), () -> play(t, r, null), School.kept(r) ? "" : "Behalten werden Rekorde und die letzten acht Läufe");
	}

	// ------------------------------------------------------------------ a round of one's own

	private static final int[] MANY = {1, 2, 4, 8, 25, 50, 100, 300};
	private static final String[] HOW = {"Wie trainiert", "Anfänger", "Okay", "Gut", "Profi"};
	private int many = 2, how, length = 2;

	void free(LabScreen t) {
		if (Order.host() && Live.race() != null) {
			running(t, Live.race());
			return;
		}
		Pen d = t.d;
		boolean crowd = MANY[many] > dev.kilabor.play.Lane.MOST;
		t.board(10, 36, 462, 249);
		d.fitted("Eigene Runde", 18, 44, 1.35F, 440, Look.TEXT);
		d.fitted("Nur zum Zuschauen, immer in einer nagelneuen Welt. Dein Training ändert sich dadurch nicht.", 18, 60, 0.85F, 446, Look.GREY);
		t.head("Wie viele Bots?", 18, 80);
		t.chips("many", names(MANY), 18, 90, 446, many, i -> many = i);
		d.wrapped(crowd ? "Alle in einer Welt, aber mit Abstand: Jeder startet an seinem eigenen Platz und spielt nur für sich." + (MANY[many] >= 100 ? " So viele Bots sind extrem viel Rechenarbeit, das Spiel läuft dann in Zeitlupe." : "")
				: "Jeder bekommt eine eigene Kopie derselben Welt. Keiner kann dem anderen etwas wegnehmen.", 18, 108, 0.8F, 446, crowd && MANY[many] >= 100 ? Look.GOLD : Look.GREY);
		t.head("Wie gut sollen sie sein?", 18, 134);
		t.chips("how", HOW, 18, 144, 446, how, i -> how = i);
		d.wrapped(how == 0 ? School.champion() == null ? "So wie dein Training sie gemacht hat. Du hast noch keine Generation laufen lassen, deshalb spielen sie wie am Anfang." : "So wie dein Training sie bis jetzt gemacht hat: der Beste und seine Nachfolger." : how == 1 ? "Kämpfen schlecht, brauchen lange und sterben oft. Zum Lachen." : how == 2 ? "Kommen klar, machen aber noch viele Fehler." : how == 3 ? "Spielen ordentlich und schaffen es oft in den Nether." : "Das Beste, was die Bots können, egal wie weit dein Training ist.", 18, 162, 0.8F, 446, Look.GREY);
		t.head("Wie lange, in Spielminuten?", 18, 184);
		t.chips("length", names(MINUTES), 18, 194, 446, length, i -> length = i);
		d.wrapped("Danach ist die Runde vorbei. Bei „Vollgas“ geht das viel schneller als in echt.", 18, 212, 0.8F, 446, Look.GREY);
		t.big("free", "Runde starten", 18, 240, 446, 28, true, Look.GREEN, () -> {
			var round = new RunSession.Free(MANY[many], crowd, how - 1, MINUTES[length]);
			String no = LabWorld.fresh(new java.util.Random().nextLong(), crowd ? 1 : MANY[many], () -> Order.here(p -> {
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
		t.head("Wie viele Bots pro Generation?", 18, 42);
		t.chips("bots", names(BOTS), 18, 51, 246, TrainingPage.at(BOTS, School.bots()), i -> School.bots(BOTS[i]));
		d.wrapped("Mehr Bots probieren mehr aus, aber das Spiel läuft langsamer. 4 passt für die meisten PCs.", 18, 68, 0.75F, 246, Look.GREY);
		t.head("Wie lange läuft eine Generation? (Spielminuten)", 18, 86);
		t.chips("time", names(MINUTES), 18, 95, 246, TrainingPage.at(MINUTES, School.minutes()), i -> School.minutes(MINUTES[i]));
		d.wrapped("Kurz: viele Generationen, aber keiner kommt bis ins Ende. Lang: genug Zeit bis zum Drachen.", 18, 111, 0.75F, 246, Look.GREY);
		t.toggle("auto", "Nächste Generation startet von selbst", 18, 128, 246, School.auto(), School::auto);
		d.fitted("10 Sekunden Pause, dann geht es ohne dich weiter.", 18, 141, 0.75F, 246, Look.GREY);
		t.toggle("wander", "Jede Generation bekommt eine neue Map", 18, 151, 246, School.wander(), School::wander);
		d.wrapped(School.wander() ? "Alle in einer Generation spielen die gleiche Map, danach kommt eine neue. So lernen sie Minecraft und nicht nur eine Map." : "Es bleibt immer die gleiche Map. Sie merken sich, wo Lava, Festung und Stronghold sind, und werden dort schneller.", 18, 164, 0.75F, 246, Look.GREY);
		t.toggle("night", "Es wird Nacht", 18, 183, 246, School.night(), School::night);
		d.fitted(School.night() ? "Wie im echten Spiel. Nachts sterben sie oft und fangen dann von vorn an." : "Immer Tag: weniger Monster, die Bots kommen viel weiter.", 18, 196, 0.75F, 246, Look.GREY);
		t.toggle("hud", "Infos beim Zuschauen einblenden", 18, 207, 246, Follow.hud, v -> Follow.hud = v);
		d.fitted("Schritte, Rangliste und Leben am Bildschirmrand.", 18, 220, 0.75F, 246, Look.GREY);
		boolean really = t.age - sure < 4;
		t.button("move", "Andere Map nehmen", 18, 232, 120, 16, () -> {
			School.move();
			t.say("Die nächste Generation läuft auf einer anderen Map", Look.GREEN);
		}, "Was sie gelernt haben, bleibt.");
		t.button("forget", really ? "Wirklich?" : "Bei null anfangen", 144, 232, 120, 16, () -> {
			if (t.age - sure < 4) {
				School.forget();
				open = null;
				sure = -9;
				t.say("Alles vergessen", Look.GREEN);
			} else sure = t.age;
		}, "Löscht alles Gelernte. Die Aufnahmen bleiben.");
		String k = Follow.OPEN.getTranslatedKeyMessage().getString(), u = Follow.WATCH.getTranslatedKeyMessage().getString(), a = Follow.LAST.getTranslatedKeyMessage().getString(), b = Follow.NEXT.getTranslatedKeyMessage().getString();
		d.wrapped("Tasten: " + k + " Menü · " + u + " Kamera lösen oder zurück · " + a + " und " + b + " anderer Bot, in Aufnahmen anderer Schritt · Tab halten: alle Schritte", 18, 252, 0.8F, 246, Look.GREY);
		t.board(276, 36, 196, 249);
		t.head("So funktioniert es", 284, 43);
		String[] lines = {
				"Eine Generation ist ein Rennen. Alle starten in genau der gleichen Welt, aber jeder in seiner eigenen Kopie. Keiner hilft, keiner nimmt dem anderen etwas weg. Wer stirbt, fängt am Startpunkt wieder an.",
				"Wie man läuft, abbaut, kämpft und ein Portal gießt, können die Bots von Haus aus, mal besser, mal schlechter.",
				"Lernen müssen sie, wie man es am besten anstellt. Sterben zu viele am gleichen Fehler, zum Beispiel ohne Essen, macht es die nächste Generation anders. Jede Generation läuft auf einer neuen Map, damit sie Minecraft lernen und nicht nur eine Map auswendig.",
				"Wer am weitesten kommt, gibt das weiter. Die anderen probieren kleine Änderungen aus. So wird es mit der Zeit besser, aber nicht jedes Mal: Pech gibt es auch.",
				"Jede Zahl hier kommt aus einem echten Lauf in einer echten Welt."};
		float y = 56;
		for (String line : lines) y += d.wrapped(line, 284, y, 0.8F, 180, Look.TEXT) + 6;
	}

	private static String[] names(int[] all) {
		String[] s = new String[all.length];
		for (int i = 0; i < s.length; i++) s[i] = Integer.toString(all[i]);
		return s;
	}
}
