package dev.lockout.swap;

import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.core.GameState;
import dev.lockout.core.RewardDef;
import dev.lockout.core.Seeds;
import dev.lockout.core.SwapPairs;
import dev.lockout.game.Loadout;
import dev.lockout.game.Match;
import dev.lockout.game.Mode;
import dev.lockout.game.PlayerData;
import dev.lockout.game.Report;
import dev.lockout.game.Team;
import dev.lockout.game.Tracker;
import dev.lockout.net.ActionPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Death Swap. Everybody lives in the same survival world, and every few minutes everybody stands where somebody else
 * just was. Whoever dies there falls for the trap of the one who left. After each swap everybody picks a new ability.
 */
public final class SwapMode extends Mode {
	/** What can be drawn after a swap, besides everything from the "swap" pool. */
	public static final Set<String> SHARED = Set.of("frost_walker", "double_jump", "thunder_dash", "ender_shift", "wall_climber", "air_glider", "spring_boots",
			"lava_walker", "aquatic", "magnet", "timber", "vein_miner", "auto_smelt", "ore_pulse", "hunters_vision", "second_life", "recall", "pocket_crafting",
			"lucky_miner", "featherweight", "vampire", "time_warp", "mob_whisperer", "grappling_hook", "emergency_platform", "spectral_scout", "shockwave", "night_owl", "boomerang", "rewind",
			"magic_carpet", "mob_pocket", "decoy", "rubber_body", "telekinesis", "chain_lightning",
			"earth_wall", "wolf_pack", "time_bubble", "green_thumb");
	private static final int CHOICES = 3;
	/** There are three keys for active abilities. */
	private static final int MOST_ACTIVE = 3;
	private static final int WARNING = 200;
	private static final int RESPAWN = 200;
	private static final int FORESIGHT = 300;
	/** For this long a death counts as the work of the one who stood there before. */
	private static final int BLAME = 20 * 45;
	public static final String HEROBRINE = "Herobrine";

	/** Whose place somebody took and until when that matters. */
	private record Blame(UUID builder, int until) {
	}

	private record Place(ServerLevel level, Vec3 pos, float yaw, float pitch) {
	}

	private final SwapAbilities abilities;
	private final Practice practice;
	private final Map<UUID, Loadout> loadouts = new HashMap<>();
	/** Sets of three that are still waiting for a choice. */
	private final Map<UUID, List<List<String>>> offers = new HashMap<>();
	/** The last set everybody chose from, what they took comes first. */
	private final Map<UUID, List<String>> chosen = new HashMap<>();
	private final Map<UUID, Blame> blame = new HashMap<>();
	private Map<UUID, UUID> last = new HashMap<>();
	private Map<UUID, UUID> planned = Map.of();
	/** How long somebody has been looking at the death screen. */
	private final Map<UUID, Integer> dead = new HashMap<>();
	private final Report report = new Report();
	private final Random random;
	private int nextSwap;
	private int swaps;
	/** Alone against Herobrine: nobody else is there to swap with. */
	private boolean alone;

	public SwapMode(Match match) {
		super(match);
		abilities = new SwapAbilities(this, match, this::loadout);
		practice = new Practice(match);
		random = Seeds.random(match.roundSeed() ^ 0x5A7);
	}

	private Loadout loadout(PlayerData data) {
		return loadouts.computeIfAbsent(data.id, k -> new Loadout());
	}

	// ------------------------------------------------------------------ flow

	@Override
	public int roundTicks() {
		String limit = match.settings.get("swap_limit");
		// Without a limit an endless round would never have a winner.
		if (limit.equals("off")) return endless() ? 60 * 60 * 20 : -1;
		return Integer.parseInt(limit) * 60 * 20;
	}

	private boolean endless() {
		return match.settings.get("swap_lives").equals("endless");
	}

	private int interval() {
		return match.settings.getInt("swap_interval") * 20;
	}

