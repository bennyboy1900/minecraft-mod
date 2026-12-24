package dev.lockout.client.quiz;

import com.mojang.blaze3d.platform.NativeImage;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Panel;
import dev.lockout.quiz.QuizText;
import dev.lockout.quiz.Tags;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static dev.lockout.client.quiz.QuizScreen.GOLD;
import static dev.lockout.client.quiz.QuizScreen.H;
import static dev.lockout.client.quiz.QuizScreen.KEYS;
import static dev.lockout.client.quiz.QuizScreen.PAINT;
import static dev.lockout.client.quiz.QuizScreen.TILE;
import static dev.lockout.client.quiz.QuizScreen.TILE_DARK;
import static dev.lockout.client.quiz.QuizScreen.W;
import static dev.lockout.client.quiz.QuizScreen.amount;
import static dev.lockout.client.quiz.QuizScreen.answers;
import static dev.lockout.client.quiz.QuizScreen.picks;
import static dev.lockout.client.quiz.QuizScreen.rows;
import static dev.lockout.client.quiz.QuizScreen.text;

/** What the big screen shows below its head line, one method for every kind of card. */
final class Cards {
	private static final Map<Identifier, Float> STRIPS = new HashMap<>();

	private Cards() {
	}

	static void draw(Panel p, String type, CompoundTag card, float time, float age) {
		switch (type) {
			case "format" -> format(p, card, age);
			case "rules" -> rules(p, card, age);
			case "candidate" -> candidate(p, card, age);
			case "points" -> points(p, age);
			case "ranking" -> ranking(p, age);
			case "question", "odd" -> question(p, card, age);
			case "truth" -> truth(p, card, age);
			case "order" -> order(p, card, age);
			case "result" -> result(p, card, age);
			case "versus" -> versus(p, card, age);
			case "craft" -> craft(p, card, age);
			case "blitz" -> blitz(p, card, time, age);
			case "scale" -> scale(p, card, time, age);
			case "who" -> who(p, card, time, age);
			case "look" -> look(p, card, time, age);
			case "listen" -> listen(p, card, time, age);
			case "zoom" -> zoom(p, card, time, age);
			case "game" -> Games.draw(p, card, time, age);
			case "stake" -> stake(p, card, time);
			case "chests" -> chests(p, card, time);
			case "duel" -> duel(p, card, age);
			case "dare" -> dare(p, card, time);
			case "live" -> live(p, card, time);
			case "verdict" -> verdict(p, card, age);
			case "offer" -> offer(p, card);
			case "lab" -> lab(p, card, time, age);
			case "table" -> table(p, card);
			case "podium" -> podium(p, card, age);
			case "award" -> award(p, card, age);
			default -> {
			}
		}
	}

	private static String str(CompoundTag card, String key) {
		return card.getStringOr(key, "");
	}

	private static Component t(String text) {
		return QuizText.of(text);
	}

	private static Component tr(String key, Object... args) {
		return Component.translatable("lockout.quiz." + key, args);
	}

	private static void info(Panel p, CompoundTag card, float y) {
		String info = str(card, "info");
		if (!info.isEmpty() && card.contains("solved")) text(p, t(info), W / 2, y, 1.35F, 440, 2, 0xFFFFE2A0, 6);
	}

	// ---- between the rounds

	private static void format(Panel p, CompoundTag card, float age) {
		float in = Style.easeBack(Math.clamp((age - 5) / 14, 0, 1));
		p.rect(W / 2 - 42 * in, 74 - 42 * in, 84 * in, 84 * in, 0xFF223066, 1);
		p.frame(W / 2 - 42 * in, 74 - 42 * in, 84 * in, 84 * in, 2, GOLD, 2);
		if (in > 0.1F) p.item(str(card, "icon"), W / 2, 74, 58 * in, 3);
		p.fittedCentered(t(str(card, "title")), W / 2, 128, 4.4F, 440, GOLD, 4);
		if (age > 14) text(p, t(str(card, "rule")), W / 2, 180, 2, 430, 2, Style.WARM, 4);
	}

	private static void rules(Panel p, CompoundTag card, float age) {
		p.item(str(card, "icon"), 70, 124, 84, 3);
		List<String> lines = Tags.strings(card, "lines");
		float h = Math.min(44, 176F / Math.max(1, lines.size()));
		for (int i = 0; i < lines.size(); i++) {
			float in = Style.easeOut((age - 10 - i * 14) / 10);
			if (in <= 0) continue;
			float y = 36 + i * (h + 4), x = 140 + (1 - in) * 30;
			p.rect(x, y, 326, h, TILE, 2);
			p.rect(x, y, 3, h, GOLD, 3);
			Component line = t(lines.get(i));
			float size = 1.8F;
			while (size > 0.9F && Panel.font().split(line, (int) (306 / size)).size() * 10 * size > h - 6) size -= 0.1F;
			var parts = Panel.font().split(line, (int) (306 / size));
			for (int k = 0; k < parts.size(); k++) p.line(parts.get(k), x + 12, y + h / 2 - parts.size() * 5 * size + k * 10 * size + size, size, Style.WARM, 4);
		}
	}

	private static void candidate(Panel p, CompoundTag card, float age) {
		QuizView.Seat seat = QuizView.seat(card.getIntOr("seat", -1));
		if (seat == null) return;
		float in = Style.easeOut((age - 4) / 12);
		p.rect(0, 60, W * in, 130, Style.mix(0xFF0B1024, seat.color(), 0.28F), 1);
		p.rect(0, 60, W * in, 2, seat.color(), 2);
		p.rect(0, 188, W * in, 2, seat.color(), 2);
		StudioRenderer.face(p, seat, 40, 77, 96, 3);
		p.fitted(seat.title(), 165, card.contains("points") ? 92 : 108, 4.6F, 290, Style.WARM, 4);
		if (card.contains("points")) p.text(tr("points", seat.points()), 166, 140, 2.6F, GOLD, 4);
	}

