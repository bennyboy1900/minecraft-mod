package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/** Everybody becomes a superhero: the same one, or everybody somebody else. What each of them can do is in the kits. */
final class Heroes extends Run {
	/** Something that is under way. */
	interface Move {
		/** @return true when it is over */
		boolean tick();

		/** Always runs, also when the event ends in the middle of it. */
		default void end() {
		}
	}

	private record Later(int at, Runnable what) {
	}

	/** A creature somebody holds on to. It cannot do anything meanwhile. */
	private static final class Held {
		final boolean ai, gravity, safe;
		int count;

		Held(LivingEntity e) {
			ai = e instanceof Mob mob && mob.isNoAi();
			gravity = e.isNoGravity();
			safe = e.isPermanentlyInvulnerable();
		}
	}

	private static final int WAVE = 240, MOST_NEAR = 14;
	private final Hero all;
	private final Map<UUID, Kit> kits = new HashMap<>();
	private final List<Hero> deck = new ArrayList<>();
	private final List<Move> moves = new ArrayList<>();
	final List<Move> fresh = new ArrayList<>();
	private final List<Later> later = new ArrayList<>();
	private final Map<LivingEntity, Held> held = new HashMap<>();
	private int ids;
	/** Until this tick the whole world stands still, except for the players. */
	int frozenUntil = -1;

	/** @param all null when everybody becomes somebody else */
	Heroes(Hero all) {
		this.all = all;
	}

	boolean lottery() {
		return all == null;
	}

	Kit kit(ServerPlayer p) {
		Kit kit = kits.computeIfAbsent(p.getUUID(), id -> {
			Hero hero = all;
			if (hero == null) {
				if (deck.isEmpty()) {
					deck.addAll(List.of(Hero.values()));
					Collections.shuffle(deck, new java.util.Random(random.nextLong()));
				}
				hero = deck.removeLast();
			}
			Kit made = switch (hero) {
				case SPIDER -> new SpiderKit(this);
				case IRON -> new IronKit(this);
				case HULK -> new HulkKit(this);
				case FLASH -> new FlashKit(this);
				case BATMAN -> new BatKit(this);
				case SUPERMAN -> new SuperKit(this);
				case ANT -> new AntKit(this);
				case VENOM -> new VenomKit(this);
			};
			made.wake = time + (all == null ? Hero.REEL : 0) + Hero.CHANGE - 6;
			// The first ulti comes a little earlier, so that everybody gets to see two of them.
			made.energy = 250;
			return made;
		});
		if (kit.p != p) {
			kit.p = p;
			kit.keys = 0;
			kit.punchSince = kit.skillSince = kit.moveSince = -1;
			kit.mode = "";
			kit.anchor = null;
			kit.refresh();
		}
		return kit;
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		CompoundTag list = new CompoundTag();
		kits.forEach((id, kit) -> {
			CompoundTag t = new CompoundTag();
			t.putInt("hero", kit.hero.ordinal());
			// Counted from the begin of the event.
			t.putInt("since", kit.wake + 6 - Hero.CHANGE);
			list.put(id.toString(), t);
		});
		tag.put("heroes", list);
		tag.putBoolean("lottery", lottery());
	}

	@Override
	protected void join(ServerPlayer p) {
		if (p.isSpectator()) return;
		boolean first = !kits.containsKey(p.getUUID());
		Kit kit = kit(p);
		// Whoever flies that much should not have to count the blocks on the way down.
		featherLanding(p, length + 100);
		kit.passive();
		if (first && !lottery()) hear(p.level(), p.position(), kit.hero == Hero.HULK ? "tear" : kit.hero == Hero.IRON ? "suit" : "spark", 0.8, 0.9);
		match.markDirty();
	}

	@Override
	protected void leave(ServerPlayer p) {
		Kit kit = kits.get(p.getUUID());
		if (kit != null) kit.end();
	}

	@Override
	protected void stop() {
		for (List<Move> list : List.of(moves, fresh)) for (Move m : List.copyOf(list)) safely(m::end);
		moves.clear();
		fresh.clear();
		kits.values().forEach(k -> safely(k::end));
		if (frozenUntil >= 0) match.server.tickRateManager().setFrozen(false);
		held.forEach((e, h) -> free(e, h));
		held.clear();
		for (ServerPlayer p : match.online()) {
			Phase.ghost(p, 0);
			p.setInvisible(false);
		}
	}

	private static void safely(Runnable what) {
		try {
			what.run();
		} catch (RuntimeException e) {
			Lockout.LOGGER.error("A hero could not finish", e);
		}
	}

	// ------------------------------------------------------------------ time

	@Override
	protected void tick() {
		for (int i = 0; i < later.size(); i++) {
			Later l = later.get(i);
			if (l.at > time) continue;
			later.remove(i--);
			safely(l.what);
		}
		moves.addAll(fresh);
		fresh.clear();
		for (int i = 0; i < moves.size(); i++) {
			Move m = moves.get(i);
			boolean over = true;
			try {
				over = m.tick();
			} catch (RuntimeException e) {
				Lockout.LOGGER.error("A move of a hero failed", e);
			}
			if (!over) continue;
			moves.remove(i--);
			safely(m::end);
		}
		if (time > Hero.CHANGE && time % WAVE == 60 && left() > 200 && frozenUntil < 0) each(p -> reinforce(p, MOST_NEAR, 3 + random.nextInt(3)));
	}

