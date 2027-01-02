package dev.lockout.events;

import com.mojang.math.Transformation;
import dev.lockout.Sounds;
import dev.lockout.core.Spell;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;
import java.util.function.Supplier;

import static dev.lockout.events.Bender.flat;
import static dev.lockout.events.Bender.floor;
import static dev.lockout.events.Bender.near;
import static dev.lockout.events.Bender.solid;

/** What each {@link Spell} does. When one may be cast, and who has found which, is up to {@link Spells}. */
abstract class Magic extends VoiceEvent {
	/** Something that is under way. */
	private static final class Work {
		final IntPredicate step;
		final Runnable end;
		int age;

		Work(IntPredicate step, Runnable end) {
			this.step = step;
			this.end = end;
		}
	}

	private record Trace(ServerLevel level, Vec3 at, float health, int time) {
	}

	/** Another size for a while. */
	private record Form(boolean giant, int since, int until) {
	}

	/** Ticks until somebody has their new size. */
	private static final int GROWTH = 14;
	private static final int SHIELD = 160;
	private static final int BODY = 280, STRONG = 240, REWIND = 100;
	private static final int[] COLORS = {0xFF5A5A, 0xFFC83D, 0x6FE06A, 0x5AB8FF, 0xC77DFF, 0xFF8AD8};
	/** A melody one can dance to, in half tones above the lowest note. */
	private static final int[] TUNE = {12, 12, 15, 12, 17, 12, 10, 12, 19, 12, 20, 19, 15, 12, 19, 24};

	private final List<Work> works = new ArrayList<>(), fresh = new ArrayList<>();
	private final Map<UUID, Deque<Trace>> traces = new HashMap<>();
	private final Map<UUID, Form> forms = new HashMap<>();
	private final Map<UUID, Integer> strong = new HashMap<>(), hidden = new HashMap<>(), shields = new HashMap<>();
	/** Effects from here, which are gone with the event. */
	private final Map<UUID, Set<Holder<MobEffect>>> effects = new HashMap<>();
	/** Masters the four elements. */
	private final Bender arts = new Bender(null);

	// ------------------------------------------------------------------ time

	@Override
	protected void closed() {
		arts.init(mode, match, def, power);
	}

	@Override
	protected void tick() {
		arts.beat(time);
		works.addAll(fresh);
		fresh.clear();
		works.removeIf(w -> {
			if (w.step.test(++w.age)) return false;
			if (w.end != null) w.end.run();
			return true;
		});
	}

	@Override
	protected void tick(ServerPlayer p) {
		arts.ward(p);
		if (time % 5 == 0 && !p.isSpectator()) {
			Deque<Trace> trace = traces.computeIfAbsent(p.getUUID(), id -> new ArrayDeque<>());
			if (!trace.isEmpty() && trace.getLast().level != p.level()) trace.clear();
			trace.addLast(new Trace(p.level(), p.position(), p.getHealth(), time));
			while (trace.getFirst().time < time - REWIND) trace.removeFirst();
		}
		Form form = forms.get(p.getUUID());
		if (form != null && time >= form.until) shape(p, null);
		else if (form != null) {
			if (time - form.since <= GROWTH) multiply(p, Attributes.SCALE, size(form));
			if (form.giant) stomp(p);
		}
		if (shields.getOrDefault(p.getUUID(), 0) > time) parry(p);
		if (strong.getOrDefault(p.getUUID(), 0) > time && time % 3 == 0) particles(p.level(), new DustParticleOptions(0xFFB02E, 1), p.position().add(0, 1, 0), 3, 0.4, 0);
	}

	/** Whoever dies or changes the world starts as they are. */
	@Override
	protected void join(ServerPlayer p) {
		traces.remove(p.getUUID());
		if (forms.remove(p.getUUID()) != null) shape(p, null);
		strong.remove(p.getUUID());
		hidden.remove(p.getUUID());
		shields.remove(p.getUUID());
		if (time > 0 && p.getActiveEffects().isEmpty()) effects.remove(p.getUUID());
	}

	@Override
	protected void leave(ServerPlayer p) {
		clean(p);
	}

	private void clean(ServerPlayer p) {
		Set<Holder<MobEffect>> mine = effects.remove(p.getUUID());
		if (mine != null) mine.forEach(p::removeEffect);
		if (forms.remove(p.getUUID()) != null) BodyEvents.free(p);
	}

	@Override
	protected void stop() {
		works.addAll(fresh);
		fresh.clear();
		for (Work w : works) if (w.end != null) w.end.run();
		works.clear();
		// It only exists once everybody is through the menu.
		if (arts.match != null) arts.finish();
		for (ServerPlayer p : match.online()) {
			clean(p);
			featherLanding(p, 200);
		}
	}

	/** @param step gets the ticks since the beginning, 1 first, and says whether it goes on. @param end also when the event stops before */
	private void during(IntPredicate step, Runnable end) {
		fresh.add(new Work(step, end));
	}

	private void later(int ticks, Runnable action) {
		during(t -> {
			if (t < ticks) return true;
			action.run();
			return false;
		}, null);
	}

	private boolean here(ServerPlayer p, ServerLevel level) {
		return p.isAlive() && !p.isRemoved() && p.level() == level && !p.isSpectator();
	}

	/** No fall of theirs counts for so long, not even as a flinch. */
	private void lightly(ServerPlayer p, int ticks) {
		featherLanding(p, ticks);
		during(t -> {
			p.resetFallDistance();
			return t < ticks && p.isAlive() && !p.isRemoved();
		}, null);
	}

	// ------------------------------------------------------------------ questions of the game

