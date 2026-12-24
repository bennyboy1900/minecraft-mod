package dev.lockout.client.quiz;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Panel;
import dev.lockout.quiz.QuizText;
import dev.lockout.quiz.Studio;
import dev.lockout.quiz.Tags;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The big screen above the stage: the frame, and one picture for every kind of card. 480 by 240 pixels, few words, large. */
final class QuizScreen {
	static final float W = 480, H = 240;
	static final int BACK = 0xFF090D1C, TILE = 0xFF182142, TILE_DARK = 0xFF10162C, EDGE = 0xFF33427A, GOLD = 0xFFFFC850;
	/** One colour for every answer, the same on the screen and in the hand. */
	static final int[] KEYS = {0xFFFFC23D, 0xFF5C94FF, 0xFFB07CFF, 0xFF45CFA8, 0xFFFF8F5A, 0xFFF07DBB, 0xFF9AD84F, 0xFF6FD6F2, 0xFFD8D8E8};
	/** Red, blue, green, yellow of the colour games. */
	static final int[] PAINT = {0xFFFF5A4C, 0xFF5C94FF, 0xFF5BD264, 0xFFFFD84A};
	private static final Panel PANEL = new Panel(Studio.SCREEN, 0, W, H, (float) (W / Studio.SCREEN_WIDTH), 0.03F);
	private static final float FRAME = 0.55F;

	private QuizScreen() {
	}

	private static float raised;
	private static long raisedAt;

	/** Goes up under the ceiling while the gates are open, and comes back down in front of them when there is something to read. */
	static double lifted() {
		boolean read = QuizView.data().getCompoundOrEmpty("cam").getStringOr("shot", "").equals("screen");
		long now = System.nanoTime();
		float seconds = Math.min(0.1F, (now - raisedAt) / 1e9F);
		raisedAt = now;
		if (!read) raised = Math.min(1, raised + seconds / 2);
		// Behind a cut nobody sees it travel. Who looks with their own eyes does.
		else raised = QuizCamera.own() ? Math.max(0, raised - seconds / 2) : 0;
		return 13.4 * StudioRenderer.gates() * raised;
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		Vec3 at = Studio.SCREEN.add(0, lifted(), 0);
		float w = (float) Studio.SCREEN_WIDTH / 2, h = (float) Studio.SCREEN_HEIGHT / 2;
		int glow = StudioRenderer.color();
		Mesh.draw(pose, out, camera, at, 0, LightCoordsUtil.pack(13, 0), m -> {
			m.at();
			m.box(-w - FRAME, -h - FRAME, -0.9F, w + FRAME, h + FRAME, -0.12F, 0xFF151927);
			for (int s = -1; s <= 1; s += 2) {
				m.box(-w - FRAME, s * (h + FRAME / 2) - FRAME / 2, -0.12F, w + FRAME, s * (h + FRAME / 2) + FRAME / 2, 0.25F, 0xFFD9A63A);
				m.box(s * (w + FRAME / 2) - FRAME / 2, -h, -0.12F, s * (w + FRAME / 2) + FRAME / 2, h, 0.25F, 0xFFD9A63A);
				m.box(-w, s * (h + 0.06F) - 0.06F, -0.1F, w, s * (h + 0.06F) + 0.06F, 0.3F, glow, Mesh.GLOW);
				m.box(s * (w + 0.06F) - 0.06F, -h, -0.1F, s * (w + 0.06F) + 0.06F, h, 0.3F, glow, Mesh.GLOW);
				m.box(s * 11 - 0.12F, h, -0.7F, s * 11 + 0.12F, 23, -0.46F, 0xFF3A4050);
			}
		});
		PANEL.move(at);
		PANEL.begin(pose, out, camera, seconds, 0);
		paint(PANEL);
		PANEL.end();
	}

