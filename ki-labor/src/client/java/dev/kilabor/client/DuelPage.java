package dev.kilabor.client;

import dev.kilabor.lab.Bot;
import dev.kilabor.lab.Exam;
import dev.kilabor.lab.Group;
import dev.kilabor.lab.Mode;
import dev.kilabor.lab.Skill;
import dev.kilabor.lab.Snapshot;
import dev.kilabor.lab.Template;
import dev.kilabor.mc.ArenaSession;
import dev.kilabor.mc.Live;
import dev.kilabor.mc.PlayerDuel;
import dev.kilabor.sim.DuelEnv;
import dev.kilabor.sim.Kit;

import java.util.List;

/** The player against a bot: choose it, fight, and see how it went. */
final class DuelPage {
	private static int generation = -1, arena = -1;
	private static Kit.Preset kit = Kit.Preset.ALL;
	/** Two bots against each other: group, generation, bot and kit of both sides. Below 0 is the newest or the best. */
	private static boolean versus;
	private static final int[] from = {-1, -1}, age = {-1, -1}, who = {-1, -1};
	private static final Kit.Preset[] with = {Kit.Preset.SPEAR_MACE, Kit.Preset.MACE};
	private static final int[] FIELDS = {1, 2, 4, 9, 16, 25, 50}, LAPSE = {1, 2, 4, 8, 16};
	static final int[] SIDES = {0xFF5AA9FF, 0xFFFF6B5E};
	/** Which of the four difficulties, the last one is the newest generation. */
	private static int hard = 3;
	private static int fields = 4, lapse = 1;
	private static volatile Exam.Score score;
	private static volatile boolean counting;
	private static volatile String names = "";

