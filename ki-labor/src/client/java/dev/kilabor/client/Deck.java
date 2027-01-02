package dev.kilabor.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.kilabor.mc.Live;
import dev.kilabor.mc.Session;
import dev.kilabor.play.Replay;
import dev.kilabor.play.Run;
import dev.kilabor.play.RunSession;
import dev.kilabor.play.School;
import dev.kilabor.play.Stage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.List;

/**
 * Lies over the game while somebody watches, like the buttons of a video player: who to look at, how fast, and for a
 * recording the timeline with all of its chapters. Without the mouse it disappears after a moment.
 */
final class Deck extends Table {
	private static final float[] SPEED = {0.25F, 0.5F, 1, 2, 4, 8};
	private static final String[] SPEEDS = {"¼×", "½×", "1×", "2×", "4×", "8×"};
	private static final String[] CAMERAS = {"Hinter ihm", "Seine Augen", "Frei"};
	/** Ticks that one press of an arrow key is worth. */
	private static final int JUMP = 200;
	/** The bot whose card the mouse is on, or -1. */
	private int tile = -1;
	private float calm, lastX = -1, lastY = -1;

	Deck() {
		super("Zuschauen");
	}

	static void show() {
		Follow.deck = true;
		var client = net.minecraft.client.Minecraft.getInstance();
		if (!(client.gui.screen() instanceof Deck)) client.gui.setScreen(new Deck());
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
	}

	@Override
	void paint() {
		// Never so large that the picture is hidden, never so small that one cannot read it.
		scale = Math.clamp(Math.min(width / 480F, height / 270F), 0.6F, 1.5F);
		left = top = 0;
		d.at(0, 0, scale, () -> {
			table();
			message(wide(), high() - 60);
		});
	}

	private float wide() {
		return width / scale;
	}

	private float high() {
		return height / scale;
	}

	@Override
	void table() {
		if (!Order.host() || !Live.staged()) {
			onClose();
			return;
		}
		tile = -1;
		calm = mx() != lastX || my() != lastY || drags() ? 0 : calm + frame;
		lastX = mx();
		lastY = my();
		Replay film = Live.replay();
		boolean shown = calm < 3.5F || film != null && film.paused || my() > high() - 76;
		float up = glide("up", shown ? 1 : 0);
		Follow.staged(d, Follow.view(), (int) wide(), (int) high(), true);
		Follow.news(this, wide(), 12);
		if (up < 0.02F) return;
		float y = high() - 72 * Look.out(up);
		for (int i = 0; i < 18; i++) d.rect(0, y - 18 + i, wide(), 1, Look.alpha(0xFF060B10, i / 18F * 0.85F * up));
		d.rect(0, y, wide(), 76, Look.alpha(0xFF060B10, 0.85F * up));
		if (film != null && Follow.loading) d.fittedCentered("Die Stelle wird geladen …", wide() / 2, high() / 2 - 20, 1.1F, 200, Look.TEXT);
		if (film != null) film(film, y);
		else if (Live.race() != null) live(Live.race(), y);
	}

	// ------------------------------------------------------------------ a recording

