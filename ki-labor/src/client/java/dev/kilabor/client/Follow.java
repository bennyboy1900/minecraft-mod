package dev.kilabor.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.kilabor.mc.KiLabor;
import dev.kilabor.mc.Live;
import dev.kilabor.mc.PlayerDuel;
import dev.kilabor.mc.Session;
import dev.kilabor.life.Academy;
import dev.kilabor.life.Task;
import dev.kilabor.mc.Watching;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Locale;

/** Looks over the shoulder of a bot, and says what is going on. */
public final class Follow {
	private static final KeyMapping.Category KEYS = KeyMapping.Category.register(KiLabor.id("kilabor"));
	static final KeyMapping OPEN = key("open", InputConstants.KEY_K), NEXT = key("next", InputConstants.KEY_PERIOD), LAST = key("last", InputConstants.KEY_COMMA), WATCH = key("watch", InputConstants.KEY_U);

	/** Place in the list of bots, or -1. */
	private static int bot = -1;
	private static int entity = -1, tick;
	private static Shot shot;
	private static CameraType before;
	/** Changes to wherever most is happening on its own. */
	static boolean director = true, regie;
	private static int stay, gone;
	static boolean hud = true;
	/** Set by the world as soon as there is somebody new to follow. */
	static volatile boolean wanted;
	/** Whether the buttons lie over the picture. The game closes every screen on the way into another world, so they come back on their own. */
	static boolean deck;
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

	/** The one in the picture, his name stands in the corner already. */
	private static Entity star;

	/** Whether the camera sits in his head, where nobody wants to see the inside of his face. */
	public static boolean inside(Entity e) {
		return e == star && shot != null && shot.inside;
	}

	public static boolean followed(Entity e) {
		return e == star;
	}

	private static void name(Entity e) {
		if (star == e) return;
		if (star != null) star.setCustomNameVisible(true);
		star = e;
	}

	/** The one they have been looking at before the camera was let go. */
	private static int held;

	/** Lets go of the camera. It stays exactly where it is, and U leads back to the same bot. */
	static void free() {
		held = Math.max(0, bot);
		var camera = Minecraft.getInstance().gameRenderer.mainCamera();
		var at = camera.position();
		float yaw = camera.yRot(), pitch = camera.xRot();
		stop();
		Order.here(p -> p.teleportTo(p.level(), at.x, at.y - p.getEyeHeight(), at.z, java.util.Set.of(), yaw, pitch, true));
	}