	/** Who won how much in this round. */
	private static void points(Panel p, float age) {
		p.centered(tr("round_points"), W / 2, 30, 2, GOLD, 3);
		List<QuizView.Seat> seats = new ArrayList<>(QuizView.seats());
		seats.sort(java.util.Comparator.comparingInt((QuizView.Seat s) -> -s.gain()));
		int n = seats.size(), columns = n > 6 ? 2 : 1, rows = (n + columns - 1) / columns;
		float h = Math.min(30, 176F / Math.max(1, rows) - 3), w = columns == 1 ? 340 : 224;
		int most = Math.max(1, seats.stream().mapToInt(s -> Math.abs(s.gain())).max().orElse(1));
		for (int i = 0; i < n; i++) {
			QuizView.Seat s = seats.get(i);
			float x = columns == 1 ? W / 2 - w / 2 : 12 + (i / rows) * (w + 8), y = 54 + (i % rows) * (h + 3), grow = Style.easeOut((age - 8 - i * 3) / 26), size = Math.min(1.9F, h / 12);
			p.rect(x, y, w, h, TILE_DARK, 2);
			p.rect(x, y, w * Math.abs(s.gain()) / most * grow, h, Style.mix(0xFF16204A, s.color(), 0.45F), 3);
			StudioRenderer.face(p, s, x + 5, y + 4, h - 8, 4);
			p.fitted(s.title(), x + h + 6, y + h / 2 - 4 * size, size, w * (columns == 1 ? 0.5F : 0.42F) - h, Style.WARM, 5);
			int shown = Math.round(s.gain() * grow);
			p.right(Component.literal(Integer.toString(s.points())), x + w - 8, y + h / 2 - 4 * size, size, GOLD, 5);
			p.right(Component.literal((s.gain() > 0 ? "+" : "") + shown), x + w - (columns == 1 ? 74 : 44), y + h / 2 - 4 * size, size, s.gain() > 0 ? Style.GOOD : s.gain() < 0 ? Style.BAD : Style.MUTED, 5);
		}
	}

	private static void ranking(Panel p, float age) {
		p.centered(tr("standings"), W / 2, 30, 2, GOLD, 3);
		List<QuizView.Seat> seats = QuizView.ranking();
		int n = seats.size(), columns = n > 6 ? 2 : 1, rows = (n + columns - 1) / columns;
		float h = Math.min(30, 176F / Math.max(1, rows) - 3), w = columns == 1 ? 340 : 224;
		for (int i = 0; i < n; i++) {
			float in = Style.easeOut((age - 6 - (n - 1 - i) * 4) / 10);
			if (in <= 0) continue;
			QuizView.Seat s = seats.get(i);
			float x = (columns == 1 ? W / 2 - w / 2 : 12 + (i / rows) * (w + 8)) - (1 - in) * 40, y = 54 + (i % rows) * (h + 3), size = Math.min(1.9F, h / 12);
			p.rect(x, y, w, h, i == 0 ? 0xFF3A3218 : TILE, 2);
			p.rect(x, y, 4, h, s.color(), 3);
			p.centered(Component.literal((i + 1) + "."), x + 20, y + h / 2 - 4 * size, size, i == 0 ? GOLD : Style.MUTED, 4);
			StudioRenderer.face(p, s, x + 36, y + 4, h - 8, 4);
			p.fitted(s.title(), x + 38 + h, y + h / 2 - 4 * size, size, w * 0.45F, Style.WARM, 5);
			p.right(Component.literal(Integer.toString(s.points())), x + w - 8, y + h / 2 - 4 * size, size, GOLD, 5);
		}
	}

	// ---- questions

	private static void question(Panel p, CompoundTag card, float age) {
		boolean solved = card.contains("solved");
		String icon = str(card, "icon");
		int n = Tags.strings(card, "answers").size();
		float room = icon.isEmpty() ? 440 : 350, x = icon.isEmpty() ? W / 2 : W / 2 + 40;
		if (!icon.isEmpty()) p.item(icon, 50, 72, 62, 3);
		text(p, t(str(card, "text")), x, n > 4 ? 36 : 42, 2.4F, room, n > 4 ? 2 : 3, Style.WARM, 4);
		String hint = str(card, "hint");
		if (!hint.isEmpty() && !solved) p.fittedCentered(t(hint), W / 2, 112, 1.2F, 440, Style.MUTED, 4);
		answers(p, card, 126, solved ? 80 : 98, age);
		info(p, card, 210);
	}

