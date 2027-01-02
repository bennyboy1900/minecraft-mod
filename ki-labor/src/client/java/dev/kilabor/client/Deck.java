package dev.kilabor.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.kilabor.mc.Live;
import dev.kilabor.life.Task;
import dev.kilabor.mc.Session;
import dev.kilabor.mc.Watching;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.List;

/**
 * Lies over the game while somebody watches, like the buttons of a video player: who to look at and how
 * fast. Without the mouse it disappears after a moment.
 */
final class Deck extends Table {
	private static final String[] CAMERAS = {"Hinter ihm", "Seine Augen", "Frei"};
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
		boolean shown = calm < 3.5F || my() > high() - 76;
		float up = glide("up", shown ? 1 : 0);
		Follow.staged(d, Follow.view(), (int) wide(), (int) high(), true);
		Follow.news(this, wide(), 78);
		if (up < 0.02F) return;
		float y = high() - 72 * Look.out(up);
		for (int i = 0; i < 18; i++) d.rect(0, y - 18 + i, wide(), 1, Look.alpha(0xFF060B10, i / 18F * 0.85F * up));
		d.rect(0, y, wide(), 76, Look.alpha(0xFF060B10, 0.85F * up));
		live(Live.watching(), y);
	}

	private void live(Watching on, float y) {
		List<Session.View> all = Live.views;
		int n = Math.min(Math.min(all.size(), on.pupils.size()), (int) ((wide() - 20) / 50));
		float x = 14, w = Math.min(120, (wide() - 28 + 4) / Math.max(1, n));
		List<Session.View> order = Live.ranking(all);
		for (int at = 0; at < n; at++) {
			Session.View v = order.get(at);
			int k = v.bot();
			Watching.Pupil p = on.pupils.get(k);
			float bx = x + at * w;
			int far = v.way().lastIndexOf('+');
			boolean run = p.lesson.run;
			float o = spot("bot" + k, bx, y - 1, w - 4, 27, b -> {
				Sound.click();
				Follow.director = false;
				Follow.start(k);
			}, at + 1 + ". Platz: " + v.name(), run ? far < 0 ? "Hat noch keinen Schritt geschafft" : Task.RUN[far].title + " nach " + Follow.time(p.lesson.when[far]) : "Übt „" + p.lesson.task.title + "“, geschafft: " + p.wins + " von " + p.tries, "Shift + Rechtsklick: sein Inventar");
			if (inside(bx, y - 1, w - 4, 27)) tile = k;
			d.round(bx, y - 1, w - 4, 27, 2, Follow.bot() == k ? Look.CHOSEN : Look.mix(Look.ROW, Look.HOVER, o));
			d.item(run ? Task.RUN[Math.max(0, far)].icon : p.lesson.task.icon, bx + 10, y + 12, 13);
			d.fitted(v.name(), bx + 20, y + 3, 0.85F, w - 28, 0xFFFFFFFF);
			d.fitted(run ? Follow.time(p.lesson.bot.age) : p.wins + " von " + p.tries, bx + 20, y + 14, 0.72F, w - 28, Look.GREY);
		}
		float by = y + 31;
		d.fitted("Tempo", x, by + 4, 0.8F, 30, Look.GREY);
		float cw = Math.min(210, wide() * 0.4F);
		chips("fast", RacePage.SPEEDS, x + 30, by, cw, RacePage.chip(), RacePage::pace);
		toggle("auto", "Immer das Spannendste zeigen", x + 40 + cw, by, 150, Follow.director, v -> Follow.director = v, "Die Kamera springt von selbst zu dem Bot, bei dem am meisten los ist.");
		float ry = by + 19;
		camera(x, ry);
		float rx = wide() - 14;
		button("menu", "Menü", rx - 44, ry, 44, 14, () -> LabScreen.show(null), "Esc");
		button("bag", "Inventar", rx - 196, ry, 50, 14, Follow.bot() >= 0, () -> Pockets.show(Follow.bot()), "Was er gerade bei sich hat.", "Geht auch mit Shift + Rechtsklick auf einen Bot im Bild.");
		button("other", "Andere Generation", rx - 142, ry, 94, 14, () -> LabScreen.show(Page.CLASSES), "Zum Vergleich: So haben sie am Anfang gespielt.");
		double rate = Follow.rate();
		if (rate > 21) d.fitted("läuft gerade mit " + Math.round(rate / 20) + "×", x + 166, ry + 4, 0.8F, rx - 204 - x - 166, Look.GREY);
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
		int by = side != 0 ? side : e.key() == InputConstants.KEY_RIGHT ? 1 : e.key() == InputConstants.KEY_LEFT ? -1 : 0;
		if (by == 0) return super.keyPressed(e);
		Follow.director = false;
		Follow.turn(by);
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
