package dev.lockout.manhunt;

import dev.lockout.core.GameState;
import dev.lockout.core.Seeds;
import dev.lockout.core.Settings;
import dev.lockout.events.Puppet;
import dev.lockout.game.Marks;
import dev.lockout.game.Match;
import dev.lockout.game.Mode;
import dev.lockout.game.PlayerData;
import dev.lockout.game.Report;
import dev.lockout.net.ActionPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Manhunt. Some run and have to kill the dragon, the others hunt them and only have to do it once. When everybody runs,
 * the hunters are the people of the public order office. Whoever is dead watches the rest, but not from too far away.
 */
public final class ManhuntMode extends Mode {
	private static final int RUN = 0, HUNT = 1;
	/** Ticks between two signs of life on the compass that is not always on. */
	private static final int PULSE = 20 * 30, COOLDOWN = 20 * 15;
	private static final int RESPAWN = 20 * 6, PORTAL = 20 * 8;

	private record Spot(ResourceKey<Level> level, Vec3 pos) {
	}

	private final Random random;
	private final Report report = new Report();
	private final Map<UUID, Integer> before = new HashMap<>();
	private final List<Agent> agents = new ArrayList<>();
	/** Everybody against bots. */
	private boolean bots;
	/** The last place in every world where somebody was seen, and where they came in. */
	private final Map<UUID, Map<ResourceKey<Level>, Vec3>> seen = new HashMap<>();
	private final Map<UUID, Spot> entries = new HashMap<>();
	private final Map<UUID, ServerLevel> worlds = new HashMap<>();
	private final Map<UUID, UUID> marked = new HashMap<>();
	private final Map<UUID, Spot> pulse = new HashMap<>();
	private final Map<UUID, Integer> clicked = new HashMap<>();
	private final Map<UUID, Integer> safe = new HashMap<>();
	private final Map<UUID, Integer> dead = new HashMap<>();
	/** Until when a dead hunter has to wait. */
	private final Map<UUID, Integer> waits = new HashMap<>();
	/** Whom somebody is watching: a player's id, or "bot3". */
	private final Map<UUID, String> watched = new HashMap<>();
	private boolean over;

	public ManhuntMode(Match match) {
		super(match);
		random = Seeds.random(match.roundSeed() ^ 0x3A7);
	}

	private final Agent.Crew crew = new Agent.Crew() {
		@Override
		public List<ServerPlayer> runners() {
			return ManhuntMode.this.runners().stream().filter(p -> p.isAlive() && !p.isCreative() && !p.isSpectator()).toList();
		}

		@Override
		public List<ServerPlayer> watchers() {
			return match.online();
		}

		@Override
		public Vec3 last(net.minecraft.world.entity.LivingEntity runner, Level level) {
			return seen.getOrDefault(runner.getUUID(), Map.of()).get(level.dimension());
		}

		@Override
		public Vec3 entry(net.minecraft.world.entity.LivingEntity runner) {
			Spot s = entries.get(runner.getUUID());
			return s == null || s.level != runner.level().dimension() ? null : s.pos;
		}

		@Override
		public Vec3 home() {
			return Vec3.atBottomCenterOf(match.participants().isEmpty() ? BlockPos.ZERO : match.spawnOf(match.participants().getFirst()));
		}

		@Override
		public ServerLevel world() {
			return match.server.overworld();
		}

		@Override
		public int level() {
			return Settings.def("mh_level").options().indexOf(match.settings.get("mh_level"));
		}

		@Override
		public int wait(Agent agent) {
			return Math.max(60, match.settings.getInt("mh_respawn") * 20);
		}

		@Override
		public List<Agent> mates() {
			return agents;
		}

		@Override
		public void say(Agent agent, String what) {
			Component line = Component.translatable("lockout.manhunt.say." + agent.kind.id + "." + what);
			for (ServerPlayer p : match.online()) p.sendSystemMessage(Component.translatable("chat.type.text", agent.name().copy().withColor(0xFF7A5C), line));
		}

		@Override
		public void died(Agent agent, LivingEntity by, Component how) {
			for (ServerPlayer p : match.online()) p.sendSystemMessage(how);
			report.log(match.runningTicks(), by instanceof ServerPlayer p ? match.data(p).team : -1, "iron_sword", by == null ? "lockout.manhunt.log.bot_died" : "lockout.manhunt.log.bot_killed", "@lockout.manhunt.bot." + agent.kind.id, by == null ? "" : by.getPlainTextName());
			if (by instanceof ServerPlayer p) match.data(p).count("bots", 1);
			match.markDirty();
		}
	};

