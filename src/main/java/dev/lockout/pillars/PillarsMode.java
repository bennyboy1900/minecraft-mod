package dev.lockout.pillars;

import dev.lockout.Sounds;
import dev.lockout.core.GameState;
import dev.lockout.core.Seeds;
import dev.lockout.core.Settings;
import dev.lockout.game.Match;
import dev.lockout.game.Mode;
import dev.lockout.game.PlayerData;
import dev.lockout.game.Report;
import dev.lockout.game.Team;
import dev.lockout.net.ActionPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** Everybody stands on a pillar, everybody gets a random item every few seconds, the last one standing wins. */
public final class PillarsMode extends Mode {
	/** For this long a fall counts as the work of whoever pushed. */
	private static final int BLAME = 200;
	private static final int RESPAWN = 60;
	private static final int SHIELD = 80;
	private static final int DECIDER = 20 * 150;
	/** New things in the chests. */
	private static final int REFILL = 20 * 90;
	private static final int DUMMIES = 3;
	/** Nobody blocks a fast round by being away. */
	private static final int AWAY = 20 * 45;

	private record Blame(UUID by, String how, int until) {
	}

	private final Kit kit;
	private final Toys toys;
	private final Skills skills;
	private final ItemPool pool;
	private final Report report = new Report();
	private final Random random;
	private final Map<UUID, Blame> blame = new HashMap<>();
	private final Map<UUID, Integer> shields = new HashMap<>();
	private final Map<UUID, Integer> returns = new HashMap<>();
	private final Map<UUID, Integer> pads = new HashMap<>();
	private final Map<UUID, Integer> dry = new HashMap<>();
	private final Map<UUID, List<String>> recent = new HashMap<>();
	private final Map<GameRule<?>, Object> rules = new HashMap<>();
	private final List<Mannequin> dummies = new ArrayList<>();
	private boolean placed;
	private boolean alone;
	private int nextItem;
	private int given;
	private int suddenAt = -1;

	public PillarsMode(Match match) {
		super(match);
		// Not the seed of the round: a rematch repeats that one, and with it every item and every ability.
		random = new Random();
		kit = new Kit(this, match);
		toys = new Toys(this, kit);
		skills = new Skills(this, kit);
		pool = new ItemPool(match.settings, match.server.registryAccess());
	}

	// ------------------------------------------------------------------ what the parts share

	Settings settings() {
		return match.settings;
	}

	public Arena arena() {
		return match.grounds.arena();
	}

	ArenaMap map() {
		return match.grounds.map();
	}

	Random random() {
		return random;
	}

	ItemPool pool() {
		return pool;
	}

	public Toys toys() {
		return toys;
	}

	public Skills skills() {
		return skills;
	}

	Match match() {
		return match;
	}

	Kit kit() {
		return kit;
	}

	boolean alone() {
		return alone;
	}

	boolean sudden() {
		return suddenAt >= 0;
	}

	double knockback() {
		return settings().getInt("pl_knockback") / 100.0;
	}

	static boolean out(PlayerData data) {
		return data.stat("out") > 0;
	}

	/** Players who are alive and in the arena right now. */
	List<ServerPlayer> standing() {
		return match.playing().stream().filter(p -> !out(match.data(p)) && !returns.containsKey(p.getUUID()) && !p.isSpectator()).toList();
	}

	/** Standing players and the dummies somebody alone plays against. */
	List<LivingEntity> fighters() {
		List<LivingEntity> list = new ArrayList<>(standing());
		dummies.stream().filter(d -> d.isAlive() && !d.isRemoved()).forEach(list::add);
		return list;
	}

	boolean shielded(LivingEntity e) {
		return shields.getOrDefault(e.getUUID(), -1) > match.runningTicks();
	}

	/** Remembers who is behind it when somebody falls soon. */
	void credit(LivingEntity victim, ServerPlayer by, String how) {
		if (by == null || by == victim) return;
		blame.put(victim.getUUID(), new Blame(by.getUUID(), how, match.runningTicks() + BLAME));
	}