	/** The answer in large letters, and below it who said what and got how much for it. */
	private static void result(Panel p, CompoundTag card, float age) {
		text(p, t(str(card, "text")), W / 2, 28, 1.4F, 450, 2, Style.MUTED, 4);
		p.rect(14, 58, W - 28, 42, 0xFFB8FFC4, 2);
		p.rect(15.5F, 59.5F, W - 31, 39, 0xFF216B3A, 3);
		p.centered(tr("solution"), W / 2, 62, 1, 0xFFB8FFC4, 5);
		Component truth = t(str(card, "truth"));
		boolean one = p.fit(truth, 2.4F, 430) >= 1.4F;
		text(p, truth, W / 2, one ? 75 : 73, one ? 2 : 1.2F, 436, one ? 1 : 2, 0xFFFFFFFF, 5);
		String info = str(card, "info");
		if (!info.isEmpty()) text(p, t(info), W / 2, 104, 1.2F, 450, 2, 0xFFFFE2A0, 4);
		List<CompoundTag> rows = Tags.compounds(card, "rows");
		int n = rows.size(), columns = n > 5 ? 2 : 1, lines = (n + columns - 1) / columns;
		float top = info.isEmpty() ? 108 : 130, h = Math.min(22, (234 - top) / Math.max(1, lines) - 2), w = columns == 1 ? W - 28 : 223;
		for (int i = 0; i < n; i++) {
			CompoundTag row = rows.get(i);
			QuizView.Seat seat = QuizView.seat(row.getIntOr("seat", -1));
			float in = Style.easeOut((age - 6 - i * 2) / 8);
			if (seat == null || in <= 0) continue;
			boolean good = row.getBooleanOr("good", false);
			int won = row.getIntOr("won", 0);
			float x = 14 + (i / lines) * (w + 6) - (1 - in) * 30, y = top + (i % lines) * (h + 2), size = Math.min(1.5F, h / 11), middle = y + h / 2 - 4 * size;
			p.rect(x, y, w, h, good ? 0xFF17402A : TILE, 2);
			p.rect(x, y, 3, h, seat.color(), 3);
			StudioRenderer.face(p, seat, x + 6, y + 2, h - 4, 3);
			float left = x + h + 6, name = columns == 1 ? 100 : 62;
			p.fitted(seat.title(), left, middle, size, name, Style.WARM, 4);
			float points = columns == 1 ? 168 : 84, room = x + w - points - left - name - 10;
			String said = str(row, "said");
			p.fitted(said.isEmpty() ? Component.literal("\u2013") : t(said), left + name + 6, middle, size, room, good ? Style.GOOD : 0xFFB9A3A3, 4);
			p.right(Component.literal((won > 0 ? "+" : "") + won), x + w - (columns == 1 ? 108 : 46), middle, size, won > 0 ? Style.GOOD : won < 0 ? Style.BAD : Style.MUTED, 5);
			Component total = columns == 1 ? tr("points", row.getIntOr("total", 0)) : Component.literal(Integer.toString(row.getIntOr("total", 0)));
			p.right(total, x + w - 6, middle, size * (columns == 1 ? 0.8F : 1), GOLD, 5);
		}
	}

	private static void truth(Panel p, CompoundTag card, float age) {
		text(p, t(str(card, "text")), W / 2, 46, 2.6F, 440, 3, Style.WARM, 4);
		int right = QuizScreen.right(card, 2);
		boolean over = right != 0;
		for (int i = 0; i < 2; i++) {
			boolean good = (right >> i & 1) == 1;
			float x = i == 0 ? 30 : W / 2 + 10, in = Style.easeOut((age - 8) / 10);
			int back = i == 0 ? 0xFF2C8B49 : 0xFFA83A36;
			if (over && !good) back = 0xFF1A2038;
			p.rect(x, 132 + (1 - in) * 16, 200, 66, over && good ? 0xFFFFFFFF : 0xFF3A4C8C, 2);
			p.rect(x + 2, 134 + (1 - in) * 16, 196, 62, back, 3);
			p.centered(Component.literal(i == 0 ? "1" : "2"), x + 14, 138, 1.5F, 0x90FFFFFF, 4);
			p.centered(tr(i == 0 ? "true" : "false"), x + 100, 148, 4, over && !good ? 0xFF6A7290 : 0xFFFFFFFF, 4);
			float px = x + 198;
			if (over) for (int[] pick : picks(card, "picks")) if (pick[1] == i && QuizView.seat(pick[0]) != null) StudioRenderer.face(p, QuizView.seat(pick[0]), px -= 14, 181, 11, 5);
		}
		info(p, card, 206);
	}

	private static void order(Panel p, CompoundTag card, float age) {
		boolean solved = card.contains("solved");
		text(p, t(str(card, "text")), W / 2, 32, 2.1F, 450, 2, Style.WARM, 4);
		List<String> labels = Tags.strings(card, "answers"), icons = Tags.strings(card, "icons");
		int[] order = Tags.ints(card, "order");
		int n = labels.size();
		float h = Math.min(30, 122F / Math.max(1, n) - 3), since = QuizView.since(card, "solved");
		for (int i = 0; i < n; i++) {
			// First the way they were given, then everything glides to its right place.
			int place = i;
			if (solved) for (int k = 0; k < order.length; k++) if (order[k] == i) place = k;
			float t = solved ? Style.easeInOut((since - 4) / 24) : 0, y = 74 + Mth.lerp(t, i, place) * (h + 3);
			float in = Style.easeOut((age - 6 - i * 3) / 9);
			p.rect(80 - (1 - in) * 40, y, 320, h, solved && t >= 1 ? 0xFF216B3A : TILE, 2 + (i == place ? 0 : 1));
			p.rect(80 - (1 - in) * 40, y, 18, h, solved && t >= 1 ? GOLD : KEYS[i % KEYS.length], 4);
			p.centered(Component.literal(Integer.toString((solved && t >= 0.5F ? place : i) + 1)), 90 - (1 - in) * 40, y + h / 2 - 6, 1.5F, 0xFF10152A, 5);
			if (i < icons.size() && !icons.get(i).isEmpty()) p.item(icons.get(i), 116, y + h / 2, h - 6, 4);
			p.fitted(t(labels.get(i)), 136, y + h / 2 - 6, 1.6F, 255, Style.WARM, 5);
		}
		info(p, card, 199);
	}

	private static void versus(Panel p, CompoundTag card, float age) {
		text(p, t(str(card, "text")), W / 2, 34, 2.4F, 440, 2, Style.WARM, 4);
		List<String> labels = Tags.strings(card, "answers"), icons = Tags.strings(card, "icons");
		int[] values = Tags.ints(card, "values");
		int right = QuizScreen.right(card, 2);
		for (int i = 0; i < Math.min(2, labels.size()); i++) {
			boolean good = (right >> i & 1) == 1, over = right != 0;
			float in = Style.easeOut((age - 6) / 12), x = i == 0 ? 24 - (1 - in) * 200 : W / 2 + 16 + (1 - in) * 200;
			p.rect(x, 82, 200, 124, over && good ? 0xFFB8FFC4 : 0xFF33427A, 2);
			p.rect(x + 1.5F, 83.5F, 197, 121, over ? good ? 0xFF2A7F43 : TILE_DARK : TILE, 3);
			p.rect(x + 1.5F, 83.5F, 197, 4, KEYS[i], 4);
			p.centered(Component.literal(Integer.toString(i + 1)), x + 16, 94, 2, KEYS[i], 5);
			if (i < icons.size()) p.item(icons.get(i), x + 100, 126, 56, 4);
			p.fittedCentered(t(labels.get(i)), x + 100, 162, 1.8F, 186, Style.WARM, 5);
			if (values.length == 2) p.fittedCentered(t(amount(values[i], card.getIntOr("decimals", 0), str(card, "unit"))), x + 100, 182, 1.9F, 186, GOLD, 5);
			float px = x + 196;
			if (over) for (int[] pick : picks(card, "picks")) if (pick[1] == i && QuizView.seat(pick[0]) != null) StudioRenderer.face(p, QuizView.seat(pick[0]), px -= 14, 90, 11, 5);
		}
		p.fittedCentered(tr("or"), W / 2, 134, 1.8F, 22, Style.MUTED, 4);
		info(p, card, 199);
	}

