package dev.lockout.quiz.rounds;

import dev.lockout.Sounds;
import dev.lockout.quiz.Ask;
import dev.lockout.quiz.Bank;
import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Facts;
import dev.lockout.quiz.Tags;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.List;

/** Rounds with questions out of the catalogue, and those that make their questions from the data of the game. */
final class Quizzes {
	private Quizzes() {
	}

	/** Card and answers for any question of the catalogue. */
	static void question(Base r, Bank.Question q, int seconds, int points) {
		if (q.type().equals("true")) {
			statement(r, q, seconds, points);
			return;
		}
		if (q.type().equals("order")) {
			order(r, q, seconds + 8, points);
			return;
		}
		boolean multi = q.type().equals("multi");
		Base.Mixed m = r.mix(q.answers(), q.icons(), q.right());
		int truth = multi ? m.bits() : m.truth();
		r.ask(() -> {
			r.show().card("question", "cat", q.category(), "level", q.level(), "text", q.text(), "answers", m.labels(), "icons", m.icons(), "points", points, "multi", multi);
			if (q.icons().size() == 1) r.show().show("icon", q.icons().getFirst());
			if (multi) r.show().show("hint", "Mehrere Antworten stimmen.");
		}, () -> {
			Ask ask = new Ask(multi ? Ask.Kind.MULTI : Ask.Kind.CHOICE, r.players()).options(m.labels(), m.icons()).truth(truth);
			ask.jokers = !multi && r.show().settings.on("qz_joker");
			return ask;
		}, r.time(seconds + (multi ? 6 : 0)), points, q.info(), q.show());
	}

	private static void statement(Base r, Bank.Question q, int seconds, int points) {
		int truth = q.right() == 1 ? 0 : 1;
		r.ask(() -> {
			r.show().card("truth", "cat", q.category(), "text", q.text(), "answers", List.of("Wahr", "Quatsch"), "points", points);
			if (!q.icons().isEmpty()) r.show().show("icon", q.icons().getFirst());
		}, () -> new Ask(Ask.Kind.CHOICE, r.players()).options(List.of("Wahr", "Quatsch"), List.of("lime_dye", "red_dye")).truth(truth), r.time(seconds), points, q.info(), q.show());
	}

	/** Bring things into order. Half the points for almost right. */
	static void order(Base r, Bank.Question q, int seconds, int points) {
		List<Integer> places = new ArrayList<>();
		for (int i = 0; i < q.answers().size(); i++) places.add(i);
		do java.util.Collections.shuffle(places, r.show().random); while (inOrder(places));
		List<String> labels = places.stream().map(q.answers()::get).toList();
		List<String> icons = q.icons().size() == places.size() ? places.stream().map(q.icons()::get).toList() : List.of();
		int[] right = new int[places.size()];
		for (int i = 0; i < right.length; i++) right[i] = places.indexOf(i);
		r.show().then(1, () -> {
			r.show().card("order", "cat", q.category(), "text", q.text(), "answers", labels, "icons", icons, "points", points);
			r.open(r.show().card());
		});
		r.show().question(() -> {
			Ask ask = new Ask(Ask.Kind.ORDER, r.players()).options(labels, icons);
			ask.order = right;
			return ask;
		}, r.time(seconds));
		r.hush(28);
		r.show().then(r.show().pace(90), () -> {
			Ask ask = r.show().ask();
			r.show().light("gold", 1);
			r.show().show("order", right, "solved", r.show().now(), "info", q.info());
			int good = 0;
			for (Candidate c : ask.who) {
				Ask.Given given = ask.given.get(c);
				int pairs = 0;
				if (given != null) for (int i = 0; i < right.length; i++) if (given.order()[i] == right[i]) pairs++;
				boolean all = pairs == right.length;
				r.mark(c, all, given != null);
				if (all) good++;
				if (pairs > 0) r.show().score(c, all ? points : points * pairs / right.length / 2 / 5 * 5);
			}
			r.react(good, ask.who.size(), ask.given.size());
		});
		r.recap(q.info().length());
		r.show().pause(0);
	}

