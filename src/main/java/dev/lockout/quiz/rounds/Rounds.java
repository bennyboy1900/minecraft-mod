package dev.lockout.quiz.rounds;

import dev.lockout.quiz.Round;
import dev.lockout.quiz.Show;

/** Turns the name of a format into a round. */
public final class Rounds {
	private Rounds() {
	}

	/** @param detail picks a certain challenge, experiment or game, empty for whatever is due */
	public static Round create(String format, String detail, Show show, double progress) {
		Round round = switch (format) {
			case "quatsch" -> new Quizzes.TrueOrNot();
			case "sortier" -> new Quizzes.Sorting();
			case "ausreisser" -> new Quizzes.OddOne();
			case "craft" -> new Quizzes.Crafting();
			case "hoeher" -> new Quizzes.HigherLower();
			case "aussenseiter" -> new Quizzes.Outsider();
			case "blitz" -> new Quizzes.Blitz();
			case "schaetz" -> new OnStage.Guessing();
			case "werbinich" -> new OnStage.WhoAmI();
			case "wasfehlt" -> new OnStage.Missing();
			case "detektiv" -> new OnStage.Detective();
			case "sound" -> new Screens.Listening();
			case "zoom" -> new Screens.Zoom();
			case "schirm" -> new Screens.Game(detail, show);
			case "risiko" -> new Special.Risk();
			case "kiste" -> new Special.Chests();
			case "duell" -> new Special.Duel();
			case "klappe" -> new BigMouth(detail, show);
			case "experiment" -> new Lab(detail, show, false);
			case "weiter" -> new Lab(detail, show, true);
			case "arena" -> new ArenaRound(detail, show);
			default -> new Quizzes.Knowledge();
		};
		if (round instanceof Base base) base.progress = progress;
		return round;
	}
}