	static void grid(Panel p, List<String> cells, int from, float x, float y, float cell) {
		for (int k = 0; k < 9; k++) {
			float left = x + k % 3 * (cell + 2), top = y + k / 3 * (cell + 2);
			p.rect(left, top, cell, cell, 0xFF2A3358, 2);
			p.rect(left + 1, top + 1, cell - 2, cell - 2, 0xFF141B36, 3);
			String id = from + k < cells.size() ? cells.get(from + k) : "";
			if (id.equals("?")) p.centered(Component.literal("?"), left + cell / 2 + 1, top + cell / 2 - cell * 0.28F, cell / 14, GOLD, 5);
			else if (!id.isEmpty()) p.item(id, left + cell / 2, top + cell / 2, cell * 0.78F, 4);
		}
	}

	private static void craft(Panel p, CompoundTag card, float age) {
		text(p, t(str(card, "text")), W / 2, 30, 2, 450, 2, Style.WARM, 4);
		grid(p, Tags.strings(card, "grid"), 0, 128, 60, 26);
		p.text(Component.literal("\u2192"), 230, 90, 3, GOLD, 4);
		p.rect(278, 76, 52, 52, 0xFF2A3358, 2);
		p.rect(279.5F, 77.5F, 49, 49, 0xFF141B36, 3);
		String result = str(card, "result");
		if (result.equals("?")) p.centered(Component.literal("?"), 305, 86, 4, GOLD, 5);
		else p.item(result, 304, 102, 42, 4);
		answers(p, card, 152, 78, age);
	}

	private static void blitz(Panel p, CompoundTag card, float time, float age) {
		CompoundTag ask = QuizView.ask();
		boolean done = card.contains("done");
		if (!card.contains("until")) {
			p.fittedCentered(t(str(card, "text")), W / 2, 100, 4, 440, GOLD, 4);
			return;
		}
		List<int[]> rows = new ArrayList<>(picks(card, "rows"));
		rows.sort(java.util.Comparator.comparingInt((int[] a) -> -a[1]));
		boolean own = ask.contains("text") && !done;
		p.centered(Component.literal(Style.time((int) (card.getIntOr("until", 0) - time))), own ? 414 : W / 2, 30, 2, GOLD, 4);
		if (own) {
			boolean blocked = ask.getIntOr("blocked", 0) > time;
			text(p, t(str(ask, "text")), 172, 34, 2, 310, 3, blocked ? 0xFF6A7290 : Style.WARM, 4);
			if (blocked) p.centered(tr("wrong"), 172, 92, 1.6F, Style.BAD, 5);
			answers(p, Tags.strings(ask, "labels"), Tags.strings(ask, "icons"), 0, -1, new CompoundTag(), 12, 108, 320, 122, 100);
			rows(p, rows, 344, 56, 126, 172, r -> Integer.toString(r[1]));
		} else {
			rows(p, rows, W / 2 - 130, 60, 260, 164, r -> r[1] + " / " + r[2]);
		}
	}

	// ---- guesses