	// ------------------------------------------------------------------ flow

	@Override
	public boolean versus() {
		return !bots;
	}

	@Override
	public String spawnType() {
		return "same";
	}

	@Override
	public int roundTicks() {
		String limit = match.settings.get("mh_limit");
		return limit.equals("off") ? -1 : Integer.parseInt(limit) * 60 * 20;
	}

	private int start() {
		return match.settings.getInt("mh_start") * 20;
	}

	@Override
	public void begin() {
		List<PlayerData> all = new ArrayList<>(match.players().stream().filter(d -> d.team != PlayerData.SPECTATOR).toList());
		bots = match.settings.get("mh_variant").equals("bots") || all.size() < 2;
		String option = match.settings.get("mh_runners");
		List<PlayerData> run;
		if (bots) run = all;
		else if (option.equals("team")) {
			int first = all.stream().mapToInt(d -> d.team).min().orElse(0);
			run = all.stream().filter(d -> d.team == first).toList();
			// Everybody in one team is nobody who hunts.
			if (run.size() == all.size()) run = List.of(all.get(random.nextInt(all.size())));
		} else {
			Collections.shuffle(all);
			run = all.subList(0, Math.min(Integer.parseInt(option), all.size() - 1));
		}
		List<UUID> chosen = run.stream().map(d -> d.id).toList();
		for (PlayerData d : all) before.put(d.id, d.team);
		for (PlayerData d : all) {
			boolean runs = chosen.contains(d.id);
			match.regroup(d, runs ? RUN : HUNT);
			if (runs) d.stats.put("lives", match.settings.getInt("mh_lives"));
			else d.startsAt = start();
		}
		if (bots) recruit();
		match.prepareWorld();
		match.go(GameState.WORLD_PREPARATION, -1);
	}

	/** One of every kind before anybody comes twice. */
	private void recruit() {
		int amount = match.settings.getInt("mh_bots");
		String wanted = match.settings.get("mh_kind");
		List<Kind> deck = new ArrayList<>();
		while (agents.size() < amount) {
			if (deck.isEmpty()) {
				deck.addAll(wanted.equals("mixed") ? List.of(Kind.values()) : List.of(Kind.of(wanted)));
				Collections.shuffle(deck, random);
			}
			Kind kind = deck.removeFirst();
			int number = 1;
			while (taken(kind, number)) number++;
			agents.add(new Agent(crew, kind, number, match.server.overworld(), Vec3.ZERO));
		}
	}

	private boolean taken(Kind kind, int number) {
		return agents.stream().anyMatch(a -> a.kind == kind && a.number == number);
	}

