package dev.lockout.quiz.rounds;

import dev.lockout.Sounds;
import dev.lockout.quiz.Ask;
import dev.lockout.quiz.Bank;
import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Demo;
import dev.lockout.quiz.Show;
import dev.lockout.quiz.Stagecraft;

import java.util.List;
import java.util.Map;

/** Three parts: fast knowledge, one last experiment, one last decision. And a decider when nobody is ahead. */
public final class Finale extends Base {
	private Lab lab;
	private Map<Candidate, Integer> stakes = Map.of();
	private boolean decider;

	@Override
	public void enter(Show show) {
		super.enter(show);
		progress = 1;
		if (!show.settings.get("qz_lab").equals("off")) {
			lab = new Lab("", show, false);
			lab.enter(show);
			lab.progress = 1;
		}
	}

	@Override
	public Stagecraft set() {
		return lab == null ? null : lab.set();
	}

	@Override
	public void play() {
		show.then(30, () -> {
			show.music("finale");
			show.light("dark", 0.15);
			show.cue(Sounds.QZ_FINALE);
			show.card("title", "text", "F I N A L E", "sub", "Drei Prüfungen, ein Pokal");
			show.cam("wide");
			show.hostAt(0, -6, 0);
		});
		show.talk("final");
		for (Candidate c : show.ranking().reversed()) {
			show.then(show.pace(34), () -> {
				show.light("gold", 0.7);
				show.cam("desk", "seat", c.seat);
				show.card("candidate", "seat", c.seat, "points", true);
				show.cue(Sounds.QZ_NAME);
			});
		}
		part("Teil 1", "Jede Frage ist schwerer als die davor.", "book", "final_1");
		int[] worth = {40, 50, 60, 75, 90};
		for (int i = 0; i < times(4); i++) {
			int level = show.settings.get("qz_level").equals("easy") ? i < 3 ? 1 : 2 : i < 2 ? 2 : 3;
			Bank.Question q = bank().draw(bank().questions, show.random, level, x -> x.type().equals("choice"));
			Quizzes.question(this, new Bank.Question(q.id(), q.category(), q.level(), q.type(), q.text(), q.answers(), q.right(), q.info(), q.icons(), ""), 11, worth[i]);
		}
		if (lab != null) {
			part("Teil 2", "Das letzte Experiment. Es zählt mehr als sonst.", "tnt", "final_2");
			lab.finale = true;
			lab.run();
		}
		part("Teil 3", "Erst setzen, dann schätzen.", "gold_block", "final_3");
		last();
		show.then(1, this::tie);
	}

	private void part(String title, String rule, String icon, String lines) {
		show.then(10, () -> {
			show.music("finale");
			show.light("gold", 0.8);
			show.cam("screen", "wide", true);
			show.card("format", "title", title, "rule", rule, "icon", icon);
			show.cue(Sounds.QZ_FORMAT);
			show.hostHome();
		});
		show.talk(lines);
	}

	/** Only the topic is known when everybody decides what to risk. */
	private void last() {
		String kind = bank().oldest(List.of("height_", "hearts_", "g_"), show.random);
		Bank.Guess g = bank().draw(bank().guesses, show.random, 2, x -> x.id().startsWith(kind));
		String topic = switch (kind) {
			case "height_" -> "Größe";
			case "hearts_" -> "Leben";
			default -> "Zahlen";
		};
		show.then(1, () -> stakes = Special.stakes(this, topic + ". Wer nah dran ist, gewinnt den Einsatz.", c -> Math.max(100, c.points), 18));
		show.then(1, () -> question(g));
	}

