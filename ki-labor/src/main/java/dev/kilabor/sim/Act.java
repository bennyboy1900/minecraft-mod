package dev.kilabor.sim;

/** The keys and the mouse of a bot. One decision holds for two ticks, so a bot decides ten times a second. */
public final class Act {
	public static final int TICKS = 2;
	/** forward, sideways, jump, sprint, sneak, turn, tilt, hand, slot. The last one may only grow at its end, see {@link dev.kilabor.lab.Graft}. */
	public static final int[] HEADS = {3, 3, 2, 2, 2, 11, 9, 3, Fighter.SLOTS + 1};
	private static final float[] YAW = {-60, -25, -10, -4, -1.2F, 0, 1.2F, 4, 10, 25, 60}, PITCH = {-35, -12, -4, -1.2F, 0, 1.2F, 4, 12, 35};

	private Act() {
	}

	public static void apply(Fighter f, int[] a, int at) {
		f.forward = a[at] - 1;
		f.strafe = a[at + 1] - 1;
		f.jump = a[at + 2] == 1;
		f.wantSprint = a[at + 3] == 1;
		f.wantSneak = a[at + 4] == 1;
		f.turnYaw = YAW[a[at + 5]] / TICKS;
		f.turnPitch = PITCH[a[at + 6]] / TICKS;
		f.hand = a[at + 7];
		if (a[at + 8] > 0) f.select(a[at + 8] - 1);
	}
}
