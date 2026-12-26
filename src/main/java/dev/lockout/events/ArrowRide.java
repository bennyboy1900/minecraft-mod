package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Whoever shoots sits on the arrow, as a tiny person. The flight itself happens on the client, because players move
 * themselves in Minecraft; the server looks after the size, the damage and the arrow that flies on alone.
 */
public final class ArrowRide extends Run {
	/** What a rider tells the server. */
	public static final int JUMP = 0, WALL = 1;
	/** How small somebody is on an arrow. */
	public static final double SIZE = 0.35;
	private static ArrowRide live;

	private static final class Ride {
		Vec3 last, way;

		Ride(Vec3 at, Vec3 way) {
			last = at;
			this.way = way;
		}
	}

	private final Set<UUID> given = new HashSet<>();
	private final Map<UUID, Ride> rides = new HashMap<>();
	/** When somebody has got off, so that leaves do not close around them at once. */
	private final Map<UUID, Integer> off = new HashMap<>();

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("mechanics");
		g.add("arrow_rider", "spectral_arrow", "good", 3, 75, 1.4, "bow body push gravity", s -> true, ArrowRide::new);
		return g.list;
	}

	@Override
	protected void start() {
		live = this;
	}

	@Override
	protected void join(ServerPlayer p) {
		if (!given.add(p.getUUID())) return;
		MagicBow.lend(p, Marks.RIDING, "rider_bow", 0x7FE0FF, "Arrow Rider", "You sit on whatever", "you shoot with it.");
		sound(p, SoundEvents.BREEZE_CHARGE, 0.8F, 1.6F);
		particles(p.level(), ParticleTypes.CLOUD, p.position().add(0, 1, 0), 24, 0.4, 0.06);
	}

	@Override
	protected void leave(ServerPlayer p) {
		dismount(p);
		Phase.rustle(p, false);
	}

	/** Called when a bow is let go. @return true if somebody sits on the arrow now, and there is no other */
	public static boolean shoot(ItemStack bow, Level level, LivingEntity shooter, int held) {
		if (!bow.has(Marks.RIDING) || !(level instanceof ServerLevel) || !(shooter instanceof ServerPlayer p)) return false;
		if (live == null || !live.match.isPlaying(p)) {
			MagicBow.fade(bow, Marks.RIDING);
			return false;
		}
		float power = BowItem.getPowerForTime(held);
		if (power < 0.1) return true;
		p.awardStat(Stats.ITEM_USED.get(bow.getItem()));
		live.mount(p, power);
		return true;
	}

	private void mount(ServerPlayer p, float power) {
		p.stopRiding();
		// From one arrow onto the next: the old one goes on alone.
		Ride before = rides.get(p.getUUID());
		if (before != null) alone(p, before.way);
		rides.put(p.getUUID(), new Ride(p.position(), p.getLookAngle().scale(1.5)));
		multiply(p, Attributes.SCALE, SIZE);
		Phase.rustle(p, true);
		tell(p, true, power);
		sound(p, SoundEvents.ARROW_SHOOT, 1, 0.8F + power * 0.3F);
		sound(p, SoundEvents.BREEZE_SHOOT, 0.7F, 1.4F);
		farParticles(p.level(), ParticleTypes.GUST, p.position().add(0, 0.8, 0), 1, 0, 0);
	}

	private void tell(ServerPlayer p, boolean on, float power) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", p.getId());
		tag.putBoolean("on", on);
		// Without power it is only a reminder for those who have just come close enough to see it.
		tag.putFloat("power", power);
		showAll("ride", tag);
	}

	private void dismount(ServerPlayer p) {
		if (rides.remove(p.getUUID()) == null) return;
		multiply(p, Attributes.SCALE, 1);
		off.put(p.getUUID(), time);
		p.resetFallDistance();
		tell(p, false, 0);
	}

	/** The arrow without its rider. Like any other it sticks in what it hits, but nobody can pick it up. */
	private void alone(ServerPlayer p, Vec3 way) {
		release(EntityTypes.ARROW, p.level(), p.position().add(0, 0.2, 0), a -> {
			a.setOwner(p);
			a.pickup = AbstractArrow.Pickup.DISALLOWED;
			a.setBaseDamage(3);
			a.setCritArrow(true);
			a.shoot(way.x, way.y, way.z, (float) Math.clamp(way.length() * 1.2, 1, 4), 0);
		});
	}

	@Override
	protected void tick(ServerPlayer p) {
		Ride r = rides.get(p.getUUID());
		if (r == null) {
			Integer since = off.get(p.getUUID());
			if (since != null && time - since > 12) {
				off.remove(p.getUUID());
				Phase.rustle(p, false);
			}
			if (p.onGround() && (since == null || time - since > 5)) number(p, 0);
			return;
		}
		if (p.isPassenger() || p.isSpectator() || !p.isAlive()) {
			dismount(p);
			return;
		}
		Vec3 went = p.position().subtract(r.last);
		if (went.lengthSqr() > 0.05) r.way = went;
		r.last = p.position();
		p.resetFallDistance();
		if (every(20)) tell(p, true, 0);
	}

	@Override
	protected void action(ServerPlayer p, String what, int value) {
		Ride r = rides.get(p.getUUID());
		if (r == null) return;
		if (what.equals("ride_off")) {
			alone(p, r.way);
			dismount(p);
			sound(p, value == JUMP ? SoundEvents.BREEZE_JUMP : SoundEvents.ARROW_HIT, 0.8F, value == JUMP ? 1.5F : 0.8F);
		} else if (what.equals("ride_hit") && p.level().getEntity(value) instanceof LivingEntity victim && victim != p && victim.isAlive() && victim.distanceTo(p) < 14) hit(p, r, victim);
	}

	private void hit(ServerPlayer p, Ride r, LivingEntity victim) {
		ServerLevel level = p.level();
		double speed = Math.min(4, r.way.length());
		int chain = count(p, 1);
		Vec3 at = victim.position().add(0, victim.getBbHeight() * 0.6, 0);
		victim.setInvulnerableTime(0);
		victim.hurtServer(level, p.damageSources().playerAttack(p), (float) ((7 + speed * 5) * (1 + 0.2 * Math.min(5, chain - 1))));
		push(victim, r.way.normalize().scale(0.6 + speed * 0.4).add(0, 0.3, 0));
		farParticles(level, ParticleTypes.CRIT, at, 24, 0.3, 0.7);
		farParticles(level, ParticleTypes.EXPLOSION, at, 1, 0, 0);
		sound(level, at, SoundEvents.TRIDENT_HIT, 1, 0.9F);
		sound(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 1, 0.9F);
		dismount(p);
		CompoundTag tag = at(at);
		tag.putInt("chain", chain);
		show(p, "ride_chain", tag);
		if (chain == 3 && !hasWon(p)) win(p, 2);
	}

	/** Winning is no reason to stop. */
	@Override
	protected void endNow() {
	}

	@Override
	protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		return source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypes.IN_WALL) ? 0 : amount;
	}

	@Override
	protected void stop() {
		if (live == this) live = null;
		for (ServerPlayer p : match.online()) {
			if (rides.containsKey(p.getUUID())) dismount(p);
			Phase.rustle(p, false);
			if (!p.onGround()) featherLanding(p, 300);
			if (calm(p)) say(p, "over");
		}
	}

	static boolean calm(ServerPlayer p) {
		return MagicBow.calm(p, Marks.RIDING);
	}

	static boolean over() {
		return live == null;
	}
}