	void draw(LabScreen t) {
		PlayerDuel over = Live.finished;
		if (over != null && over.report != null) {
			report(t, over);
			return;
		}
		if (versus) {
			versus(t);
			return;
		}
		Pen d = t.d;
		Group g = LabScreen.group();
		t.groups(34);
		Bot[] bots = g.bots;
		if (BotsPage.chosen >= bots.length) BotsPage.chosen = 0;
		t.board(10, 54, 150, 231);
		t.head("Gegner", 18, 60);
		t.button("best", "Den Besten", 100, 57, 52, 13, () -> BotsPage.chosen = g.index(g.best(Skill.DUEL)));
		t.scroll("rivals", 16, 73, 139, 207, y -> {
			for (int i = 0; i < bots.length; i++) {
				float ry = y + i * 16;
				if (!t.visible(ry, 15)) continue;
				int k = i;
				boolean on = i == BotsPage.chosen;
				float o = t.spot("r" + i, 16, ry, 134, 15, b -> {
					Sound.click();
					BotsPage.chosen = k;
				});
				d.round(16, ry, 134, 15, 2, on ? Look.CHOSEN : Look.mix(Look.BOARD, Look.HOVER, o));
				d.fitted(bots[i].name, 22, ry + 4, 0.9F, 60, on ? 0xFFFFFFFF : Look.TEXT);
				d.right(Look.number(bots[i].kills) + " Siege", 146, ry + 4.5F, 0.75F, Look.GREY);
			}
			return bots.length * 16F;
		});
		t.board(164, 54, 308, 231);
		boolean full = LabScreen.all();
		if (!full) {
			List<Snapshot> old = LabScreen.kept(g);
			generation = hard == 3 ? -1 : old.get((old.size() - 1) * (hard + 1) / 4).number;
			if (LabScreen.lab().templates.isEmpty()) arena = -1;
		}
		Snapshot s = generation < 0 ? LabScreen.kept(g, Integer.MAX_VALUE) : LabScreen.kept(g, generation);
		List<Snapshot> kept = LabScreen.kept(g);
		t.button("bots", "Bot gegen Bot", 396, 58, 70, 14, () -> versus = true, "Lass zwei Bots gegeneinander kämpfen und schau zu");
		d.centered("Du", 226, 68, 1.4F, Look.TEXT);
		d.centered("gegen", 262, 72, 0.8F, Look.GREY);
		d.fitted(bots[BotsPage.chosen].name, 288, 68, 1.4F, 104, Look.TEXT);
		d.fitted(!full ? "Stand: Generation " + s.number : "Generation " + s.number + " · " + Math.round(s.elo) + " Elo · Prüfung " + Look.percent(s.score[0]), 288, 83, 0.75F, 176, Look.GREY);
		if (!full) t.chips("hard", new String[]{"Leicht", "Mittel", "Schwer", "Voll trainiert"}, 174, 95, 288, hard, i -> hard = i);
		else t.slider("gen", "Generation", generation < 0 ? s.number + " (neueste)" : Integer.toString(s.number), 174, 92, 288, kept.indexOf(s), kept.size(), i -> generation = i == kept.size() - 1 ? -1 : kept.get(i).number, "Zum Üben eine alte Generation, für die Herausforderung die neueste");
		t.head("Kit für beide", 174, 113);
		int k = 0;
		List<Kit.Preset> kits = new java.util.ArrayList<>(List.of(DuelEnv.ARTS));
		kits.addFirst(Kit.Preset.ALL);
		for (Kit.Preset p : kits) {
			float art = p.many() ? -1 : g.art[p.ordinal()];
			float x = 174 + k % 4 * 72.5F, y = 121 + k / 4 * 19, o = t.spot("dk" + p, x, y, 70.5F, 17, b -> {
				Sound.click();
				kit = p;
			}, p.many() ? "Jedes Mal ein anderes Kit" : p.title, p.many() ? "" : art < 0 ? "Damit hat der Bot noch nicht geübt" : "Der Bot gewinnt damit " + Look.percent(art) + " seiner Übungskämpfe");
			d.round(x, y, 70.5F, 17, 2, p == kit ? Look.CHOSEN : Look.mix(Look.HOLE, Look.HOVER, o));
			d.item(p.icon, x + 9, y + 8, 12);
			if (art >= 0) d.rect(x + 2, y + 15, 66.5F * art, 1, art >= 0.75F ? Look.GREEN : Look.GOLD);
			d.fitted(p.many() ? "Zufällig" : p.title, x + 17, y + 5, 0.75F, 52, p == kit ? 0xFFFFFFFF : Look.GREY);
			k++;
		}
		List<Template> all = LabScreen.lab().templates;
		if (full || !all.isEmpty()) t.head("Arena", 174, 184);
		if (arena >= all.size()) arena = -1;
		int n = Math.min(all.size(), 5);
		String[] names = new String[n + 1];
		names[0] = "Standard";
		for (int i = 0; i < n; i++) names[i + 1] = all.get(i).name();
		if (full || !all.isEmpty()) t.chips("arena", names, 174, 194, 288, Math.min(arena, n - 1) + 1, i -> arena = i - 1);
		boolean ready = !Live.duel;
		t.big("duel", Live.duel ? "Der Kampf läuft" : "Kampf starten", 174, 220, 288, 26, ready, Look.GREEN, () -> {
			Template place = arena < 0 ? null : all.get(arena);
			int bot = BotsPage.chosen;
			Follow.stop();
			String no = Order.lab(p -> Live.duel(g, s, bot, kit, place, p));
			if (no != null) t.say(no, Look.GOLD);
		});
		if (Live.duel) t.button("give", "Aufgeben", 174, 252, 288, 15, () -> Order.here(p -> Live.stop()));
		else if (!full) d.wrapped("Deine Sachen bekommst du nach dem Kampf zurück.", 174, 253, 0.8F, 288, Look.GREY);
		else d.wrapped("Deine Sachen werden für den Kampf weggelegt und danach zurückgegeben. Es gelten auf beiden Seiten die echten Regeln für Schaden, Reichweite und Rückstoß. Gegen die neueste Generation lernt der Bot aus dem Kampf.", 174, 253, 0.75F, 288, Look.GREY);
	}

	private static Exam.Side side(int k) {
		List<Group> all = LabScreen.fighters();
		Group g = from[k] < 0 || from[k] >= all.size() ? LabScreen.group() : all.get(from[k]);
		Bot b = who[k] < 0 || who[k] >= g.bots.length ? g.best(Skill.DUEL) : g.bots[who[k]];
		return new Exam.Side(g, LabScreen.kept(g, age[k] < 0 ? Integer.MAX_VALUE : age[k]), b);
	}

