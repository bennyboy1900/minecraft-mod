package dev.lockout.mole;

import dev.lockout.Sounds;
import dev.lockout.core.GameState;
import dev.lockout.game.Match;
import dev.lockout.game.Mode;
import dev.lockout.game.PlayerData;
import dev.lockout.game.Report;
import dev.lockout.net.ActionPayload;
import dev.lockout.quiz.Tags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * The eighth mode: a night shift in a mining town, and somebody digs for the other side. This class holds the evening
 * together; work, sabotage, the talk at the table and the apprentices have classes of their own.
 */
public final class MoleMode extends Mode {
	/** Length of the way down into the town with the roles shown on it. */
	public static final int INTRO = 250, KILL = 46;
	private static final int LIFT = 20 * 22, ESCAPE = 20 * 65, STAND = 60, FORGET = 20 * 60;
	/** Lost souls float here, for whoever has nothing else left to do. */
	private static final int[][] SOULS = {{0, 9, 10}, {-30, 9, -20}, {31, 22, -4}, {20, 10, 21}, {-33, 12, -3}, {-4, 4, 37}, {10, 26, -14}, {-40, 9, 14}, {8, Town.DEEP + 6, -2}, {-34, Town.DEEP + 4, -8}, {4, Town.DEEP + 3, -33}, {-2, Town.DEEP + 3, 26}, {34, Town.DEEP + 3, 14}, {28, 25, -31}, {-24, 8, 19}, {45, 5, -28}};

	/** A dead miner that nobody has found yet. */
	record Body(Miner victim, Vec3 at, float yaw, boolean[] state) {
		boolean gone() {
			return state[0];
		}
	}

	private record Later(int when, Runnable what) {
	}

	final Ground ground;
	final List<Miner> miners = new ArrayList<>();
	final Random random = new Random();
	private final List<Body> bodies = new ArrayList<>();
	private final List<Later> later = new ArrayList<>();
	private final Report report = new Report();
	Nav nav;
	Works works;
	Sabotage sabotage;
	private Meeting meeting;
	private Life life;
	private String phase = "sky";
	private int phaseAt, clock, bellAt;
	private String winner = "", reason = "";
	/** The last way out: when the cage arrives and when it is too late. */
	private int liftAt = -1, escapeUntil;
	private double total = 1;

	public MoleMode(Match match) {
		super(match);
		ground = match.town;
	}

	// ---- small helpers for everybody

	ServerLevel level() {
		return ground.level();
	}

	int now() {
		return clock;
	}

	int setting(String id) {
		return match.settings.getInt(id);
	}

	boolean on(String id) {
		return match.settings.on(id);
	}

	void dirty() {
		match.markDirty();
	}

	void later(int ticks, Runnable what) {
		later.add(new Later(clock + ticks, what));
	}

	void sound(Vec3 at, SoundEvent sound, float volume, float pitch) {
		level().playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
	}

	void sound(Vec3 at, net.minecraft.core.Holder<SoundEvent> sound, float volume, float pitch) {
		sound(at, sound.value(), volume, pitch);
	}

	void placed(Vec3 at, Block block, float volume, float pitch) {
		block.defaultBlockState().getSounds(level()).placeSound().ifPresent(s -> sound(at, s, volume, pitch));
	}

	private void broken(Vec3 at, Block block, float volume, float pitch) {
		block.defaultBlockState().getSounds(level()).breakSound().ifPresent(s -> sound(at, s, volume, pitch));
	}

	/** For everybody, wherever they are. */
	void sound(SoundEvent sound, float volume, float pitch) {
		match.sound(sound, volume, pitch);
	}

	void effect(String what, Object... values) {
		match.effect("mole", Tags.put(Tags.of(values), "what", what));
	}

	private void effect(ServerPlayer player, String what, Object... values) {
		match.effect(player, "mole", Tags.put(Tags.of(values), "what", what));
	}

	double reach() {
		return switch (match.settings.get("mo_reach")) {
			case "short" -> 2.4;
			case "long" -> 4.6;
			default -> 3.4;
		};
	}

	/** Whether a body fits into this place at the moment. */
	boolean free(Vec3 at) {
		BlockPos pos = BlockPos.containing(at.x, at.y + 0.6, at.z);
		return level().getBlockState(pos.above()).getCollisionShape(level(), pos.above()).isEmpty() && !level().getBlockState(pos).is(Blocks.IRON_BARS);
	}

	boolean sees(LivingEntity a, LivingEntity b, double reach) {
		if (a.distanceToSqr(b) > reach * reach) return false;
		return level().clip(new ClipContext(a.getEyePosition(), b.getEyePosition(), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, a)).getType() == HitResult.Type.MISS;
	}

	Miner of(Entity entity) {
		if (entity == null) return null;
		for (Miner m : miners) if (m.player == entity || m.bot != null && m.bot.body == entity) return m;
		return null;
	}

	private Miner of(PlayerData data) {
		for (Miner m : miners) if (data.id.equals(m.id)) return m;
		return null;
	}

	// ---- the match

	@Override
	public boolean ownsPlace() {
		return true;
	}

	@Override
	public boolean gathers() {
		return true;
	}

	@Override
	public void prepare(long seed, int round) {
		ground.open();
	}

	@Override
	public boolean placeReady() {
		return ground.ready();
	}

	@Override
	public void begin() {
		match.prepareWorld();
		match.go(GameState.WORLD_PREPARATION, -1);
	}

	/** Until the host says so. */
	@Override
	public int countdown() {
		return -1;
	}

	@Override
	public int roundTicks() {
		return match.settings.get("mo_time").equals("off") ? -1 : setting("mo_time") * 60 * 20;
	}

	@Override
	public boolean quiet() {
		return true;
	}

	@Override
	public int farewell() {
		return 20 * 11;
	}

