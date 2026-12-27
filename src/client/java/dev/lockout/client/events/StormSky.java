package dev.lockout.client.events;

/** How the weather of the tornado and the tsunami changes sky, fog and daylight. */
public final class StormSky {
	private StormSky() {
	}

	/** How dark the sky is, 0 to 1. */
	public static float gloom() {
		return Math.max(TornadoView.gloom(), TsunamiView.gloom());
	}

	public static float flash() {
		float flash = Math.max(TornadoView.flash, TsunamiView.flash);
		return EventView.calm() ? flash * 0.25F : flash;
	}
}