	/** A ruler from the lowest to the highest value, with everybody's flag on it. */
	private static void scale(Panel p, CompoundTag card, float time, float age) {
		String unit = str(card, "unit"), icon = str(card, "icon");
		int decimals = card.getIntOr("decimals", 0), min = card.getIntOr("min", 0), max = Math.max(min + 1, card.getIntOr("max", 100));
		if (!icon.isEmpty()) p.item(icon, 44, 60, 50, 3);
		text(p, t(str(card, "text")), W / 2 + (icon.isEmpty() ? 0 : 30), 34, 2.2F, icon.isEmpty() ? 440 : 370, 3, Style.WARM, 4);
		List<int[]> tips = picks(card, "tips");
		boolean solved = card.contains("truth") && QuizView.since(card, "solved") >= 0;
		float since = QuizView.since(card, "solved"), y = 168;
		// The line covers what was really guessed, or all tips would sit in one corner.
		double low = min, high = max;
		if (!tips.isEmpty()) {
			low = tips.stream().mapToInt(a -> a[1]).min().orElse(min);
			high = tips.stream().mapToInt(a -> a[1]).max().orElse(max);
			if (solved) {
				low = Math.min(low, card.getIntOr("truth", 0));
				high = Math.max(high, card.getIntOr("truth", 0));
			}
			double pad = Math.max((high - low) * 0.18, Math.max(1, high * 0.08));
			low = Math.max(min, low - pad);
			high = Math.min(max, high + pad);
			if (high <= low) high = low + 1;
		}
		p.rect(30, y, 420, 3, 0xFF5A6AA8, 3);
		for (int i = 0; i <= 10; i++) p.rect(29.5F + i * 42, y - (i % 5 == 0 ? 6 : 3), 1, i % 5 == 0 ? 15 : 9, 0xFF5A6AA8, 3);
		// The ends step aside for the big number of the needle.
		double needle = solved ? 30 + (Mth.lerp(Style.easeOut(since / 34), low, card.getIntOr("truth", 0)) - low) / (high - low) * 420 : W / 2F;
		if (needle > 170) p.text(t(amount(low, decimals, unit)), 30, y + 14, 1.1F, Style.MUTED, 4);
		if (needle < 310) p.right(t(amount(high, decimals, unit)), 450, y + 14, 1.1F, Style.MUTED, 4);
		if (tips.isEmpty()) {
			long done = QuizView.seats().stream().filter(QuizView.Seat::done).count(), all = QuizView.seats().stream().filter(s -> s.asked() || s.done()).count();
			if (all > 0 && !card.contains("tipsAt")) p.centered(tr("answered", done, all), W / 2, 124, 1.7F, Style.MUTED, 4);
		}
		List<int[]> sorted = new ArrayList<>(tips);
		sorted.sort(java.util.Comparator.comparingInt(a -> a[1]));
		float shown = QuizView.since(card, "tipsAt");
		float[] ends = {-100, -100, -100, -100};
		for (int i = 0; i < sorted.size(); i++) {
			QuizView.Seat seat = QuizView.seat(sorted.get(i)[0]);
			if (seat == null) continue;
			float in = Style.easeBack(Math.clamp((shown - i * 5) / 10, 0, 1));
			if (in <= 0) continue;
			float x = 30 + (float) ((sorted.get(i)[1] - low) / (high - low)) * 420;
			String value = QuizScreen.number(sorted.get(i)[1], decimals);
			float width = Math.max(16, Panel.font().width(value) * 1.1F + 4);
			// Flags close to each other move to another row.
			int row = 0;
			while (row < 3 && x - width / 2 < ends[row] + 2) row++;
			ends[row] = x + width / 2;
			float top = y - 32 - row * 26 * in;
			p.rect(x - 0.7F, top + 22, 1.4F, y - top - 22, seat.color(), 4);
			StudioRenderer.face(p, seat, x - 6, top + 9, 12, 5);
			p.centered(Component.literal(value), x + 0.5F, top - 2, 1.1F, Style.WARM, 5);
		}
		if (solved) {
			// The needle runs up and settles at the truth.
			double truth = card.getIntOr("truth", 0);
			float t = Style.easeOut(since / 34);
			float x = 30 + (float) ((Mth.lerp(t, low, truth) - low) / (high - low)) * 420;
			p.rect(x - 1.5F, y - 10, 3, 24, GOLD, 7);
			p.fittedCentered(t(amount(Mth.lerp(t, low, truth), decimals, unit)), Math.clamp(x, 90, 390), y + 15, 2.2F, 200, GOLD, 8);
			info(p, card, 206);
		}
	}

	private static void who(Panel p, CompoundTag card, float time, float age) {
		p.centered(tr("who"), W / 2, 30, 2, GOLD, 4);
		List<String> hints = Tags.strings(card, "hints");
		String shadow = str(card, "shadow"), truth = str(card, "truth");
		boolean solved = card.contains("solved");
		float w = shadow.isEmpty() ? 420 : 290;
		for (int i = 0; i < hints.size(); i++) {
			float in = i == hints.size() - 1 ? Style.easeOut(QuizView.since(card, "hintAt") / 10) : 1, y = 54 + i * 27;
			p.rect(30 - (1 - in) * 30, y, w, 24, TILE, 2);
			p.rect(30 - (1 - in) * 30, y, 3, 24, KEYS[i % KEYS.length], 3);
			p.fitted(t(hints.get(i)), 42 - (1 - in) * 30, y + 6, 1.5F, w - 20, Style.WARM, 4);
		}
		if (!shadow.isEmpty()) {
			p.rect(332, 54, 122, 122, 0xFFE8D9B0, 2);
			Shapes.draw(p, shadow, 393, 115, 104, !solved, 3);
		}
		int turn = card.getIntOr("turn", -1);
		QuizView.Seat seat = QuizView.seat(turn);
		if (solved) p.fittedCentered(t(truth), W / 2, 194, 3, 440, Style.GOOD, 5);
		else if (seat != null) p.fittedCentered(tr("answers_now", seat.name()), W / 2, 198, 2, 440, seat.color(), 5);
		else p.centered(tr("buzz_now"), W / 2, 200, 1.5F, Style.MUTED, 5);
		info(p, card, 218);
	}

	private static void look(Panel p, CompoundTag card, float time, float age) {
		p.fittedCentered(t(str(card, "text")), W / 2, 78, 4.2F, 440, GOLD, 4);
		p.fittedCentered(t(str(card, "sub")), W / 2, 134, 2, 440, Style.WARM, 4);
		int until = card.getIntOr("until", 0);
		if (until > time) p.centered(Component.literal(Integer.toString((int) Math.ceil((until - time) / 20))), W / 2, 168, 4.5F, Style.WARM, 4);
	}

	/** Bars that jump whenever something is heard. */
	private static void listen(Panel p, CompoundTag card, float time, float age) {
		boolean asked = card.contains("answers");
		text(p, t(str(card, "text")), W / 2, 34, 2.2F, 440, 2, Style.WARM, 4);
		float heard = QuizView.since(card, "heard"), loud = heard < 0 ? 0 : Math.clamp(1 - heard / 36, 0, 1), middle = asked ? 98 : 150;
		for (int i = 0; i < 48; i++) {
			float h = 2 + loud * (asked ? 26 : 60) * Math.abs(Mth.sin(i * 0.9F + time * 0.8F) * Mth.sin(i * 0.37F + time * 0.31F)) * Mth.sin(Mth.PI * (i + 0.5F) / 48);
			p.rect(W / 2 - 168 + i * 7, middle - h, 5, h * 2, Style.mix(0xFF5C94FF, 0xFFB07CFF, i / 48F), 3);
		}
		answers(p, card, 136, 94, age);
	}

	/** Height of one picture in a strip of animated ones, 0 to 1. */
	static float strip(Identifier texture) {
		return STRIPS.computeIfAbsent(texture, id -> {
			try (var in = Minecraft.getInstance().getResourceManager().open(id); NativeImage image = NativeImage.read(in)) {
				return Math.min(1, image.getWidth() / (float) image.getHeight());
			} catch (IOException e) {
				return 1F;
			}
		});
	}

