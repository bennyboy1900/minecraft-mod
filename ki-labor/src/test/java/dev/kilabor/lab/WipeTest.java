package dev.kilabor.lab;

import dev.kilabor.macro.Quest;
import dev.kilabor.life.Academy;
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
		Academy.open(folder, x -> {});
		Academy.save();
		// What earlier versions have left behind goes as well.
		Files.createDirectories(folder.resolve("speedrun/runs"));
		Files.writeString(folder.resolve("speedrun/runs/lauf-1.gz"), "x");
		assertTrue(Files.exists(folder.resolve("lernen/gehirn.bin")));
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

		assertTrue(Academy.wipe());
		assertTrue(lab.wipe());
		Thread.sleep(500);

		assertTrue(lab.groups.isEmpty());
		assertEquals(0, Academy.generation());
		for (String gone : new String[]{"gruppen", "papierkorb", "labor.txt", "lernen/gehirn.bin", "speedrun/runs/lauf-1.gz"}) assertFalse(Files.exists(folder.resolve(gone)), gone);
		assertTrue(Files.exists(folder.resolve("notiz.txt")));
		assertEquals("bleibt", Files.readString(other.resolve("wichtig.txt")));

		// And it goes on like on the first day.
		Academy.save();
		lab.create(new Config(Quest.PVP));
		assertTrue(Files.exists(folder.resolve("lernen/gehirn.bin")));
		assertTrue(Files.isDirectory(folder.resolve("gruppen")));
	}
}
