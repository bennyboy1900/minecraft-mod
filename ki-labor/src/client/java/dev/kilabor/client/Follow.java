package dev.kilabor.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.kilabor.mc.KiLabor;
import dev.kilabor.mc.Live;
import dev.kilabor.mc.PlayerDuel;
import dev.kilabor.mc.Session;
import dev.kilabor.play.Stage;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;

import java.util.List;
import java.util.Locale;

/** Looks over the shoulder of a bot, and says what is going on. */
final class Follow {
	private static final KeyMapping.Category KEYS = KeyMapping.Category.register(KiLabor.id("kilabor"));
	static final KeyMapping OPEN = key("open", InputConstants.KEY_K), NEXT = key("next", InputConstants.KEY_PERIOD), LAST = key("last", InputConstants.KEY_COMMA), WATCH = key("watch", InputConstants.KEY_U);

	/** Place in the list of bots, or -1. */
	private static int bot = -1;
	private static int entity = -1, tick;
	private static Shot shot;
	private static CameraType before;
	/** Changes to wherever most is happening on its own. */
	static boolean director;
	private static int stay, gone;
	static boolean hud = true;
	/** Set by the world as soon as there is somebody new to follow. */
	static volatile boolean wanted;
	private static PlayerDuel shown;

	private Follow() {
	}

