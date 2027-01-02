package dev.kilabor.client;

/** The parts of the menus. Learning from nothing and the fights have nothing to do with each other, so each has its own. */
enum Page {
	RACE("Übersicht", Area.RACE), PROGRESS("Fortschritt", Area.RACE), LEARNED("Gelernt", Area.RACE), CLASSES("Generationen", Area.RACE), FREE("Zuschauen", Area.RACE), RULES("Optionen", Area.RACE),
	HOME("Übersicht", Area.PVP), TRAINING("Training", Area.PVP), BOTS("Bots", Area.PVP), WORLDS("Zuschauen", Area.PVP), DUEL("Duell", Area.PVP), STATS("Statistiken", Area.PVP), SETTINGS("Einstellungen", Area.PVP);

	enum Area {
		RACE("Lernen"), PVP("PvP");

		final String title;

		Area(String title) {
			this.title = title;
		}
	}

	final String title;
	final Area area;

	Page(String title, Area area) {
		this.title = title;
		this.area = area;
	}
}