	@Override
	protected void tick(ServerPlayer p) {
		if (!Hero.alive(p)) return;
		Kit kit = kit(p);
		p.resetFallDistance();
		if (kit.asleep()) {
			if (kit.hero == Hero.IRON && time < kit.wake && (kit.wake - time) % 6 == 0) hear(p.level(), p.position(), "suit", 0.7, 0.8 + random.nextDouble() * 0.4);
			if (kit.wake - time == 1) hear(p.level(), p.position(), switch (kit.hero) {
				case IRON -> "suit_done";
				case HULK -> "roar";
				case VENOM -> "screech";
				case ANT -> "shrink";
				case BATMAN -> "cape";
				case FLASH -> "bolt";
				case SUPERMAN -> "fly";
				case SPIDER -> "web";
			}, 1, 1);
			return;
		}
		if (!kit.ulting && time % 2 == 0) kit.charge(1);
		kit.tick();
		if (kit.punchSince >= 0 && kit.rapid() && time - kit.punchSince > 3) use(kit, Hero.PUNCH);
		if (kit.skillSince >= 0) kit.skillHeld(time - kit.skillSince);
		if (kit.moveSince >= 0) kit.moveHeld(time - kit.moveSince);
		if (time % 5 == 0) kit.showEnergy();
	}

	void later(int ticks, Runnable what) {
		later.add(new Later(time + ticks, what));
	}

	int id() {
		return ++ids;
	}

	// ------------------------------------------------------------------ keys

	@Override
	protected void action(ServerPlayer p, String what, int value) {
		if (!Hero.alive(p)) return;
		Kit kit = kit(p);
		if (what.startsWith("hero_mode:")) {
			String[] parts = what.substring(10).split("[:,]");
			String mode = parts.length > 0 ? parts[0] : "";
			Vec3 at = null;
			if (parts.length >= 4) try {
				at = new Vec3(Double.parseDouble(parts[1]), Double.parseDouble(parts[2]), Double.parseDouble(parts[3]));
			} catch (NumberFormatException e) {
				return;
			}
			if (at != null && (!Double.isFinite(at.lengthSqr()) || at.distanceTo(p.position()) > 200)) return;
			kit.mode = mode.length() > 12 ? "" : mode;
			kit.anchor = at;
			CompoundTag tag = at == null ? new CompoundTag() : at(at);
			tag.putInt("entity", p.getId());
			tag.putString("mode", kit.mode);
			tag.putInt("value", value);
			// The own client is always ahead of this.
			for (ServerPlayer o : match.online()) if (o != p) show(o, "hero_mode", tag.copy());
			return;
		}
		if (kit.asleep()) return;
		if (what.equals("hero_keys")) keys(kit, value);
		else if (what.equals("defend")) use(kit, Hero.GUARD);
		else if (what.startsWith("hero_")) kit.action(what.substring(5), value);
	}

	private void keys(Kit kit, int now) {
		int before = kit.keys;
		kit.keys = now;
		boolean sneaks = (now & Hero.HOLD_MOVE) != 0;
		if ((now & ~before & Hero.HOLD_SKILL) != 0) {
			if (sneaks && kit.energy >= Hero.FULL && !kit.ulting) {
				if (kit.moveSince >= 0) {
					kit.moveReleased(0);
					kit.moveSince = -1;
				}
				if (kit.ulti()) {
					kit.energy = 0;
					kit.dragon = 0;
					CompoundTag tag = new CompoundTag();
					tag.putInt("entity", kit.p.getId());
					showAll("hero_ulti", tag);
				}
			} else {
				kit.skillSince = time;
				use(kit, Hero.SKILL);
			}
		}
		if ((before & ~now & Hero.HOLD_SKILL) != 0 && kit.skillSince >= 0) {
			int since = kit.skillSince;
			kit.skillSince = -1;
			kit.skillReleased(time - since);
		}
		if ((now & ~before & Hero.HOLD_MOVE) != 0 && !kit.ulting) {
			kit.moveSince = time;
			use(kit, Hero.MOVE);
		}
		if ((before & ~now & Hero.HOLD_MOVE) != 0 && kit.moveSince >= 0) {
			int since = kit.moveSince;
			kit.moveSince = -1;
			kit.moveReleased(time - since);
		}
		if ((now & ~before & Hero.HOLD_PUNCH) != 0) {
			kit.punchSince = time;
			use(kit, Hero.PUNCH);
		}
		if ((now & Hero.HOLD_PUNCH) == 0) kit.punchSince = -1;
	}

	void use(Kit kit, int power) {
		if (kit.ulting && !kit.hero.equals(Hero.FLASH) && !kit.hero.equals(Hero.BATMAN)) return;
		if (time < kit.ready[power]) return;
		boolean done = switch (power) {
			case Hero.PUNCH -> kit.punch();
			case Hero.SKILL -> kit.skill();
			case Hero.MOVE -> kit.move();
			default -> kit.guard();
		};
		if (done && kit.wait(power) > 0) rest(kit, power, kit.wait(power));
	}

	/** Whoever flies or swings keeps its own speed on the client, so that has to hear of it too. */
	@Override
	protected void launch(ServerPlayer player, Vec3 motion) {
		super.launch(player, motion);
		Kit kit = kits.get(player.getUUID());
		if (kit != null && !kit.mode.isEmpty()) show(player, "hero_shove", at(motion));
	}

	void rest(Kit kit, int power, int ticks) {
		kit.ready[power] = time + ticks;
		if (ticks > 8) cooldown(kit.p, kit.hero.power(power), ticks);
	}

	// ------------------------------------------------------------------ questions of the game

	@Override
	protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		Kit kit = kits.get(p.getUUID());
		if (kit == null || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
		if (kit.ulting || kit.untouchable > time || kit.asleep() || source.is(DamageTypeTags.IS_FALL) || Phase.ghosts(p) || source.is(net.minecraft.world.damagesource.DamageTypes.FLY_INTO_WALL)) return 0;
		return kit.hurt(source, amount);
	}

