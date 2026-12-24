package dev.lockout.quiz.rounds;

import dev.lockout.Sounds;
import dev.lockout.quiz.Ask;
import dev.lockout.quiz.Bank;
import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Demo;
import dev.lockout.quiz.Facts;
import dev.lockout.quiz.Props;
import dev.lockout.quiz.Studio;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Rounds where something stands on the platform in the middle: guess it, find it, or find out what happened to it. */
final class OnStage {
	private OnStage() {
	}

	// ------------------------------------------------------------------ guesses

	static final class Guessing extends Base {
		@Override
		public void play() {
			intro("Schätz mal", "Stellt eine Zahl ein. Je näher dran, desto mehr Punkte.", "spyglass", "f_schaetz");
			int count = times(2);
			for (int i = 0; i < count; i++) guess(this, show.random.nextDouble() < 0.45 ? counted() : written(), 20, 100);
		}

		/** Different kinds in turn, whatever the number of guesses of one kind. */
		private Bank.Guess written() {
			String kind = bank().oldest(List.of("height_", "hearts_", "uses_", "burn_", "g_", "g_"), show.random);
			Bank.Guess g = bank().draw(bank().guesses, show.random, level(), x -> x.id().startsWith(kind));
			return g != null ? g : bank().draw(bank().guesses, show.random, level(), x -> true);
		}

		/** Something that is put together for this moment, so nobody can know it. */
		private Bank.Guess counted() {
			var r = show.random;
			return switch (bank().oldest(List.of("n_jar", "n_herd", "n_tower"), r)) {
				case "n_jar" -> {
					String item = show.pick(List.of("diamond", "emerald", "gold_nugget", "apple", "slime_ball", "cookie", "ender_pearl", "sweet_berries", "copper_ingot", "egg"));
					int n = 30 + r.nextInt(130);
					yield new Bank.Guess("n_jar", 2, "Wie viele Stück sind in diesem Glas: " + name(item) + "?", n, 0, "Stück", 1, 300, "Unsere Praktikantin hat sie einzeln gezählt.", item, "jar:" + item + ":" + n);
				}
				case "n_herd" -> {
					String mob = show.pick(List.of("chicken", "rabbit", "silverfish", "bat", "frog", "bee"));
					int n = 12 + r.nextInt(34);
					yield new Bank.Guess("n_herd", 1, Facts.mob(mob) + ": Wie viele davon stehen auf der Bühne?", n, 0, "", 1, 100, "Bitte nicht füttern, sonst stimmt die Zahl nicht mehr.", "lead", "herd:" + mob + ":" + n);
				}
				default -> {
					String block = show.pick(List.of("hay_block", "melon", "pumpkin", "bookshelf", "honey_block"));
					int n = 7 + r.nextInt(13);
					yield new Bank.Guess("n_tower", 1, "Wie viele Blöcke hoch ist dieser Turm?", n, 0, "Blöcke", 1, 50, "", block, "tower:" + block + ":" + n);
				}
			};
		}
	}

	/** Points for a guess: 100 for exactly right, a lot for close, nothing for fantasy. */
	static int close(int guess, int truth, int top) {
		if (guess == truth) return top;
		double off = Math.abs(guess - truth) / (double) Math.max(1, truth);
		// Half as much is as wrong as twice as much.
		if (guess < truth && guess > 0) off = Math.min(1.5, truth / (double) guess - 1);
		int points = (int) Math.round(top * 0.9 * Math.exp(-3 * off) / 5) * 5;
		return points < 10 ? 0 : points;
	}

	/** For the titles at the end. */
	private static void remember(Candidate c, int guess, int truth) {
		int points = close(guess, truth, 100);
		if (points >= 75) c.count("close", 1);
		if (points == 0) c.count("far", 1);
	}

	/** Everybody gets points by how close they were. @return how many got some */
	static int tally(Base r, Ask ask, int truth, int top) {
		int good = 0;
		for (Candidate c : ask.who) {
			if (!ask.given.containsKey(c)) continue;
			int points = close(ask.value(c), truth, top);
			remember(c, ask.value(c), truth);
			if (points > 0) {
				r.show().score(c, points);
				good++;
			}
		}
		return good;
	}

