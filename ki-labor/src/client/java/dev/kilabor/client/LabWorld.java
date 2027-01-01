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
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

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
	/** Nobody looks at the bots, so there is no picture of them either and everything goes into the training. */
	private static boolean passive;
	private static int rest = -1;
	private static boolean inside;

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

	/** Whether the open world is the one for the races. */
	static boolean inside() {
		return inside && Minecraft.getInstance().level != null && Live.server() != null;
	}

	/**
	 * Into the world the races are in, which is a new one each time the game is started. Everybody who runs gets worlds
	 * of his own inside of it, see {@link Lane}, so there is nothing to load between two races.
	 */
	public static String enter(Runnable after) {
		Minecraft client = Minecraft.getInstance();
		rest = -1;
		if (inside()) {
			client.gui.setScreen(null);
			after.run();
			return null;
		}
		return after(client, () -> {
			then = after;
			mark = true;
			String name = room(client);
			client.createWorldOpenFlows().createFreshLevel(name, new LevelSettings("KI-Labor Lauf", GameType.SPECTATOR, new LevelSettings.DifficultySettings(Difficulty.NORMAL, false, false), true, WorldDataConfiguration.DEFAULT),
					new WorldOptions(0, true, false), registries -> registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(PRESET).value().createWorldDimensions(), new TitleScreen());
		});
	}

	/** Whether the game can do without showing the world. */
	public static boolean passive() {
		return passive && Minecraft.getInstance().gui.screen() instanceof LabScreen;
	}

	/** Only the numbers from now on, at full speed. Starts the training if there is none. @return what is in the way, or null */
	static String rush() {
		pace = RacePage.FAST[RacePage.FAST.length - 1];
		String no = enter(() -> {
			Follow.stop();
			Follow.wanted = Follow.deck = false;
			passive = true;
			Order.here(p -> {
				Live.speed(pace);
				if (Live.replay() != null) Live.leave(null);
				if (Live.race() == null || Live.race().free != null || Live.race().over) Live.race(null);
				// Somewhere nothing has to be loaded for him.
				p.teleportTo(Live.server().overworld(), 0, 120, 0, java.util.Set.of(), 0, 0, true);
			});
			LabScreen.show(Page.PROGRESS);
		});
		return no;
	}

	/** Back to looking at them. */
	static void wake() {
		if (!passive) return;
		passive = false;
		if (!Order.host() || Live.race() == null) return;
		Follow.wanted = true;
	}

	/** Ends what is going on, and then it is the menu again. */
	static void leave(Minecraft client) {
		rest = -1;
		passive = false;
		Follow.stop();
		after(client, () -> LabScreen.show(Page.RACE));
	}

	/**
	 * Closes the world and throws away everything the laboratory has ever put onto the disk, its worlds as well.
	 * @return what is in the way, or null
	 */
	static String wipe() {
		Minecraft client = Minecraft.getInstance();
		rest = -1;
		then = null;
		passive = false;
		Follow.stop();
		return after(client, () -> {
			boolean gone = School.wipe() & LabScreen.lab().wipe() & worlds(client);
			pace = 20;
			LabScreen.show(Page.RACE);
			if (client.gui.screen() instanceof LabScreen t) t.say(gone ? "Alles gelöscht. Das KI-Labor ist wieder wie neu." : "Gelöscht, aber einzelne Dateien waren gesperrt. Starte Minecraft neu und lösche noch einmal.", gone ? Look.GREEN : Look.GOLD);
		});
	}

	/** Only worlds that carry one of the names of the laboratory and have been made by it. */
	private static boolean worlds(Minecraft client) {
		var source = client.getLevelSource();
		boolean gone = true;
		try (var all = Files.list(source.getBaseDir())) {
			for (Path at : all.filter(p -> Files.isDirectory(p, java.nio.file.LinkOption.NOFOLLOW_LINKS)).toList()) {
				String name = at.getFileName().toString();
				boolean run = name.startsWith("KI-Labor Lauf") && Files.exists(at.resolve(MARK));
				boolean arena = java.util.Arrays.stream(Quest.values()).anyMatch(q -> folder(q).equals(name)) && Files.isDirectory(at.resolve("dimensions").resolve(KiLabor.MOD_ID));
				if (!run && !arena) continue;
				try (var access = source.createAccess(name)) {
					access.deleteLevel();
				} catch (IOException | RuntimeException e) {
					KiLabor.LOGGER.warn("Die Welt {} bleibt liegen", name, e);
				}
				gone &= !Files.exists(at);
			}
		} catch (IOException e) {
			return !Files.exists(source.getBaseDir());
		}
		return gone;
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
		if (client.player == null || client.level == null) {
			inside = false;
			if (then == null) passive = false;
			return;
		}
		if (then != null) {
			if (client.gui.screen() != null) return;
			if (mark) try {
				Files.writeString(Live.server().getWorldPath(LevelResource.ROOT).resolve(MARK), "Diese Welt gehört dem KI-Labor und wird vor dem nächsten Lauf gelöscht.");
			} catch (IOException e) {
				KiLabor.LOGGER.warn("Die Laufwelt ließ sich nicht markieren", e);
			}
			Runnable run = then;
			then = null;
			inside = mark;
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
		rest = -1;
		boolean watching = Follow.bot() >= 0 && Live.replay() == null;
		Order.here(p -> {
			if (Live.race() != race) return;
			Live.race(passive ? null : p);
			if (watching) Follow.wanted = true;
		});
	}
}