	private static boolean inOrder(List<Integer> list) {
		for (int i = 0; i < list.size(); i++) if (list.get(i) != i) return false;
		return true;
	}

	static boolean wanted(Base r, String category) {
		String wish = r.show().settings.get("qz_topics");
		return wish.equals("all") || switch (category) {
			case "Mobs", "Tiere", "Dorfbewohner", "Handel" -> wish.equals("mobs");
			case "Crafting", "Blöcke", "Werkzeuge", "Waffen", "Gegenstände", "Essen", "Werte", "Verzauberungen", "Tränke" -> wish.equals("things");
			case "Geschichte", "Easter Eggs", "Fakten" -> wish.equals("history");
			default -> wish.equals("world");
		};
	}

	// ------------------------------------------------------------------ ordinary questions

	static final class Knowledge extends Base {
		@Override
		public void play() {
			intro("Wissen", "Vier Antworten, eine stimmt.", "book", "f_wissen");
			int count = times(2);
			List<String> had = new ArrayList<>();
			for (int i = 0; i < count; i++) {
				Bank.Question q = bank().draw(bank().questions, show.random, level(), x -> !x.type().equals("true") && !had.contains(x.category()) && wanted(this, x.category()));
				if (q == null) q = bank().draw(bank().questions, show.random, level(), x -> !x.type().equals("true"));
				had.add(q.category());
				if (i > 0) show.then(4, () -> show.remark("category", 0.3));
				question(this, q, 14, worth(q.level()));
			}
		}
	}

	static final class TrueOrNot extends Base {
		@Override
		public void play() {
			intro("Wahr oder Quatsch?", "Rainer behauptet etwas. Stimmt das, oder ist es Quatsch?", "oak_sign", "f_quatsch");
			int count = times(3);
			for (int i = 0; i < count; i++) {
				Bank.Question q = bank().draw(bank().questions, show.random, level(), x -> x.type().equals("true"));
				question(this, q, 11, 40);
			}
		}
	}

	/** The answer nobody else gives. Only right ones count. */
	static final class Outsider extends Base {
		@Override
		public void play() {
			intro("Der Außenseiter", "Mehrere Antworten stimmen. Nehmt eine richtige, die sonst keiner nimmt.", "poppy", "f_aussenseiter");
			for (int i = 0; i < 2; i++) {
				Bank.Question q = bank().draw(bank().questions, show.random, level(), x -> x.type().equals("multi") && x.right() >= 3);
				if (q == null) return;
				Mixed m = mix(q.answers(), q.icons(), q.right());
				show.then(1, () -> {
					show.card("question", "cat", q.category(), "level", q.level(), "text", q.text(), "answers", m.labels(), "icons", m.icons(), "points", 100,
							"hint", "Eine richtige Antwort reicht. Je weniger sie nehmen, desto besser.");
					open(show.card());
				});
				show.question(() -> new Ask(Ask.Kind.CHOICE, players()).options(m.labels(), m.icons()).truth(m.truth()), time(16));
				hush(28);
				show.then(show.pace(84), () -> {
					Ask ask = show.ask();
					show.light("gold", 1);
					show.show("bits", m.bits(), "solved", show.now(), "picks", picks(ask), "info", q.info());
					int good = 0;
					for (Candidate c : ask.who) {
						int value = ask.value(c);
						boolean right = value >= 0 && (m.bits() >> value & 1) == 1;
						mark(c, right, value >= 0);
						if (!right) continue;
						good++;
						long same = ask.given.values().stream().filter(g -> g.value() == value).count();
						show.score(c, same == 1 ? 100 : same == 2 ? 50 : 25);
						if (same == 1) c.count("alone", 1);
					}
					react(good, ask.who.size(), ask.given.size());
				});
				recap(String.join(", ", q.answers().subList(0, q.right())), q.info().length(), 110);
				show.pause(0);
			}
		}
	}

