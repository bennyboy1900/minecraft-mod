package dev.lockout.client.quiz;

import dev.lockout.client.Style;
import dev.lockout.client.ui.Panel;
import dev.lockout.quiz.QuizText;
import dev.lockout.quiz.Tags;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static dev.lockout.client.quiz.QuizScreen.GOLD;
import static dev.lockout.client.quiz.QuizScreen.KEYS;
import static dev.lockout.client.quiz.QuizScreen.PAINT;
import static dev.lockout.client.quiz.QuizScreen.TILE;
import static dev.lockout.client.quiz.QuizScreen.TILE_DARK;
import static dev.lockout.client.quiz.QuizScreen.W;
import static dev.lockout.client.quiz.QuizScreen.picks;
import static dev.lockout.client.quiz.QuizScreen.rows;
import static dev.lockout.client.quiz.QuizScreen.text;

/** The eighteen games on the big screen. The rules live on the server, this only paints them. */
final class Games {
	private static final int CELL = 0xFF2A3666, CELL_IN = 0xFF151D3C;

	private Games() {
	}

	private static Component t(String text) {
		return QuizText.of(text);
	}

	static void draw(Panel p, CompoundTag card, float time, float age) {
		String text = card.getStringOr("text", "");
		switch (card.getStringOr("game", "")) {
			case "pixel" -> pixel(p, card, text);
			case "shuffle" -> shuffle(p, card, time);
			case "count" -> count(p, card, text, time);
			case "reaction" -> reaction(p, card, time);
			case "bar" -> bar(p, card, text, time);
			case "stopwatch" -> stopwatch(p, card, text);
			case "difference" -> difference(p, card, text);
			case "inventory" -> inventory(p, card, text, time, age);
			case "shadow" -> shadow(p, card, age);
			case "puzzle" -> puzzle(p, card, age);
			case "recipes" -> recipes(p, card, text);
			case "cards" -> cards(p, card, text, time);
			case "crowds" -> crowds(p, card, text, time);
			case "sequence" -> sequence(p, card, text);
			case "minefield" -> minefield(p, card, text, time);
			case "streak" -> streak(p, card, text, time);
			case "race" -> race(p, card, text, time);
			case "colors" -> colors(p, card, text, time);
			default -> {
			}
		}
	}

	private static void cell(Panel p, float x, float y, float size, int edge, int inside) {
		p.rect(x, y, size, size, edge, 2);
		p.rect(x + 1.5F, y + 1.5F, size - 3, size - 3, inside, 3);
	}

	// ---- memory

	private static void pixel(Panel p, CompoundTag card, String text) {
		int bits = card.contains("truth") ? card.getIntOr("truth", 0) : card.getIntOr("bits", 0);
		boolean hidden = card.getBooleanOr("hide", false) && !card.contains("truth");
		int mine = hidden ? QuizInput.bits() : 0;
		for (int i = 0; i < 9; i++) {
			float x = W / 2 - 88 + i % 3 * 60, y = 44 + i / 3 * 60;
			boolean on = (bits >> i & 1) == 1, own = (mine >> i & 1) == 1;
			cell(p, x, y, 56, CELL, on ? GOLD : own ? 0xFF5C94FF : CELL_IN);
			if (hidden) p.centered(Component.literal(Integer.toString(i + 1)), x + 29, y + 20, 2, own ? 0xFFFFFFFF : 0xFF4A588C, 4);
		}
		p.fittedCentered(hidden ? Component.translatable("lockout.quiz.pixel") : t(text), 78, 120, 1.6F, 130, Style.WARM, 4);
	}

