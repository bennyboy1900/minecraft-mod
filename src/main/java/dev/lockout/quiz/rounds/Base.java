package dev.lockout.quiz.rounds;

import dev.lockout.Sounds;
import dev.lockout.quiz.Ask;
import dev.lockout.quiz.Bank;
import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Demo;
import dev.lockout.quiz.Facts;
import dev.lockout.quiz.Round;
import dev.lockout.quiz.Tags;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

/** What most rounds at the desks have in common: a title, questions with an answer to wait for, points. */
abstract class Base extends Round {
	/** 0 at the beginning of the show, 1 at its end. */
	double progress;

	/** 1 to 3, from the setting and how late it is. */
	int level() {
		double r = show.random.nextDouble();
		return switch (show.settings.get("qz_level")) {
			case "easy" -> r < 0.75 ? 1 : 2;
			case "hard" -> r < 0.35 ? 2 : 3;
			case "expert" -> 3;
			default -> r < 0.12 - progress * 0.12 ? 1 : r < 0.7 - progress * 0.3 ? 2 : 3;
		};
	}

	/** Seconds to answer, by the setting. */
	int time(int seconds) {
		return seconds * 20 * show.settings.getInt("qz_time") / 100;
	}

	/** Points for a right answer of a difficulty. */
	static int worth(int level) {
		return switch (level) {
			case 1 -> 50;
			case 2 -> 60;
			default -> 75;
		};
	}

	/** How often something is repeated in one round, by the length the host has set. */
	int times(int usual) {
		return switch (show.settings.get("qz_pace")) {
			case "short" -> Math.max(1, usual - 1);
			case "long" -> usual + 1;
			default -> usual;
		};
	}

	/** Title on the screen, while the host explains. */
	void intro(String title, String rule, String icon, String lines) {
		show.titled(title, icon);
		show.then(6, () -> {
			show.music("intro");
			show.light("violet", 0.8);
			show.cam("screen", "wide", true);
			show.card("format", "title", title, "rule", rule, "icon", icon);
			show.cue(Sounds.QZ_FORMAT);
			show.hostHome();
			show.hostLook("desks", "talk");
		});
		show.talk(lines);
		show.then(show.pace(14), null);
	}

	/** Shows the question. Everything else of the card belongs to the round. */
	void open(CompoundTag card) {
		show.light("blue", 0.7);
		show.cam("screen");
		show.hostLook("screen", "point");
		show.cue(Sounds.QZ_QUESTION);
	}

	List<Candidate> players() {
		return show.here();
	}

	/** Shuffled answers of a question whose first {@code right} answers are right. */
	record Mixed(List<String> labels, List<String> icons, int truth, int bits) {
	}