	/** Everything on the screen. Also used by the test console and the trailer. */
	private static void paint(Panel p) {
		float time = QuizView.now(), age = QuizView.cardAge();
		CompoundTag card = QuizView.card();
		String type = QuizView.type();
		p.rect(0, 0, W, H, BACK, 0);
		// A calm pattern behind everything: slanted beams that wander slowly.
		int glow = StudioRenderer.color();
		for (int i = 0; i < 6; i++) {
			float x = Mth.positiveModulo(i * 96 + time * 0.25F, 576) - 60;
			for (int k = 0; k < 6; k++) {
				float left = Math.clamp(x + k * 7, 0, W), right = Math.clamp(x + k * 7 + 26, 0, W);
				if (right > left) p.rect(left, H - (k + 1) * 40, right - left, 40, Style.alpha(glow, 0.035F + 0.02F * (i % 3)), 0);
			}
		}
		if (type.isEmpty() || type.equals("title")) {
			title(p, card, time, age);
		} else {
			header(p, card, type);
			Cards.draw(p, type, card, time, age);
			clock(p, time);
		}
		// Every new card pushes the old one away behind a golden edge.
		float t = Math.clamp(age / 9, 0, 1);
		if (t < 1) {
			float x = W * Style.easeInOut(t);
			p.rect(x, 0, W - x, H, 0xFF141E45, 12);
			p.rect(x, 0, Math.min(5, W - x), H, GOLD, 13);
		}
	}

	private static void title(Panel p, CompoundTag card, float time, float age) {
		String text = card.getStringOr("text", "Q U I Z");
		boolean logo = text.equals("Q U I Z");
		float in = Style.easeBack(Math.clamp((age - 6) / 16, 0, 1));
		if (logo) sign(p, W / 2, 96, 1.25F * in, time);
		else p.fittedCentered(QuizText.of(text), W / 2, 78, 6.5F, 440, GOLD, 4);
		float line = 130 * Style.easeOut((age - 14) / 14);
		p.rect(W / 2 - line, 170, line * 2, 2, GOLD, 3);
		String sub = card.getStringOr("sub", "");
		if (!sub.isEmpty() && age > 16) p.fittedCentered(QuizText.of(sub), W / 2, 180, 2.3F, 420, Style.WARM, 4);
	}

	/** The logo: four tiles, the Q with its golden ring. */
	static void sign(Panel p, float x, float y, float size, float time) {
		if (size <= 0.02F) return;
		String word = "QUIZ";
		float w = 62 * size, gap = 7 * size;
		for (int i = 0; i < 4; i++) {
			float left = x - 2 * w - 1.5F * gap + i * (w + gap), up = Mth.sin(time * 0.05F + i * 0.7F) * 1.6F * size, top = y - w / 2 - 6 * size + up;
			boolean first = i == 0;
			p.rect(left, top + 4 * size, w, w * 1.18F, 0xFF05070F, 1);
			p.rect(left, top, w, w * 1.18F, first ? GOLD : 0xFF223066, 2);
			p.rect(left + 2.5F * size, top + 2.5F * size, w - 5 * size, w * 1.18F - 5 * size, first ? 0xFFF0B63C : 0xFF18234E, 3);
			p.rect(left + 2.5F * size, top + 2.5F * size, w - 5 * size, 3 * size, first ? 0xFFFFE6A8 : 0xFF3C55A8, 4);
			p.centered(Component.literal(word.substring(i, i + 1)), left + w / 2 + 3 * size, top + 13 * size, 6 * size, first ? 0xFF161B33 : Style.WARM, 5);
		}
	}

	private static void header(Panel p, CompoundTag card, String type) {
		p.rect(0, 0, W, 22, 0xFF131C3F, 1);
		p.rect(0, 22, W, 1.5F, GOLD, 2);
		CompoundTag data = QuizView.data();
		int round = data.getIntOr("round", 0), rounds = data.getIntOr("rounds", 0);
		Component left = round > 0 && round <= rounds ? Component.translatable("lockout.quiz.round", round, rounds) : round > rounds ? Component.translatable("lockout.quiz.finale") : Component.literal("QUIZ");
		p.text(left, 10, 6.5F, 1.2F, Style.MUTED, 3);
		String cat = card.getStringOr("cat", "");
		if (cat.isEmpty() && !type.equals("format") && !type.equals("dare") && !type.equals("offer")) cat = card.getStringOr("title", "");
		if (cat.length() > 0 && !type.equals("award") && !type.equals("offer")) p.fittedCentered(QuizText.of(cat), W / 2, 5.5F, 1.4F, 250, Style.WARM, 3);
		int points = card.getIntOr("points", 0);
		if (points > 1 && !List.of("podium", "award", "candidate", "result").contains(type)) p.right(Component.translatable("lockout.quiz.worth", points), W - 10, 6.5F, 1.2F, GOLD, 3);
	}

