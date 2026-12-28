package dev.lockout.test;

import net.minecraft.util.Util;

/** The time everything on the screen goes by while a film is made: 50 milliseconds a tick, however long the pictures take. */
final class Clock implements AutoCloseable {
	private static final long TICK = 50_000_000;
	/** Ten seconds later than it is, so that the big cards which tell what an event does are already gone. */
	private final long base = Util.getNanos() + 10_000_000_000L;
	private volatile long at, since;

	Clock() {
		at = 0;
		Rest.on = true;
		Util.setTimeSource(() -> base + at + (since == 0 ? 0 : System.nanoTime() - since));
	}

	/** Stands still this many ticks after the start. */
	void hold(double ticks) {
		since = 0;
		at = (long) (ticks * TICK);
	}

	/** Runs on, because without time there is no next tick. */
	void run() {
		since = System.nanoTime();
	}

	@Override
	public void close() {
		Rest.on = false;
		// Never back, or every animation would run twice.
		long ahead = Util.getNanos() - System.nanoTime();
		Util.setTimeSource(() -> System.nanoTime() + ahead);
	}
}
