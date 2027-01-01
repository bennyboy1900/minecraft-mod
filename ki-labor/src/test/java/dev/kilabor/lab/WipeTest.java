package dev.kilabor.lab;

import dev.kilabor.macro.Quest;
import dev.kilabor.play.School;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class WipeTest {
	@Test
	void everythingOfTheLaboratoryIsGoneAndNothingElse(@TempDir Path dir) throws Exception {
		Path folder = dir.resolve("ki-labor"), other = dir.resolve("fremd");
		Files.createDirectories(other);
		Files.writeString(other.resolve("wichtig.txt"), "bleibt");
		Files.createDirectories(folder);
		Files.writeString(folder.resolve("notiz.txt"), "von Hand");
		Lab lab = new Lab(folder);
		School.open(folder);
		School.bots(8);
		Files.writeString(folder.resolve("speedrun/runs/lauf-1.gz"), "x");
		Group first = lab.create(new Config(Quest.PVP)), second = lab.create(new Config(Quest.PVP));
		lab.remove(first);
		lab.start(second);
		Thread.sleep(300);
		lab.saveAll();
		try {
			Files.createSymbolicLink(folder.resolve("gruppen/link"), other);
		} catch (java.io.IOException | UnsupportedOperationException e) {
			// Not everywhere allowed.
		}
		assertTrue(Files.exists(folder.resolve("papierkorb")));

		assertTrue(School.wipe());
		assertTrue(lab.wipe());
		Thread.sleep(500);

		assertTrue(lab.groups.isEmpty());
		assertEquals(4, School.bots());
		for (String gone : new String[]{"gruppen", "papierkorb", "labor.txt", "speedrun/training.json", "speedrun/runs/lauf-1.gz"}) assertFalse(Files.exists(folder.resolve(gone)), gone);
		assertTrue(Files.exists(folder.resolve("notiz.txt")));
		assertEquals("bleibt", Files.readString(other.resolve("wichtig.txt")));

		// And it goes on like on the first day.
		School.bots(2);
		lab.create(new Config(Quest.PVP));
		assertTrue(Files.exists(folder.resolve("speedrun/training.json")));
		assertTrue(Files.isDirectory(folder.resolve("gruppen")));
	}
}
