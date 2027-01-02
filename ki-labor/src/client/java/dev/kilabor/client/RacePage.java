package dev.kilabor.client;

import dev.kilabor.life.Academy;
import dev.kilabor.life.School;
import dev.kilabor.life.Task;
import dev.kilabor.mc.Live;
import dev.kilabor.mc.Session;
import dev.kilabor.mc.Watching;

import java.util.ArrayList;
import java.util.List;

/** Everything about those who start from nothing. Every number on these pages was measured while they practised. */
final class RacePage {
	static final int[] FAST = {10, 20, 40, 100, 1000};
	static final String[] SPEEDS = {"Zeitlupe", "Normal", "2×", "5×", "Vollgas"};
	/** What belongs to a whole run and what stands for itself. */
	static final Task[] ALONE = {Task.WALK, Task.JUMP, Task.FIGHT, Task.BUILD, Task.WATER};

	/** Goes to look at them. */
	static void watch(LabScreen t, Watching.Plan plan) {
		Follow.stop();
		String no = LabWorld.enter(() -> Order.here(p -> {
			Live.speed(LabWorld.pace);
			Live.look(plan, p);
			Follow.wanted = true;
		}));
		if (no != null) t.say(no, Look.GOLD);
	}

	private static void practice(LabScreen t, Task task) {
		watch(t, new Watching.Plan(false, task == null ? 16 : 9, task, false, -1));
	}

	private static void trial(LabScreen t, int generation) {
		watch(t, new Watching.Plan(true, 4, null, true, generation));
	}

	private static void train() {
		if (Academy.running()) Academy.pause();
		else Academy.start();
	}

	// ------------------------------------------------------------------ the first page

