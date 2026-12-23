package dev.lockout.force;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.core.ForcePicker;
import dev.lockout.core.GameState;
import dev.lockout.core.ObjectiveDef;
import dev.lockout.core.Seeds;
import dev.lockout.game.Match;
import dev.lockout.game.Mode;
import dev.lockout.game.PlayerData;
import dev.lockout.game.Report;
import dev.lockout.game.Team;
import dev.lockout.game.Tracker;
import dev.lockout.net.ActionPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Force. Everybody gets the same quest at the same moment, the first one to finish it scores and the next one follows
 * at once. Most points at the end of the round win.
 */
public final class ForceMode extends Mode implements Tracker.Board {
	private static final int CHART_STEP = 20 * 20;
	private static final int NOBODY = -1;
	/** Looking for biomes and structures costs time, so only a few are tried for one quest. */
	private static final int SEARCHES = 5;
	/** Blocks somebody covers per second over land, with detours. */
	private static final double WALK = 3.6;
	private static final double WALK_NETHER = 2.2;
	private static final int DECIDERS = 3;

	/** @param team who got the point, or -1 */
	private record Done(String quest, int team, String name, int ticks, boolean skipped) {
	}

	/** Where the place a quest needs was found. */
	private record Place(BlockPos pos, boolean target) {
	}

	private final Tracker tracker;
	private final ForcePicker picker;
	private final Report report = new Report();
	private final List<Done> history = new ArrayList<>();
	private final Map<UUID, List<Integer>> chart = new HashMap<>();
	private final Set<UUID> votes = new HashSet<>();
	/** How far everybody had to go when the quest came up. */
	private final Map<UUID, Integer> distance = new HashMap<>();
	private final Random random;
	private ObjectiveDef quest;
	private boolean placeIsTarget;
	private int since;
	private int until;
	private int number;
	private int searches;
	private int expired;
	private int deciders;
	private Place found;
	/** Teams that play for the win after a tie, empty before that. */
	private Set<Integer> finalists = Set.of();
	private boolean alone;

	public ForceMode(Match match) {
		super(match);
		tracker = new Tracker(match, this);
		picker = new ForcePicker(Lockout.data().force.values());
		random = Seeds.random(match.roundSeed() ^ 0xF0C3);
	}

	// ------------------------------------------------------------------ flow

	@Override
	public int roundTicks() {
		return match.settings.getInt("force_time") * 60 * 20;
	}

	@Override
	public void begin() {
		alone = match.activeTeams().size() < 2;
		sample();
		match.prepareWorld();
		match.go(GameState.WORLD_PREPARATION, -1);
	}

	@Override
	public void tick(GameState state) {
		if (!state.isPlaying()) return;
		int now = match.runningTicks();
		if (quest == null) draw();
		for (ServerPlayer player : match.playing()) {
			if (player.level().dimension() == Level.NETHER) match.data(player).stats.put("nether", 1);
			tracker.tick(player);
		}
		if (now % 10 == 0 && tracker.takeChanged()) match.markDirty();
		if (quest != null && now >= until) expire(false);
		if (now % CHART_STEP == 0) sample();
		if (state == GameState.RUNNING && (match.timer() == 5 * 60 * 20 || match.timer() == 60 * 20)) {
			CompoundTag tag = new CompoundTag();
			tag.putString("key", match.timer() == 60 * 20 ? "lockout.force.last_minute" : "lockout.force.last_minutes");
			match.effect("announce", tag);
			match.sound(Sounds.EVENT_WARN, 0.8F, 1);
		}
	}

	private double share() {
		return finalists.isEmpty() ? match.runningTicks() / (double) roundTicks() : 0.4;
	}

	/** Two quests nobody managed in a row mean that they are too hard for this round. */
	private double difficulty() {
		return Math.max(1, ForcePicker.difficulty(match.settings.get("force_curve"), share()) - 0.5 * Math.min(2, Math.max(0, expired - 1)));
	}

	private void draw() {
		searches = 0;
		Map<UUID, Integer> way = new HashMap<>();
		ObjectiveDef next = picker.next(difficulty(), this::allowed, q -> fits(q, way), random);
		if (next != null) open(next, way);
	}

