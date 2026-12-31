package dev.kilabor.client;

import dev.kilabor.lab.Config;
import dev.kilabor.lab.Drill;
import dev.kilabor.lab.Group;
import dev.kilabor.lab.Mode;
import dev.kilabor.mc.Live;
import dev.kilabor.sim.Kit;

/** What a group trains, how fast and how many take part. */
final class TrainingPage {
	private static final int[] BOTS = {1, 2, 5, 10, 15, 20, 30, 40, 50, 60, 80, 100, 150, 200, 250, 300}, WORLDS = {1, 2, 3, 4, 6, 8, 12, 16}, SPEED = {1, 2, 5, 10, 20, 50, 100, 200, 500, 0},
			RATE = {0, 5, 10, 20, 30, 50, 100}, CURIOUS = {0, 2, 4, 8, 15, 30}, LENGTH = {50, 100, 200, 400, 800, 1600}, IDEAS = {0, 3, 5, 8, 12, 20, 30};
	private static final float[] PACE = {0.5F, 0.75F, 1, 1.25F, 1.5F, 2, 3};
	private static final String[] SHARE = {"aus", "wenig", "mehr", "viel"};
	private static int tab;
	private String removing = "";
	private float removingAt;

	static int at(int[] of, int v) {
		int best = 0;
		for (int i = 0; i < of.length; i++) if (Math.abs(of[i] - v) < Math.abs(of[best] - v)) best = i;
		return best;
	}

	private static void changed(Group g) {
		LabScreen.lab().save(g);
	}

	void draw(LabScreen t) {
		Pen d = t.d;
		Group g = LabScreen.group();
		Config c = g.config;
		t.groups(34);
		t.board(10, 54, 118, 231);
		t.head("Name · Ziel " + LabScreen.brief(c.quest), 18, 60);
		t.field("name", c.name, 18, 70, 102, 16, s -> {
			c.name = s;
			changed(g);
		});
		t.head("Farbe", 18, 91);
		for (int i = 0; i < Live.COLORS.length; i++) {
			int color = Live.COLORS[i];
			float cx = 24 + i * 12.6F, o = t.spot("color" + i, cx - 6, 101, 12, 12, b -> {
				Sound.click();
				c.color = color;
				changed(g);
			});
			d.dot(cx, 107, 3.6F + o + (c.color == color ? 1 : 0), color);
			if (c.color == color) d.rect(cx - 4, 114, 8, 1, Look.TEXT);
		}
		t.big("run", g.running ? "Pause" : "Trainieren", 18, 124, 102, 22, true, g.running ? Look.GOLD : Look.GREEN, () -> {
			if (g.running) LabScreen.lab().stop(g);
			else LabScreen.lab().start(g);
		});
		d.fitted(!g.running ? "Stand gespeichert" : LabScreen.all() ? Look.number(g.throughput) + " Entscheidungen/s" : "Trainiert gerade", 18, 151, 0.8F, 102, g.running ? Look.GREEN : Look.GREY);
		boolean any = LabScreen.lab().any(), all = LabScreen.all();
		if (LabScreen.fighters().size() > 1) t.button("all", any ? "Alle pausieren" : "Alle trainieren", 18, 165, 102, 15, () -> {
			for (Group o : LabScreen.fighters()) if (any) LabScreen.lab().stop(o);
			else LabScreen.lab().start(o);
		}, "Mehrere Gruppen trainieren unabhängig voneinander", "und teilen sich die Rechenzeit");
		if (all) t.button("copy", "Mit Können kopieren", 18, 183, 102, 15, LabScreen.fighters().size() < 8, () -> {
			Group n = LabScreen.create(c.quest);
			n.config.name = (c.name.length() > 13 ? c.name.substring(0, 13) : c.name) + " 2";
			n.config.bots = c.bots;
			System.arraycopy(c.plan, 0, n.config.plan, 0, c.plan.length);
			n.resize();
			n.inherit(g);
			changed(n);
			t.say("Neue Gruppe mit dem Können von " + c.name, Look.GREEN);
		}, "Legt eine zweite Gruppe an, die alles schon kann.", "Damit lässt sich vergleichen, welches Training mehr bringt.");
		boolean sure = removing.equals(g.id) && t.age - removingAt < 3;
		t.button("remove", sure ? "Wirklich entfernen?" : "Gruppe entfernen", 18, 201, 102, 15, () -> {
			if (sure) {
				LabScreen.lab().remove(g);
				LabScreen.choose(null);
			} else {
				removing = g.id;
				removingAt = t.age;
			}
		}, "Die Dateien wandern in den Ordner „papierkorb“ und gehen nicht verloren");
		if (!all) t.button("usual", "Empfohlen einstellen", 18, 183, 102, 15, () -> {
			usual(c);
			changed(g);
			t.say("Alles steht wieder auf den empfohlenen Werten", Look.GREEN);
		}, "Name, Farbe und Zahl der Bots bleiben,", "was sie gelernt haben auch");
		d.wrapped("Alle Bots einer Gruppe teilen sich ihr Wissen. Was einer herausfindet, lernen alle.", 18, 224, 0.75F, 102, Look.GREY);

		t.board(132, 54, 340, 231);
		if (!all) {
			t.head("Was sollen sie üben? Klick für mehr, Rechtsklick für weniger", 140, 60);
			modes(t, g, c, 71);
			bots(t, g, c, 142, 254, 150);
			d.wrapped("Alles andere regelt das KI-Labor selbst, auch wer von wem lernt.", 306, 256, 0.8F, 158, Look.GREY);
			return;
		}
		t.chips("tab", new String[]{"Was sie üben", "Kampftraining", "Größe und Tempo", "Wie sie lernen"}, 140, 60, 324, tab, k -> tab = k);
		if (tab == 0) modes(t, g, c, 80);
		else if (tab == 1) drills(t, g, c);
		else if (tab == 2) pace(t, g, c);
		else learning(t, g, c);
	}