	private void question(Bank.Guess g) {
		show.then(40, () -> {
			show.card("scale", "text", g.text(), "icon", g.icon(), "min", g.min(), "max", g.max(), "decimals", g.decimals(), "unit", g.unit(), "points", 0);
			show.light("blue", 0.6);
			show.cue(Sounds.QZ_QUESTION);
			show.props.down(16);
			show.cam("stage", "tall", Demo.ruler(g.show()));
		});
		show.then(34, () -> demo(g.show()));
		show.question(() -> {
			show.cam("screen", "low", true);
			return new Ask(Ask.Kind.NUMBER, players()).range(g.min(), g.max(), g.min() + (g.max() - g.min()) / 5, g.decimals(), g.unit()).truth(g.value());
		}, time(22));
		hush(60);
		show.then(40 + 16 * players().size(), () -> {
			show.show("tips", picks(show.ask()), "tipsAt", show.now());
			show.cam("screen");
		});
		show.then(show.pace(60), () -> {
			show.cam("orbit", "a", dev.lockout.quiz.Studio.C.add(0, 3, 0), "radius", 12.0, "height", 4.0, "angle", 140.0, "speed", 0.9, "fov", 60.0);
			show.crowd("count", 1);
			show.cue(Sounds.QZ_ROLL);
		});
		show.then(show.pace(150), () -> {
			Ask ask = show.ask();
			show.light("gold", 1);
			show.show("truth", g.value(), "solved", show.now(), "info", "Wer höchstens 15 Prozent daneben liegt oder am nächsten dran ist, gewinnt den Einsatz.");
			if (Demo.ruler(g.show()) > 0) show.show("ruler", Demo.ruler(g.show()));
			int best = ask.given.values().stream().mapToInt(x -> Math.abs(x.value() - g.value())).min().orElse(0);
			for (Candidate c : ask.who) {
				int stake = stakes.getOrDefault(c, 0);
				int off = ask.given.containsKey(c) ? Math.abs(ask.value(c) - g.value()) : Integer.MAX_VALUE;
				boolean good = off == best || off <= g.value() * 0.15;
				if (stake > 0) show.score(c, good ? stake : -stake);
				mark(c, good, true);
			}
			show.cue(Sounds.QZ_REVEAL);
			show.crowd("cheer", 1);
			show.cam("screen");
		});
		recap(null, 100, 120);
		show.pause(0);
	}

	/** Same points at the top: one guess, the closest one wins. */
	private void tie() {
		List<Candidate> order = show.ranking();
		if (order.size() < 2 || order.get(0).points != order.get(1).points || decider) return;
		decider = true;
		List<Candidate> top = order.stream().filter(c -> c.points == order.getFirst().points).toList();
		show.talk("tiebreak");
		Bank.Guess g = bank().draw(bank().guesses, show.random, 2, x -> x.id().startsWith("uses_") || x.id().startsWith("g_"));
		show.then(20, () -> {
			show.card("scale", "text", g.text(), "icon", g.icon(), "min", g.min(), "max", g.max(), "decimals", g.decimals(), "unit", g.unit(), "points", 1);
			show.cue(Sounds.QZ_QUESTION);
		});
		show.question(() -> new Ask(Ask.Kind.NUMBER, top).range(g.min(), g.max(), g.min() + (g.max() - g.min()) / 5, g.decimals(), g.unit()).truth(g.value()), time(20));
		hush(40);
		show.then(100, () -> {
			Ask ask = show.ask();
			show.show("tips", picks(ask), "tipsAt", show.now(), "truth", g.value(), "solved", show.now() + 20);
			// The same guess again: whoever was faster.
			top.stream().filter(ask.given::containsKey).min(java.util.Comparator.comparingInt((Candidate c) -> Math.abs(ask.value(c) - g.value())).thenComparingInt(c -> ask.given.get(c).at()))
					.ifPresent(c -> show.score(c, 1));
			show.crowd("cheer", 1);
		});
		recap(0);
	}

	@Override
	public void tick() {
		if (lab != null) lab.tick();
	}

	@Override
	public void end() {
		if (lab != null) lab.end();
	}

	@Override
	public void answered(Candidate c, Ask ask) {
		if (lab != null) lab.answered(c, ask);
	}

	@Override
	public String label(Candidate c) {
		return stakes.containsKey(c) ? stakes.get(c) + " gesetzt" : "";
	}
}
