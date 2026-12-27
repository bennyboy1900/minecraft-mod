package dev.lockout.core;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class FlightTest {
	private static int ticksTo(double goal, double climb) {
		double pace = Flight.START;
		int ticks = 0;
		while (pace < goal && ticks < 2000) {
			pace = Flight.next(pace, true, false, climb);
			ticks++;
		}
		return ticks;
	}

	@Test
	void wingsAfterSecondsThenLight() {
		int wings = ticksTo(Flight.WINGS, 1), light = ticksTo(Flight.LIGHT, 1);
		assertTrue(wings > 40 && wings < 80, "wings after " + wings);
		assertTrue(light > 140 && light < 220, "light after " + light);
		assertTrue(ticksTo(Flight.LIGHT, -1) < light, "down is faster than up");
	}

	@Test
	void neverFasterThan500() {
		double pace = 0;
		for (int i = 0; i < 2000; i++) pace = Flight.next(pace, true, false, -1);
		assertEquals(500, Pace.shown(pace));
		for (int i = 0; i < 2000; i++) pace = Flight.next(pace, false, false, -1);
		assertTrue(pace <= Flight.FASTEST);
		for (int i = 0; i < 200; i++) pace = Flight.next(pace, true, true, 0);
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
}