	private void open(ObjectiveDef next, Map<UUID, Integer> way) {
		quest = next;
		number++;
		votes.clear();
		distance.clear();
		distance.putAll(way);
		placeIsTarget = found != null && found.target;
		since = match.runningTicks();
		double pace = switch (match.settings.get("force_pace")) {
			case "quick" -> 0.65;
			case "relaxed" -> 1.5;
			default -> 1;
		};
		double seconds = next.minutes() * 60;
		int far = way.values().stream().mapToInt(Integer::intValue).max().orElse(0);
		boolean below = next.requires().contains("nether");
		if (placeIsTarget) seconds = (next.category().equals("structure") ? 90 : 45) + (found.pos.getY() < 40 ? 60 : 0) + far / (below ? WALK_NETHER : WALK);
		else seconds += far / WALK * 0.6;
		if (below && !beenToNether()) seconds += 150;
		// Whole ten seconds look like somebody thought about it.
		until = since + (int) Math.ceil(seconds * pace / 10) * 200;
		tracker.forget(next);
		tracker.restart();
		CompoundTag tag = new CompoundTag();
		tag.putString("id", next.id());
		tag.putInt("number", number);
		match.effect("force_quest", tag);
		match.markDirty();
	}

	/** Test command: this quest comes next, now. */
	public boolean force(String id) {
		ObjectiveDef wanted = Lockout.data().force.get(id);
		if (wanted == null || !match.state().isPlaying()) return false;
		searches = 0;
		Map<UUID, Integer> way = new HashMap<>();
		locate(wanted, way);
		picker.take(wanted);
		open(wanted, way);
		return true;
	}

	// ------------------------------------------------------------------ what can come

	private boolean beenToNether() {
		return match.players().stream().anyMatch(d -> d.stat("nether") > 0);
	}

	private boolean allowed(ObjectiveDef q) {
		if (!match.settings.enabledForceKinds().contains(q.category())) return false;
		for (String need : q.requires()) {
			if (need.equals("structures") && !match.server.getWorldGenSettings().options().generateStructures()) return false;
			if (!match.settings.on(need)) return false;
		}
		// Easier quests there only count once somebody opened the way.
		return !q.requires().contains("nether") || q.difficulty() > 3 || beenToNether();
	}

	private boolean fits(ObjectiveDef q, Map<UUID, Integer> way) {
		List<ServerPlayer> players = match.playing();
		if (players.stream().anyMatch(p -> Tracker.fulfilled(match, p, q))) return false;
		return locate(q, way);
	}

	private static List<String> strings(JsonObject trigger, String name) {
		JsonArray array = trigger.getAsJsonArray(name);
		return array == null ? List.of() : array.asList().stream().map(e -> e.getAsString()).toList();
	}

	/** @return false when the quest needs a place that is nowhere near */
	private boolean locate(ObjectiveDef q, Map<UUID, Integer> way) {
		way.clear();
		found = null;
		JsonObject trigger = q.trigger();
		List<String> biomes = strings(trigger, "near");
		List<String> structures = strings(trigger, "near_structures");
		if (biomes.isEmpty() && structures.isEmpty()) return true;
		String home = q.requires().contains("nether") ? "nether" : "overworld";
		ServerLevel level = home.equals("nether") ? match.server.getLevel(Level.NETHER) : match.server.overworld();
		List<ServerPlayer> there = match.playing().stream().filter(p -> p.level() == level).toList();
		// A fortress or bastion can always be looked for, no matter where everybody is.
		if (there.isEmpty()) return home.equals("nether");
		if (++searches > SEARCHES) return false;
		int reach = (int) (350 + 250 * difficulty());
		BlockPos origin = there.get(random.nextInt(there.size())).blockPosition();
		BlockPos pos = biomes.isEmpty() ? structure(level, structures, origin, trigger.has("radius") ? trigger.get("radius").getAsInt() : 2) : biome(level, biomes, origin, reach);
		if (pos == null) return false;
		int nearest = Integer.MAX_VALUE;
		for (ServerPlayer p : there) {
			int far = (int) Math.hypot(p.getX() - pos.getX(), p.getZ() - pos.getZ());
			way.put(p.getUUID(), far);
			nearest = Math.min(nearest, far);
		}
		if (nearest > reach * (biomes.isEmpty() ? 1.5 : 1)) return false;
		String type = trigger.get("type").getAsString();
		found = new Place(pos, type.equals("biome") || type.equals("structure"));
		return true;
	}

	private static BlockPos biome(ServerLevel level, List<String> wanted, BlockPos origin, int reach) {
		var closest = level.findClosestBiome3d(b -> wanted.stream().anyMatch(id -> is(b, id, Registries.BIOME)), origin, reach, 48, 64);
		return closest == null ? null : closest.getFirst();
	}

