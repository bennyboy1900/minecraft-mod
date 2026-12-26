package dev.lockout.game;

import net.minecraft.server.ServerTickRateManager;
import net.minecraft.world.TickRateManager;

/**
 * The world stands still, and this time the players do too. Server and client keep their own flag, because in a world of
 * one's own both live in the same program.
 */
public final class Halt {
	static volatile boolean server;
	public static volatile boolean client;

	private Halt() {
	}

	public static boolean on(TickRateManager clock) {
		return clock instanceof ServerTickRateManager ? server : client;
	}

	public static boolean onServer() {
		return server;
	}
}
