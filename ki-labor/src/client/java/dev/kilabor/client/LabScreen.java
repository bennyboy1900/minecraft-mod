package dev.kilabor.client;

import dev.kilabor.lab.Config;
import dev.kilabor.lab.Group;
import dev.kilabor.lab.Lab;
import dev.kilabor.lab.Skill;
import dev.kilabor.lab.Snapshot;
import dev.kilabor.mc.Live;
import net.minecraft.client.Minecraft;

import java.util.List;

/** The laboratory: one table, seven pages. */
public final class LabScreen extends Table {
	private static Page page = Page.HOME;
	private static Group chosen;
	private float since;
	private final HomePage home = new HomePage();
	private final TrainingPage training = new TrainingPage();
	private final BotsPage bots = new BotsPage();
	private final WorldsPage worlds = new WorldsPage();
	private final DuelPage duel = new DuelPage();
	private final StatsPage stats = new StatsPage();
	private final SettingsPage settings = new SettingsPage();

	public LabScreen() {
		super("KI-Labor");
	}

	static void show(Page p) {
		page = p;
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

	/** The group everything on the pages is about, or null if there is none. */
	static Group group() {
		List<Group> all = lab().groups;
		if (chosen == null || !all.contains(chosen)) chosen = all.isEmpty() ? null : all.getFirst();
		return chosen;
	}

	static void choose(Group g) {
		chosen = g;
	}

	static Group create() {
		Config c = new Config();
		int n = lab().groups.size();
		boolean[] used = new boolean[Live.COLORS.length];
		for (Group g : lab().groups) for (int i = 0; i < used.length; i++) if (Live.COLORS[i] == g.config.color) used[i] = true;
		int k = 0;
		while (k < used.length - 1 && used[k]) k++;
		c.color = Live.COLORS[k];
		c.name = "Gruppe " + (char) ('A' + n % 26);
		chosen = lab().create(c);
		return chosen;
	}

	@Override
	void table() {
		d.text("KI-Labor", 12, 10, 1.25F, Look.TEXT);
		float x = 82, close = spot("close", W - 24, 6, 18, 18, b -> onClose());
		for (Page p : Page.values()) {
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
		d.round(W - 24, 6, 18, 18, 2, Look.mix(Look.BACK, 0xFF7A2430, close));
		d.line(W - 18.5F, 11.5F, W - 11.5F, 18.5F, 1.3F, Look.mix(Look.GREY, 0xFFFFFFFF, close));
		d.line(W - 18.5F, 18.5F, W - 11.5F, 11.5F, 1.3F, Look.mix(Look.GREY, 0xFFFFFFFF, close));
		d.rect(0, 28, W, 1, Look.EDGE);
		if (!lab().problem.isEmpty()) {
			say(lab().problem, Look.RED);
			lab().problem = "";
		}
		if (group() == null && page != Page.SETTINGS) {
			empty();
			return;
		}
		// New pages rise into place.
		float up = (1 - Look.out(shown() * 5)) * 6;
		d.at(0, up, 1, () -> {
			switch (page) {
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

	private void empty() {
		d.centered("Willkommen im KI-Labor", W / 2, 84, 1.7F, Look.TEXT);
		String text = "Hier trainierst du Bots, die am Anfang gar nichts können. Sie probieren aus, was passiert, und behalten, was sich lohnt. Lege deine erste Gruppe an und starte das Training.";
		d.wrapped(text, W / 2 - 130, 112, 0.95F, 260, Look.GREY);
		big("first", "Erste Gruppe anlegen", W / 2 - 80, 160, 160, 24, true, Look.GREEN, () -> {
			Group g = create();
			lab().start(g);
			go(Page.HOME);
			say("Die Gruppe trainiert jetzt, auch wenn du dieses Menü schließt", Look.GREEN);
		});
	}

	/** Row of all groups to choose from. */
	void groups(float y) {
		float x = 10;
		for (Group g : lab().groups) {
			float w = Math.min(92, d.width(g.config.name, 0.85F) + 24);
			if (x + w > W - 60) break;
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
		if (lab().groups.size() < 8) button("new", "+ Neu", x, y, 38, 15, () -> {
			create();
			go(Page.TRAINING);
		}, "Neue Gruppe von Bots, die bei null anfängt");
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
