package dev.lockout.client;

import dev.lockout.Lockout;
import dev.lockout.core.GameState;
import dev.lockout.core.ObjectiveDef;
import dev.lockout.core.Settings;
import dev.lockout.game.Loadout;
import dev.lockout.game.TeamColors;
import dev.lockout.net.ActionPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** The client's read only copy of the match. Everything shown on walls, HUD and screens comes from here. */
public final class ClientMatch {
	public record Member(UUID id, String name, boolean ready, boolean online, boolean captain) {
	}

	/** Someone in the lobby, with or without a team. */
	public record Person(Member member, int team, boolean operator, boolean creator) {
	}

	public record TeamView(int id, String name, boolean bot, List<Member> members) {
		public boolean active() {
			return bot || !members.isEmpty();
		}

		public int color() {
			return 0xFF000000 | TeamColors.rgb(id);
		}

		/** A chosen name, else the player if there is only one, else the colour. */
		public MutableComponent displayName() {
			if (name.isEmpty() && members.size() == 1 && state != GameState.LOBBY) return Component.literal(members.getFirst().name());
			return name.isEmpty() ? Component.translatable("lockout.team." + TeamColors.dye(id)) : Component.literal(name);
		}
	}

	/** @param task null while the field is still covered */
	public record CellView(ObjectiveDef task, int owner, String by, int progress, ObjectiveDef joker, int jokerProgress, int reserved, int reservedUntil) {
		public boolean open() {
			return owner < 0;
		}
	}

	public static List<CellView> board = List.of();
	public static Map<Integer, Integer> scores = Map.of();
	public static Map<Integer, Loadout> loadouts = Map.of();
	/** The part of the snapshot about the current lot, empty outside of auctions. */
	public static CompoundTag auction = new CompoundTag();
	public static final Settings settings = new Settings();
	/** What the host has chosen. Differs from the settings only during a round, where some of it waits for the next one. */
	public static final Settings planned = new Settings();
	public static String plannedSeed = "";
	public static boolean present;
	public static GameState state = GameState.LOBBY;
	public static int timer = -1;
	public static int running;
	/** Everybody sits at a menu and nothing moves on, not even the clock of the round. */
	public static boolean halted;
	public static int stateTicks;
	public static int team = -1;
	public static int startsAt;
	public static boolean host;
	/** May make others operators. */
	public static boolean appoints;
	/** Everyone may open the reference book, not only those who run the game. */
	public static boolean codexOpen;
	public static List<Person> everyone = List.of();
	public static boolean ready;
	public static boolean captain;
	public static boolean interrupted;
	public static String seed = "";
	public static Integer winner;
	public static List<TeamView> teams = List.of();
	/** Raw snapshot, for the mode specific parts. */
	public static CompoundTag raw = new CompoundTag();

	private ClientMatch() {
	}