	/** Back to what works best for this goal. */
	private static void usual(Config c) {
		Config n = new Config(c.quest);
		System.arraycopy(n.plan, 0, c.plan, 0, n.plan.length);
		System.arraycopy(n.drill, 0, c.drill, 0, n.drill.length);
		c.kit = n.kit;
		c.worlds = n.worlds;
		c.speed = n.speed;
		c.effort = n.effort;
		c.pace = n.pace;
		c.rate = n.rate;
		c.curiosity = n.curiosity;
		c.evolve = n.evolve;
		c.coach = n.coach;
		c.league = n.league;
		c.learnLive = n.learnLive;
		c.copyBest = n.copyBest;
		c.ideas = n.ideas;
		c.generation = n.generation;
	}

	private void bots(LabScreen t, Group g, Config c, float x, float y, float w) {
		t.slider("bots", "Bots", Integer.toString(c.bots), x, y, w, at(BOTS, c.bots), BOTS.length, k -> {
			c.bots = BOTS[k];
			changed(g);
		}, "So viele verschiedene Bots hat die Gruppe.", "Alle spielen gleichzeitig.");
	}

	private void modes(LabScreen t, Group g, Config c, float top) {
		Pen d = t.d;
		int place = 0;
		for (Mode m : Mode.values()) {
			int i = m.ordinal(), on = c.plan[i];
			// The way to the dragon is trained elsewhere.
			if (on == 0 && !LabScreen.all() && (m == Mode.SURVIVAL || m == Mode.RESOURCE || m == Mode.SPEEDRUN || m == Mode.BOSS)) continue;
			if (m == Mode.FREE && on == 0 && !LabScreen.all() && LabScreen.lab().templates.isEmpty()) continue;
			int at = LabScreen.all() ? i : place++;
			float x = 140 + at % 2 * 164, y = top + at / 2 * 44, w = 160, h = 40;
			float o = t.spot("mode" + m, x, y, w, h, b -> {
				Sound.click();
				c.plan[i] = Math.floorMod(on + b, 4);
				changed(g);
			}, "Linksklick mehr, Rechtsklick weniger", "Gerade: " + SHARE[on]), lit = t.glide("mode" + m, on > 0 ? 1 : 0);
			d.round(x, y, w, h, 3, Look.mix(Look.mix(Look.HOLE, 0xFF173A2A, lit), Look.HOVER, o * 0.5F));
			d.item(m.icon(c.quest), x + 15, y + 17, 18);
			d.fitted(m.title(c.quest), x + 30, y + 6, 0.9F, w - 36, on > 0 ? 0xFFFFFFFF : Look.GREY);
			d.wrapped(m.desc(c.quest), x + 30, y + 16, 0.7F, w - 36, Look.GREY);
			for (int k = 0; k < 3; k++) d.rect(x + 7 + k * 6, y + 32, 5, 2.5F, k < on ? Look.GREEN : 0xFF2A3F4E);
			d.text(SHARE[on], x + 30, y + 31, 0.7F, on > 0 ? Look.GREEN : Look.GREY);
			float sum = 0;
			int n = 0;
			for (var s : m.skills) if (g.score[s.ordinal()] >= 0) {
				sum += g.score[s.ordinal()];
				n++;
			}
			if (n > 0) t.d.right("schaffen " + Look.percent(sum / n), x + w - 5, y + 31, 0.7F, Look.TEXT);
		}
		if (!LabScreen.all()) return;
		d.fitted("Alles ist kombinierbar. Die Prozente sind das letzte Prüfungsergebnis.", 140, 260, 0.75F, 324, Look.GREY);
		if (c.plan[Mode.FREE.ordinal()] > 0 && LabScreen.lab().templates.isEmpty()) d.fitted("„Eigene Arenen“ braucht eine Arena von dir. Speichere eine unter „Zuschauen“, bis dahin wird normal gekämpft.", 140, 271, 0.75F, 324, Look.GOLD);
	}