	/** Two bots, each with its own things. */
	private void versus(LabScreen t) {
		Pen d = t.d;
		List<Group> groups = LabScreen.fighters();
		d.text("Bot gegen Bot", 12, 38, 1.2F, Look.TEXT);
		t.button("self", "Selbst kämpfen", 396, 36, 76, 14, () -> versus = false);
		Exam.Side[] both = {side(0), side(1)};
		for (int k = 0; k < 2; k++) {
			int s = k;
			float x = 10 + k * 233, w = 213, a = x + 8;
			Exam.Side me = both[k];
			Group g = me.group();
			t.board(x, 54, 229, 171);
			d.rect(x, 54, 229, 1.5F, SIDES[k]);
			d.fitted(me.bot().name, a, 61, 1.3F, 110, SIDES[k]);
			d.right(g.config.name + " · " + Math.round(me.generation().elo) + " Elo", x + 221, 64, 0.75F, Look.GREY);
			List<Snapshot> kept = LabScreen.kept(g);
			t.slider("vg" + k, "Gruppe", g.config.name, a, 80, 102, groups.indexOf(g), groups.size(), i -> {
				from[s] = i;
				age[s] = who[s] = -1;
			});
			t.slider("va" + k, "Generation", age[k] < 0 ? "neueste" : Integer.toString(me.generation().number), a + 111, 80, 102, kept.indexOf(me.generation()), kept.size(), i -> age[s] = i == kept.size() - 1 ? -1 : kept.get(i).number);
			t.slider("vb" + k, "Bot", who[k] < 0 ? "der Beste" : me.bot().name, a, 106, w, who[k] + 1, g.bots.length + 1, i -> who[s] = i - 1, "Jeder Bot hat einen eigenen Charakter");
			int n = 0;
			for (Kit.Preset p : DuelEnv.ARTS) {
				float kx = a + n % 4 * 53.7F, y = 134 + n / 4 * 29, art = g.art[p.ordinal()], o = t.spot("vk" + k + p, kx, y, 52, 27, b -> {
					Sound.click();
					with[s] = p;
				}, p.title, art < 0 ? "Damit hat die Gruppe noch nicht geübt" : "Gewinnt damit " + Look.percent(art) + " der Übungskämpfe");
				d.round(kx, y, 52, 27, 2, p == with[k] ? Look.CHOSEN : Look.mix(Look.HOLE, Look.HOVER, o));
				d.item(p.icon, kx + 26, y + 10, 14);
				d.fittedCentered(p.title, kx + 26, y + 19, 0.62F, 49, p == with[k] ? 0xFFFFFFFF : Look.GREY);
				n++;
			}
		}
		t.board(10, 229, 462, 56);
		t.slider("vf", "Kämpfe nebeneinander", Integer.toString(fields), 18, 236, 100, TrainingPage.at(FIELDS, fields), FIELDS.length, i -> fields = FIELDS[i]);
		t.slider("vl", "Zeitraffer", lapse == 1 ? "aus, Echtzeit" : lapse + "× schneller", 18, 259, 100, TrainingPage.at(LAPSE, lapse), LAPSE.length, i -> lapse = LAPSE[i], "In Echtzeit sieht man die Tricks am besten");
		t.big("watch", "Zuschauen", 130, 239, 106, 24, true, Look.GREEN, () -> {
			ArenaSession.Setup setup = new ArenaSession.Setup(Mode.PVP, Skill.DUEL, fields * 2, 0, with[0], both[0].generation(), both[1].generation(), lapse,
					new ArenaSession.Versus(both[0].group().index(both[0].bot()), both[1].group(), both[1].group().index(both[1].bot()), with[1]));
			Follow.stop();
			String no = Order.lab(p -> Live.arena(List.of(both[0].group()), setup, p));
			if (no != null) t.say(no, Look.GOLD);
		});
		t.button("count", counting ? "Es wird gekämpft" : "200 Kämpfe ausrechnen", 130, 267, 106, 14, !counting, () -> {
			counting = true;
			score = null;
			names = both[0].bot().name + " (" + with[0].title + ") gegen " + both[1].bot().name + " (" + with[1].title + ")";
			Kit.Preset a = with[0], b = with[1];
			Thread.ofPlatform().daemon().name("KI-Labor Vergleich").start(() -> {
				try {
					score = Exam.compare(both[0], both[1], a, b, 200, LabScreen.lab().pool(), LabScreen.lab().cores());
				} catch (RuntimeException e) {
					names = "Abgebrochen, bitte noch einmal starten";
				} finally {
					counting = false;
				}
			});
		}, "In der schnellen Simulation, dauert nur Sekunden.", "Zeigt, wer wirklich besser ist.");
		Exam.Score r = score;
		if (r == null) {
			d.wrapped(counting || !names.isEmpty() ? names : "Zuschauen startet echte Kämpfe in der Arena. Ausrechnen zeigt in Sekunden, wer von 200 Kämpfen mehr gewinnt.", 248, 243, 0.8F, 216, Look.GREY);
			return;
		}
		float all = Math.max(1, r.a + r.b + r.draws);
		d.fitted(names, 248, 236, 0.75F, 216, Look.GREY);
		d.text(Look.percent(r.a / all), 248, 247, 1.3F, SIDES[0]);
		d.right(100 - Math.round(100 * r.a / all) - Math.round(100 * r.draws / all) + " %", 464, 247, 1.3F, SIDES[1]);
		if (r.draws > 0) d.centered(Look.percent(r.draws / all) + " unentschieden", 356, 250, 0.75F, Look.GREY);
		float left = 216 * r.a / all, right = 216 * r.b / all;
		d.rect(248, 261, 216, 3, 0xFF2A3F4E);
		d.rect(248, 261, left, 3, SIDES[0]);
		d.rect(464 - right, 261, right, 3, SIDES[1]);
		d.fitted("Schaden " + Look.one(r.dealt[0] / 2) + " zu " + Look.one(r.dealt[1] / 2) + " Herzen · Treffer " + Look.percent(r.hits[0]) + " zu " + Look.percent(r.hits[1]) + " · im Schnitt " + r.time / 20 + " s", 248, 270, 0.72F, 216, Look.TEXT);
	}