	@Override
	public void setUp() {
		GameRules rules = match.server.getGameRules();
		rules.set(GameRules.KEEP_INVENTORY, true, match.server);
		rules.set(GameRules.PVP, true, match.server);
		rules.set(GameRules.LOCATOR_BAR, false, match.server);
		rules.set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false, match.server);
		nav = ground.nav();
		phase = "sky";
	}

	private void view(ServerPlayer player, int least) {
		player.connection.send(new ClientboundSetChunkCacheRadiusPacket(Math.max(least, match.server.getPlayerList().getViewDistance())));
	}

	@Override
	public void arrive(ServerPlayer player, PlayerData data) {
		view(player, Town.VIEW);
		Miner m = of(data);
		if (m != null && m.alive && phase.equals("play")) {
			Vec3 at = Town.vec(Math.floorMod(m.index * 3, 7) - 3, 0, 7);
			player.teleportTo(level(), at.x, at.y, at.z, Set.of(), 180, 0, true);
		} else deck(player);
	}

	/** Onto the airship, looking at the wall with the settings. */
	private void deck(ServerPlayer player) {
		Vec3 at = Town.vec(9.5 - Math.floorMod(player.getId(), 4) * 2, Town.SKY, Math.floorMod(player.getId() / 4, 3) * 2 - 2);
		player.setRespawnPosition(null, false);
		player.teleportTo(level(), at.x, at.y, at.z, Set.of(), -90, -4, true);
	}

	@Override
	public boolean stage(ServerPlayer player, PlayerData data) {
		deck(player);
		return true;
	}

	@Override
	public GameType gameType(PlayerData data) {
		Miner m = of(data);
		// Whoever came too late looks down from the airship, and whoever is dead floats through walls.
		if (m == null) return GameType.ADVENTURE;
		return m.alive ? GameType.SURVIVAL : GameType.SPECTATOR;
	}

	@Override
	public void apply(ServerPlayer player, PlayerData data) {
		Miner m = of(data);
		if (m == null) return;
		m.player = player;
		m.offline = -1;
		if (!match.state().isPlaying() || !m.alive) return;
		m.dress();
		works.renew(m);
	}

	@Override
	public void remove(ServerPlayer player) {
		view(player, 0);
		player.setInvisible(false);
		hold(player, false);
		Match.modifier(player, Attributes.MOVEMENT_SPEED, "mole_crate", 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	@Override
	public void onLeave(ServerPlayer player) {
		Miner m = of(player);
		if (m == null) return;
		m.offline = clock;
		m.player = null;
	}

	@Override
	public void enter(GameState state) {
		if (state == GameState.RUNNING) shift();
	}

	@Override
	public void end() {
		miners.forEach(m -> {
			if (m.bot != null) m.bot.body.discard();
		});
		ground.repair();
		ground.leave();
		match.server.getGameRules().set(GameRules.PVP, match.settings.on("pvp"), match.server);
	}

	/** Who has done what cannot be put together again after a restart. */
	@Override
	public void load(CompoundTag tag) {
		throw new IllegalStateException("a night shift cannot be continued after a restart");
	}

	// ---- the beginning

	/** How many apprentices join in. */
	private int apprentices(int humans) {
		if (!match.settings.get("mo_bots").equals("auto")) return Math.min(setting("mo_bots"), Miner.COLORS.length - humans);
		return Math.max(0, 6 - humans);
	}

	private int moles(int people) {
		int wanted = match.settings.get("mo_moles").equals("auto") ? people <= 6 ? 1 : people <= 9 ? 2 : 3 : setting("mo_moles");
		return Math.clamp(wanted, 1, Math.max(1, (people - 1) / 2));
	}

	private void shift() {
		miners.clear();
		bodies.clear();
		List<ServerPlayer> people = new ArrayList<>(match.participants());
		Collections.shuffle(people, random);
		if (people.size() > Miner.COLORS.length) people = people.subList(0, Miner.COLORS.length);
		int humans = people.size(), extra = apprentices(humans);
		for (ServerPlayer p : people) {
			Miner m = new Miner(miners.size(), p.getUUID(), p.getGameProfile().name());
			m.player = p;
			miners.add(m);
		}
		works = new Works(this);
		int face = random.nextInt(8);
		for (int i = 0; i < extra; i++) {
			Miner m = new Miner(miners.size(), null, Apprentice.NAMES[(face + i) % Apprentice.NAMES.length]);
			m.bot = new Apprentice(this, m, face + i);
			miners.add(m);
		}
		// With three friends or more the mole is always one of them.
		List<Miner> hat = new ArrayList<>(miners.stream().filter(m -> m.human() || humans < 3).toList());
		Collections.shuffle(hat, random);
		int moles = Math.min(moles(miners.size()), hat.size());
		for (int i = 0; i < moles; i++) hat.get(i).mole = true;
		List<Miner> honest = new ArrayList<>(miners.stream().filter(m -> !m.mole && m.human()).toList());
		Collections.shuffle(honest, random);
		if (on("mo_guard") && !honest.isEmpty()) honest.removeFirst().job = "guard";
		if (on("mo_medic") && !honest.isEmpty()) honest.removeFirst().job = "medic";
		int effort = List.of("light", "normal", "heavy").indexOf(match.settings.get("mo_effort"));
		List<List<String>> deals = Quest.deal(miners.size(), setting("mo_quests"), random);
		for (Miner m : miners) {
			for (String id : deals.get(m.index)) m.quests.add(Quest.of(id, effort, random));
			m.bells = setting("mo_bell");
			// An apprentice must not do the work of everybody else.
			if (!m.human() && m.quests.size() > 2) m.quests.subList(Math.max(2, m.quests.size() - 1), m.quests.size()).clear();
		}
		works.populate();
		life = new Life(this);
		life.populate();
		phase = "intro";
		phaseAt = clock;
		for (Miner m : miners) {
			double a = Math.PI * 2 * m.index / miners.size();
			Vec3 at = new Vec3(Math.sin(a) * 4.4, 0, Math.cos(a) * 4.4);
			float yaw = (float) Math.toDegrees(-a) + 180;
			if (m.player != null) {
				Vec3 p = Town.vec(at.x, at.y, at.z);
				m.player.teleportTo(level(), p.x, p.y, p.z, Set.of(), yaw, 0, true);
				// On the airship nobody could break anything.
				m.player.setGameMode(GameType.SURVIVAL);
				m.player.getInventory().clearContent();
				hold(m.player, true);
				works.equip(m);
			} else {
				m.bot.put(at, yaw);
				level().addFreshEntity(m.bot.body);
			}
			m.dress();
		}
		sum();
		dirty();
	}

	private static void hold(ServerPlayer player, boolean on) {
		Match.modifier(player, Attributes.MOVEMENT_SPEED, "mole_hold", on ? -1 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		Match.modifier(player, Attributes.JUMP_STRENGTH, "mole_hold", on ? -1 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	private void work() {
		phase = "play";
		phaseAt = clock;
		sabotage = new Sabotage(this);
		bellAt = clock + 20 * setting("mo_bell_wait");
		for (Miner m : miners) {
			if (m.player != null) hold(m.player, false);
			m.killAt = clock + Math.max(20 * 12, setting("mo_kill") * 14);
			m.specialAt = clock + 20 * 15;
		}
		dirty();
	}

	// ---- every tick

	@Override
	public void tick(GameState state) {
		if (state == GameState.WORLD_PREPARATION) {
			if (match.stateTicks() % 4 == 0) dirty();
			return;
		}
		clock++;
		if (state == GameState.COUNTDOWN) {
			gather();
			return;
		}
		if (state != GameState.RUNNING && state != GameState.FINISHED) return;
		if (clock % 100 == 0) for (ServerPlayer p : match.online()) view(p, Town.VIEW);
		for (Later l : List.copyOf(later)) if (clock >= l.when && later.remove(l)) l.what.run();
		if (state == GameState.FINISHED) return;
		watch();
		if (phase.equals("intro") && clock - phaseAt >= INTRO) work();
		if (phase.equals("meeting")) {
			meeting.tick();
			for (Miner m : miners) if (meeting != null && m.bot != null && m.alive && !meeting.phase().equals("alarm")) m.bot.look(gaze(m));
			return;
		}
		if (!phase.equals("play")) return;
		works.tick();
		life.tick();
		sabotage.tick();
		if (!phase.equals("play") || !winner.isEmpty()) return;
		for (Miner m : miners) if (m.bot != null) m.bot.tick();
		for (Miner m : miners) live(m);
		if (liftAt >= 0) escape();
		souls();
		if (!phase.equals("play") || !winner.isEmpty()) return;
		judge();
	}

	private Vec3 gaze(Miner m) {
		List<Miner> seats = meeting.seats;
		Miner other = seats.get((m.index * 7 + clock / (50 + m.index * 9)) % seats.size());
		return other == m || other.body() == null ? Town.vec(Town.TABLE).add(0, 1, 0) : other.body().getEyePosition();
	}

	/** On the airship: nobody falls to their death, and the last seconds before the start are counted. */
	private void gather() {
		for (ServerPlayer p : match.online()) if (p.getY() < Town.ORIGIN.getY() + Town.SKY - 9 || !Town.inside(p.position())) {
			deck(p);
			match.sound(p, SoundEvents.PLAYER_TELEPORT, 0.7F, 1.2F);
		}
		if (clock % 100 == 0) for (ServerPlayer p : match.online()) view(p, Town.VIEW);
		int left = match.timer();
		if (left > 0 && left % 20 == 0) match.sound(Sounds.TICK, 0.9F, left <= 60 ? 1.3F : 1);
		if (left > 0 && match.participants().isEmpty()) match.setTimer(-1);
	}

	/** Notices who is gone for good. */
	private void watch() {
		for (Miner m : miners) {
			if (!m.human() || !m.alive || m.offline < 0 || clock - m.offline < FORGET) continue;
			m.alive = false;
			m.known = true;
			m.cause = "left";
			effect("left", "who", m.index);
			dirty();
		}
	}

	private void live(Miner m) {
		ServerPlayer p = m.player;
		if (p == null) return;
		if (clock % 20 == 0) {
			p.getFoodData().setFoodLevel(20);
			if (p.getHealth() < p.getMaxHealth()) p.setHealth(p.getMaxHealth());
			p.setAirSupply(p.getMaxAirSupply());
			if (m.alive) m.dress();
			if (!Town.inside(p.position()) || p.getY() < Town.ORIGIN.getY() - 45) {
				Vec3 back = Town.vec(0, 0, 7);
				p.teleportTo(level(), back.x, back.y, back.z, Set.of(), 180, 0, true);
			}
			Match.modifier(p, Attributes.MOVEMENT_SPEED, "mole_crate", m.crate ? -0.3 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			if (m.crate) p.setSprinting(false);
		}
		if (!m.alive) return;
		if (m.looks != null && clock >= m.looksUntil) {
			m.looks = null;
			m.dress();
			puff(p.position());
			dirty();
		}
		if (m.shadowUntil > 0 && clock >= m.shadowUntil) {
			m.shadowUntil = 0;
			puff(p.position());
			dirty();
		}
		if (m.net >= 0) {
			int[] h = Town.HOLES[m.net][m.hole];
			Vec3 at = Town.vec(h);
			if (p.position().distanceToSqr(at) > 0.3) p.teleportTo(level(), at.x, at.y, at.z, Set.of(), p.getYRot(), p.getXRot(), false);
		}
		boolean unseen = m.net >= 0 || m.shadowUntil > 0 || m.stageUntil > clock;
		if (p.isInvisible() != unseen) p.setInvisible(unseen);
	}

	void puff(Vec3 at) {
		level().sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 1, at.z, 26, 0.35, 0.6, 0.35, 0.02);
		sound(at, SoundEvents.ILLUSIONER_MIRROR_MOVE, 0.7F, 1.1F);
	}

	// ---- work

	void progressed(Miner m, Quest q, boolean step) {
		if (m.player != null) effect(m.player, "quest", "id", q.id, "step", step, "done", q.finished());
		if (q.finished() && m.player != null) {
			match.data(m.player).count("mo_quests", 1);
			if (!m.mole) report.log(match.runningTicks(), match.data(m.player).team, "writable_book", "lockout.mole.log.quest", m.name, "@lockout.mole.quest." + q.id);
		}
		sum();
		dirty();
	}

	/** All the work of the honest ones. Souls make up for what the dead have left. */
	private void sum() {
		double all = 0, done = 0;
		for (Miner m : miners) {
			if (m.mole) continue;
			boolean lost = !m.alive && (!on("mo_ghosts") || m.cause.equals("left") || !m.human());
			for (Quest q : m.quests) {
				if (lost && !q.finished()) {
					all += q.value();
					done += q.value();
					continue;
				}
				all++;
				done += q.value();
			}
			if (!lost && !m.alive) done += Math.min(m.quests.stream().mapToDouble(q -> 1 - q.value()).sum(), m.soulsFound * 0.34);
		}
		total = all <= 0 ? 0 : done / all;
	}

	private void souls() {
		if (!on("mo_ghosts")) return;
		for (Miner m : miners) {
			if (m.alive || m.mole || m.player == null || !m.player.isSpectator()) continue;
			double left = m.quests.stream().mapToDouble(q -> 1 - q.value()).sum() - m.soulsFound * 0.34;
			if (left <= 0.001) {
				if (!m.souls.isEmpty()) {
					m.souls.clear();
					dirty();
				}
				continue;
			}
			while (m.souls.size() < 3) {
				int next = random.nextInt(SOULS.length);
				if (m.souls.contains(next)) continue;
				m.souls.add(next);
				dirty();
			}
			Vec3 eye = m.player.getEyePosition();
			m.souls.removeIf(s -> {
				if (eye.distanceTo(Town.vec(SOULS[s])) > 2.2) return false;
				m.soulsFound++;
				effect(m.player, "soul");
				sum();
				dirty();
				return true;
			});
		}
	}

	// ---- killing

	private Body near(Miner m, double reach) {
		LivingEntity e = m.body();
		if (e == null) return null;
		Body best = null;
		double least = reach;
		for (Body b : bodies) {
			double far = Town.vec(b.at.x, b.at.y, b.at.z).distanceTo(e.position());
			if (b.gone() || far > least) continue;
			least = far;
			best = b;
		}
		return best;
	}

	private boolean busy(Miner m) {
		return !m.alive || m.stageUntil > clock || m.net >= 0;
	}

	private Miner aimed(Miner m, int target) {
		if (target < 0 || target >= miners.size()) return null;
		Miner t = miners.get(target);
		if (t == m || !t.here() || busy(t) || m.body().distanceTo(t.body()) > reach() + 0.7 || !sees(m.body(), t.body(), 8)) return null;
		return t;
	}

	/** @return true when it really happened */
	boolean kill(Miner killer, Miner victim) {
		if (busy(killer) || busy(victim) || clock < killer.killAt) return false;
		killer.killAt = clock + (liftAt >= 0 ? 20 * 9 : setting("mo_kill") * 20);
		if (victim.shield) {
			victim.shield = false;
			killer.killAt = clock + setting("mo_kill") * 10;
			Vec3 at = victim.body().position();
			sound(at, SoundEvents.SHIELD_BLOCK.value(), 1.4F, 0.8F);
			level().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, at.x, at.y + 1, at.z, 40, 0.4, 0.8, 0.4, 0.3);
			if (victim.player != null) effect(victim.player, "shielded");
			dirty();
			return false;
		}
		LivingEntity a = killer.body(), b = victim.body();
		Vec3 at = b.position();
		if (b instanceof ServerPlayer p && !p.onGround()) at = new Vec3(at.x, Math.floor(at.y), at.z);
		Vec3 way = at.subtract(a.position());
		float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
		List<String> styles = List.of("pickaxe", "ground", "dynamite", "cart");
		String style = styles.contains(killer.style) ? killer.style : styles.get(random.nextInt(styles.size()));
		killer.kills++;
		if (killer.player != null) match.data(killer.player).count("mo_kills", 1);
		// First who saw it, as long as everybody still stands where they are.
		List<Miner> seen = miners.stream().filter(m -> m.bot != null && m.here() && m != killer && m != victim && sees(m.body(), b, 15)).toList();
		boolean masked = killer.masked;
		int shown = killer.looks == null ? killer.index : killer.looks.index;
		for (ServerPlayer p : match.online()) {
			// Whoever only sees it from afar learns no more than their eyes tell them.
			boolean part = p == killer.player || p == victim.player;
			effect(p, "kill", "style", style, "at", at, "yaw", yaw, "killer", part ? killer.index : shown, "victim", victim.index, "as", shown, "ticks", KILL);
		}
		killer.stageUntil = victim.stageUntil = clock + KILL;
		if (killer.player != null) {
			hold(killer.player, true);
			later(KILL, () -> {
				if (killer.player != null) hold(killer.player, false);
			});
		}
		Body body = new Body(victim, Town.local(at), yaw, new boolean[1]);
		die(victim, "killed");
		boolean swallowed = style.equals("ground");
		later(KILL, () -> {
			if (!phase.equals("play")) return;
			bodies.add(body);
			if (swallowed) level().sendParticles(ParticleTypes.CLOUD, body.at.x + 0.5, body.at.y + Town.ORIGIN.getY(), body.at.z + Town.ORIGIN.getZ() + 0.5, 10, 0.4, 0.1, 0.4, 0.02);
			dirty();
			for (Miner m : seen) if (m.alive) {
				// In disguise nobody can say who it was.
				if (masked) m.bot.notice(body, 34 + random.nextInt(30));
				else m.bot.witness(killer.looks == null ? killer : killer.looks, body);
			}
		});
		dirty();
		return true;
	}

	private void die(Miner m, String cause) {
		m.alive = false;
		m.cause = cause;
		m.crate = false;
		m.looks = null;
		m.shadowUntil = 0;
		if (m.bot != null) m.bot.body.discard();
		if (m.player != null) {
			m.player.stopRiding();
			m.player.closeContainer();
			m.player.getInventory().clearContent();
			m.player.setGameMode(GameType.SPECTATOR);
			m.player.setInvisible(false);
		}
		sum();
		// Everybody finds out at the grave, but not before the meeting.
		if (cause.equals("voted")) life.bury(m, true);
	}

	void throwOut(Miner m) {
		die(m, "voted");
		m.known = true;
	}

	/** Bodies the apprentices stumble upon. */
	private void stumble() {
		for (Body b : bodies) {
			if (b.gone()) continue;
			Vec3 at = Town.vec(b.at.x, b.at.y + 0.4, b.at.z);
			for (Miner m : miners) {
				if (m.bot == null || !m.alive || m.body().position().distanceTo(at) > 7.5) continue;
				if (level().clip(new ClipContext(m.body().getEyePosition(), at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, m.body())).getType() == HitResult.Type.MISS) m.bot.notice(b, 25 + random.nextInt(25));
			}
		}
	}

	// ---- what else moles can do

	private void special(Miner m, int target) {
		if (m.alive && !m.job.isEmpty() && !m.spent) {
			job(m, target);
			return;
		}
		if (!m.mole || busy(m) || !on("mo_special") || clock < m.specialAt) return;
		ServerPlayer p = m.player;
		switch (m.special) {
			case "disguise" -> {
				List<Miner> others = miners.stream().filter(o -> o != m && !o.mole && o.alive).toList();
				if (others.isEmpty()) return;
				m.looks = others.get(random.nextInt(others.size()));
				m.looksUntil = clock + 20 * 22;
				m.dress();
				puff(p.position());
			}
			case "bury" -> {
				Body b = near(m, 4);
				if (b == null) {
					match.deny(p, "lockout.mole.no_body");
					return;
				}
				b.state[0] = true;
				bodies.remove(b);
				effect("bury", "at", b.at, "yaw", b.yaw, "who", b.victim.index);
			}
			case "smoke" -> {
				Vec3 at = p.position();
				effect("smoke", "at", at, "ticks", 20 * 10);
				sound(at, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1, 0.6F);
				for (int i = 0; i < 10; i++) later(1 + i * 20, () -> {
					for (Miner o : miners) if (o != m && !o.mole && o.player != null && o.alive && o.player.position().distanceTo(at) < 6) o.player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 45, 0, false, false));
				});
			}
			case "shadow" -> {
				m.shadowUntil = clock + 20 * 9;
				puff(p.position());
			}
			default -> {
				return;
			}
		}
		m.specialAt = clock + 20 * 40;
		effect(p, "special", "id", m.special);
		dirty();
	}

	/** The guard has one shot, the medic one shield. */
	private void job(Miner m, int target) {
		Miner t = aimed(m, target);
		if (t == null || busy(m)) return;
		m.spent = true;
		if (m.job.equals("medic")) {
			t.shield = true;
			sound(t.body().position(), SoundEvents.TOTEM_USE, 0.6F, 1.5F);
			effect(m.player, "special", "id", "medic");
			dirty();
			return;
		}
		// Whoever shoots somebody honest cannot live with it.
		Miner victim = t.mole ? t : m;
		LivingEntity b = victim.body();
		Vec3 at = b.position();
		effect("shot", "from", m.body().getEyePosition(), "to", t.body().getEyePosition(), "good", t.mole);
		sound(at, SoundEvents.CROSSBOW_SHOOT, 1.6F, 0.8F);
		Body body = new Body(victim, Town.local(at), b.getYRot(), new boolean[1]);
		die(victim, t.mole ? "guard" : "guilt");
		if (victim.player != null) effect(victim.player, "died");
		victim.stageUntil = clock + 45;
		bodies.add(body);
		dirty();
	}

	private void burrow(Miner m, int value) {
		if (!m.mole || !m.alive || !on("mo_burrow") || m.stageUntil > clock) return;
		ServerPlayer p = m.player;
		if (m.net >= 0) {
			if (value == 0) {
				Vec3 at = Town.vec(Town.HOLES[m.net][m.hole]);
				dig(at);
				m.net = -1;
				hold(p, false);
			} else {
				m.hole = Math.floorMod(m.hole + value, Town.HOLES[m.net].length);
				Vec3 at = Town.vec(Town.HOLES[m.net][m.hole]);
				p.teleportTo(level(), at.x, at.y, at.z, Set.of(), p.getYRot(), p.getXRot(), false);
				match.sound(p, SoundEvents.COMPOSTER_FILL_SUCCESS, 0.8F, 0.6F);
			}
			dirty();
			return;
		}
		if (value != 0) return;
		Vec3 here = Town.local(p.position());
		for (int n = 0; n < Town.HOLES.length; n++) for (int i = 0; i < Town.HOLES[n].length; i++) {
			int[] h = Town.HOLES[n][i];
			if (here.distanceTo(new Vec3(h[0], h[1], h[2])) > 2.4) continue;
			m.net = n;
			m.hole = i;
			hold(p, true);
			dig(Town.vec(h));
			dirty();
			return;
		}
	}

	private void dig(Vec3 at) {
		level().sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState()), at.x, at.y + 0.2, at.z, 50, 0.45, 0.2, 0.45, 0.1);
		broken(at, Blocks.ROOTED_DIRT, 1.2F, 0.7F);
		broken(at, Blocks.GRAVEL, 1, 0.6F);
	}

	// ---- meetings

	void report(Miner m, Body body) {
		if (!phase.equals("play") || !m.alive || body.gone() || !winner.isEmpty()) return;
		meet(m, body.victim);
	}

	private void bell(Miner m) {
		if (!phase.equals("play") || busy(m) || m.player == null) return;
		if (m.bells <= 0) {
			match.deny(m.player, "lockout.mole.no_bells");
			return;
		}
		if (clock < bellAt || sabotage.critical() || liftAt >= 0) {
			match.deny(m.player, sabotage.critical() ? "lockout.mole.bell_critical" : liftAt >= 0 ? "lockout.mole.bell_finale" : "lockout.mole.bell_wait");
			return;
		}
		m.bells--;
		sound(Town.vec(Town.BELL), SoundEvents.BELL_BLOCK, 5, 0.8F);
		meet(m, null);
	}

	private void meet(Miner caller, Miner victim) {
		sabotage.clear();
		sabotage.openDoors();
		for (Miner m : miners) {
			if (!m.alive) m.known = true;
			if (m.net >= 0) {
				m.net = -1;
			}
			m.looks = null;
			m.shadowUntil = 0;
			m.stageUntil = 0;
			if (m.player != null) {
				m.player.closeContainer();
				m.player.stopRiding();
				if (m.alive) {
					m.player.setInvisible(false);
					hold(m.player, true);
					m.dress();
				}
			}
		}
		phase = "meeting";
		phaseAt = clock;
		meeting = new Meeting(this, caller, victim);
		effect("meeting", "caller", caller.index, "victim", victim == null ? -1 : victim.index);
		if (caller.player != null) match.data(caller.player).count("mo_reports", victim == null ? 0 : 1);
		report.log(match.runningTicks(), -1, victim == null ? "bell" : "skeleton_skull", victim == null ? "lockout.mole.log.bell" : "lockout.mole.log.report", caller.name, victim == null ? "" : victim.name);
		dirty();
	}

	/** Everybody to the table. */
	void seat(Meeting meeting) {
		for (Miner m : miners) if (!m.alive && !m.buried && m.cause.equals("killed")) {
			m.buried = true;
			life.bury(m, false);
		}
		bodies.forEach(b -> b.state[0] = true);
		bodies.clear();
		for (int i = 0; i < meeting.seats.size(); i++) {
			Miner m = meeting.seats.get(i);
			if (m.player != null) m.player.stopRiding();
			Vec3 at = Town.seat(i, meeting.seats.size());
			float yaw = Town.seatYaw(i, meeting.seats.size());
			if (m.bot != null) m.bot.put(Town.local(at), yaw);
			else if (m.player != null) m.player.teleportTo(level(), at.x, at.y, at.z, Set.of(), yaw, 4, true);
		}
		for (Miner m : miners) if (!m.alive && m.player != null) {
			Vec3 at = Town.vec(Town.TABLE[0], 4.5, Town.TABLE[2] + 7);
			m.player.teleportTo(level(), at.x, at.y, at.z, Set.of(), 180, 25, true);
		}
	}

	/** The apprentices say what they know. */
	void talk(Meeting meeting) {
		int wait = 30;
		for (Miner m : meeting.seats) {
			if (m.bot == null || !m.alive) continue;
			Miner saw = m.bot.saw;
			boolean lie = m.mole && random.nextInt(3) == 0;
			List<Miner> honest = meeting.seats.stream().filter(o -> o != m && !o.mole).toList();
			Miner blame = saw != null && saw.alive ? saw : lie && !honest.isEmpty() ? honest.get(random.nextInt(honest.size())) : null;
			Component text = blame != null ? Component.translatable("lockout.mole.say.saw", name(blame)) : Component.translatable("lockout.mole.say.was." + random.nextInt(3), Component.translatable("lockout.mole.room." + m.bot.told));
			later(wait, () -> {
				if (this.meeting != meeting || !m.alive) return;
				for (ServerPlayer p : match.online()) p.sendSystemMessage(Component.translatable("chat.type.text", name(m), text));
				sound(m.body().position(), SoundEvents.VILLAGER_AMBIENT, 0.6F, 0.8F + m.index * 0.07F);
				effect("say", "who", m.index);
				if (blame != null) for (Miner o : miners) if (o.bot != null && o != m && o != blame) o.bot.suspicion.merge(blame, 0.55, Double::sum);
			});
			wait += 28 + random.nextInt(25);
		}
	}

	private static Component name(Miner m) {
		return Component.literal(m.name).withColor(m.color);
	}

	void apprenticesVote(Meeting meeting, int age) {
		for (Miner m : meeting.seats) if (m.bot != null && m.alive && age == 60 + m.index * 23 % 140) meeting.vote(m, m.bot.choose(meeting));
	}

	/** Back to work, or it is over. */
	void dismiss(Meeting meeting) {
		this.meeting = null;
		phase = "play";
		phaseAt = clock;
		bellAt = clock + 20 * setting("mo_bell_wait");
		sabotage.rest();
		for (Miner m : miners) {
			if (m.player != null) hold(m.player, false);
			m.killAt = Math.max(m.killAt, clock + 20 * Math.max(10, setting("mo_kill") / 2));
			m.specialAt = Math.max(m.specialAt, clock + 20 * 8);
			if (m.bot != null) {
				m.bot.saw = null;
				m.bot.suspicion.replaceAll((k, v) -> v * 0.5);
			}
		}
		dirty();
		judge();
	}

	/** During the talk everybody speaks, the dead only to each other, and while there is work nobody. */
	public boolean allowChat(ServerPlayer player, Component text) {
		Miner m = of(player);
		if (m == null || match.state() != GameState.RUNNING) return true;
		if (!m.alive) {
			for (Miner o : miners) if (!o.alive && o.player != null) o.player.sendSystemMessage(Component.translatable("lockout.mole.dead_chat", name(m), text));
			return false;
		}
		if (!phase.equals("meeting")) {
			match.deny(player, "lockout.mole.no_chat");
			return false;
		}
		// The apprentices listen as well: a name that is mentioned makes them think.
		String said = text.getString().toLowerCase(java.util.Locale.ROOT);
		List<Miner> named = miners.stream().filter(o -> o != m && o.alive && said.contains(o.name.toLowerCase(java.util.Locale.ROOT))).toList();
		if (named.size() == 1) for (Miner o : miners) if (o.bot != null) o.bot.suspicion.merge(named.getFirst(), o == named.getFirst() ? 0 : 0.35, Double::sum);
		effect("say", "who", m.index);
		return true;
	}

	// ---- the end

	/** Looks whether somebody has won. */
	private void judge() {
		if (clock % 10 == 0) stumble();
		if (total >= 0.9999) {
			over("crew", "quests");
			return;
		}
		// Let everybody see the last blow before the curtain falls.
		if (miners.stream().anyMatch(m -> m.stageUntil > clock)) return;
		List<Miner> alive = miners.stream().filter(m -> m.alive).toList();
		long moles = alive.stream().filter(m -> m.mole).count(), honest = alive.size() - moles;
		if (moles == 0) {
			over("crew", "found");
			return;
		}
		if (honest == 0) {
			over("mole", "killed");
			return;
		}
		if (moles < honest || liftAt >= 0) return;
		// Nobody can be voted out any more. With a player among the last ones there is still the cage.
		if (!on("mo_finale") || alive.stream().noneMatch(m -> !m.mole && m.human())) {
			over("mole", "killed");
			return;
		}
		sabotage.clear();
		sabotage.openDoors();
		liftAt = clock + LIFT;
		escapeUntil = clock + ESCAPE;
		for (Miner m : miners) if (m.mole) m.killAt = clock + 20 * 8;
		effect("finale");
		sound(SoundEvents.RAID_HORN.value(), 0.8F, 0.8F);
		dirty();
	}

	private void escape() {
		Vec3 cage = Town.vec(Town.CAGE);
		if (clock == liftAt) {
			sound(cage, SoundEvents.PISTON_CONTRACT, 3, 0.6F);
			sound(cage, SoundEvents.BELL_BLOCK, 4, 1.3F);
			effect("lift");
		}
		if (clock >= escapeUntil) {
			over("mole", "late");
			return;
		}
		if (clock < liftAt) return;
		for (Miner m : miners) {
			if (!m.here() || m.mole) continue;
			Vec3 p = m.body().position();
			boolean in = Math.abs(p.x - cage.x) < 1.7 && Math.abs(p.z - cage.z) < 1.7 && Math.abs(p.y - cage.y) < 1.6;
			int before = m.caged;
			m.caged = in ? m.caged + 1 : 0;
			if (in && m.caged % 20 == 1 || before > 0 && !in) dirty();
			if (m.caged >= STAND) {
				over("crew", "escaped");
				return;
			}
		}
	}

	/** The time of the round ran out. */
	@Override
	public void timeUp(GameState state) {
		if (state == GameState.RUNNING) over("mole", "time");
	}

	void over(String who, String why) {
		if (!winner.isEmpty()) return;
		winner = who;
		reason = why;
		if (sabotage != null) sabotage.clear();
		phase = "over";
		phaseAt = clock;
		for (Miner m : miners) {
			m.known = true;
			if (m.player == null) continue;
			boolean won = m.mole == who.equals("mole");
			PlayerData data = match.data(m.player);
			if (won) data.count("mo_won", 1);
			data.count("mo_right", m.rightVotes);
			hold(m.player, true);
		}
		sum();
		later.clear();
		match.finish(null);
		dirty();
	}

	private CompoundTag result() {
		List<PlayerData> ranking = new ArrayList<>();
		List<Miner> order = new ArrayList<>(miners);
		order.sort(Comparator.comparing((Miner m) -> m.mole != winner.equals("mole")).thenComparing(m -> !m.alive));
		for (Miner m : order) {
			PlayerData data = new PlayerData(m.human() ? m.id : new java.util.UUID(1, m.index));
			PlayerData real = m.human() ? match.data(m.id) : null;
			data.name = m.name;
			data.team = real == null ? -1 : real.team;
			data.stats.put("mo_quests", (int) m.quests.stream().filter(Quest::finished).count());
			data.stats.put("mo_kills", m.kills);
			data.stats.put("mo_right", m.rightVotes);
			data.stats.put("mo_souls", m.soulsFound);
			data.stats.put("mo_mole", m.mole ? 1 : 0);
			ranking.add(data);
		}
		ListTag awards = new ListTag();
		Report.award(awards, "mole_worker", ranking, "mo_quests", 1);
		Report.award(awards, "mole_killer", ranking, "mo_kills", 1);
		Report.award(awards, "mole_nose", ranking, "mo_right", 1);
		Report.award(awards, "mole_soul", ranking, "mo_souls", 1);
		CompoundTag tag = report.write(List.of("mo_quests:writable_book", "mo_kills:iron_pickaxe", "mo_right:paper", "mo_souls:soul_lantern", "mo_mole:netherite_shovel"), ranking, awards);
		tag.putString("winner", winner);
		tag.putString("reason", reason);
		return tag;
	}

	// ---- what players do

	@Override
	public boolean onAction(ServerPlayer player, PlayerData data, ActionPayload action) {
		String what = action.action();
		if (match.gathering()) {
			if (!what.equals("mo_start") || !match.isHost(player)) return false;
			boolean counting = match.timer() > 0;
			match.setTimer(counting ? -1 : 20 * 5);
			if (counting) match.sound(Sounds.DENY, 0.7F, 1);
			return true;
		}
		Miner m = of(player);
		if (m == null || match.state() != GameState.RUNNING || !what.startsWith("mo_")) return false;
		int value = action.value();
		if (phase.equals("meeting")) {
			if (what.equals("mo_vote")) meeting.vote(m, value);
			return true;
		}
		if (what.equals("mo_pick") && m.mole && Set.of("disguise", "bury", "smoke", "shadow").contains(action.target())) m.special = action.target();
		if (what.equals("mo_style") && m.mole && Set.of("random", "pickaxe", "ground", "dynamite", "cart").contains(action.target())) m.style = action.target();
		if (!phase.equals("play") || !m.alive) return true;
		switch (what) {
			case "mo_kill" -> {
				Miner t = m.mole ? aimed(m, value) : null;
				if (t != null && !t.mole) kill(m, t);
			}
			case "mo_special" -> special(m, value);
			case "mo_burrow" -> burrow(m, value);
			case "mo_report" -> {
				Body b = near(m, 5.5);
				if (b != null && !busy(m)) report(m, b);
			}
			case "mo_sab" -> {
				if (m.mole && liftAt < 0) {
					String[] parts = action.target().split(":");
					if (sabotage.start(parts[0], parts.length > 1 ? parts[1] : "")) call();
				}
			}
			default -> {
			}
		}
		return true;
	}

	/** Two apprentices go and see what is broken. */
	void call() {
		if (sabotage.places().isEmpty()) return;
		List<Miner> ready = new ArrayList<>(miners.stream().filter(m -> m.bot != null && m.alive).toList());
		Collections.shuffle(ready, random);
		int humans = (int) miners.stream().filter(m -> m.human() && m.alive && !m.mole).count();
		// With enough players around they take their time, somebody has to give the moles a chance.
		int wait = sabotage.critical() ? humans > 1 ? 20 * 14 : 20 * 5 : 20 * 12;
		for (int i = 0; i < Math.min(2, ready.size()); i++) {
			Miner m = ready.get(i);
			int place = i;
			later(wait + random.nextInt(60), () -> m.bot.call(place));
		}
	}

	@Override
	public boolean useBlock(ServerPlayer player, BlockPos pos) {
		Miner m = of(player);
		if (m == null || !phase.equals("play") || busy(m)) return true;
		if (pos.equals(Town.pos(Town.BELL)) || pos.equals(Town.pos(Town.BELL).below())) {
			bell(m);
			return true;
		}
		for (int i = 0; i < 2; i++) if (pos.distManhattan(Town.pos(i == 0 ? Town.BOOK_LIBRARY : Town.BOOK_HALL)) <= 1) {
			swing(i);
			return true;
		}
		if (sabotage.use(m, pos) || works.gap(m) || works.use(m, pos)) return true;
		BlockState state = level().getBlockState(pos);
		if (state.getBlock() instanceof CraftingTableBlock) return false;
		// Bow, rod and brush also have to work while something is within reach, as long as it does not open by itself.
		return !tool(player.getMainHandItem()) || state.getMenuProvider(level(), pos) != null || state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN)
				|| state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED);
	}

	private static boolean tool(ItemStack stack) {
		return stack.is(net.minecraft.world.item.Items.BOW) || stack.is(net.minecraft.world.item.Items.FISHING_ROD) || stack.is(net.minecraft.world.item.Items.BRUSH);
	}

	/** The wall of books gives way for a few seconds. */
	private void swing(int which) {
		int[][] box = Town.SECRET[which];
		Vec3 middle = Town.vec((box[0][0] + box[1][0]) / 2.0, 1, (box[0][2] + box[1][2]) / 2.0);
		sound(middle, SoundEvents.PISTON_EXTEND, 0.8F, 0.6F);
		sound(middle, SoundEvents.CHISELED_BOOKSHELF_PICKUP, 1, 0.7F);
		for (int step = 0; step < 2; step++) {
			boolean open = step == 0;
			later(open ? 6 : 6 + 20 * 5, () -> {
				for (BlockPos p : BlockPos.betweenClosed(Town.pos(box[0]), Town.pos(box[1]))) level().setBlock(p, open ? Blocks.AIR.defaultBlockState() : ground.original(p), Ground.FLAGS);
				if (!open) sound(middle, SoundEvents.PISTON_CONTRACT, 0.8F, 0.6F);
			});
		}
	}

	@Override
	public boolean allowUse(ServerPlayer player, ItemStack stack, BlockState block) {
		// Only real tools do something by themselves.
		return stack.isEmpty() || !block.isAir() && block.getBlock() instanceof CraftingTableBlock || tool(stack);
	}

	@Override
	public boolean allowPlace(ServerPlayer player, BlockPos pos) {
		return false;
	}

	@Override
	public boolean allowDrop(ServerPlayer player) {
		return false;
	}

	@Override
	public boolean allowBreak(ServerPlayer player, BlockPos pos, BlockState state) {
		Miner m = of(player);
		return m != null && phase.equals("play") && !busy(m) && (sabotage.rubble(pos) || works.mayBreak(m, pos, state));
	}

	@Override
	public void onBlockBroken(ServerPlayer player, BlockPos pos, BlockState state) {
		Miner m = of(player);
		if (m == null || !phase.equals("play")) return;
		if (sabotage.rubble(pos)) sabotage.dug(pos.immutable());
		else works.broken(m, pos, state);
	}

	@Override
	public List<ItemStack> drops(ServerPlayer player, BlockState state, BlockPos pos, ItemStack tool, List<ItemStack> drops) {
		return List.of();
	}

	@Override
	public int experience(ServerPlayer player, int amount) {
		return 0;
	}

	@Override
	public void onKill(ServerPlayer player, LivingEntity victim, DamageSource source) {
		Miner m = of(player);
		if (m != null && works != null) works.killed(m, victim);
	}

	@Override
	public void onStat(ServerPlayer player, Stat<?> stat, int amount) {
		if (stat != Stats.CUSTOM.get(Stats.FISH_CAUGHT)) return;
		Miner m = of(player);
		if (m != null && works != null) works.caught(m);
	}

	@Override
	public boolean allowHurt(ServerPlayer player, DamageSource source) {
		return false;
	}

	@Override
	public boolean allowDeath(ServerPlayer player, DamageSource source) {
		player.setHealth(player.getMaxHealth());
		return false;
	}

	@Override
	public float exhaustion(ServerPlayer player, float amount) {
		return 0;
	}

	/** Clicks on creatures have to arrive here before the game makes something of them. */
	public static void init() {
		net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
			MoleMode mode = modeOf(player);
			if (mode == null) return InteractionResult.PASS;
			Miner m = mode.of((Entity) player);
			if (hand == InteractionHand.MAIN_HAND && m != null && mode.phase.equals("play") && !mode.busy(m) && !mode.life.ride(m, target)) mode.works.use(m, target);
			return InteractionResult.FAIL;
		});
		net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player, level, hand) -> {
			MoleMode mode = modeOf(player);
			Miner m = mode == null || hand != InteractionHand.MAIN_HAND ? null : mode.of((Entity) player);
			return m != null && mode.phase.equals("play") && !mode.busy(m) && mode.works.gap(m) ? InteractionResult.SUCCESS_SERVER : InteractionResult.PASS;
		});
		net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
			MoleMode mode = modeOf(player);
			return mode == null || target instanceof net.minecraft.world.entity.monster.Silverfish ? InteractionResult.PASS : InteractionResult.FAIL;
		});
		net.fabricmc.fabric.api.message.v1.ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, type) -> {
			MoleMode mode = modeOf(sender);
			return mode == null || mode.allowChat(sender, message.decoratedContent());
		});
	}

	private static MoleMode modeOf(net.minecraft.world.entity.player.Player player) {
		if (!(player instanceof ServerPlayer p)) return null;
		Match match = Match.of(p);
		return match != null && match.mode() instanceof MoleMode mode ? mode : null;
	}

	void greet(net.minecraft.world.entity.npc.villager.Villager v) {
		works.greet(v);
	}

	// ---- for trying things out

	/** Shortcuts of the test command. */
	public boolean test(ServerPlayer player, String what, String detail) {
		Miner m = of(player);
		if (m == null) return false;
		switch (what) {
			case "role" -> {
				for (Miner o : miners) if (o != m) o.mole = false;
				m.mole = detail.equals("mole");
				m.job = detail.equals("guard") || detail.equals("medic") ? detail : "";
				if (!m.mole) miners.stream().filter(o -> o != m && o.alive).findFirst().ifPresent(o -> o.mole = true);
			}
			case "quest" -> {
				if (!Quest.ALL.contains(detail)) return false;
				m.quests.clear();
				m.quests.add(Quest.of(detail, 0, random));
				works.renew(m);
			}
			case "step" -> {
				Quest q = m.open();
				if (q != null) works.complete(m, q);
			}
			case "calm" -> {
				for (Miner o : miners) if (o != m) o.killAt = Integer.MAX_VALUE;
				sabotage.clear();
				sabotage.readyAt = Integer.MAX_VALUE;
			}
			case "ready" -> {
				m.killAt = m.specialAt = clock;
				bellAt = clock;
				sabotage.readyAt = sabotage.doorsAt = clock;
			}
			case "sabotage" -> {
				sabotage.clear();
				sabotage.readyAt = clock;
				sabotage.start(detail, "hall");
			}
			case "kill" -> {
				Miner victim = detail.equals("me") ? m : miners.stream().filter(o -> o != m && o.alive && !o.mole).findFirst().orElse(null);
				Miner killer = detail.equals("me") ? miners.stream().filter(o -> o != m && o.alive).findFirst().orElse(null) : m;
				if (victim == null || killer == null) return false;
				if (!detail.equals("me") && !detail.isEmpty()) killer.style = detail;
				if (killer.bot != null) killer.bot.put(Town.local(player.position()).add(1.6, 0, 0), 90);
				else victim.bot.put(Town.local(player.position().add(player.getForward().multiply(1, 0, 1).normalize().scale(1.7))), player.getYRot());
				killer.killAt = 0;
				return kill(killer, victim);
			}
			case "special" -> {
				if (!detail.isEmpty()) m.special = detail;
				m.specialAt = clock;
				special(m, -1);
			}
			case "bring" -> {
				Miner other = miners.stream().filter(o -> o != m && o.bot != null && o.alive && o.mole == detail.equals("mole")).findFirst().orElse(null);
				if (other == null) return false;
				other.bot.put(Town.local(player.position().add(player.getForward().multiply(1, 0, 1).normalize().scale(2))), player.getYRot() + 180);
			}
			case "report" -> {
				if (!phase.equals("play")) return false;
				meet(m, miners.stream().filter(o -> !o.alive).findFirst().orElse(null));
			}
			case "finale" -> {
				for (Miner o : miners) if (o != m && o.alive && (o.mole == m.mole || !m.mole && miners.stream().filter(x -> x.mole && x.alive).count() > 1)) die(o, "killed");
				if (!m.mole) for (Miner o : miners) if (o != m && !o.mole && o.alive) die(o, "killed");
			}
			case "win" -> over(detail.isEmpty() ? "crew" : detail, detail.equals("mole") ? "killed" : "quests");
			default -> {
				return false;
			}
		}
		sum();
		dirty();
		return true;
	}

	// ---- what everybody gets to see

	@Override
	public void write(CompoundTag tag, ServerPlayer viewer, PlayerData data) {
		if (match.state() == GameState.WORLD_PREPARATION) {
			tag.putFloat("built", ground.progress());
			return;
		}
		if (match.state() == GameState.FINISHED || match.state() == GameState.CEREMONY) tag.put("result", result());
		Miner me = of(data);
		boolean over = !winner.isEmpty(), mole = me != null && me.mole, ghost = me != null && !me.alive;
		CompoundTag t = Tags.of("phase", phase, "since", phaseAt, "now", clock, "me", me == null ? -1 : me.index);
		if (phase.equals("sky")) {
			int humans = match.participants().size(), extra = apprentices(humans);
			t.putInt("humans", humans);
			t.putInt("bots", extra);
			t.putInt("moles", moles(Math.max(1, humans + extra)));
			tag.put("mole", t);
			return;
		}
		List<CompoundTag> people = new ArrayList<>();
		for (Miner m : miners) {
			CompoundTag p = Tags.of("name", m.name, "color", m.color, "bot", !m.human());
			if (m.human()) p.putIntArray("id", UUIDUtil.uuidToIntArray(m.id));
			if (m.body() != null) p.putInt("entity", m.body().getId());
			// Nobody learns from this that somebody is missing.
			p.putBoolean("alive", m.alive || !(m.known || ghost || over || m == me));
			if (over || m == me || mole && m.mole || ghost) p.putBoolean("mole", m.mole);
			if ((over || m == me || ghost) && !m.job.isEmpty()) p.putString("job", m.job);
			if (m.looks != null && m.alive && !m.masked) p.putInt("as", m.looks.index);
			if (m.alive && (m.net >= 0 || m.shadowUntil > 0)) p.putBoolean("hidden", true);
			if (m.crate && m.alive) p.putBoolean("crate", true);
			if (m.caged > 0) p.putInt("caged", m.caged);
			people.add(p);
		}
		Tags.put(t, "people", people);
		String bar = match.settings.get("mo_bar");
		t.putFloat("bar", over || bar.equals("always") ? (float) total : bar.equals("meetings") && phase.equals("meeting") ? (float) total : -1);
		List<CompoundTag> found = new ArrayList<>();
		for (Body b : bodies) found.add(Tags.of("who", b.victim.index, "at", b.at, "yaw", b.yaw));
		Tags.put(t, "bodies", found);
		if (sabotage != null) t.put("sab", sabotage.write(mole));
		if (meeting != null) t.put("meeting", meeting.write(me));
		if (liftAt >= 0) t.put("finale", Tags.of("lift", liftAt, "until", escapeUntil));
		if (over) Tags.put(Tags.put(t, "winner", winner), "reason", reason);
		t.putInt("bellAt", bellAt);
		t.putInt("count", (int) miners.stream().filter(m -> m.mole).count());
		if (me != null) {
			List<CompoundTag> quests = new ArrayList<>();
			for (Quest q : me.quests) {
				CompoundTag c = Tags.of("id", q.id, "step", q.step, "steps", q.steps.size(), "done", q.finished());
				if (!q.finished()) {
					Tags.put(Tags.put(Tags.put(c, "progress", q.progress), "goal", q.now().goal()), "item", q.now().item());
					c.putString("kind", q.now().kind());
					if (q.readyAt >= 0) c.putInt("ready", q.readyAt);
					List<int[]> at = new ArrayList<>();
					for (int i = 0; i < q.now().places().length; i++) if (!q.done.contains(i)) at.add(q.now().places()[i]);
					Tags.put(c, "at", at);
				}
				quests.add(c);
			}
			Tags.put(t, "quests", quests);
			t.putInt("bells", me.bells);
			t.putString("cause", me.cause);
			if (!me.job.isEmpty()) t.putBoolean("spent", me.spent);
			if (me.shield) t.putBoolean("shield", true);
			if (me.mole) {
				t.putInt("killAt", me.killAt);
				t.putInt("specialAt", me.specialAt);
				t.putString("special", me.special);
				t.putString("style", me.style);
				if (me.net >= 0) t.putIntArray("hole", new int[] {me.net, me.hole});
				if (me.looks != null) t.putInt("looksUntil", me.looksUntil);
				if (me.shadowUntil > 0) t.putInt("shadowUntil", me.shadowUntil);
			}
			if (!me.alive) {
				List<int[]> souls = new ArrayList<>();
				for (int s : me.souls) souls.add(SOULS[s]);
				Tags.put(t, "souls", souls);
			}
		}
		tag.put("mole", t);
	}
}
