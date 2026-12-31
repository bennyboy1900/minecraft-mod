package dev.kilabor.client;

import dev.kilabor.lab.Group;
import dev.kilabor.lab.Mode;
import dev.kilabor.lab.Skill;
import dev.kilabor.lab.Snapshot;
import dev.kilabor.lab.Template;
import dev.kilabor.macro.Quest;
import dev.kilabor.mc.ArenaSession;
import dev.kilabor.mc.Live;
import dev.kilabor.mc.Session;
import dev.kilabor.mc.WildSession;
import dev.kilabor.sim.Kit;
import net.minecraft.world.entity.EntityTypes;

import java.util.List;

/** Real Minecraft worlds with bots in them: start one, watch, step in. */
final class WorldsPage {
	private static final int[] BOTS = {1, 2, 5, 10, 20, 30, 40, 50, 75, 100, 150, 200, 250, 300}, TICKS = {5, 10, 20, 40, 60, 100, 200, 500}, LAPSE = {1, 2, 4, 8, 16, 32};
	/** Null is the training camp with a bit of everything. */
	private static Mode mode;
	private static Skill skill;
	private static int bots = 20, pace = 1, level = -1, own = -1, rival = -1;
	private static Kit.Preset kit = Kit.Preset.ALL;
	private static boolean everybody;
	private static String arena = "Meine Arena";
	private static int size = 26;

	static boolean wild(Mode m) {
		return m == Mode.SURVIVAL || m == Mode.RESOURCE || m == Mode.SPEEDRUN || m == Mode.TEAM && skill != Skill.TEAM;
	}

	void draw(LabScreen t) {
		t.groups(34);
		if (!LabScreen.all()) {
			if (Live.busy() && Order.host() && !Live.duel) now(t);
			else simple(t);
			return;
		}
		if (Live.busy() && Order.host() && !Live.duel) running(t);
		else choose(t);
		arenas(t);
	}

	private static final Skill[] SHOWN = {Skill.JUMP, Skill.BRIDGE, Skill.MLG, Skill.CLUTCH, Skill.TOWER, Skill.RUN, Skill.DUEL};

	/** One click and the camera is with a bot. */
	private void simple(LabScreen t) {
		Pen d = t.d;
		Quest q = LabScreen.group().config.quest;
		boolean pvp = q == Quest.PVP;
		t.board(10, 54, 462, 84);
		d.round(20, 64, 40, 40, 3, Look.HOLE);
		d.item(q.icon, 40, 84, 30);
		d.fitted("Hauptziel: " + q.title, 70, 64, 1.3F, 220, Look.TEXT);
		d.wrapped(pvp ? "Die zwei besten Bots kämpfen gegeneinander, jede Runde mit einem anderen Kit." : "Ein Bot fängt in einer echten Welt bei null an. Oben links steht, was er gerade macht und was als Nächstes kommt.", 70, 80, 0.85F, 225, Look.GREY);
		if (!pvp) d.fitted(q == Quest.EFFECTS ? "Brauen, Wither und Leuchtfeuer können sie nur im Training." : "In echten Welten sind sie noch nicht so weit wie im Training.", 20, 122, 0.75F, 275, Look.GOLD);
		t.big("goal", "Zuschauen", 310, 72, 150, 32, true, Look.GREEN, () -> Watch.goal(t), "Normales Tempo, die Kamera folgt von selbst");
		t.board(10, 142, 462, 143);
		t.head("Oder bei einer Übung zuschauen", 18, 148);
		for (int i = 0; i < SHOWN.length; i++) {
			Skill s = SHOWN[i];
			float x = 18 + i % 4 * 112, y = 160 + i / 4 * 45, o = t.spot("see" + s, x, y, 109, 42, b -> {
				Sound.click();
				Watch.skill(t, s);
			}, "Klicken, um zuzuschauen");
			d.round(x, y, 109, 42, 2, Look.mix(Look.HOLE, Look.HOVER, o));
			d.item(s.icon, x + 54.5F, y + 15, 18);
			d.fittedCentered(s.title, x + 54.5F, y + 29, 0.85F, 103, Look.TEXT);
		}
		t.button("camp", "Viele Bots auf einmal", 18, 257, 130, 18, () -> Watch.camp(t), "40 Bots üben nebeneinander, jeder etwas anderes");
		d.wrapped("Alles läuft in normalem Tempo. Das schnelle Training rechnet unsichtbar im Hintergrund weiter.", 158, 257, 0.8F, 306, Look.GREY);
	}