	/** The bar at the lower edge: how much time is left. */
	private static void clock(Panel p, float time) {
		CompoundTag ask = QuizView.ask();
		int until = ask.getIntOr("until", 0), from = ask.getIntOr("at", 0);
		if (until <= time || until <= from || QuizView.seats().stream().noneMatch(QuizView.Seat::asked) && !ask.getBooleanOr("mine", false)) return;
		float left = Math.clamp((until - time) / (until - from), 0, 1);
		boolean hot = until - time < 100;
		int color = hot ? Style.mix(0xFFFF5A4C, 0xFFFFC0A0, 0.5F + 0.5F * Mth.sin(time * 0.6F)) : GOLD;
		p.rect(0, H - 5, W, 5, 0xFF182142, 9);
		p.rect(W / 2 * (1 - left), H - 5, W * left, 5, color, 10);
	}

	// ---- parts that several cards use

	/** True if a single word is wider than a line, which would then be cut somewhere in the middle. */
	private static boolean cut(Component text, float room) {
		for (String word : text.getString().split("[ \n]")) if (Panel.font().width(word) > room) return true;
		return false;
	}

	/** Text in as many lines as it needs, as large as it fits. Returns the lower edge. */
	static float text(Panel p, Component text, float x, float y, float max, float width, int lines, int color, int layer) {
		float size = max;
		while (size > 0.8F && (Panel.font().split(text, (int) (width / size)).size() > lines || cut(text, width / size))) size -= 0.1F;
		List<net.minecraft.util.FormattedCharSequence> parts = Panel.font().split(text, (int) (width / size));
		for (var part : parts) {
			p.line(part, x - Panel.font().width(part) * size / 2, y, size, color, layer);
			y += 10.5F * size;
		}
		return y;
	}

	/** The answers as tiles. A right one turns green, everything else goes dark, and the heads show who chose what. */
	static void answers(Panel p, CompoundTag card, float y, float height, float age) {
		List<String> labels = Tags.strings(card, "answers"), icons = Tags.strings(card, "icons");
		if (labels.isEmpty()) return;
		answers(p, labels, icons, right(card, labels.size()), QuizView.since(card, "solved"), card, 14, y, W - 28, height, age);
	}

	/** Bits of the right answers, or 0 as long as nobody may know. */
	static int right(CompoundTag card, int count) {
		if (card.contains("bits")) return card.getIntOr("bits", 0);
		if (!card.contains("truth")) return 0;
		int truth = card.getIntOr("truth", 0);
		return card.getBooleanOr("multi", false) ? truth : 1 << truth;
	}