	/** Some walls of a map cannot be taken away. */
	boolean guarded(BlockPos pos) {
		return map() != null && map().guarded.contains(pos);
	}

	/** Highest block that may be placed. */
	int ceiling() {
		String limit = settings().get("pl_limit");
		int normal = limit.equals("off") ? kit.level.getMaxY() - 4 : Arena.TOP + Integer.parseInt(limit);
		if (!sudden()) return normal;
		int start = Math.min(normal, Arena.TOP + 30);
		double t = Math.min(1, (match.runningTicks() - suddenAt) / (20 * 90.0));
		return (int) Math.round(start + (map().limit() - start) * t);
	}

	/** From 0 at the start to 1 when the time is up, more in the end game. */
	double progress() {
		return match.runningTicks() / (double) roundTicks();
	}

	void log(int team, String icon, String key, String... args) {
		note(team, icon, "log." + key, args);
	}

	private void note(int team, String icon, String key, String... args) {
		report.log(match.runningTicks(), team, icon, "lockout.pillars." + key, args);
	}

	void announce(String key, String... args) {
		CompoundTag tag = new CompoundTag();
		tag.putString("what", "announce");
		tag.putString("key", "lockout.pillars." + key);
		ListTag list = new ListTag();
		for (String arg : args) list.add(net.minecraft.nbt.StringTag.valueOf(arg));
		tag.put("args", list);
		match.effect("pillars", tag);
	}

	// ------------------------------------------------------------------ flow

	@Override
	public int roundTicks() {
		return settings().getInt("pl_time") * 60 * 20;
	}

	@Override
	public boolean ownsPlace() {
		return true;
	}

	@Override
	public void prepare(long seed, int round) {
		int players = (int) match.players().stream().filter(d -> d.team != PlayerData.SPECTATOR).count();
		if (match.activeTeams().size() < 2) players += DUMMIES;
		String map = settings().get("pl_map");
		if (map.equals("random")) {
			List<String> all = new ArrayList<>(Settings.PILLAR_MAPS);
			all.remove(match.grounds.mapId());
			map = all.get(Seeds.random(seed ^ 0x3A9).nextInt(all.size()));
		}
		match.grounds.prepare(round, seed, map, Math.max(2, players), settings().getInt("pl_spacing"), settings().getInt("pl_height"), settings().getInt("pl_width"), settings().get("pl_layout"));
	}

	@Override
	public boolean placeReady() {
		return match.grounds.ready();
	}

	@Override
	public void begin() {
		alone = match.activeTeams().size() < 2;
		int lives = settings().getInt("pl_lives");
		int index = 0;
		for (Team team : match.activeTeams()) {
			for (UUID id : team.members) {
				match.data(id).stats.put("lives", lives);
				pads.put(id, index++);
			}
		}
		match.prepareWorld();
		match.go(GameState.WORLD_PREPARATION, -1);
	}

	/** Everything stands: rules, border, dummies. */
	@Override
	public void setUp() {
		map().round = this;
		map().start();
		stock();
		rule(GameRules.KEEP_INVENTORY, false);
		rule(GameRules.PVP, true);
		rule(GameRules.FALL_DAMAGE, settings().on("pl_fall"));
		rule(GameRules.NATURAL_HEALTH_REGENERATION, settings().on("pl_regen"));
		rule(GameRules.MOB_GRIEFING, true);
		rule(GameRules.TNT_EXPLODES, true);
		rule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
		rule(GameRules.LOCATOR_BAR, false);
		rule(GameRules.SPAWN_MOBS, false);
		WorldBorder border = kit.level.getWorldBorder();
		border.setCenter(0.5, Arena.Z + 0.5);
		border.setSize(arena().border() * 2);
		border.setSafeZone(0.5);
		border.setDamagePerBlock(1);
	}