	/** Somebody is being watched right now. */
	private void now(LabScreen t) {
		Pen d = t.d;
		List<Session.View> all = Live.views;
		t.board(10, 54, 462, 231);
		d.fitted(Live.title, 18, 62, 1.4F, 300, Look.TEXT);
		d.fitted(all.size() == 1 ? all.getFirst().name() + ": " + all.getFirst().doing() : "Klick auf einen Bot, um ihm zu folgen", 18, 80, 0.85F, 300, Look.GREY);
		t.button("stop", "Etwas anderes anschauen", 352, 61, 112, 18, () -> {
			Follow.stop();
			Order.here(p -> Live.stop());
		});
		t.toggle("mark", "Alle Bots markieren", 352, 82, 112, Live.highlight, v -> Live.highlight = v, "Sie leuchten, auch durch Wände");
		List<Session.View> order = Live.ranking(all);
		t.scroll("now", 18, 96, 446, 116, y -> {
			for (int i = 0; i < order.size(); i++) {
				Session.View v = order.get(i);
				float x = 18 + i % 4 * 110, ry = y + i / 4 * 30;
				if (!t.visible(ry, 28)) continue;
				int k = all.indexOf(v);
				float o = t.spot("n" + v.bot(), x, ry, 107, 27, b -> {
					t.minecraft().gui.setScreen(null);
					Follow.start(k);
				}, "Klicken, um zu folgen");
				d.round(x, ry, 107, 27, 2, Follow.bot() == k ? Look.CHOSEN : Look.mix(Look.HOLE, Look.HOVER, o));
				d.fitted(v.name(), x + 5, ry + 4, 0.85F, 98, v.dead() ? 0xFF5F7380 : Look.TEXT);
				d.fitted(v.doing(), x + 5, ry + 13.5F, 0.7F, 98, Look.GREY);
				d.bar(x + 5, ry + 22, 97, 2, v.health(), Look.RED);
			}
			return (order.size() + 3) / 4 * 30F;
		});
		int rate = Live.server() == null ? 20 : Math.round(Live.server().tickRateManager().tickrate());
		t.chips("fast", new String[]{"Zeitlupe", "Normal", "2× schneller", "5× schneller"}, 18, 219, 446, rate < 20 ? 0 : rate == 20 ? 1 : rate <= 40 ? 2 : 3, i -> Order.here(p -> Live.speed(FAST[i])));
		t.big("follow", "Weiter zuschauen", 18, 243, 218, 24, true, Look.GREEN, () -> {
			t.minecraft().gui.setScreen(null);
			if (Follow.bot() < 0) Follow.wanted = true;
		});
		t.button("fly", "Selbst herumfliegen", 246, 245, 105, 20, () -> {
			t.minecraft().gui.setScreen(null);
			Follow.stop();
			Order.here(p -> Live.overview(p, 0));
		}, "Von oben auf alles schauen");
		t.button("join", "Mitmischen", 359, 245, 105, 20, () -> {
			t.minecraft().gui.setScreen(null);
			Follow.stop();
			Order.here(p -> p.setGameMode(net.minecraft.world.level.GameType.CREATIVE));
		}, "Im Kreativmodus Blöcke setzen und Bots schlagen");
	}

	private static final int[] FAST = {10, 20, 40, 100};

