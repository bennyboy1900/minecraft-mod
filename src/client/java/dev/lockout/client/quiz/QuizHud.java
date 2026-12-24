package dev.lockout.client.quiz;

import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.quiz.QuizText;
import dev.lockout.quiz.Tags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/** What is written on the glass: subtitles, the nine keys, and the numbers of whoever plays in the hall. */
public final class QuizHud {
	private record Pop(Component text, int color, long since) {
	}

	private static final int BACK = 0xE6101630, EDGE = 0xFF33427A;
	private static final List<Pop> POPS = new ArrayList<>();
	private static Component said = Component.empty();
	private static float saidAt = -1000;
	private static int saidTicks;
	private static int[] poll = {};
	private static float pollAt;

	private QuizHud() {
	}

	static void clear() {
		POPS.clear();
		saidTicks = 0;
		poll = new int[0];
		QuizCamera.clear();
		QuizSound.clear();
	}

	static void say(CompoundTag tag) {
		said = QuizText.of(tag.getStringOr("text", ""));
		saidTicks = tag.getIntOr("ticks", 60);
		saidAt = QuizView.now();
		QuizSound.say(tag.getStringOr("voice", ""));
	}

	/** Whether the host opens his mouth right now. */
	static boolean speaking() {
		return QuizView.now() - saidAt < saidTicks - 4 || dev.lockout.client.tutorial.TutorialClient.speaking();
	}

	static void pop(CompoundTag tag) {
		POPS.add(new Pop(QuizText.of(tag.getStringOr("text", "")), 0xFF000000 | tag.getIntOr("color", 0xFFC83D), net.minecraft.util.Util.getMillis()));
	}

	static void poll(int[] shares) {
		poll = shares;
		pollAt = QuizView.now();
	}

	public static void draw(GuiGraphicsExtractor g) {
		if (!QuizView.active()) return;
		Draw d = new Draw(g);
		float bottom = d.height() - 6;
		if (QuizView.playing()) {
			play(d);
			bottom = d.height() - 66;
		} else {
			bottom = keys(d, bottom);
			if (QuizCamera.inHall()) hall(d);
			else if (dev.lockout.client.CameraRig.shot() == null) corner(d);
		}
		float top = QuizView.playing() ? 0 : question(d);
		subtitles(d, bottom, top);
		pops(d);
	}

	private static Component tr(String key, Object... args) {
		return Component.translatable("lockout.quiz." + key, args);
	}

	// ---- subtitles

	/** Whenever somebody may answer while the big screen is out of the picture, the question comes along. @return its lower edge */
	private static float question(Draw d) {
		boolean screen = QuizView.data().getCompoundOrEmpty("cam").getStringOr("shot", "own").equals("screen") && !QuizCamera.own();
		String text = QuizView.card().getStringOr("text", QuizView.type().equals("lab") ? QuizView.card().getStringOr("title", "") : "");
		if (screen || text.isEmpty() || QuizInput.kind().isEmpty() || QuizInput.kind().equals("BID")) return 0;
		var lines = d.font.split(QuizText.of(text), (int) Math.min(d.width() - 200, 300));
		float w = 0, h = lines.size() * 10 + 9;
		for (var line : lines) w = Math.max(w, d.font.width(line) + 20);
		float x = d.width() / 2F - w / 2;
		d.rect(x, 4, w, h, BACK);
		d.rect(x, 4, w, 1.5F, Style.GOLD);
		for (int i = 0; i < lines.size(); i++) d.g.text(d.font, lines.get(i), (int) (x + w / 2 - d.font.width(lines.get(i)) / 2F), 10 + i * 10, Style.WARM, true);
		return h + 2;
	}

	private static void subtitles(Draw d, float bottom, float top) {
		float t = QuizView.now() - saidAt;
		if (t > saidTicks + 6 || t < 0) return;
		float a = Math.clamp(t / 4, 0, 1) * Math.clamp((saidTicks + 6 - t) / 6, 0, 1);
		if (a < 0.05F) return;
		float width = Math.min(d.width() - 40, 330), size = 1;
		var lines = d.font.split(said, (int) (width - 16));
		// Whoever has to answer needs to see the whole screen, so then the words move to the top.
		boolean busy = !QuizInput.kind().isEmpty();
		float h = 8 + lines.size() * 10 + 9, y = QuizView.playing() ? 58 : busy ? 4 + top : bottom - h - 4, x = d.width() / 2F;
		float w = 24;
		for (var line : lines) w = Math.max(w, d.font.width(line) + 20);
		w = Math.max(w, 90);
		d.rect(x - w / 2, y, w, h, Style.alpha(0xD80B1022, a));
		d.rect(x - w / 2, y, 2, h, Style.alpha(Style.GOLD, a));
		d.text(Component.literal("Rainer Zufall"), x - w / 2 + 8, y + 4, 0.75F, Style.alpha(Style.GOLD, a));
		for (int i = 0; i < lines.size(); i++) d.g.text(d.font, lines.get(i), (int) (x - w / 2 + 8), (int) (y + 13 + i * 10 * size), Style.alpha(Style.WARM, a), true);
	}