	static void guess(Base r, Bank.Guess g, int seconds, int top) {
		var show = r.show();
		show.then(show.pace(46), () -> {
			show.card("scale", "text", g.text(), "icon", g.icon(), "min", g.min(), "max", g.max(), "decimals", g.decimals(), "unit", g.unit(), "points", top);
			show.light("blue", 0.75);
			show.cue(Sounds.QZ_QUESTION);
			show.props.down(16);
			show.cam("stage", "tall", Demo.ruler(g.show()));
		});
		show.then(34, () -> r.demo(g.show()));
		show.question(() -> {
			show.cam("screen", "low", true);
			return new Ask(Ask.Kind.NUMBER, r.players()).range(g.min(), g.max(), start(g), g.decimals(), g.unit()).truth(g.value());
		}, r.time(seconds));
		r.hush(20);
		show.then(show.pace(30) + 14 * r.players().size(), () -> {
			// First all the guesses, one after the other.
			show.show("tips", Base.picks(show.ask()), "tipsAt", show.now());
			show.cam("screen");
			show.cue(Sounds.QZ_WHOOSH);
		});
		show.then(show.pace(100), () -> {
			Ask ask = show.ask();
			show.light("gold", 1);
			show.show("truth", g.value(), "solved", show.now(), "info", g.info());
			double height = Demo.ruler(g.show());
			if (height > 0) {
				show.show("ruler", height);
				show.cam("stage", "tall", height);
			}
			Candidate best = null;
			int most = 0;
			for (Candidate c : ask.who) {
				if (!ask.given.containsKey(c)) continue;
				int points = close(ask.value(c), g.value(), top);
				if (points > 0) show.score(c, points);
				remember(c, ask.value(c), g.value());
				if (points > most) {
					most = points;
					best = c;
				}
			}
			show.cue(most > 0 ? Sounds.QZ_RIGHT : Sounds.QZ_WRONG);
			show.crowd(most >= top ? "cheer" : most > 40 ? "clap" : "laugh", 0.8);
			show.remark(most >= top ? "exact" : most > 55 ? "close" : "far", 0.8);
		});
		r.recap(g.info().length());
		show.pause(0);
	}

	private static int start(Bank.Guess g) {
		// Somewhere in the lower middle, so that it says nothing about the answer.
		int span = g.max() - g.min(), step = Math.max(1, span / 20);
		return g.min() + Math.max(1, span / 5 / step) * step;
	}

	// ------------------------------------------------------------------ who am I

	/** One behind the glass, hints one after the other, and a buzzer for everybody. */
	static final class WhoAmI extends Base {
		private static final int[] WORTH = {100, 85, 65, 45, 25};
		private Riddles.Riddle riddle;
		private Mixed answers;
		private int hint, nextHint;
		private boolean solved, asking;
		private Candidate turn;
		private final Map<Candidate, Integer> locked = new HashMap<>();
		private int botAt = -1;

		@Override
		public void play() {
			intro("Wer bin ich?", "Es gibt fünf Hinweise. Wer es weiß, drückt den Buzzer und antwortet. Falsch heißt: warten bis zum nächsten Hinweis.", "player_head", "f_werbinich");
			for (int i = 0; i < times(1); i++) one();
		}