	Mixed mix(List<String> answers, List<String> icons, int right) {
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < answers.size(); i++) order.add(i);
		java.util.Collections.shuffle(order, show.random);
		List<String> labels = new ArrayList<>(), pictures = new ArrayList<>();
		int bits = 0;
		for (int i = 0; i < order.size(); i++) {
			labels.add(answers.get(order.get(i)));
			if (icons.size() == answers.size()) pictures.add(icons.get(order.get(i)));
			if (order.get(i) < right) bits |= 1 << i;
		}
		return new Mixed(labels, pictures, order.indexOf(0), bits);
	}

	/** The moment before the answer: quiet, a little darker. */
	void hush(int ticks) {
		show.then(show.pace(ticks), () -> {
			show.closeAsk();
			show.music("silence");
			show.light("dark", 0.35);
			show.cue(Sounds.QZ_LOCK);
			show.remark("suspense", 0.35);
		});
	}

	/** Marks the right answer and shows who took what. */
	void solve(int truth) {
		show.light("gold", 1);
		show.show("truth", truth, "solved", show.now(), "picks", picks(show.ask()));
	}

	/** After the answer has lit up on the screen: a table that stays long enough to be read. */
	void recap(int info) {
		recap(null, info, 100);
	}

	/** @param truth the answer in words, or null for what the question itself says */
	void recap(String truth, int info, int ticks) {
		show.then(show.pace(ticks + Math.min(70, info / 2) + 6 * show.here().size()), () -> show.recap(truth == null ? show.ask().truth() : truth));
	}

	/** Seats and what they chose, for the small heads next to the answers. */
	static List<int[]> picks(Ask ask) {
		List<int[]> list = new ArrayList<>();
		if (ask != null) ask.given.forEach((c, g) -> list.add(new int[] {c.seat, g.value()}));
		return list;
	}

	/** Points, statistics and a remark for a question with one right answer. */
	void judge(Ask ask, int points) {
		int right = 0;
		for (Candidate c : ask.who) {
			if (!c.online) continue;
			boolean good = ask.right(c);
			mark(c, good, ask.given.containsKey(c));
			if (good) {
				show.score(c, points);
				right++;
			} else {
				c.doubled = false;
			}
		}
		react(right, ask.who.size(), ask.given.size());
	}

	void mark(Candidate c, boolean good, boolean answered) {
		if (good) {
			c.count("correct", 1);
			c.streak++;
			c.best("streak", c.streak);
		} else {
			if (answered) c.count("wrong", 1);
			c.streak = 0;
		}
	}

	void react(int right, int of, int answered) {
		if (right > 0) {
			show.cue(Sounds.QZ_RIGHT);
			show.crowd("clap", 0.4 + 0.6 * right / of);
			Candidate hot = show.here().stream().filter(c -> c.streak >= 4 && !c.bot()).findFirst().orElse(null);
			if (hot != null && show.random.nextDouble() < 0.4) show.say("streak");
			else show.remark(right == of ? "right_all" : "right_some", 0.75);
		} else {
			show.cue(Sounds.QZ_WRONG);
			show.crowd(show.random.nextBoolean() ? "aww" : "laugh", 0.8);
			show.remark(answered == 0 ? "nobody" : "wrong_all", 0.9);
		}
	}

	/** The platform sinks, something is put on it, and it comes back with it. */
	void prepareDemo() {
		show.props.down(24);
	}

	void demo(String spec) {
		show.props.clear();
		Demo.put(show, spec);
		show.props.up(30);
		show.cue(Sounds.QZ_LIFT);
	}

	void lift(Runnable things) {
		show.props.clear();
		things.run();
		show.props.up(34);
		show.cue(Sounds.QZ_LIFT);
	}

	static String name(String item) {
		return Facts.name(item);
	}

	static CompoundTag tag(Object... pairs) {
		return Tags.of(pairs);
	}

	Ask choice(Collection<Candidate> who, Mixed m) {
		return new Ask(Ask.Kind.CHOICE, who).options(m.labels, m.icons).truth(m.truth);
	}

	/**
	 * One complete question with a single right answer: card, answers, silence, solution, points.
	 *
	 * @param card builds the card; the type and everything that is special about it
	 */
	void ask(Runnable card, Supplier<Ask> ask, int ticks, int points, String info, String demo) {
		ask(card, ask, ticks, points, info, demo, () -> {
		});
	}

	void ask(Runnable card, Supplier<Ask> ask, int ticks, int points, String info, String demo, Runnable solved) {
		show.then(1, () -> {
			card.run();
			open(show.card());
			if (!demo.isEmpty()) prepareDemo();
		});
		show.question(ask, ticks);
		hush(28);
		show.then(show.pace(info.isEmpty() ? 64 : 84), () -> {
			solve(show.ask().truth);
			if (!info.isEmpty()) show.show("info", info);
			judge(show.ask(), points);
			solved.run();
			// The picture stays with the answer, the thing on the stage is only decoration.
			if (!demo.isEmpty()) demo(demo);
			show.hostLook("screen", "point");
		});
		recap(info.length());
		show.pause(0);
	}

	Bank bank() {
		return show.bank;
	}
}