	/** They come once somebody is there to keep their chunks loaded, otherwise they would be gone again at once. */
	private void dummies() {
		if (!alone || placed || match.state() == GameState.COUNTDOWN && match.timer() > 80) return;
		placed = true;
		for (int i = 0; i < DUMMIES; i++) {
			Mannequin doll = Mannequin.create(EntityTypes.MANNEQUIN, kit.level);
			if (doll == null) continue;
			BlockPos pad = arena().pads.get(pads.size() + i);
			doll.snapTo(pad.getX() + 0.5, pad.getY(), pad.getZ() + 0.5, yaw(pad), 0);
			doll.setCustomName(Component.translatable("lockout.pillars.dummy", i + 1));
			doll.setCustomNameVisible(true);
			doll.setHideDescription(true);
			doll.addTag("lockout_dummy");
			kit.level.addFreshEntity(doll);
			dummies.add(doll);
		}
	}

	/** Fills the chests in the middle. Broken ones come back as long as there is something to stand on. */
	void stock() {
		for (ArenaMap.Loot loot : map().loot) {
			if (settings().get("pl_loot").equals("off")) {
				kit.level.setBlockAndUpdate(loot.pos(), Blocks.AIR.defaultBlockState());
				continue;
			}
			if (kit.level.getBlockState(loot.pos()).isAir() && kit.solid(loot.pos().below())) kit.level.setBlockAndUpdate(loot.pos(), loot.block());
			if (!(kit.level.getBlockEntity(loot.pos()) instanceof net.minecraft.world.Container chest)) continue;
			for (int i = 0; i < 2 + loot.tier() / 2; i++) {
				int slot = random.nextInt(chest.getContainerSize());
				if (chest.getItem(slot).isEmpty()) chest.setItem(slot, pool.loot(random, i == 0 ? loot.tier() : Math.max(0, loot.tier() - 1)));
			}
			kit.particles(ParticleTypes.WAX_ON, Vec3.atCenterOf(loot.pos()), 10, 0.5, 0.2);
		}
	}

	private void refill(int now) {
		if (!settings().get("pl_loot").equals("refill") || now % REFILL != 0 || map().loot.isEmpty()) return;
		stock();
		announce("refill");
		match.sound(SoundEvents.BARREL_OPEN, 0.8F, 1.1F);
	}

	private <T> void rule(GameRule<T> rule, T value) {
		GameRules all = match.server.getGameRules();
		rules.putIfAbsent(rule, all.get(rule));
		all.set(rule, value, match.server);
	}

	@SuppressWarnings("unchecked")
	private void restoreRules() {
		rules.forEach((rule, value) -> match.server.getGameRules().set((GameRule<Object>) rule, value, match.server));
		rules.clear();
	}

	private static float yaw(BlockPos pad) {
		return (float) Math.toDegrees(Math.atan2(pad.getX(), -(pad.getZ() - Arena.Z)));
	}

	private BlockPos pad(PlayerData data) {
		List<BlockPos> all = arena().pads;
		return all.get(pads.getOrDefault(data.id, 0) % all.size());
	}

	@Override
	public void arrive(ServerPlayer player, PlayerData data) {
		if (data.team == PlayerData.SPECTATOR || !pads.containsKey(data.id)) {
			watchFrom(player);
			return;
		}
		BlockPos pad = pad(data);
		player.teleportTo(kit.level, pad.getX() + 0.5, pad.getY(), pad.getZ() + 0.5, Set.of(), yaw(pad), 0, true);
		player.setDeltaMovement(Vec3.ZERO);
	}

	private void watchFrom(ServerPlayer player) {
		Vec3 at = arena().centre(Arena.TOP + 14).add(0, 0, arena().ring * 0.7);
		player.teleportTo(kit.level, at.x, at.y, at.z, Set.of(), 180, 35, true);
	}