	private static KeyMapping key(String name, int code) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.kilabor." + name, code, KEYS));
	}

	static void init() {
		HudElementRegistry.addLast(KiLabor.id("live"), Follow::draw);
	}

	static int bot() {
		return bot;
	}

	static Session.View view() {
		List<Session.View> all = Live.views;
		return bot >= 0 && bot < all.size() ? all.get(bot) : null;
	}

	static void start(int index) {
		bot = index;
		entity = -1;
		stay = 0;
		Minecraft client = Minecraft.getInstance();
		if (before == null) {
			before = client.options.getCameraType();
			client.options.setCameraType(CameraType.FIRST_PERSON);
		}
	}

	static void stop() {
		Minecraft client = Minecraft.getInstance();
		bot = -1;
		entity = -1;
		shot = null;
		director = false;
		if (client.player != null) client.setCameraEntity(client.player);
		if (before != null) client.options.setCameraType(before);
		before = null;
	}

	private static void turn(int by) {
		int n = Live.views.size();
		if (n > 0) start(Math.floorMod((bot < 0 ? by > 0 ? -1 : 0 : bot) + by, n));
	}

	/** Whoever is in first place. */
	private static int best() {
		List<Session.View> all = Live.views;
		int best = -1;
		for (int i = 0; i < all.size(); i++) if (!all.get(i).dead() && (best < 0 || all.get(i).points() > all.get(best).points())) best = i;
		return best;
	}

	static void tick(Minecraft client) {
		while (OPEN.consumeClick()) if (client.gui.screen() == null) LabScreen.show(null);
		if (client.player == null) {
			if (bot >= 0 || before != null) {
				bot = -1;
				if (before != null) client.options.setCameraType(before);
				before = null;
			}
			return;
		}
		PlayerDuel over = Live.finished;
		if (over != null && over != shown && over.report != null && client.gui.screen() == null) {
			shown = over;
			LabScreen.show(Page.DUEL);
		}
		while (NEXT.consumeClick()) if (Live.replay() != null) Live.replay().step(1);
		else turn(1);
		while (LAST.consumeClick()) if (Live.replay() != null) Live.replay().step(-1);
		else turn(-1);
		while (WATCH.consumeClick()) {
			if (bot >= 0) stop();
			else if (best() >= 0) start(best());
		}
		if (!Order.host() || Live.duel || Live.views.isEmpty()) {
			if (bot >= 0 || before != null) stop();
			return;
		}
		if (wanted) {
			wanted = false;
			start(Math.max(0, best()));
		}
		if (director && ++stay > 160) {
			int b = best();
			if (b >= 0 && b != bot) start(b);
			stay = 0;
		}
		Session.View v = view();
		if (v == null) return;
		// Whoever is out for longer is not worth watching.
		gone = v.dead() ? gone + 1 : 0;
		if (gone > 50 && best() >= 0 && !Live.staged()) {
			start(best());
			gone = 0;
			return;
		}
		Entity e = v.entity() < 0 ? null : client.level.getEntity(v.entity());
		if (e != null) {
			if (shot == null || entity != v.entity() || !shot.on(client)) {
				shot = new Shot(client, e);
				shot.take(client);
				entity = v.entity();
			} else shot.tick(client, e);
		}
		if (++tick % (Live.staged() ? 3 : 10) == 0) Order.here(p -> Live.keep(p, v));
	}

	/** The best of everybody who is practising here right now. */
	private static void ranking(Pen d, int wide) {
		if (!Live.sessions().isEmpty() && Live.sessions().getFirst() instanceof dev.kilabor.mc.ArenaSession a && a.setup.versus() != null) {
			if (Live.views.size() < 2) return;
			float middle = wide / 2F;
			d.round(middle - 100, 6, 200, 30, 3, 0xD80C1720);
			d.right(a.score[0].get() + "", middle - 6, 11, 1.8F, DuelPage.SIDES[0]);
			d.text(a.score[1].get() + "", middle + 6, 11, 1.8F, DuelPage.SIDES[1]);
			d.centered(":", middle, 11, 1.8F, Look.TEXT);
			for (int i = 0; i < 2; i++) {
				var own = i == 0 ? a.setup.kit() : a.setup.versus().kit();
				String kit = own.many() ? Live.views.get(i).doing().replace("Kampf mit ", "") : own.title, name = Live.views.get(i).name();
				float x = i == 0 ? middle - 94 : middle + 34;
				d.fitted(name, x, 11, 0.95F, 58, DuelPage.SIDES[i]);
				d.fitted(kit, x, 23, 0.75F, 60, Look.GREY);
			}
			return;
		}
		List<Session.View> order = Live.ranking(Live.views);
		if (order.size() < 3 || order.getFirst().points() <= 0) return;
		int n = Math.min(5, order.size());
		float w = 112, x = wide - w - 6;
		d.round(x, 6, w, 16 + n * 10, 3, 0xD80C1720);
		d.fitted("Rangliste", x + 7, 11, 0.8F, w - 14, Look.GREY);
		for (int i = 0; i < n; i++) {
			Session.View o = order.get(i);
			float y = 21 + i * 10;
			d.text(i + 1 + ".", x + 7, y, 0.85F, i == 0 ? Look.GOLD : Look.GREY);
			d.dot(x + 21, y + 3.5F, 1.8F, o.group().config.color);
			d.fitted(o.name(), x + 26, y, 0.85F, w - 60, i == 0 ? Look.GOLD : Look.TEXT);
			d.right(Look.one(o.points()), x + w - 7, y, 0.8F, Look.TEXT);
		}
	}

	/** Who that is, what it is doing and what comes next. Nothing else. */
	private static void simple(Pen d, Session.View v, int n) {
		String menu = OPEN.getTranslatedKeyMessage().getString() + " Menü", watch = WATCH.getTranslatedKeyMessage().getString();
		if (v == null) {
			d.round(6, 6, 150, 32, 3, 0xD80C1720);
			d.fitted(Live.title, 13, 11, 1, 136, Look.TEXT);
			d.fitted(watch + " einem Bot folgen · " + menu, 13, 25, 0.8F, 136, Look.GREY);
			return;
		}
		boolean way = v.way() != null;
		float w = 186, h = way ? 91 : 54;
		d.round(6, 6, w, h, 3, 0xD80C1720);
		d.fitted(v.name(), 13, 12, 1.2F, 90, Look.TEXT);
		d.item("golden_apple", w - 62, 16, 9);
		d.bar(w - 54, 14, 52, 4, v.health(), Look.RED);
		String doing = v.dead() ? "Gestorben, gleich geht es von vorn los" : Character.toUpperCase(v.doing().charAt(0)) + v.doing().substring(1);
		d.fitted(doing, 13, 26, 1, w - 14, Look.GREEN);
		if (way) {
			var path = v.group().config.quest.path;
			int far = v.way().lastIndexOf('+'), next = Math.min(far + 1, path.size() - 1), show = 8, from = Math.clamp(next - 3, 0, path.size() - show);
			d.fitted(far == path.size() - 1 ? "Geschafft: " + path.getLast().title : "Nächster Schritt: " + path.get(next).title, 13, 41, 0.85F, w - 14, Look.TEXT);
			for (int i = 0; i < show; i++) {
				int k = from + i;
				char c = v.way().charAt(k);
				float x = 13 + i * 21.7F;
				if (k == next && far < next) d.round(x - 1, 51, 21, 21, 3, Look.GOLD);
				d.round(x, 52, 19, 19, 2, c == '+' ? 0xFF1F6A3A : Look.HOLE);
				d.item(path.get(k).icon, x + 9.5F, 61.5F, 14);
				if (c != '+' && k != next) d.round(x, 52, 19, 19, 2, 0x900B141B);
			}
			d.fitted(v.group().config.quest.way, 13, 77, 0.8F, 120, Look.GREY);
			d.right(Math.max(0, far + 1) + " von " + path.size(), w - 1, 77, 0.8F, Look.GREY);
		}
		d.fitted(watch + " Kamera lösen" + (n > 1 ? " · " + LAST.getTranslatedKeyMessage().getString() + " " + NEXT.getTranslatedKeyMessage().getString() + " anderer Bot" : "") + " · " + menu, 13, way ? 87 : 43, 0.8F, w - 14, Look.GREY);
	}

	private static void box(Pen d, float x, float y, float w, float h) {
		d.round(x, y, w, h, 3, 0xD80C1720);
	}

	/** On the way to the dragon: who that is, what he does, how far he is, and how the others are doing. */
	private static void staged(Pen d, Session.View v, int wide, int high) {
		String menu = OPEN.getTranslatedKeyMessage().getString() + " Menü", watch = WATCH.getTranslatedKeyMessage().getString(), sides = LAST.getTranslatedKeyMessage().getString() + " " + NEXT.getTranslatedKeyMessage().getString();
		var race = Live.race();
		var replay = Live.replay();
		List<Session.View> all = Live.views;
		if (all.isEmpty()) return;
		Session.View s = v == null ? all.getFirst() : v;
		int[] at = race != null ? race.runs().get(s.bot()).at : replay != null ? replay.run.at : new int[0];
		if (at.length == 0) return;
		Stage[] way = Stage.values();
		float w = 196;
		box(d, 6, 6, w, 76);
		d.fitted(s.name(), 13, 12, 1.25F, 100, Look.TEXT);
		d.item("golden_apple", w - 62, 16, 9);
		d.bar(w - 54, 14, 52, 4, s.health(), Look.RED);
		String doing = s.dead() ? "Gestorben, fängt gleich wieder am Start an" : Character.toUpperCase(s.doing().charAt(0)) + s.doing().substring(1);
		d.fitted(doing, 13, 27, 1, w - 14, s.dead() ? Look.GOLD : Look.GREEN);
		float step = (w - 14) / way.length;
		int next = -1;
		for (int i = 0; i < way.length; i++) {
			boolean on = s.way().charAt(i) == '+';
			if (!on && next < 0) next = i;
			float x = 13 + i * step;
			if (i == next) d.round(x - 1, 40, step, 20, 2, Look.GOLD);
			d.round(x, 41, step - 2, 18, 2, on ? 0xFF1F6A3A : Look.HOLE);
			d.item(way[i].icon, x + (step - 2) / 2, 50, 13);
			if (!on && i != next) d.round(x, 41, step - 2, 18, 2, 0x900B141B);
		}
		int last = s.way().lastIndexOf('+');
		d.fitted(next < 0 ? "Alles geschafft in " + Stage.time(at[way.length - 1]) : (last < 0 ? "" : way[last].title + " nach " + Stage.time(at[last]) + " · ") + "Nächster: " + way[next].title, 13, 64, 0.85F, w - 14, Look.TEXT);
		d.fitted((v == null ? watch + " zurück zum Bot" : watch + " Kamera lösen") + (replay != null ? " · " + sides + " Schritt" : all.size() > 1 ? " · " + sides + " anderer Bot" : "") + " · " + menu, 13, 73, 0.75F, w - 14, Look.GREY);
		if (replay != null) {
			if (Minecraft.getInstance().options.keyPlayerList.isDown()) steps(d, s, at, next, wide - 176, 6);
			// Where in the recording this is.
			float x = 20, y = high - 62, l = Math.min(wide - 40, 360);
			x = (wide - l) / 2F;
			box(d, x - 8, y - 5, l + 16, 24);
			d.fitted((replay.paused ? "Pause" : "Aufnahme") + " · " + Stage.time(replay.now()) + " von " + Stage.time(replay.length()), x, y - 1, 0.75F, l, Look.GREY);
			d.rect(x, y + 11, l, 2, Look.HOLE);
			d.rect(x, y + 11, l * replay.now() / Math.max(1, replay.length()), 2, Look.GREEN);
			for (Stage g : way) if (replay.run.mark[g.ordinal()] >= 0) d.item(g.icon, x + l * replay.run.mark[g.ordinal()] / Math.max(1, replay.length()), y + 12, 9);
			return;
		}
		if (race == null) return;
		float rw = 128, rx = wide - rw - 6;
		List<Session.View> order = Live.ranking(all), whole = order;
		if (order.size() > 10) {
			// The first nine, and the one that is being watched.
			order = new java.util.ArrayList<>(whole.subList(0, 9));
			order.add(v == null || order.contains(v) ? whole.get(9) : v);
		}
		boolean tab = Minecraft.getInstance().options.keyPlayerList.isDown();
		if (tab) steps(d, s, at, next, rx - 176, 6);
		box(d, rx, 6, rw, 38 + order.size() * 11);
		d.fitted(race.title(), rx + 7, 11, 0.85F, rw - 14, Look.TEXT);
		int wait = LabWorld.pause();
		d.fitted(!race.started() ? "Die Welt wird gebaut … " + race.loaded + "/" + all.size() : race.over ? wait >= 0 ? "Nächste startet in " + wait + " s" : "Vorbei" : "Noch " + Stage.time(race.left()), rx + 7, 20.5F, 0.75F, rw - 14, race.over ? Look.GOLD : Look.GREY);
		for (int i = 0; i < order.size(); i++) {
			Session.View o = order.get(i);
			float y = 31 + i * 11;
			int far = o.way().lastIndexOf('+');
			boolean me = v != null && o.bot() == v.bot();
			int rank = i < 9 ? i + 1 : whole.indexOf(o) + 1;
			d.text(rank + ".", rx + 7, y, rank > 99 ? 0.6F : rank > 9 ? 0.7F : 0.85F, i == 0 && far >= 0 ? Look.GOLD : Look.GREY);
			d.fitted(o.name(), rx + 18, y, 0.85F, 48, me ? Look.GREEN : Look.TEXT);
			if (far >= 0) d.item(way[far].icon, rx + 74, y + 3.5F, 9);
			d.right(far < 0 ? "–" : Stage.time(race.runs().get(o.bot()).at[far]), rx + rw - 7, y, 0.8F, Look.GREY);
		}
		d.fitted(Minecraft.getInstance().options.keyPlayerList.getTranslatedKeyMessage().getString() + " halten: alle Schritte", rx + 7, 33 + order.size() * 11, 0.7F, rw - 14, Look.GREY);
	}

	/** Every step by its number and name, and when this one got there. */
	private static void steps(Pen d, Session.View s, int[] at, int next, float x, float y) {
		Stage[] way = Stage.values();
		float w = 170;
		box(d, x, y, w, 24 + way.length * 14);
		d.fitted("Die Schritte · " + s.name(), x + 8, y + 6, 0.95F, w - 16, Look.TEXT);
		for (int i = 0; i < way.length; i++) {
			float r = y + 20 + i * 14;
			boolean on = at[i] >= 0;
			if (i == next) d.round(x + 4, r - 1.5F, w - 8, 13, 2, 0xFF3A3213);
			d.right(i + 1 + ".", x + 20, r + 1.5F, 0.85F, on ? Look.GREEN : i == next ? Look.GOLD : Look.GREY);
			d.item(way[i].icon, x + 30, r + 5, 11);
			d.fitted(way[i].title, x + 40, r + 1.5F, 0.85F, 84, on ? Look.GREEN : i == next ? Look.GOLD : Look.GREY);
			d.right(on ? Stage.time(at[i]) : i == next ? "dran" : "–", x + w - 8, r + 1.5F, 0.8F, on ? Look.TEXT : i == next ? Look.GOLD : Look.GREY);
		}
	}

	private static void draw(GuiGraphicsExtractor g) {
		Minecraft client = Minecraft.getInstance();
		if (!hud || client.gui.screen() != null || !Live.busy() || !Order.host() || Live.duel || Live.group == null && !Live.staged()) return;
		Pen d = new Pen(g);
		Session.View v = view();
		if (Live.staged()) {
			staged(d, v, g.guiWidth(), g.guiHeight());
			return;
		}
		var group = Live.group;
		int n = Live.views.size(), out = 0;
		for (Session.View o : Live.views) if (o.dead()) out++;
		ranking(d, g.guiWidth());
		if (!LabScreen.all()) {
			simple(d, v, n);
			return;
		}
		float w = 142, h = v == null ? 47 : v.way() == null ? 86 : 104;
		d.round(6, 6, w, h, 3, 0xD80C1720);
		d.rect(6, 9, 2, h - 6, group.config.color);
		d.fitted(Live.title, 14, 11, 1, w - 14, Look.TEXT);
		d.fitted(group.config.name + " · Generation " + group.last().number, 14, 22, 0.75F, w - 14, Look.GREY);
		float rate = Live.server() == null ? 20 : Live.server().tickRateManager().tickrate();
		d.fitted(n + (n == 1 ? " Bot" : " Bots") + (out > 0 ? ", " + out + " warten" : "") + " · " + String.format(Locale.GERMAN, "%.0f", rate) + " Ticks/s · " + String.format(Locale.GERMAN, "%.1f ms", Live.load), 14, 31, 0.75F, w - 14, Live.load > 1000 / rate ? Look.GOLD : Look.GREY);
		if (v == null) d.fitted(OPEN.getTranslatedKeyMessage().getString() + " Menü   " + WATCH.getTranslatedKeyMessage().getString() + " Bot folgen", 14, 41, 0.75F, w - 14, Look.GREY);
		else {
			d.rect(14, 41, w - 16, 0.5F, Look.EDGE);
			d.fitted(v.name(), 14, 46, 1, w - 14, Look.TEXT);
			d.fitted(v.doing(), 14, 57, 0.8F, w - 14, Look.GREEN);
			d.bar(14, 67, w - 16, 3, v.health(), Look.RED);
			if (v.way() != null) {
				// Its own way to the goal. Gold is what it has left out.
				int far = v.way().lastIndexOf('+');
				float step = (w - 16) / v.way().length();
				for (int i = 0; i < v.way().length(); i++) {
					char c = v.way().charAt(i);
					d.rect(14 + i * step, 75, step - 1, c == '-' ? 1.5F : 3, c == '+' ? Look.GREEN : c == '-' ? Look.GOLD : Look.HOLE);
				}
				int left = (int) v.way().chars().filter(c -> c == '-').count();
				d.fitted((far < 0 ? "Noch kein Schritt" : v.group().config.quest.path.get(far).title) + (left > 0 ? " · " + left + " ausgelassen" : ""), 14, 82, 0.75F, w - 14, Look.GREY);
			}
			d.fitted(LAST.getTranslatedKeyMessage().getString() + " " + NEXT.getTranslatedKeyMessage().getString() + " wechseln   " + WATCH.getTranslatedKeyMessage().getString() + " aufhören", 14, h - 11, 0.75F, w - 14, Look.GREY);
		}
	}
}