	private static BlockPos structure(ServerLevel level, List<String> wanted, BlockPos origin, int radius) {
		var registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		List<Holder<Structure>> all = registry.listElements().filter(s -> wanted.stream().anyMatch(id -> is(s, id, Registries.STRUCTURE))).collect(Collectors.toList());
		if (all.isEmpty()) return null;
		var closest = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(all), origin, radius, false);
		return closest == null ? null : closest.getFirst();
	}

	private static <T> boolean is(Holder<T> holder, String id, ResourceKey<? extends Registry<T>> registry) {
		return id.startsWith("#") ? holder.is(TagKey.create(registry, Identifier.parse(id.substring(1)))) : holder.is(Identifier.parse(id));
	}

	// ------------------------------------------------------------------ points

	@Override
	public List<Tracker.Target> open(int team) {
		if (quest == null || !finalists.isEmpty() && !finalists.contains(team)) return List.of();
		return List.of(new Tracker.Target(0, quest));
	}

	@Override
	public void complete(ServerPlayer player, Tracker.Target target) {
		if (quest == null || target.task() != quest) return;
		PlayerData data = match.data(player);
		int took = match.runningTicks() - since;
		data.count("points", 1);
		data.count("kind:" + quest.category(), 1);
		if (data.stat("kind:" + quest.category()) == 1) data.count("kinds", 1);
		int seconds = Math.max(1, took / 20);
		if (data.stat("fastest") == 0 || seconds < data.stat("fastest")) data.stats.put("fastest", seconds);
		int run = 1;
		for (int i = history.size() - 1; i >= 0 && history.get(i).team == data.team; i--) run++;
		data.stats.put("streak", Math.max(data.stat("streak"), run));
		expired = 0;
		report.log(match.runningTicks(), data.team, quest.icon(), "lockout.force.log.done", data.name, "#" + quest.id(), "@lockout.force.kind." + quest.category());
		CompoundTag tag = new CompoundTag();
		tag.putString("id", quest.id());
		tag.putInt("team", data.team);
		tag.putString("name", data.name);
		tag.putInt("ticks", took);
		tag.putInt("streak", run);
		close(new Done(quest.id(), data.team, data.name, took, false), tag);
		player.level().sendParticles(ParticleTypes.WAX_ON, player.getX(), player.getY() + 1, player.getZ(), 30, 0.6, 0.8, 0.6, 0);
		if (!finalists.isEmpty()) {
			sample();
			match.finish(data.team);
		}
	}

	private void expire(boolean skipped) {
		if (!skipped) expired++;
		report.log(match.runningTicks(), NOBODY, quest.icon(), skipped ? "lockout.force.log.skipped" : "lockout.force.log.expired", "#" + quest.id(), "@lockout.force.kind." + quest.category());
		CompoundTag tag = new CompoundTag();
		tag.putString("id", quest.id());
		tag.putInt("team", NOBODY);
		tag.putBoolean("skipped", skipped);
		close(new Done(quest.id(), NOBODY, "", match.runningTicks() - since, skipped), tag);
		if (!finalists.isEmpty() && ++deciders >= DECIDERS) match.finish(null);
	}

	/** The next quest is chosen in the next tick, because this one may be in the middle of a death or a kill. */
	private void close(Done done, CompoundTag tag) {
		history.add(done);
		tracker.forget(quest);
		quest = null;
		match.effect("force_done", tag);
		match.markDirty();
	}

	private int points(Team team) {
		return team.members.stream().map(match::data).filter(d -> d != null).mapToInt(d -> d.stat("points")).sum();
	}

	private void sample() {
		for (PlayerData data : match.players()) if (data.team != PlayerData.SPECTATOR) chart.computeIfAbsent(data.id, k -> new ArrayList<>()).add(data.stat("points"));
	}

	@Override
	public void timeUp(GameState state) {
		if (state != GameState.RUNNING) return;
		sample();
		List<Team> teams = match.activeTeams();
		int best = teams.stream().mapToInt(this::points).max().orElse(0);
		List<Team> top = teams.stream().filter(t -> points(t) == best).toList();
		if (top.size() == 1) {
			match.finish(best > 0 ? top.getFirst().id : null);
			return;
		}
		if (top.isEmpty() || !match.settings.on("force_decider")) {
			match.finish(null);
			return;
		}
		finalists = top.stream().map(t -> t.id).collect(Collectors.toSet());
		if (quest != null) {
			history.add(new Done(quest.id(), NOBODY, "", match.runningTicks() - since, false));
			tracker.forget(quest);
			quest = null;
		}
		report.log(match.runningTicks(), NOBODY, "golden_sword", "lockout.force.log.decider");
		match.go(GameState.SUDDEN_DEATH, -1);
		match.effect("force_decider", new CompoundTag());
		match.sound(Sounds.MATCH_POINT, 1, 0.8F);
	}

	// ------------------------------------------------------------------ players

	@Override
	public boolean onAction(ServerPlayer player, PlayerData data, ActionPayload action) {
		if (!action.action().equals("force_skip")) return false;
		if (!match.isPlaying(player) || quest == null) return true;
		if (!match.settings.on("force_skip") || !finalists.isEmpty()) {
			match.deny(player, "lockout.error.no_skipping");
			return true;
		}
		if (!votes.remove(data.id)) votes.add(data.id);
		if (count() >= needed()) expire(true);
		else match.markDirty();
		return true;
	}

	/** Somebody who left does not block the others. */
	private int count() {
		return (int) match.participants().stream().filter(p -> votes.contains(p.getUUID())).count();
	}

	private int needed() {
		return match.participants().size() / 2 + 1;
	}

	@Override
	public void onDeath(ServerPlayer player, DamageSource source) {
		match.data(player).count("deaths", 1);
		tracker.onDeath(player, source);
		tracker.onRespawn(player);
	}

	@Override
	public void onStat(ServerPlayer player, Stat<?> stat, int amount) {
		if (stat.getType() == Stats.BLOCK_MINED && Tracker.isOre(((Block) stat.getValue()).defaultBlockState())) match.data(player).count("ores", amount);
		tracker.onStat(player, stat, amount);
	}

	@Override
	public void onKill(ServerPlayer player, LivingEntity victim, DamageSource source) {
		match.data(player).count("kills", 1);
		tracker.onKill(player, victim, source);
	}

	@Override
	public void onHurt(ServerPlayer player, DamageSource source, float damage) {
		tracker.onHurt(player, source, damage);
	}

	@Override
	public void onInteract(ServerPlayer player, Entity entity, ItemStack used, boolean fed) {
		tracker.onInteract(player, entity, used, fed);
	}

	@Override
	public void onEntity(ServerPlayer player, String type, Entity entity) {
		tracker.onEntity(player, type, entity);
	}

	@Override
	public void onEat(ServerPlayer player, ItemStack food) {
		tracker.onEat(player, food);
	}

	@Override
	public void onHappening(ServerPlayer player, String type) {
		tracker.onHappening(player, type);
	}

	// ------------------------------------------------------------------ snapshot

	@Override
	public void write(CompoundTag tag, ServerPlayer viewer, PlayerData data) {
		CompoundTag f = new CompoundTag();
		f.putBoolean("alone", alone);
		f.putBoolean("decider", !finalists.isEmpty());
		f.putBoolean("watching", !finalists.isEmpty() && !finalists.contains(data.team));
		if (quest != null) {
			f.putString("quest", quest.id());
			f.putInt("since", since);
			f.putInt("until", until);
			f.putInt("progress", data.team < 0 ? 0 : tracker.value(data.team, quest));
			CompoundTag others = new CompoundTag();
			if (quest.goal() > 1) for (Team team : match.activeTeams()) others.putInt(Integer.toString(team.id), tracker.value(team.id, quest));
			f.put("others", others);
			if (distance.containsKey(data.id)) {
				f.putInt("distance", distance.get(data.id));
				f.putBoolean("target", placeIsTarget);
			}
		}
		f.putInt("number", number);
		f.putInt("votes", count());
		f.putInt("needed", needed());
		f.putBoolean("voted", votes.contains(data.id));
		f.putBoolean("skippable", match.settings.on("force_skip") && finalists.isEmpty());
		f.putDouble("difficulty", difficulty());
		f.put("history", past());
		tag.put("force", f);
		CompoundTag scores = new CompoundTag();
		for (Team team : match.activeTeams()) scores.putInt(Integer.toString(team.id), points(team));
		tag.put("scores", scores);
		if (match.state() == GameState.FINISHED || match.state() == GameState.CEREMONY) tag.put("result", result());
	}

	private ListTag past() {
		ListTag list = new ListTag();
		for (Done d : history) {
			CompoundTag t = new CompoundTag();
			t.putString("id", d.quest);
			t.putInt("team", d.team);
			t.putString("name", d.name);
			t.putInt("ticks", d.ticks);
			t.putBoolean("skipped", d.skipped);
			list.add(t);
		}
		return list;
	}

	private CompoundTag result() {
		Map<Integer, Integer> team = new TreeMap<>();
		match.activeTeams().forEach(t -> team.put(t.id, points(t)));
		Integer winner = match.winner();
		List<PlayerData> ranking = match.players().stream().filter(d -> d.team != PlayerData.SPECTATOR)
				.sorted(Comparator.comparingInt((PlayerData d) -> winner != null && winner == d.team ? 0 : 1).thenComparingInt(d -> -team.getOrDefault(d.team, 0))
						.thenComparingInt(d -> -d.stat("points"))).toList();
		ListTag awards = new ListTag();
		ranking.stream().filter(d -> d.stat("fastest") > 0).min(Comparator.comparingInt(d -> d.stat("fastest"))).ifPresent(d -> Report.award(awards, "quickest", d, d.stat("fastest")));
		Report.award(awards, "on_fire", ranking, "streak", 3);
		Report.award(awards, "allrounder", ranking, "kinds", 3);
		Report.award(awards, "undertaker", ranking, "kind:death", 1);
		Report.award(awards, "globetrotter", ranking, "kind:biome", 1);
		Report.award(awards, "miner", ranking, "ores", 1);
		CompoundTag tag = report.write(List.of("points:nether_star", "fastest:clock", "streak:blaze_powder", "kinds:bundle", "deaths:bone", "kills:iron_sword", "ores:raw_gold"), ranking, awards);
		CompoundTag lines = new CompoundTag();
		ranking.forEach(d -> lines.putIntArray(d.name, chart.getOrDefault(d.id, List.of()).stream().mapToInt(Integer::intValue).toArray()));
		tag.put("chart", lines);
		tag.putInt("chartStep", CHART_STEP);
		tag.putInt("chartHigh", 4);
		tag.putString("chartName", "lockout.result.points");
		return tag;
	}

	// ------------------------------------------------------------------ storage

	@Override
	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		if (quest != null) tag.putString("quest", quest.id());
		tag.putInt("since", since);
		tag.putInt("until", until);
		tag.putInt("number", number);
		tag.putInt("expired", expired);
		tag.putInt("deciders", deciders);
		tag.putBoolean("alone", alone);
		tag.putIntArray("finalists", finalists.stream().mapToInt(Integer::intValue).toArray());
		tag.put("history", past());
		ListTag voters = new ListTag();
		votes.forEach(v -> voters.add(StringTag.valueOf(v.toString())));
		tag.put("votes", voters);
		CompoundTag lines = new CompoundTag();
		chart.forEach((id, list) -> lines.putIntArray(id.toString(), list.stream().mapToInt(Integer::intValue).toArray()));
		tag.put("chart", lines);
		tag.put("tracker", tracker.save());
		tag.put("course", report.save());
		return tag;
	}

	@Override
	public void load(CompoundTag tag) {
		Map<String, ObjectiveDef> all = Lockout.data().force;
		tag.getListOrEmpty("history").forEach(t -> {
			CompoundTag d = (CompoundTag) t;
			String id = d.getStringOr("id", "");
			history.add(new Done(id, d.getIntOr("team", NOBODY), d.getStringOr("name", ""), d.getIntOr("ticks", 0), d.getBooleanOr("skipped", false)));
			if (all.containsKey(id)) picker.take(all.get(id));
		});
		quest = all.get(tag.getStringOr("quest", ""));
		if (quest != null) picker.take(quest);
		since = tag.getIntOr("since", 0);
		until = tag.getIntOr("until", 0);
		number = tag.getIntOr("number", 0);
		expired = tag.getIntOr("expired", 0);
		deciders = tag.getIntOr("deciders", 0);
		alone = tag.getBooleanOr("alone", false);
		finalists = Arrays.stream(tag.getIntArray("finalists").orElse(new int[0])).boxed().collect(Collectors.toSet());
		tag.getListOrEmpty("votes").forEach(t -> t.asString().ifPresent(s -> votes.add(UUID.fromString(s))));
		CompoundTag lines = tag.getCompoundOrEmpty("chart");
		lines.keySet().forEach(k -> chart.put(UUID.fromString(k), new ArrayList<>(Arrays.stream(lines.getIntArray(k).orElse(new int[0])).boxed().toList())));
		tracker.load(tag.getCompoundOrEmpty("tracker"));
		report.load(tag.getListOrEmpty("course"));
	}
}