		private void one() {
			show.then(40, () -> {
				String due = bank().oldest(Riddles.WHO.stream().map(Riddles.Riddle::id).toList(), show.random);
				riddle = Riddles.WHO.stream().filter(x -> x.id().equals(due)).findFirst().orElseThrow();
				answers = mix(riddle.answers(), List.of(), 1);
				hint = 0;
				solved = false;
				locked.clear();
				show.props.down(20);
				show.light("violet", 0.45);
				show.cam("stage");
				show.card("who", "hints", List.of(), "points", WORTH[0]);
			});
			show.then(36, () -> lift(() -> {
				Demo.put(show, riddle.show());
				for (int side = 0; side < 4; side++) {
					double a = side * Math.PI / 2;
					boolean along = side % 2 == 0;
					show.props.block("black_stained_glass", Math.sin(a) * 2, 0, Math.cos(a) * 2, along ? 4 : 0.1, 5, along ? 0.1 : 4);
					show.props.block("black_concrete", Math.sin(a) * 1.9, 0, Math.cos(a) * 1.9, along ? 3.8 : 0.05, 5, along ? 0.05 : 3.8);
				}
			}));
			show.until(20 * 60, () -> solved || hint >= WORTH.length && !asking && show.now() > nextHint, () -> {
				show.music("think");
				show.cam("screen", "low", true);
				nextHint();
			}, this::watch);
			show.then(1, show::closeAsk);
			show.then(show.pace(110), () -> {
				show.music("talk");
				show.light("gold", 1);
				show.show("text", "Wer bin ich?", "truth", riddle.answers().getFirst(), "solved", show.now(), "info", riddle.info());
				show.props.clear();
				Demo.put(show, riddle.show());
				show.cue(Sounds.QZ_REVEAL);
				show.cam("stage");
				if (!riddle.sound().isEmpty()) Props.sound(show.level, Studio.C.add(0, 2, 0), riddle.sound(), 3, 1);
				if (!solved) {
					show.crowd("aww", 0.8);
					show.remark("wrong_all", 1);
				}
			});
			show.then(show.pace(130), () -> show.recap(riddle.answers().getFirst()));
			show.pause(0);
		}

		private void nextHint() {
			if (hint >= WORTH.length) return;
			hint++;
			locked.clear();
			List<String> texts = new ArrayList<>(riddle.hints().subList(0, Math.min(hint, 3)));
			if (hint == 4) Props.sound(show.level, Studio.C.add(0, 2, 0), riddle.sound(), 3, 1);
			if (hint >= 4) texts.add(riddle.sound().isEmpty() ? "Kein Geräusch. Auch das ist ein Hinweis." : "So klingt das.");
			if (hint == 5) texts.add("Und das ist ein Schatten davon.");
			show.show("hints", texts, "points", WORTH[hint - 1], "hintAt", show.now(), "shadow", hint == 5 ? riddle.show() : "");
			show.cue(Sounds.QZ_WHOOSH);
			nextHint = show.now() + 20 * 7;
			buzzer();
		}

		private void buzzer() {
			asking = false;
			turn = null;
			List<Candidate> free = players().stream().filter(c -> !locked.containsKey(c)).toList();
			if (free.isEmpty()) {
				nextHint = Math.min(nextHint, show.now() + 30);
				return;
			}
			show.ask(new Ask(Ask.Kind.BUZZ, free), 20 * 10);
			botAt = show.now() + 50 + show.random.nextInt(60);
		}

		private void watch() {
			if (asking) {
				if (show.ask().until - show.now() <= 0) wrong();
				return;
			}
			if (show.now() >= nextHint) {
				if (hint < WORTH.length) nextHint();
				else show.closeAsk();
			}
		}

		@Override
		public void answered(Candidate c, Ask ask) {
			if (ask.kind == Ask.Kind.BUZZ && !asking) {
				asking = true;
				turn = c;
				c.count("buzz", 1);
				show.effect("buzz", "seat", c.seat);
				show.cue(Sounds.QZ_BUZZ);
				show.crowd("gasp", 0.5);
				show.cam("desk", "seat", c.seat);
				show.show("turn", c.seat);
				Ask next = new Ask(Ask.Kind.CHOICE, List.of(c)).options(answers.labels(), List.of()).truth(answers.truth());
				next.once = true;
				show.ask(next, 20 * 9);
				// The time for thinking does not count for the others.
				nextHint += 20 * 5;
			} else if (asking && ask.kind == Ask.Kind.CHOICE && c == turn) {
				if (ask.right(c)) {
					solved = true;
					mark(c, true, true);
					show.score(c, WORTH[Math.max(0, hint - 1)]);
					show.cue(Sounds.QZ_RIGHT);
					show.crowd("cheer", 0.9);
					show.remark("right_some", 0.8);
					show.closeAsk();
				} else {
					wrong();
				}
			}
		}