	// ---- keys

	private static float keys(Draw d, float bottom) {
		String kind = QuizInput.kind();
		CompoundTag ask = QuizView.ask();
		switch (kind) {
			case "CHOICE", "MULTI", "ORDER" -> {
				return options(d, bottom, kind, ask);
			}
			case "NUMBER" -> {
				return number(d, bottom, ask);
			}
			case "BUZZ" -> {
				float w = 170, h = 26, x = d.width() / 2F - w / 2, y = bottom - h;
				float beat = 0.5F + 0.5F * Mth.sin(QuizView.now() * 0.3F);
				d.rect(x, y, w, h, Style.mix(0xFFB01818, 0xFFFF4A3A, beat));
				d.frame(x, y, w, h, 0xFFFFD0C0);
				d.fittedCentered(tr("buzz", Minecraft.getInstance().options.keyAttack.getTranslatedKeyMessage()), x + w / 2, y + 9, 1.1F, w - 12, 0xFFFFFFFF);
				return y;
			}
			case "BID" -> {
				return bid(d, bottom);
			}
			default -> {
				if (!QuizCamera.watching()) return bottom;
				d.centered(tr("camera"), d.width() / 2F, bottom - 9, 0.85F, Style.MUTED);
				return bottom - 12;
			}
		}
	}

	private static void chip(Draw d, int key, float x, float y, float h, int color) {
		d.rect(x, y, 12, h, color);
		Component name = Minecraft.getInstance().options.keyHotbarSlots[key].getTranslatedKeyMessage();
		d.fittedCentered(name, x + 6.5F, y + h / 2 - 4, 1, 11, 0xFF10152A);
	}

	private static float options(Draw d, float bottom, String kind, CompoundTag ask) {
		List<String> labels = Tags.strings(ask, "labels");
		int n = labels.size();
		if (n == 0) return bottom;
		int removed = ask.getIntOr("removed", 0), given = kind.equals("CHOICE") && ask.contains("value") ? ask.getIntOr("value", -1) : -1;
		boolean blocked = ask.getIntOr("blocked", 0) > QuizView.now(), colors = labels.equals(List.of("Rot", "Blau", "Grün", "Gelb"));
		boolean jokers = kind.equals("CHOICE") && (ask.getIntOr("jokers", 0) & 8) != 0;
		float room = d.width() - 24 - (jokers ? 86 : 0), w = Math.min(n > 6 ? 40 : 128, (room - 4 * (n - 1)) / n), h = 22, y = bottom - h;
		float x0 = (d.width() - (jokers ? 86 : 0)) / 2F - (n * w + 4 * (n - 1)) / 2;
		for (int i = 0; i < n; i++) {
			float x = x0 + i * (w + 4);
			boolean gone = (removed >> i & 1) == 1, mine = given == i || kind.equals("MULTI") && (QuizInput.bits() >> i & 1) == 1;
			int place = QuizInput.order().indexOf(i);
			boolean on = mine || kind.equals("ORDER") && place >= 0;
			int key = colors ? QuizScreen.PAINT[i] : QuizScreen.KEYS[i % QuizScreen.KEYS.length];
			d.rect(x, y - (on ? 3 : 0), w, h, on ? 0xFF2C4A9A : BACK);
			d.frame(x, y - (on ? 3 : 0), w, h, on ? 0xFFFFFFFF : EDGE);
			chip(d, i, x + 1, y + 1 - (on ? 3 : 0), h - 2, gone || blocked ? 0xFF4A5066 : key);
			if (!gone && !(n > 6 && labels.get(i).equals(Integer.toString(i + 1)))) d.fitted(QuizText.of(labels.get(i)), x + 17, y + 7 - (on ? 3 : 0), 1, w - 21, blocked ? Style.MUTED : Style.WARM);
			if (kind.equals("ORDER") && place >= 0) {
				d.rect(x + w - 14, y - 11, 14, 12, Style.GOLD);
				d.centered(Component.literal((place + 1) + "."), x + w - 7, y - 9, 1, 0xFF10152A);
			}
			if (poll.length == n && QuizView.now() - pollAt < 20 * 12 && kind.equals("CHOICE")) {
				float bar = 26 * poll[i] / 100F;
				d.rect(x + w / 2 - 10, y - 14 - bar, 20, bar, key);
				d.centered(Component.literal(poll[i] + " %"), x + w / 2, y - 12, 0.9F, Style.WARM);
			}
		}
		if (jokers) for (int i = 0; i < 3; i++) {
			float x = d.width() - 90 + i * 28;
			boolean left = (ask.getIntOr("jokers", 0) >> i & 1) == 1 && given < 0, active = i == 2 && ask.getBooleanOr("doubled", false);
			d.rect(x, y, 26, h, active ? 0xFF6A4FC0 : left ? BACK : 0x80101630);
			d.frame(x, y, 26, h, active ? 0xFFFFFFFF : left ? 0xFFB07CFF : EDGE);
			d.centered(tr("joker." + i), x + 13, y + 3, 0.9F, left || active ? Style.WARM : 0xFF555D7C);
			d.centered(Minecraft.getInstance().options.keyHotbarSlots[6 + i].getTranslatedKeyMessage(), x + 13, y + 13, 0.75F, left ? 0xFFB07CFF : 0xFF555D7C);
		}
		String hint = kind.equals("ORDER") ? "order_hint" : kind.equals("MULTI") ? "multi_hint" : "";
		if (hint.isEmpty()) return y - 3 - (poll.length == n && QuizView.now() - pollAt < 240 ? 38 : 0);
		d.centeredShadowed(tr(hint), d.width() / 2F, y - 22, 0.9F, Style.MUTED);
		return y - 24;
	}

