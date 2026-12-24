package dev.lockout.quiz.rounds;

import dev.lockout.Sounds;
import dev.lockout.quiz.Ask;
import dev.lockout.quiz.Bank;
import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Hall;
import dev.lockout.quiz.Show;
import dev.lockout.quiz.Stagecraft;
import dev.lockout.quiz.Tags;
import dev.lockout.quiz.lab.Experiment;
import dev.lockout.quiz.lab.Experiments;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** What happens if? Everybody says what they expect, and then it is done. */
final class Lab extends Base {
	private final Experiment test;
	/** In the finale it is worth more. */
	boolean finale;
	private boolean placed, running;

	Lab(String detail, Show show, boolean machine) {
		Experiment wanted = Experiments.create(detail);
		if (wanted == null) wanted = Experiments.create(show.bank.oldest(Experiments.names(machine).stream().map(n -> "lab:" + n).toList(), show.random).substring(4));
		test = wanted;
	}

	@Override
	public Stagecraft set() {
		return test.set();
	}

	@Override
	public void play() {
		intro(test.machine ? "Wie geht es weiter?" : "Was passiert, wenn?", test.machine ? "Schaut euch die Maschine an und tippt, was sie macht. Dann legt Rainer den Hebel um." : "Tippt, was gleich passiert. Dann probieren wir es wirklich aus.", test.machine ? "lever" : "redstone_torch", test.machine ? "f_weiter" : "f_experiment");
		run();
	}

	void run() {
		show.until(20 * 45, () -> show.hall.ready(test.set()), null, () -> {
			show.hurry = true;
			if (show.gatesShut() && show.hall.site().idle() && !show.hall.ready(test.set())) show.hall.prepare(test.set());
		});
		int flight = show.pace(test.machine ? 70 : 120);
		show.then(26, () -> {
			show.hurry = false;
			test.prepare(show);
			placed = true;
			show.gates(true);
			show.music("think");
			show.light("blue", 0.6);
			show.hostAt(6.5, -13.2, 0);
			show.hostLook("gate", "point");
			show.cam("gates");
		});
		show.then(flight, () -> {
			Vec3 to = test.focus() == null ? Hall.at(0, 2, 0) : test.focus();
			double r = Math.max(5, test.wide());
			show.fly(flight, to.add(-r - 1, 1.5 + r * 0.6, r + 4), to.add(r * 0.6, 1 + r * 0.3, r * 0.75), to, to, 60);
			// Under the picture of the flight, so everybody knows what they are looking at.
			board("");
			show.tell(test.rules);
		});
		show.pause(show.pace(20));
		show.then(20, () -> {
			Vec3 at = test.focus() == null ? Hall.at(0, 2, 0) : test.focus();
			double r = Math.max(5, test.wide());
			show.cam("stay", "from", at.add(0, 1 + r * 0.42, r + 1.5), "look", at, "fov", 60.0);
			board(test.question);
			show.cue(Sounds.QZ_QUESTION);
		});
		show.question(() -> {
			Ask ask;
			if (test.number()) {
				ask = new Ask(Ask.Kind.NUMBER, players()).range(0, test.max, test.start, 0, test.unit);
				ask.truth = Math.max(1, test.start);
				ask.spread = 0.6;
			} else {
				ask = new Ask(Ask.Kind.CHOICE, players()).options(test.options, test.icons);
				// The computer knows as little as everybody else.
				ask.truth = show.random.nextInt(test.options.size());
			}
			return ask;
		}, time(15));
		show.then(show.pace(80), () -> {
			show.closeAsk();
			show.show("votes", picks(show.ask()), "votesAt", show.now(), "ask", "");
			show.cue(Sounds.QZ_LOCK);
			show.light("dark", 0.3);
			show.music("silence");
			show.remark("exp_ready", 0.7);
		});
		show.pause(4);
		for (int i = 3; i > 0; i--) {
			int left = i;
			show.then(20, () -> {
				show.show("count", left);
				show.cue(Sounds.QZ_COUNT);
				if (left == 3) show.crowd("count", 1);
			});
		}
		show.until(test.limit(), test::finished, () -> {
			show.music("fast");
			show.light("violet", 0.7);
			show.show("count", 0, "started", show.now(), "limit", test.limit(), "votes", List.of());
			show.cue(Sounds.QZ_GONG);
			test.go();
			running = true;
		}, () -> {
			watch();
			if (show.now() % 5 == 0) rows();
			if (show.age() % 130 == 100) show.crowd(show.random.nextBoolean() ? "gasp" : "cheer", 0.5);
		});
		show.then(show.pace(46), () -> {
			rows();
			running = false;
			show.cue(Sounds.QZ_REVEAL);
			show.crowd("cheer", 0.9);
		});
		show.then(show.pace(100), this::solve);
		show.then(show.pace(110 + Math.min(70, test.info.length() / 2) + 6 * players().size()), () -> {
			int result = test.result();
			show.show("text", test.question);
			show.recap(test.number() ? Bank.number(result, 0) + " " + test.unit : result == 0 ? "Unentschieden" : named(result));
		});
		show.pause(0);
		show.then(1, this::end);
	}