	static Identifier texture(String path) {
		return Identifier.withDefaultNamespace("textures/" + path + ".png");
	}

	private static void zoom(Panel p, CompoundTag card, float time, float age) {
		Identifier texture = texture(str(card, "texture"));
		float part = strip(texture), start = card.contains("start") ? QuizView.since(card, "start") : 0;
		boolean solved = card.contains("solved");
		float t = solved ? 1 : Math.clamp(start / Math.max(1, card.getIntOr("ticks", 300)), 0, 0.92F);
		// From two pixels to the whole picture.
		float size = Mth.lerp(t * t * 0.9F + t * 0.1F, 0.12F, 1), cx = card.getFloatOr("x", 0.5F), cy = card.getFloatOr("y", 0.5F);
		float u = Math.clamp(cx - size / 2, 0, 1 - size), v = Math.clamp(cy - size / 2, 0, 1 - size);
		p.rect(26, 32, 184, 184, GOLD, 2);
		p.rect(28, 34, 180, 180, 0xFFD8DCE8, 3);
		p.picture(texture, 28, 34, 180, 180, u, v * part, u + size, (v + size) * part, -1, 4);
		p.centered(tr("what"), 340, 32, 2, GOLD, 4);
		List<String> labels = Tags.strings(card, "answers");
		column(p, labels, card, 224, 56, 242, 166, age);
	}

	/** Answers below each other, for cards with a picture on the left. */
	static void column(Panel p, List<String> labels, CompoundTag card, float x, float y, float w, float height, float age) {
		int right = QuizScreen.right(card, labels.size());
		float h = Math.min(30, height / Math.max(1, labels.size()) - 3);
		for (int i = 0; i < labels.size(); i++) {
			boolean good = (right >> i & 1) == 1, over = right != 0;
			float top = y + i * (h + 3), size = Math.min(1.6F, h / 12);
			p.rect(x, top, w, h, over ? good ? 0xFF2E9B4A : TILE_DARK : TILE, 3);
			p.rect(x, top, 16, h, over && !good ? 0xFF3A4260 : KEYS[i % KEYS.length], 4);
			p.centered(Component.literal(Integer.toString(i + 1)), x + 8.5F, top + h / 2 - 4 * size, size, 0xFF10152A, 5);
			p.fitted(t(labels.get(i)), x + 23, top + h / 2 - 4 * size, size, w - 30, over && !good ? 0xFF6A7290 : Style.WARM, 5);
			float px = x + w - 3;
			if (over) for (int[] pick : picks(card, "picks")) if (pick[1] == i && QuizView.seat(pick[0]) != null) StudioRenderer.face(p, QuizView.seat(pick[0]), px -= 14, top + h / 2 - 5, 10, 6);
		}
	}

	// ---- nerve

	private static void stake(Panel p, CompoundTag card, float time) {
		p.centered(tr("topic"), W / 2, 52, 1.6F, Style.MUTED, 4);
		p.fittedCentered(t(str(card, "text")), W / 2, 72, 4.4F, 440, GOLD, 4);
		p.item("gold_ingot", W / 2, 150 + 3 * Mth.sin(time * 0.08F), 52, 3);
		p.fittedCentered(tr("stake"), W / 2, 190, 1.9F, 440, Style.WARM, 4);
	}

	private static void chests(Panel p, CompoundTag card, float time) {
		int count = card.getIntOr("count", 5), chosen = card.getIntOr("chosen", -1);
		int[] prizes = Tags.ints(card, "prizes"), contents = Tags.ints(card, "contents");
		text(p, t(str(card, "text")), W / 2, 36, 2.2F, 440, 2, Style.WARM, 4);
		for (int i = 0; i < count; i++) {
			float x = W / 2 + (i - (count - 1) / 2F) * 88, y = 142;
			boolean mine = i == chosen, open = contents.length > i;
			p.rect(x - 38, y - 44, 76, 104, mine ? GOLD : 0xFF33427A, 2);
			p.rect(x - 36, y - 42, 72, 100, mine ? 0xFF3A3218 : TILE, 3);
			if (prizes.length > i && !open) {
				p.fittedCentered(Component.literal((prizes[i] > 0 ? "+" : "") + prizes[i]), x, y, 2.4F, 64, prizes[i] < 0 ? Style.BAD : GOLD, 5);
				continue;
			}
			p.item("chest", x, y - 8, 50, 4);
			p.centered(Component.literal(open ? (contents[i] > 0 ? "+" : "") + contents[i] : Integer.toString(i + 1)), x, y + 32, 2.2F, open ? contents[i] < 0 ? Style.BAD : Style.GOOD : Style.WARM, 5);
		}
	}

	private static void duel(Panel p, CompoundTag card, float age) {
		QuizView.Seat a = QuizView.seat(card.getIntOr("a", -1)), b = QuizView.seat(card.getIntOr("b", -1));
		if (a == null || b == null) return;
		int[] score = Tags.ints(card, "score");
		int winner = card.getIntOr("winner", -2);
		boolean asks = card.contains("answers");
		float size = asks ? 34 : 74, y = asks ? 30 : 48;
		for (int i = 0; i < 2; i++) {
			QuizView.Seat s = i == 0 ? a : b;
			float x = asks ? i == 0 ? 14 : W - 14 - size : i == 0 ? 60 : W - 60 - size;
			if (winner >= 0 && winner != s.index()) p.rect(x - 2, y - 2, size + 4, size + 4, 0xFF333333, 3);
			StudioRenderer.face(p, s, x, y, size, 3);
			if (!asks) p.fittedCentered(s.title(), x + size / 2, y + size + 8, 2, 180, s.color(), 4);
			else p.fitted(s.title(), i == 0 ? x : x + size - p.font().width(s.title()) * p.fit(s.title(), 1.1F, 60), y + size + 4, 1.1F, 60, s.color(), 4);
		}
		if (score.length == 2) p.centered(Component.literal(score[0] + " : " + score[1]), W / 2, asks ? 30 : 74, asks ? 2.6F : 5, GOLD, 4);
		if (asks) {
			text(p, t(str(card, "text")), W / 2, 58, 1.8F, 300, 3, Style.WARM, 4);
			answers(p, card, 128, 98, age);
		} else {
			p.fittedCentered(t(str(card, "text")), W / 2, 176, 3, 440, Style.WARM, 4);
		}
	}

