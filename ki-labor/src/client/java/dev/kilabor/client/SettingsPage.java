package dev.kilabor.client;

import dev.kilabor.lab.Lab;

/** What concerns the whole laboratory. */
final class SettingsPage {
	void draw(LabScreen t) {
		Pen d = t.d;
		Lab lab = LabScreen.lab();
		t.board(10, 36, 229, 249);
		t.head("Rechenleistung", 18, 43);
		t.slider("threads", "Prozessorkerne fürs Training", lab.threads + " von " + Lab.CORES, 18, 54, 213, lab.threads - 1, Lab.CORES, k -> {
			lab.threads = k + 1;
			lab.saveAll();
		}, "Mehr Kerne lernen schneller, weniger lassen dem Spiel mehr Luft.", "Das Spiel hat immer Vorrang.");
		t.toggle("full", "Ohne offene Welt fast alle Kerne nutzen", 18, 79, 213, lab.full, v -> {
			lab.full = v;
			lab.saveAll();
		}, "Auf dem Titelbildschirm lernen die Bots dann am schnellsten");
		d.wrapped("Ruckelt das Spiel beim Zuschauen, nimm hier weniger Kerne oder pausiere das Training.", 18, 95, 0.8F, 213, Look.GREY);
		t.head("Anzeige", 18, 118);
		t.toggle("hud", "Infos beim Zuschauen einblenden", 18, 129, 213, Follow.hud, v -> Follow.hud = v);
		t.head("Speichern", 18, 144);
		d.wrapped("Alles wird jede Minute, beim Pausieren und beim Beenden gesichert. Von jeder Gruppe bleibt der vorige Stand als Sicherung liegen.", 18, 155, 0.8F, 213, Look.GREY);
		t.button("save", "Jetzt speichern", 18, 192, 104, 16, () -> {
			lab.saveAll();
			t.say("Alles gespeichert", Look.GREEN);
		});
		t.button("folder", "Ordner öffnen", 127, 192, 104, 16, () -> com.mojang.blaze3d.Blaze3D.openUri(lab.folder.toUri()), "Einen Gruppenordner kannst du kopieren und weitergeben");
		d.wrapped("Tasten: " + Follow.OPEN.getTranslatedKeyMessage().getString() + " Menü, " + Follow.WATCH.getTranslatedKeyMessage().getString() + " dem besten Bot folgen oder aufhören, " + Follow.LAST.getTranslatedKeyMessage().getString() + " und " + Follow.NEXT.getTranslatedKeyMessage().getString()
				+ " Bot wechseln. Änderbar in den Minecraft-Optionen unter Steuerung.", 18, 220, 0.8F, 213, Look.GREY);
		t.board(243, 36, 229, 249);
		t.head("Was ist gelernt und was ist programmiert?", 251, 43);
		String[] lines = {
				"Gelernt: jede Bewegung und jeder Schlag im Kampf, Springen, Brücken, MLG, Clutch, und im Survival die Entscheidung, was als Nächstes dran ist.",
				"Programmiert: die Regeln der Simulation, die Belohnungen und im Survival die Wegsuche und die Handgriffe beim Abbauen und Bauen. Rezepte und woher Items kommen, müssen sie selbst herausfinden.",
				"Kämpfe und Bewegung laufen in einer Nachbildung der Minecraft-Physik. Das ganze Spiel vom Holz bis zum Drachen wird in einer stark vereinfachten Fassung geübt, sonst wären Millionen Entscheidungen nicht möglich.",
				"In echten Welten benutzen die Bots dieselben Netze. Dort ist vieles schwerer, sie kommen deshalb meist nicht so weit wie in der Simulation."};
		float y = 57;
		for (String line : lines) y += d.wrapped(line, 251, y, 0.85F, 213, Look.TEXT) + 7;
	}
}
