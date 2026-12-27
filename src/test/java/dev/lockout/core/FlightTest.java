package dev.lockout.core;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class FlightTest {
	private static int ticksTo(double goal, double climb) {
		double pace = Flight.START;
		int ticks = 0;
		while (pace < goal && ticks < 2000) {
			pace = Flight.next(pace, true, false, false, 0, climb);
			ticks++;
		}
		return ticks;
	}

	@Test
	void wingsAfterSecondsThenLight() {
		int wings = ticksTo(Flight.WINGS, 1), light = ticksTo(Flight.LIGHT, 1);
		assertTrue(wings > 30 && wings < 80, "wings after " + wings);
		assertTrue(light > 140 && light < 220, "light after " + light);
		assertTrue(ticksTo(Flight.LIGHT, -1) < light, "down is faster than up");
	}

	@Test
	void neverFasterThan500() {
		double pace = 0;
		for (int i = 0; i < 2000; i++) pace = Flight.next(pace, true, false, false, 0, -1);
		assertEquals(500, Pace.shown(pace));
		for (int i = 0; i < 2000; i++) pace = Flight.next(pace, false, false, false, 0, -1);
		assertTrue(pace <= Flight.FASTEST);
		for (int i = 0; i < 200; i++) pace = Flight.next(pace, true, true, false, 0, 0);
		assertEquals(0, pace);
	}

	@Test
	void formsDoNotFlicker() {
		assertEquals(Flight.OFF, Flight.form(Flight.OFF, 9));
		assertEquals(Flight.JETS, Flight.form(Flight.FREE, Flight.WINGS));
		assertEquals(Flight.JETS, Flight.form(Flight.JETS, Flight.WINGS * 0.9));
		assertEquals(Flight.FREE, Flight.form(Flight.JETS, 1));
		assertEquals(Flight.BOLT, Flight.form(Flight.JETS, Flight.LIGHT));
		assertEquals(Flight.BOLT, Flight.form(Flight.BOLT, Flight.LIGHT * 0.8));
		assertEquals(Flight.JETS, Flight.form(Flight.BOLT, Flight.LIGHT * 0.5));
		assertTrue(Flight.heat(Flight.JETS, Flight.LIGHT) > 0.999 && Flight.heat(Flight.BOLT, Flight.LIGHT) == 0 && Flight.heat(Flight.JETS, Flight.WINGS) == 0);
	}

	@Test
	void flyersMeetInAllDirections() {
		assertEquals(0.5, Flight.meet(0, 10, 0, 0, -20, 0, 1), 1e-9);
		assertEquals(-1, Flight.meet(3, 10, 0, 0, -20, 0, 2));
		assertEquals(-1, Flight.meet(0, 10, 0, 0, 20, 0, 2));
	}

	@Test
	void everybodyHasAnotherColour() {
		assertEquals(Flight.COLORS.length, Arrays.stream(Flight.COLORS).distinct().count());
	}

	@Test
	void boostSlidesAndDives() {
		assertTrue(Flight.next(3, true, false, true, 0, 0) - 3 > 2 * (Flight.next(3, true, false, false, 0, 0) - 3), "boost is worth it");
		assertEquals(Flight.FASTEST, Flight.next(Flight.FASTEST, true, false, true, 0, -1));
		assertTrue(Flight.next(4, false, true, false, 1, 0) > Flight.next(4, false, true, false, 0, 0), "a slide keeps speed");
		assertTrue(Flight.next(2, false, false, false, 0, -1) > 2 && Flight.next(2, false, false, false, 0, 1) < 2, "height turns into speed and back");
		assertTrue(Flight.turn(4, true) > Flight.turn(4, false));
		assertEquals(0, Flight.sling(4));
		assertTrue(Flight.sling(12) > 0 && Flight.sling(500) <= 1.1);
		double fuel = 1;
		int ticks = 0;
		for (; fuel > 0; ticks++) fuel = Flight.fuel(fuel, true, false);
		assertTrue(ticks > 40 && ticks < 50, "empty after " + ticks);
		assertTrue(Flight.fuel(0, false, true) > Flight.fuel(0, false, false));
	}
}