	@Override
	public void begin() {
		alone = match.activeTeams().size() < 2;
		int lives = endless() ? -1 : match.settings.getInt("swap_lives");
		for (PlayerData data : match.players()) if (data.team != PlayerData.SPECTATOR) data.stats.put("lives", lives);
		String first = match.settings.get("swap_first");
		nextSwap = first.equals("same") ? interval() : Integer.parseInt(first) * 60 * 20;
		match.prepareWorld();
		match.go(GameState.WORLD_PREPARATION, -1);
	}

	@Override
	public void onSetting(String id, String before) {
		if (!id.equals("swap_interval")) return;
		// The first swap may have a time of its own, and one that is already announced stays.
		int now = match.runningTicks();
		if (swaps == 0 && !match.settings.get("swap_first").equals("same") || nextSwap - now <= WARNING + 20) return;
		nextSwap = reschedule(nextSwap, now, Integer.parseInt(before) * 20, interval(), WARNING + 20);
	}

	private static boolean out(PlayerData data) {
		return data.stat("out") > 0;
	}

	/** Everybody who is alive in the world and still in the game. */
	List<ServerPlayer> standing() {
		return match.playing().stream().filter(p -> !out(match.data(p))).toList();
	}

	@Override
	public void tick(GameState state) {
		if (!state.isPlaying()) return;
		int now = match.runningTicks();
		List<ServerPlayer> standing = standing();
		standing.forEach(abilities::tick);
		abilities.tickWorld();
		if (now % 20 == 0) {
			missing();
			if (decided()) return;
		}
		wake();
		List<ServerPlayer> movable = standing.stream().filter(p -> match.data(p).stat("anchored") == 0).toList();
		int left = nextSwap - now;
		// Nobody is swapped into nothing: with too few people on their feet the clock waits.
		if (left <= WARNING && standing.size() < (alone ? 1 : 2)) {
			nextSwap = now + WARNING + 1;
			planned = Map.of();
			match.markDirty();
			return;
		}
		if (left == FORESIGHT || left == WARNING && planned.isEmpty()) plan(movable);
		if (left == FORESIGHT) standing.stream().filter(p -> abilities.has(p, "foresight")).forEach(this::foretell);
		if (left == WARNING) match.markDirty();
		if (left <= 0) swap(movable);
	}

	/** Nobody can stop the clock by staying on the death screen. */
	private void wake() {
		for (ServerPlayer player : match.participants()) {
			if (player.isAlive()) {
				dead.remove(player.getUUID());
			} else if (dead.merge(player.getUUID(), 1, Integer::sum) >= RESPAWN) {
				dead.remove(player.getUUID());
				player.connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
			}
		}
	}

	/** Test command: everybody swaps now. */
	public void now() {
		nextSwap = match.runningTicks();
	}

	/** Brings the next swap closer. False when it is about to happen anyway. */
	boolean hasten() {
		if (nextSwap - match.runningTicks() <= WARNING + 20) return false;
		nextSwap = match.runningTicks() + WARNING + 1;
		CompoundTag tag = new CompoundTag();
		tag.putString("key", "lockout.swap.hastened");
		match.effect("announce", tag);
		match.markDirty();
		return true;
	}

	void falseAlarm(ServerPlayer by) {
		for (ServerPlayer player : match.participants()) if (player != by) match.effect(player, "swap_alarm", new CompoundTag());
	}

	private void plan(List<ServerPlayer> players) {
		planned = SwapPairs.pair(players.stream().map(Entity::getUUID).sorted().toList(), id -> match.data(id).team, last, random);
	}