	private static void shuffle(Panel p, CompoundTag card, float time) {
		int n = Math.max(1, card.getIntOr("boxes", 4)), start = card.getIntOr("start", 0), each = Math.max(1, card.getIntOr("each", 10));
		List<int[]> swaps = picks(card, "swaps");
		float since = QuizView.since(card, "swapAt"), shown = QuizView.cardAge();
		int[] at = new int[n];
		for (int i = 0; i < n; i++) at[i] = i;
		int done = since < 0 ? 0 : Math.min(swaps.size(), (int) (since / each));
		for (int k = 0; k < done; k++) for (int i = 0; i < n; i++) at[i] = at[i] == swaps.get(k)[0] ? swaps.get(k)[1] : at[i] == swaps.get(k)[1] ? swaps.get(k)[0] : at[i];
		float gap = Math.min(92, 440F / n), t = since < 0 || done >= swaps.size() ? 0 : Style.easeInOut(since / each - done);
		boolean solved = card.contains("truth");
		for (int i = 0; i < n; i++) {
			float x = slot(n, gap, at[i]), y = 142;
			if (t > 0) {
				int[] swap = swaps.get(done);
				int to = at[i] == swap[0] ? swap[1] : at[i] == swap[1] ? swap[0] : -1;
				if (to >= 0) {
					x = Mth.lerp(t, x, slot(n, gap, to));
					y += (at[i] < to ? -1 : 1) * 30 * Mth.sin(t * Mth.PI);
				}
			}
			boolean has = i == start;
			float up = solved && has ? 46 * Style.easeOut(QuizView.since(card, "solved") / 10) : since < 0 && has ? 46 * Math.clamp((44 - shown) / 8, 0, 1) * Math.clamp(shown / 6, 0, 1) : 0;
			if (has && up > 4) p.item(card.getStringOr("item", "diamond"), x, y + 4, 34, 3);
			p.item("chest", x, y - up, 60, 5);
		}
		boolean asks = since >= 0 && done >= swaps.size();
		for (int i = 0; i < n; i++) if (asks || solved) p.centered(Component.literal(Integer.toString(i + 1)), slot(n, gap, i), 190, 2.6F, solved && card.getIntOr("truth", -1) == i ? Style.GOOD : KEYS[i], 4);
		p.fittedCentered(Component.translatable(asks ? "lockout.quiz.where" : "lockout.quiz.watch"), W / 2, 36, 2, 440, Style.WARM, 4);
	}

	private static float slot(int n, float gap, int i) {
		return W / 2 + (i - (n - 1) / 2F) * gap;
	}

	private static void inventory(Panel p, CompoundTag card, String text, float time, float age) {
		List<String> slots = Tags.strings(card, "slots");
		int[] counts = Tags.ints(card, "counts");
		boolean covered = card.getBooleanOr("covered", false), asks = card.contains("answers");
		float size = asks ? 24 : 40, x0 = W / 2 - 4.5F * size, y0 = asks ? 28 : 58;
		for (int i = 0; i < slots.size(); i++) {
			float x = x0 + i % 9 * size, y = y0 + i / 9 * size;
			cell(p, x, y, size - 2, CELL, CELL_IN);
			if (covered) p.centered(Component.literal("?"), x + size / 2, y + size * 0.24F, size / 18, 0xFF3A4678, 4);
			else if (!slots.get(i).isEmpty()) {
				p.item(slots.get(i), x + size / 2 - 1, y + size / 2 - 1, size * 0.7F, 4);
				if (i < counts.length && counts[i] > 1) p.right(Component.literal(Integer.toString(counts[i])), x + size - 4, y + size * 0.56F, size / 26, 0xFFFFFFFF, 7);
			}
		}
		if (!asks) {
			p.centered(Component.literal(Integer.toString((int) Math.ceil(Math.max(0, card.getIntOr("until", 0) - time) / 20))), W / 2, 190, 3.4F, GOLD, 4);
			return;
		}
		text(p, t(text), W / 2, 104, 1.9F, 450, 1, Style.WARM, 4);
		QuizScreen.answers(p, card, 126, 100, age);
	}