	public static void accept(CompoundTag tag) {
		present = true;
		raw = tag;
		GameState next = GameState.valueOf(tag.getStringOr("state", "LOBBY"));
		if (next != state) stateTicks = 0;
		state = next;
		timer = tag.getIntOr("timer", -1);
		running = tag.getIntOr("running", 0);
		halted = dev.lockout.game.Halt.client = tag.getBooleanOr("halted", false);
		interrupted = tag.getBooleanOr("interrupted", false);
		tag.getIntArray("settings").ifPresent(settings::fromArray);
		seed = tag.getStringOr("seed", "");
		planned.copy(settings);
		tag.getIntArray("planned").ifPresent(planned::fromArray);
		plannedSeed = tag.getStringOr("plannedSeed", seed);
		winner = tag.getInt("winner").orElse(null);
		team = tag.getIntOr("team", -1);
		host = tag.getBooleanOr("host", false);
		ready = tag.getBooleanOr("ready", false);
		captain = tag.getBooleanOr("isCaptain", false);
		startsAt = tag.getIntOr("startsAt", 0);
		appoints = tag.getBooleanOr("appoints", false);
		codexOpen = tag.getBooleanOr("codex", true);
		List<Person> people = new ArrayList<>();
		for (var entry : tag.getListOrEmpty("everyone")) {
			CompoundTag p = (CompoundTag) entry;
			people.add(new Person(new Member(UUIDUtil.uuidFromIntArray(p.getIntArray("id").orElse(new int[4])), p.getStringOr("name", "?"), false, true, false),
					p.getIntOr("team", -1), p.getBooleanOr("op", false), p.getBooleanOr("creator", false)));
		}
		everyone = people;
		List<TeamView> list = new ArrayList<>();
		for (var entry : tag.getListOrEmpty("teams")) {
			CompoundTag t = (CompoundTag) entry;
			List<Member> members = new ArrayList<>();
			for (var member : t.getListOrEmpty("members")) {
				CompoundTag m = (CompoundTag) member;
				members.add(new Member(UUIDUtil.uuidFromIntArray(m.getIntArray("id").orElse(new int[4])), m.getStringOr("name", "?"),
						m.getBooleanOr("ready", false), m.getBooleanOr("online", false), m.getBooleanOr("captain", false)));
			}
			list.add(new TeamView(list.size(), t.getStringOr("name", ""), t.getBooleanOr("bot", false), members));
		}
		teams = list;
		List<CellView> cells = new ArrayList<>();
		var tasks = Lockout.data().objectives;
		for (var entry : tag.getListOrEmpty("board")) {
			CompoundTag c = (CompoundTag) entry;
			cells.add(new CellView(tasks.get(c.getStringOr("id", "")), c.getIntOr("owner", -1), c.getStringOr("by", ""), c.getIntOr("progress", 0),
					tasks.get(c.getStringOr("joker", "")), c.getIntOr("jokerProgress", 0), c.getIntOr("reserved", -1), c.getIntOr("reservedUntil", 0)));
		}
		board = cells;
		Map<Integer, Integer> points = new TreeMap<>();
		CompoundTag scoreTag = tag.getCompoundOrEmpty("scores");
		scoreTag.keySet().forEach(k -> points.put(Integer.parseInt(k), scoreTag.getIntOr(k, 0)));
		scores = points;
		Map<Integer, Loadout> all = new HashMap<>();
		CompoundTag loadoutTag = tag.getCompoundOrEmpty("loadouts");
		loadoutTag.keySet().forEach(k -> all.put(Integer.parseInt(k), Loadout.load(loadoutTag.getCompoundOrEmpty(k))));
		loadouts = all;
		auction = tag.getCompoundOrEmpty("auction");
	}

	/** Runs the clocks between two snapshots. */
	public static void tick() {
		if (!present || interrupted) return;
		stateTicks++;
		if (halted) return;
		if (timer > 0) timer--;
		if (state.isPlaying()) running++;
	}

	public static void clear() {
		present = false;
		halted = dev.lockout.game.Halt.client = false;
		state = GameState.LOBBY;
		timer = -1;
		stateTicks = 0;
		team = -1;
		winner = null;
		teams = List.of();
		raw = new CompoundTag();
		board = List.of();
		scores = Map.of();
		loadouts = Map.of();
		auction = new CompoundTag();
	}

	public static Loadout loadout(int team) {
		return loadouts.getOrDefault(team, new Loadout());
	}

	public static int boardSize() {
		return (int) Math.sqrt(board.size());
	}

	/** Modes that share the plain report instead of an own result page. */
	public static boolean isReport() {
		return is("swap") || is("market") || is("force") || is("pillars") || is("quiz") || is("mole") || is("manhunt") || is("speedrun") || is("battle") || is("warlord");
	}

	public static boolean isLockout() {
		return is("auction") || is("classic");
	}

	public static boolean is(String mode) {
		return settings.get("mode").equals(mode);
	}

	public static boolean isEvents() {
		return settings.get("mode").equals("events");
	}

	public static int teamColor(int id) {
		return id < 0 || id >= teams.size() ? Style.MUTED : teams.get(id).color();
	}

	public static MutableComponent teamName(int id) {
		// In the quiz everybody plays for themselves, and the computer candidates have no team anybody knows.
		String candidate = dev.lockout.client.quiz.QuizView.only(id);
		if (candidate != null) return Component.literal(candidate);
		return id < 0 || id >= teams.size() ? Component.literal("?") : teams.get(id).displayName();
	}

	public static List<TeamView> activeTeams() {
		return teams.stream().filter(TeamView::active).toList();
	}

	public static boolean allReady() {
		List<Member> members = teams.stream().flatMap(t -> t.members().stream()).toList();
		return !members.isEmpty() && members.stream().allMatch(Member::ready);
	}

	public static void send(String action, String target, int value) {
		if (ClientPlayNetworking.canSend(ActionPayload.TYPE)) ClientPlayNetworking.send(new ActionPayload(action, target, value));
	}

	public static void send(String action, int value) {
		send(action, "", value);
	}
}
