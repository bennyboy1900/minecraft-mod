package dev.lockout.quiz.arena;

import dev.lockout.Sounds;
import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Hall;
import dev.lockout.quiz.Props;
import dev.lockout.quiz.Show;
import dev.lockout.quiz.Site;
import dev.lockout.quiz.Stagecraft;
import dev.lockout.quiz.Studio;
import dev.lockout.quiz.Tags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A game with real players in the hall behind the gates. The same class serves the big games for everybody and the
 * dares of a single candidate. Nobody ever dies here: whoever would, comes back after a moment.
 */
public abstract class Game {
	protected Show show;
	protected ServerLevel level;
	/** The hall. Blocks and positions are relative to the middle of its floor. */
	protected Site site;
	protected Random random;
	public final List<Candidate> players = new ArrayList<>();
	/** What everybody has achieved so far. */
	public final Map<Candidate, Integer> score = new LinkedHashMap<>();
	protected final List<Entity> things = new ArrayList<>();
	/** Those who are out for a moment, and until when. */
	private final Map<Candidate, Integer> away = new LinkedHashMap<>();
	/** Nothing can happen to them until then. */
	private final Map<Candidate, Integer> safe = new LinkedHashMap<>();
	private final Map<Candidate, String> notes = new LinkedHashMap<>();
	protected int age;
	private boolean started, stopped;
	/** One candidate has to keep a promise: this many, or this many seconds. 0 in games for everybody. */
	public int target;
	protected boolean failed;

	// ---- what a game has to say about itself

	public abstract Stagecraft set();

	/** Ticks until it is over at the latest. */
	public abstract int length();

	/** Where somebody starts and comes back to, in the hall. */
	protected abstract Vec3 spawn(int index, int count);

	protected Vec3 look() {
		return Vec3.ZERO;
	}

	/** Fills the pockets. Called at the start and after every return. */
	protected void equip(Candidate c, ServerPlayer p) {
	}

	protected void begin() {
	}

	protected void run() {
	}

	public boolean over() {
		return false;
	}

	/** Everybody has seen how it ended. */
	public final boolean done() {
		return age >= length() || over() || target > 0 && (failed || success());
	}

	public boolean success() {
		return !failed && players.stream().anyMatch(c -> score(c) >= target);
	}

	/** What a decent player reaches. Measures somebody who has nobody to compete with. */
	public int par() {
		return 10;
	}

	/** Leaves something behind for the titles at the end of the show. */
	public void stat(Candidate c) {
	}

	/** What the bid counts, or empty. */
	String counted = "";

	public String unit() {
		return counted.isEmpty() ? "Punkte" : counted;
	}

	public GameType type() {
		return GameType.ADVENTURE;
	}

	/** Below this height somebody has fallen out. */
	protected double floor() {
		return -12;
	}

	protected boolean hurts(Candidate c, ServerPlayer p, DamageSource source) {
		return false;
	}

	protected void onHit(Candidate c, ServerPlayer p, DamageSource source, float damage) {
	}

	/** They fell or would have died. */
	protected void onDown(Candidate c, ServerPlayer p) {
		if (target > 0) failed = true;
		else back(c, 40);
	}

	public void onKill(Candidate c, LivingEntity victim) {
	}

	/** @return true when the click meant something */
	public boolean onUse(Candidate c, ServerPlayer p, Entity target) {
		return false;
	}

	public boolean onUseBlock(Candidate c, ServerPlayer p, BlockPos pos, BlockState state) {
		return false;
	}

	/** Hitting. @return false to forbid it */
	public boolean onAttack(Candidate c, ServerPlayer p, Entity target) {
		return !(target instanceof ServerPlayer);
	}

	/** @return true when the block may go */
	public boolean onBreak(Candidate c, ServerPlayer p, BlockPos pos, BlockState state) {
		return false;
	}

	public boolean mayPlace(Candidate c, ServerPlayer p, BlockPos pos) {
		return false;
	}

