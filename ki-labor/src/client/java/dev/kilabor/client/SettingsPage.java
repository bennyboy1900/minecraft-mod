package dev.kilabor.client;

import dev.kilabor.lab.Lab;

/** What concerns the whole laboratory. */
final class SettingsPage {
	void draw(LabScreen t) {
		Pen d = t.d;
		Lab lab = LabScreen.lab();
		t.board(10, 36, 229, 249);
		t.head("Rechenleistung", 18, 43);
		t.slider("threads", "PC-Leistung fürs Training", lab.threads + " von " + Lab.CORES + " Kernen", 18, 54, 213, lab.threads - 1, Lab.CORES, k -> {
			lab.threads = k + 1;
			lab.saveAll();
		}, "Mehr Kerne lernen schneller, weniger lassen dem Spiel mehr Luft.", "Das Spiel hat immer Vorrang.");
		t.toggle("full", "Im Titelbild volle Leistung", 18, 79, 213, lab.full, v -> {
			lab.full = v;
			lab.saveAll();
		}, "Auf dem Titelbildschirm lernen die Bots dann am schnellsten");
		d.wrapped("Ruckelt das Spiel beim Zuschauen, nimm hier weniger Kerne oder pausiere das Training.", 18, 95, 0.8F, 213, Look.GREY);
		t.head("Anzeige", 18, 118);
		t.toggle("hud", "Infos beim Zuschauen einblenden", 18, 129, 213, Follow.hud, v -> Follow.hud = v);
		t.toggle("everything", "Alle Einstellungen und Zahlen zeigen", 18, 144, 213, lab.all, v -> {
			lab.all = v;
			lab.saveAll();
		}, "Für alle, die es genau wissen wollen");
		t.head("Speichern", 18, 164);
		d.wrapped("Passiert von selbst, jede Minute und beim Beenden.", 18, 175, 0.8F, 213, Look.GREY);
		t.button("save", "Jetzt speichern", 18, 190, 104, 16, () -> {
			lab.saveAll();
			t.say("Alles gespeichert", Look.GREEN);
		});
		t.button("folder", "Ordner öffnen", 127, 190, 104, 16, () -> com.mojang.blaze3d.Blaze3D.openUri(lab.folder.toUri()), "Einen Gruppenordner kannst du kopieren und weitergeben");
		d.wrapped("Tasten: " + Follow.OPEN.getTranslatedKeyMessage().getString() + " Menü, " + Follow.WATCH.getTranslatedKeyMessage().getString() + " dem besten Bot folgen oder aufhören, " + Follow.LAST.getTranslatedKeyMessage().getString() + " und " + Follow.NEXT.getTranslatedKeyMessage().getString()
				+ " Bot wechseln. Änderbar in den Minecraft-Optionen unter Steuerung.", 18, 220, 0.8F, 213, Look.GREY);
		Wipe.button(t, 18, 263, 213);
		if (Wipe.draw(t, 243, 36, 229, 249)) return;
		t.board(243, 36, 229, 249);
		t.head("So funktioniert es", 251, 43);
		String[] lines = {
				"1. Trainieren: Die Bots üben unsichtbar im Hintergrund, viel schneller als im echten Spiel. Du musst nichts weiter tun.",
				"2. Besser werden: Was klappt, gibt Punkte und wird öfter gemacht. Die Besten geben ihr Können von selbst weiter.",
				"3. Zuschauen: Ein Bot zeigt in normalem Tempo, was er kann.",
				"4. Kämpfen: Tritt selbst gegen sie an.",
				"Eine Generation ist ein gespeicherter Stand. Von Zeit zu Zeit machen alle eine Prüfung, dann beginnt die nächste.",
				"In echten Welten ist vieles schwerer als im Training, deshalb kommen die Bots dort noch nicht so weit."};
		float y = 57;
		for (String line : lines) y += d.wrapped(line, 251, y, 0.85F, 213, Look.TEXT) + 7;
	}
}