	private static float number(Draw d, float bottom, CompoundTag ask) {
		int[] steps = QuizInput.steps();
		int decimals = ask.getIntOr("decimals", 0);
		String unit = ask.getStringOr("unit", "");
		float w = Math.min(34, (d.width() - 150F) / 8), middle = 104, h = 24, y = bottom - h, x = d.width() / 2F - (w * 8 + middle + 8 * 2) / 2;
		for (int i = 0; i < 9; i++) {
			if (i == 4) {
				d.rect(x, y - 7, middle, h + 7, QuizInput.sent() ? 0xFF1F6B3A : 0xFF1B2A5C);
				d.frame(x, y - 7, middle, h + 7, QuizInput.sent() ? Style.GOOD : Style.GOLD);
				d.fittedCentered(QuizText.of(QuizScreen.amount(QuizInput.number(), decimals, unit)), x + middle / 2, y - 1, 1.6F, middle - 8, Style.WARM);
				d.fittedCentered(tr(QuizInput.sent() ? "sent" : "wheel"), x + middle / 2, y + 15, 0.7F, middle - 6, Style.MUTED);
				x += middle + 2;
				continue;
			}
			// On a short scale two keys would do the same.
			if (i < 3 && steps[i] == steps[i + 1] || i > 5 && i < 8 && steps[i] == steps[i - 1]) {
				x += w + 2;
				continue;
			}
			d.rect(x, y, w, h, i == 8 ? 0xFF1F6B3A : BACK);
			d.frame(x, y, w, h, EDGE);
			String text = i == 8 ? "OK" : (steps[i] > 0 ? "+" : "\u2212") + QuizScreen.number(Math.abs(steps[i]), decimals);
			d.fittedCentered(Component.literal(text), x + w / 2, y + 4, 1, w - 4, Style.WARM);
			d.centered(Minecraft.getInstance().options.keyHotbarSlots[i].getTranslatedKeyMessage(), x + w / 2, y + 14, 0.75F, Style.GOLD);
			x += w + 2;
		}
		return y - 10;
	}

