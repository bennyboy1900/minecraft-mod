package dev.lockout.events;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeneTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void nothingIsForFree() {
		for (Gene gene : Gene.values()) {
			assertTrue(gene.changes.stream().anyMatch(Gene.Change::good), gene.id);
			assertTrue(gene.changes.stream().anyMatch(c -> !c.good()), gene.id);
		}
	}

	@Test
	void everythingHasANameAndAPicture() throws IOException {
		for (String language : new String[]{"de_de", "en_us"}) {
			String texts;
			try (var in = Gene.class.getResourceAsStream("/assets/lockout/lang/" + language + ".json")) {
				texts = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			}
			for (Gene gene : Gene.values()) for (Gene.Change c : gene.changes) assertTrue(texts.contains("\"" + c.key() + "\""), language + " " + c.key());
		}
		for (Gene gene : Gene.values()) assertNotNull(Gene.class.getResource("/assets/lockout/textures/gui/gene/" + gene.id + ".png"), gene.id);
	}

	@Test
	void oneGeneNeverDecidesARun() {
		Set<String> ids = new HashSet<>();
		for (Gene gene : Gene.values()) {
			assertTrue(ids.add(gene.id));
			assertTrue(Math.abs(gene.amount(Gene.Stat.DAMAGE)) <= 0.2, gene.id);
			assertTrue(Math.abs(gene.amount(Gene.Stat.SPEED)) <= 0.15, gene.id);
			assertTrue(Math.abs(gene.amount(Gene.Stat.HEARTS)) <= 6, gene.id);
		}
		assertEquals(27, ids.size());
	}
}
