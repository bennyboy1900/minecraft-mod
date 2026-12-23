package dev.lockout.game;

import com.google.gson.JsonObject;
import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.core.Auction;
import dev.lockout.core.AuctionPlanner;
import dev.lockout.core.AuctionPlanner.Format;
import dev.lockout.core.AuctionPlanner.Lot;
import dev.lockout.core.BoardGenerator;
import dev.lockout.core.GameState;
import dev.lockout.core.HandicapDef;
import dev.lockout.core.ObjectiveDef;
import dev.lockout.core.RewardDef;
import dev.lockout.core.Scoring;
import dev.lockout.core.Seeds;
import dev.lockout.core.Settings;
import dev.lockout.net.ActionPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/** Classic and Auction LOCKOUT: the board, who owns which field, the show before the round and the result after it. */
public final class LockoutMode extends Mode implements Tracker.Board {
	private static final int NOBODY = -1;
	/** How long the reels turn on the screen before the reward makes its entrance. */
	public static final int REEL_TICKS = 46;

	private static final class Cell {
		ObjectiveDef task;
		int owner = NOBODY;
		String by = "";
		int at;
		/** Replacement tasks that only one team may use for this field. */
		final Map<Integer, ObjectiveDef> jokers = new HashMap<>();
		int reservedBy = NOBODY;
		int reservedUntil;

		Cell(ObjectiveDef task) {
			this.task = task;
		}
	}

	private record Claim(int time, int team, String player, String task) {
	}

	private record Bounty(int cell, int until) {
	}

	private final Settings settings;
	private final boolean withAuction;
	private final List<Cell> board = new ArrayList<>();
	private final List<Integer> revealOrder = new ArrayList<>();
	private final List<Lot> lots = new ArrayList<>();
	private final Map<Integer, Loadout> loadouts = new HashMap<>();
	private final Map<Integer, String> suggestions = new HashMap<>();
	private final Map<Integer, Integer> botLimits = new HashMap<>();
	private final Map<Integer, Bounty> bounties = new HashMap<>();
	private final Map<Integer, Integer> worstDeficit = new HashMap<>();
	private final Set<Integer> teamGiven = new HashSet<>();
	private final Set<Integer> gone = new HashSet<>();
	private final List<Claim> claims = new ArrayList<>();
	private final Tracker tracker;
	private final Abilities abilities;
	private final Handicaps handicaps;
	private final Gadgets gadgets;
	private final Invsee invsee;
	/** Team to the running tick until which its active abilities are jammed. */
	private final Map<Integer, Integer> jammed = new HashMap<>();
	private Map<Integer, List<Tracker.Target>> openCache = new HashMap<>();
	private int lot;
	private Auction auction;
	private boolean finalCall;
	private int soldTo = NOBODY;
	private int soldStep;
	private int pickedReward = -1;
	private int pickedHandicap = -1;
	private int leader = NOBODY;
	private int leadChanges;
	private boolean matchPointShown;

	@Override
	public int roundTicks() {
		return settings.getInt("time_limit") * 60 * 20;
	}

	public LockoutMode(Match match) {
		super(match);
		settings = match.settings;
		withAuction = settings.get("mode").equals("auction");
		tracker = new Tracker(match, this);
		abilities = new Abilities(match, this::loadout);
		handicaps = new Handicaps(match, this::loadout);
		gadgets = new Gadgets(match);
		invsee = new Invsee(match, abilities);
	}

	Gadgets gadgets() {
		return gadgets;
	}

	@Override
	public void end() {
		abilities.end();
		gadgets.clear();
		invsee.clear();
	}

	private Loadout loadout(PlayerData data) {
		return loadout(data.team);
	}

	private Loadout loadout(int team) {
		return loadouts.computeIfAbsent(team, k -> new Loadout());
	}

	// ------------------------------------------------------------------ setting up

	private BoardGenerator.Request request(long seed) {
		Set<String> features = new HashSet<>();
		for (String feature : List.of("nether", "end", "structures")) if (settings.on(feature)) features.add(feature);
		return new BoardGenerator.Request(settings.getInt("board_size"), settings.getInt("time_limit"), settings.get("difficulty"),
				settings.shares(), features, match.activeTeams().size(), seed);
	}

	@Override
	public void begin() {
		long seed = match.roundSeed();
		new BoardGenerator(Lockout.data().objectives.values()).generate(request(seed)).forEach(t -> board.add(new Cell(t)));
		for (int i = 0; i < board.size(); i++) revealOrder.add(i);
		Collections.shuffle(revealOrder, Seeds.random(seed + 1));
		if (withAuction) {
			Set<String> kinds = new HashSet<>();
			for (String kind : List.of("ability", "kit", "item", "strategic")) if (settings.on("reward_" + kind)) kinds.add(kind);
			if (kinds.isEmpty()) kinds.add("ability");
			lots.addAll(new AuctionPlanner(Lockout.data().rewards.values(), Lockout.data().handicaps.values(), Lockout.data().balance())
					.plan(new AuctionPlanner.Request(settings.getInt("auctions"), board.stream().map(c -> c.task).toList(),
							!settings.get("preview").equals("full"), settings.get("reward_strength"),
							Lockout.data().strength("special_chance", settings.get("special_auctions")), settings.on("chaos_handicaps"),
							settings.on("vision_effects"), kinds, match.activeTeams().size(), seed + 2)));
		}
		match.activeTeams().forEach(t -> loadout(t.id));
		match.prepareWorld();
		match.go(GameState.BOARD_GENERATION, 45);
		match.effect("fade_out", new CompoundTag());
	}

	@Override
	public void enter(GameState state) {
		switch (state) {
			case AUCTION_INTRO -> {
				match.sound(Sounds.INTRO, 1, 1);
				match.effect("intro", new CompoundTag());
			}
			case WORLD_PREPARATION -> match.players().forEach(d -> d.startsAt = (int) loadout(d).handicap("start_delay") * 20);
			default -> {
			}
		}
	}

