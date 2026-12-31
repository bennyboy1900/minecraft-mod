package dev.kilabor.client;

import dev.kilabor.macro.Quest;
import dev.kilabor.mc.KiLabor;
import dev.kilabor.mc.Live;
import dev.kilabor.play.Lane;
import dev.kilabor.play.School;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The worlds that belong to the laboratory: one with arenas for the fights, and a new one for every race. */
public final class LabWorld {
	public static final ResourceKey<WorldPreset> PRESET = ResourceKey.create(Registries.WORLD_PRESET, KiLabor.id("labor"));
	/** Only worlds with this file in them are ever thrown away. */
	private static final String MARK = "ki-labor-lauf.txt";
	private static Runnable then;
	/** Opens the next world as soon as the last one is closed. */
	private static Runnable next;
	private static boolean mark;
	/** Ticks a second, for all generations to come as well. */
	static int pace = 20;
	private static int rest = -1;

	private LabWorld() {
	}

	/** Every goal has a world of its own. The first one keeps the folder it has always had. */
	static String folder(Quest q) {
		return q == Quest.SPEEDRUN ? "KI-Labor" : "KI-Labor " + LabScreen.brief(q);
	}

	/** Closes whatever is open, and then goes on.
	 * @return what is in the way, or null */
	private static String after(Minecraft client, Runnable open) {
		if (client.level != null && Live.server() == null) return "Verlasse erst den Server, auf dem du spielst";
		next = open;
		if (client.level == null) turn(client);
		else client.gui.setScreen(null);
		return null;
	}

	private static void turn(Minecraft client) {
		if (next == null) return;
		if (client.level != null) {
			Follow.stop();
			client.disconnectFromWorld(Component.literal("Neue Welt"));
			return;
		}
		if (Live.server() != null || client.gui.screen() == null) return;
		Runnable open = next;
		next = null;
		open.run();
	}

	/** The world with the arenas.
	 * @param after what to do as soon as the player is in there */
	public static String open(Minecraft client, Quest quest, Runnable after) {
		return after(client, () -> {
			then = after;
			mark = false;
			String name = folder(quest);
			var flows = client.createWorldOpenFlows();
			if (client.getLevelSource().levelExists(name)) flows.openWorld(name, () -> client.gui.setScreen(new TitleScreen()));
			else flows.createFreshLevel(name, new LevelSettings(name, GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.NORMAL, false, false), true, WorldDataConfiguration.DEFAULT),
					WorldOptions.defaultWithRandomSeed(), registries -> registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(PRESET).value().createWorldDimensions(), new TitleScreen());
		});
	}

	/** A world nobody has set foot in, with so many copies of itself. The one from the last time goes. */
	public static String fresh(long seed, int lanes, Runnable after) {
		Minecraft client = Minecraft.getInstance();
		rest = -1;
		return after(client, () -> {
			then = after;
			mark = true;
			String name = room(client);
			client.createWorldOpenFlows().createFreshLevel(name, new LevelSettings("KI-Labor Lauf", GameType.SPECTATOR, new LevelSettings.DifficultySettings(Difficulty.NORMAL, false, false), true, WorldDataConfiguration.DEFAULT),
					new WorldOptions(seed, true, false), registries -> {
						Map<ResourceKey<LevelStem>, LevelStem> normal = registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(PRESET).value().createWorldDimensions().dimensions(), all = new LinkedHashMap<>();
						for (var k : List.of(LevelStem.OVERWORLD, LevelStem.NETHER, LevelStem.END)) all.put(k, normal.get(k));
						for (int i = 1; i < lanes; i++) for (var k : List.of(LevelStem.OVERWORLD, LevelStem.NETHER, LevelStem.END)) {
							var kind = k == LevelStem.NETHER ? Level.NETHER : k == LevelStem.END ? Level.END : Level.OVERWORLD;
							all.put(ResourceKey.create(Registries.LEVEL_STEM, KiLabor.id(Lane.path(i, kind))), copy(normal.get(k)));
						}
						return new WorldDimensions(all);
					}, new TitleScreen());
		});
	}

	/** The game wants every world to have a generator of its own. */
	private static LevelStem copy(LevelStem s) {
		return s.generator() instanceof NoiseBasedChunkGenerator g ? new LevelStem(s.type(), new NoiseBasedChunkGenerator(g.getBiomeSource(), g.generatorSettings())) : s;
	}

	/** A free folder. Old races are deleted, everything else stays. */
	private static String room(Minecraft client) {
		var source = client.getLevelSource();
		for (int i = 1; ; i++) {
			String name = "KI-Labor Lauf" + (i > 1 ? " " + i : "");
			Path at = source.getLevelPath(name);
			if (!Files.exists(at)) return name;
			if (!Files.exists(at.resolve(MARK))) continue;
			try (var access = source.createAccess(name)) {
				access.deleteLevel();
			} catch (IOException | RuntimeException e) {
				KiLabor.LOGGER.warn("Alte Laufwelt bleibt liegen", e);
			}
			if (!Files.exists(at)) return name;
		}
	}

	/** Seconds until the next generation starts, or -1. */
	static int pause() {
		return rest < 0 ? -1 : (rest + 19) / 20;
	}

	static void cancel() {
		rest = -1;
	}

	private static long clock;

	static void tick(Minecraft client) {
		// The game warns about every world with an own dimension, each time it is opened. This one has it on purpose.
		if (then != null && client.gui.screen() instanceof BackupConfirmScreen ask && ask.getTitle().equals(Component.translatable("selectWorld.backupQuestion.experimental")))
			for (var child : ask.children()) if (child instanceof Button b && b.getMessage().equals(Component.translatable("selectWorld.backupJoinSkipButton"))) {
				b.onPress(new KeyEvent(0, 0, 0, false));
				return;
			}
		if (next != null) {
			turn(client);
			return;
		}
		if (client.player == null || client.level == null) return;
		if (then != null) {
			if (client.gui.screen() != null) return;
			if (mark) try {
				Files.writeString(Live.server().getWorldPath(LevelResource.ROOT).resolve(MARK), "Diese Welt gehört dem KI-Labor und wird vor dem nächsten Lauf gelöscht.");
			} catch (IOException e) {
				KiLabor.LOGGER.warn("Die Laufwelt ließ sich nicht markieren", e);
			}
			Runnable run = then;
			then = null;
			if (mark) Order.here(p -> Live.speed(pace));
			run.run();
			return;
		}
		// One generation after the other.
		var race = Live.race();
		if (race == null || !race.over || race.free != null || !School.auto()) {
			rest = -1;
			return;
		}
		long now = net.minecraft.util.Util.getMillis();
		if (rest < 0) {
			rest = 200;
			clock = now;
		}
		if (now - clock < 10_000) {
			rest = (int) (10_000 - (now - clock)) / 50;
			return;
		}
		boolean watching = Follow.bot() >= 0;
		fresh(School.seed(), School.bots(), () -> Order.here(p -> {
			Live.race(p);
			Follow.wanted = watching;
		}));
	}
}