	private void foretell(ServerPlayer player) {
		UUID place = planned.get(player.getUUID());
		if (place == null) return;
		player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("lockout.swap.foresight", match.data(place).name).withColor(0xB45CFF));
	}

	private void swap(List<ServerPlayer> players) {
		int now = match.runningTicks();
		nextSwap = now + interval();
		swaps++;
		for (ServerPlayer player : standing()) match.data(player).stats.put("anchored", 0);
		if (alone) {
			for (ServerPlayer player : players) {
				Vec3 left = player.position();
				ServerLevel level = player.level();
				settle(player);
				practice.trap(player);
				arrived(player, HEROBRINE, level, left);
			}
		} else if (players.size() > 1) {
			Set<UUID> here = new HashSet<>(players.stream().map(Entity::getUUID).toList());
			if (!planned.keySet().equals(here)) plan(players);
			Map<UUID, Place> places = new HashMap<>();
			for (ServerPlayer p : players) places.put(p.getUUID(), new Place(p.level(), p.position(), p.getYRot(), p.getXRot()));
			for (ServerPlayer player : players) {
				UUID from = planned.get(player.getUUID());
				Place place = places.get(from);
				Place own = places.get(player.getUUID());
				settle(player);
				player.teleportTo(place.level, place.pos.x, place.pos.y, place.pos.z, Set.of(), place.yaw, place.pitch, true);
				player.setDeltaMovement(Vec3.ZERO);
				player.fallDistance = 0;
				blame.put(player.getUUID(), new Blame(from, now + BLAME));
				arrived(player, match.data(from).name, own.level, own.pos);
			}
			last = planned;
		}
		planned = Map.of();
		report.log(now, -1, "ender_pearl", "lockout.swap.log.swap", Integer.toString(swaps));
		if (match.settings.on("swap_abilities")) {
			for (ServerPlayer player : standing()) {
				List<List<String>> waiting = offers.computeIfAbsent(player.getUUID(), k -> new ArrayList<>());
				// Nobody goes empty-handed for being busy surviving.
				while (!waiting.isEmpty()) take(player, waiting.getFirst().get(random.nextInt(waiting.getFirst().size())), null);
				offer(match.data(player));
			}
		}
		match.markDirty();
	}

	/** Takes a player out of everything that would hold them in place. */
	private static void settle(ServerPlayer player) {
		player.closeContainer();
		if (player.isSleeping()) player.stopSleepInBed(true, true);
		player.stopRiding();
		player.stopFallFlying();
	}

	private void arrived(ServerPlayer player, String from, ServerLevel leftLevel, Vec3 left) {
		match.data(player).count("swaps", 1);
		leftLevel.sendParticles(ParticleTypes.REVERSE_PORTAL, left.x, left.y + 1, left.z, 60, 0.3, 0.7, 0.3, 0.08);
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS, 0.8F, 0.7F);
		CompoundTag tag = new CompoundTag();
		tag.putString("from", from);
		tag.putInt("number", swaps);
		match.effect(player, "swap", tag);
		match.sound(player, Sounds.SWAP, 1, 1);
		abilities.swapped(player, leftLevel, left);
	}

	// ------------------------------------------------------------------ abilities

	private int slots() {
		return match.settings.getInt("swap_slots");
	}

	private long active(Collection<String> ids) {
		return ids.stream().map(Lockout.data().rewards::get).filter(r -> r != null && r.active()).count();
	}

	private void offer(PlayerData data) {
		List<String> owned = loadout(data).rewards;
		List<List<String>> waiting = offers.computeIfAbsent(data.id, k -> new ArrayList<>());
		Set<String> known = new HashSet<>(owned);
		waiting.forEach(known::addAll);
		// The oldest one makes room, so it does not count for what fits.
		List<String> staying = owned.size() >= slots() ? owned.subList(1, owned.size()) : owned;
		boolean keysFree = active(staying) < MOST_ACTIVE;
		List<RewardDef> pool = new ArrayList<>(Lockout.data().rewards.values().stream()
				.filter(r -> r.pool().equals("swap") || SHARED.contains(r.id()))
				.filter(r -> !known.contains(r.id()) && (keysFree || !r.active()))
				.filter(r -> !alone || !Set.of("false_alarm", "spyhole", "foresight", "parting_gift", "pitfall", "ejector_seat", "camouflage", "karma").contains(r.id()))
				.filter(r -> staying.stream().noneMatch(o -> r.conflicts().contains(o) || Lockout.data().rewards.get(o).conflicts().contains(r.id()))).toList());
		List<String> three = new ArrayList<>();
		while (three.size() < CHOICES && !pool.isEmpty()) {
			// Later swaps bring stronger abilities.
			double[] weight = pool.stream().mapToDouble(r -> switch (r.rarityLevel()) {
				case 0 -> Math.max(0.35, 1 - swaps * 0.07);
				case 1 -> 1;
				case 2 -> Math.min(1, 0.45 + swaps * 0.06);
				default -> Math.min(0.5, 0.08 + swaps * 0.04);
			}).toArray();
			double roll = random.nextDouble() * java.util.Arrays.stream(weight).sum();
			int index = 0;
			while (index < weight.length - 1 && (roll -= weight[index]) > 0) index++;
			three.add(pool.remove(index).id());
		}
		if (!three.isEmpty()) waiting.add(three);
	}

	/** @param drop what makes room when everything is taken, or null for the oldest */
	private void take(ServerPlayer player, String id, String drop) {
		PlayerData data = match.data(player);
		List<List<String>> waiting = offers.getOrDefault(data.id, new ArrayList<>());
		if (waiting.isEmpty() || !waiting.getFirst().contains(id)) return;
		List<String> owned = loadout(data).rewards;
		boolean full = owned.size() >= slots();
		if (full && (drop == null || !owned.contains(drop))) drop = owned.getFirst();
		List<String> after = new ArrayList<>(owned);
		if (full) after.remove(drop);
		after.add(id);
		if (active(after) > MOST_ACTIVE) {
			match.deny(player, "lockout.error.too_many_active");
			// A random pick must always end, so something active makes room instead.
			drop = owned.stream().filter(o -> Lockout.data().rewards.get(o).active()).findFirst().orElse(null);
			after = new ArrayList<>(owned);
			after.remove(drop);
			after.add(id);
		}
		List<String> choice = new ArrayList<>(List.of(id));
		choice.addAll(waiting.removeFirst());
		chosen.put(data.id, choice);
		owned.clear();
		owned.addAll(after);
		// Old uses and cooldowns do not follow an ability that comes back.
		for (String stat : List.of("ready:", "until:", "used:")) data.stats.remove(stat + id);
		data.stats.remove("recall_set");
		data.count("picks", 1);
		abilities.remove(player);
		abilities.apply(player);
		match.sound(player, Sounds.REVEAL, 0.7F, 1.2F);
		match.markDirty();
	}

	/** Test command: puts an ability straight into the next free slot. */
	public void give(ServerPlayer player, String id) {
		offers.computeIfAbsent(player.getUUID(), k -> new ArrayList<>()).addFirst(List.of(id));
		take(player, id, null);
	}

	@Override
	public boolean onAction(ServerPlayer player, PlayerData data, ActionPayload action) {
		if (!match.isPlaying(player) || out(data)) return false;
		switch (action.action()) {
			case "pick" -> {
				List<String> owned = loadout(data).rewards;
				take(player, action.target(), action.value() >= 0 && action.value() < owned.size() ? owned.get(action.value()) : null);
			}
			case "ability" -> {
				RewardDef def = Lockout.data().rewards.get(action.target());
				if (def != null && def.active() && player.isAlive() && loadout(data).has(def.id())) abilities.use(player, def);
			}
			case "moved" -> {
				abilities.onMoved(player, action.target());
				return false;
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	// ------------------------------------------------------------------ life and death

	@Override
	public void onDeath(ServerPlayer player, DamageSource source) {
		PlayerData data = match.data(player);
		if (out(data)) return;
		abilities.onDeath(player);
		int now = match.runningTicks();
		data.count("deaths", 1);
		Entity direct = source.getEntity();
		Blame trap = blame.remove(data.id);
		boolean byPlayer = direct instanceof ServerPlayer killer && killer != player;
		CompoundTag tag = new CompoundTag();
		tag.putString("victim", data.name);
		if (trap != null && now <= trap.until && (!byPlayer || direct.getUUID().equals(trap.builder)) && !trap.builder.equals(data.id)) {
			PlayerData builder = match.data(trap.builder);
			builder.count("traps", 1);
			tag.putString("builder", builder.name);
			tag.putInt("team", builder.team);
			report.log(now, builder.team, "tnt", "lockout.swap.log.trap", data.name, builder.name);
		} else {
			report.log(now, data.team, "bone", byPlayer ? "lockout.swap.log.killed" : "lockout.swap.log.died", data.name, byPlayer ? match.data((ServerPlayer) direct).name : "");
		}
		if (data.stat("lives") > 0) {
			data.count("lives", -1);
			if (data.stat("lives") == 0) eliminate(data);
		}
		tag.putInt("lives", data.stat("lives"));
		match.effect("swap_death", tag);
		match.markDirty();
	}

	private void eliminate(PlayerData data) {
		data.stats.put("out", match.runningTicks() + 1);
		report.log(match.runningTicks(), data.team, "skeleton_skull", "lockout.swap.log.out", data.name);
	}

	/** Whoever stays away longer than agreed gives up. */
	private void missing() {
		int grace = match.settings.getInt("rejoin_grace") * 60 * 20;
		for (PlayerData data : match.players()) {
			if (data.team == PlayerData.SPECTATOR || out(data)) continue;
			data.offlineTicks = data.online ? 0 : data.offlineTicks + 20;
			if (data.offlineTicks > grace) {
				eliminate(data);
				match.markDirty();
			}
		}
	}

	private List<Team> left() {
		return match.activeTeams().stream().filter(t -> t.members.stream().map(match::data).anyMatch(d -> d != null && !out(d))).toList();
	}

	/** Ends the round as soon as only one team is left. */
	private boolean decided() {
		List<Team> left = left();
		if (left.size() > (alone ? 0 : 1)) return false;
		match.finish(left.isEmpty() ? null : left.getFirst().id);
		return true;
	}

	@Override
	public void timeUp(GameState state) {
		if (!state.isPlaying()) return;
		Comparator<Team> order = Comparator.comparingInt((Team t) -> sum(t, "lives")).thenComparingInt(t -> sum(t, "traps")).thenComparingInt(t -> -sum(t, "deaths"));
		List<Team> ranking = left().stream().sorted(order.reversed()).toList();
		boolean draw = ranking.isEmpty() || ranking.size() > 1 && order.compare(ranking.get(0), ranking.get(1)) == 0;
		match.finish(draw ? null : ranking.getFirst().id);
	}

	private int sum(Team team, String stat) {
		return team.members.stream().map(match::data).filter(d -> d != null).mapToInt(d -> d.stat(stat)).sum();
	}

	@Override
	public GameType gameType(PlayerData data) {
		return out(data) ? GameType.SPECTATOR : GameType.SURVIVAL;
	}

	@Override
	public void apply(ServerPlayer player, PlayerData data) {
		if (!out(data)) {
			abilities.apply(player);
			return;
		}
		// Watching starts next to somebody who is still in.
		if (match.state().isPlaying()) standing().stream().findFirst().ifPresent(p -> player.teleportTo(p.level(), p.getX(), p.getY() + 2, p.getZ(), Set.of(), p.getYRot(), 20, true));
	}

	@Override
	public void remove(ServerPlayer player) {
		abilities.remove(player);
	}

	// ------------------------------------------------------------------ hooks

	@Override
	public void onStat(ServerPlayer player, Stat<?> stat, int amount) {
		if (stat.getType() == Stats.BLOCK_MINED) match.data(player).count(Tracker.isOre(((Block) stat.getValue()).defaultBlockState()) ? "ores" : "mined", amount);
	}

	@Override
	public float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
		abilities.onHit(player, victim, source, amount);
		return amount;
	}

	/** Karma: whoever left this place behind feels part of what it does. */
	@Override
	public void onHurt(ServerPlayer player, DamageSource source, float damage) {
		Blame trap = blame.get(player.getUUID());
		if (damage <= 0 || trap == null || match.runningTicks() > trap.until || !abilities.has(player, "karma")) return;
		ServerPlayer builder = match.server.getPlayerList().getPlayer(trap.builder);
		if (builder != null && builder != player && builder.isAlive() && !out(match.data(builder))) abilities.karma(player, builder, damage);
	}

	@Override
	public void end() {
		abilities.end();
	}

	@Override
	public void onKill(ServerPlayer player, LivingEntity victim, DamageSource source) {
		match.data(player).count("kills", 1);
		abilities.onKill(player, victim);
	}

	@Override
	public void onBlockBroken(ServerPlayer player, BlockPos pos, BlockState state) {
		abilities.onBlockBroken(player, pos, state);
	}

	@Override
	public boolean allowDeath(ServerPlayer player, DamageSource source) {
		return abilities.allowDeath(player);
	}

	@Override
	public float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		return abilities.damageTaken(player, source, amount);
	}

	@Override
	public int experience(ServerPlayer player, int amount) {
		return abilities.experience(player, amount);
	}

	@Override
	public List<ItemStack> drops(ServerPlayer player, BlockState state, BlockPos pos, ItemStack tool, List<ItemStack> drops) {
		return abilities.drops(player, state, pos, tool, drops);
	}

	@Override
	public double visibility(ServerPlayer player, Entity looker) {
		return abilities.visibility(player);
	}

	// ------------------------------------------------------------------ snapshot

	private boolean clockVisible() {
		int left = nextSwap - match.runningTicks();
		return switch (match.settings.get("swap_clock")) {
			case "hidden" -> false;
			case "late" -> left <= WARNING;
			default -> true;
		};
	}

	@Override
	public void write(CompoundTag tag, ServerPlayer viewer, PlayerData data) {
		CompoundTag swap = new CompoundTag();
		if (clockVisible()) swap.putInt("next", nextSwap);
		swap.putInt("interval", interval());
		swap.putInt("swaps", swaps);
		swap.putBoolean("alone", alone);
		swap.putBoolean("out", out(data));
		swap.putBoolean("anchored", data.stat("anchored") == 1);
		swap.putInt("slots", slots());
		ListTag people = new ListTag();
		for (PlayerData p : match.players()) {
			if (p.team == PlayerData.SPECTATOR) continue;
			CompoundTag t = new CompoundTag();
			t.putString("name", p.name);
			t.putInt("team", p.team);
			t.putInt("lives", p.stat("lives"));
			t.putInt("traps", p.stat("traps"));
			t.putBoolean("out", out(p));
			t.putBoolean("me", p == data);
			people.add(t);
		}
		swap.put("players", people);
		List<List<String>> waiting = offers.getOrDefault(data.id, List.of());
		ListTag offer = new ListTag();
		if (!waiting.isEmpty() && !out(data)) waiting.getFirst().forEach(id -> offer.add(StringTag.valueOf(id)));
		swap.put("offer", offer);
		swap.putInt("waiting", waiting.size());
		if (match.state().isPlaying() && (data.team == PlayerData.SPECTATOR || out(data))) swap.put("watch", watch());
		tag.put("swap", swap);
		// Only the own abilities: what the others can do is for those who watch.
		if (data.team != PlayerData.SPECTATOR) {
			CompoundTag all = new CompoundTag();
			all.put(Integer.toString(data.team), out(data) ? new Loadout().save() : loadout(data).save());
			tag.put("loadouts", all);
		}
		if (match.state().isPlaying() && !out(data) && data.team != PlayerData.SPECTATOR) abilities.write(viewer, tag);
		if (match.state() == GameState.FINISHED || match.state() == GameState.CEREMONY) tag.put("result", result());
	}

	/** What everybody still in could choose from, took and has. Never goes to somebody who plays. */
	private ListTag watch() {
		ListTag list = new ListTag();
		for (PlayerData p : match.players()) {
			if (p.team == PlayerData.SPECTATOR || out(p)) continue;
			List<List<String>> waiting = offers.getOrDefault(p.id, List.of());
			List<String> choice = chosen.getOrDefault(p.id, List.of());
			CompoundTag t = new CompoundTag();
			t.putString("name", p.name);
			t.putInt("team", p.team);
			t.putInt("lives", p.stat("lives"));
			t.put("offer", strings(!waiting.isEmpty() ? waiting.getFirst() : choice.isEmpty() ? choice : choice.subList(1, choice.size())));
			if (waiting.isEmpty() && !choice.isEmpty()) t.putString("took", choice.getFirst());
			t.put("has", strings(loadout(p).rewards));
			list.add(t);
		}
		return list;
	}

	private static ListTag strings(List<String> ids) {
		ListTag list = new ListTag();
		ids.forEach(id -> list.add(StringTag.valueOf(id)));
		return list;
	}

	private CompoundTag result() {
		List<PlayerData> ranking = match.players().stream().filter(d -> d.team != PlayerData.SPECTATOR)
				.sorted(Comparator.comparingInt((PlayerData d) -> out(d) ? -d.stat("out") : Integer.MIN_VALUE).thenComparingInt(d -> -d.stat("lives"))
						.thenComparingInt(d -> -d.stat("traps")).thenComparingInt(d -> d.stat("deaths"))).toList();
		ListTag awards = new ListTag();
		Report.award(awards, "trapper", ranking, "traps", 1);
		Report.award(awards, "miner", ranking, "ores", 1);
		Report.award(awards, "gadgeteer", ranking, "abilities", 1);
		if (swaps > 0) ranking.stream().filter(d -> d.stat("deaths") == 0 && d.stat("swaps") > 0).findFirst().ifPresent(d -> Report.award(awards, "untouched", d, d.stat("swaps")));
		return report.write(List.of("traps:tnt", "swaps:ender_pearl", "deaths:bone", "kills:iron_sword", "abilities:nether_star", "ores:raw_gold"), ranking, awards);
	}

	// ------------------------------------------------------------------ storage

	@Override
	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		tag.putInt("next", nextSwap);
		tag.putInt("swaps", swaps);
		tag.putBoolean("alone", alone);
		CompoundTag kits = new CompoundTag();
		loadouts.forEach((id, l) -> kits.put(id.toString(), l.save()));
		tag.put("loadouts", kits);
		CompoundTag open = new CompoundTag();
		offers.forEach((id, list) -> {
			ListTag sets = new ListTag();
			list.forEach(three -> sets.add(StringTag.valueOf(String.join(",", three))));
			open.put(id.toString(), sets);
		});
		tag.put("offers", open);
		CompoundTag choices = new CompoundTag();
		chosen.forEach((id, choice) -> choices.putString(id.toString(), String.join(",", choice)));
		tag.put("chosen", choices);
		CompoundTag pairs = new CompoundTag();
		last.forEach((id, from) -> pairs.putString(id.toString(), from.toString()));
		tag.put("last", pairs);
		tag.put("abilities", abilities.save());
		tag.put("course", report.save());
		return tag;
	}

	@Override
	public void load(CompoundTag tag) {
		nextSwap = Math.max(tag.getIntOr("next", interval()), match.runningTicks() + WARNING + 1);
		swaps = tag.getIntOr("swaps", 0);
		alone = tag.getBooleanOr("alone", false);
		CompoundTag kits = tag.getCompoundOrEmpty("loadouts");
		kits.keySet().forEach(k -> loadouts.put(UUID.fromString(k), Loadout.load(kits.getCompoundOrEmpty(k))));
		CompoundTag open = tag.getCompoundOrEmpty("offers");
		open.keySet().forEach(k -> {
			List<List<String>> sets = new ArrayList<>();
			open.getListOrEmpty(k).forEach(t -> t.asString().filter(s -> !s.isEmpty()).ifPresent(s -> sets.add(List.of(s.split(",")))));
			offers.put(UUID.fromString(k), sets);
		});
		CompoundTag choices = tag.getCompoundOrEmpty("chosen");
		choices.keySet().forEach(k -> chosen.put(UUID.fromString(k), List.of(choices.getStringOr(k, "").split(","))));
		CompoundTag pairs = tag.getCompoundOrEmpty("last");
		pairs.keySet().forEach(k -> last.put(UUID.fromString(k), UUID.fromString(pairs.getStringOr(k, k))));
		abilities.load(tag.getCompoundOrEmpty("abilities"));
		report.load(tag.getListOrEmpty("course"));
	}
}
