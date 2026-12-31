package dev.kilabor.client;

/** The parts of the main menu. */
enum Page {
	HOME("Übersicht"), TRAINING("Training"), BOTS("Bots"), WORLDS("Welten"), DUEL("Duell"), STATS("Statistiken"), SETTINGS("Einstellungen");

	final String title;

	Page(String title) {
		this.title = title;
	}
}
