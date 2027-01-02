package dev.lockout.events;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** For this one the world hardly moves. The running itself happens on the client. */
final class FlashKit extends Kit {
	private static final int[] WAIT = {2, 70, 0, 90, 0};
	/** All that is still to come when time runs on: damage and push. */
	private static final class Bill {
		double damage;
		Vec3 push = Vec3.ZERO;
		int hits;
	}

	private final Map<LivingEntity, Bill> bills = new LinkedHashMap<>();
	private final Map<Projectile, Vec3> turned = new HashMap<>();
	private final Map<UUID, Integer> kicked = new HashMap<>();
	private LivingEntity carried;
	private boolean phasing, left;

	FlashKit(Heroes run) {
		super(run, Hero.FLASH);
	}

	@Override
	int wait(int power) {
		return WAIT[power];
	}

	@Override
	void passive() {
		run.multiply(p, Attributes.MOVEMENT_SPEED, 3.4);
		run.add(p, Attributes.STEP_HEIGHT, 1.45);
		run.add(p, Attributes.MOVEMENT_EFFICIENCY, 1);
		run.multiply(p, Attributes.SNEAKING_SPEED, 1.4);
	}

	private boolean stopped() {
		return run.frozenUntil > run.time;
	}

	@Override
	float hurt(DamageSource source, float amount) {
		// Most of it misses somebody who is already elsewhere.
		return amount * (p.getKnownMovement().horizontalDistance() > 0.5 ? 0.45F : 0.8F);
	}

	@Override
	void tick() {
		phase();
		Vec3 v = p.getKnownMovement();
		double fast = v.horizontalDistance();
		if (fast > 0.55 && !phasing) for (LivingEntity e : run.foes(this, middle(), 1.5)) {
			if (run.time - kicked.getOrDefault(e.getUUID(), -99) < 14) continue;
			kicked.put(e.getUUID(), run.time);
			act(left ? "flash_kick_l" : "flash_kick_r", 7);
			hear("hit", 0.8, 1.3);
			give(e, 6, v.multiply(1, 0, 1).normalize().scale(1.2 + fast * 0.7).add(0, 0.5, 0), 0);
		}
		if (carried != null) {
			if (!carried.isAlive() || !stopped()) drop();
			else run.put(carried, Heroes.local(this, new Vec3(0, 0.75, 0.75)));
		}
	}

	/** In the frozen second everything is only written down. */
	private void give(LivingEntity e, double damage, Vec3 push, int stop) {
		if (!run.enemy(p, e)) return;
		if (!stopped()) {
			run.strike(this, e, damage, push, stop);
			return;
		}
		Bill bill = bills.computeIfAbsent(e, x -> new Bill());
		bill.damage += damage;
		bill.push = bill.push.add(push);
		bill.hits++;
		run.marks(this, bills.keySet().stream().toList(), 200);
		run.particles(level(), ParticleTypes.ELECTRIC_SPARK, e.getBoundingBox().getCenter(), 5, 0.3, 0.1);
	}

	@Override
	float deals(LivingEntity victim, DamageSource source, float amount) {
		if (!stopped() || source.getDirectEntity() != p) return amount;
		give(victim, amount, look().multiply(1, 0, 1).scale(0.4), 0);
		return 0;
	}

	// ------------------------------------------------------------------ ten a second