	void home(LabScreen t) {
		Pen d = t.d;
		School.Report r = Academy.report();
		boolean on = Academy.running(), live = Order.host() && Live.watching() != null;
		int n = Academy.generation();
		t.board(10, 36, 300, 104);
		d.round(20, 46, 40, 40, 3, Look.HOLE);
		d.item("wooden_pickaxe", 40, 66, 30);
		d.fitted(n == 0 ? "Sie können noch gar nichts" : "Generation " + n, 70, 46, 1.25F, 232, Look.TEXT);
		d.wrapped(n == 0 ? "Nicht mal laufen. Sie drücken zufällig Tasten, und was eine Belohnung bringt, machen sie öfter. So lernen sie alles selbst, ohne Vorwissen und ohne durch Wände zu schauen."
				: on ? "Im Hintergrund üben gerade 256 Bots gleichzeitig, jeder in seiner eigenen kleinen Übungswelt. Du kannst jederzeit zuschauen, das Training läuft weiter." : "Das Training ist pausiert. Alles Gelernte ist gespeichert.", 70, 60, 0.82F, 232, Look.GREY);
		d.fitted(on ? "Lernt gerade mit " + Math.round(Academy.speed() * 3 / 20) + "-facher Geschwindigkeit" : n == 0 ? "Drück auf Start, nach einer Minute kannst du schon laufende Bots sehen." : "Zusammen geübt: " + Look.span(Academy.played()) + " Spielzeit", 20, 93, 0.8F, 282, on ? Look.GREEN : Look.GREY);
		t.big("train", on ? "Training pausieren" : n == 0 ? "Training starten" : "Weiter trainieren", 20, 107, 186, 24, true, on ? Look.GOLD : Look.GREEN, RacePage::train, on ? "Speichert und hört auf." : "Läuft im Hintergrund, auch im Hauptmenü und während du spielst.", on ? "Es geht später genau hier weiter." : "Minecraft muss nur offen bleiben.");
		if (live) t.button("watch", "Zurück zum Bild", 212, 107, 88, 24, () -> t.minecraft().gui.setScreen(null), "Du schaust gerade zu: " + Live.title);
		else t.button("watch", "Zuschauen", 212, 107, 88, 24, () -> practice(t, null), "16 Übungswelten nebeneinander, in echten Blöcken.", "Dort siehst du, was sie gerade üben und wie gut es klappt.");

		t.board(314, 36, 158, 104);
		t.head("Testlauf in einer echten Welt", 322, 42);
		d.wrapped("Vier Bots starten ohne alles in einer normalen Minecraft-Welt. Sie bekommen nur gesagt, was sie holen sollen, nicht wie.", 322, 54, 0.8F, 142, Look.GREY);
		t.button("old", "So war Generation " + early(), 322, 98, 142, 16, n > 0, () -> trial(t, early()), "Zum Vergleich: So haben sie am Anfang gespielt.");
		t.big("trial", "Testlauf starten", 322, 117, 142, 17, true, Look.GREEN, () -> trial(t, -1), "Mit dem, was sie jetzt können.");

		t.board(10, 144, 462, 58);
		t.head("Ganze Läufe im Training, angefangen ohne alles: So viele schaffen jeden Schritt", 18, 150);
		float step = 446F / Task.RUN.length;
		for (int i = 0; i < Task.RUN.length; i++) {
			Task s = Task.RUN[i];
			float v = r.lately[i], x = 18 + i * step, w = step - 3, o = t.spot("st" + s, x, 161, w, 36, b -> {
				Sound.click();
				practice(t, r.open(s) ? s : null);
			}, s.title, r.passed[i] == 0 ? "Hat noch keiner geschafft" : "Insgesamt " + r.passed[i] + "× geschafft, am schnellsten nach " + Follow.time(r.fastest[i]), r.open(s) ? "Klick: zeigt, wie sie das üben" : "Kommt dran, sobald „" + s.after().title + "“ halbwegs klappt");
			d.round(x, 161, w, 36, 2, Look.mix(Look.HOLE, Look.HOVER, o));
			if (v > 0.005F) d.round(x, 197 - 36 * v, w, 36 * v, 2, Look.mix(0xFF17402A, 0xFF1F7A40, v));
			d.item(s.icon, x + w / 2, 172, 15);
			if (r.passed[i] == 0) d.round(x, 161, w, 36, 2, 0x900B141B);
			d.fittedCentered(r.passed[i] == 0 ? "–" : v < 0.01F ? "selten" : Math.round(v * 100) + " %", x + w / 2, 185, 0.8F, w - 4, r.passed[i] == 0 ? Look.GREY : Look.TEXT);
		}

		t.board(10, 206, 300, 79);
		curve(t, null, 18, 211, 286, 72);
		t.board(314, 206, 158, 79);
		t.head("Was sie sonst noch lernen", 322, 211);
		float y = 222;
		for (Task s : ALONE) {
			d.item(s.icon, 328, y + 5, 10);
			d.fitted(s.title, 336, y + 1, 0.75F, 52, Look.TEXT);
			d.round(390, y + 2, 42, 5, 1, Look.HOLE);
			float v = t.glide("alone" + s, skill(s));
			if (v > 0.02F) d.round(390, y + 2, 42 * v, 5, 1, color(v));
			d.right(r.open(s) ? Math.round(100 * skill(s)) + " %" : "später", 465, y + 1, 0.72F, r.open(s) ? color(v) : Look.GREY);
			t.spot("row" + s, 320, y - 1, 146, 12, b -> {
				Sound.click();
				practice(t, r.open(s) ? s : null);
			}, s.title + ": " + word(s), "Klick: zeigt, wie sie das üben");
			y += 12;
		}
	}

	/** The first one that is worth comparing with. */
	private static int early() {
		return 0;
	}

	static float skill(Task s) {
		School.Report r = Academy.report();
		return Academy.skill(r.level[s.ordinal()], r.rate[s.ordinal()]);
	}

	static int color(float v) {
		return v < 0.25F ? Look.RED : v < 0.55F ? Look.GOLD : v < 0.85F ? 0xFF6FC3FF : Look.GREEN;
	}

	static String word(Task s) {
		if (!Academy.report().open(s)) return "noch nicht dran";
		float v = skill(s);
		return v < 0.05F ? "probiert noch herum" : v < 0.25F ? "erste Erfolge" : v < 0.55F ? "klappt schon oft" : v < 0.85F ? "kann er gut" : "beherrscht er";
	}