	@Override
	public void enter(GameState state) {
		GameRules rules = match.server.getGameRules();
		if (state == GameState.COUNTDOWN) {
			rules.set(GameRules.PVP, true, match.server);
			rules.set(GameRules.ALLOW_ENTERING_NETHER_USING_PORTALS, true, match.server);
			rules.set(GameRules.KEEP_INVENTORY, match.settings.on("mh_keep"), match.server);
		}
		if (state == GameState.RUNNING) {
			for (Agent a : agents) a.arrive(crew.home(), start() + 10 * agents.indexOf(a));
			CompoundTag tag = new CompoundTag();
			tag.putBoolean("bots", bots);
			for (ServerPlayer p : match.participants()) {
				tag.putBoolean("runs", runs(match.data(p)));
				match.effect(p, "manhunt_role", tag);
			}
			for (ServerPlayer p : match.participants()) if (match.data(p).startsAt > 0) p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, match.data(p).startsAt, 0, false, false, false));
		}
		if (state == GameState.FINISHED) dismiss();
	}

	@Override
	public void onSetting(String id, String old) {
		if (id.equals("mh_keep")) match.server.getGameRules().set(GameRules.KEEP_INVENTORY, match.settings.on(id), match.server);
		if (id.equals("mh_hearts")) match.participants().forEach(p -> hearts(p, match.data(p)));
		if (id.equals("mh_level")) agents.forEach(Agent::tune);
		if (id.equals("mh_bots") && bots) {
			int most = match.settings.getInt(id);
			while (agents.size() > most) agents.removeLast().remove();
			int had = agents.size();
			recruit();
			for (Agent a : agents.subList(had, agents.size())) a.arrive(crew.home(), 100);
		}
		match.markDirty();
	}

	@Override
	public boolean locatorBar() {
		return true;
	}

	/** Runners find each other on the bar. Hunters have their compass and get nothing for free. */
	@Override
	public boolean locates(ServerPlayer viewer, LivingEntity shown) {
		PlayerData a = match.data(viewer), b = shown instanceof ServerPlayer p ? match.data(p) : null;
		return a != null && b != null && runs(a) && runs(b);
	}

	private static boolean out(PlayerData data) {
		return data.stat("out") > 0;
	}

	private static boolean runs(PlayerData data) {
		return data.team == RUN;
	}

	/** Everybody who runs and is still in, dead for a moment or not. */
	private List<ServerPlayer> runners() {
		return match.participants().stream().filter(p -> runs(match.data(p)) && !out(match.data(p))).toList();
	}

	private List<ServerPlayer> hunters() {
		return match.participants().stream().filter(p -> match.data(p).team == HUNT).toList();
	}

	@Override
	public void tick(GameState state) {
		if (!state.isPlaying() || over || match.halted()) return;
		int now = match.runningTicks();
		for (ServerPlayer p : match.participants()) remember(p, now);
		for (Agent a : List.copyOf(agents)) {
			try {
				a.tick();
			} catch (RuntimeException e) {
				// One confused bot is no reason to end the round for everybody.
				dev.lockout.Lockout.LOGGER.error("A bot of Manhunt stumbled", e);
				if (a.human != null) a.human.forget();
			}
		}
		if (now % 20 == 0) {
			missing();
			if (decided()) return;
		}
		wake();
		for (ServerPlayer p : hunters()) {
			Integer until = waits.get(p.getUUID());
			if (until != null && now >= until) {
				waits.remove(p.getUUID());
				match.hold(p, false);
				p.removeEffect(MobEffects.BLINDNESS);
			}
			if (now % 10 == 0 && match.isPlaying(p) && p.isAlive()) compass(p, now);
		}
		for (ServerPlayer p : match.online()) if (p.isSpectator() && watches(p)) leash(p);
		if (now % 10 == 0) for (ServerPlayer p : match.online()) tell(p);
	}

	private void remember(ServerPlayer p, int now) {
		ServerLevel level = p.level(), last = worlds.put(p.getUUID(), level);
		if (!p.isAlive() || p.isSpectator()) return;
		if (last != null && last != level) {
			entries.put(p.getUUID(), new Spot(level.dimension(), p.position()));
			if (match.settings.on("mh_portal") && runs(match.data(p))) {
				safe.put(p.getUUID(), now + PORTAL);
				p.sendOverlayMessage(Component.translatable("lockout.manhunt.safe", PORTAL / 20).withColor(0x7CE0FF));
			}
		}
		seen.computeIfAbsent(p.getUUID(), k -> new HashMap<>()).put(level.dimension(), p.position());
	}

	/** Nobody can stop the hunt by staying on the death screen. */
	private void wake() {
		for (ServerPlayer p : match.participants()) {
			if (p.isAlive()) dead.remove(p.getUUID());
			else if (dead.merge(p.getUUID(), 1, Integer::sum) >= RESPAWN) {
				dead.remove(p.getUUID());
				p.connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
			}
		}
	}

	/** Whoever stays away longer than agreed gives up. */
	private void missing() {
		int grace = match.settings.getInt("rejoin_grace") * 60 * 20;
		for (PlayerData d : match.players()) {
			if (d.team == PlayerData.SPECTATOR || out(d)) continue;
			d.offlineTicks = d.online ? 0 : d.offlineTicks + 20;
			if (d.offlineTicks > grace) eliminate(d);
		}
	}

	private void eliminate(PlayerData data) {
		data.stats.put("out", match.runningTicks() + 1);
		report.log(match.runningTicks(), data.team, "skeleton_skull", "lockout.manhunt.log.out", data.name);
		match.markDirty();
	}

	private boolean decided() {
		boolean running = match.players().stream().anyMatch(d -> runs(d) && !out(d));
		boolean hunting = bots || match.players().stream().anyMatch(d -> d.team == HUNT && !out(d));
		if (running && hunting) return false;
		finish(running);
		return true;
	}

	private void finish(boolean escaped) {
		if (over) return;
		over = true;
		match.finish(escaped ? (Integer) RUN : bots ? null : (Integer) HUNT);
	}

	@Override
	public void dragonDefeated() {
		if (!match.state().isPlaying()) return;
		report.log(match.runningTicks(), RUN, "dragon_egg", "lockout.manhunt.log.dragon");
		finish(true);
	}

	/** Time is on the side of the hunters. */
	@Override
	public void timeUp(GameState state) {
		if (state.isPlaying()) finish(false);
	}

	@Override
	public void endRun() {
		finish(false);
	}

	// ------------------------------------------------------------------ people

	@Override
	public GameType gameType(PlayerData data) {
		return out(data) ? GameType.SPECTATOR : waits.containsKey(data.id) ? GameType.ADVENTURE : GameType.SURVIVAL;
	}

	@Override
	public void apply(ServerPlayer player, PlayerData data) {
		hearts(player, data);
		if (out(data) && match.state().isPlaying()) {
			follow(player, null);
			return;
		}
		if (match.state().isPlaying() && waits.getOrDefault(data.id, 0) > match.runningTicks()) {
			match.hold(player, true);
			player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, waits.get(data.id) - match.runningTicks(), 0, false, false, false));
		}
	}

	@Override
	public void remove(ServerPlayer player) {
		Match.modifier(player, Attributes.MAX_HEALTH, "manhunt", 0, AttributeModifier.Operation.ADD_VALUE);
		if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
		player.removeEffect(MobEffects.BLINDNESS);
		if (player.getCamera() != player) player.setCamera(player);
	}

	/** Two hearts more for every hunter who is one too many. */
	private void hearts(ServerPlayer player, PlayerData data) {
		long hunters = match.players().stream().filter(d -> d.team == HUNT).count(), runners = Math.max(1, match.players().stream().filter(ManhuntMode::runs).count());
		double more = !bots && match.settings.on("mh_hearts") && runs(data) ? Math.clamp((hunters - runners) * 4 / runners, 0, 20) : 0;
		double had = player.getMaxHealth();
		Match.modifier(player, Attributes.MAX_HEALTH, "manhunt", more, AttributeModifier.Operation.ADD_VALUE);
		if (player.isAlive() && player.getMaxHealth() > had) player.heal((float) (player.getMaxHealth() - had));
		if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
	}

	@Override
	public boolean allowDeath(ServerPlayer player, DamageSource source) {
		// The compass comes back by itself, so it must not lie among the loot.
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) if (player.getInventory().getItem(i).has(Marks.TRACKER)) player.getInventory().setItem(i, ItemStack.EMPTY);
		return true;
	}

	@Override
	public void onDeath(ServerPlayer player, DamageSource source) {
		PlayerData data = match.data(player);
		if (out(data) || over) return;
		int now = match.runningTicks();
		data.count("deaths", 1);
		ServerPlayer killer = source.getEntity() instanceof ServerPlayer k && k != player ? k : player.getKillCredit() instanceof ServerPlayer c && c != player ? c : null;
		Agent bot = agents.stream().filter(a -> a.owns(source.getEntity()) || a.owns(player.getKillCredit())).findFirst().orElse(null);
		if (killer != null) match.data(killer).count(runs(data) ? "catches" : "kills", 1);
		if (bot != null) bot.cheer();
		String by = killer != null ? match.data(killer).name : bot != null ? "@lockout.manhunt.bot." + bot.kind.id : "";
		if (!runs(data)) {
			int wait = match.settings.getInt("mh_respawn") * 20;
			if (wait > 0) waits.put(data.id, now + wait);
			report.log(now, data.team, "bone", by.isEmpty() ? "lockout.manhunt.log.died" : "lockout.manhunt.log.killed", data.name, by);
			return;
		}
		data.count("lives", -1);
		int lives = data.stat("lives");
		report.log(now, data.team, "bone", by.isEmpty() ? "lockout.manhunt.log.died" : "lockout.manhunt.log.killed", data.name, by);
		CompoundTag tag = new CompoundTag();
		tag.putString("name", data.name);
		tag.putInt("lives", lives);
		if (lives <= 0) eliminate(data);
		tag.putBoolean("last", match.players().stream().noneMatch(d -> runs(d) && !out(d)));
		match.effect("manhunt_caught", tag);
		match.markDirty();
	}

	@Override
	public boolean allowHurt(ServerPlayer player, DamageSource source) {
		PlayerData data = match.data(player);
		if (waits.containsKey(data.id)) return false;
		if (source.getEntity() instanceof ServerPlayer by && by != player && match.data(by).team == data.team) return false;
		boolean somebody = source.getEntity() instanceof ServerPlayer || source.getEntity() instanceof Puppet;
		return !(somebody && safe.getOrDefault(data.id, 0) > match.runningTicks());
	}

	@Override
	public boolean allowDrop(ServerPlayer player) {
		return !player.getMainHandItem().has(Marks.TRACKER);
	}

	// ------------------------------------------------------------------ the compass

	private ServerPlayer prey(ServerPlayer hunter) {
		List<ServerPlayer> all = runners();
		if (all.isEmpty()) return null;
		UUID id = marked.get(hunter.getUUID());
		for (ServerPlayer p : all) if (p.getUUID().equals(id)) return p;
		marked.put(hunter.getUUID(), all.getFirst().getUUID());
		return all.getFirst();
	}

	private void compass(ServerPlayer hunter, int now) {
		ServerPlayer prey = prey(hunter);
		if (prey == null) return;
		ItemStack stack = ItemStack.EMPTY;
		var inv = hunter.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			if (!inv.getItem(i).has(Marks.TRACKER)) continue;
			if (stack.isEmpty()) stack = inv.getItem(i);
			else inv.setItem(i, ItemStack.EMPTY);
		}
		if (stack.isEmpty()) {
			if (hunter.containerMenu.getCarried().has(Marks.TRACKER) || inv.getFreeSlot() < 0) return;
			stack = new ItemStack(Items.COMPASS);
			stack.set(Marks.TRACKER, true);
			stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
			stack.set(DataComponents.MAX_STACK_SIZE, 1);
			// Where nobody has anything yet: the last place of the hotbar.
			if (inv.getItem(8).isEmpty()) inv.setItem(8, stack);
			else inv.add(stack);
			return;
		}
		boolean live = match.settings.get("mh_compass").equals("live");
		if (match.settings.get("mh_compass").equals("pulse") && now % PULSE < 10) {
			sight(prey);
			match.sound(hunter, SoundEvents.NOTE_BLOCK_CHIME.value(), 0.5F, 1.2F);
		}
		Spot at = live ? new Spot(prey.level().dimension(), prey.position()) : pulse.get(prey.getUUID());
		String name = match.data(prey).name;
		Component text;
		GlobalPos to = null;
		ResourceKey<Level> here = hunter.level().dimension();
		if (at == null) {
			text = Component.translatable(match.settings.get("mh_compass").equals("click") ? "lockout.manhunt.compass.click" : "lockout.manhunt.compass.wait", name);
		} else if (at.level == here) {
			to = GlobalPos.of(here, BlockPos.containing(at.pos));
			// Rough on purpose. It is a compass, not a map.
			int far = (int) (Math.round(at.pos.distanceTo(hunter.position()) / 50) * 50);
			text = far == 0 ? Component.translatable("lockout.manhunt.compass.near", name) : Component.translatable("lockout.manhunt.compass.far", name, far);
		} else {
			// Points to where he left this world, and that is where the portal is.
			Vec3 exit = seen.getOrDefault(prey.getUUID(), Map.of()).get(here);
			if (exit != null) to = GlobalPos.of(here, BlockPos.containing(exit));
			text = Component.translatable("lockout.manhunt.compass.away", name, Component.translatable("lockout.dimension." + at.level.identifier().getPath()));
		}
		stack.set(DataComponents.CUSTOM_NAME, Component.translatable("lockout.manhunt.compass", name).withStyle(s -> s.withItalic(false).withColor(0xFF7A5C)));
		LodestoneTracker tracker = new LodestoneTracker(Optional.ofNullable(to), false);
		if (!tracker.equals(stack.get(DataComponents.LODESTONE_TRACKER))) stack.set(DataComponents.LODESTONE_TRACKER, tracker);
		if (hunter.getMainHandItem() == stack || hunter.getOffhandItem() == stack) hunter.sendOverlayMessage(text);
	}

	private void sight(ServerPlayer prey) {
		if (prey.isAlive()) pulse.put(prey.getUUID(), new Spot(prey.level().dimension(), prey.position()));
	}

	@Override
	public boolean allowUse(ServerPlayer player, ItemStack stack, BlockState block) {
		if (!stack.has(Marks.TRACKER)) return true;
		int now = match.runningTicks();
		// Both a click on a block and one into the air arrive here.
		if (clicked.getOrDefault(player.getUUID(), -100) > now - 5) return false;
		int last = clicked.getOrDefault(player.getUUID(), -COOLDOWN);
		List<ServerPlayer> all = runners();
		if (all.isEmpty()) return false;
		boolean click = match.settings.get("mh_compass").equals("click");
		if (all.size() > 1 && (player.isShiftKeyDown() || !click)) {
			int i = all.indexOf(prey(player));
			marked.put(player.getUUID(), all.get((i + 1) % all.size()).getUUID());
			match.sound(player, SoundEvents.UI_BUTTON_CLICK.value(), 0.4F, 1.3F);
			clicked.put(player.getUUID(), now);
		} else if (click) {
			if (now - last < COOLDOWN) {
				player.sendOverlayMessage(Component.translatable("lockout.manhunt.compass.cooldown", (COOLDOWN - now + last + 19) / 20));
				return false;
			}
			clicked.put(player.getUUID(), now);
			sight(prey(player));
			match.sound(player, SoundEvents.LODESTONE_COMPASS_LOCK, 0.8F, 1);
		}
		return false;
	}

	// ------------------------------------------------------------------ watching

	private boolean watches(ServerPlayer p) {
		PlayerData d = match.data(p);
		return d.team == PlayerData.SPECTATOR || out(d);
	}

	/** Everybody somebody dead may look at: who is still running, then who hunts. */
	private List<Entity> stars() {
		List<Entity> all = new ArrayList<>(crew.runners());
		for (ServerPlayer p : hunters()) if (p.isAlive() && !p.isSpectator()) all.add(p);
		for (Agent a : agents) if (a.in()) all.add(a.body);
		return all;
	}

	private String id(Entity e) {
		for (int i = 0; i < agents.size(); i++) if (agents.get(i).owns(e)) return "bot" + i;
		return e.getUUID().toString();
	}

	private Entity star(String id) {
		for (Entity e : stars()) if (id(e).equals(id)) return e;
		return null;
	}

	/** Takes a dead player to somebody, a few steps behind them. */
	private void follow(ServerPlayer player, Entity to) {
		List<Entity> all = stars();
		all.remove(player);
		if (to == null && all.isEmpty()) return;
		if (to == null) to = all.getFirst();
		watched.put(player.getUUID(), id(to));
		if (player.getCamera() != player) player.setCamera(player);
		Vec3 back = to.getEyePosition().subtract(Vec3.directionFromRotation(0, to.getYRot()).scale(3)).add(0, 1, 0);
		player.teleportTo((ServerLevel) to.level(), back.x, back.y, back.z, Set.of(), to.getYRot(), 18, true);
	}

	/** Whoever is dead stays with the living. Close to anybody of them is good enough. */
	private void leash(ServerPlayer player) {
		if (player.getCamera() != player) {
			if (player.getCamera().isAlive() && !player.getCamera().isRemoved()) return;
			player.setCamera(player);
		}
		String option = match.settings.get("mh_leash");
		if (option.equals("off") && match.runningTicks() % 20 != 0) return;
		List<Entity> all = stars();
		all.remove(player);
		if (all.isEmpty()) return;
		Entity star = star(watched.getOrDefault(player.getUUID(), ""));
		if (star == null || star.level() != player.level()) {
			// Through the portal together, or to the next one when this one is dead.
			if (star != null || match.runningTicks() % 40 == 0) follow(player, star);
			return;
		}
		if (option.equals("off")) return;
		double most = Integer.parseInt(option), least = Double.MAX_VALUE;
		Entity near = star;
		for (Entity e : all) {
			if (e.level() != player.level()) continue;
			double d = e.distanceTo(player);
			if (d >= least) continue;
			least = d;
			near = e;
		}
		if (least <= most) return;
		if (least > most + 40) {
			follow(player, star);
			return;
		}
		Vec3 at = near.position().add(player.position().subtract(near.position()).normalize().scale(most - 1.5));
		player.teleportTo(player.level(), at.x, at.y, at.z, Set.of(), player.getYRot(), player.getXRot(), false);
		player.sendOverlayMessage(Component.translatable("lockout.manhunt.leash").withColor(0xFFCF4A));
	}

	@Override
	public boolean onAction(ServerPlayer player, PlayerData data, ActionPayload action) {
		if (!action.action().equals("watch") || !match.state().isPlaying() || !player.isSpectator() || !watches(player)) return false;
		Entity star = star(action.target());
		if (star == null || star == player) return false;
		boolean again = action.target().equals(watched.get(player.getUUID())) && action.value() == 1 && player.level() == star.level();
		if (again && player.getCamera() == player) player.setCamera(star);
		else follow(player, star);
		tell(player);
		return false;
	}

	// ------------------------------------------------------------------ what the screens show

	/** Small and often: everything that changes while people run. */
	private void tell(ServerPlayer viewer) {
		PlayerData data = match.data(viewer);
		int now = match.runningTicks();
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("bots", bots);
		boolean watching = viewer.isSpectator() && watches(viewer);
		tag.putString("role", watching ? "watch" : runs(data) ? "run" : "hunt");
		tag.putInt("start", start());
		if (waits.containsKey(data.id)) tag.putInt("wait", waits.get(data.id));
		ListTag list = new ListTag();
		for (PlayerData d : match.players()) {
			if (d.team == PlayerData.SPECTATOR) continue;
			ServerPlayer p = match.server.getPlayerList().getPlayer(d.id);
			CompoundTag t = new CompoundTag();
			t.putIntArray("id", UUIDUtil.uuidToIntArray(d.id));
			t.putString("name", d.name);
			t.putBoolean("runs", runs(d));
			t.putBoolean("out", out(d));
			t.putBoolean("me", d == data);
			t.putInt("lives", d.stat("lives"));
			if (p != null && p.isAlive()) {
				// Hunters do not get to know more than their compass tells.
				if (watching || runs(d) == runs(data)) {
					t.putFloat("hp", p.getHealth() / p.getMaxHealth());
					t.putString("world", p.level().dimension().identifier().getPath());
				}
			}
			list.add(t);
		}
		tag.put("players", list);
		ListTag crowd = new ListTag();
		for (Agent a : agents) {
			CompoundTag t = new CompoundTag();
			t.putString("kind", a.kind.id);
			t.putInt("number", a.number);
			t.putString("state", now < start() ? "start" : a.state());
			t.putFloat("hp", a.in() ? a.health() / 20 : 0);
			t.putBoolean("me", a.prey() == viewer);
			crowd.add(t);
		}
		tag.put("agents", crowd);
		if (match.settings.on("mh_heart") && runs(data) && viewer.isAlive() && !watching) {
			double near = 1e9;
			for (Entity e : stars()) if (e != viewer && e.level() == viewer.level() && !(e instanceof ServerPlayer p && runs(match.data(p)))) near = Math.min(near, e.distanceTo(viewer));
			if (near < 45) tag.putFloat("heart", (float) near);
		}
		if (watching) {
			ListTag stars = new ListTag();
			for (Entity e : stars()) {
				CompoundTag t = new CompoundTag();
				t.putString("id", id(e));
				if (e instanceof ServerPlayer p) {
					t.putString("name", match.data(p).name);
					t.putIntArray("uuid", UUIDUtil.uuidToIntArray(p.getUUID()));
					t.putBoolean("runs", runs(match.data(p)));
				} else {
					Agent a = agents.stream().filter(x -> x.owns(e)).findFirst().orElseThrow();
					t.putString("kind", a.kind.id);
					t.putInt("number", a.number);
				}
				t.putFloat("hp", ((LivingEntity) e).getHealth() / ((LivingEntity) e).getMaxHealth());
				t.putString("world", e.level().dimension().identifier().getPath());
				if (e.level() == viewer.level()) t.putInt("far", (int) e.distanceTo(viewer));
				stars.add(t);
			}
			tag.put("stars", stars);
			tag.putString("star", watched.getOrDefault(viewer.getUUID(), ""));
			tag.putBoolean("inside", viewer.getCamera() != viewer);
		}
		match.effect(viewer, "manhunt", tag);
	}

	@Override
	public void write(CompoundTag tag, ServerPlayer viewer, PlayerData data) {
		CompoundTag own = new CompoundTag();
		own.putBoolean("alone", bots);
		tag.put("manhunt", own);
		if (match.state() == GameState.FINISHED || match.state() == GameState.CEREMONY) tag.put("result", result());
	}

	private CompoundTag result() {
		Integer winner = match.winner();
		List<PlayerData> ranking = match.players().stream().filter(d -> d.team != PlayerData.SPECTATOR)
				.sorted(Comparator.comparingInt((PlayerData d) -> winner != null && d.team == winner ? 0 : 1).thenComparingInt(d -> -d.stat("catches")).thenComparingInt(d -> out(d) ? -d.stat("out") : Integer.MIN_VALUE)
						.thenComparingInt(d -> -d.stat("bots") - d.stat("kills")).thenComparingInt(d -> d.stat("deaths"))).toList();
		ListTag awards = new ListTag();
		Report.award(awards, "manhunt_catcher", ranking, "catches", 1);
		Report.award(awards, "manhunt_fighter", ranking, "kills", 1);
		Report.award(awards, "manhunt_office", ranking, "bots", 1);
		Report.award(awards, "manhunt_bones", ranking, "deaths", 3);
		return report.write(bots ? List.of("bots:iron_sword", "deaths:bone") : List.of("catches:compass", "kills:iron_sword", "deaths:bone"), ranking, awards);
	}

	// ------------------------------------------------------------------ hooks and storage

	private void dismiss() {
		agents.forEach(Agent::remove);
	}

	@Override
	public void closing() {
		dismiss();
	}

	@Override
	public void end() {
		dismiss();
		match.server.getGameRules().set(GameRules.LOCATOR_BAR, false, match.server);
		before.forEach((id, team) -> {
			PlayerData d = match.data(id);
			if (d != null) match.regroup(d, team);
		});
	}

	/** For the console of the tests. */
	public List<String> bots() {
		return agents.stream().map(a -> a.name().getString() + " " + a.state() + " " + (a.in() ? BlockPos.containing(a.pos).toShortString() + " " + a.level.dimension().identifier().getPath() + " " + a.human.doing : "away")).toList();
	}

	@Override
	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("bots", bots);
		tag.putBoolean("over", over);
		CompoundTag teams = new CompoundTag();
		before.forEach((id, team) -> teams.putInt(id.toString(), team));
		tag.put("before", teams);
		ListTag list = new ListTag();
		for (Agent a : agents) list.add(a.save(match.server.registryAccess()));
		tag.put("agents", list);
		ListTag places = new ListTag();
		seen.forEach((id, map) -> map.forEach((level, pos) -> {
			CompoundTag t = new CompoundTag();
			t.putString("id", id.toString());
			t.putString("level", level.identifier().toString());
			t.putDouble("x", pos.x);
			t.putDouble("y", pos.y);
			t.putDouble("z", pos.z);
			places.add(t);
		}));
		tag.put("seen", places);
		CompoundTag waiting = new CompoundTag();
		waits.forEach((id, until) -> waiting.putInt(id.toString(), until));
		tag.put("waits", waiting);
		tag.put("course", report.save());
		return tag;
	}

	@Override
	public void load(CompoundTag tag) {
		bots = tag.getBooleanOr("bots", false);
		over = tag.getBooleanOr("over", false);
		CompoundTag teams = tag.getCompoundOrEmpty("before");
		teams.keySet().forEach(k -> before.put(UUID.fromString(k), teams.getIntOr(k, 0)));
		tag.getListOrEmpty("agents").forEach(t -> agents.add(Agent.load(crew, (CompoundTag) t, match.server)));
		tag.getListOrEmpty("seen").forEach(e -> {
			CompoundTag t = (CompoundTag) e;
			seen.computeIfAbsent(UUID.fromString(t.getStringOr("id", "")), k -> new HashMap<>()).put(ResourceKey.create(Registries.DIMENSION, Identifier.parse(t.getStringOr("level", ""))),
					new Vec3(t.getDoubleOr("x", 0), t.getDoubleOr("y", 0), t.getDoubleOr("z", 0)));
		});
		CompoundTag waiting = tag.getCompoundOrEmpty("waits");
		waiting.keySet().forEach(k -> waits.put(UUID.fromString(k), waiting.getIntOr(k, 0)));
		report.load(tag.getListOrEmpty("course"));
	}
}