	// ------------------------------------------------------------------ made from the data of the game

	static final class HigherLower extends Base {
		private int step;

		@Override
		public void play() {
			intro("Höher oder niedriger?", "Zwei Dinge auf der Bühne. Drückt das, was mehr hat.", "comparator", "f_hoeher");
			int count = times(3);
			List<Facts.Scale> scales = new ArrayList<>(Facts.get().scales.values());
			java.util.Collections.shuffle(scales, show.random);
			for (int i = 0; i < count; i++) {
				Facts.Scale s = scales.get(i % scales.size());
				List<Facts.Thing> two = Facts.distinct(s, 2, show.random, level() == 1 ? 0.5 : level() == 2 ? 0.25 : 0.1);
				int truth = two.get(0).value() > two.get(1).value() ? 0 : 1;
				ask(() -> {
					show.card("versus", "text", s.more(), "answers", two.stream().map(Facts.Thing::name).toList(), "icons", two.stream().map(Facts.Thing::icon).toList(), "points", 40);
					lift(() -> {
						for (int k = 0; k < 2; k++) stand(two.get(k).show(), k == 0 ? -2.1 : 2.1);
					});
				}, () -> new Ask(Ask.Kind.CHOICE, players()).options(two.stream().map(Facts.Thing::name).toList(), two.stream().map(Facts.Thing::icon).toList()).truth(truth),
						time(9), 40, "", "", () -> show.show("values", new int[] {two.get(0).value(), two.get(1).value()}, "decimals", s.decimals(), "unit", s.unit()));
				step++;
			}
		}

		private void stand(String what, double x) {
			String[] p = what.split(":");
			show.props.block("smooth_quartz", x, 0, 0, 2.4, 0.5, 2.4);
			if (p[0].equals("mob")) show.props.mob(dev.lockout.quiz.Props.mobType(p[1]), x, 0.5, 0, 0);
			else show.props.spin(show.props.item(p[1], x, 1.7, 0, 1.6), 2);
		}
	}

	static final class Sorting extends Base {
		@Override
		public void play() {
			intro("Sortier das!", "Drückt die Tasten der Reihe nach. Womit ihr anfangt, steht in der Frage.", "hopper", "f_sortier");
			boolean written = show.random.nextDouble() < 0.4;
			Bank.Question q = written ? bank().draw(bank().questions, show.random, level(), x -> x.type().equals("order")) : null;
			if (q == null) {
				Facts.Scale s = Facts.get().scales.get(bank().oldest(new ArrayList<>(Facts.get().scales.keySet()), show.random));
				List<Facts.Thing> four = Facts.distinct(s, show.settings.get("qz_level").equals("easy") ? 3 : 4, show.random, level() > 2 ? 0.12 : 0.3);
				four.sort(java.util.Comparator.comparingInt(Facts.Thing::value));
				q = new Bank.Question("sort", "Sortieren", 2, "order", s.sort(), four.stream().map(Facts.Thing::name).toList(), 1,
						String.join(", ", four.stream().map(t -> t.name() + " " + s.shown(t.value())).toList()), four.stream().map(Facts.Thing::icon).toList(), "");
			}
			order(this, q, 24, 80);
		}
	}

	static final class OddOne extends Base {
		@Override
		public void play() {
			intro("Was gehört hier nicht hin?", "Drei haben etwas gemeinsam. Findet den, der nicht dazugehört.", "barrier", "f_ausreisser");
			int count = times(2);
			for (int i = 0; i < count; i++) {
				Bank.Question q = bank().draw(bank().questions, show.random, level(), x -> x.type().equals("odd"));
				Mixed m = mix(q.answers(), q.icons(), 1);
				ask(() -> show.card("odd", "text", "Drei haben etwas gemeinsam. Was passt nicht dazu?", "answers", m.labels(), "icons", m.icons(), "points", 60),
						() -> choice(players(), m), time(18), 60, q.info(), "");
			}
		}
	}