	@Override
	public void enter(GameState state) {
		switch (state) {
			case COUNTDOWN -> {
				skills.begin();
				CompoundTag tag = new CompoundTag();
				tag.putString("what", "map");
				tag.putString("map", match.grounds.mapId());
				match.effect("pillars", tag);
			}
			case RUNNING -> {
				nextItem = Math.min(60, interval());
				standing().forEach(this::kit);
			}
			case SUDDEN_DEATH -> {
				suddenAt = match.runningTicks();
				nextItem = Math.min(nextItem, suddenAt + interval());
				if (!settings().get("pl_border").equals("off")) shrink(9, DECIDER * 0.75);
				announce("sudden." + match.grounds.mapId());
				match.sound(SoundEvents.WITHER_SPAWN, 0.5F, 0.7F);
				log(-1, "wither_skeleton_skull", "sudden");
			}
			default -> {
			}
		}
	}

	@Override
	public void onSetting(String id, String before) {
		GameState state = match.state();
		boolean on = state == GameState.COUNTDOWN || state.isPlaying();
		switch (id) {
			case "pl_interval" -> nextItem = Math.min(nextItem, match.runningTicks() + interval());
			case "pl_fall" -> {
				if (on) rule(GameRules.FALL_DAMAGE, settings().on(id));
			}
			case "pl_regen" -> {
				if (on) rule(GameRules.NATURAL_HEALTH_REGENERATION, settings().on(id));
			}
			case "pl_abilities", "pl_rotate" -> {
				if (on) skills.changed();
			}
			case "pl_border", "pl_border_speed", "pl_time" -> {
				// The end game has its own border.
				if (state != GameState.RUNNING) return;
				if (settings().get("pl_border").equals("always")) shrink(Math.max(24, arena().ring * 1.5), match.timer());
				else if (id.equals("pl_border") && before.equals("always")) kit.level.getWorldBorder().setSize(arena().border() * 2);
			}
			default -> {
				if (id.startsWith("plk_") || id.equals("pl_custom") || id.equals("banned")) pool.refresh();
			}
		}
	}

	private void shrink(double size, double ticks) {
		WorldBorder border = kit.level.getWorldBorder();
		double speed = switch (settings().get("pl_border_speed")) {
			case "slow" -> 1.3;
			case "fast" -> 0.65;
			default -> 1;
		};
		if (border.getSize() > size) border.lerpSizeBetween(border.getSize(), size, (long) (ticks * speed), kit.level.getGameTime());
	}

	int interval() {
		int ticks = settings().getInt("pl_interval") * 20;
		return sudden() ? Math.max(40, ticks / 2) : ticks;
	}

	private void kit(ServerPlayer player) {
		List<ItemStack> stacks = new ArrayList<>();
		String kind = settings().get("pl_kit");
		if (!kind.equals("none")) stacks.add(new ItemStack(Items.OAK_PLANKS, 8));
		if (kind.equals("basic") || kind.equals("armored")) {
			stacks.add(new ItemStack(kind.equals("basic") ? Items.STONE_SWORD : Items.IRON_SWORD));
			stacks.add(new ItemStack(kind.equals("basic") ? Items.STONE_PICKAXE : Items.IRON_PICKAXE));
			stacks.add(new ItemStack(Items.COOKED_BEEF, 2));
		}
		if (kind.equals("armored")) {
			player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
			player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
			player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
			player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
		}
		stacks.forEach(player.getInventory()::add);
	}

	@Override
	public void tick(GameState state) {
		if (state == GameState.COUNTDOWN) {
			skills.tickChoices();
			dummies();
			return;
		}
		if (!state.isPlaying()) return;
		int now = match.runningTicks();
		dummies();
		returning(now);
		if (now == 1 && settings().get("pl_border").equals("always")) shrink(Math.max(24, arena().ring * 1.5), roundTicks());
		if (now >= nextItem) {
			nextItem = now + interval();
			for (ServerPlayer p : standing()) give(p, draw(p), false);
			given++;
			match.markDirty();
		}
		skills.tick(now);
		toys.tick(now);
		refill(now);
		if (!settings().get("pl_pace").equals("off") || map().essential()) map().tick(now);
		if (sudden()) endgame(now - suddenAt);
		else if (match.timer() == 20 * 60 && settings().on("pl_sudden")) announce("sudden_soon");
		for (LivingEntity e : fighters()) {
			if (e.getY() >= map().floor()) continue;
			if (e instanceof ServerPlayer p) lose(p, null);
			else fell(e);
		}
		for (Mannequin doll : List.copyOf(dummies)) if (doll.isRemoved() || !doll.isAlive()) fell(doll);
		if (now % 20 == 0) {
			missing();
			decided();
		}
	}

