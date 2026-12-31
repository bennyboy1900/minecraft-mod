package dev.kilabor.play;

import dev.kilabor.mc.KiLabor;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * Every runner has all three worlds to himself: copies made from the same seed. The first one has the worlds the game
 * comes with, the others have dimensions like "kilabor:2/nether".
 */
public final class Lane {
	public static final int MOST = 8;

	private Lane() {
	}

	/** Which of the three worlds this is a copy of. */
	public static ResourceKey<Level> canon(ResourceKey<Level> key) {
		if (!key.identifier().getNamespace().equals(KiLabor.MOD_ID)) return key;
		String path = key.identifier().getPath();
		return path.endsWith("/overworld") ? Level.OVERWORLD : path.endsWith("/nether") ? Level.NETHER : path.endsWith("/end") ? Level.END : key;
	}

	public static ResourceKey<Level> kind(Level level) {
		return canon(level.dimension());
	}

	public static String path(int lane, ResourceKey<Level> kind) {
		return lane + "/" + (kind == Level.NETHER ? "nether" : kind == Level.END ? "end" : "overworld");
	}

	public static ServerLevel level(MinecraftServer server, int lane, ResourceKey<Level> kind) {
		return server.getLevel(lane == 0 ? kind : ResourceKey.create(Registries.DIMENSION, KiLabor.id(path(lane, kind))));
	}

	/** The world of that kind on the same lane. */
	public static ServerLevel beside(ServerLevel from, ResourceKey<Level> kind) {
		String path = from.dimension().identifier().getPath();
		boolean own = canon(from.dimension()) != from.dimension();
		return level(from.getServer(), own ? Integer.parseInt(path.substring(0, path.indexOf('/'))) : 0, canon(kind));
	}

	/** How many runners this server has room for. */
	public static int count(MinecraftServer server) {
		int n = 1;
		while (n < MOST && level(server, n, Level.OVERWORLD) != null) n++;
		return n;
	}
}