	private void film(Replay r, float y) {
		float x = 14, w = wide() - 28, length = Math.max(1, r.length());
		Stage[] way = Stage.values();
		// The line itself, every part of the way in its own piece of it.
		float ly = y + 20;
		boolean on = inside(x - 4, ly - 6, w + 8, 16);
		float o = spot("line", x - 4, ly - 6, w + 8, 16, b -> {
			r.jump((int) (length * Math.clamp((mx() - x) / w, 0, 1)));
			drag("line");
		});
		if (drags("line")) {
			int to = (int) (length * Math.clamp((mx() - x) / w, 0, 1));
			if (Math.abs(to - r.now()) > 10) r.jump(to);
			o = 1;
		}
		float fat = 3 + 2 * o, now = glide("now", r.now() / length);
		if (Math.abs(now - r.now() / length) > 0.02F) now = r.now() / length;
		int from = 0;
		for (int i = 0; i <= way.length; i++) {
			int to = i == way.length ? r.length() : r.run.mark[i];
			if (to < 0 || to < from) continue;
			float a = x + w * from / length, b = x + w * to / length;
			if (b - a > 1.5F) {
				d.rect(a + 0.5F, ly + 2 - fat / 2, b - a - 1, fat, 0xFF32444F);
				float done = Math.clamp(x + w * now, a + 0.5F, b - 0.5F);
				d.rect(a + 0.5F, ly + 2 - fat / 2, done - a - 0.5F, fat, Look.GREEN);
			}
			from = to;
		}
		d.dot(x + w * now, ly + 2, 3.2F + o, 0xFFFFFFFF);
		// Chapters. They may not lie on top of each other, so a crowded one moves aside.
		float last = -99;
		for (Stage s : way) {
			int mark = r.run.mark[s.ordinal()];
			if (mark < 0 || mark > r.length()) continue;
			float at = x + w * mark / length, ix = Math.clamp(Math.max(at, last + 17), x + 7, x + w - 7);
			last = ix;
			boolean past = r.now() >= mark;
			float h = spot("go" + s, ix - 8, y, 16, 15, b -> {
				Sound.click();
				r.jump(Replay.before(mark));
				r.paused = false;
			}, s.title, "nach " + Stage.time(r.run.at[s.ordinal()]), "Klick springt 15 Sekunden davor");
			d.round(ix - 7.5F - h, y + 0.5F - h, 15 + 2 * h, 14 + 2 * h, 2, past ? 0xFF1F6A3A : Look.mix(0xFF22333F, Look.HOVER, h));
			d.item(s.icon, ix, y + 7.5F, 11 + 2 * h);
		}
		if (on && !drags("line")) {
			int t = (int) (length * Math.clamp((mx() - x) / w, 0, 1));
			tip(Stage.time(t), part(r, t));
		}
		float by = y + 34;
		d.text(Stage.time(r.now()), x, by + 5, 1.1F, Look.TEXT);
		d.text("/ " + Stage.time(r.length()), x + d.width(Stage.time(r.now()), 1.1F) + 4, by + 6, 0.85F, Look.GREY);
		float cx = wide() / 2;
		button("prev", "Kapitel", cx - 117, by, 46, 18, () -> r.step(-1), "Ein Kapitel zurück (Taste " + Follow.LAST.getTranslatedKeyMessage().getString() + ")");
		button("back", "−10 s", cx - 68, by, 34, 18, () -> r.jump(r.now() - JUMP), "Pfeiltaste links");
		big("play", r.paused ? "Weiter" : "Pause", cx - 30, by - 1, 60, 20, true, Look.GREEN, () -> toggle(r), "Leertaste");
		button("fore", "+10 s", cx + 34, by, 34, 18, () -> r.jump(r.now() + JUMP), "Pfeiltaste rechts");
		button("next", "Kapitel", cx + 71, by, 46, 18, () -> r.step(1), "Zum nächsten Kapitel (Taste " + Follow.NEXT.getTranslatedKeyMessage().getString() + ")");
		int k = 2;
		for (int i = 0; i < SPEED.length; i++) if (Math.abs(SPEED[i] - r.speed) < 0.01F) k = i;
		chips("speed", SPEEDS, cx + 126, by + 2, Math.min(132, wide() - cx - 140), k, i -> r.speed = SPEED[i]);
		float ry = by + 22;
		camera(x, ry);
		d.fitted(r.run.title() + " · gerade: " + part(r, r.now()), x + 168, ry + 4, 0.8F, wide() - 14 - x - 168 - (Live.race() == null ? 52 : 142), Look.GREY);
		float rx = wide() - 14;
		button("menu", "Menü", rx - 44, ry, 44, 14, () -> LabScreen.show(null), "Esc");
		if (Live.race() != null) button("live", "Zurück zum Training", rx - 134, ry, 86, 14, Deck::live, "Das Training läuft die ganze Zeit weiter.");
	}

	/** What somebody is on his way to at that moment. */
	private static String part(Replay r, int tick) {
		for (Stage s : Stage.values()) if (r.run.mark[s.ordinal()] > tick) return "auf dem Weg zu „" + s.title + "“";
		return r.run.won() ? "geschafft" : "danach";
	}

	private static void toggle(Replay r) {
		if (r.paused || r.now() < r.length() - 1) r.paused = !r.paused;
		else {
			r.jump(0);
			r.paused = false;
		}
	}

	/** Leaves the recording. */
	static void live() {
		Follow.stop();
		Order.here(Live::leave);
		if (Live.race() != null) Follow.wanted = true;
	}

	// ------------------------------------------------------------------ the training