	@Override
	protected float damageDealt(ServerPlayer p, LivingEntity victim, DamageSource source, float amount) {
		Kit kit = kits.get(p.getUUID());
		return kit == null ? amount : kit.deals(victim, source, amount);
	}

	@Override
	protected double visibility(ServerPlayer p) {
		Kit kit = kits.get(p.getUUID());
		return kit != null && kit.ulting && kit.hero != Hero.BATMAN ? 0.1 : 1;
	}

	/** Bells and note blocks are too much for one of them. */
	@Override
	protected boolean useBlock(ServerPlayer p, BlockPos pos) {
		BlockState state = p.level().getBlockState(pos);
		if (state.is(Blocks.BELL) || state.is(Blocks.NOTE_BLOCK)) kits.values().forEach(k -> {
			if (k instanceof VenomKit venom && k.p.level() == p.level() && Hero.alive(k.p)) venom.noise(Vec3.atCenterOf(pos));
		});
		return false;
	}

	// ------------------------------------------------------------------ fighting

	/** Whom this hero may hurt. Friends only where players may hurt each other at all. */
	boolean enemy(ServerPlayer by, Entity e) {
		if (e == by || !(e instanceof LivingEntity) || !e.isAlive() || e.isSpectator() || e instanceof ArmorStand) return false;
		if (e instanceof ServerPlayer other) return ((ServerLevel) e.level()).isPvpAllowed() && by.canHarmPlayer(other) && !other.isCreative();
		return !(e instanceof TamableAnimal pet && pet.isOwnedBy(by));
	}

	/** Damage with the name of the hero on it, and a push. */
	boolean strike(Kit by, LivingEntity e, double amount, Vec3 motion) {
		return strike(by, e, amount, motion, 0);
	}

	/** @param stop so many ticks both of them stand still before the blow shows */
	boolean strike(Kit by, LivingEntity e, double amount, Vec3 motion, int stop) {
		if (!enemy(by.p, e)) return false;
		ServerLevel level = (ServerLevel) e.level();
		if (amount > 0 && !hurt(by, e, amount)) motion = motion.scale(0.6);
		by.hit(amount);
		if (stop > 0) {
			CompoundTag tag = new CompoundTag();
			tag.putInt("entity", by.p.getId());
			tag.putInt("other", e.getId());
			tag.putInt("ticks", stop);
			tag.putDouble("hard", amount);
			showAll("hero_stop", tag);
			if (!(e instanceof ServerPlayer)) {
				e.setDeltaMovement(0, 0, 0);
				e.needsSync = true;
			}
			Vec3 way = motion;
			later(stop, () -> move(e, way));
		} else move(e, motion);
		particles(level, ParticleTypes.CRIT, e.getBoundingBox().getCenter(), 8 + (int) amount, 0.3, 0.35);
		return true;
	}

	/** Hurts without any push. @return whether it went through */
	boolean hurt(Kit by, LivingEntity e, double amount) {
		ServerLevel level = (ServerLevel) e.level();
		if (e instanceof ServerPlayer) amount /= 3;
		if (e instanceof EnderDragon) {
			// An ulti takes an eighth of its life at the most.
			float before = e.getHealth();
			if (by.ulting) {
				double room = e.getMaxHealth() / 8 - by.dragon;
				if (room <= 0.5) return false;
				amount = Math.min(amount, (room - 1) * 4);
			}
			e.setInvulnerableTime(0);
			boolean done = e.hurtServer(level, level.damageSources().playerAttack(by.p), (float) Math.max(0.1, amount));
			by.dragon += Math.max(0, before - e.getHealth());
			return done;
		}
		e.setInvulnerableTime(0);
		return e.hurtServer(level, level.damageSources().playerAttack(by.p), (float) amount);
	}

	void move(LivingEntity e, Vec3 motion) {
		if (e.isRemoved() || held.containsKey(e)) return;
		if (e instanceof ServerPlayer other) {
			launch(other, motion);
			softLanding(other, 160);
			return;
		}
		if (e instanceof EnderDragon) return;
		double held = 1 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
		e.setDeltaMovement(e.getDeltaMovement().scale(0.2).add(motion.scale(Math.max(0.35, held))));
		e.needsSync = true;
	}