	@Override
	public void timeUp(GameState state) {
		switch (state) {
			case BOARD_GENERATION -> {
				if (lots.isEmpty()) match.go(GameState.BOARD_PREVIEW, 170);
				else match.go(GameState.AUCTION_INTRO, 150);
			}
			case AUCTION_INTRO -> startLot();
			case AUCTION_REVEAL -> startBidding();
			case AUCTION_RESULT -> {
				if (soldTo != NOBODY && pickedReward < 0) pick(choiceFor(soldTo), handicapFor(soldTo));
				else nextLot();
			}
			case LOADOUT_RECAP -> match.go(GameState.BOARD_PREVIEW, settings.get("preview").equals("full") ? 90 : 60 + board.size() * 3);
			case BOARD_PREVIEW -> match.go(GameState.WORLD_PREPARATION, -1);
			case RUNNING, SUDDEN_DEATH -> evaluate(true);
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ auctions

	private Lot current() {
		return lots.get(lot);
	}

	private double strength() {
		double base = Lockout.data().strength("handicap_strength", settings.get("handicap_strength"));
		return current().format() == Format.DOUBLE ? base * 1.4 : base;
	}

	private void startLot() {
		auction = null;
		finalCall = false;
		soldTo = NOBODY;
		pickedReward = -1;
		pickedHandicap = -1;
		suggestions.clear();
		botLimits.clear();
		Format format = current().format();
		match.go(GameState.AUCTION_REVEAL, REEL_TICKS + 90 + (format == Format.FINAL ? 60 : format == Format.NORMAL ? 0 : 30));
	}

	/** The highest step this team may offer, or -1 when it has to sit this lot out. */
	private int maxStep(int team) {
		Loadout own = loadout(team);
		if (own.wins >= settings.maxWins()) return -1;
		if (current().format() == Format.CHOICE || current().format() == Format.WILDCARD) {
			// One valid option is enough, the winner can only pick from those.
			if (validRewards(team).isEmpty()) return -1;
		} else if (validRewards(team).size() < current().rewards().size()) {
			return -1;
		}
		return validHandicaps(team).stream().mapToInt(i -> affordable(team, current().handicaps().get(i))).max().orElse(-1);
	}

	private int affordable(int team, HandicapDef handicap) {
		return handicap.maxStep(loadout(team).handicap(handicap.id()), strength(), settings.getInt("time_limit") * 60);
	}

	private List<Integer> validRewards(int team) {
		Loadout own = loadout(team);
		List<Integer> valid = new ArrayList<>();
		long active = own.defs().stream().filter(r -> r.isAbility() && r.active()).count();
		for (int i = 0; i < current().rewards().size(); i++) {
			RewardDef reward = current().rewards().get(i);
			boolean conflict = reward.conflicts().stream().anyMatch(c -> own.has(c) || own.handicap(c) > 0)
					|| own.defs().stream().anyMatch(r -> r.conflicts().contains(reward.id()));
			boolean tooMany = reward.isAbility() && reward.active() && active >= Lockout.data().balancing.get("max_active_abilities").getAsInt();
			if (!conflict && !tooMany && !own.has(reward.id())) valid.add(i);
		}
		return valid;
	}

	private List<Integer> validHandicaps(int team) {
		List<Integer> valid = new ArrayList<>();
		for (int i = 0; i < current().handicaps().size(); i++) {
			HandicapDef handicap = current().handicaps().get(i);
			if (loadout(team).defs().stream().noneMatch(r -> r.conflicts().contains(handicap.id())) && affordable(team, handicap) >= 0) valid.add(i);
		}
		return valid;
	}

	private void startBidding() {
		Map<Integer, Integer> limits = new TreeMap<>();
		match.activeTeams().forEach(t -> limits.put(t.id, maxStep(t.id)));
		auction = new Auction(limits, settings.getInt("bid_time") * 20, current().format() == Format.SEALED, match.roundSeed() * 31 + lot);
		Random random = Seeds.random(match.roundSeed() * 17 + lot);
		match.activeTeams().stream().filter(t -> t.bot).forEach(t -> botLimits.put(t.id, random.nextInt(8)));
		match.go(GameState.AUCTION_BIDDING, auction.remainingTicks() + 1);
	}

	@Override
	public void tick(GameState state) {
		if (state == GameState.AUCTION_BIDDING) {
			tickAuction();
		} else if (state.isPlaying()) {
			tickRound();
		}
	}

	private void tickAuction() {
		bots();
		int before = auction.leading() == null ? NOBODY : auction.leading().team();
		int remaining = auction.remainingTicks();
		Auction.Bid bid = auction.tick();
		if (bid != null) {
			CompoundTag tag = new CompoundTag();
			tag.putInt("team", bid.team());
			tag.putBoolean("sealed", auction.isSealed());
			match.effect("bid", tag);
			match.sound(Sounds.BID, 0.8F, auction.isSealed() ? 1 : 0.9F + bid.step() * 0.05F);
			if (before != NOBODY && !auction.isSealed()) match.members(before).forEach(p -> match.sound(p, Sounds.OUTBID, 1, 1));
			match.markDirty();
		}
		if (auction.remainingTicks() != remaining - 1) match.markDirty();
		boolean closing = auction.phase() == Auction.Phase.FINAL_CALL;
		if (closing != finalCall) {
			finalCall = closing;
			match.markDirty();
			if (closing) match.sound(Sounds.FINAL_CALL, 0.7F, 1);
		}
		if (closing && auction.remainingTicks() > 0 && auction.remainingTicks() % 20 == 0) match.sound(Sounds.TICK, 0.8F, 1.5F - auction.remainingTicks() / 120F);
		match.mirrorTimer(auction.remainingTicks() + 1);
		if (auction.phase() == Auction.Phase.SOLD || auction.phase() == Auction.Phase.UNSOLD) resolve();
	}

	private void bots() {
		if (match.stateTicks() % 13 != 0) return;
		for (var entry : botLimits.entrySet()) {
			int team = entry.getKey();
			if (Math.floorMod(match.stateTicks() / 13 + team * 7, 3) != 0) continue;
			int next = auction.isSealed() ? entry.getValue() : auction.leading() == null ? 0 : auction.leading().step() + 1;
			if (next <= entry.getValue()) auction.bid(team, next);
			else if (auction.pass(team)) passed(team);
		}
	}

	private void passed(int team) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("team", team);
		match.effect("passed", tag);
		match.sound(Sounds.PASSED, 0.5F, 1);
		match.markDirty();
	}

	private void resolve() {
		Auction.Bid bid = auction.leading();
		if (auction.phase() == Auction.Phase.UNSOLD || bid == null) {
			soldTo = NOBODY;
			match.go(GameState.AUCTION_RESULT, 50);
			match.sound(Sounds.PASSED, 0.8F, 0.8F);
			return;
		}
		soldTo = bid.team();
		soldStep = bid.step();
		boolean choice = current().rewards().size() == 3 || current().handicaps().size() == 2;
		int reveal = auction.isSealed() ? auction.sealedReveal().size() * 18 : 0;
		match.go(GameState.AUCTION_RESULT, 70 + reveal);
		if (!choice) {
			award(0, 0);
		} else if (match.team(soldTo).bot) {
			pick(choiceFor(soldTo), handicapFor(soldTo));
		} else {
			match.setTimer(200);
		}
		match.sound(Sounds.SOLD, 1, 1);
	}

	private int choiceFor(int team) {
		return current().format() == Format.CHOICE ? validRewards(team).getFirst() : 0;
	}

	private int handicapFor(int team) {
		return validHandicaps(team).stream().filter(i -> affordable(team, current().handicaps().get(i)) >= soldStep).findFirst().orElse(0);
	}

	private void pick(int reward, int handicap) {
		award(reward, handicap);
		match.setTimer(70);
		match.sound(Sounds.REVEAL_RARE, 0.8F, 1.1F);
	}

	private void award(int reward, int handicap) {
		pickedReward = reward;
		pickedHandicap = handicap;
		Loadout own = loadout(soldTo);
		if (current().format() == Format.DOUBLE) current().rewards().forEach(r -> own.rewards.add(r.id()));
		else own.rewards.add(current().rewards().get(reward).id());
		if (!current().handicaps().isEmpty()) {
			HandicapDef cost = current().handicaps().get(handicap);
			own.handicaps.merge(cost.id(), cost.value(soldStep, strength()), Double::sum);
		}
		own.wins++;
		match.markDirty();
	}

	private void nextLot() {
		lot++;
		if (lot < lots.size()) {
			startLot();
		} else {
			lot = lots.size() - 1;
			match.go(GameState.LOADOUT_RECAP, 180);
		}
	}

	// ------------------------------------------------------------------ the round

	private void tickRound() {
		abilities.tickWorld();
		gadgets.tick();
		invsee.tick();
		List<ServerPlayer> players = new ArrayList<>(match.playing());
		// Checked in random order, so that nobody is always first when two finish in the same tick.
		Collections.shuffle(players);
		for (ServerPlayer player : players) {
			PlayerData data = match.data(player);
			if (data.respawnWait > 0) {
				if (--data.respawnWait == 0) match.hold(player, false);
				if (data.respawnWait % 20 == 0) match.markDirty();
				continue;
			}
			abilities.tick(player);
			handicaps.tick(player);
			tracker.tick(player);
			if (!match.state().isPlaying()) return;
			if (match.runningTicks() % 40 == 0) {
				match.server.registryAccess();
				player.level().getBiome(player.blockPosition()).unwrapKey().ifPresent(k -> data.biomes.add(k.identifier().getPath()));
			}
		}
		if (match.runningTicks() % 10 == 0 && tracker.takeChanged()) match.markDirty();
		for (int i = 0; i < board.size(); i++) {
			Cell cell = board.get(i);
			if (cell.reservedBy != NOBODY && cell.reservedUntil <= match.runningTicks()) {
				cell.reservedBy = NOBODY;
				boardChanged();
			}
		}
		if (match.runningTicks() % 20 == 0) missingPlayers();
		int left = match.timer();
		if (left == 20 * 60 || left == 20 * 300) announce("lockout.announce.minutes", left / 1200);
	}

	private void announce(String key, int number) {
		CompoundTag tag = new CompoundTag();
		tag.putString("key", key);
		tag.putInt("number", number);
		match.effect("announce", tag);
	}

	/** A team without anyone connected loses its place after the rejoin time. */
	private void missingPlayers() {
		int grace = settings.getInt("rejoin_grace") * 60 * 20;
		for (PlayerData data : match.players()) if (data.team != PlayerData.SPECTATOR) data.offlineTicks = data.online ? 0 : data.offlineTicks + 20;
		List<Team> real = match.activeTeams().stream().filter(t -> !t.bot).toList();
		if (match.online().isEmpty()) return;
		for (Team team : real) {
			boolean out = team.members.stream().map(match::data).allMatch(d -> d == null || d.offlineTicks > grace);
			if (out ? gone.add(team.id) : gone.remove(team.id)) match.markDirty();
		}
		List<Team> left = real.stream().filter(t -> !gone.contains(t.id)).toList();
		if (real.size() > 1 && left.size() == 1) match.finish(left.getFirst().id);
	}

	private void boardChanged() {
		openCache = new HashMap<>();
		match.markDirty();
	}

	@Override
	public List<Tracker.Target> open(int team) {
		return openCache.computeIfAbsent(team, k -> {
			List<Tracker.Target> list = new ArrayList<>();
			// In sudden death only the extra field counts.
			int first = match.state() == GameState.SUDDEN_DEATH ? board.size() - 1 : 0;
			for (int i = first; i < board.size(); i++) {
				Cell cell = board.get(i);
				if (cell.owner != NOBODY || cell.reservedBy != NOBODY && cell.reservedBy != team) continue;
				list.add(new Tracker.Target(i, cell.task));
				if (cell.jokers.containsKey(team)) list.add(new Tracker.Target(i, cell.jokers.get(team)));
			}
			return list;
		});
	}

	@Override
	public void complete(ServerPlayer player, Tracker.Target target) {
		Cell cell = board.get(target.cell());
		int team = match.data(player).team;
		if (cell.owner != NOBODY || !match.isPlaying(player) || cell.reservedBy != NOBODY && cell.reservedBy != team) return;
		for (Team other : match.activeTeams()) {
			if (other.id != team && target.task().goal() > 1 && tracker.value(other.id, target.task()) >= target.task().goal() * 0.7) {
				match.members(other.id).forEach(p -> match.data(p).count("unlucky", 1));
			}
		}
		cell.owner = team;
		cell.by = match.data(player).name;
		cell.at = match.runningTicks();
		claims.add(new Claim(cell.at, team, cell.by, target.task().id()));
		match.data(player).count("fields", 1);
		Bounty bounty = bounties.get(team);
		if (bounty != null && bounty.cell == target.cell()) {
			bounties.remove(team);
			if (bounty.until > match.runningTicks()) payBounty(team);
		}
		boardChanged();
		if (match.state() == GameState.SUDDEN_DEATH) {
			claimEffect(target, team, player, "sudden_death");
			match.finish(team);
			return;
		}
		claimEffect(target, team, player, special(team));
		evaluate(false);
	}

	private void claimEffect(Tracker.Target target, int team, ServerPlayer player, String special) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("cell", target.cell());
		tag.putInt("team", team);
		tag.putString("by", match.data(player).name);
		tag.putString("task", target.task().id());
		tag.putInt("points", value(board.get(target.cell())));
		tag.putString("special", special);
		match.effect("claim", tag);
		for (ServerPlayer p : match.online()) match.sound(p, match.data(p).team == team ? Sounds.CLAIM : Sounds.CLAIM_OTHER, 0.9F, 1);
		if (special.equals("lead")) match.sound(Sounds.LEAD, 0.8F, 1);
		if (special.equals("match_point")) match.sound(Sounds.MATCH_POINT, 1, 1);
		player.level().sendParticles(net.minecraft.core.particles.ParticleTypes.WAX_ON, player.getX(), player.getY() + 1, player.getZ(), 30, 0.6, 0.8, 0.6, 0);
	}

