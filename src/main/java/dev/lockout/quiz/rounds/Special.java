package dev.lockout.quiz.rounds;

import dev.lockout.Sounds;
import dev.lockout.quiz.Ask;
import dev.lockout.quiz.Bank;
import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Studio;
import net.minecraft.core.particles.ParticleTypes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Rounds about nerve: stakes, chests and duels. */
final class Special {
	private Special() {
	}

	/** Everybody decides in secret what the next answer is worth. */
	static Map<Candidate, Integer> stakes(Base r, String topic, java.util.function.ToIntFunction<Candidate> limit, int seconds) {
		Map<Candidate, Integer> stakes = new HashMap<>();
		var show = r.show();
		show.then(1, () -> {
			show.card("stake", "text", topic);
			show.light("red", 0.6);
			show.cam("screen", "low", true);
			show.cue(Sounds.QZ_QUESTION);
		});
		show.question(() -> {
			int top = r.players().stream().mapToInt(limit).max().orElse(100);
			Ask ask = new Ask(Ask.Kind.NUMBER, r.players()).range(0, top, Math.min(50, top), 0, "Punkte");
			ask.truth = top / 3;
			ask.spread = 0.7;
			return ask;
		}, r.time(seconds));
		show.then(20, () -> {
			for (Candidate c : r.players()) stakes.put(c, Math.min(limit.applyAsInt(c), Math.max(0, show.ask().value(c))));
			show.cue(Sounds.QZ_LOCK);
			int high = stakes.values().stream().mapToInt(i -> i).max().orElse(0);
			show.remark(high > 100 ? "stake_high" : "stake_low", 0.7);
		});
		show.pause(0);
		return stakes;
	}

	static final class Risk extends Base {
		private Map<Candidate, Integer> stakes = Map.of();

		@Override
		public void play() {
			intro("Alles oder nichts", "Ihr kennt nur das Thema und setzt Punkte. Richtig: Einsatz gewonnen. Falsch: Einsatz weg.", "gold_block", "f_risiko");
			Bank.Question q = bank().draw(bank().questions, show.random, 2, x -> x.type().equals("choice") && !x.id().startsWith("stack_"));
			// One round alone cannot ruin or win the whole evening.
			stakes = stakes(this, q.category(), c -> Math.clamp(c.points / 2 / 10 * 10, 50, 150), 14);
			Mixed m = mix(q.answers(), q.icons(), 1);
			show.then(1, () -> {
				show.card("question", "cat", q.category(), "level", q.level(), "text", q.text(), "answers", m.labels(), "icons", m.icons(), "points", 0, "hint", "Es geht um euren Einsatz.");
				open(show.card());
				show.light("red", 0.8);
				if (!q.show().isEmpty()) prepareDemo();
			});
			show.question(() -> choice(players(), m), time(15));
			hush(50);
			show.then(show.pace(90), () -> {
				solve(m.truth());
				show.show("info", q.info());
				int right = 0;
				for (Candidate c : show.ask().who) {
					boolean good = show.ask().right(c);
					mark(c, good, show.ask().given.containsKey(c));
					int stake = stakes.getOrDefault(c, 0);
					if (stake > 0) show.score(c, good ? stake : -stake);
					if (good) {
						right++;
						c.best("stake", stake);
					}
				}
				react(right, show.ask().who.size(), show.ask().given.size());
				if (!q.show().isEmpty()) demo(q.show());
			});
			recap(q.info().length());
			show.pause(0);
		}

		@Override
		public String label(Candidate c) {
			return stakes.containsKey(c) && show.card().getStringOr("type", "").equals("question") ? stakes.get(c) + " gesetzt" : "";
		}
	}

	/** Answer quickly, pick a chest, and then take the money or the lid. */
	static final class Chests extends Base {
		private final List<Integer> prizes = new ArrayList<>();
		private Candidate winner;
		private int chosen = -1, offer;
		private final Map<Candidate, Integer> when = new HashMap<>();
		private boolean quiz;