	private static void cards(Panel p, CompoundTag card, String text, float time) {
		List<String> list = Tags.strings(card, "cards");
		boolean hidden = card.getBooleanOr("hidden", false);
		int truth = card.contains("truth") ? card.getIntOr("truth", -1) : -1;
		for (int i = 0; i < list.size(); i++) {
			float x = W / 2 - 152 + i % 4 * 78, y = 62 + i / 4 * 78;
			boolean open = !hidden || truth == i;
			cell(p, x, y, 70, open ? GOLD : CELL, open ? 0xFFECE4CF : 0xFF22336E);
			if (open) p.item(list.get(i), x + 35, y + 35, 46, 4);
			else p.centered(Component.literal(Integer.toString(i + 1)), x + 36, y + 24, 3, KEYS[i % KEYS.length], 4);
		}
		if (hidden) p.fittedCentered(t(text), W / 2, 32, 2.1F, 440, Style.WARM, 4);
		else p.centered(Component.literal(Integer.toString((int) Math.ceil(Math.max(0, card.getIntOr("until", 0) - time) / 20))), W / 2, 28, 3, GOLD, 4);
	}

	private static void sequence(Panel p, CompoundTag card, String text) {
		int[] colors = Tags.ints(card, "colors");
		float since = QuizView.since(card, "playAt");
		int each = Math.max(1, card.getIntOr("each", 14)), lit = -1;
		if (colors.length > 0 && since >= 0) {
			int k = (int) (since / each);
			if (k < colors.length && since % each < each - 4) lit = colors[k];
		}
		int[] own = QuizView.ask().getIntArray("own").orElse(new int[0]);
		for (int i = 0; i < 4; i++) {
			float x = W / 2 - 92 + i % 2 * 96, y = 48 + i / 2 * 90;
			boolean on = lit == i;
			p.rect(x, y, 88, 82, on ? 0xFFFFFFFF : CELL, 2);
			p.rect(x + 3, y + 3, 82, 76, on ? PAINT[i] : Style.mix(PAINT[i], 0xFF0A0E1C, 0.72F), 3);
			p.centered(Component.literal(Integer.toString(i + 1)), x + 45, y + 30, 2.6F, on ? 0xFF10152A : 0xFF8A94B8, 4);
		}
		p.fittedCentered(t(text), 76, 120, 1.8F, 120, Style.WARM, 4);
		if (own.length > 2 && card.contains("input")) p.centered(Component.literal(own[1] == 1 ? "\u2716" : own[2] + " / " + card.getIntOr("input", 0)), 76, 150, 2.4F, own[1] == 1 ? Style.BAD : GOLD, 4);
		progress(p, card, 372, 48, 98, 172);
	}

	/** How far everybody is. */
	private static void progress(Panel p, CompoundTag card, float x, float y, float w, float h) {
		List<int[]> list = new ArrayList<>(picks(card, "rows"));
		list.sort(java.util.Comparator.comparingInt((int[] a) -> -a[1]));
		rows(p, list, x, y, w, h, r -> Integer.toString(r[1]));
	}

	// ---- one press

	private static void reaction(Panel p, CompoundTag card, float time) {
		String lamp = card.getStringOr("lamp", "red");
		int color = switch (lamp) {
			case "green" -> 0xFF3FD35A;
			case "blue" -> 0xFF3F7BFF;
			default -> 0xFFE0382E;
		};
		boolean solved = card.contains("solved");
		float x = solved ? 130 : W / 2, r = solved ? 56 : 78;
		for (int i = 0; i < 5; i++) {
			// A round lamp out of stripes.
			for (int k = -12; k <= 12; k++) {
				float y = k / 12.5F * (r - i * 3), half = Mth.sqrt(Math.max(0, (r - i * 3) * (r - i * 3) - y * y));
				p.rect(x - half, 130 + y - r / 25, half * 2, r / 11.5F, i == 0 ? 0xFF05070F : Style.mix(color, 0xFFFFFFFF, i * 0.09F), 2 + i);
				if (i > 0 && !lamp.equals("green") && i > 2) break;
			}
		}
		if (!solved) p.fittedCentered(Component.translatable("lockout.quiz." + (lamp.equals("green") ? "now" : lamp.equals("blue") ? "not_yet" : "wait")), W / 2, 112, lamp.equals("green") ? 5 : 2.6F, 140, 0xFFFFFFFF, 8);
		else rows(p, picks(card, "rows"), 220, 40, 246, 186, a -> a[1] == -1 ? Component.translatable("lockout.quiz.too_early").getString() : a[1] < 0 ? "-" : a[1] + " ms");
	}

