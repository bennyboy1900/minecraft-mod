package dev.lockout.quiz;

import dev.lockout.quiz.arena.Arenas;
import dev.lockout.quiz.arena.Dares;
import dev.lockout.quiz.lab.Experiments;
import dev.lockout.quiz.rounds.Screens;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Lists of everything the show has, so that a test can play it all without waiting for the dice. */
public final class Tour {
	private Tour() {
	}

	public static Collection<String> formats() {
		return Planner.FORMATS.stream().map(Planner.Format::id).toList();
	}

	public static Collection<String> tours() {
		return List.of("formats", "klappe", "experiment", "weiter", "arena", "schirm");
	}

	public static Collection<String> details() {
		List<String> all = new ArrayList<>();
		for (String format : List.of("klappe", "experiment", "weiter", "arena", "schirm")) all.addAll(details(format));
		return all;
	}

	private static Collection<String> details(String format) {
		return switch (format) {
			case "klappe" -> Dares.all().stream().map(d -> d.id()).toList();
			case "experiment" -> Experiments.names(false);
			case "weiter" -> Experiments.names(true);
			case "arena" -> Arenas.all().stream().map(e -> e.id()).toList();
			case "schirm" -> Screens.GAMES;
			default -> List.of();
		};
	}

	public static List<String> of(String what) {
		if (what.equals("formats")) return new ArrayList<>(formats());
		return new ArrayList<>(details(what).stream().map(d -> what + " " + d).toList());
	}
}
