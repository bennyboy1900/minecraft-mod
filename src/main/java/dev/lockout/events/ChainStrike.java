package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.events.Catalog.Group;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** One click and one stands in front of the enemy, however far away. Whoever has lost only finds out when the series is over. */
public final class ChainStrike extends Run {
	/** How far away an enemy may be, and how long there is for the next hit. Both are the same on the client. */
	public static final double REACH = 24;
	public static final int WINDOW = 45;
	/** Ticks between two hits, and how long nothing can hurt after one. */
	private static final int PAUSE = 4, SAFE = 12;
	/** So many ticks before the end nobody begins anything new, otherwise the last ones would never fall. */
	private static final int LAST = 30, MOST_NEAR = 16;

	/** Somebody who has already lost and stands there as if nothing had happened. */
	private record Doomed(LivingEntity who, boolean ai, boolean gravity, boolean safe) {
	}

	private static final class Series {
		int hits, last = -1000, step;
		UUID target;
		final List<Doomed> doomed = new ArrayList<>();
	}

	/** The end of a series: one after the other, but so quickly that it looks like all at once. */
	private static final class Fall {
		final ServerPlayer by;
		final List<Doomed> doomed;
		final int at, hits;
		int next;

		Fall(ServerPlayer by, Series series, int at) {
			this.by = by;
			this.doomed = List.copyOf(series.doomed);
			this.hits = series.hits;
			this.at = at;
		}
	}

	private final Map<UUID, Series> series = new HashMap<>();
	private final List<Fall> falls = new ArrayList<>();
	private final Set<UUID> doomed = new HashSet<>();

	static List<EventDef> list() {
		Group g = new Group("mechanics");
		g.add("chain_strike", "netherite_sword", "good", 3, 60, 1.3, "push swing gravity mobs", s -> !s.end(), ChainStrike::new);
		return g.list;
	}

	/** Whom one can jump at. Animals are left alone. */
	public static boolean target(Entity e) {
		return e instanceof LivingEntity living && living.isAlive() && e instanceof Enemy && !(e instanceof EnderDragon);
	}

	// ------------------------------------------------------------------ hitting

	@Override
	protected void action(ServerPlayer p, String what, int value) {
		if (!what.equals("chain") || p.isSpectator() || !p.isAlive() || left() < LAST) return;
		Series s = series.computeIfAbsent(p.getUUID(), id -> new Series());
		ServerLevel level = p.level();
		if (time - s.last < PAUSE || !(level.getEntity(value) instanceof LivingEntity e) || !target(e) || doomed.contains(e.getUUID())) return;
		if (e.distanceTo(p) > REACH + 3 || !p.hasLineOfSight(e)) return;
		Vec3 from = p.position(), way = e.position().subtract(from).multiply(1, 0, 1);
		way = way.lengthSqr() < 0.04 ? p.getLookAngle().multiply(1, 0, 1) : way;
		way = way.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : way.normalize();
		Vec3 to = beside(p, e, way);
		if (to == null && e.distanceTo(p) > 5) return;
		boolean again = e.getUUID().equals(s.target) && time - s.last < WINDOW;
		s.step = again ? (s.step + 1) % 3 : 0;
		s.target = e.getUUID();
		s.hits = time - s.last < WINDOW ? s.hits + 1 : 1;
		s.last = time;
		p.stopRiding();
		if (to != null) p.teleportTo(to.x, to.y, to.z);
		else to = from;
		p.resetFallDistance();
		featherLanding(p, WINDOW + 60);
		// Nearly weightless for a moment, so that there is time to look for the next one.
		launch(p, new Vec3(0, s.step == 1 ? 0.75 : 0.09, 0));
		boolean lost = strike(p, s, e, way);
		show(p, e, from, to, s, lost);
		hero(level, to, "phase", 0.5, 1.5);
		float pitch = Math.min(1.6F, 0.85F + s.hits * 0.035F);
		hero(level, p.position(), s.step == 0 ? "blade_hit" : "punch", 1, pitch);
		if (lost) hero(level, p.position(), "slice", 0.9, pitch);
		particles(level, ParticleTypes.CRIT, e.getBoundingBox().getCenter(), 14, 0.3, 0.5);
	}