	private int value(Cell cell) {
		return Scoring.fieldValue(cell.task, settings.get("scoring").equals("weighted"));
	}

	private Map<Integer, Integer> scores() {
		Map<Integer, Integer> scores = new TreeMap<>();
		match.activeTeams().stream().filter(t -> !t.bot && !gone.contains(t.id)).forEach(t -> scores.put(t.id, 0));
		for (Cell cell : board) if (cell.owner != NOBODY) scores.computeIfPresent(cell.owner, (k, v) -> v + value(cell));
		return scores;
	}

	private int openValue() {
		return board.stream().filter(c -> c.owner == NOBODY).mapToInt(this::value).sum();
	}

	/** What makes this claim worth more than the usual message. */
	private String special(int team) {
		Map<Integer, Integer> scores = scores();
		int best = scores.values().stream().mapToInt(Integer::intValue).max().orElse(0);
		scores.forEach((t, s) -> worstDeficit.merge(t, best - s, Math::max));
		List<Integer> top = scores.entrySet().stream().filter(e -> e.getValue() == best).map(Map.Entry::getKey).toList();
		boolean newLead = top.size() == 1 && top.getFirst() == team && leader != team;
		if (newLead) {
			if (leader != NOBODY) leadChanges++;
			int old = leader;
			leader = team;
			if (old != NOBODY) return "lead";
		}
		if (claims.size() == 1) return "first";
		int next = board.stream().filter(c -> c.owner == NOBODY).mapToInt(this::value).max().orElse(0);
		if (!matchPointShown && Scoring.matchPoint(scores, openValue(), next)) {
			matchPointShown = true;
			return "match_point";
		}
		long quick = claims.stream().filter(c -> c.team == team && match.runningTicks() - c.time < 20 * 60).count();
		if (quick >= 3) return "streak";
		return board.stream().filter(c -> c.owner == NOBODY).count() == 5 ? "last_five" : "";
	}