	private void choose(LabScreen t) {
		Pen d = t.d;
		Group g = LabScreen.group();
		t.board(10, 54, 302, 231);
		t.head("In einer echten Minecraft-Welt zuschauen", 18, 60);
		int k = 0;
		Mode[] all = {null, Mode.MOVEMENT, Mode.PVP, Mode.BOSS, Mode.SURVIVAL, Mode.SPEEDRUN, Mode.RESOURCE, Mode.TEAM};
		for (Mode m : all) {
			float x = 18 + k % 4 * 72, y = 71 + k / 4 * 32, o = t.spot("w" + m, x, y, 69, 29, b -> {
				Sound.click();
				mode = m;
				skill = null;
			}, m == null ? "Alle in einer Welt: die Hälfte übt Bewegung, die anderen kämpfen gegeneinander und gegen Monster" : m.desc(g.config.quest));
			d.round(x, y, 69, 29, 2, m == mode ? Look.CHOSEN : Look.mix(Look.HOLE, Look.HOVER, o));
			d.item(m == null ? "target" : m.icon(g.config.quest), x + 34.5F, y + 10, 13);
			d.fittedCentered((m == null ? "Trainingslager" : m.title(g.config.quest)), x + 34.5F, y + 20, 0.72F, 65, m == mode ? 0xFFFFFFFF : Look.GREY);
			k++;
		}
		boolean wild = wild(mode);
		if (mode == null) d.fitted("Bewegung, Kampf und Monster gleichzeitig. Jeder übt das, woran er am meisten lernt.", 18, 140, 0.8F, 286, Look.GREY);
		else if (mode.skills.length > 1) {
			String[] names = new String[mode.skills.length + 1];
			names[0] = "Alles";
			int at = 0;
			for (int i = 0; i < mode.skills.length; i++) {
				names[i + 1] = mode.skills[i].title;
				if (mode.skills[i] == skill) at = i + 1;
			}
			t.chips("skill" + mode, names, 18, 137, 286, at, i -> skill = i == 0 ? null : mode.skills[i - 1]);
		} else d.fitted(wild ? mode == Mode.SPEEDRUN && g.config.quest == Quest.EFFECTS ? "Echte Welt. Brauen, Wither und Beacon können sie nur in der Simulation." : "Echte Welt: echte Blöcke, Monster, Hunger und Nächte." : mode.desc, 18, 140, 0.8F, 286, Look.GREY);
		float a = 18, b = 165, w = 139;
		t.slider("count", "Bots gleichzeitig", Integer.toString(bots), a, 158, w, TrainingPage.at(BOTS, bots), BOTS.length, i -> bots = BOTS[i]);
		if (wild) {
			t.toggle("every", "Alle Gruppen treten an", b, 161, w, everybody, v -> everybody = v, "Jede Gruppe bekommt ihre eigene Gegend,", "3000 Blöcke von den anderen entfernt");
			if (bots > 100) d.fitted("Über 100 Bots in echtem Survival brauchen einen starken Rechner.", a, 214, 0.8F, 286, Look.GOLD);
			d.wrapped("Die Bots spielen hier mit denselben Netzen, die im Training entstehen, und lernen aus dem, was ihnen passiert. In Echtzeit geht das viel langsamer als in der Simulation.", a, 190, 0.8F, 286, Look.GREY);
		} else {
			t.slider("level", "Schwierigkeit", level < 0 ? "nach Können" : level * 10 + " %", b, 158, w, level + 1, 12, i -> level = i - 1, "Nach Können: so schwer, wie sie gerade üben.", "Nur dann zählt es für Statistik und Lernen.");
			List<Snapshot> kept = LabScreen.kept(g);
			t.slider("lapse", "Zeitraffer", pace == 1 ? "aus, Echtzeit" : pace + "× schneller", a, 210, w, TrainingPage.at(LAPSE, pace), LAPSE.length, i -> pace = LAPSE[i], "Alle Bots üben in jedem Tick mehrere Schritte und lernen", "entsprechend schneller. In Echtzeit kannst du mitmischen.");
			t.slider("own", "Generation", own < 0 ? "neueste" : Integer.toString(LabScreen.kept(g, own).number), a, 184, w, own < 0 ? kept.size() : kept.indexOf(LabScreen.kept(g, own)), kept.size() + 1, i -> own = i >= kept.size() ? -1 : kept.get(i).number, "Auch alte Generationen lassen sich noch ansehen");
			if (mode == null || mode == Mode.MOVEMENT || mode == Mode.BOSS) t.toggle("every", "Alle Gruppen nebeneinander", b, 187, w, everybody, v -> everybody = v, "Jede Gruppe trainiert auf ihrem eigenen Feld in derselben Welt.", "Die Anzahl der Bots gilt für jede Gruppe.");
			if (mode != Mode.MOVEMENT && mode != Mode.BOSS && mode != null) {
				t.slider("rival", "Gegner", rival < 0 ? "dieselbe" : "Generation " + LabScreen.kept(g, rival).number, b, 184, w, rival < 0 ? kept.size() : kept.indexOf(LabScreen.kept(g, rival)), kept.size() + 1, i -> rival = i >= kept.size() ? -1 : kept.get(i).number, "Lass zwei Generationen gegeneinander antreten");
				for (Kit.Preset p : Kit.Preset.values()) {
					float x = 165 + p.ordinal() % 7 * 20.1F, ky = 208 + p.ordinal() / 7 * 14, o = t.spot("wk" + p, x, ky, 18.5F, 13, e -> {
						Sound.click();
						kit = p;
					}, p.title);
					d.round(x, ky, 18.5F, 13, 2, p == kit ? Look.CHOSEN : Look.mix(Look.HOLE, Look.HOVER, o));
					d.item(p.icon, x + 9.25F, ky + 6.5F, 10);
				}
			}
		}
		t.big("start", t.minecraft().level == null ? "Laborwelt öffnen und starten" : "Starten", 18, 240, 286, 24, true, Look.GREEN, () -> {
			String no;
			if (wild) {
				List<Group> who = everybody ? List.copyOf(LabScreen.fighters()) : List.of(g);
				no = Order.any(p -> Live.wild(who, Live.modeOf(mode), bots, p));
			} else {
				Snapshot o = own < 0 ? null : LabScreen.kept(g, own), r = rival < 0 ? null : LabScreen.kept(g, rival);
				ArenaSession.Setup s = new ArenaSession.Setup(mode, skill, bots, level < 0 ? -1 : level / 10F, kit, o, r, pace);
				boolean side = everybody && (mode == null || mode == Mode.MOVEMENT || mode == Mode.BOSS) && own < 0;
				List<Group> who = side ? List.copyOf(LabScreen.fighters()) : List.of(g);
				no = Order.lab(p -> Live.arena(who, s, p));
			}
			if (no != null) t.say(no, Look.GOLD);
		});
		d.fitted("Du schaust als Zuschauer zu. " + Follow.WATCH.getTranslatedKeyMessage().getString() + " folgt dem besten Bot, " + Follow.OPEN.getTranslatedKeyMessage().getString() + " öffnet dieses Menü.", 18, 271, 0.75F, 286, Look.GREY);
	}