	/** Borrowed from the superheroes. */
	private static void hero(ServerLevel level, Vec3 at, String name, double volume, double pitch) {
		HeroSounds.play(level.players().stream().filter(p -> p.position().distanceTo(at) < 40).toList(), at, name, volume, pitch, level.getRandom().nextLong(), null);
	}

	/** A free place next to somebody, first on this side, then further and further around. */
	private static Vec3 beside(ServerPlayer p, LivingEntity e, Vec3 way) {
		double far = 1.5 + e.getBbWidth() / 2;
		for (int i = 0; i < 12; i++) {
			double turn = (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * Math.PI / 6;
			Vec3 at = e.position().subtract(way.yRot((float) turn).scale(far));
			for (double up : new double[]{0, 0.5, 1, -0.5, 1.5, -1}) {
				Vec3 spot = at.add(0, up, 0);
				AABB box = p.getBoundingBox().move(spot.subtract(p.position())).deflate(0.02, 0.01, 0.02);
				if (p.level().noBlockCollision(p, box) && p.level().getFluidState(net.minecraft.core.BlockPos.containing(spot)).isEmpty()) return spot;
			}
		}
		return null;
	}

	/** Straight, up into the air, and away. @return whether this was the last hit it needed */
	private boolean strike(ServerPlayer p, Series s, LivingEntity e, Vec3 way) {
		ServerLevel level = p.level();
		double amount = (Math.max(7, p.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.2) + Math.min(16, s.hits * 1.3)) * (s.step == 2 ? 1.7 : 1);
		boolean boss = e instanceof WitherBoss;
		if (boss) amount = Math.min(amount, 16);
		e.setInvulnerableTime(0);
		// Armour takes a little away, but nobody wants to see the difference.
		boolean lost = !boss && amount * 0.85 >= e.getHealth();
		e.hurtServer(level, level.damageSources().playerAttack(p), lost ? 0.01F : (float) Math.min(amount, boss ? amount : e.getHealth() - 0.1));
		if (!e.isAlive()) return true;
		if (lost) {
			doom(s, e);
			return true;
		}
		double held = boss ? 0 : 1 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
		e.setDeltaMovement(switch (s.step) {
			case 1 -> new Vec3(way.x * 0.05, 0.78 * held, way.z * 0.05);
			case 2 -> p.getLookAngle().multiply(1, 0, 1).normalize().scale(1.5 * held).add(0, 0.25 * held, 0);
			default -> way.scale(0.12 * held);
		});
		e.needsSync = true;
		return false;
	}

	private void doom(Series s, LivingEntity e) {
		s.doomed.add(new Doomed(e, e instanceof Mob mob && mob.isNoAi(), e.isNoGravity(), e.isPermanentlyInvulnerable()));
		doomed.add(e.getUUID());
		// Should the server stop now, nothing may stand around in the world for ever.
		e.addTag(TAG);
		guard(e);
		if (e instanceof Mob mob) mob.setNoAi(true);
		if (e instanceof Creeper creeper) creeper.setSwellDir(-1);
		e.ejectPassengers();
		e.stopRiding();
		e.setNoGravity(true);
		e.setPermanentlyInvulnerable(true);
		e.setDeltaMovement(0, 0, 0);
		e.needsSync = true;
	}

	private void show(ServerPlayer p, LivingEntity e, Vec3 from, Vec3 to, Series s, boolean lost) {
		CompoundTag tag = at(to);
		tag.put("from", at(from));
		tag.putInt("entity", p.getId());
		tag.putInt("other", e.getId());
		tag.putInt("step", s.step);
		tag.putInt("hits", s.hits);
		tag.putInt("lost", s.doomed.size());
		tag.putBoolean("doomed", lost);
		showAll("chain", tag);
	}

	// ------------------------------------------------------------------ the end of a series

	private void end(ServerPlayer p, Series s) {
		if (!s.doomed.isEmpty()) {
			falls.add(new Fall(p, s, time + 6));
			hero(p.level(), p.position(), "finish", 0.8, 1.15);
			CompoundTag tag = at(p.position());
			tag.putInt("entity", p.getId());
			tag.putInt("lost", s.doomed.size());
			showAll("chain_end", tag);
		}
		s.doomed.clear();
		s.hits = 0;
		s.target = null;
	}

	private void drop(Fall fall, Doomed d) {
		LivingEntity e = d.who;
		doomed.remove(e.getUUID());
		if (e.isRemoved() || !e.isAlive()) return;
		if (e instanceof Mob mob) mob.setNoAi(d.ai);
		e.setNoGravity(d.gravity);
		e.setPermanentlyInvulnerable(d.safe);
		ServerLevel level = (ServerLevel) e.level();
		Vec3 middle = e.getBoundingBox().getCenter(), away = middle.subtract(fall.by.position()).multiply(1, 0, 1);
		CompoundTag tag = at(middle);
		tag.putInt("other", e.getId());
		tag.putDouble("size", e.getBbHeight());
		showAll("chain_cut", tag);
		hero(level, middle, "slice", 0.9, Math.min(1.9F, 0.9F + fall.next * 0.06F));
		farParticles(level, ParticleTypes.SWEEP_ATTACK, middle, 1, 0, 0);
		farParticles(level, ParticleTypes.CRIT, middle, 16, 0.3, 0.5);
		e.setInvulnerableTime(0);
		e.hurtServer(level, level.damageSources().playerAttack(fall.by), 100000);
		if (e.isAlive()) e.kill(level);
		if (away.lengthSqr() > 0.01) e.setDeltaMovement(away.normalize().scale(0.3).add(0, 0.25, 0));
		e.needsSync = true;
	}

	/** @return true when everybody lies on the ground */
	private boolean step(Fall fall, boolean now) {
		if (time < fall.at && !now) return false;
		// However many there are, it is over in a second.
		int count = now ? fall.doomed.size() : Math.max(1, (fall.doomed.size() + 9) / 10);
		for (int i = 0; i < count && fall.next < fall.doomed.size(); i++) drop(fall, fall.doomed.get(fall.next++));
		if (fall.next < fall.doomed.size()) return false;
		if (fall.doomed.size() > 1 && fall.by.isAlive()) say(fall.by, "fallen", fall.doomed.size(), fall.hits);
		return true;
	}

	// ------------------------------------------------------------------ time

	@Override
	protected void tick() {
		if (time % 100 == 10 && left() > 120) each(p -> reinforce(p, MOST_NEAR, time < 20 ? 7 : 4));
		for (Iterator<Map.Entry<UUID, Series>> it = series.entrySet().iterator(); it.hasNext(); ) {
			var entry = it.next();
			Series s = entry.getValue();
			if (s.hits == 0 || time - s.last < WINDOW && left() >= LAST) continue;
			ServerPlayer p = match.server.getPlayerList().getPlayer(entry.getKey());
			if (p != null) end(p, s);
			else it.remove();
		}
		falls.removeIf(f -> step(f, false));
	}

	@Override
	protected void tick(ServerPlayer p) {
		Series s = series.get(p.getUUID());
		int since = s == null ? 1000 : time - s.last;
		multiply(p, Attributes.GRAVITY, since < 7 ? 0.05 : since < 22 ? 0.3 : 1);
		if (since < WINDOW) p.resetFallDistance();
	}

	@Override
	protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		Series s = series.get(p.getUUID());
		return source.is(DamageTypes.IN_WALL) || s != null && time - s.last < SAFE && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) ? 0 : amount;
	}

	private void hurry(ServerPlayer p) {
		Series s = series.remove(p.getUUID());
		if (s != null) step(new Fall(p, s, time), true);
	}

	@Override
	protected void dying(ServerPlayer p, DamageSource source) {
		// A totem may still help. The series is over either way.
		hurry(p);
	}

	@Override
	protected void leave(ServerPlayer p) {
		hurry(p);
	}

	@Override
	protected void stop() {
		for (Fall fall : falls) step(fall, true);
		falls.clear();
		for (ServerPlayer p : match.online()) hurry(p);
		series.clear();
	}
}
