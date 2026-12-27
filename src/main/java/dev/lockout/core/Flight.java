package dev.lockout.core;

/** The numbers behind "Supersonic": how fast somebody flies, and what becomes of them on the way. */
public final class Flight {
	/** On the ground, flying with bare hands, with jet wings, and as a flash of light. */
	public static final int OFF = 0, FREE = 1, JETS = 2, BOLT = 3;
	/** Blocks per tick: the first leap, the wings, the flash, and 500 km/h. More than that no host can load. */
	public static final double START = 0.85, WINGS = 150 / Pace.KMH, LIGHT = 400 / Pace.KMH, FASTEST = 500 / Pace.KMH;
	/** Up to here a wall is only a wall and the ground is only the ground. */
	public static final double SOFT = 1.0;
	/** Hitting something flatter than this only scrapes along. */
	public static final double GRAZE = 0.3;
	/** One for each player. Neighbours in the list are as different as can be. */
	public static final int[] COLORS = {0x2E8BFF, 0xA63CFF, 0x35FF5A, 0xFF3A32, 0xFFC61A, 0xFF4FCB, 0x22F2EE, 0xFF7E1E, 0xF4F6FF, 0xB6FF1F};

	private Flight() {
	}

	/**
	 * Speed after one more tick.
	 *
	 * @param climb -1 straight down, 1 straight up
	 */
	public static double next(double pace, boolean gas, boolean brake, double climb) {
		if (brake) return pace < 0.05 ? 0 : pace * 0.94;
		if (!gas) return pace < 0.02 ? 0 : Math.min(FASTEST, pace * 0.985 - Math.min(0, climb) * 0.01);
		double push = pace < WINGS ? 0.024 : 0.031;
		return Math.min(FASTEST, pace + push - climb * (climb > 0 ? 0.003 : 0.012));
	}

	/** What somebody is at this speed. Nobody falls back at once for being a little slower. */
	public static int form(int now, double pace) {
		if (now == OFF) return OFF;
		if (pace >= LIGHT || now == BOLT && pace >= LIGHT * 0.62) return BOLT;
		return pace >= WINGS || now >= JETS && pace >= WINGS * 0.68 ? JETS : FREE;
	}

	/** 0 to 1 on the last stretch before the flash: how red the display is and how much everything shakes. */
	public static double heat(int form, double pace) {
		return form == BOLT ? 0 : Math.clamp((pace - LIGHT * 0.68) / (LIGHT * 0.32), 0, 1);
	}

	/** Degrees per tick. The faster, the wider the curves. */
	public static double turn(double pace) {
		return 13 - 9 * Math.min(1, pace / FASTEST);
	}

	/**
	 * Do two of them hit each other in this tick? Looks at the whole way, because both cover many blocks in one.
	 *
	 * @param x  where the second one was, seen from the first
	 * @param vx how the second one moved, seen from the first
	 * @return part of the tick after which they are closest, or -1
	 */
	public static double meet(double x, double y, double z, double vx, double vy, double vz, double reach) {
		double speed = vx * vx + vy * vy + vz * vz, closing = x * vx + y * vy + z * vz;
		if (speed < 1e-6 || closing >= 0) return -1;
		double t = Math.min(1, -closing / speed), dx = x + vx * t, dy = y + vy * t, dz = z + vz * t;
		return dx * dx + dy * dy + dz * dz <= reach * reach ? t : -1;
	}
}
