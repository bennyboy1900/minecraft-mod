package dev.lockout.mole;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Nobody may be sent to a place they cannot walk to. */
class MoleTownTest {
	private static Nav nav;

	@BeforeAll
	static void paint() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		nav = new Nav(Builder.paint());
	}

	@Test
	void everyPlaceOfWorkCanBeReached() {
		List<int[]> all = new ArrayList<>(List.of(Town.BELL, Town.SMELTER, Town.BOILER, Town.BREWER, Town.POST, Town.CRATES, Town.FUSE_FROM, Town.FUSE_TO, Town.RADIO, Town.RAIL_LEVER, Town.CAGE, Town.BOOK_LIBRARY, Town.BOOK_HALL));
		for (int[][] some : new int[][][] {Town.DROPS, Town.PIPES, Town.SWITCHES, Town.VALVES, Town.RELIEF, Town.FANS, Town.CANDLES, Town.MAILBOXES, Town.DIGS}) all.addAll(Arrays.asList(some));
		for (int[][] net : Town.HOLES) all.addAll(Arrays.asList(net));
		for (int gap : Town.RAIL_GAPS) all.add(new int[] {gap, Town.DEEP, Town.RAIL_Z});
		int[] home = nav.near(0, 0, 6, 2);
		List<String> lost = new ArrayList<>();
		for (int[] at : all) {
			int[] stand = nav.near(at[0], at[1], at[2], 2);
			if (stand == null || nav.path(home, stand) == null) lost.add(Arrays.toString(at) + " via " + Arrays.toString(stand));
		}
		assertEquals(List.of(), lost);
	}

	/** The walls of books are shut here, so whoever stands on the stairs has come from the mine. */
	@Test
	void secretStairsEndInTheMine() {
		assertEquals(true, nav.near(Town.BOOK_LIBRARY[0] - 1, -9, 22, 3) != null, "library");
		assertEquals(true, nav.near(7, -9, -35, 3) != null, "town hall");
	}

	@Test
	void everybodyHasASeat() {
		for (int i = 0; i < 12; i++) {
			var seat = Town.local(Town.seat(i, 12));
			assertEquals(true, nav.near(seat.x, 0, seat.z, 0) != null, "seat " + i);
		}
	}
}