	private void running(LabScreen t) {
		Pen d = t.d;
		List<Session.View> all = Live.views;
		t.board(10, 54, 302, 231);
		d.fitted(Live.title, 18, 60, 1.2F, 200, Look.TEXT);
		t.button("stop", "Beenden", 244, 59, 60, 15, () -> {
			Follow.stop();
			Order.here(p -> Live.stop());
		});
		int n = all.size(), columns = n > 240 ? 30 : n > 120 ? 25 : n > 60 ? 20 : n > 24 ? 14 : 8;
		Session.View first = n == 0 ? null : Live.ranking(all).getFirst();
		float cell = 286F / columns, high = Math.min(cell, (Live.wild() ? 110F : 85F) / Math.max(1, (n + columns - 1) / columns));
		high = Math.min(high, 26);
		for (int i = 0; i < n; i++) {
			Session.View v = all.get(i);
			float x = 18 + i % columns * cell, y = 80 + i / columns * high;
			int k = i;
			float o = t.spot("v" + i, x, y, cell - 1.5F, high - 1.5F, b -> {
				t.minecraft().gui.setScreen(null);
				Follow.start(k);
			}, v == first && v.points() > 0 ? v.name() + ", Platz 1" : v.name(), v.dead() ? "Ausgeschieden, gleich geht es weiter" : v.doing(), "Klicken, um zu folgen");
			boolean on = Follow.bot() == i;
			d.round(x, y, cell - 1.5F, high - 1.5F, 1, on ? Look.CHOSEN : Look.mix(v.dead() ? 0xFF14202A : Look.HOLE, Look.HOVER, o));
			if (v == first && v.points() > 0) d.rect(x, y, cell - 1.5F, 1, Look.GOLD);
			if (columns <= 8) d.fitted(v.name(), x + 3, y + 3, 0.75F, cell - 7, v.dead() ? 0xFF5F7380 : Look.TEXT);
			else if (high > 13 && columns <= 20) d.fitted(v.name(), x + 1.5F, y + 2.5F, 0.6F, cell - 4, v.dead() ? 0xFF5F7380 : Look.TEXT);
			if (columns <= 8 && high > 18) d.fitted(v.doing(), x + 3, y + 11, 0.6F, cell - 7, Look.GREY);
			d.rect(x + 2, y + high - 5, cell - 5.5F, 2, 0xFF1A2A35);
			d.rect(x + 2, y + high - 5, (cell - 5.5F) * Math.clamp(v.health(), 0, 1), 2, v.dead() ? 0xFF5F7380 : v.group().config.color);
		}
		if (!Live.sessions().isEmpty() && Live.sessions().getFirst() instanceof ArenaSession arena) skills(d, arena);
		float y = 199;
		for (Session s : Live.sessions()) if (s instanceof ArenaSession arena) {
			if (s == Live.sessions().getFirst()) d.fitted(arena.result() + (first == null || first.points() <= 0 ? "" : " · Platz 1: " + first.name()), 18, y, 0.75F, 286, Look.GREY);
		} else if (s instanceof WildSession w && y < 212) {
			String far = w.best == 0 ? "–" : s.group().config.quest.path.get(Math.min(w.best, s.group().config.quest.path.size()) - 1).title;
			d.fitted(s.group().config.name + ": " + w.lives + " Leben beendet, weitester Schritt " + far, 18, y, 0.75F, 286, Look.GREY);
			y += 9;
		}
		int rate = Live.server() == null ? 20 : Math.round(Live.server().tickRateManager().tickrate());
		t.slider("ticks", "Ticks pro Sekunde", rate + (rate == 20 ? " (normal)" : ""), 18, 213, 139, TrainingPage.at(TICKS, rate), TICKS.length, i -> Order.here(p -> Live.speed(TICKS[i])), "Tempo der ganzen sichtbaren Welt.", "Gerade braucht ein Tick " + Look.one(Live.load) + " ms.");
		if (!Live.sessions().isEmpty() && Live.sessions().getFirst() instanceof ArenaSession arena && arena.pace > 1)
			t.slider("lapse", "Zeitraffer", arena.real > 0 && arena.real < arena.pace ? arena.pace + "×, schafft " + Math.round(arena.real) + "×" : arena.pace + "× schneller", 18, 234, 139, TrainingPage.at(LAPSE, arena.pace) - 1, LAPSE.length - 1, i -> {
				for (Session s : Live.sessions()) if (s instanceof ArenaSession o) o.pace = LAPSE[i + 1];
			}, "So viel mehr üben alle Bots in jedem Tick.", "Bei sehr vielen Bots bremst es sich selbst, damit nichts ruckelt.");
		t.toggle("director", "Regie: den Spannendsten zeigen", 165, 220, 139, Follow.director, v -> {
			Follow.director = v;
			if (v && Follow.bot() < 0 && !Live.views.isEmpty()) Follow.start(0);
		}, "Wechselt von selbst zu dem Bot,", "der gerade am weitesten ist");
		t.toggle("glow", "Alle Bots markieren", 165, 235, 139, Live.highlight, v -> Live.highlight = v);
		String[] names = {"Überblick", "Schubsen", "Mitmischen", Live.wild() ? "Nacht" : "Zombie"};
		String[] tips = {"Von oben auf alle schauen", "Stößt alle Bots weg, um Clutch und Gleichgewicht zu testen", "In den Kreativmodus wechseln, hier und jetzt", Live.wild() ? "Macht Nacht" : "Setzt einen Zombie vor dich"};
		for (int i = 0; i < 4; i++) {
			int k = i;
			t.button("do" + i, names[i], 18 + i * 72.3F, 254, 69, 16, () -> {
				t.minecraft().gui.setScreen(null);
				if (k == 0) Follow.stop();
				Order.here(p -> {
					switch (k) {
						case 0 -> Live.overview(p, 0);
						case 1 -> Live.shove(-1);
						case 2 -> p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
						default -> {
							if (Live.wild()) Live.night(true);
							else Live.monster(p, EntityTypes.ZOMBIE);
						}
					}
				});
				if (k == 2) Follow.stop();
			}, tips[i]);
		}
		d.fitted("Klick auf einen Bot, um ihm zu folgen. Im Kreativmodus kannst du Blöcke setzen und Bots schlagen.", 18, 275, 0.72F, 286, Look.GREY);
	}