		private void wrong() {
			if (turn == null) return;
			mark(turn, false, true);
			locked.put(turn, hint);
			show.cue(Sounds.QZ_WRONG);
			show.crowd("laugh", 0.6);
			show.cam("screen", "low", true);
			show.show("turn", -1);
			show.closeAsk();
			buzzer();
		}

		@Override
		public String label(Candidate c) {
			return locked.containsKey(c) ? "gesperrt" : "";
		}
	}

	// ------------------------------------------------------------------ what is missing

	static final class Missing extends Base {
		/** Behind, middle, front: large blocks, small blocks, things. */
		private static final double[][] PLACES = {{-2.9, -1.8, 1}, {-1.45, -2.4, 1}, {0, -2.6, 1}, {1.45, -2.4, 1}, {2.9, -1.8, 1},
				{-2.3, 0, 0.8}, {-0.8, -0.4, 0.8}, {0.8, -0.4, 0.8}, {2.3, 0, 0.8}, {-1.5, 1.9, 0.6}, {0, 2.2, 0.6}, {1.5, 1.9, 0.6}};

		@Override
		public void play() {
			intro("Was fehlt?", "Merkt euch alles auf der Bühne. Dann nehmen wir etwas weg oder tauschen es aus.", "ender_eye", "f_wasfehlt");
			Riddles.Scene scene = Riddles.scene(bank().oldest(Riddles.SCENES.stream().map(Riddles.Scene::name).toList(), show.random));
			for (int i = 0; i < times(2); i++) one(scene, i > 0);
		}

		private void one(Riddles.Scene scene, boolean harder) {
			List<String> all = new ArrayList<>(scene.things());
			java.util.Collections.shuffle(all, show.random);
			// Blocks to the back, items to the front.
			List<String> blocks = all.stream().filter(this::isBlock).limit(9).toList();
			List<String> items = all.stream().filter(x -> !isBlock(x)).limit(3).toList();
			List<String> before = new ArrayList<>(blocks);
			while (before.size() < 9) before.add("");
			before.addAll(items);
			List<Integer> full = new ArrayList<>();
			for (int i = 0; i < before.size(); i++) if (!before.get(i).isEmpty()) full.add(i);
			int spot = show.pick(full);
			boolean swap = harder;
			String gone = before.get(spot);
			String other = show.pick(Riddles.SCENES.stream().flatMap(s -> s.things().stream()).filter(t -> isBlock(t) == isBlock(gone) && !scene.things().contains(t)).toList());
			List<String> after = new ArrayList<>(before);
			after.set(spot, swap ? other : "");
			List<String> answers = new ArrayList<>(List.of(gone));
			List<String> rest = new ArrayList<>(before.stream().filter(x -> !x.isEmpty() && !x.equals(gone)).distinct().toList());
			java.util.Collections.shuffle(rest, show.random);
			if (swap) {
				// The wrong answers are things that were never there.
				answers.addAll(Riddles.SCENES.stream().flatMap(s -> s.things().stream()).filter(t -> !before.contains(t) && !t.equals(other)).distinct().sorted(Comparator.comparingInt(String::hashCode)).limit(3).toList());
			} else {
				answers.addAll(Riddles.SCENES.stream().flatMap(s -> s.things().stream()).filter(t -> !before.contains(t)).distinct().sorted(Comparator.comparingInt(t -> t.hashCode() * 31)).limit(3).toList());
			}
			while (answers.size() > 4) answers.removeLast();
			Mixed m = mix(answers.stream().map(Base::name).toList(), answers, 1);
			show.then(30, () -> {
				show.props.down(20);
				show.card("look", "text", scene.name(), "sub", "Gut hinschauen!");
				show.cam("stage", "close", true);
				show.light("gold", 1);
			});
			show.then(30, () -> lift(() -> arrange(before)));
			show.until(20 * 7, () -> false, () -> {
				show.music("think");
				show.show("until", show.now() + 140);
			}, () -> {
				if (show.age() % 20 == 0) show.cue(Sounds.QZ_TICK, 0.7F, 1);
			});
			show.then(44, () -> {
				show.props.down(24);
				show.light("dark", 0.2);
				show.music("silence");
				show.cue(Sounds.QZ_CURTAIN);
				show.crowd("gasp", 0.3);
			});
			ask(() -> {
				show.card("question", "cat", scene.name(), "level", 2, "text", swap ? "Was stand vorher an der Stelle, die jetzt anders ist?" : "Was fehlt jetzt auf der Bühne?", "answers", m.labels(), "icons", m.icons(), "points", 70);
				lift(() -> arrange(after));
			}, () -> {
				show.cam("stage", "close", true);
				return choice(players(), m);
			}, time(15), 70, "", "", () -> {
				lift(() -> arrange(before));
				double[] p = PLACES[spot];
				show.effect("mark", "at", Studio.C.add(p[0], 1.05, p[1]), "color", 0xFFC83D, "ticks", 80);
				show.cam("stage", "close", true);
			});
		}