	// ---- big mouth

	private static void dare(Panel p, CompoundTag card, float time) {
		text(p, t(str(card, "title")), W / 2, 30, 2.4F, 452, 2, GOLD, 4);
		p.rect(12, 80, 258, 128, TILE_DARK, 2);
		p.item(str(card, "icon"), 40, 108, 44, 3);
		p.wrappedFit(t(str(card, "rules")), 70, 88, 1.45F, 192, 62, Style.WARM, 4);
		List<String> gear = Tags.strings(card, "gear");
		if (!gear.isEmpty()) p.text(tr("gear"), 20, 160, 1.1F, Style.MUTED, 4);
		for (int i = 0; i < Math.min(9, gear.size()); i++) p.item(gear.get(i), 34 + i * 27, 188, 23, 3);
		QuizView.Seat high = QuizView.seat(card.getIntOr("high", -1));
		p.rect(278, 80, 190, 128, TILE, 2);
		String unit = str(card, "unit");
		if (high == null) {
			p.centered(tr("no_bid"), 373, 128, 2, Style.MUTED, 4);
		} else {
			float hit = Style.easeBack(Math.clamp(QuizView.since(card, "bidAt") / 8, 0, 1));
			StudioRenderer.face(p, high, 290, 90, 30, 4);
			p.fitted(high.title(), 328, 99, 1.6F, 134, Style.WARM, 5);
			p.fittedCentered(Component.literal(Integer.toString(card.getIntOr("value", 0))), 373, 124, 5.4F * (1.3F - 0.3F * hit), 170, card.getIntOr("hard", 0) >= 2 ? 0xFFFF7A5A : GOLD, 5);
			p.fittedCentered(t(unit), 373, 172, 1.5F, 176, Style.WARM, 5);
			int points = card.getIntOr("points", 0);
			p.centered(tr("worth", points), 373, 190, 1.2F, Style.MUTED, 5);
		}
		QuizView.Seat doubter = QuizView.seat(card.getIntOr("doubt", -1));
		if (doubter != null) {
			boolean blink = (int) (time / 6) % 2 == 0;
			p.rect(0, 212, W, 22, blink ? 0xFFC0302A : 0xFF8A201C, 6);
			p.fittedCentered(tr("doubt_by", doubter.name()), W / 2, 217, 1.6F, 450, 0xFFFFFFFF, 7);
		} else if (card.getBooleanOr("last", false)) {
			p.fittedCentered(tr("last_word"), W / 2, 216, 1.5F, 450, 0xFFFFE2A0, 6);
		}
	}

	private static void live(Panel p, CompoundTag card, float time) {
		int target = card.getIntOr("target", 0);
		List<int[]> scores = picks(card, "scores");
		int left = (int) (card.getIntOr("ends", 0) - Math.max(time, card.getIntOr("starts", 0)));
		p.centered(Component.literal(Style.time(left)), W / 2, 34, 4, GOLD, 4);
		rows(p, scores, W / 2 - 150, 82, 300, 146, r -> r[1] + (target > 0 ? " / " + target : "") + " " + str(card, "unit"));
	}

	private static void verdict(Panel p, CompoundTag card, float age) {
		QuizView.Seat seat = QuizView.seat(card.getIntOr("seat", -1));
		boolean good = card.getBooleanOr("good", false);
		float hit = Style.easeBack(Math.clamp((age - 14) / 9, 0, 1));
		if (seat != null) {
			StudioRenderer.face(p, seat, 34, 56, 84, 3);
			p.fittedCentered(seat.title(), 76, 150, 1.9F, 130, seat.color(), 4);
		}
		p.fittedCentered(Component.literal(card.getIntOr("value", 0) + " / " + card.getIntOr("target", 0)), 306, 56, 5, 320, Style.WARM, 4);
		p.fittedCentered(t(str(card, "unit")), 306, 104, 1.7F, 320, Style.MUTED, 4);
		if (hit > 0) p.fittedCentered(tr(good ? "made_it" : "failed"), 306, 128, 4.4F * hit, 330, good ? Style.GOOD : Style.BAD, 5);
		text(p, t(str(card, "text")), W / 2, 190, 1.8F, 450, 2, Style.WARM, 4);
	}

	private static void offer(Panel p, CompoundTag card) {
		QuizView.Seat seat = QuizView.seat(card.getIntOr("seat", -1));
		if (seat != null) StudioRenderer.face(p, seat, W / 2 - 24, 32, 48, 3);
		text(p, t(str(card, "title")), W / 2, 92, 2.3F, 440, 2, GOLD, 4);
		for (int i = 0; i < 2; i++) {
			float x = i == 0 ? 24 : W / 2 + 8;
			p.rect(x, 146, 208, 60, TILE, 2);
			p.rect(x, 146, 20, 60, KEYS[i], 3);
			p.centered(Component.literal(Integer.toString(i + 1)), x + 10.5F, 168, 2, 0xFF10152A, 4);
			p.wrappedFit(t(str(card, i == 0 ? "yes" : "no")), x + 30, 154, 1.9F, 170, 46, Style.WARM, 4);
		}
	}

	// ---- laboratory