	/** How much they can do, over all generations.
	 * @param of one task, or null for everything together */
	static void curve(LabScreen t, Task of, float x, float y, float w, float h) {
		List<Academy.Gen> all = Academy.history();
		t.head(of == null ? "So viel können sie schon von allem" : of.title + ": so viel können sie davon", x, y);
		if (all.size() < 2) {
			t.d.fittedCentered("Hier siehst du, wie sie mit jeder Generation besser werden.", x + w / 2, y + h / 2, 0.85F, w - 10, Look.GREY);
			return;
		}
		int step = Math.max(1, all.size() / 240), n = (all.size() - 1) / step + 1;
		float[] xs = new float[n], ys = new float[n];
		for (int i = 0; i < n; i++) {
			Academy.Gen g = all.get(Math.min(all.size() - 1, all.size() - 1 - (n - 1 - i) * step));
			xs[i] = g.number();
			ys[i] = 100 * (of == null ? g.skill() : Academy.skill(g.level()[of.ordinal()], g.rate()[of.ordinal()]));
		}
		Chart.draw(t, List.of(new Chart.Line("Können", Look.GREEN, xs, ys)), x - 2, y + 10, w, h - 12, 0, 100, v -> Math.round(v) + " %", v -> "Generation " + Math.round(v));
	}

	// ------------------------------------------------------------------ what they can do by now

	void learned(LabScreen t) {
		Pen d = t.d;
		School.Report r = Academy.report();
		t.board(10, 36, 462, 249);
		d.fitted("Das können sie bis jetzt", 18, 43, 1.2F, 200, Look.TEXT);
		d.wrapped("Jede Übung wird von selbst schwerer, sobald sie klappt. 100 % heißt: Auch die schwerste Form klappt.", 18, 57, 0.75F, 446, Look.GREY);
		t.scroll("known", 18, 70, 450, 211, top -> {
			float y = top;
			for (Task s : Task.ALL) {
				if (t.visible(y, 24)) {
					int i = s.ordinal();
					boolean open = r.open(s);
					float v = skill(s);
					d.round(18, y, 444, 22, 2, Look.HOLE);
					d.item(s.icon, 30, y + 11, 15);
					d.fitted(s.title, 42, y + 3.5F, 0.9F, 92, open ? Look.TEXT : Look.GREY);
					d.fitted(s.words, 42, y + 13, 0.7F, 92, Look.GREY);
					d.round(138, y + 8.5F, 120, 5, 1, 0xFF22323D);
					float g = t.glide("know" + s, open ? v : 0);
					if (g > 0.01F) d.round(138, y + 8.5F, 120 * g, 5, 1, color(v));
					d.right(open ? Math.round(100 * v) + " %" : "–", 284, y + 7.5F, 0.85F, open ? color(v) : Look.GREY);
					d.fitted(open ? word(s) : "Erst muss „" + s.after().title + "“ klappen", 292, y + 3.5F, 0.8F, 108, open ? Look.TEXT : Look.GREY);
					d.fitted(open ? Look.number(r.tries[i]) + " Versuche" : "", 292, y + 13, 0.7F, 108, Look.GREY);
					t.button("see" + s, "Ansehen", 406, y + 4, 50, 14, open, () -> practice(t, s), "Neun Bots üben nur das, und du schaust zu.");
					t.spot("tip" + s, 18, y, 384, 22, b -> {
					}, s.title, "Von den Übungen auf dieser Stufe klappen gerade " + Math.round(100 * r.rate[i]) + " %", s.led() ? "Die Richtung zum Ziel kennen sie, den Weg nicht." : "Niemand zeigt ihnen, wo oder wie.");
				}
				y += 24;
			}
			return y - top;
		});
	}

	// ------------------------------------------------------------------ all generations