		private boolean isBlock(String id) {
			return Facts.item(id) instanceof net.minecraft.world.item.BlockItem && !Riddles.FLAT.contains(id);
		}

		private void arrange(List<String> things) {
			for (int i = 0; i < things.size(); i++) {
				String id = things.get(i);
				double[] p = PLACES[i];
				if (id.isEmpty()) continue;
				if (isBlock(id)) show.props.block(id, p[0], 0, p[1], p[2], p[2], p[2]);
				else {
					show.props.block("smooth_quartz", p[0], 0, p[1], 0.7, 0.35, 0.7);
					show.props.item(id, p[0], 0.85, p[1], 0.9);
				}
			}
		}
	}

	// ------------------------------------------------------------------ detective

	static final class Detective extends Base {
		@Override
		public void play() {
			intro("Minecraft-Detektiv", "Schaut euch den Tatort an und beantwortet die Frage dazu.", "spyglass", "f_detektiv");
			for (int i = 0; i < times(1); i++) {
				String due = bank().oldest(Riddles.CASES.stream().map(Riddles.Case::id).toList(), show.random);
				Riddles.Case c = Riddles.CASES.stream().filter(x -> x.id().equals(due)).findFirst().orElseThrow();
				Mixed m = mix(c.answers(), List.of(), 1);
				show.then(24, () -> {
					show.props.down(20);
					show.light("dark", 0.3);
					show.card("look", "text", "Der Tatort", "sub", c.title());
				});
				show.then(show.pace(130), () -> {
					lift(() -> build(c));
					show.light("violet", 0.75);
					show.orbit(Studio.C.add(0, 1.6, 0), 7.5, 4, 150, 0.55, 60);
				});
				ask(() -> show.card("question", "cat", c.title(), "level", 2, "text", c.question(), "answers", m.labels(), "points", 70),
						() -> {
							show.cam("stage", "close", true);
							return choice(players(), m);
						}, time(20), 70, c.info(), "");
			}
		}

		private void build(Riddles.Case c) {
			for (String part : c.scene()) {
				String[] p = part.split(" ");
				double x = Double.parseDouble(p[1]), y = Double.parseDouble(p[2]), z = Double.parseDouble(p[3]);
				double size = p.length > 4 ? Double.parseDouble(p[4]) : 1;
				if (p[0].startsWith("item:")) show.props.item(p[0].substring(5), x, y, z, size);
				else if (p[0].startsWith("mob:")) show.props.mob(Props.mobType(p[0].substring(4)), x, y, z, p.length > 4 ? (float) size : 0);
				else show.props.block(p[0], x, y, z, size, p[0].contains("carpet") || p[0].contains("rail") ? size : size, size);
			}
		}
	}
}