	/** Small line of text for the head-up display of one player, for example their order. */
	protected String goal(Candidate c) {
		return "";
	}

	protected List<String> goalIcons(Candidate c) {
		return List.of();
	}

	// ---- life of a game

	public void prepare(Show show, List<Candidate> who) {
		this.show = show;
		level = show.level;
		site = show.hall.site();
		random = show.random;
		players.clear();
		players.addAll(who);
		who.forEach(c -> score.put(c, 0));
	}

	/** Brings everybody to their place. They cannot move until {@link #start()}. */
	public void enter() {
		for (Candidate c : players) bring(c);
		begin();
	}

	private void bring(Candidate c) {
		ServerPlayer p = show.player(c);
		if (p == null) return;
		p.stopRiding();
		Vec3 at = spawn(players.indexOf(c), players.size()), look = look();
		p.teleportTo(level, 0.5 + at.x, Studio.HALL.getY() + at.y, Studio.HALL.getZ() + 0.5 + at.z, java.util.Set.of(), Studio.yawTo(at, look), 0, true);
		p.setDeltaMovement(Vec3.ZERO);
		p.fallDistance = 0;
		refresh(p);
		p.getInventory().clearContent();
		equip(c, p);
		// The number keys were answers a moment ago, now they are the hotbar again.
		p.getInventory().setSelectedSlot(0);
		p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket(0));
	}

	private static void refresh(ServerPlayer p) {
		p.setHealth(p.getMaxHealth());
		p.getFoodData().setFoodLevel(20);
		p.getFoodData().setSaturation(5);
		p.setRemainingFireTicks(0);
		p.setTicksFrozen(0);
		p.setAirSupply(p.getMaxAirSupply());
		p.removeAllEffects();
	}

	public void start() {
		started = true;
	}

	public boolean running() {
		return started && !stopped;
	}

	public final void tick() {
		if (!running()) {
			// Nobody runs off before the signal.
			for (Candidate c : players) {
				ServerPlayer p = show.player(c);
				if (p == null || stopped) continue;
				Vec3 at = spawn(players.indexOf(c), players.size());
				if (p.position().distanceToSqr(Hall.at(at.x, at.y, at.z)) > 2.5 && p.getVehicle() == null) bring(c);
			}
			return;
		}
		age++;
		for (Candidate c : players) {
			ServerPlayer p = show.player(c);
			if (p == null) continue;
			Integer until = away.get(c);
			if (until != null) {
				if (age < until) continue;
				away.remove(c);
				bring(c);
				safe.put(c, age + 30);
			} else if (p.getY() < Studio.HALL.getY() + floor()) {
				onDown(c, p);
			}
		}
		run();
	}

	public void stop() {
		stopped = true;
	}

	/** Removes everything and brings the players home. */
	public void end() {
		stopped = true;
		things.forEach(Entity::discard);
		things.clear();
		for (Candidate c : players) {
			ServerPlayer p = show.player(c);
			if (p == null) continue;
			p.stopRiding();
			p.getInventory().clearContent();
			refresh(p);
			show.seat(p);
		}
		show.hall.sweepHall();
	}

	// ---- players

	/** Out for some ticks, then back at the start. */
	protected void back(Candidate c, int ticks) {
		if (away.containsKey(c)) return;
		ServerPlayer p = show.player(c);
		if (p == null) return;
		p.setDeltaMovement(Vec3.ZERO);
		p.fallDistance = 0;
		refresh(p);
		away.put(c, age + Math.max(1, ticks));
		Props.puff(level, net.minecraft.core.particles.ParticleTypes.POOF, p.position().add(0, 1, 0), 20, 0.3, 0.05);
		// They wait above the middle and see the others.
		Vec3 up = Hall.at(0, 16, 20);
		p.teleportTo(level, up.x, up.y, up.z, java.util.Set.of(), 180, 35, true);
	}

	public boolean isAway(Candidate c) {
		return away.containsKey(c);
	}

	protected boolean isSafe(Candidate c) {
		return safe.getOrDefault(c, 0) > age;
	}

	protected void protect(Candidate c, int ticks) {
		safe.put(c, age + ticks);
	}

	/** Those who are standing in the arena right now. */
	protected List<Candidate> alive() {
		return players.stream().filter(c -> !away.containsKey(c) && show.player(c) != null).toList();
	}

	protected ServerPlayer body(Candidate c) {
		return show.player(c);
	}

	protected void add(Candidate c, int points) {
		score.merge(c, points, Integer::sum);
		ServerPlayer p = show.player(c);
		if (p != null) show.match.sound(p, points > 0 ? Sounds.QZ_PLING : Sounds.QZ_NOPE, 0.9F, points > 1 ? 1.35F : 1);
		if (points != 0) pop(c, points > 0 ? "+" + points : Integer.toString(points), points > 0 ? 0x6BD65F : 0xFF6B5E);
		show.dirty();
	}

	public int score(Candidate c) {
		return score.getOrDefault(c, 0);
	}

	/** A short word in the middle of the screen of one player. */
	protected void pop(Candidate c, String text, int color) {
		ServerPlayer p = show.player(c);
		if (p != null) show.match.effect(p, "quiz", Tags.of("what", "pop", "text", text, "color", color));
	}

	protected void popAll(String text, int color) {
		show.effect("pop", "text", text, "color", color);
	}

	protected void note(Candidate c, String text) {
		if (!text.equals(notes.put(c, text))) show.dirty();
	}

	// ---- things

	protected Vec3 at(double x, double y, double z) {
		return Hall.at(x, y, z);
	}

	/** The other way round: where something is in the hall. */
	protected Vec3 local(Vec3 pos) {
		return pos.subtract(0.5, Studio.HALL.getY(), Studio.HALL.getZ() + 0.5);
	}

	protected BlockPos local(BlockPos pos) {
		return pos.subtract(Studio.HALL);
	}

	protected <T extends Entity> T keep(T entity) {
		things.add(entity);
		return entity;
	}

	protected <T extends Mob> T mob(String type, double x, double y, double z) {
		@SuppressWarnings("unchecked")
		T mob = (T) Props.spawn(level, Props.mobType(type), at(x, y, z), random.nextInt(360));
		return keep(mob);
	}

	protected Entity show(String item, double x, double y, double z, double size) {
		return keep(Props.itemDisplay(level, item, at(x, y, z), size));
	}

	protected Entity showBlock(String block, double x, double y, double z, double sx, double sy, double sz) {
		return keep(Props.blockDisplay(level, block, at(x, y, z), sx, sy, sz));
	}

	protected Entity showText(String text, double x, double y, double z, double size, int color) {
		return keep(Props.textDisplay(level, text, at(x, y, z), size, color));
	}

	/** Moves a display smoothly, or anything else at once. */
	protected void move(Entity e, double x, double y, double z) {
		Vec3 p = at(x, y, z);
		e.snapTo(p.x, p.y, p.z, e.getYRot(), e.getXRot());
	}

	protected void noise(double x, double y, double z, String sound, double volume, double pitch) {
		Props.sound(level, at(x, y, z), sound, volume, pitch);
	}

	/** First thing a projectile touches on its way in this tick, so that fast ones do not slip through. */
	protected static boolean touches(Projectile shot, AABB box) {
		Vec3 from = new Vec3(shot.xo, shot.yo, shot.zo), to = shot.position().add(shot.getDeltaMovement());
		return box.contains(shot.position()) || box.contains(from) || box.clip(from, to).isPresent();
	}

	protected <T extends Entity> List<T> all(Class<T> type) {
		return level.getEntitiesOfClass(type, new AABB(-33, Studio.HALL.getY() - 28, Studio.HALL.getZ() - 33, 33, Studio.HALL.getY() + 41, Studio.HALL.getZ() + 33));
	}

	protected Candidate owner(Projectile shot) {
		return shot.getOwner() instanceof ServerPlayer p ? show.of(p) : null;
	}

	/** "iron_sword", "arrow*32", "bow{power:3,infinity:1}". Nothing here wears out. */
	public static ItemStack item(ServerLevel level, String spec) {
		String id = spec.replaceAll("[*{].*", "");
		ItemStack stack = Props.stack(id);
		int star = spec.indexOf('*');
		if (star > 0) stack.setCount(Integer.parseInt(spec.substring(star + 1).replaceAll("[{].*", "")));
		int brace = spec.indexOf('{');
		if (brace > 0) {
			var lookup = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
			for (String part : spec.substring(brace + 1, spec.length() - 1).split(",")) {
				String[] p = part.split(":");
				if (p[0].equals("breaks")) continue;
				stack.enchant(lookup.getOrThrow(ResourceKey.create(Registries.ENCHANTMENT, Identifier.parse(p[0]))), Integer.parseInt(p[1]));
			}
		}
		if (stack.isDamageableItem() && !spec.contains("breaks")) stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
		return stack;
	}

	/** Puts a list of things where they belong: armour on, shields in the other hand, everything else in the hotbar. */
	protected void give(ServerPlayer p, String kit) {
		if (kit.isEmpty()) return;
		for (String spec : kit.split(" ")) {
			if (spec.startsWith("effect:")) {
				String[] e = spec.split(":");
				p.addEffect(new MobEffectInstance(BuiltInRegistries.MOB_EFFECT.get(Identifier.parse(e[1])).orElseThrow(), length() + 100, Integer.parseInt(e[2]) - 1, true, false));
				continue;
			}
			ItemStack stack = item(level, spec);
			var equippable = stack.get(DataComponents.EQUIPPABLE);
			EquipmentSlot slot = equippable == null ? null : equippable.slot();
			if (stack.is(net.minecraft.world.item.Items.SHIELD)) p.setItemSlot(EquipmentSlot.OFFHAND, stack);
			else if (slot != null && slot.isArmor() && p.getItemBySlot(slot).isEmpty()) p.setItemSlot(slot, stack);
			else p.getInventory().add(stack);
		}
	}

	/** Survival counts in seconds. */
	protected void clock() {
		if (age % 20 == 0) for (Candidate c : alive()) {
			score.merge(c, 1, Integer::sum);
			show.dirty();
		}
	}

	protected void sweepItems() {
		if (age % 20 == 0) all(net.minecraft.world.entity.item.ItemEntity.class).forEach(Entity::discard);
	}

	/** Whoever leaves the field is carried back a little. */
	protected void fence(double radius) {
		for (Candidate c : alive()) {
			ServerPlayer p = body(c);
			Vec3 me = local(p.position());
			if (Math.hypot(me.x, me.z) <= radius) continue;
			Vec3 back = me.multiply(1, 0, 1).normalize().scale(-0.55);
			dev.lockout.game.Abilities.push(p, new Vec3(back.x, Math.max(0.1, p.getDeltaMovement().y), back.z));
		}
	}

	protected void push(ServerPlayer p, Vec3 way, double strength, double up) {
		Vec3 flat = way.multiply(1, 0, 1);
		if (flat.lengthSqr() < 1e-6) flat = new Vec3(0, 0, 1);
		flat = flat.normalize().scale(strength);
		dev.lockout.game.Abilities.push(p, p.getDeltaMovement().scale(0.4).add(flat.x, up, flat.z));
	}

	protected void feet(Candidate c, String sound, double pitch) {
		ServerPlayer p = body(c);
		if (p != null) Props.sound(level, p.position(), sound, 1, pitch);
	}

	protected boolean allies(Candidate a, Candidate b) {
		return show.teams() && a.team == b.team;
	}

	/** Under a player: the block they stand on, in the hall. */
	protected BlockPos under(ServerPlayer p) {
		return local(BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ()));
	}

	/** A monster with everything it needs. "zombie", "zombie@baby", "skeleton", "vindicator", "slime@2". */
	protected Mob foe(String spec, double x, double y, double z) {
		String[] p = spec.split("@");
		Mob mob = mob(p[0], x, y, z);
		String extra = p.length > 1 ? p[1] : "";
		switch (p[0]) {
			case "skeleton", "stray", "bogged" -> mob.setItemSlot(EquipmentSlot.MAINHAND, Props.stack("bow"));
			case "pillager" -> mob.setItemSlot(EquipmentSlot.MAINHAND, Props.stack("crossbow"));
			case "vindicator" -> mob.setItemSlot(EquipmentSlot.MAINHAND, Props.stack("iron_axe"));
			case "wither_skeleton" -> mob.setItemSlot(EquipmentSlot.MAINHAND, Props.stack("stone_sword"));
			case "piglin_brute" -> mob.setItemSlot(EquipmentSlot.MAINHAND, Props.stack("golden_axe"));
			case "zombified_piglin" -> mob.setItemSlot(EquipmentSlot.MAINHAND, Props.stack("golden_sword"));
			default -> {
			}
		}
		if (extra.equals("baby")) mob.setBaby(true);
		else if (extra.equals("armored")) {
			mob.setItemSlot(EquipmentSlot.HEAD, Props.stack("iron_helmet"));
			mob.setItemSlot(EquipmentSlot.CHEST, Props.stack("iron_chestplate"));
		} else if (mob instanceof net.minecraft.world.entity.monster.cubemob.Slime slime) slime.setSize(extra.isEmpty() ? 2 : Integer.parseInt(extra), true);
		for (EquipmentSlot slot : EquipmentSlot.values()) mob.setDropChance(slot, 0);
		return mob;
	}

	/** Lets monsters go for the players, also when they have lost sight of them. */
	protected void hunt(java.util.Collection<? extends Mob> foes) {
		if (age % 10 != 0) return;
		for (Mob mob : foes) {
			if (mob.getTarget() instanceof ServerPlayer t && t.level() == level && !isAway(show.of(t))) continue;
			ServerPlayer near = null;
			for (Candidate c : alive()) if (near == null || body(c).distanceToSqr(mob) < near.distanceToSqr(mob)) near = body(c);
			mob.setTarget(near);
			if (near != null && mob instanceof net.minecraft.world.entity.NeutralMob angry) angry.setTimeToRemainAngry(400);
			// It neither sees nor cares, somebody has to make it angry.
			if (near != null && mob instanceof net.minecraft.world.entity.monster.warden.Warden warden) {
				warden.increaseAngerAt(near, 150, false);
				warden.setAttackTarget(near);
			}
		}
	}

	/** A place on a circle around the middle. */
	protected static Vec3 circle(double angle, double radius, double y) {
		return new Vec3(Math.sin(angle) * radius, y, Math.cos(angle) * radius);
	}

	protected static Vec3 circle(int index, int count, double radius, double y) {
		return circle(index * Math.PI * 2 / Math.max(1, count), radius, y);
	}

	// ---- for the round that runs it

	public final boolean allowHurt(Candidate c, ServerPlayer p, DamageSource source) {
		return running() && !away.containsKey(c) && !isSafe(c) && hurts(c, p, source);
	}

	public final void hit(Candidate c, ServerPlayer p, DamageSource source, float damage) {
		if (running()) onHit(c, p, source, damage);
	}

	public final void down(Candidate c, ServerPlayer p) {
		if (running() && !away.containsKey(c)) onDown(c, p);
	}

	/** What the head-up display of a player shows. */
	public CompoundTag hud(Candidate c, int left) {
		CompoundTag tag = Tags.of("left", left, "score", score(c), "goal", goal(c), "icons", goalIcons(c), "note", notes.getOrDefault(c, ""), "away", away.containsKey(c) ? Math.max(0, away.get(c) - age) : 0, "running", running());
		return tag;
	}
}