	/** The ways to practise fighting, and with what. */
	private void drills(LabScreen t, Group g, Config c) {
		Pen d = t.d;
		boolean fights = c.plan[Mode.PVP.ordinal()] + c.plan[Mode.FREE.ordinal()] + c.plan[Mode.TEAM.ordinal()] > 0;
		for (Drill m : Drill.values()) {
			int i = m.ordinal(), on = c.drill[i];
			float x = 140 + i % 2 * 164, y = 78 + i / 2 * 37, w = 160, h = 34;
			float o = t.spot("drill" + m, x, y, w, h, b -> {
				Sound.click();
				c.drill[i] = Math.floorMod(on + b, 4);
				c.league = c.drill[Drill.LEAGUE.ordinal()] > 0;
				changed(g);
			}, "Linksklick mehr, Rechtsklick weniger", "Gerade: " + SHARE[on]), lit = t.glide("drill" + m, on > 0 ? 1 : 0);
			d.round(x, y, w, h, 3, Look.mix(Look.mix(Look.HOLE, 0xFF173A2A, lit), Look.HOVER, o * 0.5F));
			d.item(m.icon, x + 15, y + 14, 16);
			d.fitted(m.title, x + 30, y + 5, 0.9F, 60, on > 0 ? 0xFFFFFFFF : Look.GREY);
			d.wrapped(m.desc, x + 30, y + 14.5F, 0.68F, w - 35, Look.GREY);
			for (int k = 0; k < 3; k++) d.rect(x + 7 + k * 6, y + 27, 5, 2.5F, k < on ? Look.GREEN : 0xFF2A3F4E);
			String now = switch (m) {
				case HUNT -> g.hunters.league.isEmpty() ? "" : g.hunters.league.size() + " in der Liga";
				case TUTOR -> tutor(g);
				case RULES -> g.config.quest == dev.kilabor.macro.Quest.PVP ? Look.percent(g.arts()) + " Siege" : "";
				default -> "";
			};
			d.right(now, x + w - 5, y + 5.5F, 0.7F, Look.GREEN);
		}
		t.head("Kit", 140, 230);
		kits(t, g, c, 140, 239);
		if (!fights) d.fitted("Wirkt, sobald unter „Was sie üben“ ein Kampfmodus an ist.", 164, 230, 0.75F, 300, Look.GOLD);
		else if (!c.league) d.fitted("Ohne Liga gibt es auch keine Jäger.", 164, 230, 0.75F, 300, Look.GOLD);
	}