	private void endgame(int since) {
		map().sudden(since);
		int ceiling = ceiling();
		if (since % 20 != 0) return;
		for (ServerPlayer p : standing()) {
			if (p.getY() <= ceiling + 2) continue;
			kit.tell(p, "too_high");
			p.hurtServer(kit.level, kit.level.damageSources().outOfBorder(), 2);
		}
	}

	private void returning(int now) {
		for (var entry : List.copyOf(returns.entrySet())) {
			ServerPlayer p = match.server.getPlayerList().getPlayer(entry.getKey());
			if (p == null || entry.getValue() > now) continue;
			returns.remove(entry.getKey());
			PlayerData data = match.data(p);
			BlockPos pad = pad(data);
			int[] span = arena().span();
			for (int dx = span[0]; dx <= span[1]; dx++) for (int dz = span[0]; dz <= span[1]; dz++) {
				BlockPos under = pad.offset(dx, -1, dz);
				if (!kit.solid(under)) kit.level.setBlockAndUpdate(under, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
				for (int y = 0; y < 3; y++) kit.level.setBlockAndUpdate(pad.offset(dx, y, dz), Blocks.AIR.defaultBlockState());
			}
			arrive(p, data);
			p.setGameMode(GameType.SURVIVAL);
			shields.put(p.getUUID(), now + SHIELD);
			p.setHealth(p.getMaxHealth());
			kit(p);
			kit.particles(ParticleTypes.TOTEM_OF_UNDYING, p.position().add(0, 1, 0), 40, 0.4, 0.3);
			kit.sound(p.position(), SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, 0.8F, 1.3F);
			match.markDirty();
		}
	}

	private void missing() {
		for (PlayerData data : match.players()) {
			if (data.team == PlayerData.SPECTATOR || out(data)) continue;
			data.offlineTicks = data.online ? 0 : data.offlineTicks + 20;
			if (data.offlineTicks > AWAY) eliminate(data);
		}
	}

	// ------------------------------------------------------------------ items

	ItemStack draw(ServerPlayer p) {
		PlayerData data = match.data(p);
		ItemStack stack = pool.next(random, given, progress() + (sudden() ? 0.5 : 0), dry.getOrDefault(p.getUUID(), 0), data.stat("drawn"), recent.computeIfAbsent(p.getUUID(), id -> new ArrayList<>()));
		if (Toy.of(stack) != null) data.count("drawn", 1);
		data.count("items", 1);
		boolean good = Toy.of(stack) != null || stack.getItem() instanceof net.minecraft.world.item.BlockItem || stack.has(DataComponents.WEAPON) || stack.has(DataComponents.TOOL);
		dry.merge(p.getUUID(), 1, (a, b) -> good ? 0 : a + 1);
		return stack;
	}

	/** @param special shown with the big animation */
	void give(ServerPlayer p, ItemStack stack, boolean special) {
		Toy toy = Toy.of(stack);
		CompoundTag tag = new CompoundTag();
		tag.putString("what", "item");
		// The whole stack, because potions and enchanted things are named by what is in them.
		if (!stack.isEmpty()) tag.store("item", ItemStack.CODEC, match.server.registryAccess().createSerializationContext(NbtOps.INSTANCE), stack);
		tag.putInt("count", stack.getCount());
		tag.putBoolean("special", toy != null || special);
		match.effect(p, "pillars", tag);
		if (toy != null) match.data(p).count("toys", 1);
		if (!p.getInventory().add(stack) && !stack.isEmpty()) kit.drop(stack, p.position().add(0, 1.2, 0), Vec3.ZERO);
	}

	boolean use(ServerPlayer p, ItemStack stack, InteractionHand hand) {
		if (!standing().contains(p)) return false;
		return toys.use(p, stack, hand);
	}

	// ------------------------------------------------------------------ life and death

	@Override
	public boolean allowDeath(ServerPlayer player, DamageSource source) {
		if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			for (InteractionHand hand : InteractionHand.values()) if (player.getItemInHand(hand).has(DataComponents.DEATH_PROTECTION)) return true;
		}
		player.setHealth(player.getMaxHealth());
		lose(player, source);
		return false;
	}