		@Override
		public void play() {
			intro("Die goldene Kiste", "Wer die Frage am schnellsten richtig hat, darf eine Kiste öffnen.", "chest", "f_kiste");
			prizes.addAll(List.of(150, 100, 75, 25, -50));
			Collections.shuffle(prizes, show.random);
			show.then(40, () -> {
				show.props.down(22);
				show.card("chests", "count", 5, "prizes", new int[] {150, 100, 75, 25, -50}, "text", "Das ist drin. Nur nicht in dieser Reihenfolge.");
				show.cam("stage");
			});
			show.then(show.pace(70), () -> lift(() -> {
				for (int i = 0; i < 5; i++) {
					show.props.block("gold_block", x(i), 0, 0, 1.2, 0.4, 1.2);
					show.props.block("chest[facing=south]", x(i), 0.4, 0, 1, 1, 1);
					show.props.text(Integer.toString(i + 1), x(i), 1.75, 0, 1.6, 0xFFC83D);
				}
			}));
			Bank.Question q = bank().draw(bank().questions, show.random, level(), x -> x.type().equals("choice"));
			Mixed m = mix(q.answers(), q.icons(), 1);
			show.then(1, () -> {
				show.card("question", "cat", q.category(), "level", q.level(), "text", q.text(), "answers", m.labels(), "icons", m.icons(), "points", 25, "hint", "Nur eine Antwort. Wer zuerst richtig liegt, bekommt die Kiste.");
				open(show.card());
			});
			show.question(() -> {
				quiz = true;
				Ask ask = choice(players(), m);
				ask.once = true;
				return ask;
			}, time(14));
			hush(24);
			show.then(show.pace(70), () -> {
				quiz = false;
				solve(m.truth());
				judge(show.ask(), 25);
				winner = show.ask().who.stream().filter(c -> show.ask().right(c)).min(java.util.Comparator.comparingInt(when::get)).orElse(null);
				show.show("info", q.info());
			});
			recap(q.info().length());
			show.then(1, () -> {
				if (winner != null) pick();
			});
			show.pause(0);
		}

		private static double x(int i) {
			return (i - 2) * 1.55;
		}

		private void pick() {
			show.then(1, () -> {
				show.cam("desk", "seat", winner.seat);
				show.hostTo(winner);
				show.card("chests", "count", 5, "seat", winner.seat, "text", "Welche Kiste soll es sein?");
			});
			show.then(show.pace(30), null);
			show.question(() -> {
				show.cam("stage");
				return new Ask(Ask.Kind.CHOICE, List.of(winner)).options(List.of("Kiste 1", "Kiste 2", "Kiste 3", "Kiste 4", "Kiste 5"), List.of("chest", "chest", "chest", "chest", "chest"));
			}, time(12));
			show.then(1, () -> {
				chosen = show.ask().value(winner);
				if (chosen < 0) chosen = show.random.nextInt(5);
				offer = show.random.nextInt(2) * 10 + 50;
				show.show("chosen", chosen, "text", offer + " Punkte sicher. Oder die Kiste.");
				show.effect("mark", "at", Studio.C.add(x(chosen), 1.05, 0), "color", 0xFFC83D, "ticks", 200);
				show.cue(Sounds.QZ_LOCK);
			});
			show.talk("chest_offer");
			show.question(() -> new Ask(Ask.Kind.CHOICE, List.of(winner)).options(List.of(offer + " Punkte", "Kiste öffnen"), List.of("gold_ingot", "chest")), time(10));
			show.then(show.pace(40), () -> {
				show.music("silence");
				show.light("dark", 0.3);
				show.remark("suspense", 1);
			});
			show.pause(0);
			show.then(show.pace(110), () -> {
				boolean sure = show.ask().value(winner) == 0;
				int prize = prizes.get(chosen);
				show.light("gold", 1);
				show.show("opened", show.now(), "contents", prizes.stream().mapToInt(i -> i).toArray(), "sure", sure, "text", sure ? "Sicher ist sicher: " + offer : "In Kiste " + (chosen + 1) + ": " + prize);
				show.score(winner, sure ? offer : prize);
				if (!sure && prize < 0) winner.count("unlucky", 1);
				boolean good = sure ? prize <= offer : prize >= 75;
				show.cue(good ? Sounds.QZ_JACKPOT : Sounds.QZ_WRONG);
				show.crowd(good ? "cheer" : "aww", 1);
				dev.lockout.quiz.Props.puff(show.level, good ? ParticleTypes.TOTEM_OF_UNDYING : ParticleTypes.LARGE_SMOKE, Studio.C.add(x(chosen), 2.4, 0), good ? 80 : 30, 0.4, good ? 0.5 : 0.05);
				show.say(good ? "chest_good" : "chest_bad");
			});
			show.pause(0);
		}

		@Override
		public void answered(Candidate c, Ask ask) {
			if (quiz) when.putIfAbsent(c, show.now());
		}
	}

