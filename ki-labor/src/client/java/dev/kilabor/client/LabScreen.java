package dev.kilabor.client;

import dev.kilabor.lab.Config;
import dev.kilabor.lab.Group;
import dev.kilabor.lab.Lab;
import dev.kilabor.lab.Skill;
import dev.kilabor.lab.Snapshot;
import dev.kilabor.macro.Quest;
import dev.kilabor.mc.Live;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.function.Consumer;

/** The laboratory. First one says what it is about, then there is a menu for exactly that. */
public final class LabScreen extends Table {
	/** Null as long as nobody has said what it is about. */
	private static Page page;
	private static Group chosen;
	private float since;
	private final HomePage home = new HomePage();
	private final TrainingPage training = new TrainingPage();
	private final BotsPage bots = new BotsPage();
	private final WorldsPage worlds = new WorldsPage();
	private final DuelPage duel = new DuelPage();
	private final StatsPage stats = new StatsPage();
	private final SettingsPage settings = new SettingsPage();
	private final RacePage race = new RacePage();
	private final ProgressPage progress = new ProgressPage();

	public LabScreen() {
		super("KI-Labor");
	}

	/** @param p null for where it was left */
	static void show(Page p) {
		if (p != null) page = p;
		if (Order.host() && Live.busy()) {
			if (Live.staged() && (page == null || page.area != Page.Area.RACE)) page = Page.RACE;
			if (!Live.staged() && (page == null || page.area != Page.Area.PVP)) page = Page.WORLDS;
		}
		Minecraft.getInstance().gui.setScreen(new LabScreen());
	}

	void go(Page p) {
		page = p;
		since = age;
	}

	Minecraft minecraft() {
		return minecraft;
	}

	/** Seconds since the page was opened. */
	float shown() {
		return age - since;
	}

	static Lab lab() {
		return Lab.get();
	}

	/** Whether everything is shown, also what hardly anybody needs. */
	static boolean all() {
		return lab().all;
	}

	/** Everybody who fights. What was trained for other goals in earlier versions stays on the disk. */
	static List<Group> fighters() {
		return lab().groups.stream().filter(g -> g.config.quest == Quest.PVP).toList();
	}

	/** The group everything on the pages is about, or null if there is none. */
	static Group group() {
		List<Group> all = fighters();
		if (chosen == null || !all.contains(chosen)) chosen = all.isEmpty() ? null : all.getFirst();
		return chosen;
	}

	static void choose(Group g) {
		chosen = g;
	}

	static Group create(Quest quest) {
		return create(quest, true);
	}

	static Group create(Quest quest, boolean skilled) {
		Config c = new Config(quest);
		int n = 1;
		for (Group g : lab().groups) if (g.config.quest == quest) n++;
		boolean[] used = new boolean[Live.COLORS.length];
		for (Group g : lab().groups) for (int i = 0; i < used.length; i++) if (Live.COLORS[i] == g.config.color) used[i] = true;
		int k = 0;
		while (k < used.length - 1 && used[k]) k++;
		c.color = Live.COLORS[k];
		c.name = brief(quest) + (n > 1 ? " " + n : "");
		chosen = lab().create(c, skilled);
		return chosen;
	}

	static String brief(Quest q) {
		return switch (q) {
			case SPEEDRUN -> "Speedrun";
			case PVP -> "PvP";
			case NETHERITE -> "Netherite";
			case EFFECTS -> "Alle Effekte";
		};
	}

	/** Whoever trained longest for this goal, or null. */
	static Group best(Quest q) {
		Group best = null;
		for (Group g : lab().groups) if (g.config.quest == q && (best == null || g.samples > best.samples)) best = g;
		return best;
	}

