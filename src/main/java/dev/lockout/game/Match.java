package dev.lockout.game;

import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.core.GameState;
import dev.lockout.core.Settings;
import dev.lockout.net.ActionPayload;
import dev.lockout.net.Net;
import dev.lockout.world.Stage;
import dev.lockout.world.StageBuilder;
import dev.lockout.tutorial.Heights;
import dev.lockout.tutorial.Landscape;
import dev.lockout.tutorial.Scripts;
import dev.lockout.tutorial.Tutorial;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** One per server with a LOCKOUT world. Owns the state machine; everything the players may do is decided here. */
public final class Match {
	private static final int CEREMONY = 20 * 90;
	private static Match current;

	public final MinecraftServer server;
	public final Settings settings = new Settings();
	/** What the host has chosen while a round is on. It replaces the settings when everybody is back in the lobby. */
	private Settings planned;
	/** Changes to the running round nobody was told about yet, with the values from before. */
	private final Map<String, String> untold = new LinkedHashMap<>();
	private String editor = "";
	private int tellIn;
	private final Team[] teams = new Team[Stage.TEAMS];
	private final Map<UUID, PlayerData> players = new LinkedHashMap<>();
	/** Operators the creator of a singleplayer world has named. Only a dedicated server remembers its operators itself. */
	private final Set<UUID> operators = new java.util.LinkedHashSet<>();
	/** Whether everyone may look things up in the lobby. Whoever runs the game always may. */
	private boolean codexOpen = true;
	private final Spawns spawns;
	public final dev.lockout.world.TempBlocks temp;
	/** The arena of Lucky Pillars. */
	public final dev.lockout.pillars.Grounds grounds;
	/** The studio of the quiz. */
	public final dev.lockout.quiz.Hall hall;
	/** The mining town of the mole. */
	public final dev.lockout.mole.Ground town;
	/** What the host has lined up for Random Events. */
	public final dev.lockout.events.EventQueue eventQueue = new dev.lockout.events.EventQueue(this);
	/** The review of all random events and its notes. */
	public final dev.lockout.events.ReviewDesk reviews = new dev.lockout.events.ReviewDesk(this);
	/** The round that begins is a review. */
	private boolean reviewing;
	/** Everybody goes to another place as soon as it is loaded. */
	private boolean relocating;
	final Set<net.minecraft.core.GlobalPos> markedBlocks = new java.util.HashSet<>();
	private GameState state = GameState.LOBBY;
	private final Parkour parkour = new Parkour(this);
	/** Ticks left in this state, or -1 when it has no time limit. */
	private int timer = -1;
	private int stateTicks;
	private int runningTicks;
	/** Everything stands still, the clock of the round included. */
	private boolean halted;
	/** Something else had already stopped the world. */
	private boolean frozenBefore;
	private Long repeatSeed;
	private int round;
	private Mode mode;
	/** Option of the "mode" setting the running round was started with. */
	private String modeId = "";
	private List<BlockPos> teamSpawns = List.of();
	private Integer winner;
	private boolean dirty = true;
	private Tutorial tutorial;
	private Landscape valley;
	/** Trailers that were shown in this world. */
	private String seenTrailers = "";
	/** A match loaded from disk waits for the host instead of running on without players. */
	private boolean interrupted;

	private Match(MinecraftServer server) {
		this.server = server;
		this.spawns = new Spawns(server.overworld());
		Halt.server = false;
		this.temp = new dev.lockout.world.TempBlocks(server);
		this.grounds = new dev.lockout.pillars.Grounds(server.getLevel(Lockout.STAGE));
		this.hall = new dev.lockout.quiz.Hall(server.getLevel(Lockout.STAGE));
		this.town = new dev.lockout.mole.Ground(server.getLevel(Lockout.STAGE));
		for (int i = 0; i < teams.length; i++) teams[i] = new Team(i);
	}