	void classes(LabScreen t) {
		Pen d = t.d;
		t.board(10, 36, 462, 249);
		d.fitted("Früher und heute", 18, 43, 1.2F, 200, Look.TEXT);
		d.wrapped("Von diesen Generationen ist das Gehirn gespeichert. Schau sie dir an und vergleiche, wie sie sich entwickelt haben.", 18, 57, 0.75F, 446, Look.GREY);
		if (t.age - looked > 2 || t.age < looked) {
			looked = t.age;
			kept = new ArrayList<>(Academy.kept());
			int now = Academy.generation();
			if (!kept.contains(now)) kept.add(now);
			kept.sort(null);
		}
		List<Academy.Gen> all = Academy.history();
		t.scroll("kept", 18, 70, 450, 211, top -> {
			for (int i = 0; i < kept.size(); i++) {
				int n = kept.get(kept.size() - 1 - i);
				float y = top + i * 24;
				if (!t.visible(y, 24)) continue;
				Academy.Gen g = null;
				for (Academy.Gen o : all) if (g == null || Math.abs(o.number() - n) < Math.abs(g.number() - n)) g = o;
				if (n == 0) g = null;
				d.round(18, y, 444, 22, 2, Look.HOLE);
				d.fitted("Generation " + n, 26, y + 3.5F, 0.95F, 86, n == Academy.generation() ? Look.GOLD : Look.TEXT);
				d.fitted(g == null ? "Kann gar nichts" : "nach " + Look.span(g.seconds()) + " Training", 26, y + 13.5F, 0.7F, 86, Look.GREY);
				for (int k = 0; k < Task.RUN.length; k++) {
					float v = g == null ? 0 : g.lately()[k], x = 118 + k * 15;
					d.round(x, y + 4, 13, 14, 1, 0xFF22323D);
					if (v > 0.01F) d.round(x, y + 4, 13, 14, 1, Look.mix(0xFF17402A, Look.GREEN, v));
					d.item(Task.RUN[k].icon, x + 6.5F, y + 11, 9);
					if (v <= 0.01F) d.round(x, y + 4, 13, 14, 1, 0x900B141B);
				}
				d.right(g == null ? "0 %" : Math.round(100 * g.skill()) + " %", 300, y + 7.5F, 0.9F, g == null ? Look.GREY : color(g.skill()));
				t.button("arena" + n, "Übungen", 310, y + 4, 70, 14, () -> watch(t, new Watching.Plan(false, 16, null, false, n)), "16 Übungswelten mit dieser Generation");
				t.button("trial" + n, "Testlauf", 386, y + 4, 70, 14, () -> trial(t, n), "Vier Bots dieser Generation in einer echten Welt");
			}
			return kept.size() * 24F;
		});
	}

	private List<Integer> kept = List.of();
	private float looked = -9;

	// ------------------------------------------------------------------ looking at them

	private static final int[] MANY = {1, 4, 9, 16, 36, 64, 100}, FEW = {1, 2, 4, 8, 16};
	private int many = 3, few = 2, what, place;

	void free(LabScreen t) {
		Watching on = Order.host() ? Live.watching() : null;
		if (on != null) {
			running(t, on);
			return;
		}
		Pen d = t.d;
		t.board(10, 36, 462, 249);
		d.fitted("Zuschauen", 18, 44, 1.35F, 440, Look.TEXT);
		d.fitted("Das Training läuft dabei im Hintergrund weiter, und die Bots im Bild werden mit jeder Generation besser.", 18, 60, 0.85F, 446, Look.GREY);
		t.head("Wo?", 18, 78);
		t.chips("place", new String[]{"Übungswelten nebeneinander", "Testlauf in einer echten Welt"}, 18, 88, 446, place, i -> place = i);
		boolean wild = place == 1;
		t.head("Wie viele Bots?", 18, 110);
		if (wild) t.chips("few", names(FEW), 18, 120, 446, few, i -> few = i);
		else t.chips("many", names(MANY), 18, 120, 446, many, i -> many = i);
		d.fitted(wild ? "Alle starten in derselben Gegend, ohne alles." : MANY[many] >= 64 ? "Jeder hat seine eigene Insel. So viele zu bauen dauert ein paar Sekunden." : "Jeder hat seine eigene Insel.", 18, 138, 0.8F, 446, Look.GREY);
		if (!wild) {
			t.head("Was sollen sie machen?", 18, 156);
			List<Task> open = new ArrayList<>();
			for (Task s : Task.ALL) if (Academy.report().open(s)) open.add(s);
			String[] names = new String[2 + open.size()];
			names[0] = "Alles gemischt";
			names[1] = "Ganze Läufe";
			for (int i = 0; i < open.size(); i++) names[i + 2] = open.get(i).title;
			what = Math.min(what, names.length - 1);
			int row = Math.min(6, names.length);
			for (int i = 0; i < names.length; i++) {
				int k = i;
				float x = 18 + i % 6 * 74.7F, y = 166 + i / 6 * 17, o = t.spot("what" + i, x, y, 72, 15, b -> {
					Sound.click();
					what = k;
				});
				d.round(x, y, 72, 15, 2, what == i ? Look.CHOSEN : Look.mix(Look.HOLE, Look.HOVER, o));
				d.fittedCentered(names[i], x + 36, y + 4.5F, 0.8F, 68, what == i ? 0xFFFFFFFF : Look.GREY);
			}
			Task chosen = what < 2 ? null : open.get(what - 2);
			t.big("go", "Zuschauen", 18, 240, 446, 28, true, Look.GREEN, () -> watch(t, new Watching.Plan(false, MANY[many], chosen, what == 1, -1)), "Öffnet die Welt des Labors");
		} else {
			d.wrapped("Das ist die ehrliche Prüfung: eine ganz normale Minecraft-Welt, die sie noch nie gesehen haben, mit echten Monstern und Truhen. Nachts wird es gefährlich.", 18, 160, 0.9F, 446, Look.TEXT);
			t.big("go", "Testlauf starten", 18, 240, 446, 28, true, Look.GREEN, () -> watch(t, new Watching.Plan(true, FEW[few], null, true, -1)), "Öffnet die Welt des Labors, immer an einer neuen Stelle");
		}
	}