	static final class Crafting extends Base {
		@Override
		public void play() {
			intro("Crafting Panic", "Schaut euch das Rezept an: Was fehlt, was ist falsch oder was kommt raus?", "crafting_table", "f_craft");
			List<String> kinds = new ArrayList<>(List.of("missing", "result", "wrong"));
			java.util.Collections.shuffle(kinds, show.random);
			int count = times(3);
			for (int i = 0; i < count; i++) recipe(kinds.get(i % 3));
		}

		private void recipe(String kind) {
			List<Facts.Recipe> all = Facts.get().recipes;
			Facts.Recipe r;
			List<String> used;
			do {
				r = show.pick(all);
				used = r.grid().stream().filter(s -> !s.isEmpty()).distinct().toList();
			} while (used.size() < (kind.equals("result") ? 1 : 2));
			Facts.Recipe recipe = r;
			String result = r.result();
			List<String> parts = all.stream().flatMap(x -> x.grid().stream()).filter(s -> !s.isEmpty()).distinct().toList();
			List<String> answers = new ArrayList<>();
			List<String> grid = new ArrayList<>(r.grid());
			String text;
			switch (kind) {
				case "missing" -> {
					String gone = show.pick(used);
					answers.add(gone);
					grid.replaceAll(s -> s.equals(gone) ? "?" : s);
					// Another part must not make a real recipe as well.
					while (answers.size() < 4) {
						String other = show.pick(parts);
						if (answers.contains(other) || used.contains(other)) continue;
						List<String> attempt = new ArrayList<>(grid);
						attempt.replaceAll(s -> s.equals("?") ? other : s);
						if (Facts.get().craft(attempt).isEmpty()) answers.add(other);
					}
					text = name(result) + ": Welche Zutat fehlt?";
				}
				case "result" -> {
					answers.add(result);
					while (answers.size() < 4) {
						Facts.Recipe other = show.pick(all);
						if (!answers.contains(other.result()) && other.grid().stream().anyMatch(used::contains)) answers.add(other.result());
						else if (show.random.nextInt(40) == 0 && !answers.contains(other.result())) answers.add(other.result());
					}
					text = "Was kommt hier heraus?";
				}
				default -> {
					List<Integer> full = new ArrayList<>();
					for (int i = 0; i < 9; i++) if (!grid.get(i).isEmpty()) full.add(i);
					int spot = show.pick(full);
					String wrong;
					List<String> attempt;
					do {
						wrong = show.pick(parts);
						attempt = new ArrayList<>(grid);
						attempt.set(spot, wrong);
					} while (used.contains(wrong) || !Facts.get().craft(attempt).isEmpty());
					grid.set(spot, wrong);
					answers.add(wrong);
					answers.addAll(used);
					while (answers.size() > 4) answers.removeLast();
					text = name(result) + ": Welche Zutat ist falsch?";
				}
			}
			Mixed m = mix(answers.stream().map(Base::name).toList(), answers, 1);
			ask(() -> show.card("craft", "text", text, "grid", grid, "result", kind.equals("result") ? "?" : result, "answers", m.labels(), "icons", m.icons(), "points", 50),
					() -> choice(players(), m), time(14), 50, "", "item:" + result, () -> show.show("grid", recipe.grid(), "result", result));
		}
	}

	// ------------------------------------------------------------------ quick ones

	/** As many as possible in a minute, everybody at their own speed. */
	static final class Blitz extends Base {
		private record Quick(Bank.Question q, Mixed m) {
		}

		private final List<Quick> stack = new ArrayList<>();
		private final java.util.Map<Candidate, int[]> at = new java.util.HashMap<>();
		private boolean running;
		private int end;

