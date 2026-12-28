package dev.lockout.core;

import dev.lockout.core.Notebook.Note;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotebookTest {
	@TempDir
	Path folder;

	@Test
	void everythingIsBackAfterARestart() throws IOException {
		Notebook book = new Notebook(folder);
		book.write("tornado", "a", new Note("Ben", "zu langsam\n- mehr „Wind“ & <Staub>", 5));
		book.write("tornado", "b", new Note("Alex", "gut", 6));
		book.see("tornado");
		book.save(id -> "Tornado", 360);
		Notebook again = new Notebook(folder);
		again.load();
		assertEquals(book.of("tornado"), again.of("tornado"));
		assertTrue(again.seen("tornado"));
		String text = Files.readString(folder.resolve("notizen.md"));
		assertTrue(text.contains("## Tornado (`tornado`)\n\n**Ben:**\n- zu langsam\n- mehr „Wind“ & <Staub>\n\n**Alex:**\n- gut\n"), text);
		assertTrue(text.contains("1 von 360"));
	}

	@Test
	void theNewerNoteWinsAndDeletedOnesStayAway() {
		Notebook book = new Notebook(null);
		assertFalse(book.write("rift", "a", new Note("Ben", "  \n ", 1)));
		assertTrue(book.write("rift", "a", new Note("Ben", "neu", 9)));
		assertFalse(book.write("rift", "a", new Note("Ben", "alt", 3)));
		assertTrue(book.write("rift", "a", new Note("Ben", "", 10)));
		assertFalse(book.write("rift", "a", new Note("Ben", "neu", 9)));
		assertEquals(0, book.written());
	}

	@Test
	void aBrokenFileIsKeptAside() throws IOException {
		Files.writeString(folder.resolve("notizen.json"), "{\"notes\": {\"x\"");
		assertThrows(IOException.class, () -> new Notebook(folder).load());
		try (var files = Files.list(folder)) {
			assertEquals(1, files.filter(f -> f.getFileName().toString().startsWith("notizen-kaputt-")).count());
		}
	}

	@Test
	void linesBecomePoints() {
		assertEquals(List.of("eins", "zwei", "drei-vier"), Notebook.points("- eins\n\n * zwei\n• drei-vier"));
	}
}