	private static void lab(Panel p, CompoundTag card, float time, float age) {
		List<String> options = Tags.strings(card, "options"), icons = Tags.strings(card, "icons");
		String unit = str(card, "unit");
		boolean solved = card.contains("solved"), number = options.isEmpty();
		int result = card.getIntOr("result", 0), max = Math.max(1, card.getIntOr("max", 1));
		text(p, t(str(card, "rules")), W / 2, 30, 1.7F, 452, 2, Style.WARM, 4);
		String ask = str(card, "ask");
		if (!ask.isEmpty() && !solved) p.fittedCentered(t(ask), W / 2, 66, 2.2F, 450, GOLD, 4);
		List<int[]> votes = solved ? picks(card, "picks") : picks(card, "votes");
		if (number) {
			p.item(str(card, "icon"), W / 2, 122, 62, 3);
			if (solved) {
				p.fittedCentered(t(amount(result, 0, unit)), W / 2, 62, 3.6F, 440, GOLD, 5);
				text(p, t(str(card, "verdict")), W / 2, 194, 1.6F, 450, 1, Style.WARM, 4);
			}
			List<int[]> sorted = new ArrayList<>(votes);
			sorted.sort(java.util.Comparator.comparingInt(a -> Math.abs(a[1] - (solved ? result : 0))));
			for (int i = 0; i < sorted.size(); i++) {
				QuizView.Seat seat = QuizView.seat(sorted.get(i)[0]);
				if (seat == null) continue;
				float x = i % 2 == 0 ? 20 : 320, y = 96 + i / 2 * 18;
				p.rect(x, y, 140, 16, TILE, 2);
				StudioRenderer.face(p, seat, x + 4, y + 3, 10, 3);
				p.fitted(seat.title(), x + 20, y + 4, 1.1F, 70, Style.WARM, 4);
				p.right(Component.literal(Integer.toString(sorted.get(i)[1])), x + 135, y + 4, 1.2F, GOLD, 4);
			}
		} else {
			int n = options.size();
			float w = Math.min(150, (W - 24 - 8 * (n - 1)) / n), left = W / 2 - (n * w + (n - 1) * 8) / 2;
			for (int i = 0; i < n; i++) {
				float x = left + i * (w + 8), in = Style.easeOut((age - 6 - i * 4) / 10);
				boolean good = solved && (result >> i & 1) == 1;
				p.rect(x, 88 + (1 - in) * 14, w, 106, good ? 0xFFB8FFC4 : 0xFF33427A, 2);
				p.rect(x + 1.5F, 89.5F + (1 - in) * 14, w - 3, 103, solved ? good ? 0xFF2A7F43 : TILE_DARK : TILE, 3);
				p.rect(x + 1.5F, 89.5F + (1 - in) * 14, w - 3, 3, KEYS[i % KEYS.length], 4);
				p.centered(Component.literal(Integer.toString(i + 1)), x + 12, 98, 1.5F, KEYS[i % KEYS.length], 5);
				if (i < icons.size() && !icons.get(i).isEmpty()) p.item(icons.get(i), x + w / 2, 124, 46, 4);
				p.fittedCentered(t(options.get(i)), x + w / 2, 156, 1.6F, w - 10, Style.WARM, 5);
				List<Integer> here = new ArrayList<>();
				for (int[] vote : votes) if (vote[1] == i) here.add(vote[0]);
				for (int k = 0; k < here.size(); k++) {
					QuizView.Seat seat = QuizView.seat(here.get(k));
					if (seat != null) StudioRenderer.face(p, seat, x + w / 2 - here.size() * 7 + k * 14 + 1.5F, 177, 11, 5);
				}
			}
			if (solved) text(p, t(result == 0 ? tr("undecided").getString() : str(card, "verdict")), W / 2, 66, 1.8F, 450, 1, GOLD, 5);
		}
		int count = card.getIntOr("count", 0);
		if (count > 0) p.centered(Component.literal(Integer.toString(count)), W / 2, 100, 9, 0xFFFFFFFF, 8);
		info(p, card, 206);
	}

	private static void table(Panel p, CompoundTag card) {
		String unit = str(card, "unit");
		rows(p, picks(card, "rows"), W / 2 - 170, 40, 340, 180, r -> r[1] + (unit.isEmpty() ? "" : " " + unit) + (r.length > 2 ? "   +" + r[2] : ""));
	}

	// ---- the end

	private static void podium(Panel p, CompoundTag card, float age) {
		QuizView.Seat seat = QuizView.seat(card.getIntOr("seat", -1));
		if (seat == null) return;
		int place = card.getIntOr("place", 1);
		int metal = new int[] {0xFFFFD25A, 0xFFDDE3EE, 0xFFD98A4E}[Math.clamp(place - 1, 0, 2)];
		float in = Style.easeBack(Math.clamp((age - 5) / 14, 0, 1));
		p.centered(tr("place", place), W / 2, 34, 3, metal, 4);
		StudioRenderer.face(p, seat, W / 2 - 42 * in, 112 - 42 * in, 84 * in, 3);
		p.fittedCentered(seat.title(), W / 2, 166, 3.6F, 440, Style.WARM, 4);
		p.centered(tr("points", card.getIntOr("points", 0)), W / 2, 206, 2, GOLD, 4);
	}

	private static void award(Panel p, CompoundTag card, float age) {
		QuizView.Seat seat = QuizView.seat(card.getIntOr("seat", -1));
		if (seat == null) return;
		StudioRenderer.face(p, seat, 40, 60, 100, 3);
		p.fittedCentered(seat.title(), 90, 172, 2, 150, seat.color(), 4);
		if (age < 10) return;
		p.item(str(card, "icon"), 310, 76, 50 * Style.easeBack(Math.clamp((age - 10) / 10, 0, 1)), 3);
		float y = text(p, t(str(card, "title")), 310, 112, 2.8F, 300, 2, GOLD, 4);
		text(p, t(str(card, "why")), 310, y + 8, 1.7F, 300, 2, Style.WARM, 4);
	}

	/** Fixed order of numbers, the same on every client. */
	static List<Integer> shuffled(int count, int seed) {
		List<Integer> list = new ArrayList<>();
		for (int i = 0; i < count; i++) list.add(i);
		Collections.shuffle(list, new Random(seed));
		return list;
	}

}