	@Override
	void table() {
		if (page == null) {
			d.text("KI-Labor", 12, 10, 1.25F, Look.TEXT);
			cross();
			choose();
			return;
		}
		float back = spot("home", 6, 5, 76, 21, b -> {
			Sound.click();
			page = null;
			since = age;
		}, "Zurück zur Auswahl");
		d.round(6, 5, 76, 21, 2, Look.mix(0xFF101C25, Look.HOVER, back));
		for (int i = 0; i < 4; i++) d.rect(12 + i, 15.5F - i, 1, 1 + 2 * i, Look.mix(Look.GREY, Look.GREEN, back));
		d.fitted(page.area.title, 21, 10.5F, 1.1F, 58, Look.TEXT);
		float x = 90;
		for (Page p : Page.values()) {
			if (p.area != page.area) continue;
			float w = d.width(p.title, 0.9F) + 13;
			float o = spot("page" + p, x, 4, w, 23, b -> {
				if (page == p) return;
				Sound.click();
				go(p);
			});
			float on = glide("tab" + p, p == page ? 1 : 0);
			if (on > 0.02F) d.round(x, 5, w, 21, 2, Look.alpha(Look.BOARD, on));
			d.centered(p.title, x + w / 2, 12, 0.9F, Look.mix(Look.mix(Look.GREY, Look.TEXT, o), 0xFFFFFFFF, on));
			d.rect(x + w / 2 - w / 2 * on, 26, w * on, 2, Look.GREEN);
			x += w + 1;
		}
		cross();
		if (page.area == Page.Area.PVP && group() == null) create(Quest.PVP);
		// New pages rise into place.
		float up = (1 - Look.out(shown() * 5)) * 6;
		d.at(0, up, 1, () -> {
			switch (page) {
				case RACE -> race.home(this);
				case FREE -> race.free(this);
				case PROGRESS -> progress.draw(this);
				case LEARNED -> race.learned(this);
				case CLASSES -> race.classes(this);
				case RULES -> race.rules(this);
				case HOME -> home.draw(this);
				case TRAINING -> training.draw(this);
				case BOTS -> bots.draw(this);
				case WORLDS -> worlds.draw(this);
				case DUEL -> duel.draw(this);
				case STATS -> stats.draw(this);
				case SETTINGS -> settings.draw(this);
			}
		});
	}

	/** Back to the game, and to the one who was being watched. */
	@Override
	public void onClose() {
		super.onClose();
		if (Order.host() && Live.staged() && Follow.bot() >= 0) Deck.show();
	}

	private void cross() {
		float close = spot("close", W - 24, 6, 18, 18, b -> onClose());
		d.round(W - 24, 6, 18, 18, 2, Look.mix(Look.BACK, 0xFF7A2430, close));
		d.line(W - 18.5F, 11.5F, W - 11.5F, 18.5F, 1.3F, Look.mix(Look.GREY, 0xFFFFFFFF, close));
		d.line(W - 18.5F, 18.5F, W - 11.5F, 11.5F, 1.3F, Look.mix(Look.GREY, 0xFFFFFFFF, close));
		d.rect(0, 28, W, 1, Look.EDGE);
		if (!lab().problem.isEmpty()) {
			say(lab().problem, Look.RED);
			lab().problem = "";
		}
		if (!dev.kilabor.life.Academy.problem.isEmpty()) {
			say(dev.kilabor.life.Academy.problem, Look.RED);
			dev.kilabor.life.Academy.problem = "";
		}
	}

	/** Two things to do, and nothing that belongs to only one of them. */
	private void choose() {
		d.centered("Was sollen deine Bots lernen?", W / 2, 42, 1.5F, Look.TEXT);
		int n = dev.kilabor.life.Academy.generation();
		area(0, Page.RACE, "wooden_pickaxe", "Minecraft lernen", "Bots, die am Anfang gar nichts können. Sie drücken Tasten, bekommen Belohnungen und finden alles selbst heraus: laufen, Holz, Werkzeug, Eisen, kämpfen, bauen.",
				n == 0 ? "Können noch gar nichts" : "Generation " + n + (dev.kilabor.life.Academy.running() ? ", trainiert gerade" : ", pausiert"), n == 0 ? "" : "Zusammen geübt: " + Look.span(dev.kilabor.life.Academy.played()));
		Group g = best(Quest.PVP);
		area(1, Page.HOME, "mace", "PvP", "Bots lernen kämpfen, mit Schwert, Axt, Mace, Bogen und mehr. Schau ihnen in der Arena zu oder tritt selbst zum Duell an.",
				g == null || g.samples == 0 ? "Können schon kämpfen" : "Generation " + g.last().number + (g.running ? ", trainiert gerade" : ", pausiert"), g == null || g.samples == 0 ? "" : "Geübt: " + Look.span(g.milliseconds / 1000));
	}