	private static String[] names(int[] v) {
		String[] s = new String[v.length];
		for (int i = 0; i < v.length; i++) s[i] = Integer.toString(v[i]);
		return s;
	}

	private void running(LabScreen t, Watching on) {
		Pen d = t.d;
		List<Session.View> order = Live.ranking(Live.views);
		t.board(10, 36, 462, 249);
		d.fitted(on.title(), 18, 44, 1.35F, 270, Look.TEXT);
		d.fitted(Academy.running() ? "Im Hintergrund wird weiter trainiert." : "Das Training ist pausiert.", 18, 59, 0.85F, 270, Academy.running() ? Look.GREEN : Look.GREY);
		t.toggle("mark", "Bots markieren", 300, 43, 90, Live.highlight, v -> Live.highlight = v, "Leuchten, auch durch Wände");
		t.button("end", "Beenden", 392, 42, 72, 16, () -> LabWorld.leave(t.minecraft()), "Zurück ins Hauptmenü. Das Training läuft weiter.");
		t.scroll("bots", 18, 72, 446, 138, top -> {
			for (int i = 0; i < order.size(); i++) {
				Session.View v = order.get(i);
				if (v.bot() >= on.pupils.size()) break;
				float y = top + i * 26;
				if (!t.visible(y, 26)) continue;
				Watching.Pupil p = on.pupils.get(v.bot());
				float o = t.spot("bot" + v.bot(), 18, y, 440, 24, b -> {
					Follow.wanted = false;
					Follow.director = false;
					Follow.start(v.bot());
					Deck.show();
				}, "Klicken, um zuzuschauen");
				d.round(18, y, 440, 24, 2, Follow.bot() == v.bot() ? Look.CHOSEN : Look.mix(Look.HOLE, Look.HOVER, o));
				d.fitted(i + 1 + ". " + v.name(), 24, y + 3.5F, 0.9F, 104, Look.TEXT);
				d.fitted(v.doing(), 24, y + 14, 0.72F, 150, v.dead() ? Look.GOLD : Look.GREEN);
				if (p.lesson.run) for (int k = 0; k < Task.RUN.length; k++) {
					boolean done = p.lesson.when[k] > 0;
					float x = 180 + k * 21;
					d.round(x, y + 3, 19, 18, 2, done ? 0xFF1F6A3A : Look.ROW);
					d.item(Task.RUN[k].icon, x + 9.5F, y + 12, 12);
					if (!done) d.round(x, y + 3, 19, 18, 2, 0x900B141B);
				}
				else {
					d.item(p.lesson.task.icon, 190, y + 12, 13);
					d.round(204, y + 9.5F, 150, 5, 1, 0xFF22323D);
					if (v.progress() > 0.01F) d.round(204, y + 9.5F, 150 * v.progress(), 5, 1, Look.GREEN);
				}
				d.right(p.lesson.run ? p.tries + ". Versuch".replace("0.", "1.") : p.wins + " von " + p.tries + " geschafft", 452, y + 8.5F, 0.75F, Look.GREY);
			}
			return order.size() * 26F;
		});
		t.chips("fast", SPEEDS, 18, 216, 446, chip(), RacePage::pace);
		t.big("follow", "Weiter zuschauen", 18, 240, 170, 24, true, Look.GREEN, () -> {
			t.minecraft().gui.setScreen(null);
			if (Follow.bot() < 0) Follow.wanted = true;
			else Deck.show();
		});
		t.button("else", "Etwas anderes ansehen", 196, 242, 126, 20, () -> Order.here(p -> {
			Follow.wanted = Follow.deck = false;
			Live.stop();
		}), "Andere Übung, andere Anzahl oder ein Testlauf");
		t.button("fly", "Selbst herumfliegen", 330, 242, 134, 20, () -> {
			Follow.wanted = false;
			Follow.deck = false;
			t.minecraft().gui.setScreen(null);
			Follow.stop();
		}, "Als Zuschauer durch die Welt fliegen. " + Follow.WATCH.getTranslatedKeyMessage().getString() + " bringt dich zurück zum Bot.");
	}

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