	/** The same line as on the server. */
	static float position(float age, int period) {
		float t = age % (2F * period) / period, q = t < 1 ? t : 2 - t;
		return q * q * (3 - 2 * q) * 100;
	}

	private static void bar(Panel p, CompoundTag card, String text, float time) {
		int middle = card.getIntOr("middle", 50), period = Math.max(1, card.getIntOr("period", 60));
		float x = 30, w = 420, y = 108;
		p.rect(x - 3, y - 3, w + 6, 40, 0xFF33427A, 2);
		p.rect(x, y, w, 34, 0xFF6B1F24, 3);
		zone(p, x, y, w, middle, 14, 0xFFC98A2B);
		zone(p, x, y, w, middle, 6, 0xFF63B548);
		zone(p, x, y, w, middle, 2, 0xFFD5FFB8);
		boolean solved = card.contains("solved");
		float since = QuizView.since(card, "barAt");
		List<int[]> rows = picks(card, "rows");
		if (solved) {
			for (int i = 0; i < rows.size(); i++) {
				QuizView.Seat seat = QuizView.seat(rows.get(i)[0]);
				if (seat == null) continue;
				float at = x + rows.get(i)[1] / 100F * w;
				p.rect(at - 1, y - 8 - i % 3 * 14, 2, 42 + i % 3 * 14, seat.color(), 6);
				StudioRenderer.face(p, seat, at - 6, y - 22 - i % 3 * 14, 12, 7);
			}
		} else if (since >= 0) {
			float at = x + position(since, period) / 100 * w;
			p.rect(at - 2, y - 8, 4, 50, 0xFFFFFFFF, 7);
		}
		p.fittedCentered(text.isEmpty() ? Component.translatable("lockout.quiz.stop") : t(text), W / 2, 176, 2.6F, 400, Style.WARM, 4);
	}

	private static void zone(Panel p, float x, float y, float w, int middle, int reach, int color) {
		float from = Math.max(0, middle - reach) / 100F, to = Math.min(100, middle + reach) / 100F;
		p.rect(x + from * w, y, (to - from) * w, 34, color, reach > 10 ? 4 : reach > 4 ? 5 : 6);
	}

	private static void stopwatch(Panel p, CompoundTag card, String text) {
		float since = QuizView.since(card, "clockAt");
		if (card.contains("solved")) {
			p.centered(Component.literal("10,00 s"), W / 2, 32, 2.6F, GOLD, 4);
			List<int[]> list = new ArrayList<>(picks(card, "rows"));
			list.sort(java.util.Comparator.comparingInt(a -> Math.abs(a[1] - 1000)));
			rows(p, list, W / 2 - 140, 64, 280, 164, r -> String.format(java.util.Locale.GERMANY, "%.2f s", r[1] / 100F));
			return;
		}
		String shown = since < 0 ? "0,0" : since < 80 ? String.format(java.util.Locale.GERMANY, "%.1f", since / 20) : "?";
		p.centered(Component.literal(shown), W / 2, 84, 8, since >= 80 ? 0xFF4A588C : GOLD, 4);
		p.fittedCentered(text.isEmpty() ? Component.translatable("lockout.quiz.ten") : t(text), W / 2, 184, 2, 420, Style.WARM, 4);
	}

	// ---- look closely

	private static void difference(Panel p, CompoundTag card, String text) {
		int truth = card.contains("truth") ? card.getIntOr("truth", 0) : 0, mine = truth == 0 ? QuizInput.bits() : 0;
		for (int side = 0; side < 2; side++) {
			List<String> cells = Tags.strings(card, side == 0 ? "left" : "right");
			for (int i = 0; i < cells.size(); i++) {
				float x = (side == 0 ? 34 : 266) + i % 3 * 60, y = 48 + i / 3 * 60;
				boolean bad = (truth >> i & 1) == 1, own = side == 1 && (mine >> i & 1) == 1;
				cell(p, x, y, 56, bad ? Style.GOOD : own ? 0xFF5C94FF : CELL, bad ? 0xFF1F5A32 : own ? 0xFF22407E : CELL_IN);
				p.item(cells.get(i), x + 28, y + 28, 38, 4);
				if (side == 1) p.text(Component.literal(Integer.toString(i + 1)), x + 4, y + 4, 1, 0xFF8A94B8, 7);
			}
		}
		p.fittedCentered(t(text), W / 2, 30, 1.6F, 300, Style.WARM, 4);
	}