	private void evaluate(boolean timeUp) {
		if (match.state() == GameState.SUDDEN_DEATH) {
			if (timeUp) match.finish(null);
			return;
		}
		Scoring.Result result = Scoring.evaluate(scores(), openValue(), timeUp);
		if (!result.over()) return;
		if (result.tie() && settings.on("sudden_death")) suddenDeath();
		else match.finish(result.winner());
	}

	private void suddenDeath() {
		List<ObjectiveDef> tasks = new ArrayList<>(board.stream().map(c -> c.task).toList());
		// A medium task that nobody could prepare for.
		ObjectiveDef pattern = Lockout.data().objectives.values().stream().filter(o -> o.difficulty() == 2).findFirst().orElseThrow();
		tasks.add(pattern);
		ObjectiveDef extra = new BoardGenerator(Lockout.data().objectives.values()).replacement(tasks, tasks.size() - 1, request(match.roundSeed() + 99));
		if (extra == null) {
			match.finish(null);
			return;
		}
		board.add(new Cell(extra));
		match.go(GameState.SUDDEN_DEATH, 20 * 60 * 10);
		boardChanged();
		match.effect("sudden_death", new CompoundTag());
		match.sound(Sounds.MATCH_POINT, 1, 0.8F);
	}

	// ------------------------------------------------------------------ players

	@Override
	public void apply(ServerPlayer player, PlayerData data) {
		boolean first = data.stat("given") == 0;
		abilities.apply(player);
		handicaps.apply(player, first);
		if (first) {
			data.stats.put("given", 1);
			boolean firstOfTeam = teamGiven.add(data.team);
			loadout(data).defs().forEach(r -> abilities.give(player, r, firstOfTeam));
		}
		if (data.respawnWait > 0) match.hold(player, true);
	}

	@Override
	public void remove(ServerPlayer player) {
		abilities.remove(player);
		handicaps.remove(player);
	}

	@Override
	public void onDeath(ServerPlayer player, DamageSource source) {
		PlayerData data = match.data(player);
		data.count("deaths", 1);
		abilities.onDeath(player);
		data.respawnWait = (int) (loadout(data).handicap("death_penalty") * 20);
		tracker.onDeath(player, source);
		tracker.onRespawn(player);
	}