	// ------------------------------------------------------------------ settings

	void rules(LabScreen t) {
		Pen d = t.d;
		int most = Runtime.getRuntime().availableProcessors();
		t.board(10, 36, 262, 249);
		t.head("Wie viel Rechenleistung bekommt das Training?", 18, 42);
		t.slider("cores", "Prozessor-Threads", Academy.cores() + " von " + most, 18, 54, 246, Academy.cores() - 1, most, i -> Academy.cores(i + 1));
		d.wrapped("Mehr Threads lernen schneller. Wenn das Spiel beim Zuschauen ruckelt, nimm weniger.", 18, 82, 0.78F, 246, Look.GREY);
		t.head("So lernen sie", 18, 108);
		float y = 119;
		for (String s : new String[]{
				"Ein Bot sieht nur, was vor ihm ist, spürt seinen Körper und weiß, was in seinen Taschen liegt. Durch Wände sieht er nicht.",
				"Er kann nur, was du auch kannst: laufen, springen, schauen, klicken, etwas in die Hand nehmen und Rezepte anklicken.",
				"Er bekommt ein Ziel, zum Beispiel „Hol 8 Stämme“. Wie das geht, sagt ihm niemand.",
				"Belohnung gibt es fürs Schaffen, fürs Näherkommen und für Neues. Sterben kostet.",
				"Alle teilen sich ein Gehirn. Was einer herausfindet, können danach alle."}) y += d.wrapped("• " + s, 18, y, 0.8F, 246, Look.TEXT) + 4;
		if (Wipe.draw(t, 276, 36, 196, 249)) return;
		t.board(276, 36, 196, 249);
		t.head("Was realistisch ist", 284, 42);
		y = 53;
		for (String s : new String[]{
				"Laufen, Holz und die erste Spitzhacke lernen sie in wenigen Minuten, Stein und Kämpfen kurz danach.",
				"Eisen und Diamanten muss man erst finden. Im Test schaffte das nach 20 Minuten nur ein Teil der Übungsläufe. In echten Welten ist es noch schwerer, weil die viel größer sind.",
				"Nether und Enderdrache sind noch nicht dabei. Das von null zu lernen schafft ein normaler PC nicht in vernünftiger Zeit, und schummeln sollen sie nicht."}) y += d.wrapped("• " + s, 284, y, 0.8F, 180, Look.TEXT) + 4;
		d.wrapped("Geübt wird in kleinen nachgebauten Welten mit denselben Regeln wie in Minecraft. Nur so geht es so viel schneller als im echten Spiel.", 284, y + 4, 0.78F, 180, Look.GREY);
		Wipe.button(t, 284, 262, 180);
	}
}