	private void lose(ServerPlayer player, DamageSource source) {
		PlayerData data = match.data(player);
		if (out(data) || returns.containsKey(data.id) || player.isSpectator()) return;
		Blame because = blame.remove(data.id);
		PlayerData killer = because != null && because.until >= match.runningTicks() ? match.data(because.by) : null;
		if (killer == null && source != null && source.getEntity() instanceof ServerPlayer by && by != player) killer = match.data(by);
		String how = because != null && killer != null ? because.how : "";
		report(data.name, data.team, killer, how, source);
		data.count("deaths", 1);
		data.count("lives", -1);
		Vec3 at = player.position();
		kit.particles(ParticleTypes.POOF, at.add(0, 1, 0), 30, 0.4, 0.08);
		kit.sound(at, SoundEvents.PLAYER_DEATH, 1, 0.8F);
		toys.forget(player);
		skills.remove(player);
		reset(player);
		if (data.stat("lives") <= 0) {
			eliminate(data);
		} else {
			returns.put(data.id, match.runningTicks() + RESPAWN);
		}
		player.setGameMode(GameType.SPECTATOR);
		watchFrom(player);
		match.markDirty();
	}

	private static void reset(ServerPlayer player) {
		player.stopRiding();
		player.closeContainer();
		player.getInventory().clearContent();
		player.removeAllEffects();
		player.setRemainingFireTicks(0);
		player.setTicksFrozen(0);
		player.fallDistance = 0;
		player.getFoodData().setFoodLevel(20);
		player.setHealth(player.getMaxHealth());
	}

	/** Tells everybody how it ended and gives the credit. */
	private void report(String victim, int team, PlayerData killer, String how, DamageSource source) {
		CompoundTag tag = new CompoundTag();
		tag.putString("what", "death");
		tag.putString("victim", victim);
		tag.putInt("team", team);
		String kind = !how.isEmpty() ? how : killer != null ? source == null ? "pushed" : "killed" : source == null ? "fall"
				: source.is(DamageTypeTags.IS_FIRE) ? "fire" : source.is(DamageTypeTags.IS_EXPLOSION) ? "blast" : source.is(DamageTypeTags.IS_FALL) ? "ground" : source.is(DamageTypeTags.IS_FREEZING) ? "ice" : source.is(DamageTypeTags.IS_DROWNING) ? "water" : "other";
		tag.putString("how", kind);
		if (killer != null) {
			killer.count("knockouts", 1);
			tag.putString("killer", killer.name);
			tag.putInt("killerTeam", killer.team);
			ServerPlayer by = match.server.getPlayerList().getPlayer(killer.id);
			if (by != null) match.sound(by, SoundEvents.PLAYER_LEVELUP, 0.6F, 1.6F);
		}
		match.effect("pillars", tag);
		note(killer == null ? team : killer.team, how.isEmpty() || !Toy.ALL.stream().anyMatch(t -> t.id().equals(how)) ? killer == null ? "bone" : "iron_sword" : "lockout:" + how, "death." + kind, victim, killer == null ? "" : killer.name);
	}

	private void fell(LivingEntity doll) {
		if (!(doll instanceof Mannequin) || !dummies.remove(doll)) return;
		Blame because = blame.remove(doll.getUUID());
		if (because != null && because.until < match.runningTicks()) because = null;
		report(doll.getName().getString(), -1, because == null ? null : match.data(because.by), because == null ? "" : because.how, null);
		kit.particles(ParticleTypes.POOF, doll.position().add(0, 1, 0), 20, 0.3, 0.05);
		doll.discard();
		match.markDirty();
	}