	private void live(RunSession race, float y) {
		List<Session.View> all = Live.views;
		List<Run> runs = race.runs();
		int n = Math.min(Math.min(all.size(), runs.size()), (int) ((wide() - 20) / 50));
		float x = 14, w = Math.min(120, (wide() - 28 + 4) / Math.max(1, n));
		List<Integer> order = best(all, runs);
		for (int at = 0; at < n; at++) {
			int i = order.get(at), k = i;
			Session.View v = all.get(i);
			Run r = runs.get(i);
			float bx = x + at * w;
			boolean me = Follow.bot() == i;
			float o = spot("bot" + i, bx, y - 1, w - 4, 27, b -> {
				Sound.click();
				Follow.director = false;
				Follow.start(k);
			}, at + 1 + ". Platz: " + r.name + (race.worlds() > 1 ? " in Welt " + race.world(i) : "") + ", seit " + Stage.time(r.ticks) + " unterwegs", r.drill == null ? "Spielt von Anfang an bis zum Drachen" : "Übt nur die Etappe „" + r.drill.title + "“", "Shift + Rechtsklick: sein Inventar");
			if (inside(bx, y - 1, w - 4, 27)) tile = i;
			d.round(bx, y - 1, w - 4, 27, 2, me ? Look.CHOSEN : Look.mix(Look.ROW, Look.HOVER, o));
			int far = v.way().lastIndexOf('+');
			d.item(r.drill != null ? r.drill.to.icon : far < 0 ? "oak_log" : Stage.values()[far].icon, bx + 10, y + 12, 13);
			d.fitted(r.name, bx + 20, y + 3, 0.85F, w - 28, 0xFFFFFFFF);
			d.fitted(r.drill != null ? "übt " + r.drill.title : Stage.time(r.ticks), bx + 20, y + 14, 0.72F, w - 28, r.drill != null ? Look.GOLD : Look.GREY);
		}
		float by = y + 31;
		d.fitted("Tempo", x, by + 4, 0.8F, 30, Look.GREY);
		float cw = Math.min(210, wide() * 0.4F);
		chips("fast", RacePage.SPEEDS, x + 30, by, cw, RacePage.chip(), i -> RacePage.pace(i));
		toggle("auto", "Immer das Spannendste zeigen", x + 40 + cw, by, 150, Follow.director, v -> Follow.director = v, "Die Kamera springt von selbst zu dem Bot, bei dem am meisten los ist.");
		float ry = by + 19;
		camera(x, ry);
		float rx = wide() - 14;
		button("menu", "Menü", rx - 44, ry, 44, 14, () -> LabScreen.show(null), "Esc");
		Run best = School.watchable();
		button("bag", "Inventar", rx - 196, ry, 50, 14, Follow.bot() >= 0, () -> Pockets.show(Follow.bot()), "Was er gerade bei sich hat.", "Geht auch mit Shift + Rechtsklick auf einen Bot im Bild.");
		button("best", best == null ? "Noch kein Lauf fertig" : "Besten Lauf ansehen", rx - 142, ry, 94, 14, best != null, () -> RacePage.watch(best, null), best == null ? "Sobald der erste Bot seinen Lauf beendet hat, kannst du ihn hier ansehen." : best.title() + ": " + RacePage.line(best), best == null ? "" : "Das Training läuft im Hintergrund weiter.");
		double rate = Follow.rate();
		if (rate > 21) d.fitted("läuft gerade mit " + Math.round(rate / 20) + "×", x + 166, ry + 4, 0.8F, rx - 204 - x - 166, Look.GREY);
	}

	/** Whoever is furthest comes first, and with the same distance whoever was faster. Those who only practise come last. */
	private static List<Integer> best(List<Session.View> all, List<Run> runs) {
		List<Integer> order = new java.util.ArrayList<>();
		for (int i = 0; i < Math.min(all.size(), runs.size()); i++) order.add(i);
		order.sort(java.util.Comparator.comparing((Integer i) -> runs.get(i).drill != null).thenComparing(i -> -runs.get(i).score()));
		return order;
	}

	private void camera(float x, float y) {
		chips("eye", CAMERAS, x, y, 156, Follow.bot() < 0 ? 2 : Shot.eyes ? 1 : 0, i -> {
			if (i == 2) {
				Follow.deck = false;
				Follow.free();
				minecraft.gui.setScreen(null);
				return;
			}
			Shot.eyes = i == 1;
			if (Follow.bot() < 0) Follow.wanted = true;
		});
	}

	// ------------------------------------------------------------------ hands

	@Override
	public boolean keyPressed(KeyEvent e) {
		Replay r = Live.replay();
		calm = 0;
		if (Follow.OPEN.matches(e) || e.key() == InputConstants.KEY_ESCAPE) {
			LabScreen.show(null);
			return true;
		}
		if (Follow.WATCH.matches(e)) {
			Follow.deck = false;
			Follow.free();
			minecraft.gui.setScreen(null);
			return true;
		}
		int side = Follow.NEXT.matches(e) ? 1 : Follow.LAST.matches(e) ? -1 : 0;
		if (r == null) {
			int by = side != 0 ? side : e.key() == InputConstants.KEY_RIGHT ? 1 : e.key() == InputConstants.KEY_LEFT ? -1 : 0;
			if (by == 0) return super.keyPressed(e);
			Follow.director = false;
			Follow.turn(by);
			return true;
		}
		if (side != 0) r.step(side);
		else if (e.key() == InputConstants.KEY_SPACE) toggle(r);
		else if (e.key() == InputConstants.KEY_RIGHT) r.jump(r.now() + JUMP);
		else if (e.key() == InputConstants.KEY_LEFT) r.jump(r.now() - JUMP);
		else return super.keyPressed(e);
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		if (e.isRightMouse() && (e.hasShiftDown() || minecraft.hasShiftDown())) {
			int at = my() > high() - 76 ? tile : Pockets.under(minecraft, (float) (e.x() / width), (float) (e.y() / height));
			if (at >= 0) Pockets.show(at);
			else say("Da steht kein Bot", Look.GREY);
			return true;
		}
		return super.mouseClicked(e, twice);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (d == null || drags() || my() > high() - 74 || minecraft.player == null) return super.mouseDragged(e, dx, dy);
		// Takes the camera around him, like looking around in the game.
		minecraft.player.turn(-dx * 3, -dy * 3);
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		Shot.zoom = (float) Math.clamp(Shot.zoom - dy * 0.8, 2.5, 16);
		return true;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(null);
	}
}