	/** How far the group has come with what is practised here. Moves while the bots practise. */
	private void skills(Pen d, ArenaSession arena) {
		Skill[] all = arena.setup.mode() == null ? new Skill[]{Skill.JUMP, Skill.BRIDGE, Skill.MLG, Skill.CLUTCH, Skill.DUEL, Skill.BOSS} : arena.setup.mode().skills;
		int columns = all.length < 3 ? 2 : 3;
		float w = 286F / columns;
		for (int i = 0; i < all.length; i++) {
			float v = arena.group().levels.level[all[i].ordinal()], x = 18 + i % columns * w, y = 167 + i / 3 * 14;
			d.fitted(all[i].title, x, y, 0.75F, w - 32, Look.GREY);
			d.right(Look.percent(v), x + w - 8, y, 0.75F, Look.TEXT);
			d.bar(x, y + 8, w - 8, 2.5F, v, Look.GREEN);
		}
	}

	private void arenas(LabScreen t) {
		Pen d = t.d;
		t.board(316, 54, 156, 231);
		t.head("Deine Arenen", 324, 60);
		List<Template> all = LabScreen.lab().templates;
		t.scroll("arenas", 324, 71, 142, 82, y -> {
			if (all.isEmpty()) return d.wrapped("Baue in der Arena-Dimension etwas Eigenes und speichere es hier. Bots trainieren darin im Modus „Eigene Arenen“, und du kannst dort gegen sie kämpfen.", 324, y, 0.8F, 138, Look.GREY);
			for (int i = 0; i < all.size(); i++) {
				float ry = y + i * 16;
				d.round(324, ry, 137, 15, 2, Look.HOLE);
				d.item("bricks", 332, ry + 7.5F, 10);
				d.fitted(all.get(i).name(), 340, ry + 4, 0.85F, 84, Look.TEXT);
				d.right(all.get(i).spawns().length + " Plätze", 457, ry + 4.5F, 0.7F, Look.GREY);
			}
			return all.size() * 16F;
		});
		t.button("build", "Zum Bauplatz", 324, 158, 140, 16, () -> {
			String no = Order.lab(Live::creative);
			if (no != null) t.say(no, Look.GOLD);
		}, "Bringt dich im Kreativmodus auf eine freie Fläche");
		d.rect(324, 181, 140, 0.5F, Look.EDGE);
		t.head("Hier speichern", 324, 187);
		t.field("arena", arena, 324, 197, 140, 18, s -> arena = s);
		t.slider("size", "Größe", size + " × " + size, 324, 214, 140, (size - 14) / 4, 8, i -> size = 14 + i * 4, "Du stehst in der Mitte.", "Gespeichert wird von 6 Blöcken unter dir bis 20 über dir.");
		t.button("save", "Arena speichern", 324, 240, 140, 16, Order.host(), () -> {
			String name = arena;
			int s = size;
			Order.here(p -> {
				String no = Live.save(p, name, s);
				t.minecraft().execute(() -> t.say(no == null ? "„" + name + "“ ist gespeichert" : no, no == null ? Look.GREEN : Look.GOLD));
			});
		}, "Zwei Goldblöcke im Boden markieren die Startplätze");
		d.wrapped("Goldblöcke im Boden sind Startplätze. Ohne sie starten beide gegenüber.", 324, 261, 0.75F, 140, Look.GREY);
	}
}