	@Override
	protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		// Magic moves the ground and the size of everybody, that should not cost anything.
		if (source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.FALLING_BLOCK)) return 0;
		if (arts.warded(p)) return amount * 0.15F;
		if (shields.getOrDefault(p.getUUID(), 0) > time && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			sound(p, SoundEvents.SHIELD_BLOCK, 1, 0.9F + random.nextFloat() * 0.2F);
			return 0;
		}
		// The own bang throws more than it hurts.
		if (source.getEntity() == p) amount *= 0.3F;
		return spare(p, amount);
	}

	@Override
	protected float damageDealt(ServerPlayer p, LivingEntity victim, DamageSource source, float amount) {
		if (strong.getOrDefault(p.getUUID(), 0) <= time || source.getDirectEntity() != p || victim instanceof ServerPlayer || amount <= 0) return amount;
		// Only what the fist does, not what a spell does in the name of the player.
		if (p.distanceTo(victim) > 6 || casting) return amount;
		ServerLevel level = p.level();
		Vec3 way = flat(p);
		later(1, () -> {
			if (!victim.isRemoved()) push(victim, way.scale(2.4).add(0, 0.9, 0));
		});
		farParticles(level, ParticleTypes.EXPLOSION, victim.getBoundingBox().getCenter(), 1, 0, 0);
		particles(level, ParticleTypes.CRIT, victim.getBoundingBox().getCenter(), 24, 0.4, 0.6);
		sound(p, SoundEvents.MACE_SMASH_GROUND, 1, 0.9F);
		quake(level, victim.position(), 0.5F);
		return Math.max(amount, 4) * 3;
	}

	@Override
	protected double visibility(ServerPlayer p) {
		return hidden.getOrDefault(p.getUUID(), 0) > time ? 0.03 : forms.containsKey(p.getUUID()) && !forms.get(p.getUUID()).giant ? 0.4 : 1;
	}

	// ------------------------------------------------------------------ help

	/** True while a spell hits somebody. */
	private boolean casting;

	private void hit(ServerPlayer by, LivingEntity e, double amount, Vec3 motion) {
		casting = true;
		try {
			arts.strike(by, e, amount, motion);
		} finally {
			casting = false;
		}
	}

	private void quake(ServerLevel level, Vec3 at, float hard) {
		CompoundTag tag = at(at);
		tag.putFloat("hard", hard);
		level.players().forEach(p -> show(p, "quake", tag.copy()));
	}

	private void effect(LivingEntity e, Holder<MobEffect> effect, int ticks, int level) {
		e.addEffect(new MobEffectInstance(effect, ticks, level, false, false, true));
		if (e instanceof ServerPlayer p) effects.computeIfAbsent(p.getUUID(), id -> new HashSet<>()).add(effect);
	}

	private static boolean boss(Entity e) {
		return e instanceof EnderDragon || e instanceof WitherBoss || e.is(EntityTypes.WARDEN) || e.is(EntityTypes.ELDER_GUARDIAN);
	}

	/** Somebody a spell may be aimed at. */
	private static boolean victim(ServerPlayer p, Entity e) {
		return e instanceof LivingEntity && e != p && e.isAlive() && !e.isSpectator() && !(e instanceof ArmorStand) && !p.isPassengerOfSameVehicle(e);
	}

	/** Can be enchanted for good: nobody will miss it, and nobody has given it a name. */
	private boolean ordinary(Mob m) {
		return !boss(m) && !(m instanceof AbstractVillager) && !(m instanceof TamableAnimal pet && pet.isTame()) && !m.hasCustomName() && !m.isVehicle() && !m.isPassenger() && !m.isPersistenceRequired() && !owns(m);
	}

	/** Who stands closest to where somebody looks. The voice has no crosshair, so this one is generous. */
	private LivingEntity target(ServerPlayer p, double reach) {
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
		LivingEntity best = null;
		double most = 0;
		for (Entity e : p.level().getEntities(p, p.getBoundingBox().inflate(reach), e -> victim(p, e))) {
			Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
			double far = to.length(), close = to.normalize().dot(look);
			if (far > reach || close < (far < 4 ? 0.75 : 0.93) || !p.hasLineOfSight(e)) continue;
			double score = close - far * 0.002 - (e instanceof Player ? 0.08 : 0);
			if (best != null && score <= most) continue;
			best = (LivingEntity) e;
			most = score;
		}
		return best;
	}

	private static BlockHitResult aim(ServerPlayer p, double reach, ClipContext.Fluid fluid) {
		Vec3 eye = p.getEyePosition();
		return p.level().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(reach)), ClipContext.Block.COLLIDER, fluid, p));
	}

	/** The top block of the ground where somebody looks or where their target stands, never under their own feet. */
	private BlockPos place(ServerPlayer p, double least, double reach) {
		LivingEntity target = target(p, reach);
		Vec3 at = target != null ? target.position() : aim(p, reach, ClipContext.Fluid.NONE).getLocation();
		Vec3 way = at.subtract(p.position()).multiply(1, 0, 1);
		if (way.length() < least) at = new Vec3(p.getX(), at.y, p.getZ()).add(flat(p).scale(least));
		BlockPos found = floor(p.level(), at.x, at.y, at.z, 2, 24);
		return found != null ? found : floor(p.level(), at.x, p.getY(), at.z, 4, 24);
	}

	/** A block that may turn into something else for a while. */
	private boolean soft(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return !state.hasBlockEntity() && state.getDestroySpeed(level, pos) >= 0 && state.isCollisionShapeFullBlock(level, pos) && !state.is(Blocks.END_PORTAL_FRAME);
	}

	/** An item flies there in an arc, and something happens when it arrives. */
	private void send(ServerLevel level, Item item, Vec3 from, Supplier<Vec3> to, int ticks, double arc, float size, ParticleOptions trail, Runnable then) {
		Prop[] prop = {null};
		during(t -> {
			if (prop[0] == null) prop[0] = new Prop(this, level, from, item, size);
			double part = Math.min(1, t / (double) ticks);
			Vec3 at = from.lerp(to.get(), part).add(0, Math.sin(Math.PI * part) * arc, 0);
			prop[0].to(at, new Quaternionf().rotateY(t * 0.55F).rotateX(t * 0.8F), size);
			if (trail != null) farParticles(level, trail, at, 2, 0.06, 0.01);
			if (t < ticks) return true;
			prop[0].burst(12, 0.12);
			if (then != null) then.run();
			return false;
		}, () -> {
			if (prop[0] != null) prop[0].remove();
		});
	}

	/** Where something leaves the hand. */
	private static Vec3 palm(ServerPlayer p) {
		Vec3 way = flat(p);
		return p.getEyePosition().add(p.getLookAngle().scale(0.9)).add(new Vec3(-way.z, 0, way.x).scale(0.35)).add(0, -0.35, 0);
	}

	/** Items circle upwards around somebody and then go into them. */
	private void orbit(ServerPlayer p, Item item, int count, int ticks) {
		ServerLevel level = p.level();
		List<Prop> props = new ArrayList<>();
		during(t -> {
			if (!here(p, level)) return false;
			double part = t / (double) ticks, wide = (0.9 + p.getBbWidth() * 0.6) * Math.min(1, (1 - part) * 3.5);
			for (int i = 0; i < count; i++) {
				double a = t * 0.4 + Math.PI * 2 * i / count;
				Vec3 at = p.position().add(Math.cos(a) * wide, p.getBbHeight() * (0.1 + 0.75 * part), Math.sin(a) * wide);
				if (t == 1) props.add(new Prop(this, level, at, item, 0.6F));
				// Flat side towards the middle, so that whoever is in there sees more than an edge.
				props.get(i).to(at, new Quaternionf().rotateY((float) (Math.PI / 2 - a)), 0.6F);
			}
			if (t < ticks) return true;
			props.forEach(o -> o.burst(7, 0.1));
			return false;
		}, () -> props.forEach(Prop::remove));
	}

	/** One big item floats above somebody's head. */
	private void hover(ServerPlayer p, Item item, int ticks, float size, float spin) {
		ServerLevel level = p.level();
		Prop[] prop = {null};
		during(t -> {
			if (!here(p, level)) return false;
			Vec3 at = p.position().add(0, p.getBbHeight() + 0.35 + size * 0.5 + Math.sin(t * 0.25) * 0.08, 0);
			if (prop[0] == null) prop[0] = new Prop(this, level, at, item, 0.1F);
			prop[0].to(at, new Quaternionf().rotateY((float) Math.toRadians(-p.getYRot()) + t * spin), size * Math.min(1, t / 5F));
			return t < ticks;
		}, () -> {
			if (prop[0] != null) prop[0].burst(14, 0.12);
		});
	}

	/** A block that turns above somebody's head. */
	private void hover(ServerPlayer p, BlockState state, int ticks, float size) {
		ServerLevel level = p.level();
		Lump[] lump = {null};
		during(t -> {
			if (!here(p, level)) return false;
			Vec3 at = p.position().add(0, p.getBbHeight() + 0.4 + size * 0.5 + Math.sin(t * 0.2) * 0.08, 0);
			if (lump[0] == null) lump[0] = new Lump(this, level, at, state, size);
			lump[0].to(at, 0, 0.16F, 0, 1);
			return t < ticks;
		}, () -> {
			if (lump[0] == null || lump[0].gone()) return;
			particles(level, dust(state), lump[0].at, 16, size * 0.3, 0.05);
			lump[0].remove();
		});
	}

	/** How the whole body casts it, for everybody who watches. Spells of the elements bring their own. */
	protected final void gesture(ServerPlayer p, Spell spell) {
		int[] how = switch (spell) {
			case FIRE, SNOW, LASER -> new int[]{3, 0, 34};
			case FIREBALL, ROCKET, ARROWS, DEATH, CHICKEN, WEB, BOMB, EXPLOSION, SWAP -> new int[]{3, 0, 12};
			case LAVA, HOLE, TREE, TUNNEL, BRIDGE, TRAMPOLINE -> new int[]{0, 0, 12};
			case THUNDER, METEOR, ANVIL, DAY, NIGHT, FISH, MONEY, FOOD, FIREWORK -> new int[]{0, 1, 24};
			case HEAL, STRONG, GIANT, TINY, INVISIBLE, LIGHT, MAGNET, STOP, AWAY, FLOAT, SHIELD, SPEED, BACK -> new int[]{2, 3, 16};
			case ICE, WATER, LIGHTNING, WIND, TORNADO, QUAKE, ROCK, JUMP, WALL, TOWER -> null;
			default -> new int[0];
		};
		if (how == null) return;
		if (how.length == 0) {
			p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
			return;
		}
		CompoundTag tag = at(p.position());
		tag.putInt("entity", p.getId());
		tag.putInt("element", how[0]);
		tag.putInt("power", how[1]);
		tag.putInt("ticks", how[2]);
		showAll("bend", tag);
	}

	private void puff(ServerPlayer p) {
		CompoundTag tag = at(p.position());
		tag.putInt("entity", p.getId());
		showAll("puff", tag);
	}

	private static void stream(ServerLevel level, ParticleOptions type, Vec3 at, Vec3 way, double speed) {
		level.sendParticles(type, true, true, at.x, at.y, at.z, 0, way.x, way.y, way.z, speed);
	}

	private void line(ServerLevel level, ParticleOptions type, Vec3 from, Vec3 to, double step) {
		double far = from.distanceTo(to);
		for (double d = 0; d < far; d += step) farParticles(level, type, from.lerp(to, d / far), 1, 0.03, 0);
	}

	private Vec3 scatter(double amount) {
		return new Vec3(random.nextGaussian() * amount, random.nextGaussian() * amount, random.nextGaussian() * amount);
	}

	// ------------------------------------------------------------------ all of them

	/** @return false if it came to nothing, because there is no ground, no room or nobody to do it to */
	protected final boolean cast(ServerPlayer p, Spell spell) {
		ServerLevel level = p.level();
		return switch (spell) {
			case FIRE -> fire(p, level);
			case FIREBALL -> fireball(p, level);
			case LAVA -> lava(p, level);
			case ICE -> arts.cast(p, Bender.Element.WATER, Bender.SKILL);
			case SNOW -> snow(p, level);
			case WATER -> water(p, level);
			case LIGHTNING -> lightning(p, level);
			case THUNDER -> thunder(p, level);
			case WIND -> arts.cast(p, Bender.Element.AIR, Bender.PUNCH);
			case TORNADO -> arts.cast(p, Bender.Element.AIR, Bender.SKILL);
			case QUAKE -> arts.shock(p);
			case ROCK -> arts.cast(p, Bender.Element.EARTH, Bender.SKILL);
			case METEOR -> meteor(p, level);
			case LASER -> laser(p, level);
			case ARROWS -> arrows(p, level);
			case EXPLOSION -> explosion(p, level);
			case BOMB -> bomb(p, level);
			case ANVIL -> anvil(p, level);
			case DEATH -> death(p, level);
			case WEB -> web(p, level);
			case HOLE -> hole(p, level);
			case FLY -> fly(p, level);
			case TELEPORT -> teleport(p, level);
			case ROCKET -> rocket(p, level);
			case JUMP -> jump(p);
			case SPEED -> speed(p, level);
			case SWAP -> swap(p, level);
			case BACK -> back(p, level);
			case GIANT -> grow(p, true);
			case TINY -> grow(p, false);
			case INVISIBLE -> invisible(p, level);
			case STRONG -> strong(p, level);
			case HEAL -> heal(p, level);
			case SHIELD -> shield(p, level);
			case STOP -> freeze(p, level);
			case FLOAT -> levitate(p, level);
			case CHICKEN -> chicken(p, level);
			case DANCE -> dance(p, level);
			case MAGNET -> magnet(p, level);
			case AWAY -> away(p, level);
			case HELP -> help(p, level);
			case HORSE -> horse(p, level);
			case HELLO -> hello(p, level);
			case WALL -> arts.cast(p, Bender.Element.EARTH, Bender.GUARD);
			case TOWER -> {
				boolean up = arts.cast(p, Bender.Element.EARTH, Bender.MOVE);
				if (up) lightly(p, 180);
				yield up;
			}
			case BRIDGE -> bridge(p, level);
			case TREE -> tree(p, level);
			case TUNNEL -> tunnel(p, level);
			case LIGHT -> light(p, level);
			case DAY -> clock(p, 1000, true);
			case NIGHT -> clock(p, 14000, false);
			case TRAMPOLINE -> trampoline(p, level);
			case DOENER -> doener(p, level);
			case FOOD -> food(p, level);
			case CAKE -> cake(p, level);
			case MONEY -> money(p, level);
			case FART -> fart(p, level);
			case POOP -> poop(p, level);
			// Becomes another one before it gets here.
			case MAGIC -> false;
			case FISH -> fish(p, level);
			case FIREWORK -> firework(p, level);
			case BEES -> bees(p, level);
		};
	}

	// ------------------------------------------------------------------ out of the hands

	/** Spits fire, and where it lands the ground melts. */
	private boolean fire(ServerPlayer p, ServerLevel level) {
		sound(p, SoundEvents.ENDER_DRAGON_GROWL, 0.35F, 1.7F);
		Set<BlockPos> burnt = new HashSet<>();
		during(t -> {
			if (!here(p, level)) return false;
			Vec3 look = p.getLookAngle(), mouth = p.getEyePosition().add(look.scale(0.6)).add(0, -0.25, 0);
			for (int i = 0; i < 12; i++) stream(level, ParticleTypes.FLAME, mouth, look.add(scatter(0.11)), 0.55 + random.nextDouble() * 0.35);
			if (t % 2 == 0) stream(level, ParticleTypes.LARGE_SMOKE, mouth.add(look.scale(4)), look.add(scatter(0.2)), 0.3);
			if (t % 5 == 1) sound(p, SoundEvents.BLAZE_SHOOT, 0.7F, 0.6F + random.nextFloat() * 0.2F);
			double reach = Math.min(11, 2 + t * 0.9);
			if (t % 5 == 0) for (Entity e : level.getEntities(p, p.getBoundingBox().inflate(reach), e -> victim(p, e))) {
				Vec3 to = e.getBoundingBox().getCenter().subtract(mouth);
				if (to.length() > reach || to.normalize().dot(look) < (to.length() < 3 ? 0.6 : 0.88) || !p.hasLineOfSight(e)) continue;
				hit(p, (LivingEntity) e, 3, look.scale(0.25).add(0, 0.1, 0));
				e.igniteForSeconds(6);
			}
			// The ground glows from near to far, its middle turns liquid.
			double far = 3 + t * 0.26;
			Vec3 way = flat(p), side = new Vec3(-way.z, 0, way.x);
			for (int s = -1; s <= 1; s++) {
				Vec3 at = p.position().add(way.scale(far)).add(side.scale(s));
				BlockPos pos = floor(level, at.x, p.getY(), at.z, 2, 4);
				if (pos == null || !burnt.add(pos) || !soft(level, pos) || match.temp.contains(level, pos)) continue;
				// Nobody stands in lava from one moment to the next, and wood next to it would burn down for good.
				boolean melts = s == 0 && far > 4 && power >= 1 && natural(level.getBlockState(pos)) && near(level, Vec3.atCenterOf(pos.above()), 1.6).stream().noneMatch(e -> e instanceof Player);
				place(level, pos, (melts ? Blocks.LAVA : Blocks.MAGMA_BLOCK).defaultBlockState(), 110 + random.nextInt(40));
				farParticles(level, ParticleTypes.LAVA, Vec3.atCenterOf(pos.above()), 2, 0.3, 0);
			}
			return t < 34;
		}, null);
		return true;
	}

	private boolean fireball(ServerPlayer p, ServerLevel level) {
		Vec3 look = p.getLookAngle(), at = p.getEyePosition().add(look.scale(1.8));
		LargeFireball ball = new LargeFireball(level, p, look, power < 1 ? 1 : 2);
		ball.setPos(at.x, at.y - 0.4, at.z);
		ball.setDeltaMovement(look.scale(1.1));
		level.addFreshEntity(ball);
		adopt(ball);
		sound(p, SoundEvents.GHAST_SHOOT, 1.2F, 0.9F);
		particles(level, ParticleTypes.FLAME, at, 14, 0.4, 0.03);
		push(p, look.scale(-0.3));
		return true;
	}

	private boolean lava(ServerPlayer p, ServerLevel level) {
		BlockPos middle = place(p, 5, 24);
		if (middle == null) return false;
		Vec3 goal = Vec3.atBottomCenterOf(middle.above());
		int wait = 9;
		int[] made = {0};
		for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
			double far = Math.sqrt(x * x + z * z);
			if (far > 3.2) continue;
			BlockPos pos = floor(level, middle.getX() + x + 0.5, middle.getY() + 0.5, middle.getZ() + z + 0.5, 1, 2);
			if (pos == null || !soft(level, pos) || match.temp.contains(level, pos)) continue;
			made[0]++;
			boolean edge = far > 2.3;
			later(wait + 1 + (int) (far * 3), () -> {
				place(level, pos, (edge ? Blocks.MAGMA_BLOCK : Blocks.LAVA).defaultBlockState(), 130);
				farParticles(level, ParticleTypes.LAVA, Vec3.atCenterOf(pos.above()), 4, 0.3, 0);
			});
		}
		if (made[0] == 0) return false;
		send(level, Items.LAVA_BUCKET, palm(p), () -> goal, wait, 2, 0.9F, ParticleTypes.FLAME, () -> {
			sound(level, goal, SoundEvents.BUCKET_EMPTY_LAVA, 2, 0.7F);
			sound(level, goal, SoundEvents.LAVA_EXTINGUISH, 1, 0.5F);
		});
		return true;
	}

	private boolean snow(ServerPlayer p, ServerLevel level) {
		sound(p, SoundEvents.ELYTRA_FLYING, 0.5F, 1.8F);
		during(t -> {
			if (!here(p, level)) return false;
			Vec3 look = p.getLookAngle(), from = p.getEyePosition().add(look.scale(0.8)).add(0, -0.2, 0);
			for (int i = 0; i < 14; i++) {
				// Clouds only from further ahead, otherwise one sees nothing else.
				boolean cloud = i % 5 == 0;
				stream(level, cloud ? ParticleTypes.CLOUD : ParticleTypes.SNOWFLAKE, cloud ? from.add(look.scale(3.5)) : from, look.add(scatter(0.16)), 0.6 + random.nextDouble() * 0.6);
			}
			if (t % 4 == 0) sound(p, SoundEvents.SNOWBALL_THROW, 0.6F, 0.6F + random.nextFloat() * 0.5F);
			if (t % 4 == 0) for (Entity e : level.getEntities(p, p.getBoundingBox().inflate(13), e -> victim(p, e))) {
				Vec3 to = e.getBoundingBox().getCenter().subtract(from);
				if (to.length() > 13 || to.normalize().dot(look) < 0.84 || !p.hasLineOfSight(e)) continue;
				hit(p, (LivingEntity) e, 1.5, look.scale(0.45).add(0, 0.08, 0));
				e.clearFire();
				e.setTicksFrozen(300);
				if (e instanceof Mob m) m.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 120, 3));
			}
			if (t % 2 == 0) {
				Snowball ball = new Snowball(level, p, new ItemStack(Items.SNOWBALL));
				ball.shoot(look.x, look.y, look.z, 1.5F, 9);
				level.addFreshEntity(ball);
				adopt(ball);
			}
			// It stays where it falls.
			for (int i = 0; i < 5; i++) {
				Vec3 at = p.position().add(flat(p).scale(2 + random.nextDouble() * 11)).add(scatter(1.6).multiply(1, 0, 1));
				BlockPos ground = floor(level, at.x, p.getY(), at.z, 2, 4);
				if (ground == null || !level.getBlockState(ground.above()).isAir() || match.temp.contains(level, ground)) continue;
				BlockState white = Blocks.SNOW.defaultBlockState().setValue(BlockStateProperties.LAYERS, 1 + random.nextInt(3));
				if (white.canSurvive(level, ground.above())) place(level, ground.above(), white, 220 + random.nextInt(60));
			}
			return t < 36;
		}, null);
		return true;
	}

	/** Three lashes, one after the other. */
	private boolean water(ServerPlayer p, ServerLevel level) {
		p.clearFire();
		during(t -> {
			if (!here(p, level)) return false;
			if (t % 7 == 1) arts.cast(p, Bender.Element.WATER, Bender.PUNCH);
			return t < 15;
		}, null);
		return true;
	}

	private void bolt(ServerLevel level, Vec3 at) {
		release(EntityTypes.LIGHTNING_BOLT, level, at, b -> b.setVisualOnly(true));
	}

	private boolean lightning(ServerPlayer p, ServerLevel level) {
		if (!arts.cast(p, Bender.Element.FIRE, Bender.SKILL)) return false;
		// The sky joins in where the arms point.
		later(14, () -> {
			if (!here(p, level)) return;
			LivingEntity target = target(p, 34);
			Vec3 at = target != null ? target.position() : aim(p, 34, ClipContext.Fluid.NONE).getLocation();
			if (at.distanceTo(p.position()) > 3) bolt(level, at);
		});
		return true;
	}

	private boolean thunder(ServerPlayer p, ServerLevel level) {
		sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 2, 0.7F);
		Set<UUID> done = new HashSet<>();
		during(t -> {
			if (!here(p, level)) return false;
			if (t % 6 != 0) return true;
			Mob next = monsters(level, p.position(), 26).stream().filter(m -> !done.contains(m.getUUID())).min(Comparator.comparingDouble(m -> m.distanceToSqr(p))).orElse(null);
			if (next != null) {
				done.add(next.getUUID());
				bolt(level, next.position());
				hit(p, next, 14, new Vec3(0, 0.4, 0));
				farParticles(level, ParticleTypes.ELECTRIC_SPARK, next.getBoundingBox().getCenter(), 40, 0.5, 0.5);
			} else {
				double a = random.nextDouble() * Math.PI * 2, far = 7 + random.nextDouble() * 12;
				BlockPos ground = floor(level, p.getX() + Math.cos(a) * far, p.getY(), p.getZ() + Math.sin(a) * far, 8, 16);
				if (ground != null) bolt(level, Vec3.atBottomCenterOf(ground.above()));
			}
			return t < 54;
		}, null);
		return true;
	}

	private boolean meteor(ServerPlayer p, ServerLevel level) {
		BlockPos ground = place(p, 9, 48);
		// Through a roof none gets in.
		if (ground == null || level.dimensionType().hasCeiling() || !level.canSeeSky(ground.above(2))) return false;
		Vec3 at = Vec3.atBottomCenterOf(ground.above());
		CompoundTag tag = at(at);
		tag.putInt("ticks", 40);
		showAll("meteor", tag);
		sound(level, at.add(0, 14, 0), SoundEvents.FIREWORK_ROCKET_LAUNCH, 3, 0.5F);
		later(40, () -> {
			farParticles(level, ParticleTypes.EXPLOSION_EMITTER, at, 1, 0, 0);
			farParticles(level, ParticleTypes.LAVA, at, 30, 1.2, 0.2);
			farParticles(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, at, 16, 1, 0.05);
			level.explode(p, at.x, at.y + 0.5, at.z, 4, PowerEvents.force(power));
			quake(level, at, 1.6F);
			for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
				if (x * x + z * z > 10 || random.nextInt(3) == 0) continue;
				BlockPos pos = floor(level, at.x + x, at.y, at.z + z, 1, 6);
				if (pos != null && natural(level.getBlockState(pos))) place(level, pos, (random.nextInt(3) == 0 ? Blocks.BLACKSTONE : Blocks.MAGMA_BLOCK).defaultBlockState(), 400);
			}
		});
		return true;
	}

	/** Out of the eyes, for as long as one looks. */
	private boolean laser(ServerPlayer p, ServerLevel level) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", p.getId());
		tag.putInt("ticks", 50);
		showAll("spell_laser", tag);
		sound(p, SoundEvents.BEACON_ACTIVATE, 1, 1.9F);
		during(t -> {
			if (!here(p, level)) return false;
			Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
			BlockHitResult wall = aim(p, 40, ClipContext.Fluid.NONE);
			double far = wall.getLocation().distanceTo(eye);
			if (t % 4 == 0) {
				Set<UUID> hit = new HashSet<>();
				for (double d = 1; d < far; d += 0.9) for (LivingEntity e : near(level, eye.add(look.scale(d)), 0.7)) {
					if (!victim(p, e) || !hit.add(e.getUUID())) continue;
					hit(p, e, 3.5, look.scale(0.08));
					e.igniteForSeconds(4);
				}
				sound(p, SoundEvents.GUARDIAN_ATTACK, 0.25F, 1.9F);
			}
			if (wall.getType() == HitResult.Type.MISS) return t < 50;
			particles(level, ParticleTypes.SMOKE, wall.getLocation(), 3, 0.05, 0.02);
			BlockState state = level.getBlockState(wall.getBlockPos());
			// Eats its way into the ground, but not into what somebody has built.
			if (t % 5 == 0 && natural(state)) {
				farParticles(level, ParticleTypes.LAVA, wall.getLocation(), 4, 0.1, 0);
				level.destroyBlock(wall.getBlockPos(), true, p);
			}
			return t < 50;
		}, null);
		return true;
	}

	private boolean arrows(ServerPlayer p, ServerLevel level) {
		during(t -> {
			if (!here(p, level)) return false;
			if (t % 5 != 1) return true;
			sound(p, SoundEvents.CROSSBOW_SHOOT, 1, 0.9F + t * 0.02F);
			for (int i = -4; i <= 4; i++) {
				Arrow arrow = new Arrow(level, p, new ItemStack(Items.ARROW), null);
				arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
				arrow.setBaseDamage(2.5);
				Vec3 way = Vec3.directionFromRotation(p.getXRot() + (float) random.nextGaussian() * 1.2F, p.getYRot() + i * 5);
				Vec3 tip = arrow.position().add(way.scale(1.4));
				if (level.noCollision(AABB.ofSize(tip, 0.3, 0.3, 0.3))) arrow.setPos(tip);
				arrow.shoot(way.x, way.y, way.z, 2.6F, 1);
				level.addFreshEntity(arrow);
				adopt(arrow);
			}
			return t < 11;
		}, null);
		return true;
	}

	private boolean explosion(ServerPlayer p, ServerLevel level) {
		LivingEntity target = target(p, 26);
		BlockHitResult hit = aim(p, 26, ClipContext.Fluid.NONE);
		Vec3 end = target != null ? target.getBoundingBox().getCenter() : hit.getLocation();
		if (end.distanceTo(p.getEyePosition()) < 5) end = p.getEyePosition().add(flat(p).scale(5));
		Vec3 at = end;
		sound(level, at, SoundEvents.CREEPER_PRIMED, 1.5F, 1.4F);
		Lump[] lump = {null};
		during(t -> {
			// Swells and blinks like every TNT in its last second.
			if (lump[0] == null) lump[0] = new Lump(this, level, at, Blocks.TNT.defaultBlockState(), 0.3F);
			lump[0].size = 0.3F + t * 0.08F;
			lump[0].reshape(1);
			if (!lump[0].gone()) lump[0].display.setBlockState((t / 2 % 2 == 0 ? Blocks.TNT : Blocks.SNOW_BLOCK).defaultBlockState());
			for (int i = 0; i < 10; i++) {
				Vec3 off = scatter(1).normalize().scale(3);
				stream(level, ParticleTypes.FLAME, at.add(off), off.scale(-1), 0.11);
			}
			if (t < 12) return true;
			farParticles(level, ParticleTypes.EXPLOSION_EMITTER, at, 1, 0, 0);
			farParticles(level, ParticleTypes.EXPLOSION, at, 1, 0, 0);
			level.explode(p, at.x, at.y, at.z, 3.2F, PowerEvents.force(power));
			quake(level, at, 1);
			return false;
		}, () -> {
			if (lump[0] != null) lump[0].remove();
		});
		return true;
	}

	private boolean bomb(ServerPlayer p, ServerLevel level) {
		for (int i = -1; i <= 1; i++) {
			Vec3 way = Vec3.directionFromRotation(Math.min(p.getXRot(), 20), p.getYRot() + i * 12).scale(0.95 + random.nextDouble() * 0.15).add(0, 0.28, 0);
			Vec3 front = p.getEyePosition().add(way.multiply(1, 0, 1).normalize().scale(1.8)).add(0, -0.6, 0);
			if (!level.noCollision(AABB.ofSize(front, 1, 1, 1))) front = p.getEyePosition().add(0, -0.4, 0);
			var tnt = release(EntityTypes.TNT, level, front, t -> t.setFuse(44 + random.nextInt(8)));
			if (tnt == null) continue;
			tnt.setDeltaMovement(way);
			tnt.needsSync = true;
		}
		sound(p, SoundEvents.TNT_PRIMED, 1.5F, 1);
		sound(p, SoundEvents.SNOWBALL_THROW, 1, 0.5F);
		return true;
	}

	/** Straight onto the head. Whoever does not get up again is flat. */
	private boolean anvil(ServerPlayer p, ServerLevel level) {
		List<LivingEntity> heads = new ArrayList<>();
		LivingEntity target = target(p, 24);
		if (target != null) heads.add(target);
		monsters(level, p.position(), 12).stream().filter(m -> m != target && p.hasLineOfSight(m)).sorted(Comparator.comparingDouble(m -> m.distanceToSqr(p))).limit(4).forEach(heads::add);
		// Nobody there: then it finds the one who has asked for it.
		if (heads.isEmpty()) heads.add(p);
		for (LivingEntity e : heads) {
			double high = 1;
			while (high < 9 && !solid(level, BlockPos.containing(e.getX(), e.getY() + e.getBbHeight() + high, e.getZ()))) high++;
			double from = high;
			Lump[] lump = {null};
			during(t -> {
				if (e.isRemoved() || !e.isAlive() || e.level() != level) return false;
				Vec3 head = e.position().add(0, e.getBbHeight() + 0.5, 0);
				if (t == 1) {
					lump[0] = new Lump(this, level, head.add(0, from, 0), Blocks.ANVIL.defaultBlockState(), 1);
					sound(level, head, named("block.anvil.place"), 0.6F, 1.6F);
				}
				if (t < 6) return true;
				double left = from - (t - 5) * (t - 5) * 0.16;
				lump[0].to(head.add(0, Math.max(0, left), 0), 0, 0, 0, 1);
				if (left > 0) return true;
				sound(level, head, SoundEvents.ANVIL_LAND, 1, 0.8F);
				particles(level, ParticleTypes.CRIT, head, 20, 0.4, 0.4);
				quake(level, head, 0.3F);
				if (e == p) hurtBy(p, level.damageSources().anvil(p), 5);
				else hit(p, e, 18, Vec3.ZERO);
				if (e.isAlive()) return false;
				CompoundTag tag = new CompoundTag();
				tag.putInt("entity", e.getId());
				showAll("flat", tag);
				return false;
			}, () -> {
				if (lump[0] == null || lump[0].gone()) return;
				particles(level, dust(Blocks.ANVIL.defaultBlockState()), lump[0].at, 20, 0.3, 0.1);
				lump[0].remove();
			});
		}
		return true;
	}

	/** The worst of all. Works on everything that is not a boss. */
	private boolean death(ServerPlayer p, ServerLevel level) {
		LivingEntity target = target(p, 30);
		if (target == null) return false;
		sound(p, SoundEvents.WITHER_SHOOT, 1, 0.8F);
		Vec3 way = flat(p).scale(0.5).add(0, 0.3, 0);
		send(level, Items.WITHER_SKELETON_SKULL, palm(p), () -> target.getBoundingBox().getCenter(), Math.clamp((int) (target.distanceTo(p) * 0.6), 4, 12), 0, 1.1F, ParticleTypes.SOUL_FIRE_FLAME, () -> {
			if (target.isRemoved() || !target.isAlive() || target.level() != level) return;
			Vec3 chest = target.getBoundingBox().getCenter();
			sound(target, SoundEvents.WITHER_SKELETON_DEATH, 1, 0.6F);
			sound(target, SoundEvents.SOUL_ESCAPE, 2, 0.8F);
			farParticles(level, ParticleTypes.SOUL_FIRE_FLAME, chest, 40, 0.3, 0.12);
			for (int i = 0; i < 14; i++) stream(level, ParticleTypes.SOUL, chest.add(scatter(0.3)), new Vec3(0, 1, 0), 0.08 + random.nextDouble() * 0.12);
			hit(p, target, boss(target) ? 40 : target instanceof ServerPlayer ? 18 : 2000, way);
		});
		return true;
	}

	private boolean web(ServerPlayer p, ServerLevel level) {
		BlockPos ground = place(p, 4, 24);
		if (ground == null) return false;
		BlockPos middle = ground.above();
		sound(p, SoundEvents.SPIDER_AMBIENT, 1, 1.3F);
		send(level, Items.COBWEB, palm(p), () -> Vec3.atCenterOf(middle), 6, 0.8, 0.9F, ParticleTypes.WHITE_ASH, () -> spin(level, middle));
		return true;
	}

	private void spin(ServerLevel level, BlockPos middle) {
		sound(level, Vec3.atCenterOf(middle), named("block.cobweb.place"), 1.5F, 0.8F);
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-2, 0, -2), middle.offset(2, 2, 2))) {
			double far = pos.distSqr(middle);
			if (far > 6 || far > 1 && random.nextInt(5) < 2 || !level.getBlockState(pos).canBeReplaced() || !level.getFluidState(pos).isEmpty() || match.temp.contains(level, pos)) continue;
			place(level, pos.immutable(), Blocks.COBWEB.defaultBlockState(), 160 + random.nextInt(40));
		}
		particles(level, ParticleTypes.POOF, Vec3.atCenterOf(middle), 20, 1, 0.03);
	}

	/** A block that has lost its hold and drops out of sight. */
	private void tumble(ServerLevel level, BlockPos pos, BlockState state) {
		Lump lump = new Lump(this, level, Vec3.atCenterOf(pos), state, 0.98F);
		float spin = (float) random.nextGaussian() * 0.06F;
		int start = random.nextInt(4);
		during(t -> {
			if (t > start) lump.fly(0.06, 0.98, spin);
			return lump.at.y > pos.getY() - 5;
		}, () -> {
			particles(level, dust(state), lump.at, 8, 0.3, 0.05);
			lump.remove();
		});
	}

	/** The ground is gone for five seconds. Whoever is still in there when it comes back is thrown out. */
	private boolean hole(ServerPlayer p, ServerLevel level) {
		BlockPos top = place(p, 4, 24);
		if (top == null) return false;
		List<BlockPos> gone = new ArrayList<>();
		for (int y = 0; y < 7; y++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
			BlockPos pos = top.offset(x, -y, z);
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0 || match.temp.contains(level, pos)) continue;
			// Flowers go first, without their ground they would only pop off.
			BlockPos above = pos.above();
			if (y <= 1 && !level.getBlockState(above).isAir() && level.getBlockState(above).getCollisionShape(level, above).isEmpty() && !match.temp.contains(level, above)) {
				place(level, above, Blocks.AIR.defaultBlockState(), 101);
				gone.add(above);
			}
			if (y < 6) particles(level, dust(state), Vec3.atCenterOf(pos), 3, 0.3, 0.05);
			if (y == 0) tumble(level, pos, state);
			place(level, pos, Blocks.AIR.defaultBlockState(), 100);
			gone.add(pos);
		}
		if (gone.isEmpty()) return false;
		sound(level, Vec3.atCenterOf(top), SoundEvents.MACE_SMASH_GROUND_HEAVY, 1.4F, 0.5F);
		quake(level, Vec3.atCenterOf(top), 0.6F);
		AABB inside = new AABB(Vec3.atLowerCornerOf(top.offset(-1, -7, -1)), Vec3.atLowerCornerOf(top.offset(2, 1, 2))).deflate(0.05, 0, 0.05);
		during(t -> t < 92, () -> {
			for (Entity e : level.getEntities((Entity) null, inside, e -> !e.isSpectator() && (e instanceof LivingEntity || e instanceof ItemEntity))) {
				e.teleportTo(e.getX(), top.getY() + 1.05, e.getZ());
				push(e, new Vec3(0, 0.7, 0));
				if (e instanceof LivingEntity living && living != p) hit(p, living, 6, new Vec3(0, 0.3, 0));
				if (e instanceof ServerPlayer other) softLanding(other, 80);
			}
			// From the bottom up, so that the flowers find their ground.
			gone.stream().sorted(Comparator.comparingInt(BlockPos::getY)).forEach(pos -> match.temp.back(level, pos));
			sound(level, Vec3.atCenterOf(top), SoundEvents.MACE_SMASH_GROUND, 1, 0.6F);
		});
		return true;
	}

	// ------------------------------------------------------------------ getting around

	/** Up, and then slowly down like a feather. */
	private boolean fly(ServerPlayer p, ServerLevel level) {
		p.stopRiding();
		launch(p, new Vec3(0, 1.55, 0).add(flat(p).scale(0.5)));
		lightly(p, 260);
		puff(p);
		sound(p, SoundEvents.BREEZE_JUMP, 1.4F, 0.8F);
		sound(p, SoundEvents.ENDER_DRAGON_FLAP, 1, 1.2F);
		orbit(p, Items.FEATHER, 7, 26);
		during(t -> {
			if (!here(p, level)) return false;
			if (t == 18) effect(p, MobEffects.SLOW_FALLING, 150, 0);
			if (t % 2 == 0) farParticles(level, ParticleTypes.CLOUD, p.position(), 2, 0.25, 0.02);
			return t < 60 && (t < 10 || !p.onGround());
		}, null);
		return true;
	}

	/** Real ones, straight ahead like out of a crossbow. */
	private boolean rocket(ServerPlayer p, ServerLevel level) {
		during(t -> {
			if (!here(p, level)) return false;
			if (t % 5 != 1) return true;
			List<FireworkExplosion> list = new ArrayList<>();
			for (int i = 0; i < 3; i++) list.add(new FireworkExplosion(i == 0 ? FireworkExplosion.Shape.LARGE_BALL : FireworkExplosion.Shape.BURST, IntArrayList.of(COLORS[random.nextInt(COLORS.length)], COLORS[random.nextInt(COLORS.length)]), IntArrayList.of(0xFFF0C0), true, true));
			ItemStack stack = new ItemStack(Items.FIREWORK_ROCKET);
			stack.set(DataComponents.FIREWORKS, new Fireworks(2, list));
			Vec3 look = p.getLookAngle(), from = palm(p);
			if (!level.noCollision(AABB.ofSize(from, 0.3, 0.3, 0.3))) from = p.getEyePosition().add(0, -0.15, 0);
			FireworkRocketEntity rocket = new FireworkRocketEntity(level, stack, p, from.x, from.y, from.z, true);
			rocket.shoot(look.x, look.y, look.z, 1.6F, t == 1 ? 0 : 3);
			level.addFreshEntity(rocket);
			adopt(rocket);
			sound(p, SoundEvents.CROSSBOW_SHOOT, 1, 0.9F + t * 0.02F);
			return t < 11;
		}, null);
		return true;
	}

	private boolean teleport(ServerPlayer p, ServerLevel level) {
		Vec3 from = palm(p), feet = p.position();
		if (!blink(p, 10)) return false;
		sound(level, from, SoundEvents.ENDER_PEARL_THROW, 1, 0.9F);
		particles(level, ParticleTypes.PORTAL, feet.add(0, 1, 0), 30, 0.4, 0.4);
		Vec3 to = p.position().add(0, 1, 0);
		send(level, Items.ENDER_PEARL, from, () -> to, 4, 0.5, 0.7F, ParticleTypes.REVERSE_PORTAL, null);
		return true;
	}

	private boolean jump(ServerPlayer p) {
		if (!arts.cast(p, Bender.Element.AIR, Bender.MOVE)) return false;
		lightly(p, 120);
		return true;
	}

	private boolean speed(ServerPlayer p, ServerLevel level) {
		effect(p, MobEffects.SPEED, 200, 5);
		effect(p, MobEffects.HASTE, 200, 2);
		sound(p, SoundEvents.TRIDENT_RIPTIDE_3, 1, 1.5F);
		orbit(p, Items.SUGAR, 6, 14);
		during(t -> {
			if (!here(p, level)) return false;
			if (p.getKnownMovement().horizontalDistanceSqr() > 0.02) {
				Prop.crumbs(level, Items.SUGAR, p.position().add(0, 0.3, 0), 3, 0.05);
				particles(level, ParticleTypes.CLOUD, p.position().add(0, 0.1, 0), 2, 0.12, 0.01);
				particles(level, ParticleTypes.ELECTRIC_SPARK, p.position().add(0, 0.9, 0), 3, 0.3, 0.1);
			}
			return t < 200;
		}, null);
		return true;
	}

	private boolean swap(ServerPlayer p, ServerLevel level) {
		LivingEntity other = target(p, 36);
		if (other == null) other = near(level, p.position(), 20).stream().filter(e -> victim(p, e) && !boss(e)).min(Comparator.comparingDouble(e -> e.distanceToSqr(p))).orElse(null);
		if (other == null || boss(other) || other.isPassenger() || other.isVehicle()) return false;
		p.stopRiding();
		Vec3 mine = p.position(), theirs = other.position();
		send(level, Items.ENDER_EYE, mine.add(0, 1.2, 0), () -> theirs.add(0, 1, 0), 8, 1, 0.8F, ParticleTypes.REVERSE_PORTAL, null);
		send(level, Items.ENDER_EYE, theirs.add(0, 1.2, 0), () -> mine.add(0, 1, 0), 8, 1, 0.8F, ParticleTypes.REVERSE_PORTAL, null);
		p.teleportTo(theirs.x, theirs.y, theirs.z);
		other.teleportTo(mine.x, mine.y, mine.z);
		p.resetFallDistance();
		other.resetFallDistance();
		softLanding(p, 80);
		if (other instanceof ServerPlayer friend) softLanding(friend, 80);
		// A small one may come from where a big one has no room.
		BodyEvents.free(p);
		for (Vec3 at : List.of(mine, theirs)) {
			particles(level, ParticleTypes.PORTAL, at.add(0, 1, 0), 40, 0.4, 0.5);
			sound(level, at, SoundEvents.PLAYER_TELEPORT, 1, 1.2F);
		}
		show(p, "blink", new CompoundTag());
		return true;
	}

	/** Five seconds back, with the health of that moment if it was better. */
	private boolean back(ServerPlayer p, ServerLevel level) {
		Deque<Trace> trace = traces.get(p.getUUID());
		if (trace == null || trace.isEmpty()) return false;
		List<Trace> way = new ArrayList<>(trace);
		Trace then = way.getFirst();
		if (then.level != level || then.at.distanceTo(p.position()) < 1 && then.health <= p.getHealth()) return false;
		p.stopRiding();
		for (Trace t : way) farParticles(level, ParticleTypes.REVERSE_PORTAL, t.at.add(0, 1, 0), 8, 0.2, 0.02);
		p.teleportTo(then.at.x, then.at.y, then.at.z);
		p.resetFallDistance();
		softLanding(p, 80);
		p.setHealth(Math.max(p.getHealth(), then.health));
		p.clearFire();
		BodyEvents.free(p);
		trace.clear();
		sound(p, SoundEvents.BEACON_DEACTIVATE, 1, 1.8F);
		hover(p, Items.CLOCK, 30, 1.1F, -0.5F);
		during(t -> {
			if (t % 4 == 1) sound(p, SoundEvents.NOTE_BLOCK_HAT, 1, t % 8 == 1 ? 0.6F : 0.8F);
			return t < 28;
		}, null);
		show(p, "blink", new CompoundTag());
		return true;
	}

	// ------------------------------------------------------------------ the own body

	private boolean grow(ServerPlayer p, boolean giant) {
		p.stopRiding();
		orbit(p, giant ? Items.RED_MUSHROOM : Items.BROWN_MUSHROOM, 4, 12);
		shape(p, new Form(giant, time, time + BODY));
		return true;
	}

	/** @param form null for the usual one */
	private void shape(ServerPlayer p, Form form) {
		if (form == null) forms.remove(p.getUUID());
		else forms.put(p.getUUID(), form);
		boolean giant = form != null && form.giant, tiny = form != null && !form.giant;
		multiply(p, Attributes.SCALE, form != null ? size(form) : 1);
		multiply(p, Attributes.STEP_HEIGHT, giant ? 3.2 : 1);
		multiply(p, Attributes.BLOCK_INTERACTION_RANGE, giant ? 2 : 1);
		multiply(p, Attributes.ENTITY_INTERACTION_RANGE, giant ? 2.2 : 1);
		multiply(p, Attributes.MOVEMENT_SPEED, giant ? 1.3 : tiny ? 0.85 : 1);
		multiply(p, Attributes.JUMP_STRENGTH, giant ? 1.5 : 1);
		multiply(p, Attributes.ATTACK_DAMAGE, giant ? 2.5 : 1);
		multiply(p, Attributes.SAFE_FALL_DISTANCE, form != null ? 6 : 1);
		particles(p.level(), giant ? ParticleTypes.EXPLOSION : ParticleTypes.POOF, p.position().add(0, 1, 0), giant ? 4 : 30, 0.6, 0.05);
		sound(p, giant ? SoundEvents.PUFFER_FISH_BLOW_UP : SoundEvents.PUFFER_FISH_BLOW_OUT, 1, giant ? 0.5F : tiny ? 1.7F : 1);
		if (giant) {
			sound(p, SoundEvents.RAVAGER_ROAR, 0.6F, 0.6F);
			quake(p.level(), p.position(), 0.8F);
		}
		if (form == null) {
			softLanding(p, 60);
			if (p.isAlive()) BodyEvents.free(p);
		}
	}

	/** Not at once: two steps forward, one back, like somebody who has eaten a mushroom. */
	private double size(Form form) {
		double goal = form.giant ? 2.8 : 0.2, part = Math.clamp((time - form.since) / (double) GROWTH, 0, 1);
		if (part < 1) part = Math.clamp(part + (time - form.since) / 2 % 2 * 0.3 - 0.15, 0, 1);
		return 1 + (goal - 1) * part;
	}

	/** Leaves, grass and loose ground make way for a giant, and whoever is under the feet feels it. */
	private void stomp(ServerPlayer p) {
		ServerLevel level = p.level();
		if (time % 4 == 0) {
			AABB body = p.getBoundingBox().inflate(0.3, 0.2, 0.3);
			for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(body.minX, p.getY() + 0.9, body.minZ), BlockPos.containing(body.maxX, body.maxY, body.maxZ))) {
				BlockState state = level.getBlockState(pos);
				if (state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || natural(state)) level.destroyBlock(pos, random.nextInt(4) == 0, p);
			}
		}
		if (!p.onGround() || p.getKnownMovement().horizontalDistanceSqr() < 0.01 || time % 9 != 0) return;
		particles(level, dust(level.getBlockState(under(p))), p.position(), 24, 0.8, 0.1);
		sound(p, SoundEvents.IRON_GOLEM_STEP, 1.2F, 0.5F);
		quake(level, p.position(), 0.25F);
		for (Mob m : monsters(level, p.position(), 3)) hit(p, m, 5, m.position().subtract(p.position()).multiply(1, 0, 1).normalize().scale(0.6).add(0, 0.35, 0));
	}

	private boolean invisible(ServerPlayer p, ServerLevel level) {
		hidden.put(p.getUUID(), time + 260);
		effect(p, MobEffects.INVISIBILITY, 260, 0);
		for (Mob m : mobs(level, p.position(), 40)) if (m.getTarget() == p) m.setTarget(null);
		orbit(p, Items.GLASS, 5, 12);
		later(12, () -> {
			if (!here(p, level)) return;
			particles(level, dust(Blocks.GLASS.defaultBlockState()), p.position().add(0, 1, 0), 40, 0.4, 0.1);
			sound(p, named("block.glass.break"), 0.7F, 1.3F);
		});
		sound(p, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1, 1.2F);
		return true;
	}

	private boolean strong(ServerPlayer p, ServerLevel level) {
		strong.put(p.getUUID(), time + STRONG);
		effect(p, MobEffects.STRENGTH, STRONG, 0);
		orbit(p, Items.GOLDEN_APPLE, 4, 16);
		particles(level, ParticleTypes.TOTEM_OF_UNDYING, p.position().add(0, 1, 0), 30, 0.4, 0.35);
		sound(p, SoundEvents.RAVAGER_ROAR, 0.8F, 1.4F);
		quake(level, p.position(), 0.5F);
		return true;
	}

	private boolean heal(ServerPlayer p, ServerLevel level) {
		for (ServerPlayer o : players()) {
			if (o.level() != level || o.distanceTo(p) > 9) continue;
			o.heal(o == p ? 12 : 8);
			o.clearFire();
			o.setTicksFrozen(0);
			for (Holder<MobEffect> bad : List.of(MobEffects.POISON, MobEffects.WITHER, MobEffects.BLINDNESS, MobEffects.NAUSEA, MobEffects.WEAKNESS, MobEffects.SLOWNESS)) o.removeEffect(bad);
			orbit(o, Items.GLISTERING_MELON_SLICE, 5, 18);
			for (int i = 0; i < 12; i++) particles(level, i % 2 == 0 ? ParticleTypes.HEART : ParticleTypes.HAPPY_VILLAGER, o.position().add(Math.cos(i * 0.524) * 1.7, 0.6 + i % 4 * 0.35, Math.sin(i * 0.524) * 1.7), 2, 0.15, 0);
		}
		for (int i = 0; i < 40; i++) farParticles(level, ParticleTypes.END_ROD, p.position().add(Math.cos(i * 0.157) * 4, 0.2, Math.sin(i * 0.157) * 4), 1, 0, 0.03);
		sound(p, SoundEvents.BEACON_POWER_SELECT, 1, 1.5F);
		sound(p, SoundEvents.PLAYER_LEVELUP, 0.6F, 1.6F);
		return true;
	}

	/** Four shields go round and let nothing through. */
	private boolean shield(ServerPlayer p, ServerLevel level) {
		boolean up = shields.getOrDefault(p.getUUID(), 0) > time;
		int until = time + SHIELD;
		shields.put(p.getUUID(), until);
		sound(p, SoundEvents.ARMOR_EQUIP_IRON, 1.5F, 0.8F);
		sound(p, SoundEvents.SHIELD_BLOCK, 1, 0.7F);
		if (up) return true;
		List<Prop> props = new ArrayList<>();
		during(t -> {
			if (!here(p, level) || shields.getOrDefault(p.getUUID(), 0) <= time) return false;
			double wide = 0.9 + p.getBbWidth() * 0.8, out = Math.min(1, t / 5.0);
			for (int i = 0; i < 4; i++) {
				double a = t * 0.16 + Math.PI / 2 * i;
				Vec3 at = p.position().add(Math.sin(a) * wide * out, p.getBbHeight() * 0.5, Math.cos(a) * wide * out);
				if (t == 1) props.add(new Prop(this, level, at, Items.SHIELD, 1.1F));
				props.get(i).to(at, new Quaternionf().rotateY((float) a), 1.1F);
			}
			return true;
		}, () -> props.forEach(o -> o.burst(10, 0.1)));
		return true;
	}

	/** What is shot at the shields bounces off, and whoever comes too close is shoved. */
	private void parry(ServerPlayer p) {
		ServerLevel level = p.level();
		Vec3 middle = p.getBoundingBox().getCenter();
		for (Entity e : level.getEntities(p, p.getBoundingBox().inflate(1.8), e -> e.isAlive() && !e.isSpectator())) {
			Vec3 out = e.getBoundingBox().getCenter().subtract(middle);
			out = out.lengthSqr() < 0.01 ? new Vec3(0, 1, 0) : out.normalize();
			if (e instanceof Projectile shot && shot.getOwner() != p) {
				shot.setDeltaMovement(out.scale(Math.max(0.8, shot.getDeltaMovement().length() * 0.8)));
				shot.setOwner(p);
				shot.needsSync = true;
				sound(e, SoundEvents.SHIELD_BLOCK, 1, 1.1F);
			} else if (e instanceof LivingEntity living && !(e instanceof ServerPlayer) && time % 5 == 0) {
				hit(p, living, 1, out.multiply(1, 0, 1).scale(0.6).add(0, 0.15, 0));
				sound(e, SoundEvents.SHIELD_BLOCK, 0.5F, 1.2F);
			}
		}
	}

	// ------------------------------------------------------------------ creatures

	/** Nobody moves. Nothing of it is left on a creature, whatever happens in between. */
	private boolean freeze(ServerPlayer p, ServerLevel level) {
		Vec3 middle = p.position();
		Map<Mob, Vec3> still = new HashMap<>();
		for (Mob m : mobs(level, middle, 18)) if (!boss(m) && !m.isPassenger() && !(m.isVehicle() && m.getFirstPassenger() instanceof Player)) still.put(m, m.position());
		sound(p, SoundEvents.BEACON_DEACTIVATE, 1.4F, 0.6F);
		sound(p, SoundEvents.PLAYER_HURT_FREEZE, 1, 0.6F);
		List<Entity> blocks = new ArrayList<>();
		still.keySet().stream().sorted(Comparator.comparingDouble(m -> m.distanceToSqr(p))).limit(40).forEach(m -> blocks.add(ice(level, m)));
		for (int i = 0; i < 90; i++) stream(level, i % 2 == 0 ? ParticleTypes.SNOWFLAKE : ParticleTypes.END_ROD, middle.add(0, 0.5, 0), new Vec3(Math.cos(i * 0.07), 0, Math.sin(i * 0.07)), 0.9);
		during(t -> {
			still.keySet().removeIf(m -> m.isRemoved() || !m.isAlive() || m.level() != level);
			still.forEach((m, at) -> {
				m.getNavigation().stop();
				m.setTarget(null);
				m.setDeltaMovement(Vec3.ZERO);
				m.resetFallDistance();
				if (m.position().distanceToSqr(at) > 0.0004) m.teleportTo(at.x, at.y, at.z);
				if (m instanceof Creeper c) c.setSwellDir(-1);
				if (t % 10 == 1) particles(level, ParticleTypes.SNOWFLAKE, m.getBoundingBox().getCenter(), 5, 0.4, 0.01);
			});
			for (Projectile shot : level.getEntitiesOfClass(Projectile.class, AABB.ofSize(middle, 32, 24, 32), s -> !(s.getOwner() instanceof Player))) {
				particles(level, ParticleTypes.SNOWFLAKE, shot.position(), 8, 0.1, 0.02);
				shot.discard();
			}
			if (t % 20 == 0) sound(p, SoundEvents.NOTE_BLOCK_HAT, 0.8F, t % 40 == 0 ? 0.6F : 0.75F);
			return t < 110;
		}, () -> {
			sound(level, middle, SoundEvents.BEACON_ACTIVATE, 1, 1.6F);
			for (Entity b : blocks) {
				if (b == null || b.isRemoved()) continue;
				particles(level, dust(Blocks.ICE.defaultBlockState()), b.position().add(0, 1, 0), 30, 0.4, 0.1);
				sound(level, b.position(), named("block.glass.break"), 0.7F, 0.9F);
				b.discard();
			}
		});
		return true;
	}

	/** A block of ice that fits around a creature. */
	private Entity ice(ServerLevel level, Mob m) {
		float wide = m.getBbWidth() * 1.25F + 0.15F, high = m.getBbHeight() * 1.08F + 0.1F;
		return spawn(EntityTypes.BLOCK_DISPLAY, level, m.position(), d -> {
			d.setYRot(m.yBodyRot);
			d.setBlockState(Blocks.ICE.defaultBlockState());
			d.setTransformation(new Transformation(new Vector3f(-wide / 2, 0, -wide / 2), new Quaternionf(), new Vector3f(wide, high, wide), new Quaternionf()));
			d.setViewRange(3);
		});
	}

	/** Up they go, and then down much faster. */
	private boolean levitate(ServerPlayer p, ServerLevel level) {
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
		LivingEntity aimed = target(p, 24);
		List<LivingEntity> all = new ArrayList<>();
		if (aimed != null && !(aimed instanceof Player) && !boss(aimed)) all.add(aimed);
		for (Mob m : mobs(level, p.position(), 18)) {
			Vec3 to = m.getBoundingBox().getCenter().subtract(eye);
			if (all.size() < 10 && !all.contains(m) && victim(p, m) && !boss(m) && to.normalize().dot(look) > 0.7 && p.hasLineOfSight(m)) all.add(m);
		}
		if (all.isEmpty()) return false;
		sound(p, SoundEvents.SHULKER_SHOOT, 1, 0.7F);
		sound(p, SoundEvents.EVOKER_PREPARE_SUMMON, 0.7F, 1.5F);
		all.forEach(LivingEntity::stopRiding);
		for (LivingEntity e : all) send(level, Items.SHULKER_SHELL, palm(p), () -> e.getBoundingBox().getCenter(), 6, 0.6, 0.7F, ParticleTypes.END_ROD, null);
		during(t -> {
			all.removeIf(e -> e.isRemoved() || !e.isAlive() || e.level() != level);
			for (LivingEntity e : all) {
				e.setDeltaMovement(0, t < 16 ? 0.34 : Math.sin(t * 0.25) * 0.05, 0);
				e.needsSync = true;
				e.resetFallDistance();
				if (t % 3 == 0) farParticles(level, ParticleTypes.WITCH, e.position(), 3, 0.3, 0);
			}
			return t < 50 && !all.isEmpty();
		}, () -> {
			for (LivingEntity e : all) if (e.isAlive() && e.level() == level) slam(p, e, level);
		});
		return true;
	}

	private void slam(ServerPlayer p, LivingEntity e, ServerLevel level) {
		// At the end of the event they only fall like everybody does.
		e.setDeltaMovement(0, -1.7, 0);
		e.needsSync = true;
		during(t -> {
			if (e.isRemoved() || !e.isAlive()) return false;
			if (!e.onGround() && t < 30) return true;
			hit(p, e, 12, Vec3.ZERO);
			particles(level, dust(level.getBlockState(under(e))), e.position(), 30, 0.6, 0.15);
			sound(e, SoundEvents.MACE_SMASH_GROUND, 1, 0.8F);
			quake(level, e.position(), 0.4F);
			return false;
		}, null);
	}

	private boolean chicken(ServerPlayer p, ServerLevel level) {
		LivingEntity target = target(p, 28);
		if (!(target instanceof Mob m) || !ordinary(m) || m.is(EntityTypes.CHICKEN)) {
			target = mobs(level, p.position(), 14).stream().filter(o -> ordinary(o) && !o.is(EntityTypes.CHICKEN) && p.hasLineOfSight(o)).min(Comparator.comparingDouble(o -> o.distanceToSqr(p))).orElse(null);
			if (target == null) return false;
		}
		LivingEntity who = target;
		sound(p, SoundEvents.EGG_THROW, 1, 0.8F);
		send(level, Items.EGG, palm(p), () -> who.getBoundingBox().getCenter(), Math.clamp((int) (who.distanceTo(p) * 0.6), 4, 12), 0.7, 0.8F, ParticleTypes.WHITE_ASH, () -> {
			if (who.isRemoved() || !who.isAlive() || who.level() != level) return;
			Vec3 at = who.position(), middle = who.getBoundingBox().getCenter();
			float yaw = who.getYRot();
			who.discard();
			release(EntityTypes.CHICKEN, level, at, c -> {
				c.setYRot(yaw);
				c.setAge(0);
			});
			farParticles(level, ParticleTypes.POOF, middle, 30, 0.5, 0.05);
			Prop.crumbs(level, Items.FEATHER, middle, 30, 0.2);
			Prop.crumbs(level, Items.EGG, middle, 16, 0.15);
			sound(level, at, SoundEvents.ILLUSIONER_CAST_SPELL, 1, 1.3F);
			sound(level, at, SoundEvents.CHICKEN_EGG, 1, 0.8F);
		});
		return true;
	}

	private boolean dance(ServerPlayer p, ServerLevel level) {
		Vec3 middle = p.position();
		List<Mob> all = mobs(level, middle, 16).stream().filter(m -> !boss(m) && !m.isPassenger() && !m.isVehicle()).limit(40).toList();
		during(t -> {
			for (Mob m : all) {
				if (m.isRemoved() || !m.isAlive() || m.level() != level) continue;
				m.getNavigation().stop();
				m.setTarget(null);
				if (m instanceof Creeper c) c.setSwellDir(-1);
				float turn = m.getYRot() + (m.getId() % 2 == 0 ? 24 : -24);
				m.setYRot(turn);
				m.setYBodyRot(turn);
				m.setYHeadRot(turn);
				if (t % 8 == m.getId() % 4 && m.onGround()) push(m, new Vec3(0, 0.34, 0));
				if (t % 8 == m.getId() % 8) particles(level, ParticleTypes.NOTE, m.position().add(0, m.getBbHeight() + 0.4, 0), 1, 0.2, 1);
			}
			if (t % 4 == 0) {
				float pitch = (float) Math.pow(2, (TUNE[t / 4 % TUNE.length] - 12) / 12.0);
				sound(level, middle, SoundEvents.NOTE_BLOCK_BIT, 1.4F, pitch);
				if (t % 8 == 0) sound(level, middle, SoundEvents.NOTE_BLOCK_BASEDRUM, 2, 1);
				else sound(level, middle, SoundEvents.NOTE_BLOCK_HAT, 1.4F, 1);
				if (t % 16 == 8) sound(level, middle, SoundEvents.NOTE_BLOCK_SNARE, 1.4F, 1);
			}
			if (t % 3 == 0) farParticles(level, new DustParticleOptions(COLORS[random.nextInt(COLORS.length)], 2), middle.add(scatter(4).multiply(1, 0.3, 1)).add(0, 1.5, 0), 3, 0.3, 0);
			return t < 128;
		}, null);
		showAll("confetti", at(middle.add(flat(p).scale(4.5)).add(0, 1.5, 0)));
		// The music comes from somewhere.
		Vec3 stand = middle.add(flat(p).scale(2)).add(0, 0.5, 0);
		BlockPos ground = floor(level, stand.x, p.getY(), stand.z, 1, 3);
		Vec3 box = ground == null ? stand : new Vec3(stand.x, ground.getY() + 1.5, stand.z);
		Lump jukebox = new Lump(this, level, box, Blocks.JUKEBOX.defaultBlockState(), 1);
		Prop disc = new Prop(this, level, box.add(0, 1.1, 0), Items.MUSIC_DISC_CAT, 0.9F);
		particles(level, dust(Blocks.JUKEBOX.defaultBlockState()), box, 16, 0.4, 0.03);
		during(t -> {
			double beat = Math.max(0, 1 - t % 8 / 4.0);
			jukebox.size = (float) (1 + beat * 0.16);
			jukebox.reshape(1);
			disc.to(box.add(0, 1.15 + beat * 0.3, 0), new Quaternionf().rotateY(t * 0.3F), 0.9F);
			if (t % 4 == 0) farParticles(level, ParticleTypes.NOTE, box.add(0, 1.3, 0), 2, 0.5, 1);
			return t < 128;
		}, () -> {
			particles(level, dust(Blocks.JUKEBOX.defaultBlockState()), box, 20, 0.3, 0.1);
			jukebox.remove();
			disc.burst(10, 0.1);
		});
		return true;
	}

	/** Everything that lies around comes. */
	private boolean magnet(ServerPlayer p, ServerLevel level) {
		sound(p, named("block.lodestone.place"), 1.4F, 0.8F);
		sound(p, SoundEvents.BEACON_AMBIENT, 2, 1.8F);
		hover(p, Blocks.LODESTONE.defaultBlockState(), 72, 0.6F);
		during(t -> {
			if (!here(p, level)) return false;
			Vec3 chest = p.position().add(0, 0.8, 0);
			for (Entity e : level.getEntities(p, p.getBoundingBox().inflate(24), e -> e instanceof ItemEntity || e instanceof ExperienceOrb)) {
				Vec3 to = chest.subtract(e.position());
				if (to.length() > 24) continue;
				if (e instanceof ItemEntity item && t == 1) item.setPickUpDelay(0);
				e.setDeltaMovement(to.normalize().scale(Math.min(1.1, 0.25 + to.length() * 0.12)).add(0, 0.05, 0));
				e.needsSync = true;
				if (t % 4 == 0) particles(level, ParticleTypes.ELECTRIC_SPARK, e.position(), 1, 0.1, 0.05);
			}
			if (t % 4 == 0) for (int i = 0; i < 10; i++) {
				double a = random.nextDouble() * Math.PI * 2;
				stream(level, ParticleTypes.ELECTRIC_SPARK, chest.add(Math.cos(a) * 5, 0, Math.sin(a) * 5), new Vec3(-Math.cos(a), 0, -Math.sin(a)), 1.2);
			}
			return t < 70;
		}, null);
		return true;
	}

	private boolean away(ServerPlayer p, ServerLevel level) {
		Vec3 middle = p.position();
		for (Entity e : level.getEntities(p, p.getBoundingBox().inflate(11), e -> e.isAlive() && !e.isSpectator())) {
			Vec3 out = e.position().subtract(middle).multiply(1, 0, 1);
			if (out.length() > 11) continue;
			out = (out.lengthSqr() < 0.01 ? flat(p) : out.normalize()).scale(1.9 - out.length() * 0.06).add(0, 0.55, 0);
			if (victim(p, e)) hit(p, (LivingEntity) e, e instanceof ServerPlayer ? 0 : 3, out);
			else if (e instanceof Projectile || e instanceof ItemEntity) push(e, out);
		}
		puff(p);
		for (int i = 0; i < 60; i++) {
			Vec3 out = new Vec3(Math.cos(i * 0.105), 0.05, Math.sin(i * 0.105));
			stream(level, ParticleTypes.CLOUD, middle.add(out.scale(2.2)).add(0, 0.7, 0), out, 0.9);
			if (i % 6 == 0) farParticles(level, ParticleTypes.GUST, middle.add(out.scale(4)).add(0, 0.8, 0), 1, 0, 0);
		}
		for (int i = 0; i < 10; i++) {
			Vec3 out = new Vec3(Math.cos(i * Math.PI / 5), 0, Math.sin(i * Math.PI / 5)), from = middle.add(0, 1, 0);
			send(level, Items.WIND_CHARGE, from.add(out.scale(0.7)), () -> from.add(out.scale(8)), 7, 0.4, 0.9F, ParticleTypes.SMALL_GUST, null);
		}
		sound(p, SoundEvents.BREEZE_WIND_CHARGE_BURST, 1.6F, 0.6F);
		sound(p, SoundEvents.WARDEN_SONIC_BOOM, 0.5F, 1.4F);
		quake(level, middle, 0.7F);
		return true;
	}

	/** Block by block from above, the way everybody builds one, and then it moves. */
	private void build(ServerPlayer p, ServerLevel level, Vec3 foot, List<Mob> golems) {
		Vec3 way = flat(p), side = new Vec3(-way.z, 0, way.x);
		float turn = (float) Math.toRadians(-p.getYRot());
		List<Vec3> places = List.of(foot.add(0, 0.5, 0), foot.add(0, 1.5, 0), foot.add(side).add(0, 1.5, 0), foot.subtract(side).add(0, 1.5, 0), foot.add(0, 2.5, 0));
		List<Lump> lumps = new ArrayList<>();
		during(t -> {
			for (int i = 0; i < places.size(); i++) {
				int age = t - i * 3;
				if (age == 1) {
					// Its face looks where its master looks.
					Lump lump = new Lump(this, level, places.get(i).add(0, 2.5, 0), i == 4 ? Blocks.CARVED_PUMPKIN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH) : Blocks.IRON_BLOCK.defaultBlockState(), 1);
					lump.turn.rotateLocalY(turn);
					lump.reshape(0);
					lumps.add(lump);
				} else if (age > 1 && age <= 5) lumps.get(i).to(places.get(i).add(0, 2.5 * (1 - (age - 1) / 4.0), 0), 0, 0, 0, 1);
				if (age == 5) {
					sound(level, places.get(i), i == 4 ? named("block.pumpkin.place") : named("block.iron.place"), 1, 0.8F + i * 0.06F);
					particles(level, dust(i == 4 ? Blocks.CARVED_PUMPKIN.defaultBlockState() : Blocks.IRON_BLOCK.defaultBlockState()), places.get(i), 10, 0.4, 0.05);
				}
			}
			if (t < 22) return true;
			var golem = spawn(EntityTypes.IRON_GOLEM, level, foot, g -> {
				g.setPlayerCreated(true);
				g.setYRot(p.getYRot());
			});
			if (golem != null) {
				change(golem, Attributes.MOVEMENT_SPEED, 1.6);
				golems.add(golem);
			}
			farParticles(level, ParticleTypes.POOF, foot.add(0, 1.4, 0), 30, 0.7, 0.05);
			sound(level, foot, SoundEvents.IRON_GOLEM_REPAIR, 1.4F, 0.8F);
			return false;
		}, () -> lumps.forEach(Lump::remove));
	}

	/** Two golems who take it very seriously. */
	private boolean help(ServerPlayer p, ServerLevel level) {
		List<Mob> golems = new ArrayList<>();
		List<BlockPos> spots = new ArrayList<>();
		for (int i = 0; i < 2; i++) {
			BlockPos spot = spot(p, 2, 5);
			if (spot != null && spots.stream().noneMatch(o -> o.distSqr(spot) < 4)) spots.add(spot);
		}
		if (spots.isEmpty()) return false;
		for (BlockPos spot : spots) build(p, level, center(spot), golems);
		sound(p, SoundEvents.BELL_BLOCK, 1, 1);
		during(t -> {
			if (t % 10 == 0) for (Mob g : golems) {
				if (!g.isAlive() || g.level() != level) continue;
				Mob enemy = monsters(level, g.position(), 16).stream().filter(m -> !(m instanceof Creeper c && c.isIgnited())).min(Comparator.comparingDouble(m -> m.distanceToSqr(g))).orElse(null);
				g.setTarget(enemy);
				if (enemy == null && here(p, level) && g.distanceTo(p) > 5) g.getNavigation().moveTo(p, 1);
			}
			return t < 480;
		}, () -> golems.forEach(this::vanish));
		return true;
	}

	/** Something from here leaves before the event is over. */
	private void vanish(Entity e) {
		if (e.isRemoved() || !(e.level() instanceof ServerLevel level)) return;
		e.ejectPassengers();
		particles(level, ParticleTypes.POOF, e.getBoundingBox().getCenter(), 20, e.getBbWidth() / 2, 0.03);
		e.discard();
	}

	private boolean horse(ServerPlayer p, ServerLevel level) {
		p.stopRiding();
		var horse = spawn(EntityTypes.HORSE, level, p.position(), h -> {
			h.setTamed(true);
			h.setAge(0);
			h.setPermanentlyInvulnerable(true);
			h.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
			h.setDropChance(EquipmentSlot.SADDLE, 0);
			h.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.42);
			h.getAttribute(Attributes.JUMP_STRENGTH).setBaseValue(1.1);
			h.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(1.6);
			h.snapTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0);
			h.setYBodyRot(p.getYRot());
			h.setYHeadRot(p.getYRot());
		});
		if (horse == null) return false;
		p.startRiding(horse, true, true);
		particles(level, ParticleTypes.POOF, p.position(), 40, 0.8, 0.05);
		sound(p, SoundEvents.HORSE_ANGRY, 1, 1);
		particles(level, dust(Blocks.HAY_BLOCK.defaultBlockState()), p.position(), 50, 0.8, 0.1);
		during(t -> {
			if (p.getVehicle() == horse) softLanding(p, 60);
			// Nobody needs a horse they have left behind.
			return t < 700 && horse.isAlive() && (t < 20 || p.getVehicle() == horse);
		}, () -> vanish(horse));
		return true;
	}

	/** Everybody around says hello too. Whoever is polite is not eaten, at least not right away. */
	private boolean hello(ServerPlayer p, ServerLevel level) {
		List<Mob> all = mobs(level, p.position(), 16).stream().filter(m -> !boss(m)).sorted(Comparator.comparingDouble(m -> m.distanceToSqr(p))).limit(16).toList();
		hover(p, Items.GOAT_HORN, 40, 0.9F, 0);
		sound(p, named("item.goat_horn.sound.0"), 0.7F, 1.2F);
		if (all.isEmpty()) {
			sound(level, p.position().subtract(flat(p).scale(8)), SoundEvents.AMBIENT_CAVE, 1.5F, 1.2F);
			return true;
		}
		during(t -> {
			for (int i = 0; i < all.size(); i++) {
				Mob m = all.get(i);
				if (m.isRemoved() || !m.isAlive() || m.level() != level) continue;
				m.setTarget(null);
				m.getNavigation().stop();
				m.getLookControl().setLookAt(p, 60, 60);
				if (t != 8 + i * 3) continue;
				m.playAmbientSound();
				if (m.onGround()) push(m, new Vec3(0, 0.3, 0));
				particles(level, ParticleTypes.HEART, m.position().add(0, m.getBbHeight() + 0.4, 0), 2, 0.25, 0);
			}
			return t < 80;
		}, null);
		return true;
	}

	// ------------------------------------------------------------------ the world

	private boolean bridge(ServerPlayer p, ServerLevel level) {
		Vec3 way = flat(p), side = new Vec3(-way.z, 0, way.x);
		BlockPos under = floor(level, p.getX(), p.getY(), p.getZ(), 0, 1);
		int y = under != null ? under.getY() : BlockPos.containing(p.position()).getY() - 1;
		Vec3 from = p.position();
		int[] made = {0};
		BlockState planks = Blocks.CHERRY_PLANKS.defaultBlockState();
		during(t -> {
			for (int s = -2; s <= 2; s++) {
				Vec3 at = from.add(way.scale(t * 0.8 - 0.4)).add(side.scale(s * 0.6));
				BlockPos pos = BlockPos.containing(at.x, y + 0.5, at.z);
				// On solid ground it is a path, so that one always sees it coming.
				if (!level.getBlockState(pos).canBeReplaced() && !(natural(level.getBlockState(pos)) && soft(level, pos)) || match.temp.contains(level, pos)) continue;
				place(level, pos, planks, 500 + t * 2);
				made[0]++;
				particles(level, ParticleTypes.CHERRY_LEAVES, Vec3.atCenterOf(pos), 1, 0.3, 0);
			}
			if (t % 3 == 0) sound(level, from.add(way.scale(t * 0.8)), named("block.cherry_wood.place"), 1, 0.8F + t * 0.015F);
			return t < 38;
		}, null);
		// Whoever still stands on it when it goes does not fall to death.
		during(t -> {
			if (t > 480 && t % 10 == 0) each(o -> {
				if (o.level() == level && o.position().distanceTo(from) < 40) softLanding(o, 100);
			});
			return t < 600;
		}, null);
		return true;
	}

	private boolean tree(ServerPlayer p, ServerLevel level) {
		BlockPos ground = place(p, 3, 24);
		if (ground == null) return false;
		// Where no tree fits, one may fit right next to it.
		for (int i = 0; i < 24; i++) {
			BlockPos spot = i == 0 ? ground : floor(level, ground.getX() + 0.5 + random.nextInt(9) - 4, ground.getY() + 0.5, ground.getZ() + 0.5 + random.nextInt(9) - 4, 3, 6);
			if (spot != null && grow(p, level, spot)) return true;
		}
		return false;
	}

	private boolean grow(ServerPlayer p, ServerLevel level, BlockPos ground) {
		BlockState foot = level.getBlockState(ground);
		boolean nether = level.dimension() == Level.NETHER;
		if (!natural(foot)) return false;
		BlockPos pos = ground.above();
		if (!level.getBlockState(pos).canBeReplaced() || !level.getFluidState(pos).isEmpty()) return false;
		var kind = nether ? random.nextBoolean() ? TreeFeatures.CRIMSON_FUNGUS_PLANTED : TreeFeatures.WARPED_FUNGUS_PLANTED
				: choose(List.of(TreeFeatures.OAK, TreeFeatures.FANCY_OAK, TreeFeatures.BIRCH, TreeFeatures.CHERRY, TreeFeatures.SPRUCE, TreeFeatures.ACACIA));
		// On stone and sand nothing would grow, so it brings its own ground.
		BlockState soil = (kind == TreeFeatures.CRIMSON_FUNGUS_PLANTED ? Blocks.CRIMSON_NYLIUM : kind == TreeFeatures.WARPED_FUNGUS_PLANTED ? Blocks.WARPED_NYLIUM : Blocks.GRASS_BLOCK).defaultBlockState();
		BlockState before = level.getBlockState(pos);
		level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
		level.setBlock(ground, soil, 2);
		BlockPos low = pos.offset(-10, -2, -10), high = pos.offset(10, 32, 10);
		Map<BlockPos, BlockState> old = new HashMap<>();
		for (BlockPos at : BlockPos.betweenClosed(low, high)) if (level.isInWorldBounds(at)) old.put(at.immutable(), level.getBlockState(at));
		if (!level.registryAccess().lookupOrThrow(Registries.FEATURE).getOrThrow(kind).value().place(level, level.getChunkSource().getGenerator(), random, pos)) {
			level.setBlock(ground, foot, 2);
			level.setBlock(pos, before, 2);
			return false;
		}
		// It fits. Now everybody gets to see how it grows, from the roots to the top.
		List<Map.Entry<BlockPos, BlockState>> parts = new ArrayList<>();
		old.forEach((at, was) -> {
			BlockState now = level.getBlockState(at);
			if (now != was) parts.add(Map.entry(at, now));
		});
		parts.sort(Comparator.comparingDouble(e -> e.getKey().getY() + Math.sqrt(e.getKey().distToCenterSqr(pos.getX() + 0.5, e.getKey().getY() + 0.5, pos.getZ() + 0.5)) * 0.5));
		for (var e : parts) level.setBlock(e.getKey(), old.get(e.getKey()), 2 | 16 | 32);
		if (old.get(pos) != before) level.setBlock(pos, before, 2 | 16 | 32);
		int wait = 7, ticks = 26;
		int[] next = {0};
		IntConsumer until = count -> {
			for (; next[0] < Math.min(count, parts.size()); next[0]++) {
				var e = parts.get(next[0]);
				BlockState there = level.getBlockState(e.getKey());
				if (there != old.get(e.getKey()) && !there.canBeReplaced()) continue;
				level.setBlock(e.getKey(), e.getValue(), 2 | 16 | 32);
				if (next[0] % 6 == 0) particles(level, dust(e.getValue()), Vec3.atCenterOf(e.getKey()), 4, 0.4, 0.02);
			}
		};
		Vec3 root = Vec3.atBottomCenterOf(pos);
		send(level, Items.OAK_SAPLING, palm(p), () -> root, wait, 1.5, 0.8F, ParticleTypes.HAPPY_VILLAGER, () -> sound(level, root, SoundEvents.BONE_MEAL_USE, 2, 0.7F));
		during(t -> {
			if (t < wait) return true;
			int step = t - wait;
			until.accept(parts.size() * step / ticks);
			if (step % 3 == 0) {
				sound(level, root.add(0, step * 0.2, 0), named("block.azalea_leaves.place"), 2, 0.6F + step * 0.02F);
				farParticles(level, ParticleTypes.HAPPY_VILLAGER, root.add(0, 1 + step * 0.2, 0), 8, 1.2, 0);
			}
			return step < ticks;
		}, () -> {
			until.accept(parts.size());
			// Whoever stood there stands on top of it or next to it.
			for (LivingEntity e : near(level, Vec3.atCenterOf(pos), 3)) if (e instanceof ServerPlayer o) BodyEvents.free(o);
		});
		return true;
	}

	/** Three wide, three high and as far as the breath lasts. What was in there lies on the ground. */
	private boolean tunnel(ServerPlayer p, ServerLevel level) {
		Vec3 look = p.getLookAngle();
		Direction way = Math.abs(look.y) > 0.8 ? look.y > 0 ? Direction.UP : Direction.DOWN : p.getDirection();
		BlockPos from = way == Direction.DOWN ? p.blockPosition().below() : p.blockPosition().above();
		sound(p, SoundEvents.WARDEN_DIG, 1, 1.4F);
		Prop[] pick = {null};
		Vec3 ahead = way.getUnitVec3();
		during(t -> {
			Vec3 at = Vec3.atCenterOf(from).add(ahead.scale(t / 2.0 + (way.getAxis().isVertical() ? 0 : 1.6)));
			if (pick[0] == null) pick[0] = new Prop(this, level, at, Items.DIAMOND_PICKAXE, 2.6F);
			pick[0].to(at, new Quaternionf().rotateTo(0, 0, 1, (float) ahead.x, (float) ahead.y, (float) ahead.z).rotateZ(-t * 0.9F), 2.6F);
			if (t % 2 == 0) return true;
			BlockPos middle = from.relative(way, t / 2 + (way.getAxis().isVertical() ? 0 : 1));
			for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
				BlockPos pos = switch (way.getAxis()) {
					case X -> middle.offset(0, a, b);
					case Y -> middle.offset(a, 0, b);
					case Z -> middle.offset(a, b, 0);
				};
				BlockState state = level.getBlockState(pos);
				float hard = state.getDestroySpeed(level, pos);
				if (state.isAir() || hard < 0 || hard > 10 || state.hasBlockEntity() || !level.isInWorldBounds(pos) || match.temp.contains(level, pos) || !level.getFluidState(pos).isEmpty()) continue;
				level.destroyBlock(pos, true, p);
			}
			quake(level, Vec3.atCenterOf(middle), 0.2F);
			return t < 28;
		}, () -> {
			if (pick[0] != null) pick[0].burst(20, 0.15);
		});
		return true;
	}

	private boolean light(ServerPlayer p, ServerLevel level) {
		effect(p, MobEffects.NIGHT_VISION, 700, 0);
		for (Mob m : mobs(level, p.position(), 36)) m.addEffect(new MobEffectInstance(MobEffects.GLOWING, 240, 0, false, false));
		// A lamp that comes along.
		hover(p, Blocks.GLOWSTONE.defaultBlockState(), 700, 0.45F);
		during(t -> {
			if (!here(p, level)) return false;
			BlockPos head = p.blockPosition().above(2);
			if (t % 5 == 1 && (level.getBlockState(head).isAir() || match.temp.contains(level, head))) place(level, head, Blocks.LIGHT.defaultBlockState(), 12);
			return t < 700;
		}, null);
		for (int i = 0; i < 70; i++) stream(level, ParticleTypes.END_ROD, p.position().add(0, 1.2, 0), scatter(1).normalize(), 0.35);
		sound(p, SoundEvents.BEACON_ACTIVATE, 1.2F, 1.5F);
		return true;
	}

	/** Turns the sky on to the next morning or evening. */
	private boolean clock(ServerPlayer p, int hour, boolean clear) {
		var clock = match.server.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK).getOrThrow(WorldClocks.OVERWORLD);
		long now = match.server.overworld().getOverworldClockTime(), goal = now + Math.floorMod(hour - now, 24000L);
		if (clear) match.server.setWeatherParameters(12000, 0, false, false);
		for (ServerPlayer o : match.online()) sound(o, clear ? named("entity.chicken.ambient") : SoundEvents.GHAST_AMBIENT, 1, clear ? 1.6F : 0.7F);
		hover(p, Items.CLOCK, 46, 1.2F, 0);
		// Within two seconds, so that everybody sees the sun run.
		during(t -> {
			double part = t / 40.0;
			match.server.clockManager().setTotalTicks(clock, now + (long) ((goal - now) * part * part * (3 - 2 * part)));
			return t < 40;
		}, null);
		return true;
	}

	private boolean trampoline(ServerPlayer p, ServerLevel level) {
		BlockPos under = floor(level, p.getX(), p.getY(), p.getZ(), 0, 12);
		if (under == null) return false;
		int made = 0;
		for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
			BlockPos pos = floor(level, under.getX() + x + 0.5, under.getY() + 0.5, under.getZ() + z + 0.5, 1, 1);
			if (pos == null || !soft(level, pos) || match.temp.contains(level, pos)) continue;
			place(level, pos, Blocks.SLIME_BLOCK.defaultBlockState(), 300);
			made++;
		}
		if (made == 0) return false;
		lightly(p, 320);
		launch(p, new Vec3(0, 1.3, 0));
		particles(level, ParticleTypes.ITEM_SLIME, p.position(), 40, 1.2, 0.1);
		sound(p, named("block.slime_block.fall"), 1.5F, 0.7F);
		sound(p, SoundEvents.SLIME_JUMP, 1.5F, 0.8F);
		return true;
	}

	// ------------------------------------------------------------------ nonsense

	/** Comes out of nowhere and lands in front of the player. */
	private void toss(ServerPlayer p, ServerLevel level, ItemStack stack) {
		Vec3 at = p.getEyePosition().add(flat(p).scale(1.2));
		if (!level.noCollision(AABB.ofSize(at, 0.3, 0.3, 0.3))) at = p.getEyePosition();
		ItemEntity item = new ItemEntity(level, at.x, at.y + 0.3, at.z, stack, 0, 0.25, 0);
		item.setPickUpDelay(12);
		level.addFreshEntity(item);
		Prop.crumbs(level, stack.has(DataComponents.FOOD) ? Items.COOKED_BEEF : stack.getItem(), at, 12, 0.08);
	}

	private boolean doener(ServerPlayer p, ServerLevel level) {
		toss(p, level, Doener.make(random.nextInt(Doener.MEATS.size()), random.nextInt(1 << Doener.EXTRAS.size()), Doener.luck(random)));
		sound(p, named("lockout:doener.sizzle"), 1, 1);
		sound(p, SoundEvents.PLAYER_LEVELUP, 0.5F, 1.4F);
		return true;
	}

	private void rain(ServerPlayer p, ServerLevel level, int count, java.util.function.Supplier<ItemStack> what) {
		double roof = Math.min(7, aimUp(p, 7));
		during(t -> {
			if (!here(p, level)) return false;
			if (t % 2 != 0) return true;
			// Mostly where one looks, otherwise one only hears it.
			Vec3 at = p.position().add(flat(p).scale(1.8)).add(random.nextDouble() * 5 - 2.5, roof, random.nextDouble() * 5 - 2.5);
			if (!level.getBlockState(BlockPos.containing(at)).getCollisionShape(level, BlockPos.containing(at)).isEmpty()) at = p.position().add(0, roof, 0);
			ItemEntity item = new ItemEntity(level, at.x, at.y, at.z, what.get(), 0, -0.1, 0);
			item.setPickUpDelay(10);
			level.addFreshEntity(item);
			return t < count * 2;
		}, null);
	}

	/** How much room there is above the feet. */
	private static double aimUp(ServerPlayer p, double most) {
		Vec3 feet = p.position().add(0, 0.5, 0);
		BlockHitResult hit = p.level().clip(new ClipContext(feet, feet.add(0, most, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
		return hit.getType() == HitResult.Type.MISS ? most : Math.max(1, hit.getLocation().y - p.getY() - 0.4);
	}

	private boolean food(ServerPlayer p, ServerLevel level) {
		List<Item> menu = List.of(Items.COOKED_BEEF, Items.COOKED_CHICKEN, Items.BREAD, Items.COOKIE, Items.PUMPKIN_PIE, Items.APPLE, Items.BAKED_POTATO, Items.MELON_SLICE, Items.COOKED_PORKCHOP, Items.GOLDEN_CARROT);
		rain(p, level, 16, () -> new ItemStack(choose(menu)));
		sound(p, SoundEvents.PLAYER_BURP, 1, 0.9F);
		return true;
	}

	private boolean cake(ServerPlayer p, ServerLevel level) {
		BlockPos ground = place(p, 2, 8);
		Vec3 at;
		if (ground != null && level.getBlockState(ground.above()).canBeReplaced() && level.getFluidState(ground.above()).isEmpty() && Blocks.CAKE.defaultBlockState().canSurvive(level, ground.above())) {
			level.setBlockAndUpdate(ground.above(), Blocks.CAKE.defaultBlockState());
			at = Vec3.atBottomCenterOf(ground.above());
		} else {
			toss(p, level, new ItemStack(Items.CAKE));
			at = p.position().add(flat(p));
		}
		showAll("confetti", at(at.add(0, 0.6, 0)));
		// Happy birthday, the first line of it.
		int[] notes = {7, 7, 9, 7, 12, 11}, when = {2, 7, 11, 19, 27, 35};
		during(t -> {
			for (int i = 0; i < when.length; i++) if (when[i] == t) sound(level, at, SoundEvents.NOTE_BLOCK_BELL, 1.4F, (float) Math.pow(2, (notes[i] - 12) / 12.0));
			return t < 36;
		}, null);
		return true;
	}

	private boolean money(ServerPlayer p, ServerLevel level) {
		rain(p, level, 28, () -> {
			int n = random.nextInt(70);
			return new ItemStack(n == 0 ? Items.DIAMOND : n < 5 ? Items.EMERALD : n < 10 ? Items.GOLD_INGOT : Items.GOLD_NUGGET, n < 10 ? 1 : 1 + random.nextInt(3));
		});
		sound(p, Sounds.MARKET_JACKPOT, 1, 1);
		return true;
	}

	private boolean fart(ServerPlayer p, ServerLevel level) {
		Vec3 way = flat(p), behind = p.position().add(way.scale(-0.4)).add(0, 0.8, 0);
		sound(p, named("lockout:doener.fart"), 1.4F, 0.7F + random.nextFloat() * 0.5F);
		for (int i = 0; i < 26; i++) stream(level, i % 3 == 0 ? ParticleTypes.SNEEZE : new DustParticleOptions(0x9AB83A, 2), behind, way.scale(-1).add(scatter(0.35)), 0.25 + random.nextDouble() * 0.2);
		launch(p, way.scale(0.95).add(0, 0.55, 0));
		softLanding(p, 80);
		for (LivingEntity e : near(level, behind.subtract(way.scale(2)), 4)) {
			if (!victim(p, e)) continue;
			if (e instanceof ServerPlayer o) effect(o, MobEffects.NAUSEA, 120, 0);
			else {
				e.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1));
				hit(p, e, 1, e.position().subtract(p.position()).multiply(1, 0, 1).normalize().scale(1.1).add(0, 0.35, 0));
			}
		}
		return true;
	}

	/** Good for the garden. */
	private boolean poop(ServerPlayer p, ServerLevel level) {
		Vec3 at = p.position().add(flat(p).scale(-0.5));
		sound(p, named("lockout:doener.fart"), 1, 0.6F);
		sound(p, named("block.slime_block.place"), 1, 0.7F);
		ItemEntity heap = new ItemEntity(level, at.x, at.y + 0.5, at.z, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse("brown_dye"))), 0, 0.05, 0);
		heap.setPickUpDelay(40);
		level.addFreshEntity(heap);
		drop(level, at.add(0, 0.5, 0), new ItemStack(Items.BONE_MEAL, 2 + random.nextInt(3)));
		during(t -> {
			if (t % 3 == 0) farParticles(level, new DustParticleOptions(0x8A7A3A, 1), at.add(0, 0.5 + t * 0.01, 0), 2, 0.2, 0);
			if (t % 5 == 0) {
				BlockPos pos = floor(level, at.x + random.nextGaussian() * 2, at.y, at.z + random.nextGaussian() * 2, 1, 2);
				if (pos != null) for (BlockPos what : List.of(pos.above(), pos)) if (BoneMealItem.growCrop(new ItemStack(Items.BONE_MEAL), level, what)) {
					BoneMealItem.addGrowthParticles(level, what, 8);
					break;
				}
			}
			return t < 40;
		}, null);
		return true;
	}

	private boolean fish(ServerPlayer p, ServerLevel level) {
		double roof = aimUp(p, 9);
		List<Entity> all = new ArrayList<>();
		sound(p, SoundEvents.FISHING_BOBBER_SPLASH, 1.4F, 0.7F);
		during(t -> {
			if (t % 2 == 0 && t <= 44 && here(p, level)) {
				Vec3 at = p.position().add(random.nextGaussian() * 3, roof, random.nextGaussian() * 3);
				if (level.getBlockState(BlockPos.containing(at)).getCollisionShape(level, BlockPos.containing(at)).isEmpty()) {
					Mob fish = spawn(choose(List.of(EntityTypes.COD, EntityTypes.SALMON, EntityTypes.TROPICAL_FISH, EntityTypes.COD)), level, at, f -> f.setYRot(random.nextFloat() * 360));
					if (fish != null) all.add(fish);
					farParticles(level, ParticleTypes.SPLASH, at, 8, 0.3, 0.1);
				}
			}
			// Each of them slaps somebody on the way down.
			for (Entity f : all) if (!f.isRemoved() && !f.onGround() && f.getDeltaMovement().y < -0.3) for (Mob m : monsters(level, f.position(), 1.2)) hit(p, m, 3, new Vec3(0, 0.2, 0));
			return t < 260;
		}, () -> all.forEach(this::vanish));
		return true;
	}

	private boolean firework(ServerPlayer p, ServerLevel level) {
		if (aimUp(p, 8) < 5) return false;
		during(t -> {
			if (!here(p, level)) return false;
			if (t % 5 != 1) return true;
			double a = t * 0.9, far = 5 + random.nextDouble() * 6;
			double x = p.getX() + Math.cos(a) * far, z = p.getZ() + Math.sin(a) * far;
			BlockPos ground = floor(level, x, p.getY(), z, 8, 12);
			if (ground == null) return t < 60;
			List<FireworkExplosion> list = new ArrayList<>();
			for (int i = 0; i < 1 + random.nextInt(2); i++) list.add(new FireworkExplosion(choose(List.of(FireworkExplosion.Shape.values())), IntArrayList.of(COLORS[random.nextInt(COLORS.length)], COLORS[random.nextInt(COLORS.length)]), IntArrayList.of(COLORS[random.nextInt(COLORS.length)]), random.nextBoolean(), random.nextInt(3) == 0));
			ItemStack stack = new ItemStack(Items.FIREWORK_ROCKET);
			stack.set(DataComponents.FIREWORKS, new Fireworks(1 + random.nextInt(2), list));
			level.addFreshEntity(new FireworkRocketEntity(level, x, ground.getY() + 1.1, z, stack));
			return t < 60;
		}, null);
		return true;
	}

	/** They do not like whoever does not like you. */
	private boolean bees(ServerPlayer p, ServerLevel level) {
		List<Bee> swarm = new ArrayList<>();
		for (int i = 0; i < 7; i++) {
			Vec3 at = p.position().add(random.nextGaussian(), 2 + random.nextDouble(), random.nextGaussian());
			if (!level.noCollision(AABB.ofSize(at, 0.7, 0.7, 0.7))) at = p.getEyePosition();
			Bee bee = spawn(EntityTypes.BEE, level, at, b -> {
			});
			if (bee != null) swarm.add(bee);
		}
		if (swarm.isEmpty()) return false;
		sound(p, SoundEvents.BEEHIVE_EXIT, 2, 0.7F);
		hover(p, Blocks.BEE_NEST.defaultBlockState(), 30, 0.8F);
		particles(level, ParticleTypes.FALLING_NECTAR, p.position().add(0, 2.2, 0), 20, 0.7, 0);
		during(t -> {
			for (Bee b : swarm) {
				if (b.isRemoved() || !b.isAlive() || b.level() != level) continue;
				Mob enemy = monsters(level, b.position(), 18).stream().filter(m -> !(boss(m))).min(Comparator.comparingDouble(m -> m.distanceToSqr(b))).orElse(null);
				if (t % 10 == 0 && enemy != null) {
					b.setPersistentAngerTarget(EntityReference.of(enemy));
					b.startPersistentAngerTimer();
					b.setTarget(enemy);
				} else if (t % 10 == 0 && here(p, level) && b.distanceTo(p) > 5) b.getNavigation().moveTo(p.getX(), p.getY() + 2, p.getZ(), 1.3);
				// The stinger is not enough against armour, so each of them also pinches.
				if (enemy != null && t % 12 == b.getId() % 12 && b.distanceTo(enemy) < 2) hit(p, enemy, 3, Vec3.ZERO);
			}
			return t < 320;
		}, () -> swarm.forEach(this::vanish));
		return true;
	}
}