	/** How often they beat somebody who knows all the tricks. */
	private static String tutor(Group g) {
		float sum = 0;
		int n = 0;
		for (float v : g.master) if (v >= 0) {
			sum += v;
			n++;
		}
		return n == 0 ? "" : Look.percent(sum / n) + " Siege";
	}

	private void kits(LabScreen t, Group g, Config c, float a, float top) {
		for (Kit.Preset k : Kit.Preset.values()) {
			int i = k.ordinal();
			float x = a + i % 7 * 46.4F, y = top + i / 7 * 21, o = t.spot("kit" + k, x, y, 44.6F, 19, e -> {
				Sound.click();
				c.kit = i;
				changed(g);
			}, k.title);
			t.d.round(x, y, 44.6F, 19, 2, c.kit == i ? Look.CHOSEN : Look.mix(Look.HOLE, Look.HOVER, o));
			t.d.item(k.icon, x + 22.3F, y + 7, 11);
			t.d.fittedCentered(k.title, x + 22.3F, y + 13, 0.55F, 42, c.kit == i ? 0xFFFFFFFF : Look.GREY);
		}
	}

	private void pace(LabScreen t, Group g, Config c) {
		float a = 142, b = 308, w = 150;
		bots(t, g, c, a, 84, w);
		t.slider("worlds", "Parallele Welten", Integer.toString(c.worlds), b, 84, w, at(WORLDS, c.worlds), WORLDS.length, k -> {
			c.worlds = WORLDS[k];
			changed(g);
		}, "Jede Simulation läuft so oft nebeneinander.", "Mehr Welten geben ruhigeres, breiteres Lernen.");
		t.slider("speed", "Tempo der Simulation", c.speed == 0 ? "unbegrenzt" : c.speed + "× Echtzeit", a, 114, w, at0(c.speed), SPEED.length, k -> {
			c.speed = SPEED[k];
			changed(g);
		}, "Wie schnell die Zeit in der Simulation vergeht.", "Unbegrenzt ist so schnell, wie der Prozessor kann.");
		t.slider("effort", "Lerntempo", c.effort + "× pro Erfahrung", b, 114, w, c.effort - 1, 6, k -> {
			c.effort = k + 1;
			changed(g);
		}, "Wie oft aus derselben Erfahrung gelernt wird.", "Unabhängig vom Tempo der Simulation. 2 ist ein guter Wert.");
		int pace = 0;
		for (int i = 0; i < PACE.length; i++) if (Math.abs(PACE[i] - c.pace) < 0.01F) pace = i;
		t.slider("pace", "Lauftempo der Bots", String.format(java.util.Locale.GERMAN, "%.0f %%", c.pace * 100), a, 144, w, pace, PACE.length, k -> {
			c.pace = PACE[k];
			changed(g);
		}, "Gilt nur für diese Gruppe. 100 % ist wie ein Spieler.");
		t.slider("length", "Länge einer Generation", Look.number(c.generation * 1000L), b, 144, w, at(LENGTH, c.generation), LENGTH.length, k -> {
			c.generation = LENGTH[k];
			changed(g);
		}, "Nach so vielen Entscheidungen folgt eine Prüfung", "und das Können wird als Generation gespeichert.");
		int cores = LabScreen.lab().cores();
		t.d.wrapped(c.bots * c.worlds + " Plätze gleichzeitig. Das Training rechnet außerhalb der Echtzeit auf " + cores + (cores == 1 ? " Prozessorkern" : " Prozessorkernen") + ", auch auf dem Titelbildschirm. Das Ticktempo der sichtbaren Welt stellst du unter „Zuschauen“ ein.", a, 238, 0.8F, 316, Look.GREY);
	}