	private void board(String ask) {
		show.card("lab", "title", test.question, "rules", test.rules, "icon", test.icon, "options", test.options, "icons", test.icons, "unit", test.unit, "max", test.max, "ask", ask, "rows", List.of());
	}

	private String named(int result) {
		List<String> list = new ArrayList<>();
		for (int i = 0; i < test.options.size(); i++) if ((result >> i & 1) == 1) list.add(test.options.get(i));
		return result == 0 ? "UNDECIDED" : String.join(" + ", list);
	}

	private void rows() {
		List<CompoundTag> list = new ArrayList<>();
		for (Experiment.Row r : test.rows) list.add(Tags.of("label", r.label, "icon", r.icon, "value", r.value, "of", r.of, "text", r.text));
		show.show("rows", list);
	}

	/** The camera stays close to where it happens. */
	private void watch() {
		if (show.age() % 4 != 1) return;
		Vec3 at = test.focus() == null ? Hall.at(0, 1, 0) : test.focus();
		double a = 0.5 * Math.sin(show.age() * 0.008), r = Math.max(6, test.wide());
		show.cam("track", "from", at.add(Math.sin(a) * r, 2 + r * 0.32, Math.cos(a) * r), "look", at, "fov", 60.0);
	}

	private void solve() {
		int result = test.result(), base = finale ? 150 : test.number() ? 100 : 75;
		show.music("talk");
		show.light("gold", 1);
		show.cam("screen");
		show.log("experiment " + test.id + ": " + (test.number() ? result + " " + test.unit : named(result)) + " after " + test.seconds() + " s, " + test.verdict());
		boolean undecided = !test.number() && result == 0;
		show.show("result", result, "solved", show.now(), "picks", picks(show.ask()), "verdict", test.verdict(), "info", test.info);
		if (!test.number()) show.ask().outcome = result;
		int right = 0;
		if (undecided) {
			show.say("exp_timeout");
		} else if (test.number()) {
			right = OnStage.tally(this, show.ask(), result, base);
			show.cue(right > 0 ? Sounds.QZ_RIGHT : Sounds.QZ_WRONG);
		} else {
			for (Candidate c : show.ask().who) {
				boolean good = show.ask().right(c);
				mark(c, good, show.ask().given.containsKey(c));
				if (good) {
					show.score(c, base);
					c.count("prophet", 1);
					right++;
				}
			}
			show.cue(right > 0 ? Sounds.QZ_RIGHT : Sounds.QZ_WRONG);
		}
		if (!undecided) show.say(right == 0 ? "exp_surprise" : "exp_done");
	}

	@Override
	public void tick() {
		if (placed) test.tick();
	}

	@Override
	public void end() {
		if (!placed) return;
		placed = false;
		test.end();
		show.hall.used();
		show.gates(false);
		show.hostHome();
		show.hurry = false;
	}

	@Override
	public boolean skippable() {
		return !running;
	}
}