	static void answers(Panel p, List<String> labels, List<String> icons, int right, float solved, CompoundTag card, float x, float y, float width, float height, float age) {
		int n = labels.size(), columns = n <= 3 && height < 60 ? n : n <= 4 ? 2 : 3, rows = (n + columns - 1) / columns;
		float gap = 5, w = (width - gap * (columns - 1)) / columns, h = (height - gap * (rows - 1)) / rows;
		boolean bits = card.getBooleanOr("multi", false);
		for (int i = 0; i < n; i++) {
			float in = Style.easeOut((age - 8 - i * 3) / 9);
			if (in <= 0) continue;
			float left = x + (i % columns) * (w + gap), top = y + (i / columns) * (h + gap) + (1 - in) * 12;
			boolean good = (right >> i & 1) == 1, over = solved >= 0 && right != 0;
			int back = !over ? TILE : good ? Style.mix(0xFF2E9B4A, 0xFF4CC46A, 0.5F + 0.5F * Mth.sin(solved * 0.35F)) : TILE_DARK;
			int key = over && !good ? 0xFF3A4260 : KEYS[i % KEYS.length];
			p.rect(left, top, w, h, over && good ? 0xFFB8FFC4 : EDGE, 2);
			p.rect(left + 1, top + 1, w - 2, h - 2, back, 3);
			p.rect(left + 1, top + 1, 15, h - 2, key, 4);
			p.centered(Component.literal(Integer.toString(i + 1)), left + 9, top + h / 2 - 6, 1.6F, 0xFF10152A, 5);
			float at = left + 22;
			if (i < icons.size() && !icons.get(i).isEmpty()) {
				float s = Math.min(h - 6, 30);
				p.item(icons.get(i), at + s / 2, top + h / 2, s, 4);
				at += s + 5;
			}
			Component label = QuizText.of(labels.get(i));
			float room = left + w - at - 6;
			float size = Math.min(2, h / 13);
			int lines = p.fit(label, size, room) < 1.25F ? 2 : 1;
			// German item names are long, but most have a hyphen where they may break.
			if (lines == 2 && cut(label, room / 1.25F)) label = Component.literal(label.getString().replaceFirst("-(?=[^-]*$)", "-\n"));
			int color = over && !good ? 0xFF6A7290 : Style.WARM;
			while (size > 0.7F && (Panel.font().split(label, (int) (room / size)).size() > lines || cut(label, room / size))) size -= 0.1F;
			var parts = Panel.font().split(label, (int) (room / size));
			for (int k = 0; k < parts.size(); k++) p.line(parts.get(k), at, top + h / 2 - parts.size() * 5 * size + k * 10 * size + size, size, color, 5);
			if (over) {
				float px = left + w - 5;
				for (int[] pick : picks(card, "picks")) {
					if (bits ? (pick[1] >> i & 1) == 0 : pick[1] != i) continue;
					QuizView.Seat seat = QuizView.seat(pick[0]);
					if (seat == null) continue;
					px -= 13;
					StudioRenderer.face(p, seat, px, top + h - 9, 10, 6);
				}
			}
		}
	}

	/** Pairs of a seat and a number. */
	static List<int[]> picks(CompoundTag card, String key) {
		return card.getListOrEmpty(key).stream().map(t -> t.asIntArray().orElse(new int[0])).filter(a -> a.length >= 2).toList();
	}

	/** Seats and numbers as a small table, best first as they come. */
	static void rows(Panel p, List<int[]> rows, float x, float y, float width, float height, java.util.function.Function<int[], String> value) {
		int n = Math.max(1, rows.size());
		float h = Math.min(22, (height - 2 * (n - 1)) / n);
		for (int i = 0; i < rows.size(); i++) {
			QuizView.Seat seat = QuizView.seat(rows.get(i)[0]);
			if (seat == null) continue;
			float top = y + i * (h + 2), size = Math.min(1.5F, h / 11);
			p.rect(x, top, width, h, TILE, 2);
			p.rect(x, top, 3, h, seat.color(), 3);
			StudioRenderer.face(p, seat, x + 7, top + 2, h - 4, 3);
			p.fitted(seat.title(), x + h + 9, top + h / 2 - 4 * size, size, width * 0.52F - h, Style.WARM, 4);
			p.right(QuizText.of(value.apply(rows.get(i))), x + width - 6, top + h / 2 - 4 * size, size, GOLD, 4);
		}
	}

	static String number(double value, int decimals) {
		if (decimals <= 0) {
			String digits = Long.toString(Math.round(value));
			// Thousands are easier to read in groups, a year is not.
			if (Math.abs(value) < 10000) return digits;
			StringBuilder all = new StringBuilder(digits);
			for (int i = digits.length() - 3; i > (value < 0 ? 1 : 0); i -= 3) all.insert(i, '.');
			return all.toString();
		}
		return String.format(java.util.Locale.GERMANY, "%." + decimals + "f", value / Math.pow(10, decimals));
	}

	static String amount(double value, int decimals, String unit) {
		return unit.isEmpty() ? number(value, decimals) : number(value, decimals) + " " + unit;
	}
}
