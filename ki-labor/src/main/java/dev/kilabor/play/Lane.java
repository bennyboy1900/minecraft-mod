package dev.kilabor.play;

import dev.kilabor.mc.KiLabor;
import dev.kilabor.mixin.MinecraftServerAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.storage.DerivedLevelData;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Every runner has all three worlds to himself: copies made from the same seed, with dimensions like "kilabor:2/nether".
 * They are made while the game runs and thrown away afterwards, each with a seed of its own. That way one generation
 * follows the other without loading a world, and an old run can be watched while the new ones go on next door.
 */
public final class Lane {
	public static final int MOST = 8;

	private static final ResourceKey<?>[] KINDS = {Level.OVERWORLD, Level.NETHER, Level.END};
	/** What each of them has been made from. Worlds ask for it before they are finished. */
	private static final Map<ResourceKey<Level>, Long> SEEDS = new ConcurrentHashMap<>();
	/** Where nothing happens on its own because a recording is shown there. */
	private static final Set<ResourceKey<Level>> STILL = ConcurrentHashMap.newKeySet();
	private static final List<ServerLevel> DOOMED = new ArrayList<>();
	private static volatile ServerLevel closing;
	private static int last, waited;

	private Lane() {
	}

	/** The seed of that world, or null if it has the one of the whole save. */
	public static Long seed(ResourceKey<Level> key) {
		return SEEDS.get(key);
	}

	public static boolean still(Level level) {
		return !STILL.isEmpty() && !level.isClientSide() && STILL.contains(level.dimension());
	}

	public static boolean closing(ServerLevel level) {
		return closing == level;
	}

	/** Three new worlds. @return the number of the lane */
	@SuppressWarnings("unchecked")
	static int open(MinecraftServer server, long seed, boolean still) {
		int lane = ++last;
		MinecraftServerAccessor inside = (MinecraftServerAccessor) server;
		var stems = server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM);
		for (ResourceKey<?> k : KINDS) {
			ResourceKey<Level> kind = (ResourceKey<Level>) k, key = ResourceKey.create(Registries.DIMENSION, KiLabor.id(path(lane, kind)));
			LevelStem like = stems.getValueOrThrow(ResourceKey.create(Registries.LEVEL_STEM, kind.identifier()));
			SEEDS.put(key, seed);
			if (still) STILL.add(key);
			// Every world wants a generator of its own.
			LevelStem stem = like.generator() instanceof NoiseBasedChunkGenerator g ? new LevelStem(like.type(), new NoiseBasedChunkGenerator(g.getBiomeSource(), g.generatorSettings())) : like;
			ServerLevel level = new ServerLevel(server, inside.kilabor$executor(), inside.kilabor$storage(), new DerivedLevelData(server.getWorldData(), server.getWorldData().overworldData()), key, stem, List.of(), false);
			inside.kilabor$levels().put(key, level);
			level.getWorldBorder().setAbsoluteMaxSize(server.getAbsoluteMaxWorldSize());
			server.getPlayerList().addWorldborderListener(level);
		}
		return lane;
	}

	/** Gives the worlds of that lane back as soon as nobody looks at them any more. */
	static void close(MinecraftServer server, int lane) {
		for (ResourceKey<?> k : KINDS) {
			@SuppressWarnings("unchecked") ServerLevel l = level(server, lane, (ResourceKey<Level>) k);
			if (l != null && !DOOMED.contains(l)) DOOMED.add(l);
		}
		waited = 0;
	}

	/** One world at a time, or the picture would stand still for a moment. */
	public static void sweep(MinecraftServer server) {
		if (DOOMED.isEmpty() || ++waited < 10) return;
		for (ServerLevel l : DOOMED) {
			if (!l.players().isEmpty()) {
				if (waited < 200) continue;
				for (ServerPlayer p : List.copyOf(l.players())) p.teleportTo(server.overworld(), 0, 120, 0, Set.of(), 0, 0, true);
			}
			DOOMED.remove(l);
			((MinecraftServerAccessor) server).kilabor$levels().remove(l.dimension());
			closing = l;
			try {
				l.close();
			} catch (IOException | RuntimeException e) {
				KiLabor.LOGGER.warn("Eine alte Welt ließ sich nicht schließen", e);
			} finally {
				closing = null;
			}
			SEEDS.remove(l.dimension());
			STILL.remove(l.dimension());
			return;
		}
	}

	/** The game is closed, and all worlds with it. */
	public static void forget() {
		DOOMED.clear();
		STILL.clear();
		SEEDS.clear();
		Terrain.clear();
	}

	/** Where people start in the overworld of that lane, on dry land if there is any. */
	static BlockPos home(ServerLevel level) {
		ChunkPos at = level.getChunkSource().getGenerator().getOrigin(level.getChunkSource().randomState());
		return new BlockPos(at.getMiddleBlockX(), 64, at.getMiddleBlockZ());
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
}
