package dev.lockout.world;

import dev.lockout.Lockout;
import net.minecraft.server.level.ServerLevel;

public final class StageBuilder {
	private StageBuilder() {
	}

	public static void build(ServerLevel level) {
		long start = System.nanoTime();
		LobbyBuilder.build(level);
		ArenaBuilder.build(level);
		Lockout.LOGGER.info("Built the stage in {} ms", (System.nanoTime() - start) / 1_000_000);
	}
}