	static void stop() {
		Minecraft client = Minecraft.getInstance();
		name(null);
		if (lit && client.player != null) client.player.removeEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION);
		lit = false;
		bot = -1;
		entity = -1;
		shot = null;
		regie = false;
		if (client.player != null) client.setCameraEntity(client.player);
		if (before != null) client.options.setCameraType(before);
		before = null;
	}

	static void turn(int by) {
		int n = Live.views.size();
		if (n > 0) start(Math.floorMod((bot < 0 ? by > 0 ? -1 : 0 : bot) + by, n));
	}

	/** Where most is going on: whoever is furthest, but never for long the same one. */
	private static int exciting() {
		List<Session.View> all = Live.views;
		Watching w = Live.watching();
		if (w == null) return best();
		int best = -1;
		double most = -1;
		for (int i = 0; i < all.size() && i < w.pupils.size(); i++) {
			Session.View v = all.get(i);
			if (v.dead() || v.entity() < 0) continue;
			var l = w.pupils.get(i).lesson;
			double now = (l.run ? l.reached * 2 : 0) + v.progress() + (l.task == Task.FIGHT || l.task == Task.BUILD ? 0.3 : 0);
			// Nobody likes a camera that cannot make up its mind.
			if (i == bot) now += 0.5;
			if (now > most) {
				most = now;
				best = i;
			}
		}
		return best;
	}

	/** Whether the time runs faster than usual in the world on the screen. */
	public static boolean hurries() {
		var server = Live.server();
		return server != null && server.tickRateManager().tickrate() > 21 && Live.busy();
	}

	/** Ticks a second the world really manages. */
	static double rate() {
		if (Live.server() == null) return 20;
		long now = net.minecraft.util.Util.getMillis();
		int ticks = Live.server().getTickCount();
		if (now - rated > 5000 || ticks < counted) {
			rated = now;
			counted = ticks;
		} else if (now - rated > 1500) {
			measured = (ticks - counted) * 1000.0 / (now - rated);
			rated = now;
			counted = ticks;
		}
		return measured;
	}

	private static boolean lit;
	private static long rated;
	private static int counted;
	private static double measured = 20;

	// ------------------------------------------------------------------ what has just happened

	private static String news = "", newsIcon = "";
	private static int newsBot, newsColor;
	private static long newsTime;
	private static Academy.Rise risen;
	private static Watching.News heard;

	/** Notices when somebody reaches something, or when all of them have become better. */
	private static void listen() {
		Watching w = Live.watching();
		if (w == null) return;
		Academy.Rise up = Academy.rise;
		if (up != null && up != risen) {
			risen = up;
			if (System.currentTimeMillis() - up.when() < 5000) {
				tell(up.task().title + ": jetzt " + up.percent() + " % gelernt", up.task().icon, Math.max(0, bot), Look.GOLD);
				Sound.good();
				return;
			}
		}
		Watching.News n = w.news;
		if (n == null || n == heard) return;
		heard = n;
		tell(n.name() + ": " + n.task().title + (w.plan.runs() || w.plan.wild() ? " nach " + time(n.ticks()) : " geschafft"), n.task().icon, n.bot(), Look.GREEN);
	}

	private static void tell(String what, String icon, int who, int color) {
		news = what;
		newsIcon = icon;
		newsBot = who;
		newsColor = color;
		newsTime = net.minecraft.util.Util.getMillis();
	}

	/** Ticks as minutes and seconds. */
	static String time(int ticks) {
		return ticks <= 0 ? "–" : ticks / 1200 + ":" + String.format(Locale.ROOT, "%02d", ticks / 20 % 60);
	}

	/** Says it at the top of the screen for a moment. */
	static void news(Table t, float wide, float y) {
		float age = (net.minecraft.util.Util.getMillis() - newsTime) / 1000F;
		if (age > 6 || !Live.staged()) return;
		Pen d = t.d;
		float in = Look.out(Math.min(age * 4, (6 - age) * 3)), w = d.width(news, 1) + 34, x = (wide - w) / 2;
		y -= 10 * (1 - in);
		float o = t.spot("news", x, y, w, 22, b -> {
			Sound.click();
			director = false;
			start(newsBot);
			wanted = false;
		}, "Klicken, um hinzuschauen");
		d.round(x - 1, y - 1, w + 2, 24, 3, Look.mix(0xFF22364A, newsColor, 0.4F + 0.6F * o));
		d.round(x, y, w, 22, 3, 0xF0101C25);
		d.item(newsIcon, x + 14, y + 11, 15);
		d.text(news, x + 26, y + 7.5F, 1, newsColor);
	}

	/** Whoever is in first place. */
	private static int best() {
		List<Session.View> all = Live.views;
		int best = -1;
		for (int i = 0; i < all.size(); i++) if (!all.get(i).dead() && (best < 0 || all.get(i).points() > all.get(best).points())) best = i;
		return best;
	}

	/** Before the game itself looks at the mouse: a right click while sneaking shows what the bot in front of the player carries. */
	static void early(Minecraft client) {
		if (client.player == null || client.gui.screen() != null || !Order.host() || Live.duel || Live.views.isEmpty()) return;
		// Flying around, Shift goes down and away from him. There the click alone is enough.
		if (bot >= 0 && !client.options.keyShift.isDown()) return;
		int at = bot >= 0 && !Live.staged() ? bot : Pockets.under(client, 0.5F, 0.5F);
		if (at < 0 || !client.options.keyUse.consumeClick() && !client.options.keyUse.isDown()) return;
		while (client.options.keyUse.consumeClick()) ;
		client.options.keyUse.setDown(false);
		Pockets.show(at);
	}

	private static final ResourceKey<Level> LOBBY = ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("lockout", "stage"));

	/** Whether this is a world of Rambazamba, as the host or as a guest. The lab has nothing to do with it, so its keys do nothing there. */
	private static boolean foreign(Minecraft client) {
		return client.getConnection() != null && client.getConnection().levels().contains(LOBBY);
	}

	static void tick(Minecraft client) {
		if (foreign(client)) for (KeyMapping k : new KeyMapping[]{OPEN, NEXT, LAST, WATCH}) while (k.consumeClick()) ;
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
		while (NEXT.consumeClick()) turn(1);
		while (LAST.consumeClick()) turn(-1);
		while (WATCH.consumeClick()) {
			if (bot >= 0) free();
			else if (best() >= 0) {
				start(Live.staged() && held < Live.views.size() ? held : best());
				if (Live.staged()) Deck.show();
			}
		}
		if (!Order.host() || Live.duel || Live.views.isEmpty()) {
			if (bot >= 0 || before != null) stop();
			return;
		}
		listen();
		if (wanted) {
			wanted = false;
			start(Math.max(0, Live.staged() ? exciting() : best()));
			deck = Live.staged();
		}
		if (deck && client.gui.screen() == null && Live.staged() && bot >= 0) Deck.show();
		if ((Live.staged() ? director : regie) && ++stay > (Live.staged() ? 100 : 160)) {
			int b = Live.staged() ? exciting() : best();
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
			name(e);
			if (e.isCustomNameVisible()) e.setCustomNameVisible(false);
			// Half of it happens in caves and at night. Nobody wants to look at a black screen.
			if (Live.staged() && !client.player.hasEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION)) {
				client.player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.NIGHT_VISION, -1, 0, false, false, false));
				lit = true;
			}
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
		String doing = v.dead() ? "Gestorben, gleich geht es von vorn los" : cap(v.doing());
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

	private static String cap(String s) {
		return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	private static void box(Pen d, float x, float y, float w, float h) {
		d.round(x, y, w, h, 3, 0xD80C1720);
	}

	/** Those who learn: who that is, what he does, how far he is, and how the others are doing. */
	static void staged(Pen d, Session.View v, int wide, int high, boolean deck) {
		String menu = OPEN.getTranslatedKeyMessage().getString() + " Menü", watch = WATCH.getTranslatedKeyMessage().getString(), sides = LAST.getTranslatedKeyMessage().getString() + " " + NEXT.getTranslatedKeyMessage().getString();
		Watching on = Live.watching();
		List<Session.View> all = Live.views;
		if (on == null || all.isEmpty() || all.size() > on.pupils.size()) return;
		Session.View s = v == null ? all.get(held < all.size() ? held : 0) : v;
		Watching.Pupil me = on.pupils.get(s.bot());
		boolean run = me.lesson.run;
		Task task = me.lesson.task;
		float w = 196;
		box(d, 6, 6, w, deck ? 67 : 76);
		float name = Math.min(70, d.width(s.name(), 1.25F));
		d.fitted(s.name(), 13, 12, 1.25F, 70, Look.TEXT);
		if (me.brain != null) d.fitted("Gen. " + me.brain.generation(), 18 + name, 14, 0.8F, w - 66 - 20 - name, Look.GOLD);
		d.item("golden_apple", w - 62, 16, 9);
		d.bar(w - 54, 14, 52, 4, s.health(), Look.RED);
		d.fitted(s.doing(), 13, 27, 1, w - 14, s.dead() ? Look.GOLD : Look.GREEN);
		if (run) {
			int next = steps(d, me, 13, 40, (w - 14) / Task.RUN.length, 20);
			int last = s.way().lastIndexOf('+');
			d.fitted(next < 0 ? "Alles geschafft in " + time(me.lesson.when[Task.RUN.length - 1]) : (last < 0 ? "" : Task.RUN[last].title + " nach " + time(me.lesson.when[last]) + " · ") + "Ziel: " + task.words, 13, 64, 0.85F, w - 14, Look.TEXT);
		} else {
			d.round(12, 40, 21, 20, 2, Look.HOLE);
			d.item(task.icon, 22.5F, 50, 14);
			d.fitted("Übung: " + task.title, 38, 41, 0.95F, w - 40, Look.TEXT);
			d.bar(38, 53, w - 40, 4, s.progress(), Look.GREEN);
			d.fitted(me.tries == 0 ? "Sein erster Versuch" : "Geschafft: " + me.wins + " von " + me.tries + " Versuchen", 13, 64, 0.85F, w - 14, Look.TEXT);
		}
		if (!deck) d.fitted((v == null ? watch + " zurück zum Bot" : watch + " Kamera lösen") + (v == null ? " · Rechtsklick auf einen Bot: Inventar" : all.size() > 1 ? " · " + sides + " anderer Bot" : "") + " · " + menu, 13, 73, 0.75F, w - 14, Look.GREY);
		float rw = 128, rx = wide - rw - 6;
		List<Session.View> order = Live.ranking(all), whole = order;
		int fit = deck ? 7 : 10;
		if (order.size() > fit) {
			// The first ones, and the one that is being watched.
			order = new java.util.ArrayList<>(whole.subList(0, fit - 1));
			order.add(v == null || order.contains(v) ? whole.get(fit - 1) : v);
		}
		boolean runs = on.plan.runs() || on.plan.wild();
		if (run && Minecraft.getInstance().options.keyPlayerList.isDown()) steps(d, me, rx - 176, 6);
		box(d, rx, 6, rw, (deck || !runs ? 29 : 38) + order.size() * 11);
		d.fitted(on.title(), rx + 7, 11, 0.85F, rw - 14, Look.TEXT);
		d.fitted(Academy.running() ? "Lernt im Hintergrund weiter: Gen. " + Academy.generation() : "Das Training ist pausiert", rx + 7, 20.5F, 0.75F, rw - 14, Academy.running() ? Look.GREEN : Look.GREY);
		for (int i = 0; i < order.size(); i++) {
			Session.View o = order.get(i);
			Watching.Pupil p = on.pupils.get(o.bot());
			float y = 31 + i * 11;
			int rank = i < fit - 1 ? i + 1 : whole.indexOf(o) + 1;
			d.text(rank + ".", rx + 7, y, rank > 99 ? 0.6F : rank > 9 ? 0.7F : 0.85F, i == 0 && o.points() > 0 ? Look.GOLD : Look.GREY);
			d.fitted(o.name(), rx + 18, y, 0.85F, 48, v != null && o.bot() == v.bot() ? Look.GREEN : Look.TEXT);
			if (p.lesson.run) {
				int far = o.way().lastIndexOf('+');
				if (far >= 0) d.item(Task.RUN[far].icon, rx + 74, y + 3.5F, 9);
				d.right(far < 0 ? "–" : time(p.lesson.when[far]), rx + rw - 7, y, 0.8F, Look.GREY);
			} else {
				d.item(p.lesson.task.icon, rx + 74, y + 3.5F, 9);
				d.right(p.wins + " von " + p.tries, rx + rw - 7, y, 0.8F, Look.GREY);
			}
		}
		if (!deck && runs) d.fitted(Minecraft.getInstance().options.keyPlayerList.getTranslatedKeyMessage().getString() + " halten: alle Schritte", rx + 7, 33 + order.size() * 11, 0.7F, rw - 14, Look.GREY);
	}

	/** The whole way as a row of pictures. @return the step he is at, or -1 if he has done them all */
	private static int steps(Pen d, Watching.Pupil p, float x, float y, float step, float h) {
		int next = -1;
		for (int i = 0; i < Task.RUN.length; i++) {
			boolean on = p.lesson.when[i] > 0;
			if (!on && next < 0) next = i;
			float at = x + i * step;
			if (i == next) d.round(at - 1, y, step, h, 2, Look.GOLD);
			d.round(at, y + 1, step - 2, h - 2, 2, on ? 0xFF1F6A3A : Look.HOLE);
			d.item(Task.RUN[i].icon, at + (step - 2) / 2, y + h / 2, 13);
			if (!on && i != next) d.round(at, y + 1, step - 2, h - 2, 2, 0x900B141B);
		}
		return next;
	}

	/** Every step by its number and name, and when this one got there. */
	private static void steps(Pen d, Watching.Pupil p, float x, float y) {
		float w = 170;
		box(d, x, y, w, 24 + Task.RUN.length * 14);
		d.fitted("Die Schritte · " + p.name, x + 8, y + 6, 0.95F, w - 16, Look.TEXT);
		for (int i = 0; i < Task.RUN.length; i++) {
			float r = y + 20 + i * 14;
			int at = p.lesson.when[i];
			boolean on = at > 0, next = !on && i == p.lesson.task.step;
			if (next) d.round(x + 4, r - 1.5F, w - 8, 13, 2, 0xFF3A3213);
			d.right(i + 1 + ".", x + 20, r + 1.5F, 0.85F, on ? Look.GREEN : next ? Look.GOLD : Look.GREY);
			d.item(Task.RUN[i].icon, x + 30, r + 5, 11);
			d.fitted(Task.RUN[i].title, x + 40, r + 1.5F, 0.85F, 84, on ? Look.GREEN : next ? Look.GOLD : Look.GREY);
			d.right(on ? time(at) : next ? "dran" : "–", x + w - 8, r + 1.5F, 0.8F, on ? Look.TEXT : next ? Look.GOLD : Look.GREY);
		}
	}

	private static void draw(GuiGraphicsExtractor g) {
		Minecraft client = Minecraft.getInstance();
		if (!hud || client.gui.screen() != null || !Live.busy() || !Order.host() || Live.duel || Live.group == null && !Live.staged()) return;
		Pen d = new Pen(g);
		Session.View v = view();
		if (Live.staged()) {
			staged(d, v, g.guiWidth(), g.guiHeight(), false);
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