	public static void init() {
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			ServerLevel stage = server.getLevel(Lockout.STAGE);
			if (stage == null) return;
			current = new Match(server);
			current.open(stage);
		});
		ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) -> {
			if (of(server) != null) of(server).persist();
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			if (current != null && current.server == server) current = null;
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			Match match = of(server);
			if (match != null) match.tick();
		});
		ServerPlayerEvents.JOIN.register(player -> {
			Match match = of(player.level().getServer());
			if (match != null) match.onJoin(player);
		});
		ServerPlayerEvents.LEAVE.register(player -> {
			Match match = of(player.level().getServer());
			if (match != null) match.onLeave(player);
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((old, player, alive) -> {
			Match match = of(player.level().getServer());
			if (match != null) match.onRespawn(player);
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			if (of(server) == null) return;
			of(server).temp.restoreAll();
			if (of(server).mode != null) of(server).mode.closing();
			of(server).reviews.save();
			of(server).endTutorial();
		});
		Protection.init();
		Hooks.init();
		TestCommands.init();
	}

	/** Null in ordinary worlds, which this mod leaves alone. */
	public static Match of(MinecraftServer server) {
		return current != null && current.server == server ? current : null;
	}

	/** The match a player takes part in, or null in ordinary worlds and on the client. */
	public static Match of(Entity entity) {
		return entity.level() instanceof ServerLevel level ? of(level.getServer()) : null;
	}

	private void open(ServerLevel stage) {
		CompoundTag saved = store().get();
		if (saved.getIntOr("stage", 0) != Stage.VERSION) StageBuilder.build(stage);
		server.getGameRules().set(GameRules.SPAWN_WANDERING_TRADERS, true, server);
		boolean torn = saved.getStringOr("state", "").equals(GameState.TUTORIAL.name());
		valley = new Landscape(server.overworld(), saved.getIntOr("valley", 0) == Landscape.VERSION && !torn);
		seenTrailers = saved.getStringOr("trailers", "");
		load(saved);
		loadPlanned(saved);
	}

	// ------------------------------------------------------------------ state machine

	public GameState state() {
		return state;
	}

	public int timer() {
		return timer;
	}

	public int stateTicks() {
		return stateTicks;
	}

	/** Match time in ticks since "LOCKOUT!". */
	public int runningTicks() {
		return runningTicks;
	}

	public boolean halted() {
		return halted;
	}

	/** Stops the world, all players and every clock of the round, or lets them go on exactly where they were. */
	public void halt(boolean on) {
		var clock = server.tickRateManager();
		if (on == halted) {
			if (on && !clock.isFrozen()) clock.setFrozen(true);
			return;
		}
		if (on) frozenBefore = clock.isFrozen();
		halted = Halt.server = on;
		clock.setFrozen(on || frozenBefore);
		dirty = true;
	}

	public Mode mode() {
		return mode;
	}

	public int round() {
		return round;
	}

	public Integer winner() {
		return winner;
	}

	public void go(GameState next, int ticks) {
		if (!state.canMoveTo(next)) throw new IllegalStateException(state + " cannot move to " + next);
		Lockout.LOGGER.debug("{} -> {}", state, next);
		state = next;
		timer = ticks;
		stateTicks = 0;
		dirty = true;
		if (next != GameState.FINISHED && !next.isPlaying()) revive();
		switch (next) {
			case WORLD_PREPARATION -> effect("fade_out", new CompoundTag());
			case COUNTDOWN -> placeEveryone();
			case RUNNING -> release();
			case FINISHED -> online().forEach(p -> freeze(p, true));
			case CEREMONY -> ceremony();
			case AUCTION_INTRO, BOARD_PREVIEW -> {
				// The first staged state after the lobby brings everyone into the arena.
				online().stream().filter(p -> p.level() != stage() || p.getZ() < 200).forEach(this::toStage);
			}
			case RESET -> {
				reset();
				return;
			}
			default -> {
			}
		}
		if (mode != null) mode.enter(next);
	}

	/** Only for restoring a saved round: goes back to an earlier state without running its transition. */
	void rewind(GameState earlier, int ticks) {
		state = earlier;
		timer = ticks;
		stateTicks = 0;
	}

	/** Mirrors a clock the mode runs itself. The clients count along, so this needs no snapshot. */
	public void mirrorTimer(int ticks) {
		timer = ticks;
	}

	/** Changes the remaining time of the current state, for example when a late bid extends the auction. */
	public void setTimer(int ticks) {
		timer = ticks;
		dirty = true;
	}

	private void tick() {
		stateTicks++;
		reviews.tick();
		if (!halted) temp.tick();
		grounds.tick();
		town.tick();
		dev.lockout.manhunt.War.clean();
		if (interrupted) {
			if (stateTicks % 20 == 0) sync();
			return;
		}
		valley.build();
		online().forEach(this::tickPlayer);
		parkour.tick();
		countSeconds();
		if (timer > 0 && !halted) timer--;
		if (!halted && (state == GameState.RUNNING || state == GameState.SUDDEN_DEATH)) runningTicks++;
		if (state == GameState.TUTORIAL && tutorial.tick()) beginRound();
		if (!untold.isEmpty() && --tellIn <= 0) tellChanges();
		if (relocating && state.isPlaying() && spawns.ready()) arrive();
		if (mode != null) mode.tick(state);
		if (timer == 0) timeUp();
		if (state == GameState.WORLD_PREPARATION && stateTicks > 30 && (mode.ownsPlace() ? mode.placeReady() : spawns.ready())) {
			teamSpawns = mode.ownsPlace() ? List.of() : spawns.positions(teams.length);
			go(GameState.COUNTDOWN, mode.countdown());
		}
		if (dirty || stateTicks % 100 == 0) sync();
	}

	/** Heard before the start and in the last ten seconds of a round. */
	private void countSeconds() {
		boolean close = state == GameState.COUNTDOWN || state == GameState.RUNNING && timer <= 200;
		if (close && !mode.quiet() && timer > 0 && timer % 20 == 0) sound(Sounds.TICK, 0.9F, timer <= 60 ? 1.3F : 1);
	}

	private void timeUp() {
		timer = -1;
		switch (state) {
			case COUNTDOWN -> go(GameState.RUNNING, mode.roundTicks());
			case FINISHED -> go(GameState.CEREMONY, CEREMONY);
			case CEREMONY -> {
				// A mode with a meeting place of its own goes back there, so that the evening simply goes on.
				boolean again = mode.gathers();
				go(GameState.RESET, -1);
				if (again) start(null, false);
			}
			default -> mode.timeUp(state);
		}
	}

	private void tickPlayer(ServerPlayer player) {
		PlayerData data = data(player);
		if (state.isStaged()) {
			player.getFoodData().setFoodLevel(20);
			if (player.getHealth() < player.getMaxHealth()) player.setHealth(player.getMaxHealth());
			if (player.level() == stage() && player.getZ() < 200) {
				// Whoever jumps off the island of the lobby falls for a moment and stands on top of it again.
				if (player.getY() < Stage.FALL) {
					toStage(player);
					sound(player, net.minecraft.sounds.SoundEvents.PLAYER_TELEPORT, 0.7F, 1.2F);
					stage().sendParticles(net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 1, player.getZ(), 50, 0.4, 0.8, 0.4, 0.08);
				}
			} else if (stateTicks % 20 == 0 && player.level() == stage() && !dev.lockout.pillars.Arena.inside(player.position()) && player.getY() < Stage.LOBBY.getY() - 4) {
				toStage(player);
			}
			player.setRemainingFireTicks(0);
		}
		if (state == GameState.RUNNING && data.startsAt == runningTicks && runningTicks > 0 && !halted) {
			freeze(player, false);
			setMode(player, GameType.SURVIVAL);
			effect(player, "go", new CompoundTag());
			dirty = true;
		}
	}

	// ------------------------------------------------------------------ start and end of a round

	private void start(ServerPlayer host, boolean trailer) {
		if (state != GameState.LOBBY) return;
		if (activeTeams().isEmpty()) {
			if (host != null) deny(host, "lockout.error.no_players");
			return;
		}
		if (List.of("auction", "classic").contains(settings.get("mode"))) {
			for (int i = 0, bots = settings.getInt("test_bots"); i < teams.length && bots > 0; i++) {
				if (teams[i].active()) continue;
				teams[i].bot = true;
				bots--;
			}
		}
		round++;
		dev.lockout.world.DragonFight.renew(server);
		winner = null;
		runningTicks = 0;
		players.values().forEach(PlayerData::resetForMatch);
		modeId = settings.get("mode");
		if (trailer && wantsTrailer()) {
			tutorial = new Tutorial(this, switch (modeId) {
				case "pillars" -> new Heights(server.getLevel(Lockout.STAGE));
				case "quiz" -> new dev.lockout.quiz.Backlot(this);
				case "mole" -> new dev.lockout.mole.MoleSet(this);
				default -> valley;
			});
			go(GameState.TUTORIAL, -1);
			return;
		}
		beginRound();
	}

	/** All random events one by one. What the host has set for real rounds is back afterwards. */
	public void startReview(ServerPlayer host) {
		if (state != GameState.LOBBY) return;
		draftForReview();
		reviewing = true;
		start(host, false);
		// Nobody was there to play.
		if (state == GameState.LOBBY) {
			settings.copy(planned);
			planned = null;
		}
		reviewing = false;
		dirty = true;
	}

	private void draftForReview() {
		planned = new Settings();
		planned.copy(settings);
		dev.lockout.events.ReviewDesk.prepare(settings);
	}

	public boolean reviewing() {
		return reviewing;
	}

	/** Straight back to the lobby, without winners and statistics. */
	public void leaveReview() {
		go(GameState.RESET, -1);
	}

	/** Brings everybody to fresh ground, for when the old one is full of holes. */
	public void relocate() {
		if (!state.isPlaying() || relocating || mode.ownsPlace()) return;
		relocating = true;
		spawns.choose(server.overworld().getRandom().nextLong(), 1, "same", mode.distance(round), mode.distance(round + 1) + 600);
		dirty = true;
	}

	public boolean relocating() {
		return relocating;
	}

	private void arrive() {
		relocating = false;
		teamSpawns = spawns.positions(teams.length);
		for (ServerPlayer player : playing()) {
			player.stopRiding();
			toSpawn(player, data(player));
		}
		spawns.release();
		dirty = true;
	}

	/** Time of day in the overworld. */
	public void setTime(int ticks) {
		server.overworld().clockManager().setTotalTicks(clock(), ticks);
	}

	private boolean wantsTrailer() {
		// There is no film about it yet.
		if (List.of("manhunt", "warlord", "battle", "speedrun").contains(modeId)) return false;
		String kind = Scripts.trailer(settings);
		if (settings.get("tutorial").equals("off") || settings.get("tutorial").equals("once") && seenTrailers.contains(kind)) return false;
		if (!seenTrailers.contains(kind)) seenTrailers += kind + " ";
		return true;
	}

	private void endTutorial() {
		if (tutorial == null) return;
		tutorial.stop();
		tutorial = null;
	}

	/** The world of the round may already load while the last shot is running. */
	public void prepareEarly() {
		mode = Mode.create(modeId, this);
		prepareWorld();
		mode = null;
	}

	/** Makes somebody a pure viewer until the round begins. */
	public void watch(ServerPlayer player) {
		setMode(player, GameType.SPECTATOR);
	}

	private void beginRound() {
		mode = Mode.create(modeId, this);
		if (tutorial != null) {
			endTutorial();
			for (ServerPlayer player : online()) {
				setMode(player, GameType.ADVENTURE);
				toStage(player);
			}
		}
		try {
			mode.begin();
		} catch (IllegalStateException tooFewTasks) {
			Lockout.LOGGER.warn("Could not start: {}", tooFewTasks.getMessage());
			mode = null;
			if (state == GameState.TUTORIAL) go(GameState.RESET, -1);
			clearBots();
			round--;
			online().stream().filter(this::isHost).forEach(p -> deny(p, "lockout.error.too_few_tasks"));
		}
	}

	/** Seed for board and lots. A custom seed always gives the same ones, a rematch repeats the last. */
	public long roundSeed() {
		if (repeatSeed != null) return repeatSeed;
		return settings.get("seed").equals("custom") ? settings.customSeed() * 31 + 1 : regionSeed();
	}

	/** Differs for every round in a world, so that nobody starts where the last round was played. */
	private long regionSeed() {
		long base = settings.get("seed").equals("custom") ? settings.customSeed() : server.overworld().getSeed() ^ store().get().getLongOr("salt", 0);
		return base * 31 + round;
	}

	/** Starts loading the survival area in the background. Called as early as possible. */
	public void prepareWorld() {
		if (mode.ownsPlace()) {
			mode.prepare(regionSeed(), round);
			return;
		}
		int min = mode.distance(round);
		spawns.choose(regionSeed(), Math.max(1, (int) activeTeams().stream().filter(t -> !t.bot).count()),
				mode.spawnType() != null ? mode.spawnType() : mode.versus() ? settings.get("spawn_type") : "same", min, mode.distance(round + 1));
		spawns.move(mode.start(server.overworld(), spawns.center()));
	}

	private CompoundTag bag() {
		CompoundTag tag = new CompoundTag();
		settings.bag().forEach(tag::putInt);
		return tag;
	}

	/** Sets the time of day of the real world. */
	public void clock(int ticks) {
		server.overworld().clockManager().setTotalTicks(clock(), ticks);
	}

	private void placeEveryone() {
		if (mode.ownsPlace()) {
			mode.setUp();
			online().forEach(this::place);
			return;
		}
		ServerLevel world = server.overworld();
		world.clockManager().setTotalTicks(clock(), switch (settings.get("start_time")) {
			case "noon" -> 6000;
			case "night" -> 13000;
			default -> 1000;
		});
		weather();
		GameRules rules = server.getGameRules();
		rules.set(GameRules.KEEP_INVENTORY, settings.on("keep_inventory"), server);
		rules.set(GameRules.PVP, settings.on("pvp"), server);
		rules.set(GameRules.ALLOW_ENTERING_NETHER_USING_PORTALS, settings.on("nether"), server);
		rules.set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false, server);
		rules.set(GameRules.LOCATOR_BAR, mode.locatorBar(), server);
		if (!settings.get("world_border").equals("off")) {
			world.getWorldBorder().setCenter(spawns.center().getX(), spawns.center().getZ());
			world.getWorldBorder().setSize(settings.getInt("world_border"));
		}
		online().forEach(this::place);
		spawns.release();
	}

	private void weather() {
		boolean rain = settings.get("weather").equals("rain");
		server.setWeatherParameters(rain ? 0 : 12000, rain ? 12000 : 0, rain, false);
		server.getGameRules().set(GameRules.ADVANCE_WEATHER, settings.get("weather").equals("natural"), server);
	}

	private Holder<net.minecraft.world.clock.WorldClock> clock() {
		return server.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK).getOrThrow(WorldClocks.OVERWORLD);
	}

	/** Puts a player at their survival start, no matter whether the round begins now or they were gone for a moment. */
	private void place(ServerPlayer player) {
		PlayerData data = data(player);
		player.stopRiding();
		clean(player);
		if (mode.ownsPlace()) mode.arrive(player, data);
		else toSpawn(player, data);
		data.placed = true;
		if (data.team == PlayerData.SPECTATOR) {
			setMode(player, GameType.SPECTATOR);
			return;
		}
		mode.apply(player, data);
		boolean waiting = state == GameState.COUNTDOWN && !mode.gathers() || data.startsAt > runningTicks;
		setMode(player, waiting || gathering() ? GameType.ADVENTURE : mode.gameType(data));
		freeze(player, waiting);
	}

	private void toSpawn(ServerPlayer player, PlayerData data) {
		BlockPos at = teamSpawns.get(teamSpawnIndex(data));
		int offset = Math.floorMod(player.getId(), 4);
		Vec3 pos = Vec3.atBottomCenterOf(at).add((offset % 2) * 0.6 - 0.3, 0, (offset / 2) * 0.6 - 0.3);
		player.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(Level.OVERWORLD, at, 0, 0), true), false);
		player.teleportTo(server.overworld(), pos.x, pos.y, pos.z, Set.of(), data.team * 45F, 0, true);
	}

	/** Out of a fall into the void. If there is no ground left at the start either, everybody moves on to a new place. */
	public void rescue(ServerPlayer player) {
		if (teamSpawns.isEmpty()) return;
		toSpawn(player, data(player));
		BlockPos at = spawnOf(player);
		if (server.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ()) <= server.overworld().getMinY()) relocate();
	}

	public BlockPos spawnOf(ServerPlayer player) {
		return teamSpawns.isEmpty() ? BlockPos.ZERO : teamSpawns.get(teamSpawnIndex(data(player)));
	}

	/**
	 * Without a usable bed the game sends players to the spawn of the world, and right above that stands the valley of the
	 * trailers. During a round they go back to where they started instead.
	 */
	public TeleportTransition respawn(ServerPlayer player, TeleportTransition usual) {
		ServerPlayer.RespawnConfig config = player.getRespawnConfig();
		boolean start = config != null && config.forced() && config.respawnData().pos().equals(spawnOf(player));
		// The start itself is checked again as well, because an event may have left a hole or a lake there.
		if (config != null && !start && !usual.missingRespawnBlock()) return usual;
		if (!state.isPlaying() || mode == null || mode.ownsPlace() || teamSpawns.isEmpty() || data(player).team == PlayerData.SPECTATOR) return usual;
		BlockPos at = spawns.near(spawnOf(player));
		if (at == null) return usual;
		// Only somebody who had a bed is told that it is gone.
		boolean lostBed = config != null && !config.forced();
		return new TeleportTransition(server.overworld(), Vec3.atBottomCenterOf(at), Vec3.ZERO, 0, 0, lostBed, false, Set.of(), usual.postTeleportTransition());
	}

	private int teamSpawnIndex(PlayerData data) {
		int index = 0;
		for (Team team : teams) {
			if (team.id == data.team) return index;
			if (team.active() && !team.bot) index++;
		}
		return 0;
	}

	private void release() {
		for (ServerPlayer player : online()) {
			PlayerData data = data(player);
			if (data.team == PlayerData.SPECTATOR || data.startsAt > 0) continue;
			setMode(player, mode.gameType(data));
			freeze(player, false);
		}
		if (mode.quiet()) return;
		sound(Sounds.GO, 1, 1);
		effect("go", new CompoundTag());
	}

	/** Ends the round. Further progress is ignored from this moment on. */
	public void finish(Integer winningTeam) {
		if (!state.isPlaying()) return;
		winner = winningTeam;
		go(GameState.FINISHED, mode.farewell());
		if (!mode.quiet()) sound(Sounds.VICTORY, 1, 1);
	}

	/** Ends the round early with the current standing. */
	boolean endNow() {
		if (!state.isPlaying() || interrupted) return false;
		if (List.of("events", "manhunt", "warlord", "battle", "speedrun").contains(modeId)) mode.endRun();
		else if (state == GameState.RUNNING) mode.timeUp(state);
		// Nobody asked for a decider any more.
		if (state == GameState.SUDDEN_DEATH) finish(null);
		dirty = true;
		return true;
	}

	/**
	 * Whoever lies dead when a round ends has to respawn first. Only healing them would leave somebody behind who looks
	 * alive, but counts as dead for the whole next round.
	 */
	private void revive() {
		for (ServerPlayer player : List.copyOf(online())) if (!player.isAlive()) revive(player);
	}

	/** Brings a dead player back without waiting for them to press the button. */
	public void revive(ServerPlayer player) {
		// Something may have healed the body. The game would then see nobody to bring back, and they would miss the podium.
		player.setHealth(0);
		player.connection.handleClientCommand(new net.minecraft.network.protocol.game.ServerboundClientCommandPacket(
				net.minecraft.network.protocol.game.ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
	}

	private void ceremony() {
		temp.restoreAll();
		server.overworld().getWorldBorder().setSize(net.minecraft.world.level.border.WorldBorder.MAX_SIZE);
		for (ServerPlayer player : online()) {
			mode.remove(player);
			clean(player);
			freeze(player, false);
			setMode(player, GameType.ADVENTURE);
			toStage(player);
		}
	}

	private void reset() {
		endTutorial();
		// Without a mode the studio was only opened for the trailer.
		if (mode == null) hall.close();
		temp.restoreAll();
		markedBlocks.clear();
		for (ServerPlayer player : online()) {
			if (mode != null) mode.remove(player);
			clean(player);
			freeze(player, false);
			setMode(player, GameType.ADVENTURE);
		}
		if (mode != null) mode.end();
		mode = null;
		repeatSeed = null;
		relocating = false;
		spawns.release();
		server.overworld().getWorldBorder().setSize(net.minecraft.world.level.border.WorldBorder.MAX_SIZE);
		clearBots();
		runningTicks = 0;
		winner = null;
		interrupted = false;
		if (planned != null) settings.copy(planned);
		planned = null;
		untold.clear();
		players.values().removeIf(d -> !d.online);
		for (Team team : teams) team.members.removeIf(id -> !players.containsKey(id));
		players.values().forEach(d -> {
			d.ready = false;
			d.placed = false;
		});
		state = GameState.RESET;
		state = GameState.LOBBY;
		timer = -1;
		stateTicks = 0;
		online().forEach(this::toStage);
		effect("reset", new CompoundTag());
		dirty = true;
	}

	private void clearBots() {
		for (Team team : teams) team.bot = false;
	}

	// ------------------------------------------------------------------ players

	private void onJoin(ServerPlayer player) {
		boolean known = players.containsKey(player.getUUID());
		PlayerData data = players.computeIfAbsent(player.getUUID(), PlayerData::new);
		data.name = player.getGameProfile().name();
		data.online = true;
		data.offlineTicks = 0;
		dirty = true;
		if (!server.isDedicatedServer() && operators.contains(player.getUUID())) server.getPlayerList().op(player.nameAndId());
		if (mode != null && mode.gathers() && data.team == PlayerData.SPECTATOR && !known) autoAssign(data);
		if (state == GameState.LOBBY) {
			if (!known || data.team == PlayerData.SPECTATOR) autoAssign(data);
			clean(player);
			setMode(player, GameType.ADVENTURE);
			freeze(player, false);
			toStage(player);
		} else if (state == GameState.COUNTDOWN || state.isPlaying()) {
			if (!data.placed) {
				place(player);
			} else if (data.team == PlayerData.SPECTATOR) {
				setMode(player, GameType.SPECTATOR);
			} else {
				mode.apply(player, data);
				boolean waiting = interrupted || state == GameState.COUNTDOWN && !mode.gathers() || data.startsAt > runningTicks;
				freeze(player, waiting);
				setMode(player, waiting || gathering() ? GameType.ADVENTURE : mode.gameType(data));
			}
		} else {
			clean(player);
			setMode(player, GameType.ADVENTURE);
			toStage(player);
		}
	}

	private void onLeave(ServerPlayer player) {
		PlayerData data = players.get(player.getUUID());
		if (data == null) return;
		data.online = false;
		data.ready = false;
		dirty = true;
		if (mode != null) mode.onLeave(player);
		if (state == GameState.LOBBY || gathering()) {
			leaveTeam(data);
			players.remove(player.getUUID());
		}
	}

	private void onRespawn(ServerPlayer player) {
		PlayerData data = data(player);
		if (mode != null && data.team != PlayerData.SPECTATOR && state.isPlaying()) {
			mode.apply(player, data);
			setMode(player, mode.gameType(data));
		}
		if (state.isStaged()) toStage(player);
	}

	/** Everybody is at the meeting place of the mode and the round has not begun. */
	public boolean gathering() {
		return state == GameState.COUNTDOWN && mode != null && mode.gathers();
	}

	private void autoAssign(PlayerData data) {
		String size = settings.get("team_size");
		int limit = size.equals("free") ? 1 : Integer.parseInt(size);
		for (Team team : teams) {
			if (team.members.size() < limit && !team.members.isEmpty()) {
				joinTeam(data, team.id);
				return;
			}
		}
		for (Team team : teams) {
			if (!team.active()) {
				joinTeam(data, team.id);
				return;
			}
		}
	}

	private void joinTeam(PlayerData data, int team) {
		leaveTeam(data);
		data.team = team;
		teams[team].members.add(data.id);
		if (teams[team].captain == null) teams[team].captain = data.id;
	}

	/** A mode that hands out its own sides puts everybody where they belong, and back again at the end. */
	public void regroup(PlayerData data, int team) {
		if (team == PlayerData.SPECTATOR) leaveTeam(data);
		else if (data.team != team) joinTeam(data, team);
		dirty = true;
	}

	private void leaveTeam(PlayerData data) {
		if (data.team == PlayerData.SPECTATOR) return;
		Team team = teams[data.team];
		team.members.remove(data.id);
		if (data.id.equals(team.captain)) team.captain = team.members.stream().findFirst().orElse(null);
		if (team.members.isEmpty()) team.name = "";
		data.team = PlayerData.SPECTATOR;
	}

	private void shuffle() {
		List<PlayerData> all = new ArrayList<>(players.values().stream().filter(d -> d.team != PlayerData.SPECTATOR).toList());
		Collections.shuffle(all);
		all.forEach(this::leaveTeam);
		String option = settings.get("team_size");
		int size = option.equals("free") ? 2 : Integer.parseInt(option);
		for (int i = 0; i < all.size(); i++) joinTeam(all.get(i), Math.min(i / size, teams.length - 1));
	}

	public PlayerData data(ServerPlayer player) {
		return players.computeIfAbsent(player.getUUID(), PlayerData::new);
	}

	public PlayerData data(UUID id) {
		return players.get(id);
	}

	public Collection<PlayerData> players() {
		return players.values();
	}

	public List<ServerPlayer> online() {
		return server.getPlayerList().getPlayers();
	}

	/** Online players that take part, without spectators. */
	public List<ServerPlayer> participants() {
		return online().stream().filter(p -> data(p).team != PlayerData.SPECTATOR).toList();
	}

	/** Participants whose own start has come. Only they can make progress. */
	public List<ServerPlayer> playing() {
		return participants().stream().filter(p -> state.isPlaying() && data(p).startsAt <= runningTicks && p.isAlive()).toList();
	}

	public boolean isPlaying(ServerPlayer player) {
		PlayerData data = players.get(player.getUUID());
		return state.isPlaying() && !interrupted && data != null && data.team != PlayerData.SPECTATOR && data.startsAt <= runningTicks;
	}

	public Team team(int id) {
		return teams[id];
	}

	public List<Team> activeTeams() {
		return java.util.Arrays.stream(teams).filter(Team::active).toList();
	}

	public List<ServerPlayer> members(int team) {
		return online().stream().filter(p -> data(p).team == team).toList();
	}

	public ServerLevel stage() {
		return server.getLevel(Lockout.STAGE);
	}

	/** The captain, or the first connected member while the captain is gone. */
	public boolean isCaptain(ServerPlayer player) {
		int id = data(player).team;
		if (id == PlayerData.SPECTATOR) return false;
		Team team = teams[id];
		PlayerData captain = team.captain == null ? null : players.get(team.captain);
		if (captain != null && captain.online) return captain.id.equals(player.getUUID());
		List<ServerPlayer> members = members(id);
		return !members.isEmpty() && members.getFirst() == player;
	}

	public boolean isHost(ServerPlayer player) {
		if (server.isSingleplayerOwner(player.nameAndId())) return true;
		if (server.getPlayerList().isOp(player.nameAndId())) return true;
		if (!server.isDedicatedServer()) return false;
		// A server without an operator online would otherwise be stuck in the lobby.
		return online().stream().noneMatch(p -> server.getPlayerList().isOp(p.nameAndId())) && online().stream().findFirst().orElse(null) == player;
	}

	/** Operators may run the game, but in a world shared from singleplayer only its creator hands out that right. */
	private boolean mayAppoint(ServerPlayer player) {
		return server.isDedicatedServer() ? server.getPlayerList().isOp(player.nameAndId()) : server.isSingleplayerOwner(player.nameAndId());
	}

	private void appoint(ServerPlayer by, ServerPlayer player, boolean operator) {
		if (!mayAppoint(by)) {
			deny(by, "lockout.error.creator_only");
			return;
		}
		if (player == by || server.isSingleplayerOwner(player.nameAndId())) {
			deny(by, "lockout.error.own_rights");
			return;
		}
		if (server.getPlayerList().isOp(player.nameAndId()) == operator) return;
		if (operator) {
			server.getPlayerList().op(player.nameAndId());
			operators.add(player.getUUID());
		} else {
			server.getPlayerList().deop(player.nameAndId());
			operators.remove(player.getUUID());
		}
		player.sendSystemMessage(Component.translatable(operator ? "lockout.players.now_op" : "lockout.players.no_op", by.getDisplayName()).withColor(0xFFCF4A));
		sound(Sounds.READY, 0.7F, operator ? 1.1F : 0.8F);
	}

	private static ServerPlayer find(List<ServerPlayer> online, String id) {
		return online.stream().filter(p -> p.getUUID().toString().equals(id)).findFirst().orElse(null);
	}

	/** Puts a player into a team of the lobby, or among the spectators with -1. */
	private boolean change(ServerPlayer by, PlayerData data, int team) {
		if (state != GameState.LOBBY || team < -1 || team >= teams.length || team == data.team) return false;
		if (team >= 0 && !hasRoom(teams[team])) {
			deny(by, "lockout.error.team_full");
			return false;
		}
		if (team < 0) leaveTeam(data);
		else joinTeam(data, team);
		data.ready = false;
		sound(Sounds.JOIN, 0.7F, 1);
		CompoundTag tag = new CompoundTag();
		tag.putInt("team", data.team);
		effect("team_joined", tag);
		return true;
	}

	private void setMode(ServerPlayer player, GameType type) {
		if (player.gameMode() != type) player.setGameMode(type);
	}

	/** Lobby position, or the player's place in the arena while the show is running. */
	public void toStage(ServerPlayer player) {
		if (tutorial != null) {
			tutorial.place(player);
			return;
		}
		PlayerData data = data(player);
		player.stopRiding();
		if (state == GameState.LOBBY || state == GameState.RESET || mode == null) {
			double side = Math.floorMod(player.getId(), 5) - 2;
			teleport(player, stage(), Stage.LOBBY_SPAWN.add(side, 0, 0), 180, 0);
			return;
		}
		if (mode.stage(player, data)) return;
		List<Team> active = activeTeams();
		int index = data.team == PlayerData.SPECTATOR ? -1 : active.indexOf(teams[data.team]);
		if (index < 0) {
			teleport(player, stage(), Stage.ARENA_CENTER.add(Math.floorMod(player.getId(), 9) - 4, 3, 23), 180, 10);
			return;
		}
		if (state == GameState.CEREMONY && !mode.versus()) {
			// One group, one podium.
			List<ServerPlayer> all = participants();
			double angle = Math.PI * 2 * Math.max(0, all.indexOf(player)) / Math.max(1, all.size());
			double radius = all.size() < 2 ? 0 : all.size() > 6 ? 2 : 1.5;
			teleport(player, stage(), Stage.ARENA_CENTER.add(Math.sin(angle) * radius, 1.1, -Math.cos(angle) * radius), 180, 0);
			return;
		}
		int place = new ArrayList<>(teams[data.team].members).indexOf(player.getUUID());
		if (state == GameState.CEREMONY && winner != null && winner == data.team) {
			double angle = Math.PI * 2 * place / teams[data.team].members.size();
			teleport(player, stage(), Stage.ARENA_CENTER.add(Math.sin(angle) * 1.5, 1.1, -Math.cos(angle) * 1.5), 180, 0);
			return;
		}
		double angle = Stage.deskAngle(index, active.size());
		double along = (place - (teams[data.team].members.size() - 1) / 2.0) * 0.9;
		Vec3 out = new Vec3(Math.sin(angle), 0, Math.cos(angle));
		Vec3 side = new Vec3(Math.cos(angle), 0, -Math.sin(angle));
		Vec3 pos = Stage.desk(index, active.size()).add(out.scale(1.4)).add(side.scale(along));
		teleport(player, stage(), pos, (float) Math.toDegrees(Math.atan2(out.x, -out.z)), 0);
	}

	private void teleport(ServerPlayer player, ServerLevel level, Vec3 pos, float yaw, float pitch) {
		player.teleportTo(level, pos.x, pos.y, pos.z, Set.of(), yaw, pitch, true);
		player.setDeltaMovement(Vec3.ZERO);
		player.fallDistance = 0;
	}

	/** A fresh player: no items, effects, experience or advancements from an earlier phase. */
	private void clean(ServerPlayer player) {
		player.closeContainer();
		player.getInventory().clearContent();
		player.getEnderChestInventory().clearContent();
		player.inventoryMenu.getCraftSlots().clearContent();
		player.containerMenu.setCarried(net.minecraft.world.item.ItemStack.EMPTY);
		player.removeAllEffects();
		player.clearPostEffects();
		player.setExperienceLevels(0);
		player.setExperiencePoints(0);
		player.getFoodData().setFoodLevel(20);
		player.getFoodData().setSaturation(5);
		player.setHealth(player.getMaxHealth());
		player.setRemainingFireTicks(0);
		player.setTicksFrozen(0);
		player.setAirSupply(player.getMaxAirSupply());
		player.fallDistance = 0;
		for (var advancement : server.getAdvancements().getAllAdvancements()) {
			var progress = player.getAdvancements().getOrStartProgress(advancement);
			if (!progress.hasProgress()) continue;
			List<String> done = new ArrayList<>();
			progress.getCompletedCriteria().forEach(done::add);
			done.forEach(c -> player.getAdvancements().revoke(advancement, c));
		}
	}

	/** Keeps a dead player waiting without letting them scout or build. */
	public void hold(ServerPlayer player, boolean on) {
		freeze(player, on);
		setMode(player, on ? GameType.ADVENTURE : GameType.SURVIVAL);
	}

	private void freeze(ServerPlayer player, boolean on) {
		modifier(player, Attributes.MOVEMENT_SPEED, "freeze", on ? -1 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		modifier(player, Attributes.JUMP_STRENGTH, "freeze", on ? -1 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	/** Sets or, with amount 0, removes a transient modifier. Transient means it is never written to the player file. */
	public static void modifier(ServerPlayer player, Holder<Attribute> attribute, String name, double amount,
			AttributeModifier.Operation operation) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance == null) return;
		if (amount == 0) {
			instance.removeModifier(Lockout.id(name));
		} else {
			instance.addOrUpdateTransientModifier(new AttributeModifier(Lockout.id(name), amount, operation));
		}
	}

	// ------------------------------------------------------------------ settings

	private static boolean known(String id) {
		return Settings.defs().stream().anyMatch(d -> d.id().equals(id));
	}

	private boolean mayEdit(ServerPlayer player) {
		if (isHost(player)) return true;
		deny(player, "lockout.error.host_only");
		return false;
	}

	/** What the host sees and changes: the settings themselves in the lobby, the ones for the next round after that. */
	private Settings draft() {
		if (state == GameState.LOBBY || gathering()) return settings;
		if (planned == null) {
			planned = new Settings();
			planned.copy(settings);
		}
		return planned;
	}

	/** @param ids what the running round should pick up right away, as far as it can */
	private void edit(ServerPlayer player, Collection<String> ids, java.util.function.Consumer<Settings> change) {
		Settings draft = draft();
		change.accept(draft);
		if (draft == settings || mode == null || !state.takesChanges()) return;
		for (String id : ids) {
			String before = settings.get(id);
			if (!Settings.live(id) || draft.get(id).equals(before)) continue;
			int length = mode.roundTicks();
			settings.adopt(draft, id);
			if (mode.roundTicks() != length && state == GameState.RUNNING) {
				// Somebody who makes the round shorter does not want it to end on the spot.
				setTimer(mode.roundTicks() < 0 ? -1 : Math.max(20 * 60, mode.roundTicks() - runningTicks));
			}
			if (!mode.ownsPlace() && (state.isPlaying() || state == GameState.COUNTDOWN)) applyRule(id);
			mode.onSetting(id, before);
			if (!Settings.ids(modeId).contains(id)) continue;
			untold.putIfAbsent(id, before);
			editor = player.getGameProfile().name();
			tellIn = 40;
		}
	}

	/** Rules of the world that were set when the round began. */
	private void applyRule(String id) {
		GameRules rules = server.getGameRules();
		switch (id) {
			case "keep_inventory" -> rules.set(GameRules.KEEP_INVENTORY, settings.on(id), server);
			case "pvp" -> rules.set(GameRules.PVP, settings.on(id), server);
			case "nether" -> rules.set(GameRules.ALLOW_ENTERING_NETHER_USING_PORTALS, settings.on(id), server);
			case "weather" -> weather();
			case "world_border" -> moveBorder();
			default -> {
			}
		}
	}

	/** A border that appears in the middle of a round starts outside of everybody and takes a minute to close in. */
	private void moveBorder() {
		ServerLevel world = server.overworld();
		var border = world.getWorldBorder();
		if (settings.get("world_border").equals("off")) {
			border.setSize(net.minecraft.world.level.border.WorldBorder.MAX_SIZE);
			return;
		}
		// After a restart the area is not known any more, but the places where the teams began are.
		BlockPos center = teamSpawns.isEmpty() ? spawns.center() : BlockPos.containing(teamSpawns.stream().mapToInt(BlockPos::getX).average().orElse(0), 64, teamSpawns.stream().mapToInt(BlockPos::getZ).average().orElse(0));
		double size = settings.getInt("world_border"), needed = size;
		for (ServerPlayer player : participants()) {
			double scale = player.level().dimensionType().coordinateScale();
			needed = Math.max(needed, 2 * Math.max(Math.abs(player.getX() * scale - center.getX()), Math.abs(player.getZ() * scale - center.getZ())) + 32);
		}
		border.setCenter(center.getX(), center.getZ());
		if (needed > size) border.lerpSizeBetween(needed, size, 20 * 60, world.getGameTime());
		else border.setSize(size);
	}

	/** One message for everything that was changed in a row, once the host has let go of it. */
	private void tellChanges() {
		var text = Component.empty();
		untold.forEach((id, before) -> {
			if (settings.get(id).equals(before)) return;
			Settings.Def def = Settings.def(id);
			if (!text.getSiblings().isEmpty()) text.append(", ");
			text.append(SettingText.name(def)).append(": ").append(SettingText.value(def, settings.get(id), "").copy().withColor(0xFFCF4A));
		});
		untold.clear();
		if (text.getSiblings().isEmpty()) return;
		online().forEach(p -> p.sendSystemMessage(Component.translatable("lockout.settings.changed", editor, text)));
	}

	// ------------------------------------------------------------------ actions

	public void onAction(ServerPlayer player, ActionPayload action) {
		PlayerData data = data(player);
		boolean host = isHost(player);
		if (action.action().startsWith("queue_")) {
			// Leaves no trace for anybody else, not even a new snapshot.
			if (host && eventQueue.usable()) eventQueue.onAction(player, action);
			return;
		}
		if (action.action().startsWith("review_")) {
			if (!interrupted) reviews.onAction(player, action);
			return;
		}
		switch (action.action()) {
			case "setting" -> {
				if (!known(action.target()) || !mayEdit(player)) return;
				edit(player, List.of(action.target()), s -> s.cycle(action.target(), action.value() < 0 ? -1 : 1));
				sound(Sounds.CHANGE, 0.6F, action.value() < 0 ? 0.9F : 1.1F);
			}
			case "option" -> {
				if (!known(action.target()) || !mayEdit(player)) return;
				List<String> options = Settings.def(action.target()).options();
				if (action.value() < 0 || action.value() >= options.size()) return;
				edit(player, List.of(action.target()), s -> s.set(action.target(), options.get(action.value())));
				sound(Sounds.CHANGE, 0.6F, 1.1F);
			}
			case "defaults" -> {
				if (!Settings.def("mode").options().contains(action.target()) || !mayEdit(player)) return;
				List<String> ids = Settings.ids(action.target());
				edit(player, ids, s -> s.restore(ids));
				sound(Sounds.CHANGE, 0.6F, 0.8F);
			}
			case "ban" -> {
				boolean pillars = mode instanceof dev.lockout.pillars.PillarsMode && state.takesChanges();
				if (state != GameState.LOBBY && !pillars || action.target().length() > 80 || !mayEdit(player)) return;
				if (action.target().equals("*")) settings.allowAll();
				else settings.ban(action.target(), action.value() > 0);
				if (pillars) mode.onSetting("banned", "");
			}
			case "bag" -> {
				if (action.target().length() > 80 || action.target().isEmpty() || !mayEdit(player)) return;
				if (action.target().endsWith(":*")) settings.unpack(action.target().charAt(0));
				else {
					var id = net.minecraft.resources.Identifier.tryParse(action.target().substring(action.target().indexOf(':') + 1));
					if (id != null && net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id)) settings.bag(action.target(), action.value());
				}
				sound(Sounds.CHANGE, 0.4F, 1);
			}
			case "share" -> {
				if (!Settings.CATEGORIES.contains(action.target()) || !mayEdit(player)) return;
				edit(player, List.of(), s -> s.share(action.target(), action.value()));
			}
			case "share_even" -> {
				if (!mayEdit(player)) return;
				edit(player, List.of(), Settings::evenShares);
				sound(Sounds.CHANGE, 0.6F, 1);
			}
			case "seed" -> {
				if (!mayEdit(player)) return;
				edit(player, List.of(), s -> {
					s.customSeed(net.minecraft.world.level.levelgen.WorldOptions.parseSeed(action.target()).orElse(0));
					s.set("seed", action.target().isBlank() ? "random" : "custom");
				});
			}
			case "team" -> {
				if (!change(player, data, action.value())) return;
			}
			case "assign" -> {
				ServerPlayer other = find(online(), action.target());
				if (other == null) return;
				if (!host) {
					deny(player, "lockout.error.host_only");
					return;
				}
				if (!change(player, data(other), action.value())) return;
				if (other != player) other.sendOverlayMessage(Component.translatable(action.value() < 0 ? "lockout.players.to_spectator" : "lockout.players.to_team",
						player.getDisplayName(), action.value() < 0 ? "" : teams[action.value()].displayName()));
			}
			case "operator" -> {
				ServerPlayer other = find(online(), action.target());
				if (other == null || state != GameState.LOBBY) return;
				appoint(player, other, action.value() > 0);
			}
			case "codex" -> {
				if (state != GameState.LOBBY) return;
				if (!host) {
					deny(player, "lockout.error.host_only");
					return;
				}
				codexOpen = action.value() > 0;
				sound(Sounds.CHANGE, 0.6F, codexOpen ? 1.1F : 0.9F);
			}
			case "ready" -> {
				if (state != GameState.LOBBY || data.team == PlayerData.SPECTATOR) return;
				data.ready = !data.ready;
				sound(Sounds.READY, 0.7F, data.ready ? 1 : 0.8F);
			}
			case "captain" -> {
				if (state == GameState.LOBBY && data.team >= 0) teams[data.team].captain = data.id;
			}
			case "team_name" -> {
				if (state != GameState.LOBBY || data.team < 0) return;
				String name = action.target().strip();
				teams[data.team].name = name.length() > 16 ? name.substring(0, 16) : name;
			}
			case "shuffle" -> {
				if (state != GameState.LOBBY || !host) return;
				shuffle();
				sound(Sounds.JOIN, 0.7F, 0.9F);
			}
			case "start" -> {
				if (host) start(player, true);
				else deny(player, "lockout.error.host_only");
			}
			case "tutorial_skip" -> {
				if (state == GameState.TUTORIAL) tutorial.vote(player);
			}
			case "resume" -> {
				if (host && interrupted) {
					interrupted = false;
					online().forEach(this::rejoinAfterPause);
				}
			}
			case "end_run" -> {
				if (host && state.isPlaying() && !interrupted) mode.endRun();
			}
			case "abort", "lobby" -> {
				if (host && state != GameState.LOBBY) go(GameState.RESET, -1);
			}
			case "leave" -> {
				if (host && state != GameState.LOBBY) {
					// Unlike "lobby", which keeps everything for the next round, this also dissolves the teams.
					go(GameState.RESET, -1);
					for (Team team : teams) team.members.clear();
					players.values().forEach(this::autoAssign);
				}
			}
			case "rematch", "new_board" -> {
				if (host && state == GameState.CEREMONY) {
					long before = roundSeed();
					go(GameState.RESET, -1);
					repeatSeed = action.action().equals("rematch") ? before : null;
					start(player, false);
				}
			}
			default -> {
				if (mode == null || interrupted || !mode.onAction(player, data, action)) return;
			}
		}
		dirty = true;
	}

	private boolean hasRoom(Team team) {
		String size = settings.get("team_size");
		return size.equals("free") || team.members.size() < Integer.parseInt(size);
	}

	public void deny(ServerPlayer player, String key) {
		player.sendOverlayMessage(Component.translatable(key).withColor(0xFF6B5E));
		sound(player, Sounds.DENY, 0.7F, 1);
	}

	// ------------------------------------------------------------------ effects

	public void effect(String name, CompoundTag tag) {
		online().forEach(p -> effect(p, name, tag));
	}

	public void effect(ServerPlayer player, String name, CompoundTag tag) {
		CompoundTag copy = tag.copy();
		copy.putString("effect", name);
		Net.send(player, "effect", copy);
	}

	public void sound(SoundEvent sound, float volume, float pitch) {
		online().forEach(p -> sound(p, sound, volume, pitch));
	}

	public void sound(Holder<SoundEvent> sound, float volume, float pitch) {
		sound(sound.value(), volume, pitch);
	}

	/** Played by the client, which has its own volume setting for the show. */
	public void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
		CompoundTag tag = new CompoundTag();
		tag.putString("id", sound.location().toString());
		tag.putFloat("volume", volume);
		tag.putFloat("pitch", pitch);
		effect(player, "sound", tag);
	}

	// ------------------------------------------------------------------ sync and persistence

	public void markDirty() {
		dirty = true;
	}

	private void sync() {
		dirty = false;
		CompoundTag shared = new CompoundTag();
		shared.putString("state", state.name());
		shared.putInt("timer", timer);
		shared.putInt("running", runningTicks);
		if (halted) shared.putBoolean("halted", true);
		shared.putBoolean("interrupted", interrupted);
		shared.putIntArray("settings", settings.toArray());
		shared.putString("seed", settings.get("seed").equals("custom") ? Long.toString(settings.customSeed()) : "");
		if (planned != null) {
			shared.putIntArray("planned", planned.toArray());
			shared.putString("plannedSeed", planned.get("seed").equals("custom") ? Long.toString(planned.customSeed()) : "");
		}
		if (winner != null) shared.putInt("winner", winner);
		ListTag teamList = new ListTag();
		for (Team team : teams) {
			CompoundTag t = new CompoundTag();
			t.putString("name", team.name);
			t.putBoolean("bot", team.bot);
			ListTag members = new ListTag();
			for (UUID id : team.members) {
				PlayerData data = players.get(id);
				CompoundTag m = new CompoundTag();
				m.putIntArray("id", net.minecraft.core.UUIDUtil.uuidToIntArray(id));
				m.putString("name", data.name);
				m.putBoolean("ready", data.ready);
				m.putBoolean("online", data.online);
				m.putBoolean("captain", id.equals(team.captain));
				members.add(m);
			}
			t.put("members", members);
			teamList.add(t);
		}
		shared.put("teams", teamList);
		if (state == GameState.LOBBY) {
			ListTag list = new ListTag();
			for (ServerPlayer player : online()) {
				CompoundTag p = new CompoundTag();
				p.putIntArray("id", net.minecraft.core.UUIDUtil.uuidToIntArray(player.getUUID()));
				p.putString("name", player.getGameProfile().name());
				p.putInt("team", data(player).team);
				p.putBoolean("op", server.getPlayerList().isOp(player.nameAndId()));
				p.putBoolean("creator", server.isSingleplayerOwner(player.nameAndId()));
				list.add(p);
			}
			shared.put("everyone", list);
			shared.putBoolean("codex", codexOpen);
			shared.put("parkour", parkour.save());
		}
		if (state == GameState.LOBBY || modeId.equals("battle")) shared.put("bag", bag());
		ListTag banned = new ListTag();
		if (state == GameState.LOBBY || modeId.equals("pillars")) settings.banned().forEach(id -> banned.add(net.minecraft.nbt.StringTag.valueOf(id)));
		for (ServerPlayer player : online()) {
			PlayerData data = data(player);
			CompoundTag tag = shared.copy();
			tag.putInt("team", data.team);
			tag.putBoolean("host", isHost(player));
			// The list can be long, so during a round only those get it who can change it.
			if (state == GameState.LOBBY || isHost(player)) tag.put("banned", banned);
			tag.putBoolean("appoints", mayAppoint(player));
			tag.putBoolean("ready", data.ready);
			tag.putBoolean("isCaptain", isCaptain(player));
			tag.putInt("startsAt", data.startsAt);
			if (mode != null) mode.write(tag, player, data);
			else if (tutorial != null) tutorial.write(tag, player);
			Net.send(player, "match", tag);
		}
	}

	private MatchStore store() {
		return server.getDataStorage().computeIfAbsent(MatchStore.TYPE);
	}

	private void persist() {
		CompoundTag tag = new CompoundTag();
		tag.putInt("stage", Stage.VERSION);
		long salt = store().get().getLongOr("salt", 0);
		tag.putLong("salt", salt != 0 ? salt : server.overworld().getRandom().nextLong());
		CompoundTag chosen = new CompoundTag();
		settings.toMap().forEach(chosen::putString);
		tag.put("chosen", chosen);
		tag.putLong("customSeed", settings.customSeed());
		if (planned != null) {
			CompoundTag later = new CompoundTag();
			planned.toMap().forEach(later::putString);
			tag.put("planned", later);
			tag.putLong("plannedSeed", planned.customSeed());
		}
		tag.putInt("round", round);
		if (valley.built()) tag.putInt("valley", Landscape.VERSION);
		tag.putString("trailers", seenTrailers);
		if (state == GameState.TUTORIAL) tag.putString("state", state.name());
		ListTag trusted = new ListTag();
		operators.forEach(id -> trusted.add(net.minecraft.nbt.StringTag.valueOf(id.toString())));
		tag.put("operators", trusted);
		tag.putBoolean("codex", codexOpen);
		tag.put("parkour", parkour.save());
		tag.put("eventQueue", eventQueue.save());
		tag.put("bag", bag());
		ListTag banned = new ListTag();
		settings.banned().forEach(id -> banned.add(net.minecraft.nbt.StringTag.valueOf(id)));
		tag.put("banned", banned);
		if (state != GameState.LOBBY && mode != null) {
			tag.putString("state", state.name());
			tag.putInt("timer", timer);
			tag.putInt("running", runningTicks);
			if (winner != null) tag.putInt("winner", winner);
			tag.putString("modeId", modeId);
			tag.put("mode", mode.save());
			ListTag list = new ListTag();
			players.values().forEach(d -> list.add(d.save()));
			tag.put("players", list);
			CompoundTag names = new CompoundTag();
			for (Team team : teams) {
				CompoundTag t = new CompoundTag();
				t.putString("name", team.name);
				t.putBoolean("bot", team.bot);
				if (team.captain != null) t.putString("captain", team.captain.toString());
				names.put(Integer.toString(team.id), t);
			}
			tag.put("teams", names);
			long[] spots = teamSpawns.stream().mapToLong(BlockPos::asLong).toArray();
			tag.putLongArray("spawns", spots);
		}
		store().put(tag);
	}

	/** Without a round to go back to, what was meant for the next one counts right away. */
	private void loadPlanned(CompoundTag tag) {
		CompoundTag later = tag.getCompoundOrEmpty("planned");
		if (later.isEmpty()) return;
		Map<String, String> options = new HashMap<>();
		later.keySet().forEach(id -> options.put(id, later.getStringOr(id, "")));
		Settings draft = draft();
		draft.fromMap(options);
		draft.customSeed(tag.getLongOr("plannedSeed", 0));
	}

	private void load(CompoundTag tag) {
		tag.getIntArray("settings").ifPresent(settings::fromOldSave);
		CompoundTag chosen = tag.getCompoundOrEmpty("chosen");
		Map<String, String> options = new HashMap<>();
		chosen.keySet().forEach(id -> options.put(id, chosen.getStringOr(id, "")));
		settings.fromMap(options);
		settings.customSeed(tag.getLongOr("customSeed", 0));
		round = tag.getIntOr("round", 0);
		codexOpen = tag.getBooleanOr("codex", true);
		parkour.load(tag.getListOrEmpty("parkour"));
		eventQueue.load(tag.getListOrEmpty("eventQueue"));
		CompoundTag bag = tag.getCompoundOrEmpty("bag");
		for (String id : bag.keySet()) settings.bag(id, bag.getIntOr(id, 0));
		tag.getListOrEmpty("banned").forEach(t -> t.asString().ifPresent(id -> settings.ban(id, true)));
		tag.getListOrEmpty("operators").forEach(t -> t.asString().ifPresent(id -> operators.add(UUID.fromString(id))));
		String saved = tag.getStringOr("state", "");
		// Nothing of the round existed yet during the trailer.
		if (saved.isEmpty() || saved.equals(GameState.TUTORIAL.name())) return;
		tag.getListOrEmpty("players").forEach(t -> {
			PlayerData data = PlayerData.load((CompoundTag) t);
			players.put(data.id, data);
			if (data.team != PlayerData.SPECTATOR) teams[data.team].members.add(data.id);
		});
		CompoundTag names = tag.getCompoundOrEmpty("teams");
		for (Team team : teams) {
			CompoundTag t = names.getCompoundOrEmpty(Integer.toString(team.id));
			team.name = t.getStringOr("name", "");
			team.bot = t.getBooleanOr("bot", false);
			t.getString("captain").ifPresent(c -> team.captain = UUID.fromString(c));
		}
		List<BlockPos> spots = new ArrayList<>();
		for (long spot : tag.getLongArray("spawns").orElse(new long[0])) spots.add(BlockPos.of(spot));
		teamSpawns = spots;
		state = GameState.valueOf(saved);
		timer = tag.getIntOr("timer", -1);
		runningTicks = tag.getIntOr("running", 0);
		winner = tag.getInt("winner").orElse(null);
		modeId = tag.getStringOr("modeId", settings.get("mode"));
		mode = Mode.create(modeId, this);
		try {
			mode.load(tag.getCompoundOrEmpty("mode"));
		} catch (RuntimeException broken) {
			Lockout.LOGGER.error("The saved round cannot be continued, going back to the lobby", broken);
			mode = null;
			state = GameState.LOBBY;
			timer = -1;
			runningTicks = 0;
			winner = null;
			clearBots();
			return;
		}
		if (state == GameState.WORLD_PREPARATION || state.isAuction() || state == GameState.LOADOUT_RECAP
				|| state == GameState.BOARD_PREVIEW || state == GameState.BOARD_GENERATION) {
			prepareWorld();
		}
		interrupted = true;
		Lockout.LOGGER.info("Restored an interrupted round in state {}", state);
	}

	private void rejoinAfterPause(ServerPlayer player) {
		if (state.isStaged()) {
			toStage(player);
			return;
		}
		PlayerData data = data(player);
		if (data.team == PlayerData.SPECTATOR || state == GameState.COUNTDOWN || data.startsAt > runningTicks) return;
		freeze(player, false);
		setMode(player, mode.gameType(data));
	}

	public boolean interrupted() {
		return interrupted;
	}
}