	@Override
	public boolean onAction(ServerPlayer player, PlayerData data, ActionPayload action) {
		switch (action.action()) {
			case "bid" -> bid(player, data, action.value());
			case "pass" -> {
				if (match.state() != GameState.AUCTION_BIDDING || data.team < 0 || !match.isCaptain(player)) return true;
				if (auction.pass(data.team)) passed(data.team);
				else match.deny(player, "lockout.error.cannot_pass");
			}
			case "choose" -> choose(player, data, action.value());
			case "skip" -> {
				boolean skippable = List.of(GameState.AUCTION_INTRO, GameState.AUCTION_REVEAL, GameState.LOADOUT_RECAP, GameState.BOARD_PREVIEW).contains(match.state());
				if (match.isHost(player) && skippable && match.timer() > 5) match.setTimer(1);
			}
			case "ability" -> {
				if (match.isPlaying(player) && data.respawnWait == 0 && player.isAlive()) ability(player, data, action.target(), action.value());
			}
			case "invsee" -> {
				if (action.target().isEmpty()) invsee.close(player);
				else if (match.isPlaying(player) && data.respawnWait == 0 && player.isAlive()) pry(player, data, action.target());
				return false;
			}
			case "moved" -> {
				if (match.isPlaying(player)) abilities.onMoved(player, action.target());
				return false;
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	private void bid(ServerPlayer player, PlayerData data, int step) {
		if (match.state() != GameState.AUCTION_BIDDING || data.team < 0) return;
		if (!match.isCaptain(player)) {
			if (step < 0 || step > 8) return;
			suggestions.put(data.team, data.name + ": " + (step + 1));
			CompoundTag tag = new CompoundTag();
			tag.putString("name", data.name);
			tag.putInt("step", step);
			match.members(data.team).forEach(p -> match.effect(p, "suggest", tag));
			return;
		}
		Auction.Refusal refusal = auction.bid(data.team, step);
		if (refusal != Auction.Refusal.NONE) match.deny(player, "lockout.refusal." + refusal.name().toLowerCase(Locale.ROOT));
	}

	private void choose(ServerPlayer player, PlayerData data, int index) {
		if (match.state() != GameState.AUCTION_RESULT || data.team != soldTo || pickedReward >= 0 || !match.isCaptain(player)) return;
		if (current().format() == Format.CHOICE) {
			if (validRewards(soldTo).contains(index)) pick(index, handicapFor(soldTo));
			else match.deny(player, "lockout.refusal.not_allowed");
		} else if (index >= 0 && index < current().handicaps().size()) {
			if (affordable(soldTo, current().handicaps().get(index)) >= soldStep) pick(0, index);
			else match.deny(player, "lockout.refusal.not_allowed");
		}
	}

	// ------------------------------------------------------------------ strategic rewards

	private void ability(ServerPlayer player, PlayerData data, String id, int index) {
		RewardDef def = Lockout.data().rewards.get(id);
		if (def == null || !def.active() || !loadout(data).has(id)) return;
		if (def.isAbility()) {
			if (jammed.getOrDefault(data.team, 0) > match.runningTicks()) {
				match.deny(player, "lockout.error.jammed");
				return;
			}
			if (id.equals(Invsee.ID)) invsee.ask(player, def);
			else abilities.use(player, def);
			return;
		}
		Cell cell = index >= 0 && index < board.size() ? board.get(index) : null;
		if (id.equals("insider")) {
			insider(player, def);
			return;
		}
		if (id.equals("jammer")) {
			jam(player, def);
			return;
		}
		if (id.equals("switcheroo")) {
			trade(player, def);
			return;
		}
		if (cell == null || cell.owner != NOBODY || match.state() == GameState.SUDDEN_DEATH) {
			match.deny(player, "lockout.error.pick_open");
			return;
		}
		switch (id) {
			case "compass" -> compass(player, def, cell.task);
			case "reservation" -> {
				if (cell.reservedBy != NOBODY || !abilities.spendForTeam(player, def)) return;
				cell.reservedBy = data.team;
				cell.reservedUntil = match.runningTicks() + (int) def.param("duration", 45) * 20;
				strategicEffect("reserved", index, data.team, cell.task);
			}
			case "reroll" -> {
				ObjectiveDef fresh = replacement(index);
				if (fresh == null || !abilities.spendForTeam(player, def)) return;
				tracker.forget(cell.task);
				cell.task = fresh;
				strategicEffect("reroll", index, data.team, fresh);
			}
			case "joker" -> {
				ObjectiveDef other = replacement(index);
				if (other == null || !abilities.spendForTeam(player, def)) return;
				cell.jokers.put(data.team, other);
				strategicEffect("joker", index, data.team, other);
			}
			case "bounty" -> {
				if (!abilities.spendForTeam(player, def)) return;
				bounties.put(data.team, new Bounty(index, match.runningTicks() + (int) def.param("duration", 180) * 20));
				strategicEffect("bounty", index, data.team, cell.task);
			}
			default -> {
				return;
			}
		}
		boardChanged();
	}

	private void pry(ServerPlayer player, PlayerData data, String target) {
		if (!loadout(data).has(Invsee.ID)) return;
		if (jammed.getOrDefault(data.team, 0) > match.runningTicks()) {
			match.deny(player, "lockout.error.jammed");
			invsee.refuse(player);
			return;
		}
		invsee.open(player, target);
	}

	/** For a while nobody else can use an active ability. */
	private void jam(ServerPlayer player, RewardDef def) {
		int team = match.data(player).team;
		List<Team> others = match.activeTeams().stream().filter(t -> t.id != team).toList();
		if (others.isEmpty()) {
			match.deny(player, "lockout.error.no_opponent");
			return;
		}
		if (!abilities.spendForTeam(player, def)) return;
		int seconds = (int) def.param("duration", 30);
		others.forEach(t -> jammed.put(t.id, match.runningTicks() + seconds * 20));
		CompoundTag tag = new CompoundTag();
		tag.putString("what", "jammer");
		tag.putInt("team", team);
		tag.putInt("number", seconds);
		match.effect("trick", tag);
		match.sound(Sounds.REVEAL, 0.8F, 0.6F);
		match.markDirty();
	}

	/** Two players from different teams find themselves in each other's place. */
	private void trade(ServerPlayer player, RewardDef def) {
		int team = match.data(player).team;
		List<ServerPlayer> others = match.playing().stream().filter(p -> match.data(p).team != team && match.data(p).respawnWait == 0).toList();
		if (others.isEmpty()) {
			match.deny(player, "lockout.error.no_opponent");
			return;
		}
		if (!abilities.spendForTeam(player, def)) return;
		ServerPlayer other = others.get(player.getRandom().nextInt(others.size()));
		ServerLevel here = player.level();
		ServerLevel there = other.level();
		var from = player.position();
		var to = other.position();
		float[] turn = {player.getYRot(), player.getXRot(), other.getYRot(), other.getXRot()};
		for (ServerPlayer p : List.of(player, other)) {
			p.closeContainer();
			if (p.isSleeping()) p.stopSleepInBed(true, true);
			p.stopRiding();
			p.stopFallFlying();
			p.level().sendParticles(net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY() + 1, p.getZ(), 80, 0.3, 0.7, 0.3, 0.1);
		}
		player.teleportTo(there, to.x, to.y, to.z, Set.of(), turn[2], turn[3], true);
		other.teleportTo(here, from.x, from.y, from.z, Set.of(), turn[0], turn[1], true);
		for (ServerPlayer p : List.of(player, other)) {
			p.fallDistance = 0;
			tracker.onRespawn(p);
			// It is a prank and not an execution.
			p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 120, 2));
			p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 200));
			p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 120));
			CompoundTag tag = new CompoundTag();
			tag.putString("what", "switcheroo");
			tag.putInt("team", team);
			tag.putString("name", match.data(p == player ? other : player).name);
			match.effect(p, "trick", tag);
			match.sound(p, Sounds.SWAP, 1, 1);
		}
		match.markDirty();
	}

	private ObjectiveDef replacement(int index) {
		List<ObjectiveDef> tasks = new ArrayList<>(board.stream().map(c -> c.task).toList());
		board.forEach(c -> c.jokers.values().forEach(tasks::add));
		return new BoardGenerator(Lockout.data().objectives.values()).replacement(tasks, index, request(match.roundSeed() + match.runningTicks()));
	}

	private void strategicEffect(String what, int index, int team, ObjectiveDef task) {
		CompoundTag tag = new CompoundTag();
		tag.putString("what", what);
		tag.putInt("cell", index);
		tag.putInt("team", team);
		tag.putString("task", task.id());
		// Only a reroll or a reservation is everybody's business.
		boolean everyone = what.equals("reroll") || what.equals("reserved");
		for (ServerPlayer p : everyone ? match.online() : match.members(team)) match.effect(p, "strategic", tag);
		(everyone ? match.online() : match.members(team)).forEach(p -> match.sound(p, Sounds.REVEAL, 0.6F, 1.2F));
	}

	private void payBounty(int team) {
		boolean shortened = handicaps.shorten(team, 60);
		for (ServerPlayer player : match.members(team)) {
			if (!shortened) player.addEffect(new MobEffectInstance(MobEffects.SPEED, 20 * 60, 1));
			player.sendOverlayMessage(Component.translatable(shortened ? "lockout.bounty.shortened" : "lockout.bounty.speed").withColor(0xFFC83D));
		}
	}

	/** Nearest place that fits a biome or structure task, or null when the task is about something else. */
	private BlockPos locate(ServerPlayer player, ObjectiveDef task, int radius) {
		ServerLevel level = player.level();
		JsonObject trigger = task.trigger();
		String type = trigger.get("type").getAsString();
		if (type.equals("biome")) {
			List<String> wanted = new ArrayList<>();
			trigger.getAsJsonArray("biomes").forEach(e -> wanted.add(e.getAsString()));
			var found = level.findClosestBiome3d(h -> wanted.stream().anyMatch(id -> matches(h, id, Registries.BIOME)), player.blockPosition(), radius * 16, 64, 64);
			return found == null ? null : found.getFirst();
		}
		if (!type.equals("structure")) return null;
		List<Holder<net.minecraft.world.level.levelgen.structure.Structure>> holders = new ArrayList<>();
		level.registryAccess().lookupOrThrow(Registries.STRUCTURE).listElements().forEach(h -> {
			for (var e : trigger.getAsJsonArray("structures")) if (matches(h, e.getAsString(), Registries.STRUCTURE)) holders.add(h);
		});
		if (holders.isEmpty()) return null;
		var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(holders), player.blockPosition(), radius, false);
		return found == null ? null : found.getFirst();
	}

	private static <T> boolean matches(Holder<T> holder, String id, net.minecraft.resources.ResourceKey<net.minecraft.core.Registry<T>> registry) {
		if (id.equals("#any")) return true;
		if (id.startsWith("#")) return holder.is(TagKey.create(registry, Identifier.parse(id.substring(1))));
		return holder.is(Identifier.parse(id));
	}

	private void compass(ServerPlayer player, RewardDef def, ObjectiveDef task) {
		BlockPos goal = locate(player, task, 48);
		if (goal == null) {
			match.deny(player, "lockout.error.nothing_to_find");
			return;
		}
		if (!abilities.spendForTeam(player, def)) return;
		// Off by up to an eighth of the way, because the compass must not give away coordinates.
		double distance = Math.sqrt(goal.distToCenterSqr(player.getX(), goal.getY(), player.getZ()));
		CompoundTag tag = new CompoundTag();
		tag.putDouble("x", goal.getX() + (player.getRandom().nextDouble() - 0.5) * distance * 0.25);
		tag.putDouble("z", goal.getZ() + (player.getRandom().nextDouble() - 0.5) * distance * 0.25);
		tag.putInt("ticks", (int) def.param("duration", 60) * 20);
		tag.putString("task", task.id());
		match.members(match.data(player).team).forEach(p -> match.effect(p, "compass", tag));
	}

	private void insider(ServerPlayer player, RewardDef def) {
		List<ObjectiveDef> options = new ArrayList<>(open(match.data(player).team).stream().map(Tracker.Target::task)
				.filter(t -> List.of("biome", "structure").contains(t.trigger().get("type").getAsString())).toList());
		Collections.shuffle(options);
		for (ObjectiveDef task : options.subList(0, Math.min(3, options.size()))) {
			BlockPos goal = locate(player, task, 32);
			if (goal == null) continue;
			if (!abilities.spendForTeam(player, def)) return;
			double dx = goal.getX() - player.getX();
			double dz = goal.getZ() - player.getZ();
			String[] names = {"south", "southwest", "west", "northwest", "north", "northeast", "east", "southeast"};
			int sector = Math.floorMod(Math.round((float) (Math.toDegrees(Math.atan2(-dx, dz)) / 45)), 8);
			int about = Math.max(50, (int) (Math.round(Math.hypot(dx, dz) / 50) * 50));
			for (ServerPlayer p : match.members(match.data(player).team)) {
				p.sendSystemMessage(Component.translatable("lockout.insider", ObjectiveText.title(task), about, Component.translatable("lockout.direction." + names[sector])).withColor(0xFFC83D));
			}
			return;
		}
		match.deny(player, "lockout.error.nothing_to_find");
	}

	// ------------------------------------------------------------------ hooks

	@Override
	public void onStat(ServerPlayer player, Stat<?> stat, int amount) {
		PlayerData data = match.data(player);
		if (stat.getType() == Stats.CUSTOM) {
			if (((Identifier) stat.getValue()).getPath().endsWith("_one_cm")) data.count("distance", amount);
		} else if (stat.getType() == Stats.BLOCK_MINED) {
			data.count("mined", amount);
			if (Tracker.isOre(((Block) stat.getValue()).defaultBlockState())) data.count("ores", amount);
		} else if (stat.getType() == Stats.ITEM_USED && stat.getValue() instanceof BlockItem item) {
			handicaps.onPlaced(player, item);
		}
		tracker.onStat(player, stat, amount);
	}

	@Override
	public void onKill(ServerPlayer player, LivingEntity victim, DamageSource source) {
		if (victim.entityTags().contains("lockout_decor")) return;
		match.data(player).count("kills", 1);
		abilities.onKill(player, victim);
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

	@Override
	public void onBlockBroken(ServerPlayer player, BlockPos pos, BlockState state) {
		abilities.onBlockBroken(player, pos, state);
		gadgets.onBlockBroken(player, state);
	}

	@Override
	public boolean allowDeath(ServerPlayer player, DamageSource source) {
		return abilities.allowDeath(player);
	}

	@Override
	public float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		if (match.data(player).respawnWait > 0) return 0;
		return handicaps.damageTaken(player, gadgets.damageTaken(player, source, abilities.damageTaken(player, source, amount)));
	}

	@Override
	public float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
		abilities.onHit(player, victim, source, amount);
		return handicaps.damageDealt(player, source.getDirectEntity() == player, amount);
	}

	@Override
	public float exhaustion(ServerPlayer player, float amount) {
		return handicaps.exhaustion(player, amount);
	}

	@Override
	public float naturalHealing(ServerPlayer player, float amount) {
		return handicaps.healing(player, amount);
	}

	@Override
	public int experience(ServerPlayer player, int amount) {
		return handicaps.experience(player, abilities.experience(player, amount));
	}

	@Override
	public int durability(ServerPlayer player, ItemStack stack, int amount) {
		return handicaps.durability(player, amount);
	}

	@Override
	public List<ItemStack> drops(ServerPlayer player, BlockState state, BlockPos pos, ItemStack tool, List<ItemStack> drops) {
		return handicaps.drops(player, state, abilities.drops(player, state, pos, tool, drops));
	}

	@Override
	public double visibility(ServerPlayer player, Entity looker) {
		return abilities.visibility(player);
	}

	@Override
	public boolean allowUse(ServerPlayer player, ItemStack stack, BlockState block) {
		return handicaps.allowUse(player, stack, block);
	}

	@Override
	public float lungs(ServerPlayer player) {
		return handicaps.lungs(player);
	}

	// ------------------------------------------------------------------ snapshot

	/** Whether the board may already show this field. */
	private boolean visible(int cell) {
		GameState state = match.state();
		if (!state.isAuction() && state != GameState.LOADOUT_RECAP && state != GameState.BOARD_GENERATION) return true;
		return switch (settings.get("preview")) {
			case "full" -> true;
			case "hidden" -> false;
			case "partial" -> revealOrder.indexOf(cell) < board.size() / 2;
			default -> revealOrder.indexOf(cell) < board.size() * lot / Math.max(1, lots.size());
		};
	}

	@Override
	public void write(CompoundTag tag, ServerPlayer viewer, PlayerData data) {
		ListTag cells = new ListTag();
		for (int i = 0; i < board.size(); i++) {
			Cell cell = board.get(i);
			CompoundTag c = new CompoundTag();
			if (visible(i)) {
				c.putString("id", cell.task.id());
				int progress = data.team < 0 ? 0 : tracker.value(data.team, cell.task);
				if (progress > 0) c.putInt("progress", progress);
				ObjectiveDef joker = cell.jokers.get(data.team);
				if (joker != null) {
					c.putString("joker", joker.id());
					c.putInt("jokerProgress", tracker.value(data.team, joker));
				}
			}
			if (cell.owner != NOBODY) {
				c.putInt("owner", cell.owner);
				c.putString("by", cell.by);
			}
			if (cell.reservedBy != NOBODY) {
				c.putInt("reserved", cell.reservedBy);
				c.putInt("reservedUntil", cell.reservedUntil);
			}
			cells.add(c);
		}
		tag.put("board", cells);
		CompoundTag points = new CompoundTag();
		scores().forEach((t, s) -> points.putInt(Integer.toString(t), s));
		tag.put("scores", points);
		if (bounties.containsKey(data.team)) {
			tag.putInt("bountyCell", bounties.get(data.team).cell);
			tag.putInt("bountyUntil", bounties.get(data.team).until);
		}
		CompoundTag all = new CompoundTag();
		loadouts.forEach((team, loadout) -> all.put(Integer.toString(team), loadout.save()));
		tag.put("loadouts", all);
		if (match.state().isPlaying() || match.state() == GameState.COUNTDOWN) {
			abilities.write(viewer, tag);
			handicaps.write(viewer, tag);
			tag.putInt("wait", data.respawnWait);
			tag.putInt("jammed", jammed.getOrDefault(data.team, 0));
		}
		if (match.state().isAuction()) tag.put("auction", writeAuction(data));
		if (match.state() == GameState.FINISHED || match.state() == GameState.CEREMONY) tag.put("result", writeResult());
	}

	private CompoundTag writeAuction(PlayerData viewer) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("index", lot);
		tag.putInt("total", lots.size());
		if (match.state() == GameState.AUCTION_INTRO) return tag;
		Lot lot = current();
		boolean secret = lot.format() == Format.MYSTERY && pickedReward < 0;
		tag.putString("format", lot.format().name().toLowerCase(Locale.ROOT));
		ListTag rewards = new ListTag();
		for (RewardDef reward : lot.rewards()) {
			CompoundTag r = new CompoundTag();
			if (!secret) r.putString("id", reward.id());
			r.putString("kind", reward.kind());
			r.putString("rarity", reward.rarity());
			rewards.add(r);
		}
		tag.put("rewards", rewards);
		ListTag costs = new ListTag();
		for (HandicapDef handicap : lot.handicaps()) {
			CompoundTag h = new CompoundTag();
			h.putString("id", handicap.id());
			ListTag steps = new ListTag();
			for (int i = 0; i < 9; i++) steps.add(net.minecraft.nbt.DoubleTag.valueOf(handicap.value(i, strength())));
			h.put("steps", steps);
			h.putDouble("already", viewer.team < 0 ? 0 : loadout(viewer.team).handicap(handicap.id()));
			costs.add(h);
		}
		tag.put("handicaps", costs);
		if (auction != null) {
			tag.putBoolean("final", finalCall);
			tag.putBoolean("sealed", auction.isSealed());
			if (auction.leading() != null) {
				tag.putInt("leader", auction.leading().team());
				tag.putInt("step", auction.leading().step());
			}
			tag.putInt("maxStep", viewer.team < 0 ? -1 : auction.maxStep(viewer.team));
			tag.putIntArray("passed", auction.teams().stream().filter(auction::hasPassed).mapToInt(Integer::intValue).toArray());
			tag.putIntArray("hasSealed", auction.teams().stream().filter(auction::hasSealed).mapToInt(Integer::intValue).toArray());
		}
		if (suggestions.containsKey(viewer.team)) tag.putString("suggestion", suggestions.get(viewer.team));
		if (match.state() == GameState.AUCTION_RESULT) {
			tag.putBoolean("done", true);
			if (soldTo != NOBODY) {
				tag.putInt("soldTo", soldTo);
				tag.putInt("soldStep", soldStep);
				tag.putInt("picked", pickedReward);
				tag.putInt("pickedHandicap", pickedHandicap);
				if (pickedReward < 0 && soldTo == viewer.team) tag.putIntArray("valid", (lot.format() == Format.CHOICE ? validRewards(soldTo) : validHandicaps(soldTo)).stream().mapToInt(Integer::intValue).toArray());
			}
			if (auction != null && auction.isSealed()) {
				ListTag bids = new ListTag();
				for (Auction.Bid bid : auction.sealedReveal()) {
					CompoundTag b = new CompoundTag();
					b.putInt("team", bid.team());
					b.putInt("step", bid.step());
					bids.add(b);
				}
				tag.put("sealedBids", bids);
			}
		}
		return tag;
	}

	private CompoundTag writeResult() {
		CompoundTag tag = new CompoundTag();
		ListTag people = new ListTag();
		for (PlayerData p : match.players()) {
			if (p.team == PlayerData.SPECTATOR) continue;
			CompoundTag t = new CompoundTag();
			t.putString("name", p.name);
			t.putInt("team", p.team);
			for (String stat : List.of("fields", "distance", "mined", "ores", "kills", "deaths", "abilities")) t.putInt(stat, p.stat(stat));
			t.putInt("biomes", p.biomes.size());
			people.add(t);
		}
		tag.put("players", people);
		ListTag log = new ListTag();
		for (Claim claim : claims) {
			CompoundTag c = new CompoundTag();
			c.putInt("time", claim.time);
			c.putInt("team", claim.team);
			c.putString("player", claim.player);
			c.putString("task", claim.task);
			log.add(c);
		}
		tag.put("claims", log);
		tag.putInt("leadChanges", leadChanges);
		tag.put("awards", awards());
		return tag;
	}

	private ListTag awards() {
		ListTag list = new ListTag();
		List<PlayerData> all = match.players().stream().filter(p -> p.team != PlayerData.SPECTATOR).toList();
		int auctions = loadouts.values().stream().mapToInt(l -> l.wins).max().orElse(0);
		if (auctions > 0) {
			loadouts.entrySet().stream().filter(e -> e.getValue().wins == auctions && !match.team(e.getKey()).bot).findFirst()
					.ifPresent(e -> award(list, "gambler", match.team(e.getKey()).members.stream().map(match::data).filter(java.util.Objects::nonNull).findFirst().map(d -> d.name).orElse("?"), e.getKey(), auctions));
		}
		if (!claims.isEmpty()) award(list, "speedrunner", claims.getFirst().player, claims.getFirst().team, claims.getFirst().time / 20);
		best(list, all, "explorer", p -> p.biomes.size(), 2);
		best(list, all, "miner", p -> p.stat("ores"), 1);
		best(list, all, "unlucky", p -> p.stat("unlucky"), 1);
		Map<Integer, Integer> scores = scores();
		int top = scores.values().stream().mapToInt(Integer::intValue).max().orElse(0);
		scores.entrySet().stream().map(e -> Map.entry(e.getKey(), worstDeficit.getOrDefault(e.getKey(), 0) - (top - e.getValue())))
				.filter(e -> e.getValue() >= 2).max(Map.Entry.comparingByValue())
				.ifPresent(e -> award(list, "comeback", match.team(e.getKey()).members.stream().map(match::data).filter(java.util.Objects::nonNull).findFirst().map(d -> d.name).orElse("?"), e.getKey(), e.getValue()));
		all.stream().filter(p -> p.stat("deaths") == 0 && loadout(p).handicap("max_health") > 0)
				.max(java.util.Comparator.comparingDouble(p -> loadout(p).handicap("max_health")))
				.ifPresent(p -> award(list, "survivor", p.name, p.team, (int) (10 - loadout(p).handicap("max_health"))));
		return list;
	}

	private static void best(ListTag list, List<PlayerData> all, String id, java.util.function.ToIntFunction<PlayerData> value, int atLeast) {
		all.stream().max(java.util.Comparator.comparingInt(value)).filter(p -> value.applyAsInt(p) >= atLeast)
				.ifPresent(p -> award(list, id, p.name, p.team, value.applyAsInt(p)));
	}

	private static void award(ListTag list, String id, String name, int team, int value) {
		CompoundTag tag = new CompoundTag();
		tag.putString("id", id);
		tag.putString("name", name);
		tag.putInt("team", team);
		tag.putInt("value", value);
		list.add(tag);
	}

	// ------------------------------------------------------------------ persistence

	@Override
	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		ListTag cells = new ListTag();
		for (Cell cell : board) {
			CompoundTag c = new CompoundTag();
			c.putString("id", cell.task.id());
			c.putInt("owner", cell.owner);
			c.putString("by", cell.by);
			c.putInt("at", cell.at);
			c.putInt("reserved", cell.reservedBy);
			c.putInt("reservedUntil", cell.reservedUntil);
			CompoundTag jokers = new CompoundTag();
			cell.jokers.forEach((team, task) -> jokers.putString(Integer.toString(team), task.id()));
			c.put("jokers", jokers);
			cells.add(c);
		}
		tag.put("board", cells);
		tag.putIntArray("order", revealOrder.stream().mapToInt(Integer::intValue).toArray());
		ListTag lotList = new ListTag();
		for (Lot l : lots) {
			CompoundTag t = new CompoundTag();
			t.putString("format", l.format().name());
			t.put("rewards", strings(l.rewards().stream().map(RewardDef::id).toList()));
			t.put("handicaps", strings(l.handicaps().stream().map(HandicapDef::id).toList()));
			lotList.add(t);
		}
		tag.put("lots", lotList);
		tag.putInt("lot", lot);
		CompoundTag all = new CompoundTag();
		loadouts.forEach((team, loadout) -> all.put(Integer.toString(team), loadout.save()));
		tag.put("loadouts", all);
		ListTag log = new ListTag();
		claims.forEach(c -> log.add(StringTag.valueOf(c.time + "|" + c.team + "|" + c.task + "|" + c.player)));
		tag.put("claims", log);
		tag.put("tracker", tracker.save());
		tag.put("abilities", abilities.save());
		tag.putIntArray("teamGiven", teamGiven.stream().mapToInt(Integer::intValue).toArray());
		tag.putInt("leader", leader);
		tag.putInt("leadChanges", leadChanges);
		CompoundTag deficits = new CompoundTag();
		worstDeficit.forEach((team, d) -> deficits.putInt(Integer.toString(team), d));
		tag.put("deficits", deficits);
		CompoundTag open = new CompoundTag();
		bounties.forEach((team, b) -> open.putIntArray(Integer.toString(team), new int[] {b.cell, b.until}));
		tag.put("bounties", open);
		return tag;
	}

	private static ListTag strings(List<String> values) {
		ListTag list = new ListTag();
		values.forEach(v -> list.add(StringTag.valueOf(v)));
		return list;
	}

	private static List<String> strings(ListTag list) {
		return list.stream().map(Tag::asString).flatMap(java.util.Optional::stream).toList();
	}

	@Override
	public void load(CompoundTag tag) {
		var data = Lockout.data();
		tag.getListOrEmpty("board").forEach(e -> {
			CompoundTag c = (CompoundTag) e;
			Cell cell = new Cell(data.objectives.get(c.getStringOr("id", "")));
			cell.owner = c.getIntOr("owner", NOBODY);
			cell.by = c.getStringOr("by", "");
			cell.at = c.getIntOr("at", 0);
			cell.reservedBy = c.getIntOr("reserved", NOBODY);
			cell.reservedUntil = c.getIntOr("reservedUntil", 0);
			CompoundTag jokers = c.getCompoundOrEmpty("jokers");
			jokers.keySet().forEach(k -> cell.jokers.put(Integer.parseInt(k), data.objectives.get(jokers.getStringOr(k, ""))));
			board.add(cell);
		});
		if (board.stream().anyMatch(c -> c.task == null)) throw new IllegalStateException("The saved board contains tasks that no longer exist");
		for (int i : tag.getIntArray("order").orElse(new int[0])) revealOrder.add(i);
		tag.getListOrEmpty("lots").forEach(e -> {
			CompoundTag t = (CompoundTag) e;
			lots.add(new Lot(Format.valueOf(t.getStringOr("format", "NORMAL")), strings(t.getListOrEmpty("rewards")).stream().map(data.rewards::get).toList(),
					strings(t.getListOrEmpty("handicaps")).stream().map(data.handicaps::get).toList()));
		});
		lot = tag.getIntOr("lot", 0);
		CompoundTag all = tag.getCompoundOrEmpty("loadouts");
		all.keySet().forEach(k -> loadouts.put(Integer.parseInt(k), Loadout.load(all.getCompoundOrEmpty(k))));
		for (String line : strings(tag.getListOrEmpty("claims"))) {
			String[] parts = line.split("\\|", 4);
			claims.add(new Claim(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), parts[3], parts[2]));
		}
		tracker.load(tag.getCompoundOrEmpty("tracker"));
		abilities.load(tag.getCompoundOrEmpty("abilities"));
		for (int team : tag.getIntArray("teamGiven").orElse(new int[0])) teamGiven.add(team);
		leader = tag.getIntOr("leader", NOBODY);
		leadChanges = tag.getIntOr("leadChanges", 0);
		CompoundTag deficits = tag.getCompoundOrEmpty("deficits");
		deficits.keySet().forEach(k -> worstDeficit.put(Integer.parseInt(k), deficits.getIntOr(k, 0)));
		CompoundTag open = tag.getCompoundOrEmpty("bounties");
		open.keySet().forEach(k -> open.getIntArray(k).ifPresent(b -> bounties.put(Integer.parseInt(k), new Bounty(b[0], b[1]))));
		// Bids are not worth saving. A lot that was cut off simply starts again, a finished one moves on.
		if (match.state() == GameState.AUCTION_BIDDING) match.rewind(GameState.AUCTION_REVEAL, REEL_TICKS + 90);
		if (match.state() == GameState.AUCTION_RESULT) match.setTimer(1);
	}

	// ------------------------------------------------------------------ for the test commands

	/** Puts a certain lot on the table right away. */
	boolean testLot(String reward, String handicap) {
		if (match.state() != GameState.AUCTION_REVEAL && match.state() != GameState.AUCTION_INTRO) return false;
		lots.set(lot, new Lot(Format.NORMAL, List.of(Lockout.data().rewards.get(reward)), List.of(Lockout.data().handicaps.get(handicap))));
		if (match.state() == GameState.AUCTION_REVEAL) match.rewind(GameState.AUCTION_REVEAL, REEL_TICKS + 90);
		match.setTimer(REEL_TICKS + 90);
		return true;
	}

	boolean testFormat(String format) {
		if (match.state() != GameState.AUCTION_INTRO && match.state() != GameState.AUCTION_REVEAL) return false;
		Format wanted = Format.valueOf(format.toUpperCase(Locale.ROOT));
		List<RewardDef> rewards = new ArrayList<>(Lockout.data().rewards.values().stream().filter(RewardDef::isAbility).toList());
		Collections.shuffle(rewards);
		List<HandicapDef> costs = new ArrayList<>(Lockout.data().handicaps.values().stream().filter(h -> !h.chaos()).toList());
		Collections.shuffle(costs);
		lots.set(lot, new Lot(wanted, rewards.subList(0, wanted == Format.CHOICE ? 3 : wanted == Format.DOUBLE ? 2 : 1), costs.subList(0, wanted == Format.WILDCARD ? 2 : 1)));
		return true;
	}

	void testReward(ServerPlayer player, String reward) {
		RewardDef def = Lockout.data().rewards.get(reward);
		Loadout own = loadout(match.data(player));
		if (!own.has(reward)) own.rewards.add(reward);
		match.data(player).stats.keySet().removeIf(k -> k.endsWith(":" + reward));
		abilities.apply(player);
		abilities.give(player, def, true);
		match.markDirty();
	}

	void testHandicap(ServerPlayer player, String handicap, double value) {
		loadout(match.data(player)).handicaps.put(handicap, value);
		handicaps.apply(player, false);
		match.markDirty();
	}

	boolean testClaim(ServerPlayer player, int index) {
		if (index < 0 || index >= board.size() || !match.isPlaying(player)) return false;
		complete(player, new Tracker.Target(index, board.get(index).task));
		return true;
	}

	boolean testTask(int index, String task) {
		ObjectiveDef def = Lockout.data().objectives.get(task);
		if (def == null || index < 0 || index >= board.size()) return false;
		board.get(index).task = def;
		board.get(index).owner = NOBODY;
		boardChanged();
		return true;
	}
}
