package dev.lockout.quiz;

import dev.lockout.Sounds;
import dev.lockout.core.Settings;
import dev.lockout.game.PlayerData;
import dev.lockout.game.Report;
import dev.lockout.quiz.rounds.Awards;
import dev.lockout.quiz.rounds.Finale;
import dev.lockout.quiz.rounds.Rounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Runs the evening: opening, one round after the other with the table in between, finale, awards. */
public final class Director {
	private enum Part {
		OPENING, ROUNDS, FINALE, AWARDS, DONE
	}

	private final Show show;
	private final Planner planner;
	private Part part = Part.OPENING;
	private Round upcoming;
	private Planner.Format upcomingFormat;
	private boolean waiting, halftime;
	/** A test can ask for a certain round. */
	private final Report report = new Report();
	private String forced;
	private String forcedDetail = "";
	/** Rounds a test wants to see one after the other, as "format detail". */
	private final java.util.ArrayDeque<String> tour = new java.util.ArrayDeque<>();

	Director(Show show) {
		this.show = show;
		Settings s = show.settings;
		show.rounds = s.getInt("qz_rounds");
		Map<String, Double> frequency = new HashMap<>();
		for (String family : Planner.FAMILIES) {
			frequency.put(family, switch (s.get("qz_" + family)) {
				case "off" -> 0.0;
				case "rare" -> 0.4;
				case "often" -> 2.6;
				default -> 1.0;
			});
		}
		Set<String> off = new HashSet<>();
		for (Planner.Format f : Planner.FORMATS) if (!s.on("qf_" + f.id())) off.add(f.id());
		if (s.get("qz_history").equals("reset")) show.bank.forget();
		planner = new Planner(show.random, show.rounds, show.candidates.size(), frequency, off);
		show.next = this::advance;
	}

	public void force(String format, String detail) {
		if (format.equals("awards")) {
			finish();
			return;
		}
		if (!format.equals("finale") && Planner.FORMATS.stream().noneMatch(f -> f.id().equals(format))) return;
		forced = format;
		forcedDetail = detail;
		show.finishRound();
		show.clearLine();
		show.props.clear();
		upcoming = null;
		if (part != Part.ROUNDS) part = Part.ROUNDS;
		show.gates(false);
	}

	/** Plays all of these without stopping, for testing. */
	public void tour(List<String> rounds) {
		tour.addAll(rounds);
		String[] first = tour.poll().split(" ", 2);
		force(first[0], first.length > 1 ? first[1] : "");
	}

	/** True while everybody waits for the hall, so building may take more of every tick. */
	boolean waiting() {
		return waiting || part == Part.OPENING;
	}

	// ---- opening

	void start() {
		show.music("opening");
		show.light("dark", 0.15);
		show.card("title", "text", "Q U I Z", "sub", "mit Rainer Zufall");
		Vec3 c = Studio.C;
		int seconds = show.pace(100);
		show.then(seconds, () -> {
			show.cue(Sounds.QZ_THEME);
			show.fly(seconds, c.add(0, 30, 30), c.add(0, 12, 17), c.add(0, 14, -24), c.add(0, 9, -24), 74);
			show.crowd("cheer", 1);
		});
		show.then(10, () -> {
			show.light("gold", 1);
			show.cam("host", "far", true);
			show.hostAt(0, -7, 0);
		});
		show.talk("welcome");
		show.then(show.pace(20), () -> show.crowd("clap", 0.8));
		show.then(5, () -> {
			show.cam("desks");
			show.hostHome();
		});
		show.talk(show.candidates.stream().anyMatch(Candidate::bot) ? "bots" : show.teams() ? "teams" : "candidates");
		boolean many = show.candidates.size() > 4;
		for (Candidate candidate : show.candidates) {
			show.then(show.pace(many ? 44 : 75), () -> {
				show.cam("desk", "seat", candidate.seat);
				show.hostLook("desk:" + candidate.seat, "point");
				show.card("candidate", "seat", candidate.seat);
				show.cue(Sounds.QZ_NAME);
				show.say("candidate", candidate.name);
				show.crowd("clap", 0.5);
			});
		}
		show.then(1, () -> {
			show.cam("wide");
			show.card("title", "text", "Q U I Z", "sub", show.rounds + (show.settings.on("qz_finale") ? " Runden und ein Finale" : " Runden"));
		});
		show.talk("begin");
		show.then(show.pace(20), () -> show.crowd("clap", 1));
		part = Part.ROUNDS;
		choose();
	}

