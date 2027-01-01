package dev.kilabor.lab;

import dev.kilabor.macro.Quest;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** What a new group of fighters can do from the first second on. It was trained with the same programme, only for longer. */
final class Primer {
	static final List<String> FILES = List.of("gruppe.bin", "meister.bin");

	private Primer() {
	}

	/** @return false if there is nothing to begin with, then it begins at zero */
	static boolean teach(Group g) {
		if (g.config.quest != Quest.PVP) return false;
		Path dir = null;
		try {
			dir = Files.createTempDirectory("ki-labor");
			for (String f : FILES) try (InputStream in = Primer.class.getResourceAsStream("/kilabor/pvp/" + f)) {
				if (in == null) return false;
				Files.copy(in, dir.resolve(f));
			}
			g.inherit(Store.read(dir));
			g.news.clear();
			g.tell("Startet mit dem Können aus einem langen Training");
			return true;
		} catch (IOException | RuntimeException e) {
			// Then they learn it the long way.
			return false;
		} finally {
			if (dir != null) try {
				for (String f : FILES) Files.deleteIfExists(dir.resolve(f));
				Files.deleteIfExists(dir);
			} catch (IOException e) {
				dir.toFile().deleteOnExit();
			}
		}
	}
}