	static List<LivingEntity> near(ServerLevel level, Vec3 at, double r) {
		return level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, r * 2, r * 2, r * 2), e -> e.isAlive() && !e.isSpectator() && e.getBoundingBox().distanceToSqr(at) <= r * r);
	}

	List<LivingEntity> foes(Kit by, Vec3 at, double r) {
		return near(by.level(), at, r).stream().filter(e -> enemy(by.p, e)).toList();
	}

	/** Whoever is looked at, the closer to the middle of the view the better. */
	LivingEntity aimed(Kit by, double reach, double wide, Predicate<LivingEntity> which) {
		Vec3 eye = by.p.getEyePosition(), look = by.look();
		LivingEntity best = null;
		double most = 0;
		for (LivingEntity e : by.level().getEntitiesOfClass(LivingEntity.class, by.p.getBoundingBox().inflate(reach), e -> enemy(by.p, e) && which.test(e))) {
			Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
			double far = Math.max(0.1, Math.sqrt(e.getBoundingBox().distanceToSqr(eye)));
			if (far > reach) continue;
			// Big ones and close ones are easy to hit.
			double angle = Math.acos(Math.clamp(to.normalize().dot(look), -1, 1)) - Math.atan2(e.getBbWidth() / 2, Math.max(0.5, to.length()));
			if (angle > wide * (far < 3 ? 1.8 : 1) || !by.p.hasLineOfSight(e)) continue;
			double score = 3 - angle * 2.2 / wide - far / reach;
			if (score > most) {
				most = score;
				best = e;
			}
		}
		return best;
	}

	LivingEntity aimed(Kit by, double reach, double wide) {
		return aimed(by, reach, wide, e -> true);
	}

	static BlockHitResult wall(ServerLevel level, Vec3 from, Vec3 to) {
		return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
	}

	/** Where the view ends: at a block or at the end of the reach. */
	static Vec3 aim(Kit by, double reach) {
		Vec3 eye = by.p.getEyePosition();
		return wall(by.level(), eye, eye.add(by.look().scale(reach))).getLocation();
	}

	static boolean solid(ServerLevel level, BlockPos pos) {
		return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}

	/** The top block of the ground near a height. */
	static BlockPos floor(ServerLevel level, double x, double y, double z, int up, int down) {
		BlockPos start = BlockPos.containing(x, y, z);
		for (int i = up; i >= -down; i--) {
			BlockPos pos = start.above(i);
			if (solid(level, pos) && !solid(level, pos.above())) return pos;
		}
		return null;
	}

	/** Free blocks above somebody, up to this many. */
	static double room(ServerLevel level, Vec3 from, double most) {
		BlockHitResult hit = wall(level, from, from.add(0, most, 0));
		return hit.getType() == HitResult.Type.MISS ? most : hit.getLocation().y - from.y;
	}

	static Vec3 out(Vec3 from, Entity e, Vec3 otherwise) {
		Vec3 v = e.position().subtract(from).multiply(1, 0, 1);
		return v.lengthSqr() < 0.01 ? otherwise : v.normalize();
	}

	static List<Projectile> shots(ServerLevel level, Vec3 at, double r, Entity not) {
		return level.getEntitiesOfClass(Projectile.class, AABB.ofSize(at, r * 2, r * 2, r * 2), e -> e.isAlive() && e.getOwner() != not && e.position().distanceTo(at) < r && e.getDeltaMovement().lengthSqr() > 0.01);
	}

	/** Back to where it came from. */
	void turnBack(Kit by, Projectile shot, double speed) {
		Entity owner = shot.getOwner();
		Vec3 way = owner == null || owner == by.p ? shot.getDeltaMovement().normalize().scale(-1) : owner.getBoundingBox().getCenter().add(0, owner.distanceTo(shot) * 0.02, 0).subtract(shot.position()).normalize();
		shot.setOwner(by.p);
		shot.setDeltaMovement(way.scale(speed));
		shot.needsSync = true;
		particles(by.level(), ParticleTypes.CRIT, shot.position(), 8, 0.1, 0.3);
	}

	// ------------------------------------------------------------------ holding

	/** From now on this one only moves where it is put. */
	void hold(LivingEntity e) {
		Held h = held.computeIfAbsent(e, Held::new);
		if (h.count++ > 0) return;
		if (e instanceof Mob mob) mob.setNoAi(true);
		e.setNoGravity(true);
		e.setPermanentlyInvulnerable(true);
		e.setDeltaMovement(0, 0, 0);
	}

	boolean holds(LivingEntity e) {
		return held.containsKey(e);
	}

	void release(LivingEntity e) {
		Held h = held.get(e);
		if (h == null || --h.count > 0) return;
		held.remove(e);
		free(e, h);
	}

	private static void free(LivingEntity e, Held h) {
		if (e.isRemoved()) return;
		if (e instanceof Mob mob) mob.setNoAi(h.ai);
		e.setNoGravity(h.gravity);
		e.setPermanentlyInvulnerable(h.safe);
		e.needsSync = true;
	}

	/** Puts somebody who is held to a place. Players are only pulled there. */
	void put(LivingEntity e, Vec3 at) {
		if (e instanceof EnderDragon) return;
		if (e instanceof ServerPlayer p) {
			Vec3 way = at.subtract(p.position()).scale(0.5);
			launch(p, way.length() > 2 ? way.normalize().scale(2) : way);
			return;
		}
		e.setPos(at.x, at.y, at.z);
		e.setDeltaMovement(0, 0, 0);
		e.needsSync = true;
	}

	/** Turns the picture of a creature. The clients keep it at the hands of the holder. */
	void grip(LivingEntity e, Entity by, Vec3 offset, double tilt, double spin, int ticks) {
		grip(e, by, offset, tilt, spin, ticks, false);
	}

	/** The clients show how it ends in the mouth of somebody. */
	void eat(LivingEntity e, Entity by, int ticks) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("other", e.getId());
		tag.putInt("entity", by.getId());
		tag.putBoolean("eaten", true);
		tag.putInt("ticks", ticks);
		showAll("hero_grip", tag);
	}

	/** @param hand whether it hangs by the neck in the right hand, wherever that is */
	void grip(LivingEntity e, Entity by, Vec3 offset, double tilt, double spin, int ticks, boolean hand) {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("hand", hand);
		tag.putInt("other", e.getId());
		tag.putInt("entity", by == null ? -1 : by.getId());
		tag.putDouble("r", offset.x);
		tag.putDouble("u", offset.y);
		tag.putDouble("f", offset.z);
		tag.putDouble("tilt", tilt);
		tag.putDouble("spin", spin);
		tag.putInt("ticks", ticks);
		showAll("hero_grip", tag);
	}

	static Vec3 local(Kit by, Vec3 offset) {
		return by.p.position().add(by.side().scale(offset.x)).add(0, offset.y, 0).add(by.flat().scale(offset.z));
	}

	/** The other way round: where a place is, seen from the hero. */
	static Vec3 seen(Kit by, Vec3 at) {
		Vec3 off = at.subtract(by.p.position());
		return new Vec3(off.dot(by.side()), off.y, off.dot(by.flat()));
	}

	private static boolean fits(LivingEntity e, Vec3 at) {
		return e.level().noBlockCollision(e, e.getDimensions(e.getPose()).makeBoundingBox(at).deflate(0.06));
	}

	/**
	 * Brings somebody who is held to a place, around whatever is in the way and never through it.
	 *
	 * @param slides whether it may slip along walls and over low edges
	 * @return whether it got there
	 */
	boolean carry(LivingEntity e, Vec3 to, boolean slides) {
		Vec3 at = e.position(), way = to.subtract(at);
		int parts = (int) Math.clamp(Math.ceil(way.length() / 0.3), 1, 40);
		Vec3 step = way.scale(1.0 / parts);
		boolean stuck = !fits(e, at), whole = true;
		for (int i = 0; i < parts; i++) {
			Vec3 next = at.add(step);
			if (stuck || fits(e, next)) {
				// Somebody who already is inside of something may leave it.
				stuck = stuck && !fits(e, next);
				at = next;
				continue;
			}
			whole = false;
			if (!slides) break;
			Vec3[] others = {at.add(step).add(0, 0.5, 0), at.add(step.x, 0, 0), at.add(0, 0, step.z), at.add(0, step.y, 0)};
			for (Vec3 other : others) if (other.distanceToSqr(at) > 1e-5 && fits(e, other)) {
				at = other;
				break;
			}
		}
		if (!stuck || fits(e, at)) put(e, at);
		return whole;
	}

	private static double free(ServerLevel level, Vec3 from, Vec3 way, double most) {
		BlockHitResult hit = wall(level, from, from.add(way.normalize().scale(most)));
		return hit.getType() == HitResult.Type.MISS ? 1 : hit.getLocation().distanceTo(from) / most;
	}

	/** The direction in which there is the most room: ahead for what flies, on the right for the camera. The own view is the best if it is good enough. */
	static float open(ServerLevel level, Vec3 at, float yaw, double ahead, double behind) {
		Vec3 eye = at.add(0, 1.2, 0);
		float best = yaw;
		double most = -10;
		for (int i = 0; i < 16; i++) {
			float off = (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * 22.5F;
			Vec3 flat = Vec3.directionFromRotation(0, yaw + off), side = Vec3.directionFromRotation(0, yaw + off + 90);
			double good = 2 * free(level, eye, flat, ahead) + 0.6 * free(level, eye, flat.add(0, 0.6, 0), ahead) + free(level, eye, side, 5) + 0.4 * free(level, eye, side.scale(-1), 3) - Math.abs(off) / 180 * 0.7;
			if (behind > 0) good += 2 * free(level, eye, flat.scale(-1), behind);
			if (good > most) {
				most = good;
				best = yaw + off;
			}
		}
		return best;
	}

	/** From now on the hero looks there, whatever the mouse does. Ends together with the hanging. */
	void stage(Kit by, float yaw, int ticks) {
		by.staged = yaw;
		// Everybody else makes room, or they stand in the picture.
		for (Mob mob : by.level().getEntitiesOfClass(Mob.class, by.p.getBoundingBox().inflate(7, 4, 7), m -> !holds(m) && m != by.star && !m.isNoAi())) {
			Vec3 off = mob.position().subtract(by.p.position()).multiply(1, 0, 1);
			off = off.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : off.normalize();
			mob.setTarget(null);
			mob.setDeltaMovement(off.x * 0.8, 0.35, off.z * 0.8);
			mob.needsSync = true;
		}
		CompoundTag tag = new CompoundTag();
		tag.putFloat("yaw", yaw);
		tag.putInt("ticks", ticks);
		show(by.p, "hero_still", tag);
	}

	/** The last way through the air, slow enough to follow. Under the sky it ends as a star, and at a wall it ends at that wall. */
	final class Flight {
		private static final int FAR = 46;
		private final Kit by;
		private final LivingEntity e;
		private Vec3 way;
		private int age, crash = -1;

		Flight(Kit by, LivingEntity e, double spin) {
			this.by = by;
			this.e = e;
			ServerLevel level = (ServerLevel) e.level();
			Vec3 from = e.getBoundingBox().getCenter();
			double most = -1;
			for (double up : new double[]{0.45, 0.75, 0.2, 1.3}) {
				Vec3 one = by.flat().add(0, up, 0).normalize();
				double good = free(level, from, one, 50) - Math.abs(up - 0.45) * 0.15;
				if (good > most) {
					most = good;
					way = one.scale(0.85);
				}
			}
			grip(e, null, Vec3.ZERO, 180, spin, FAR + 12);
		}

		/** @return true when there is nothing more to see */
		boolean tick() {
			age++;
			ServerLevel level = (ServerLevel) e.level();
			if (crash >= 0) {
				if (age == crash + 16) {
					farParticles(level, ParticleTypes.POOF, e.getBoundingBox().getCenter(), 24, 0.5, 0.05);
					e.setInvisible(true);
				}
				return age >= crash + 26;
			}
			if (age <= FAR && !carry(e, e.position().add(way), false)) {
				crash = age;
				Vec3 at = e.getBoundingBox().getCenter(), to = at.add(way.normalize().scale(e.getBbWidth() / 2 + 1.5));
				BlockHitResult hit = wall(level, at, to);
				BlockState state = level.getBlockState(hit.getType() == HitResult.Type.MISS ? BlockPos.containing(to) : hit.getBlockPos());
				if (!state.isAir()) farParticles(level, dust(state), hit.getLocation(), 50, 0.6, 0.2);
				farParticles(level, ParticleTypes.EXPLOSION, hit.getLocation(), 2, 0.4, 0);
				hear(level, at, "slam", 1.1, 1.1);
				quake(at, 0.8);
				grip(e, null, Vec3.ZERO, 180, 0, 30);
				return false;
			}
			if (age < FAR) {
				farParticles(level, ParticleTypes.CLOUD, e.getBoundingBox().getCenter(), 2, 0.15, 0.01);
				way = way.scale(1.015).add(0, -0.003, 0);
			}
			if (age == FAR) {
				burst("twinkle", e.getBoundingBox().getCenter(), 3);
				hearOnly(by.p, "twinkle", 0.8, 1);
				e.setInvisible(true);
			}
			return age >= FAR + 14;
		}
	}

	// ------------------------------------------------------------------ the last act

	/**
	 * Somebody would die now. If it is the biggest one so far it is kept for the finisher instead.
	 *
	 * @return true if it stays alive for the moment
	 */
	boolean doom(Kit by, LivingEntity e) {
		if (e instanceof ServerPlayer || e instanceof EnderDragon || e instanceof WitherBoss || e == by.star) return e == by.star;
		if (by.star != null && by.star.isAlive()) {
			if (weight(e) <= weight(by.star)) return false;
			LivingEntity small = by.star;
			by.star = null;
			release(small);
			kill(by, small);
		}
		by.star = e;
		hold(e);
		return true;
	}

	static double weight(LivingEntity e) {
		return e.getMaxHealth() * (0.5 + e.getBbWidth() * e.getBbWidth() * e.getBbHeight());
	}

	/** Damage during an ulti: whoever would die of it may be needed for the finisher. */
	void ultiHit(Kit by, LivingEntity e, double amount, Vec3 motion) {
		if (!enemy(by.p, e) || e == by.star) return;
		if (e.getHealth() + e.getAbsorptionAmount() <= amount && doom(by, e)) return;
		strike(by, e, amount, motion);
	}

	void kill(Kit by, LivingEntity e) {
		if (e.isRemoved() || !e.isAlive()) return;
		release(e);
		held.remove(e);
		e.setPermanentlyInvulnerable(false);
		e.setInvulnerableTime(0);
		ServerLevel level = (ServerLevel) e.level();
		if (!e.hurtServer(level, level.damageSources().playerAttack(by.p), Math.max(1000, e.getMaxHealth() * 20)) || e.isAlive()) {
			e.setHealth(0.5F);
			e.setInvulnerableTime(0);
			e.hurtServer(level, level.damageSources().genericKill(), Float.MAX_VALUE);
		}
	}

	/** The end of the star: its things fall where they are wanted, and the picture of it is gone. */
	void finishStar(Kit by, Vec3 drops) {
		LivingEntity e = by.star;
		by.star = null;
		if (e == null || e.isRemoved()) return;
		if (drops != null) {
			grip(e, null, Vec3.ZERO, 0, 0, 0);
			gone(e, 60);
			e.setInvisible(true);
			e.setPos(drops.x, drops.y, drops.z);
		}
		kill(by, e);
		boast(by, e.getType().getDescription());
	}

	/** Nobody sees this one any more. An invisible creature would still show its helmet. */
	void gone(Entity e, int ticks) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("other", e.getId());
		tag.putInt("ticks", ticks);
		showAll("hero_gone", tag);
	}

	/** One line for everybody. */
	void boast(Kit by, Component victim) {
		Component line = Component.translatable("event.lockout.hero." + by.hero.key() + ".line." + random.nextInt(3), by.p.getDisplayName(), victim).withColor(by.hero.color);
		match.online().forEach(p -> p.sendSystemMessage(line));
	}

	/** Holds the player at a place while the ulti is in charge. The client goes there smoothly. */
	void hang(Kit by, Vec3 at, int ticks) {
		CompoundTag tag = at(at);
		tag.putInt("ticks", ticks);
		show(by.p, "hero_hang", tag);
	}

	/** Leads somebody who already hangs along a way, tick by tick. */
	void lead(Kit by, Vec3 at, int ticks) {
		CompoundTag tag = at(at);
		tag.putInt("ticks", ticks);
		tag.putBoolean("on", true);
		show(by.p, "hero_hang", tag);
	}

	void hangOff(Kit by) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("ticks", 0);
		show(by.p, "hero_hang", tag);
		if (Float.isNaN(by.staged)) return;
		by.staged = Float.NaN;
		show(by.p, "hero_still", tag.copy());
	}

	/** The camera of the hero leaves the head for a while. */
	void film(Kit by, String shot, int ticks, Vec3 at, Entity other) {
		CompoundTag tag = at(at == null ? by.p.position() : at);
		tag.putString("shot", shot);
		tag.putInt("ticks", ticks);
		tag.putInt("other", other == null ? -1 : other.getId());
		tag.putFloat("yaw", by.yaw());
		show(by.p, "hero_film", tag);
	}

	// ------------------------------------------------------------------ the world breaks

	/** Chests, beds and portals always stay. */
	boolean breaks(BlockGetter level, BlockPos pos, BlockState state) {
		return !state.isAir() && state.getDestroySpeed(level, pos) >= 0 && !state.hasBlockEntity() && !state.is(BlockTags.BEDS) && !state.is(Blocks.OBSIDIAN) && !state.is(Blocks.CRYING_OBSIDIAN)
				&& !state.is(Blocks.NETHER_PORTAL) && !state.is(Blocks.END_PORTAL_FRAME) && !state.is(Blocks.REINFORCED_DEEPSLATE)
				&& !(level instanceof ServerLevel l && match.temp.contains(l, pos));
	}

	private final class Blast extends ExplosionDamageCalculator {
		final Kit by;
		final double harm;

		Blast(Kit by, double harm) {
			this.by = by;
			this.harm = harm;
		}

		@Override
		public boolean shouldBlockExplode(Explosion explosion, BlockGetter level, BlockPos pos, BlockState state, float power) {
			return breaks(level, pos, state);
		}

		@Override
		public boolean shouldDamageEntity(Explosion explosion, Entity e) {
			return harm > 0 && !(e instanceof ItemEntity) && !(e instanceof ExperienceOrb) && enemy(by.p, e) && !(e instanceof LivingEntity living && (held.containsKey(living) || by.ulting && living.getHealth() < 60)) && !(e instanceof EnderDragon);
		}

		@Override
		public float getKnockbackMultiplier(Entity entity) {
			return entity == by.p || entity instanceof ServerPlayer && harm == 0 ? 0 : 1;
		}

		@Override
		public float getEntityDamageAmount(Explosion explosion, Entity entity, float exposure) {
			return (float) (super.getEntityDamageAmount(explosion, entity, exposure) * harm);
		}
	}

	/** An explosion like that of TNT, with a crater and with blocks that fly. Never hurts the hero. */
	void boom(Kit by, ServerLevel level, Vec3 at, double r, boolean fire, double harm) {
		int flying = (int) Math.min(12, r * 2.4);
		BlockPos middle = BlockPos.containing(at);
		int reach = (int) Math.ceil(r);
		for (int i = 0; i < flying * 4 && flying > 0; i++) {
			BlockPos pos = middle.offset(random.nextInt(reach * 2 + 1) - reach, random.nextInt(reach * 2 + 1) - reach, random.nextInt(reach * 2 + 1) - reach);
			BlockState state = level.getBlockState(pos);
			if (!state.isCollisionShapeFullBlock(level, pos) || !breaks(level, pos, state) || state.getDestroySpeed(level, pos) > 4 || !Fling.whole(state)) continue;
			Vec3 up = Vec3.atCenterOf(pos).subtract(at).normalize().scale(0.35 + random.nextDouble() * 0.2 * Math.min(3, r)).add(0, 0.4 + random.nextDouble() * 0.16 * Math.min(4, r), 0);
			Fling.tear(level, pos, up).dropItem = false;
			flying--;
		}
		level.explode(by.p, level.damageSources().explosion(by.p, by.p), new Blast(by, harm), at.x, at.y, at.z, (float) r, fire, Level.ExplosionInteraction.BLOCK);
		quake(at, Math.min(1.6, 0.3 + r * 0.22));
	}

	/** Breaks one block and throws it, if it may be broken. */
	boolean smash(ServerLevel level, BlockPos pos, Vec3 motion, double hardest) {
		BlockState state = level.getBlockState(pos);
		if (!breaks(level, pos, state) || state.getDestroySpeed(level, pos) > hardest || !state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty()) return false;
		if (motion != null && Fling.whole(state) && state.isCollisionShapeFullBlock(level, pos)) Fling.tear(level, pos, motion).dropItem = false;
		else level.destroyBlock(pos, false);
		particles(level, dust(state), Vec3.atCenterOf(pos), 12, 0.35, 0.15);
		return true;
	}

	/** Makes room for a body. @return how many blocks were in the way */
	int clear(ServerLevel level, AABB box, Vec3 motion, double hardest) {
		int n = 0;
		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
			if (!solid(level, pos)) continue;
			BlockState state = level.getBlockState(pos);
			if (!smash(level, pos.immutable(), random.nextInt(3) == 0 && motion != null ? motion.add(random.nextGaussian() * 0.15, 0.25, random.nextGaussian() * 0.15) : null, hardest)) continue;
			if (n++ < 3) state.getSounds(level).breakSound().ifPresent(s -> sound(level, Vec3.atCenterOf(pos), s, 1, 0.7F));
		}
		return n;
	}

	/** A shaft up through whatever is above, until the sky or as far as it goes. */
	void shaft(Kit by, ServerLevel level, Vec3 from, int most) {
		double free = room(level, from, 12);
		if (free >= 12) return;
		for (int y = (int) free, solid = 0; y < most; y += 2) {
			Vec3 at = from.add(0, y + 0.5, 0);
			boolean open = room(level, at, 6) >= 6 && !solid(level, BlockPos.containing(at));
			if (open && solid > 0) break;
			if (open) continue;
			solid++;
			int wait = solid;
			later(wait, () -> boom(by, level, at, 2.6, false, 0));
		}
	}

	/** The ground runs away in rings and throws up whatever lies on it. */
	void wave(Kit by, ServerLevel level, Vec3 at, double far, double high, double damage, double throwing) {
		CompoundTag tag = at(at);
		tag.putDouble("far", far);
		tag.putDouble("high", high);
		showAll("hero_wave", tag);
		Set<LivingEntity> hit = new HashSet<>();
		fresh.add(new Move() {
			double r = 1;

			@Override
			public boolean tick() {
				r += 0.8;
				for (LivingEntity e : near(level, at, r)) {
					if (hit.contains(e) || Math.abs(e.getY() - at.y) > 5) continue;
					hit.add(e);
					double k = 1 - r / (far + 4);
					Vec3 motion = out(at, e, new Vec3(0, 0, 0)).scale(0.7 * k + 0.2).add(0, 0.5 + 0.8 * k, 0);
					if (by.ulting) ultiHit(by, e, damage * k, motion);
					else strike(by, e, damage * k, motion);
				}
				for (int i = 0; i < r * throwing; i++) {
					double a = random.nextDouble() * Math.PI * 2;
					BlockPos pos = floor(level, at.x + Math.cos(a) * r, at.y, at.z + Math.sin(a) * r, 3, 5);
					if (pos == null) continue;
					BlockState state = level.getBlockState(pos);
					if (!state.isCollisionShapeFullBlock(level, pos) || state.getDestroySpeed(level, pos) > 3 || !breaks(level, pos, state) || !Fling.whole(state)) continue;
					if (!level.getBlockState(pos.above()).isAir() && level.getBlockState(pos.above()).canBeReplaced()) level.destroyBlock(pos.above(), false);
					Fling.tear(level, pos, new Vec3(Math.cos(a) * 0.12, 0.4 + random.nextDouble() * 0.35, Math.sin(a) * 0.12)).dropItem = false;
				}
				return r >= far;
			}
		});
	}

	void quake(Vec3 at, double hard) {
		CompoundTag tag = at(at);
		tag.putDouble("hard", hard);
		showAll("hero_quake", tag);
	}

	void dustRing(ServerLevel level, Vec3 at, double r, int n) {
		for (int i = 0; i < n; i++) {
			double a = Math.PI * 2 * i / n;
			BlockPos pos = BlockPos.containing(at.x + Math.cos(a) * r, at.y - 0.5, at.z + Math.sin(a) * r);
			BlockState state = level.getBlockState(pos);
			level.sendParticles(state.isAir() ? ParticleTypes.POOF : dust(state), at.x + Math.cos(a) * r, at.y + 0.2, at.z + Math.sin(a) * r, 0, Math.cos(a), 0.4, Math.sin(a), 0.4);
		}
	}

	// ------------------------------------------------------------------ for the clients

	/** A line from the hand of somebody to a place or to somebody else. */
	void web(Kit by, String kind, Vec3 to, Entity other, int ticks) {
		CompoundTag tag = at(to == null ? other.position() : to);
		tag.putInt("entity", by.p.getId());
		tag.putInt("other", other == null ? -1 : other.getId());
		tag.putString("kind", kind);
		tag.putInt("ticks", ticks);
		showAll("hero_web", tag);
	}

	/** Something small that flies. The clients draw the way between two of these messages. */
	void fly(int id, String kind, Vec3 at, Vec3 way) {
		CompoundTag tag = at(at);
		tag.putInt("n", id);
		tag.putString("kind", kind);
		tag.putDouble("dx", way.x);
		tag.putDouble("dy", way.y);
		tag.putDouble("dz", way.z);
		showAll("hero_fly", tag);
	}

	void flyEnd(int id) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("n", id);
		tag.putBoolean("over", true);
		showAll("hero_fly", tag);
	}

	/** A ray from the body of the hero: to a place, or along the view as long as it lasts. */
	void beam(Kit by, String kind, Vec3 to, int ticks) {
		CompoundTag tag = to == null ? new CompoundTag() : at(to);
		tag.putInt("entity", by.p.getId());
		tag.putString("kind", kind);
		tag.putInt("ticks", ticks);
		showAll("hero_beam", tag);
	}

	/** Something on the outside of a creature: ants, webs, ice, slime. 0 ticks take it away. */
	void cover(Entity e, String kind, int ticks) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("other", e.getId());
		tag.putString("kind", kind);
		tag.putInt("ticks", ticks);
		showAll("hero_cover", tag);
	}

	void burst(String kind, Vec3 at, double size) {
		CompoundTag tag = at(at);
		tag.putString("kind", kind);
		tag.putDouble("size", size);
		showAll("hero_burst", tag);
	}

	/** One of ten blows a second. Many messages, so only for those who can see it. */
	void showFlurry(Kit by, boolean left, boolean hit) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", by.p.getId());
		tag.putBoolean("left", left);
		tag.putBoolean("hit", hit);
		for (ServerPlayer o : match.online()) if (o.level() == by.level() && o.distanceToSqr(by.p) < 64 * 64) show(o, "hero_flurry", tag.copy());
	}

	void marks(Kit by, List<? extends Entity> targets, int ticks) {
		CompoundTag tag = new CompoundTag();
		ListTag list = new ListTag();
		for (Entity e : targets) {
			CompoundTag t = new CompoundTag();
			t.putInt("other", e.getId());
			list.add(t);
		}
		tag.put("list", list);
		tag.putInt("ticks", ticks);
		show(by.p, "hero_marks", tag);
	}

	void hear(ServerLevel level, Vec3 at, String name, double volume, double pitch) {
		double far = Math.max(1, volume) * 16 + 24;
		HeroSounds.play(level.players().stream().filter(p -> p.position().distanceTo(at) < far).toList(), at, name, volume, pitch * (0.95 + random.nextDouble() * 0.1), random.nextLong(), this::later);
	}

	void hearOnly(ServerPlayer p, String name, double volume, double pitch) {
		HeroSounds.play(List.of(p), p.getEyePosition(), name, volume * 0.8, pitch, random.nextLong(), this::later);
	}

	void tell(ServerPlayer p, String key, Object... args) {
		p.sendOverlayMessage(Component.translatable("event.lockout.hero." + key, args).withColor(0xFFC83D));
	}

	/** The nearest creature to a place. */
	static LivingEntity nearest(List<LivingEntity> list, Vec3 at) {
		return list.stream().min(Comparator.comparingDouble(e -> e.position().distanceToSqr(at))).orElse(null);
	}
}