	// ---- between the rounds

	private double gap() {
		List<Candidate> order = show.ranking();
		int first = order.getFirst().points;
		return first < 100 ? 0 : (first - order.getLast().points) / (double) first;
	}

	private void choose() {
		if (!tour.isEmpty()) {
			String[] next = tour.poll().split(" ", 2);
			show.number = 1;
			upcomingFormat = Planner.format(next[0]);
			upcoming = Rounds.create(next[0], next.length > 1 ? next[1] : "", show, 0.5);
			show.log("tour: " + String.join(" ", next) + ", " + tour.size() + " left");
		} else if (show.number >= show.rounds) {
			if (!show.settings.on("qz_finale")) {
				upcoming = null;
				return;
			}
			upcoming = new Finale();
			upcomingFormat = null;
		} else {
			upcomingFormat = planner.next(gap());
			upcoming = Rounds.create(upcomingFormat.id(), "", show, show.number / (double) Math.max(1, show.rounds));
		}
		upcoming.enter(show);
	}

	/** The line of steps is empty: the next thing begins. */
	private void advance() {
		if (show.round() != null) {
			Round done = show.round();
			note();
			boolean table = show.gains.values().stream().anyMatch(p -> p != 0);
			show.finishRound();
			show.props.clear();
			if (part == Part.AWARDS) {
				end();
				return;
			}
			if (table && !(done instanceof Finale)) {
				standings();
				return;
			}
		}
		if (part == Part.DONE) return;
		if ("finale".equals(forced)) {
			forced = null;
			show.number = show.rounds;
			choose();
		}
		if (forced != null) {
			upcomingFormat = Planner.format(forced);
			upcoming = Rounds.create(forced, forcedDetail, show, 0.5);
			upcoming.enter(show);
			forced = null;
		}
		if (part == Part.FINALE || upcoming == null) {
			awards();
			return;
		}
		if (!halftime && show.rounds >= 8 && show.number == show.rounds / 2) {
			halftime = true;
			half();
			return;
		}
		waitForSet(() -> {
			boolean last = upcoming instanceof Finale;
			if (last) part = Part.FINALE;
			else show.number++;
			show.setRound(upcoming);
			upcoming.play();
			if (!last) choose();
			else upcoming = null;
		});
	}

	/** The hall behind the gates should have been ready long ago. If not, the host has a story to tell. */
	private void waitForSet(Runnable then) {
		Stagecraft set = upcoming.set();
		show.gates(false);
		show.until(20 * 60, () -> set == null || show.hall.ready(set), () -> waiting = set != null && !show.hall.ready(set), () -> {
			if (show.gatesShut() && !show.hall.ready(set) && show.hall.site().idle()) show.hall.prepare(set);
			if (show.age() > 40 && !show.speaking() && !show.hall.ready(set)) {
				show.cam("host");
				show.say("idle");
			}
		});
		show.then(1, () -> {
			waiting = false;
			then.run();
		});
	}

	private void note() {
		if (show.title().isEmpty()) return;
		show.gains.entrySet().stream().filter(e -> e.getValue() > 0).max(Map.Entry.comparingByValue()).ifPresentOrElse(
				e -> report.log(show.match.runningTicks(), e.getKey().team, show.icon(), "lockout.quiz.log.round", show.title(), e.getKey().name, Integer.toString(e.getValue())),
				() -> report.log(show.match.runningTicks(), -1, show.icon(), "lockout.quiz.log.nobody", show.title()));
	}