	private void eliminate(PlayerData data) {
		data.stats.put("out", match.runningTicks() + 1);
		data.stats.put("lives", 0);
		returns.remove(data.id);
		log(data.team, "skeleton_skull", "out", data.name);
		match.sound(Sounds.TICK, 1, 0.6F);
		match.markDirty();
	}

	private List<Team> left() {
		return match.activeTeams().stream().filter(t -> t.members.stream().map(match::data).anyMatch(d -> d != null && !out(d))).toList();
	}

	private void decided() {
		if (!match.state().isPlaying()) return;
		List<Team> left = left();
		if (alone ? !left.isEmpty() && !dummies.isEmpty() : left.size() > 1) return;
		match.finish(left.isEmpty() ? null : left.getFirst().id);
	}

	@Override
	public void timeUp(GameState state) {
		if (state == GameState.RUNNING && settings().on("pl_sudden")) {
			match.go(GameState.SUDDEN_DEATH, DECIDER);
			return;
		}
		if (!state.isPlaying()) return;
		Comparator<Team> order = Comparator.comparingInt((Team t) -> sum(t, "lives")).thenComparingInt(t -> sum(t, "knockouts")).thenComparingDouble(t -> match.members(t.id).stream().mapToDouble(LivingEntity::getHealth).sum());
		List<Team> ranking = left().stream().sorted(order.reversed()).toList();
		boolean draw = ranking.isEmpty() || ranking.size() > 1 && order.compare(ranking.get(0), ranking.get(1)) == 0;
		match.finish(draw ? null : ranking.getFirst().id);
	}

	private int sum(Team team, String stat) {
		return team.members.stream().map(match::data).filter(d -> d != null).mapToInt(d -> d.stat(stat)).sum();
	}

	/** Test command: the end game starts now. */
	public void hurry() {
		if (match.state() == GameState.RUNNING) match.go(GameState.SUDDEN_DEATH, DECIDER);
	}

	// ------------------------------------------------------------------ hooks

	@Override
	public GameType gameType(PlayerData data) {
		return out(data) || returns.containsKey(data.id) ? GameType.SPECTATOR : GameType.SURVIVAL;
	}

	@Override
	public void apply(ServerPlayer player, PlayerData data) {
		if (out(data)) return;
		Match.modifier(player, Attributes.KNOCKBACK_RESISTANCE, "pillars", 0, Operation.ADD_VALUE);
	}

	@Override
	public void remove(ServerPlayer player) {
		toys.forget(player);
		skills.remove(player);
	}

	@Override
	public boolean onAction(ServerPlayer player, PlayerData data, ActionPayload action) {
		if (data.team == PlayerData.SPECTATOR || out(data)) return false;
		if (action.action().equals("pick")) return skills.pick(player, action.target());
		if (!match.isPlaying(player) || !standing().contains(player)) return false;
		if (action.action().equals("skill")) {
			skills.use(player);
			return true;
		}
		return false;
	}

	@Override
	public boolean allowHurt(ServerPlayer player, DamageSource source) {
		if (shielded(player)) return false;
		if (source.getEntity() instanceof ServerPlayer by && by != player && by.level() == player.level()) {
			return settings().on("pl_friendly") || match.data(by).team != match.data(player).team;
		}
		return true;
	}