	private void area(int i, Page to, String icon, String title, String text, String state, String more) {
		float up = (1 - Look.out(Math.clamp(shown() * 4 - i * 0.25F, 0, 1))) * 8, x = 22 + i * 222, y = 70 + up;
		float o = spot("area" + i, x, y, 214, 196, b -> {
			Sound.click();
			go(to);
		});
		d.round(x, y, 214, 196, 4, Look.mix(Look.BOARD, Look.ROW, o));
		d.rect(x + 4, y + 194, 206, 2, Look.mix(0xFF2A5F78, Look.GREEN, o));
		d.round(x + 77, y + 14, 60, 60, 4, Look.HOLE);
		d.item(icon, x + 107, y + 44, 44 + 4 * o);
		d.centered(title, x + 107, y + 84, 1.6F, Look.TEXT);
		d.wrapped(text, x + 14, y + 106, 0.85F, 186, Look.GREY);
		d.fittedCentered(state, x + 107, y + 162, 0.95F, 190, Look.GREEN);
		d.fittedCentered(more, x + 107, y + 176, 0.85F, 190, Look.TEXT);
	}

	/** Row of all groups to choose from. */
	void groups(float y) {
		float x = 10, most = Math.min(92, (W - 184) / Math.max(1, fighters().size()) - 3);
		button("more", all() ? "Weniger zeigen" : "Mehr zeigen", W - 72, y, 64, 15, () -> {
			lab().all = !lab().all;
			lab().saveAll();
		}, all() ? "Zurück zur einfachen Ansicht" : "Zeigt alle Einstellungen und Zahlen.", all() ? "Deine Einstellungen bleiben erhalten" : "Du brauchst sie nicht, es läuft auch so.");
		for (Group g : fighters()) {
			float w = Math.min(most, d.width(g.config.name, 0.85F) + 24);
			boolean on = g == group();
			float o = spot("group" + g.id, x, y, w, 15, b -> {
				Sound.click();
				chosen = g;
			});
			d.round(x, y, w, 15, 2, on ? Look.CHOSEN : Look.mix(Look.BOARD, Look.HOVER, o));
			float beat = g.running ? 0.5F + 0.5F * (float) Math.sin(age * 5) : 0;
			d.dot(x + 8, y + 7.5F, 2.6F + beat * 0.7F, g.config.color);
			d.fitted(g.config.name, x + 15, y + 4, 0.85F, w - 19, on ? 0xFFFFFFFF : Look.GREY);
			x += w + 3;
		}
		if (lab().groups.size() >= 8) return;
		button("new", "+ Neu", x, y, 38, 15, () -> create(Quest.PVP), "Neue Gruppe von Bots.", "Sie können schon kämpfen und werden im Training besser.");
		button("zero", "+ Von null", x + 41, y, 52, 15, () -> create(Quest.PVP, false), "Neue Gruppe, die noch gar nichts kann.", "Am Anfang laufen sie wild herum. Dafür siehst du, wie sie alles lernen.");
	}

	/** A number that stands for itself. */
	void tile(String label, String value, float x, float y, float w, String... tip) {
		board(x, y, w, 33);
		if (tip.length > 0) spot("tile" + label, x, y, w, 33, b -> {
		}, tip);
		d.fitted(label, x + 7, y + 6, 0.75F, w - 12, Look.GREY);
		d.fitted(value, x + 7, y + 16, 1.25F, w - 12, Look.TEXT);
	}

	/** The generation that is chosen by number, or the newest one that still has its networks. */
	static Snapshot kept(Group g, int number) {
		Snapshot best = null;
		for (Snapshot s : g.generations) if (s.nets != null && (best == null || Math.abs(s.number - number) < Math.abs(best.number - number))) best = s;
		return best;
	}

	static List<Snapshot> kept(Group g) {
		return g.generations.stream().filter(s -> s.nets != null).toList();
	}

	static String level(Skill s) {
		return s.title;
	}
}