	/** Two at the front, first to three. All others bet on one of them. */
	static final class Duel extends Base {
		private Candidate a, b;
		private int pointsA, pointsB;
		private final Map<Candidate, Integer> bets = new HashMap<>();
		private Bank.Question q;
		private Mixed m;
		private boolean open;

		@Override
		public void play() {
			intro("Das Duell", "Zwei spielen gegeneinander, bis einer drei Fragen hat. Alle anderen tippen, wer gewinnt.", "iron_sword", "f_duell");
			// Those who had the fewest moments of their own so far.
			List<Candidate> all = new ArrayList<>(players());
			Collections.shuffle(all, show.random);
			all.sort(java.util.Comparator.comparingInt(c -> c.stat("solo") + (c.bot() ? 5 : 0)));
			a = all.get(0);
			b = all.get(1);
			a.count("solo", 1);
			b.count("solo", 1);
			List<Candidate> rest = players().stream().filter(c -> c != a && c != b).toList();
			show.then(show.pace(60), () -> {
				show.card("duel", "a", a.seat, "b", b.seat, "score", new int[] {0, 0}, "text", "Tippt: Wer gewinnt das Duell?");
				show.cue(Sounds.QZ_NAME);
				show.cam("desk", "seat", a.seat);
				show.light("red", 0.8);
			});
			show.then(show.pace(40), () -> show.cam("desk", "seat", b.seat));
			if (!rest.isEmpty()) {
				show.question(() -> {
					show.cam("screen", "low", true);
					return new Ask(Ask.Kind.CHOICE, rest).options(List.of(a.name, b.name), List.of());
				}, time(8));
				show.then(1, () -> rest.forEach(c -> bets.put(c, show.ask().value(c))));
			}
			for (int i = 0; i < 5; i++) turn();
			show.then(show.pace(90), () -> {
				Candidate winner = pointsA == pointsB ? null : pointsA > pointsB ? a : b;
				show.show("winner", winner == null ? -1 : winner.seat, "text", winner == null ? "Unentschieden" : winner.name + " gewinnt");
				show.light("gold", 1);
				if (winner == null) {
					show.score(a, 40);
					show.score(b, 40);
				} else {
					show.score(winner, 100);
					show.score(winner == a ? b : a, 25);
					winner.count("duels", 1);
				}
				bets.forEach((c, bet) -> {
					if (winner != null && bet == (winner == a ? 0 : 1)) show.score(c, 40);
				});
				show.cue(Sounds.QZ_JACKPOT);
				show.crowd("cheer", 1);
				show.remark("bravo", 1);
			});
			show.pause(0);
		}

		private boolean over() {
			return pointsA >= 3 || pointsB >= 3;
		}

		private void turn() {
			show.then(1, () -> {
				if (over()) return;
				q = bank().draw(bank().questions, show.random, level(), x -> x.type().equals("choice") && x.text().length() < 100);
				m = mix(q.answers(), q.icons(), 1);
				show.card("duel", "a", a.seat, "b", b.seat, "score", new int[] {pointsA, pointsB}, "text", q.text(), "answers", m.labels(), "icons", m.icons());
				show.cue(Sounds.QZ_QUESTION);
			});
			show.until(20 * 13, () -> over() || show.ask().closed, () -> {
				if (over()) return;
				Ask ask = choice(List.of(a, b), m);
				ask.once = true;
				open = true;
				show.ask(ask, 20 * 12);
				show.music("fast");
			}, () -> {
				if (!over() && (show.now() >= show.ask().until || show.ask().given.size() == 2)) show.closeAsk();
			});
			show.then(show.pace(80), () -> {
				if (!open) return;
				open = false;
				show.show("truth", m.truth(), "solved", show.now(), "picks", picks(show.ask()), "score", new int[] {pointsA, pointsB});
			});
		}

		/** The first right answer takes the point, a wrong one leaves the field to the other. */
		@Override
		public void answered(Candidate c, Ask ask) {
			if (!open || ask.closed) return;
			show.cue(Sounds.QZ_BUZZ, 0.8F, 1);
			show.effect("buzz", "seat", c.seat);
			if (ask.right(c)) {
				if (c == a) pointsA++;
				else pointsB++;
				mark(c, true, true);
				show.cue(Sounds.QZ_RIGHT);
				show.crowd("clap", 0.6);
				show.closeAsk();
			} else {
				mark(c, false, true);
				show.cue(Sounds.QZ_WRONG);
			}
		}

		@Override
		public String label(Candidate c) {
			return c == a ? pointsA + " von 3" : c == b ? pointsB + " von 3" : "";
		}
	}

}