	@Override
	boolean punch() {
		if (phasing) return false;
		left = !left;
		// Whatever flies gets a new direction.
		Vec3 eye = p.getEyePosition(), look = look();
		for (Projectile shot : level().getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(4), e -> e.isAlive())) {
			Vec3 to = shot.position().subtract(eye);
			if (to.length() > 4.5 || to.normalize().dot(look) < 0.6) continue;
			if (stopped()) {
				turned.put(shot, look);
				shot.setYRot(p.getYRot());
				run.burst("spark", shot.position(), 0.6);
				hear("clank", 0.7, 1.5);
			} else if (shot.getOwner() != p) {
				run.turnBack(this, shot, 1.6);
				hear("clank", 0.7, 1.5);
			}
		}
		if (rush()) return false;
		LivingEntity e = run.aimed(this, 4.6, 0.8);
		run.showFlurry(this, left, e != null);
		if (e == null) return true;
		hear("hit_light", 0.45, 1.25 + run.random.nextDouble() * 0.3);
		if (stopped()) hear("drum", 0.5, 0.9 + run.random.nextDouble() * 0.2);
		give(e, 2.4, look.multiply(1, 0, 1).normalize().scale(0.07).add(0, 0.03, 0), 0);
		return true;
	}

	private int rushed = -99;

	/** All the speed in one fist. */
	private boolean rush() {
		Vec3 v = p.getKnownMovement();
		if (run.time - rushed < 30 || stopped() || ulting || v.horizontalDistance() < 0.5) return false;
		LivingEntity e = run.aimed(this, 14, 0.5);
		if (e == null || e.distanceTo(p) < 3) return false;
		rushed = run.time;
		act("flash_rush", 13);
		hear("spark", 0.9, 1.3);
		run.launch(p, e.position().subtract(p.position()).scale(0.34).add(0, 0.06, 0));
		run.later(3, () -> {
			if (!e.isAlive() || !p.isAlive() || e.distanceTo(p) > 7) return;
			hear("hit", 1.2, 0.85);
			run.hear(level(), e.position(), "sonic", 0.6, 1.4);
			run.burst("sonic", e.getBoundingBox().getCenter(), 0.9);
			give(e, 15, look().multiply(1, 0, 1).normalize().scale(2.6).add(0, 0.55, 0), 4);
			run.farParticles(level(), ParticleTypes.ELECTRIC_SPARK, e.getBoundingBox().getCenter(), 30, 0.3, 0.6);
		});
		run.rest(this, Hero.PUNCH, 10);
		return true;
	}

	// ------------------------------------------------------------------ lightning

	@Override
	boolean skill() {
		if (stopped()) {
			if (carried != null) {
				drop();
				return false;
			}
			LivingEntity e = null;
			double most = 0.6;
			for (LivingEntity o : Heroes.near(level(), p.getEyePosition().add(look().scale(1.8)), 2.4)) {
				if (o == p || o.getBbWidth() > 2.2) continue;
				double good = o.getBoundingBox().getCenter().subtract(p.getEyePosition()).normalize().dot(look());
				if (good > most) {
					most = good;
					e = o;
				}
			}
			if (e != null) {
				carried = e;
				if (!(e instanceof net.minecraft.server.level.ServerPlayer)) run.hold(e);
				run.grip(e, p, new Vec3(0, 0.75, 0.75), 90, 0, 200);
				act("flash_carry", 200);
				return false;
			}
		}
		act("flash_bolt", 16);
		hear("spark", 1, 1);
		run.later(7, this::bolt);
		return true;
	}

	private void drop() {
		LivingEntity e = carried;
		carried = null;
		if (e == null) return;
		if (!(e instanceof net.minecraft.server.level.ServerPlayer)) run.release(e);
		run.grip(e, null, Vec3.ZERO, 0, 0, 0);
		act("flash_kick_r", 6);
	}

	private void bolt() {
		if (!p.isAlive()) return;
		ServerLevel level = level();
		LivingEntity first = run.aimed(this, 44, 0.24);
		Vec3 end = first == null ? Heroes.aim(this, 44) : first.getBoundingBox().getCenter();
		List<Vec3> points = new ArrayList<>(List.of(p.getEyePosition().add(look().scale(0.7)).add(0, -0.25, 0), end));
		List<LivingEntity> chain = new ArrayList<>();
		LivingEntity next = first;
		while (next != null && chain.size() < 5) {
			chain.add(next);
			LivingEntity from = next;
			next = run.foes(this, from.position(), 7).stream().filter(e -> !chain.contains(e)).min(Comparator.comparingDouble(e -> e.distanceToSqr(from))).orElse(null);
			if (next != null) points.add(next.getBoundingBox().getCenter());
		}
		for (int i = 0; i < chain.size(); i++) give(chain.get(i), i == 0 ? 17 : 9, look().multiply(1, 0, 1).scale(0.8).add(0, 0.45, 0), i == 0 ? 3 : 0);
		CompoundTag tag = Run.at(end);
		ListTag list = new ListTag();
		points.forEach(v -> list.add(Run.at(v)));
		tag.put("points", list);
		run.showAll("bend_zap", tag);
		run.hear(level, end, "bolt", 1.3, 1);
		// A real one from the sky where there is a sky.
		if (level.canSeeSky(net.minecraft.core.BlockPos.containing(end).above())) run.release(EntityTypes.LIGHTNING_BOLT, level, end, l -> l.setVisualOnly(true));
		run.farParticles(level, ParticleTypes.ELECTRIC_SPARK, end, 50, 0.5, 0.7);
		run.farParticles(level, ParticleTypes.EXPLOSION, end, 2, 0.4, 0);
		if (first == null) run.boom(this, level, end, 1.4, false, 0.4);
	}

	// ------------------------------------------------------------------ through walls

	@Override
	boolean move() {
		hear("phase", 0.7, 1);
		return false;
	}

	/** Sneaking shakes so fast that walls let it through. Whoever is still inside of one stays that way until outside. */
	private void phase() {
		boolean inside = phasing && !level().noBlockCollision(null, p.getBoundingBox().deflate(0.02, 0.1, 0.02).move(0, 0.1, 0));
		boolean want = moveSince >= 0 && !ulting || inside;
		if (want != phasing) {
			phasing = want;
			Phase.ghost(p, want ? 1 : 0);
			CompoundTag tag = new CompoundTag();
			tag.putInt("ghost", want ? 1 : 0);
			run.show(p, "hero_ghost", tag);
			if (want) act("flash_phase", 400);
			else act("none", 1);
		}
		if (phasing && run.time % 3 == 0) run.particles(level(), ParticleTypes.ELECTRIC_SPARK, middle(), 3, 0.4, 0.05);
		if (phasing && run.time % 24 == 0) hear("phase", 0.4, 0.9 + run.random.nextDouble() * 0.3);
	}

	// ------------------------------------------------------------------ the whirl

	@Override
	boolean guard() {
		act("flash_vortex", 22);
		hear("vortex", 1.1, 1);
		run.burst("vortex", p.position(), 5);
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				age++;
				if (!p.isAlive()) return true;
				for (Projectile shot : Heroes.shots(level(), middle(), 5, p)) run.turnBack(FlashKit.this, shot, 1.3);
				if (age == 3 || age == 14) for (LivingEntity e : run.foes(FlashKit.this, p.position(), 6.5)) {
					Vec3 out = Heroes.out(p.position(), e, flat()), round = new Vec3(-out.z, 0, out.x);
					give(e, 5, out.scale(1.25).add(round.scale(0.7)).add(0, 0.6, 0), 0);
				}
				double a = age * 1.1;
				for (int i = 0; i < 5; i++) run.particles(level(), i % 2 == 0 ? ParticleTypes.CLOUD : ParticleTypes.ELECTRIC_SPARK, p.position().add(Math.cos(a + i * 1.26) * 2.6, 0.3 + i * 0.35, Math.sin(a + i * 1.26) * 2.6), 1, 0.05, 0.02);
				return age >= 20;
			}
		});
		return true;
	}

	// ------------------------------------------------------------------ one second

	@Override
	boolean ulti() {
		if (stopped()) return false;
		ServerLevel level = level();
		ulting = true;
		bills.clear();
		turned.clear();
		run.frozenUntil = run.time + 160;
		run.match.server.tickRateManager().setFrozen(true);
		hear("freeze", 1.4, 1);
		act("flash_start", 16);
		run.film(this, "orbit_fast", 18, p.position().add(0, 1, 0), null);
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", p.getId());
		tag.putInt("ticks", 160);
		run.showAll("hero_frozen", tag);
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				age++;
				if (age % 20 == 0) run.hearOnly(p, "tick", 0.9, age > 100 ? 1.2 : 1);
				return age >= 160 || !p.isAlive() || p.level() != level;
			}

			@Override
			public void end() {
				run.frozenUntil = -1;
				run.match.server.tickRateManager().setFrozen(false);
				drop();
				CompoundTag tag = new CompoundTag();
				tag.putInt("ticks", 0);
				run.showAll("hero_frozen", tag);
				run.marks(FlashKit.this, List.of(), 0);
				pay(level);
			}
		});
		return true;
	}

	/** Everything at the same moment. */
	private void pay(ServerLevel level) {
		// All of the other ones who ran along are paid as well.
		hear("resume", 1.6, 1);
		run.quake(p.position(), 1.3);
		turned.forEach((shot, look) -> {
			if (!shot.isAlive()) return;
			Entity owner = shot.getOwner();
			Vec3 way = look;
			// Roughly back to where it came from is good enough.
			if (owner != null && owner != p && owner.isAlive()) {
				Vec3 home = owner.getBoundingBox().getCenter().subtract(shot.position()).normalize();
				if (home.dot(look) > 0.35) way = home.add(0, 0.03, 0);
			}
			shot.setOwner(p);
			shot.setDeltaMovement(way.scale(2.2));
			shot.needsSync = true;
		});
		turned.clear();
		List<Map.Entry<LivingEntity, Bill>> list = List.copyOf(bills.entrySet());
		bills.clear();
		for (var entry : list) {
			LivingEntity e = entry.getKey();
			Bill bill = entry.getValue();
			if (!e.isAlive()) continue;
			Vec3 at = e.getBoundingBox().getCenter(), push = bill.push.add(0, 0.25, 0);
			if (push.length() > 5) push = push.normalize().scale(5);
			run.burst("bill", at, Math.min(4, 1 + bill.hits * 0.15));
			run.hear(level, at, "bolt", 0.8, 0.8 + run.random.nextDouble() * 0.4);
			run.ultiHit(this, e, bill.damage, push);
		}
		if (star == null || !p.isAlive() || p.level() != level) {
			run.finishStar(this, null);
			ulting = false;
			return;
		}
		finisher(level);
	}

	/** Between these two the blows arrive, then nothing happens for a moment, and then it falls. */
	private static final int FIRST = 18, LAST = 58, BOLT = 70, OVER = 92;

	/** Already standing behind it, with the back turned, while a hundred blows arrive. */
	private void finisher(ServerLevel level) {
		LivingEntity e = star;
		Vec3 at = e.position();
		double off = 2.6 + e.getBbWidth() / 2;
		float yaw = Heroes.open(level, at, (float) Math.toDegrees(Math.atan2(p.getX() - at.x, at.z - p.getZ())), off + 1, 0);
		Vec3 stand = at.add(Vec3.directionFromRotation(0, yaw).scale(off));
		if (level.noCollision(p, p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(stand.add(0, 0.1, 0)))) {
			p.teleportTo(level, stand.x, stand.y + 0.05, stand.z, java.util.Set.of(), yaw, 0, true);
		}
		run.stage(this, yaw, OVER + 10);
		run.film(this, "side", OVER - 2, at.lerp(p.position(), 0.5).add(0, 1, 0), e);
		run.hang(this, p.position(), OVER + 4);
		act("flash_finish", OVER);
		hear("slow", 0.7, 1.2);
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				age++;
				if (e.isRemoved()) return true;
				if (age >= FIRST && age <= LAST) {
					double up = Math.min(1.1, (age - FIRST) * 0.035);
					run.carry(e, at.add(run.random.nextGaussian() * 0.07, up, run.random.nextGaussian() * 0.07), true);
					if (age % 2 == 0) run.burst("bill", e.getBoundingBox().getCenter().add(run.random.nextGaussian() * 0.4, run.random.nextGaussian() * 0.5, run.random.nextGaussian() * 0.4), 0.7);
					if (age % 3 == 0) run.hear(level, at, "hit_light", 0.6, 0.9 + (age - FIRST) * 0.008);
				}
				if (age == BOLT) {
					run.release(EntityTypes.LIGHTNING_BOLT, level, at, l -> l.setVisualOnly(true));
					hear("finish", 1.1, 1.2);
					run.hear(level, at, "bolt", 1.2, 0.8);
					run.farParticles(level, ParticleTypes.EXPLOSION, e.getBoundingBox().getCenter(), 3, 0.5, 0);
					run.finishStar(FlashKit.this, at);
				}
				return age >= OVER;
			}

			@Override
			public void end() {
				run.finishStar(FlashKit.this, at);
				run.hangOff(FlashKit.this);
				ulting = false;
			}
		});
	}

	@Override
	void end() {
		drop();
		if (phasing) Phase.ghost(p, 0);
		phasing = false;
	}
}