	private static float bid(Draw d, float bottom) {
		CompoundTag b = QuizInput.bidding();
		boolean can = b.getBooleanOr("can", false), doubt = b.getBooleanOr("doubt", false), mine = b.getIntOr("high", -1) == QuizView.me();
		float y = bottom - 26, x = d.width() / 2F - 178;
		d.rect(x, y - 9, 116, 35, BACK);
		d.frame(x, y - 9, 116, 35, can ? Style.GOLD : EDGE);
		if (mine) {
			d.fittedCentered(tr("bid_mine"), x + 58, y + 4, 1, 110, Style.GOLD);
		} else {
			chip(d, 0, x + 3, y, 14, 0xFF8A94B8);
			chip(d, 1, x + 87, y, 14, 0xFF8A94B8);
			chip(d, 2, x + 101, y, 14, 0xFF8A94B8);
			d.fittedCentered(QuizText.of(Integer.toString(QuizInput.bid())), x + 51, y - 4, 1.9F, 66, can ? Style.WARM : Style.MUTED);
			d.fittedCentered(QuizText.of(b.getStringOr("unit", "")), x + 51, y + 14, 0.75F, 66, Style.MUTED);
		}
		button(d, 8, x + 120, y, 70, tr("bid"), can ? 0xFF1F6B3A : 0xFF252B40);
		button(d, 6, x + 194, y, 106, tr("doubt"), doubt ? 0xFFB02020 : 0xFF252B40);
		button(d, 7, x + 304, y, 54, tr("drop"), can || doubt ? 0xFF3A4264 : 0xFF252B40);
		int left = b.getIntOr("until", 0) - (int) QuizView.now();
		float part = Math.clamp(left / 400F, 0, 1);
		d.rect(x, y - 12, 358 * part, 2, left < 100 ? Style.BAD : Style.GOLD);
		return y - 14;
	}

	private static void button(Draw d, int key, float x, float y, float w, Component text, int color) {
		d.rect(x, y, w, 26, color);
		d.frame(x, y, w, 26, EDGE);
		chip(d, key, x + 1, y + 1, 24, 0xFFD8D8E8);
		d.fittedCentered(text, x + 13 + (w - 13) / 2, y + 9, 1, w - 18, Style.WARM);
	}

	// ---- in the hall

	private static void play(Draw d) {
		CompoundTag play = QuizView.data().getCompoundOrEmpty("play");
		float x = d.width() / 2F;
		int target = play.getIntOr("target", 0), score = play.getIntOr("score", 0), left = play.getIntOr("left", 0);
		// The snapshot is up to a second old, the clock is not.
		int since = (int) QuizView.now() - QuizView.data().getIntOr("now", 0);
		boolean running = play.getBooleanOr("running", true);
		if (running) left = Math.max(0, left - since);
		String unit = play.getStringOr("unit", "");
		d.rect(x - 78, 4, 156, 30, BACK);
		d.rect(x - 78, 4, 156, 1.5F, Style.GOLD);
		d.centered(Component.literal(Style.time(left)), x - 50, 12, 1.6F, left < 100 ? Style.BAD : Style.WARM);
		d.fittedCentered(Component.literal(score + (target > 0 ? " / " + target : "")), x + 26, 8, 1.8F, 96, Style.GOLD);
		d.fittedCentered(QuizText.of(unit), x + 26, 24, 0.8F, 96, Style.MUTED);
		if (target > 0) d.bar(x - 78, 34, 156, 2, Math.min(1, score / (float) target), Style.GOLD);
		float y = 40;
		String goal = play.getStringOr("goal", "");
		List<String> icons = Tags.strings(play, "icons");
		// Games without a changing goal keep saying what they are about.
		if (goal.isEmpty() && icons.isEmpty()) goal = QuizView.card().getStringOr("rule", "");
		if (!goal.isEmpty() || !icons.isEmpty()) {
			Component text = QuizText.of(goal);
			float w = Math.min(d.width() - 40, d.font.width(text) + icons.size() * 18 + 14);
			d.rect(x - w / 2, y, w, 18, 0xC0101630);
			for (int i = 0; i < icons.size(); i++) if (!icons.get(i).isEmpty()) d.item(icons.get(i), x - w / 2 + 13 + i * 18, y + 9, 15);
			d.fitted(text, x - w / 2 + 7 + icons.size() * 18, y + 5, 1, w - icons.size() * 18 - 12, Style.WARM);
			y += 22;
		}
		String note = play.getStringOr("note", "");
		if (!note.isEmpty()) d.centeredShadowed(QuizText.of(note), x, y + 2, 1.3F, 0xFFFFE2A0);
		int away = play.getIntOr("away", 0) - since;
		if (away > 0) d.centeredShadowed(tr("back_in", (away + 19) / 20), x, d.height() * 0.4F, 1.8F, Style.WARM);
		live(d, 6, 44);
	}

