package dev.kilabor.client;

/** Asks once more before everything is thrown away. */
final class Wipe {
	private static LabScreen asked;

	private Wipe() {
	}

	static void button(LabScreen t, float x, float y, float w) {
		t.button("wipe", "KI-Labor löschen", x, y, w, 15, () -> asked = t, "Löscht alles, was das KI-Labor je gespeichert hat.", "Vorher wird noch einmal gefragt.");
	}

	/** In the place of whatever stands there otherwise. @return false if nobody has asked for it */
	static boolean draw(LabScreen t, float x, float y, float w, float h) {
		if (asked != t) return false;
		Pen d = t.d;
		d.round(x - 1, y - 1, w + 2, h + 2, 4, Look.RED);
		t.board(x, y, w, h);
		float at = y + 9, in = w - 16;
		d.fitted("Alles endgültig löschen?", x + 8, at, 1.15F, in, Look.RED);
		at += 17;
		String[] lines = {
				"• Das ganze Training, Speedrun und PvP",
				"• Alle Generationen, Rekorde und Aufnahmen",
				"• Alle PvP-Gruppen, auch die im Papierkorb",
				"• Gespeicherte Arenen und alle Einstellungen",
				"• Die Welten des KI-Labors, mit allem, was du dort gebaut hast"};
		for (String line : lines) at += d.wrapped(line, x + 8, at, 0.85F, in, Look.TEXT) + 4;
		at += 3;
		at += d.wrapped("Das lässt sich nicht rückgängig machen. Deine anderen Welten und Mods bleiben, wie sie sind. Eine offene Welt wird vorher gespeichert und geschlossen.", x + 8, at, 0.8F, in, Look.GREY) + 5;
		d.wrapped("Die Mod selbst bleibt installiert. Willst du sie ganz loswerden, lösche danach ihre Jar aus dem Ordner „mods“.", x + 8, at, 0.8F, in, Look.GREY);
		float b = y + h - 48;
		t.big("keep", "Abbrechen", x + 8, b, in, 18, true, Look.GREEN, () -> asked = null);
		t.big("gone", "Ja, alles löschen", x + 8, b + 22, in, 18, true, Look.RED, () -> {
			asked = null;
			String no = LabWorld.wipe();
			if (no != null) t.say(no, Look.GOLD);
		});
		return true;
	}
}
