package dev.kilabor.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.kilabor.mc.KiLabor;
import dev.kilabor.mc.Live;
import dev.kilabor.mc.PlayerDuel;
import dev.kilabor.mc.Session;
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
	private static CameraType before;
	/** Changes to wherever most is happening on its own. */
	static boolean director;
	private static int stay, gone;
	static boolean hud = true;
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
			client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		}
	}

	static void stop() {
		Minecraft client = Minecraft.getInstance();
		bot = -1;
		entity = -1;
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
		while (OPEN.consumeClick()) if (client.gui.screen() == null) client.gui.setScreen(new LabScreen());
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
			if (bot >= 0) stop();
			else if (best() >= 0) start(best());
		}
		if (!Order.host() || Live.duel || Live.views.isEmpty()) {
			if (bot >= 0 || before != null) stop();
			return;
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
		if (gone > 50 && best() >= 0) {
			start(best());
			gone = 0;
			return;
		}
		if (v.entity() >= 0 && (v.entity() != entity || client.getCameraEntity() == null || client.getCameraEntity().isRemoved() || client.getCameraEntity() == client.player)) {
			Entity e = client.level.getEntity(v.entity());
			if (e != null) {
				client.setCameraEntity(e);
				entity = v.entity();
			}
		}
		if (++tick % 10 == 0) Order.here(p -> Live.keep(p, v));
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
				String kit = (i == 0 ? a.setup.kit() : a.setup.versus().kit()).title, name = Live.views.get(i).name();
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

	private static void draw(GuiGraphicsExtractor g) {
		Minecraft client = Minecraft.getInstance();
		if (!hud || client.gui.screen() != null || !Live.busy() || !Order.host() || Live.duel || Live.group == null) return;
		Pen d = new Pen(g);
		Session.View v = view();
		var group = Live.group;
		int n = Live.views.size(), out = 0;
		for (Session.View o : Live.views) if (o.dead()) out++;
		ranking(d, g.guiWidth());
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