	private void standings() {
		boolean last = show.number >= show.rounds;
		show.then(show.pace(110 + 6 * show.here().size()), () -> {
			show.music("talk");
			show.light("gold", 1);
			show.hostHome();
			show.cam("screen");
			show.card("points");
			show.cue(Sounds.QZ_POINTS);
			show.crowd("clap", 0.6);
		});
		show.then(1, () -> {
			Candidate leader = show.newLeader();
			List<Candidate> order = show.ranking();
			if (leader != null) {
				show.cam("desk", "seat", leader.seat);
				show.cue(Sounds.LEAD, 0.7F, 1);
				show.remark("lead_change", 1);
			} else if (show.number > 3 && order.size() > 1 && order.get(0).points - order.get(1).points < 40) {
				show.remark("tight", 0.4);
			} else if (show.number > 3 && gap() > 0.7) {
				show.remark("runaway", 0.35);
			} else if (show.humans().stream().anyMatch(c -> c.asleep >= 3)) {
				show.remark("sleep", 0.8);
			} else {
				show.remark("transition", 0.55);
			}
		});
		show.pause(10);
		if (last && show.settings.on("qz_finale")) show.talk("last_round");
	}

	private void half() {
		show.then(10, () -> {
			show.cam("orbit", "a", Studio.C.add(0, 3, 4), "radius", 13.0, "height", 7.0, "angle", 200.0, "speed", 0.5, "fov", 70.0);
			show.card("ranking");
			show.music("opening");
			show.crowd("cheer", 0.9);
		});
		show.talk("halftime");
		show.then(show.pace(60), null);
		show.then(1, () -> show.music("talk"));
	}

	/** Builds ahead as soon as the hall is free. */
	void tick() {
		if (upcoming == null || upcoming.set() == null || part == Part.DONE) return;
		boolean inUse = show.round() != null && show.round().set() != null;
		if (!inUse && show.gatesShut() && show.hall.site().idle() && !show.hall.ready(upcoming.set())) show.hall.prepare(upcoming.set());
	}

	// ---- the end

	/** The host of the game wants to stop now. */
	void finish() {
		if (part == Part.AWARDS || part == Part.DONE) return;
		show.finishRound();
		show.clearLine();
		show.props.clear();
		show.gates(false);
		awards();
	}

	private void awards() {
		part = Part.AWARDS;
		show.bank.save();
		Awards round = new Awards();
		round.enter(show);
		show.setRound(round);
		round.play();
	}

	private void end() {
		part = Part.DONE;
		for (Candidate c : show.candidates) {
			PlayerData data = c.id == null ? null : show.match.data(c.id);
			if (data == null) continue;
			c.stats().forEach((stat, value) -> data.stats.put("qz_" + stat, value));
			data.stats.put("qz_points", c.points);
		}
		Candidate best = show.ranking().getFirst();
		int team = best.team;
		if (show.teams()) team = show.candidates.stream().map(c -> c.team).distinct().max(java.util.Comparator.comparingDouble(show::teamPoints)).orElse(team);
		// The computer cannot take the cup home.
		show.match.finish(team);
	}

	/** The table behind the results key. */
	CompoundTag result() {
		// The computer candidates are part of the table like everybody else.
		List<PlayerData> ranking = new ArrayList<>();
		for (Candidate c : show.ranking()) {
			PlayerData data = new PlayerData(c.id == null ? new java.util.UUID(0, c.seat) : c.id);
			data.name = c.name;
			data.team = c.team;
			c.stats().forEach((stat, value) -> data.stats.put("qz_" + stat, value));
			data.stats.put("qz_points", c.points);
			ranking.add(data);
		}
		ListTag awards = new ListTag();
		Report.award(awards, "quiz_wiki", ranking, "qz_correct", 3);
		Report.award(awards, "quiz_mouth", ranking, "qz_bids", 1);
		Report.award(awards, "quiz_arena", ranking, "qz_arena", 1);
		Report.award(awards, "quiz_buzzer", ranking, "qz_buzz", 1);
		return report.write(List.of("qz_points:gold_ingot", "qz_correct:book", "qz_wrong:barrier", "qz_bids:goat_horn", "qz_arena:iron_sword"), ranking, awards);
	}

	public Planner planner() {
		return planner;
	}
}