	/** Watching the hall from the studio: the big screen is out of sight, so the numbers come here. */
	private static void hall(Draw d) {
		CompoundTag card = QuizView.card();
		if (QuizView.type().equals("lab")) {
			List<CompoundTag> rows = Tags.compounds(card, "rows");
			if (rows.isEmpty()) return;
			d.rect(8, 8, 172, 18 + rows.size() * 17, BACK);
			d.rect(8, 8, 172, 1.5F, Style.GOLD);
			d.fitted(QuizText.of(card.getStringOr("title", "")), 14, 14, 1, 160, Style.GOLD);
			for (int i = 0; i < rows.size(); i++) {
				CompoundTag row = rows.get(i);
				float y = 26 + i * 17;
				int of = row.getIntOr("of", 0);
				String icon = row.getStringOr("icon", "");
				if (!icon.isEmpty()) d.item(icon, 20, y + 7, 14);
				d.fitted(QuizText.of(row.getStringOr("label", "")), 32, y + 2, 0.95F, 92, Style.WARM);
				String text = row.getStringOr("text", "");

				d.right(QuizText.of(text.isEmpty() ? Integer.toString(row.getIntOr("value", 0)) : text), 174, y + 2, d.fit(QuizText.of(text), 0.95F, 48), Style.GOLD);
				if (of > 0) d.bar(32, y + 12, 142, 2, Math.clamp(row.getIntOr("value", 0) / (float) of, 0, 1), QuizScreen.KEYS[i % 9]);
			}
			int count = card.getIntOr("count", 0);
			if (count > 0) d.centeredShadowed(Component.literal(Integer.toString(count)), d.width() / 2F, d.height() * 0.3F, 7, 0xFFFFFFFF);
			return;
		}
		live(d, 8, 8);
	}

	/** Everybody who plays right now, with time and target. */
	private static void live(Draw d, float x, float y) {
		CompoundTag card = QuizView.card();
		if (!QuizView.type().equals("live")) return;
		List<int[]> scores = new ArrayList<>(QuizScreen.picks(card, "scores"));
		if (QuizView.playing() && scores.size() < 2) return;
		scores.sort(java.util.Comparator.comparingInt((int[] a) -> -a[1]));
		int target = card.getIntOr("target", 0);
		float w = 128, h = (QuizView.playing() ? 4 : 32) + scores.size() * 14;
		d.rect(x, y, w, h, 0xC0101630);
		if (!QuizView.playing()) {
			d.rect(x, y, w, 1.5F, Style.GOLD);
			d.fitted(QuizText.of(card.getStringOr("title", "")), x + 6, y + 6, 1, w - 12, Style.GOLD);
			int left = (int) (card.getIntOr("ends", 0) - Math.max(QuizView.now(), card.getIntOr("starts", 0)));
			d.text(Component.literal(Style.time(left)), x + 6, y + 18, 1, left < 100 ? Style.BAD : Style.WARM);
			d.right(QuizText.of(card.getStringOr("unit", "")), x + w - 6, y + 18, 0.85F, Style.MUTED);
			y += 28;
		}
		for (int i = 0; i < scores.size(); i++) {
			QuizView.Seat seat = QuizView.seat(scores.get(i)[0]);
			if (seat == null) continue;
			float top = y + 3 + i * 14;
			d.rect(x, top, 2, 12, seat.color());
			d.fitted(seat.title(), x + 6, top + 2, 0.95F, 78, Style.WARM);
			d.right(Component.literal(scores.get(i)[1] + (target > 0 ? "/" + target : "")), x + w - 6, top + 2, 0.95F, Style.GOLD);
		}
	}

	/** Own points, for whoever looks with their own eyes. */
	private static void corner(Draw d) {
		QuizView.Seat me = QuizView.seat(QuizView.me());
		if (me == null) return;
		d.rect(8, 8, 84, 22, BACK);
		d.rect(8, 8, 2, 22, me.color());
		d.text(tr("points", me.points()), 16, 15, 1, Style.GOLD);
	}

	private static void pops(Draw d) {
		long now = net.minecraft.util.Util.getMillis();
		POPS.removeIf(p -> now - p.since > 1700);
		for (int i = 0; i < POPS.size(); i++) {
			Pop p = POPS.get(POPS.size() - 1 - i);
			float t = (now - p.since) / 1700F, a = Math.clamp(t * 9, 0, 1) * Math.clamp((1 - t) * 4, 0, 1);
			if (a < 0.05F) continue;
			float size = 2.1F * Style.easeBack(Math.clamp(t * 6, 0, 1));
			d.centeredShadowed(p.text, d.width() / 2F, d.height() * 0.3F - 16 * t - i * 20, Math.max(0.1F, d.fit(p.text, size, d.width() * 0.8F)), Style.alpha(p.color, a));
		}
	}

}