	@Override
	public float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		return toys.damageTaken(player, source, skills.damageTaken(player, source, amount));
	}

	@Override
	public float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
		Blame old = blame.get(victim.getUUID());
		// A named trick keeps its name when a punch follows right after.
		if (old == null || old.how.isEmpty() || !old.by.equals(player.getUUID()) || old.until < match.runningTicks() + BLAME - 40) credit(victim, player, "");
		return amount;
	}

	@Override
	public double knockback(LivingEntity victim, DamageSource source, double power) {
		return source != null && source.getEntity() instanceof ServerPlayer ? power * knockback() : power;
	}

	@Override
	public float exhaustion(ServerPlayer player, float amount) {
		return settings().on("pl_hunger") ? amount : 0;
	}

	@Override
	public boolean allowBreak(ServerPlayer player, BlockPos pos, BlockState state) {
		return !guarded(pos);
	}

	@Override
	public boolean allowPlace(ServerPlayer player, BlockPos pos) {
		if (pos.getY() <= ceiling()) return true;
		kit.tell(player, "limit");
		return false;
	}

	@Override
	public boolean allowUse(ServerPlayer player, ItemStack stack, BlockState block) {
		return !toys.busy(player);
	}

	@Override
	public void onInteract(ServerPlayer player, Entity entity, ItemStack used, boolean fed) {
	}

	@Override
	public void end() {
		toys.end();
		restoreRules();
		match.grounds.clear();
	}

	// ------------------------------------------------------------------ snapshot

	@Override
	public void write(CompoundTag tag, ServerPlayer viewer, PlayerData data) {
		CompoundTag p = new CompoundTag();
		p.putString("map", match.grounds.mapId());
		p.putInt("next", nextItem);
		p.putInt("interval", interval());
		p.putInt("lives", data.stat("lives"));
		p.putBoolean("out", data.team == PlayerData.SPECTATOR || out(data));
		p.putInt("back", returns.getOrDefault(data.id, -1));
		p.putBoolean("alone", alone);
		if (sudden()) p.putInt("sudden", suddenAt);
		if (match.grounds.arena() != null) p.putFloat("built", match.grounds.progress());
		ListTag people = new ListTag();
		for (PlayerData d : match.players()) {
			if (d.team == PlayerData.SPECTATOR) continue;
			CompoundTag t = new CompoundTag();
			t.putString("name", d.name);
			t.putInt("team", d.team);
			t.putInt("lives", d.stat("lives"));
			t.putInt("kills", d.stat("knockouts"));
			t.putBoolean("out", out(d));
			t.putBoolean("me", d == data);
			people.add(t);
		}
		p.put("players", people);
		p.putInt("dummies", dummies.size());
		skills.write(p, data);
		tag.put("pillars", p);
		if (match.state() == GameState.FINISHED || match.state() == GameState.CEREMONY) tag.put("result", result());
	}

	private CompoundTag result() {
		List<PlayerData> ranking = match.players().stream().filter(d -> d.team != PlayerData.SPECTATOR)
				.sorted(Comparator.comparingInt((PlayerData d) -> out(d) ? -d.stat("out") : Integer.MIN_VALUE).thenComparingInt(d -> -d.stat("lives")).thenComparingInt(d -> -d.stat("knockouts"))).toList();
		ListTag awards = new ListTag();
		Report.award(awards, "pusher", ranking, "knockouts", 1);
		Report.award(awards, "toymaker", ranking, "toys_used", 1);
		Report.award(awards, "gadgeteer", ranking, "abilities", 1);
		return report.write(List.of("knockouts:iron_sword", "items:chest", "toys_used:nether_star", "abilities:blaze_powder", "deaths:bone"), ranking, awards);
	}

	// ------------------------------------------------------------------ storage

	/** A round in the air cannot be frozen and thawed. After a restart everybody is back in the lobby, with the rules as they were. */
	@Override
	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		CompoundTag before = new CompoundTag();
		rules.forEach((rule, value) -> before.putBoolean(rule.getIdentifier().toString(), (Boolean) value));
		tag.put("rules", before);
		return tag;
	}

	@Override
	@SuppressWarnings("unchecked")
	public void load(CompoundTag tag) {
		CompoundTag before = tag.getCompoundOrEmpty("rules");
		for (String id : before.keySet()) {
			GameRule<?> rule = BuiltInRegistries.GAME_RULE.getValue(net.minecraft.resources.Identifier.parse(id));
			if (rule != null) match.server.getGameRules().set((GameRule<Boolean>) rule, before.getBooleanOr(id, true), match.server);
		}
		throw new IllegalStateException("Lucky Pillars rounds do not survive a restart");
	}
}