	private static void shadow(Panel p, CompoundTag card, float age) {
		p.rect(26, 34, 184, 184, GOLD, 2);
		p.rect(28, 36, 180, 180, 0xFFE8D9B0, 3);
		Shapes.draw(p, card.getStringOr("shape", ""), 118, 126, 150, !card.contains("truth"), 4);
		p.centered(Component.translatable("lockout.quiz.what"), 340, 36, 2, GOLD, 4);
		Cards.column(p, Tags.strings(card, "answers"), card, 224, 66, 242, 150, age);
	}

	private static void puzzle(Panel p, CompoundTag card, float age) {
		Identifier texture = Cards.texture(card.getStringOr("texture", ""));
		float part = Cards.strip(texture), since = QuizView.since(card, "start");
		int ticks = Math.max(1, card.getIntOr("ticks", 300)), open = card.contains("truth") ? 16 : since < 0 ? 0 : Math.min(15, 1 + (int) (since / ticks * 14));
		List<Integer> order = Cards.shuffled(16, card.getIntOr("seed", 0));
		p.rect(26, 34, 184, 184, GOLD, 2);
		p.rect(28, 36, 180, 180, 0xFF1A2450, 3);
		for (int k = 0; k < 16; k++) {
			int i = order.get(k), cx = i % 4, cy = i / 4;
			if (k < open) p.picture(texture, 28 + cx * 45, 36 + cy * 45, 45, 45, cx / 4F, cy / 4F * part, (cx + 1) / 4F, (cy + 1) / 4F * part, -1, 4);
			else p.centered(Component.literal("?"), 51 + cx * 45, 50 + cy * 45, 2, 0xFF33427A, 4);
		}
		p.centered(Component.translatable("lockout.quiz.what"), 340, 32, 2, GOLD, 4);
		Cards.column(p, Tags.strings(card, "answers"), card, 224, 56, 242, 166, age);
	}

	private static void recipes(Panel p, CompoundTag card, String text) {
		List<String> cells = Tags.strings(card, "cells"), results = Tags.strings(card, "results"), fixed = Tags.strings(card, "fixed");
		int truth = card.contains("truth") ? card.getIntOr("truth", -1) : -1;
		p.fittedCentered(t(text), W / 2, 30, 2, 440, Style.WARM, 4);
		for (int i = 0; i < 3; i++) {
			float x = 14 + i * 154;
			boolean bad = truth == i;
			p.rect(x, 56, 144, 164, bad ? Style.BAD : 0xFF33427A, 1);
			p.rect(x + 1.5F, 57.5F, 141, 161, bad ? 0xFF4A1C22 : truth >= 0 ? TILE_DARK : TILE, 2);
			Cards.grid(p, bad && !fixed.isEmpty() ? fixed : cells, bad && !fixed.isEmpty() ? 0 : i * 9, x + 27, 64, 28);
			p.centered(Component.literal(Integer.toString(i + 1)), x + 14, 66, 2, KEYS[i], 5);
			if (i < results.size()) p.item(results.get(i), x + 72, 186, 46, 4);
		}
	}

	// ---- many things