	private void report(LabScreen t, PlayerDuel f) {
		Pen d = t.d;
		PlayerDuel.Report r = f.report;
		String head = r.draw ? "Unentschieden" : r.won ? "Du hast gewonnen" : f.bot.name + " hat gewonnen";
		d.centered(head, Table.W / 2, 40, 1.8F, r.draw ? Look.GOLD : r.won ? Look.GREEN : Look.RED);
		d.centered("gegen " + f.bot.name + ", Generation " + f.generation.number + " · " + f.kit().title + " · " + r.seconds + " Sekunden", Table.W / 2, 60, 0.85F, Look.GREY);
		t.board(110, 74, 260, 92);
		d.right("Du", 190, 80, 1, Look.TEXT);
		d.text(f.bot.name, 290, 80, 1, Look.TEXT);
		String[] names = {"Trefferquote", "Schaden", "Längste Combo", "Ausgewichen", "Mit Schild geblockt"};
		float[] close = {r.hits[0] / (float) Math.max(1, r.swings[0]), r.hits[1] / (float) Math.max(1, r.swings[1])};
		float[][] v = {{close[0], close[1]}, {r.dealt[0], r.dealt[1]}, {r.combo[0], r.combo[1]}, {r.swings[1] == 0 ? 0 : 1 - close[1], r.dodge}, {r.blocks[0], r.blocks[1]}};
		for (int i = 0; i < names.length; i++) {
			float y = 95 + i * 14, most = Math.max(0.001F, Math.max(v[i][0], v[i][1]));
			d.centered(names[i], Table.W / 2, y, 0.8F, Look.GREY);
			String a = i == 0 || i == 3 ? Look.percent(v[i][0]) : i == 1 ? Look.one(v[i][0] / 2) + " Herzen" : Integer.toString(Math.round(v[i][0])), b = i == 0 || i == 3 ? Look.percent(v[i][1]) : i == 1 ? Look.one(v[i][1] / 2) + " Herzen" : Integer.toString(Math.round(v[i][1]));
			d.right(a, 190, y, 0.85F, Look.TEXT);
			d.text(b, 290, y, 0.85F, Look.TEXT);
			float p = t.glide("ra" + i, v[i][0] / most), q = t.glide("rb" + i, v[i][1] / most);
			d.rect(190 - 70 * p, y + 9, 70 * p, 2, Live.COLORS[0]);
			d.rect(290, y + 9, 70 * q, 2, Live.COLORS[1]);
		}
		for (int side = 0; side < 2; side++) {
			float x = side == 0 ? 10 : 243;
			t.board(x, 172, 229, 80);
			t.head(side == 0 ? "Was dir auffallen sollte" : "Was am Bot auffällt", x + 8, 178);
			float y = 189;
			for (String line : side == 0 ? r.player : r.bot) {
				if (y > 240) break;
				d.dot(x + 11, y + 3, 1.3F, Live.COLORS[side]);
				y += d.wrapped(line, x + 16, y, 0.8F, 206, Look.TEXT) + 3;
			}
		}
		t.big("again", "Revanche", 130, 259, 108, 22, true, Look.GREEN, () -> {
			String no = Order.lab(p -> Live.again(f, p));
			if (no != null) t.say(no, Look.GOLD);
		});
		t.button("back", "Fertig", 246, 260, 104, 20, () -> {
			Live.finished = null;
			Order.here(p -> Live.stop());
			t.minecraft().gui.setScreen(null);
		}, "Bringt dich dorthin zurück, wo du vorher warst");
	}
}