		@Override
		public void play() {
			intro("Blitzrunde", "60 Sekunden, so viele Fragen wie möglich. Bei falsch müsst ihr kurz warten.", "firework_rocket", "f_blitz");
			for (int i = 0; i < 34; i++) {
				Bank.Question q = bank().draw(bank().questions, show.random, show.settings.get("qz_level").equals("easy") || i % 2 == 0 ? 1 : 2, x -> x.type().equals("choice") && x.answers().size() == 4 && x.text().length() < 90);
				stack.add(new Quick(q, mix(q.answers(), q.icons(), 1)));
			}
			show.then(60, () -> {
				show.card("blitz", "text", "Achtung ...");
				show.cam("screen");
				show.cue(Sounds.QZ_COUNT);
				show.crowd("count", 1);
			});
			show.until(20 * 60, () -> false, () -> {
				running = true;
				end = show.now() + 20 * 60;
				show.music("fast");
				show.light("red", 0.9);
				for (Candidate c : show.here()) at.put(c, new int[] {0, 0, 0, show.now() + 60 + show.random.nextInt(50)});
				show.card("blitz", "until", end);
			}, this::run);
			show.then(show.pace(110), () -> {
				running = false;
				show.light("gold", 1);
				show.music("talk");
				show.cue(Sounds.QZ_GONG);
				show.crowd("cheer", 0.9);
				show.show("done", show.now());
				for (var entry : at.entrySet()) {
					Candidate c = entry.getKey();
					c.count("correct", entry.getValue()[1]);
					show.score(c, Math.min(150, entry.getValue()[1] * 15));
				}
			});
			show.talk("bravo");
		}

		private void run() {
			for (var entry : at.entrySet()) {
				Candidate c = entry.getKey();
				int[] s = entry.getValue();
				if (!c.bot() || show.now() < s[3]) continue;
				answer(c, s, show.random.nextDouble() < c.skill);
				s[3] = show.now() + 70 + show.random.nextInt(70);
			}
			if (show.now() % 20 == 0) board();
			if (end - show.now() == 100) show.remark("hurry", 0.6);
		}

		private void board() {
			List<int[]> rows = new ArrayList<>();
			at.forEach((c, s) -> rows.add(new int[] {c.seat, s[1], s[0]}));
			show.show("rows", rows);
		}

		private void answer(Candidate c, int[] s, boolean right) {
			s[0]++;
			if (right) s[1]++;
			else s[2] = show.now() + 30;
			board();
		}

		@Override
		public boolean action(Candidate c, String what, String target, int value) {
			int[] s = at.get(c);
			if (!running || s == null || !what.equals("pick")) return false;
			if (show.now() < s[2] || s[0] >= stack.size()) return true;
			boolean right = value == stack.get(s[0]).m.truth();
			answer(c, s, right);
			var player = show.player(c);
			if (player != null) show.match.sound(player, right ? Sounds.QZ_PLING : Sounds.QZ_NOPE, 0.8F, right ? 1 + Math.min(0.6F, s[1] * 0.03F) : 1);
			show.dirty();
			return true;
		}

		/** Everybody sees their own question at their own desk. */
		@Override
		public void write(CompoundTag tag, Candidate viewer, net.minecraft.server.level.ServerPlayer player) {
			int[] s = viewer == null ? null : at.get(viewer);
			if (!running || s == null || s[0] >= stack.size()) return;
			Quick q = stack.get(s[0]);
			tag.put("ask", Tags.of("kind", "CHOICE", "mine", true, "at", end - 1200, "until", end, "labels", q.m.labels(), "icons", q.m.icons(), "text", q.q.text(), "blocked", s[2], "quick", true));
		}

		@Override
		public String label(Candidate c) {
			int[] s = at.get(c);
			return s == null ? "" : s[1] + " richtig";
		}

		@Override
		public boolean skippable() {
			return !running;
		}
	}
}