	private static void count(Panel p, CompoundTag card, String text, float time) {
		String wanted = card.getStringOr("item", "");
		if (card.contains("truth")) {
			p.item(wanted, W / 2 - 60, 74, 60, 3);
			p.text(Component.literal(Integer.toString(card.getIntOr("truth", 0))), W / 2 - 10, 48, 6, GOLD, 4);
			List<int[]> tips = new ArrayList<>(picks(card, "tips"));
			tips.sort(java.util.Comparator.comparingInt(a -> Math.abs(a[1] - card.getIntOr("truth", 0))));
			rows(p, tips, W / 2 - 120, 112, 240, 116, r -> Integer.toString(r[1]));
			return;
		}
		List<String> flying = Tags.strings(card, "flying");
		float since = QuizView.since(card, "flyAt");
		int all = card.getIntOr("flyTicks", 200);
		if (since < 0 || since > all + 4) {
			p.item(wanted, W / 2, 112, 84, 3);
			p.fittedCentered(t(text), W / 2, 180, 2.2F, 440, Style.WARM, 4);
			return;
		}
		Random random = new Random(card.getIntOr("seed", 0));
		for (int i = 0; i < flying.size(); i++) {
			float from = i / (float) flying.size() * (all - 62), lane = random.nextInt(5), sway = random.nextFloat() * 6, t = (since - from) / 60;
			boolean left = random.nextBoolean();
			if (t < 0 || t > 1) continue;
			float x = (left ? t : 1 - t) * (W - 40) + 20;
			p.item(flying.get(i), x, 52 + lane * 38 + 7 * Mth.sin(since * 0.12F + sway), 32, 3 + i % 4);
		}
	}

	private static void crowds(Panel p, CompoundTag card, String text, float time) {
		p.rect(W / 2 - 1, 30, 2, 200, 0xFF33427A, 3);
		boolean solved = card.contains("truth"), shown = card.contains("item") && (solved || card.getIntOr("until", 0) > time);
		if (!card.contains("item")) {
			p.fittedCentered(t(text), W / 2, 100, 3, 440, Style.WARM, 5);
			return;
		}
		for (int side = 0; side < 2; side++) {
			int n = card.getIntOr(side == 0 ? "left" : "right", 0);
			float x0 = side == 0 ? 6 : W / 2 + 6;
			if (shown) {
				List<Integer> spots = Cards.shuffled(48, card.getIntOr("seed", 0) + side);
				for (int i = 0; i < Math.min(48, n); i++) {
					int s = spots.get(i);
					p.item(card.getStringOr("item", ""), x0 + 16 + s % 8 * 28 + (s * 7 % 9 - 4), 46 + s / 8 * 30 + (s * 5 % 7 - 3), 23, 3);
				}
			} else {
				p.centered(Component.literal(side == 0 ? "1" : "2"), x0 + 112, 96, 6, KEYS[side], 4);
			}
			if (solved) p.centered(Component.literal(Integer.toString(n)), x0 + 112, 92, 6, card.getIntOr("truth", -1) == side ? Style.GOOD : 0xFFC8CEE4, 9);
		}
	}

	// ---- everybody at their own speed

	private static float clock(Panel p, CompoundTag card, float time) {
		float left = card.getIntOr("until", 0) - time;
		if (!card.contains("solved") && left > 0) p.text(Component.literal(Style.time((int) left)), 14, 32, 1.8F, GOLD, 4);
		return left;
	}

	private static boolean own(CompoundTag card) {
		return QuizView.ask().getBooleanOr("quick", false) && !card.contains("solved");
	}

	private static boolean blocked(float time) {
		return QuizView.ask().getIntOr("blocked", 0) > time;
	}

	private static void minefield(Panel p, CompoundTag card, String text, float time) {
		int[] path = Tags.ints(card, "path"), own = Tags.ints(QuizView.ask(), "own");
		boolean show = path.length > 0;
		int at = own.length > 0 ? own[0] : -1;
		float cell = 26, x0 = W / 2 - 2.5F * cell, y0 = 34;
		for (int row = 0; row < 7; row++) for (int k = 0; k < 5; k++) {
			float x = x0 + k * cell, y = y0 + (6 - row) * cell;
			boolean safe = show && row < path.length && path[row] == k, here = own(card) && row == at;
			cell(p, x, y, cell - 2, here ? 0xFFFFFFFF : CELL, safe ? 0xFF3FA657 : here ? blocked(time) ? 0xFFA83A36 : 0xFF33509E : row < at ? 0xFF1F5A32 : CELL_IN);
			if (here) p.centered(Component.literal(Integer.toString(k + 1)), x + cell / 2, y + 6, 1.4F, Style.WARM, 4);
		}
		p.fittedCentered(show ? Component.translatable("lockout.quiz.path") : t(text), 82, 116, 1.7F, 140, Style.WARM, 4);
		clock(p, card, time);
		progress(p, card, 340, 36, 128, 190);
	}