	private static int at0(int speed) {
		for (int i = 0; i < SPEED.length; i++) if (SPEED[i] == speed) return i;
		return SPEED.length - 1;
	}

	private void learning(LabScreen t, Group g, Config c) {
		float a = 142, b = 308, w = 150;
		t.slider("rate", "Lernrate", c.rate == 0 ? "automatisch" : String.format(java.util.Locale.GERMAN, "%.5f", c.rate / 100000F), a, 84, w, at(RATE, c.rate), RATE.length, k -> {
			c.rate = RATE[k];
			changed(g);
		}, "Wie stark jede Erfahrung das Verhalten ändert.", "Automatisch passt sie sich selbst an.");
		t.slider("curious", "Neugier", Integer.toString(c.curiosity), b, 84, w, at(CURIOUS, c.curiosity), CURIOUS.length, k -> {
			c.curiosity = CURIOUS[k];
			changed(g);
		}, "Wie gern sie etwas anderes ausprobieren.", "Zu wenig bleibt stecken, zu viel bleibt zufällig.");
		t.toggle("coach", "Trainer: Schwächen erkennen und gezielt üben", a, 116, 316, c.coach, v -> {
			c.coach = v;
			changed(g);
		});
		t.toggle("evolve", "Evolution: die besten Bots vererben ihren Charakter", a, 134, 316, c.evolve, v -> {
			c.evolve = v;
			changed(g);
		}, "Nach jeder Generation ersetzen Nachkommen der besten", "Bots die schwächsten, mit kleinen Zufallsänderungen");
		t.toggle("learnlive", "Auch aus echten Welten, Arenen und Duellen lernen", a, 152, 316, c.learnLive, v -> {
			c.learnLive = v;
			changed(g);
		});
		t.toggle("copybest", "Vom Ersten lernen", a, 176, 144, c.copyBest, v -> {
			c.copyBest = v;
			changed(g);
		}, "Die besten Versuche werden Schritt für Schritt gespeichert,", "und alle anderen lernen daraus. Siehe Statistiken, Meister.");
		t.slider("ideas", "Neues ausprobieren", c.ideas == 0 ? "aus" : c.ideas + " % der Versuche", b, 173, w, at(IDEAS, c.ideas), IDEAS.length, k -> {
			c.ideas = IDEAS[k];
			changed(g);
		}, "So oft folgt ein Bot einem ungewöhnlichen Einfall.", "Klappt es besser als bisher, übernehmen es die anderen.");
		t.d.rect(a, 213, 316, 0.5F, Look.EDGE);
		t.head("Was gerade im Netz passiert", a, 218);
		var r = g.report;
		String[][] rows = {{"Erfahrungen insgesamt", Look.number(g.samples)}, {"Durchsatz", Look.number(g.throughput) + "/s"}, {"Zufall in den Entscheidungen", String.format(java.util.Locale.GERMAN, "%.2f", r.entropy())}, {"Änderung pro Runde", String.format(java.util.Locale.GERMAN, "%.4f", r.kl())}};
		for (int i = 0; i < rows.length; i++) {
			float x = i % 2 == 0 ? a : b, y = 229 + i / 2 * 11;
			t.d.text(rows[i][0], x, y, 0.8F, Look.GREY);
			t.d.right(rows[i][1], x + w, y, 0.8F, Look.TEXT);
		}
		t.d.wrapped("Drei neuronale Netze: eins kämpft, eins bewegt sich, eins plant. Belohnt wird nur das Ergebnis, zum Beispiel Schaden, Fortschritt oder Überleben. Kein Ablauf ist vorgegeben.", a, 254, 0.75F, 316, Look.GREY);
	}
}