	private static void streak(Panel p, CompoundTag card, String text, float time) {
		clock(p, card, time);
		CompoundTag ask = QuizView.ask();
		List<String> pair = Tags.strings(ask, "pair"), names = Tags.strings(ask, "names");
		if (own(card) && pair.size() == 2 && names.size() == 3) {
			p.fittedCentered(t(text), 172, 34, 1.7F, 240, Style.MUTED, 4);
			for (int i = 0; i < 2; i++) {
				float x = 14 + i * 162;
				p.rect(x, 58, 154, 130, blocked(time) ? 0xFF5A2024 : TILE, 2);
				p.item(pair.get(i), x + 77, 104, 60, 3);
				p.fittedCentered(t(names.get(i)), x + 77, 142, 1.7F, 146, Style.WARM, 4);
				p.fittedCentered(t(i == 0 ? names.get(2) : "?"), x + 77, 162, 2.1F, 146, GOLD, 4);
			}
			p.centered(Component.translatable("lockout.quiz.more_less"), 172, 200, 1.6F, Style.WARM, 4);
			progress(p, card, 344, 36, 126, 190);
		} else {
			progress(p, card, W / 2 - 130, 44, 260, 180);
		}
	}

	private static void race(Panel p, CompoundTag card, String text, float time) {
		clock(p, card, time);
		int goal = Math.max(1, card.getIntOr("goal", 24));
		int next = QuizView.ask().getIntOr("next", -1);
		if (own(card) && next >= 0) {
			p.rect(W / 2 - 34, 30, 68, 68, blocked(time) ? 0xFFA83A36 : KEYS[next], 3);
			p.centered(Component.literal(Integer.toString(next + 1)), W / 2 + 3, 40, 6, 0xFF10152A, 4);
		} else if (own(card)) {
			p.centered(Component.translatable("lockout.quiz.done"), W / 2, 50, 3, Style.GOOD, 4);
		}
		List<int[]> rows = picks(card, "rows");
		float h = Math.min(24, 120F / Math.max(1, rows.size()));
		for (int i = 0; i < rows.size(); i++) {
			QuizView.Seat seat = QuizView.seat(rows.get(i)[0]);
			if (seat == null) continue;
			float y = 106 + i * h, x = 20 + 410F * Math.min(1, rows.get(i)[1] / (float) goal);
			p.rect(20, y + h / 2 - 1.5F, 424, 3, 0xFF33427A, 2);
			p.rect(20, y + h / 2 - 1.5F, x - 20, 3, seat.color(), 3);
			StudioRenderer.face(p, seat, x - 2, y + 2, h - 5, 4);
		}
		for (int k = 0; k < 10; k++) p.rect(446, 106 + k * 12, 6, 6, k % 2 == 0 ? 0xFFFFFFFF : 0xFF222222, 3);
	}

	private static void colors(Panel p, CompoundTag card, String text, float time) {
		clock(p, card, time);
		int next = QuizView.ask().getIntOr("next", -1);
		if (own(card) && next >= 0) {
			p.fittedCentered(Component.translatable("lockout.quiz.color." + next / 4), 172, 74, 8, 310, blocked(time) ? 0xFF555A66 : PAINT[next % 4], 4);
			p.fittedCentered(t(text), 172, 156, 1.6F, 320, Style.MUTED, 4);
			for (int i = 0; i < 4; i++) {
				p.rect(22 + i * 78, 184, 70, 32, PAINT[i], 3);
				p.centered(Component.literal(Integer.toString(i + 1)), 58 + i * 78, 192, 2, 0xFF10152A, 4);
			}
			progress(p, card, 344, 36, 126, 190);
		} else {
			progress(p, card, W / 2 - 130, 44, 260, 180);
		}
	}
}
