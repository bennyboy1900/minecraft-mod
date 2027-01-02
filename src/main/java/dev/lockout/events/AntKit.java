package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Tiny or huge, never normal, and never alone. */
final class AntKit extends Kit {
	private static final int[] WAIT = {8, 80, 22, 130, 0};
	private static final int SWARM = 220, SINKS = 40;
	private double size = 1, goal;

	AntKit(Heroes run) {
		super(run, Hero.ANT);
	}

	@Override
	int wait(int power) {
		return WAIT[power];
	}

	@Override
	void passive() {
		run.multiply(p, Attributes.MOVEMENT_SPEED, 1.35);
		run.add(p, Attributes.JUMP_STRENGTH, 0.16);
		run.add(p, Attributes.STEP_HEIGHT, 0.6);
		run.add(p, Attributes.ENTITY_INTERACTION_RANGE, 1);
		size = 1;
		goal = hero.size;
		run.fresh.add(() -> {
			if (p.isRemoved() || !p.isAlive()) return true;
			size = Math.max(goal, size - 0.02);
			run.multiply(p, Attributes.SCALE, size);
			return size <= goal;
		});
	}

	@Override
	float hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
		return amount * 0.7F;
	}

	/** Changes the size at once, the outlines stay behind. */
	private void become(double next, boolean loud) {
		CompoundTag tag = Run.at(p.position());
		tag.putInt("entity", p.getId());
		tag.putDouble("from", size);
		tag.putDouble("to", next);
		run.showAll("hero_echo", tag);
		if (loud) hear(next > size ? "grow" : "shrink", 1, next > 1 ? 0.8 : 1);
		goal = next;
		size = next;
		run.multiply(p, Attributes.SCALE, next);
	}

	private boolean small() {
		return goal < 0.9;
	}

	// ------------------------------------------------------------------ fists

	/** As small as a mouse on the way there, and as big as a man when it hits. */
	@Override
	boolean punch() {
		LivingEntity e = run.aimed(this, small() ? 8 : 6, 0.7);
		if (goal > 2) {
			slap();
			return false;
		}
		int step = step(4, 30);
		act("ant_" + step, 11);
		if (e == null) {
			run.sound(p, net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_WEAK, 0.4F, 1.4F);
			return true;
		}
		Vec3 to = Heroes.out(p.position(), e, flat());
		double far = e.distanceTo(p);
		if (far > 1.6) run.launch(p, e.position().subtract(p.position()).scale(0.21).add(0, step == 1 ? 0.05 : 0.22 + e.getBbHeight() * 0.08, 0));
		int s = step;
		run.later(far > 4 ? 5 : 3, () -> {
			if (!e.isAlive() || !p.isAlive() || e.distanceTo(p) > 6) return;
			// The body stays as small as it is: whoever grows and shrinks with every fourth blow sees nothing but a jumping picture.
			boolean last = s == 3 && small();
			hear(last ? "hit" : "small_hit", last ? 0.8 : 0.6, last ? 1.1 : 1 + s * 0.06);
			run.strike(this, e, last ? 16 : 7, switch (s) {
				case 0 -> to.scale(0.35).add(0, 0.25, 0);
				case 1 -> new Vec3(0, 0.55, 0);
				case 2 -> to.scale(0.2).add(0, 0.7, 0);
				default -> to.scale(2.1).add(0, 0.75, 0);
			}, last ? 3 : 0);
		});
		return true;
	}

	/** A giant does not box. It wipes the floor with one hand. */
	private void slap() {
		act("ant_slap", 14);
		run.rest(this, Hero.PUNCH, 14);
		run.later(5, () -> {
			if (!p.isAlive()) return;
			hear("smash", 1, 0.8);
			run.quake(p.position(), 0.7);
			for (LivingEntity e : run.foes(this, p.position().add(flat().scale(size * 1.2)), size * 1.7)) run.strike(this, e, 14, side().scale(-1.3).add(flat().scale(0.9)).add(0, 0.7, 0), 2);
		});
	}

	// ------------------------------------------------------------------ ants

	@Override
	boolean skill() {
		LivingEntity e = run.aimed(this, 28, 0.3);
		if (e == null) {
			run.tell(p, "no_target");
			return false;
		}
		act("ant_send", 14);
		hear("ants", 1, 1);
		send(e, p.position().add(flat().scale(0.8)));
		return true;
	}

	/** A clump of ants runs along the ground, up the target, and takes it apart. */
	private void send(LivingEntity e, Vec3 from) {
		ServerLevel level = level();
		int id = run.id();
		run.fresh.add(new Heroes.Move() {
			Vec3 at = from;
			int age, on = -1;

			@Override
			public boolean tick() {
				age++;
				if (e.isRemoved() || !e.isAlive() || age > 220) return true;
				if (on < 0) {
					Vec3 way = e.position().subtract(at);
					if (way.horizontalDistance() < 0.7 + e.getBbWidth() / 2 && Math.abs(way.y) < 2.5 || age > 90) {
						on = 0;
						run.flyEnd(id);
						run.cover(e, "ants", 84);
						run.hear(level, e.position(), "ants", 0.6, 1.1);
						return false;
					}
					Vec3 step = way.multiply(1, 0, 1).normalize().scale(0.55);
					BlockPos ground = Heroes.floor(level, at.x + step.x, at.y + 0.5, at.z + step.z, 2, 4);
					double y = ground == null ? at.y + Math.clamp(way.y, -0.5, 0.5) : ground.getY() + 1;
					at = new Vec3(at.x + step.x, at.y + Math.clamp(y - at.y, -0.6, 0.6), at.z + step.z);
					run.fly(id, "ants", at, step.normalize());
					return false;
				}
				on++;
				if (on % 5 == 0) {
					run.particles(level, ParticleTypes.CRIT, e.getBoundingBox().getCenter(), 3, 0.3, 0.05);
					boolean last = e.getHealth() <= 4;
					if (last && !(e instanceof net.minecraft.server.level.ServerPlayer)) {
						eat(e, false);
						return true;
					}
					run.strike(AntKit.this, e, 3.5, new Vec3(run.random.nextGaussian() * 0.05, 0.02, run.random.nextGaussian() * 0.05));
					e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 20, 3, false, false));
				}
				return on > 80;
			}

			@Override
			public void end() {
				run.flyEnd(id);
			}
		});
	}

	/** They pull it down into the ground, one tug after the other, until the earth closes over it. */
	private void eat(LivingEntity e, boolean last) {
		run.hold(e);
		// The last one gets more time, everybody looks at it.
		int sinks = last ? 76 : SINKS;
		run.cover(e, "eaten", sinks + 6);
		ServerLevel level = (ServerLevel) e.level();
		BlockPos ground = Heroes.floor(level, e.getX(), e.getY(), e.getZ(), 1, 8);
		Vec3 from = e.position(), at = ground == null ? from : new Vec3(from.x, ground.getY() + 1, from.z);
		CompoundTag tag = Run.at(at);
		tag.putInt("entity", e.getId());
		tag.putInt("ticks", sinks);
		tag.putDouble("wide", Math.max(0.5, e.getBbWidth() * 0.75));
		tag.putInt("block", net.minecraft.world.level.block.Block.getId(ground == null ? net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState() : level.getBlockState(ground)));
		run.showAll("sink", tag);
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				age++;
				if (e.isRemoved()) return true;
				// First down to the ground, then four tugs, each of them a little deeper.
				double tug = (sinks - 8) / 4.0, n = Math.max(0, age - 8) / tug, k = Math.floor(n) + 1 - Math.pow(1 - n % 1, 3);
				double deep = age <= 8 ? 0 : Math.min(4, k) / 4 * (e.getBbHeight() + 0.4);
				run.put(e, from.lerp(at, Math.min(1, age / 6.0)).subtract(0, deep, 0));
				if (age >= 8 && (age - 8) % (int) tug == 0 && age < sinks) {
					run.sound(level, at, Run.named("block.rooted_dirt.break"), 0.8F, 0.6F + age * 0.008F);
					run.particles(level, Run.dust(level.getBlockState(BlockPos.containing(at.x, at.y - 0.5, at.z))), at.add(0, 0.15, 0), 14, e.getBbWidth() * 0.4, 0.08);
				}
				return age >= sinks;
			}

			@Override
			public void end() {
				if (last || e.isRemoved()) return;
				e.setInvisible(true);
				// What it leaves behind has to lie on top of the earth.
				e.setPos(at.x, at.y + 0.1, at.z);
				run.kill(AntKit.this, e);
			}
		});
	}

	// ------------------------------------------------------------------ jumping like a flea, and being a giant

	@Override
	boolean move() {
		Vec3 look = look();
		boolean up = p.onGround();
		run.launch(p, look.scale(small() ? 1.5 : 1.1).add(0, up ? 0.5 : 0.35, 0));
		act("ant_leap", 14);
		hear("shrink", 0.6, 1.5);
		untouchable = run.time + 8;
		Set<UUID> hit = new HashSet<>();
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				for (LivingEntity e : run.foes(AntKit.this, middle(), 1.2)) if (hit.add(e.getUUID())) {
					hear("small_hit", 1, 1.2);
					run.strike(AntKit.this, e, 5, look.multiply(1, 0, 1).scale(0.6).add(0, 0.4, 0), 2);
				}
				return ++age > 10;
			}
		});
		return true;
	}

	/** Huge for a moment: nobody hits a wall of a man. */
	@Override
	boolean guard() {
		double room = Heroes.room(level(), p.position().add(0, 0.1, 0), 9);
		double big = Math.clamp(room / 1.9, 1, 3.6);
		become(big, true);
		untouchable = run.time + 34;
		act("ant_stomp", 20);
		run.later(8, () -> {
			run.hear(level(), p.position(), "slam", 1, 1.1);
			run.quake(p.position(), 1);
			run.wave(this, level(), p.position(), 6 + big, 0.7, 12, 0.15);
		});
		run.later(38, () -> {
			if (goal == big) become(hero.size, true);
		});
		return true;
	}

	// ------------------------------------------------------------------ the army

	@Override
	boolean ulti() {
		ServerLevel level = level();
		ulting = true;
		hear("ants", 0.8, 0.9);
		hear("shrink", 1, 0.8);
		become(0.14, false);
		run.multiply(p, Attributes.MOVEMENT_SPEED, 2.1);
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", p.getId());
		tag.putInt("ticks", SWARM);
		run.showAll("hero_swarm", tag);
		run.film(this, "swarm", SWARM + 10, p.position(), null);
		Map<LivingEntity, Integer> on = new HashMap<>();
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				age++;
				if (!p.isAlive() || p.level() != level) return true;
				if (age % 40 == 0) hear("ants", 0.5, 0.9);
				for (LivingEntity e : run.foes(AntKit.this, p.position().add(0, 0.5, 0), 3.4)) if (!on.containsKey(e)) {
					on.put(e, age);
					run.cover(e, "ants", SWARM - age + 30);
				}
				if (age % 5 == 0) for (LivingEntity e : java.util.List.copyOf(on.keySet())) {
					if (!e.isAlive()) {
						on.remove(e);
						continue;
					}
					if (e == star || run.holds(e)) continue;
					e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 20, 4, false, false));
					// Whoever is nearly gone goes piece by piece. The biggest one waits for the end.
					if (e.getHealth() <= 5 && !(e instanceof net.minecraft.server.level.ServerPlayer) && !(e instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon)) {
						LivingEntity before = star;
						if (star != null && Heroes.weight(e) > Heroes.weight(star)) {
							star = e;
							run.hold(e);
							eat(before, false);
						} else if (star == null) {
							star = e;
							run.hold(e);
						} else eat(e, false);
						continue;
					}
					run.strike(AntKit.this, e, 4.5, Vec3.ZERO);
				}
				boolean alone = star != null && age > 80 && run.foes(AntKit.this, p.position(), 16).stream().noneMatch(e -> e != star);
				return age >= SWARM || alone;
			}

			@Override
			public void end() {
				if (star != null && p.isAlive() && p.level() == level) finisher(level);
				else {
					run.film(AntKit.this, "", 0, null, null);
					back();
				}
			}
		});
		return true;
	}

	private void back() {
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", p.getId());
		tag.putInt("ticks", 0);
		run.showAll("hero_swarm", tag);
		run.multiply(p, Attributes.MOVEMENT_SPEED, 1.35);
		become(hero.size, true);
		run.hangOff(this);
		run.finishStar(this, null);
		ulting = false;
	}

	/** When they begin to pull, when the earth has closed, and when it is over. */
	private static final int PULLS = 20, CLOSED = 104, OVER = 134;

	/** All of them on the biggest one. */
	private void finisher(ServerLevel level) {
		LivingEntity e = star;
		Vec3 at = e.position();
		double off = 1.6 + e.getBbWidth();
		float yaw = Heroes.open(level, at, (float) Math.toDegrees(Math.atan2(p.getX() - at.x, at.z - p.getZ())) + 180, 2, off + 1);
		Vec3 beside = at.subtract(Vec3.directionFromRotation(0, yaw).scale(off));
		if (!level.noCollision(p, p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(beside.add(0, 0.05, 0)))) beside = p.position();
		run.stage(this, yaw, OVER);
		run.hang(this, beside, OVER);
		run.film(this, "side", OVER - 4, at.add(0, e.getBbHeight() * 0.5, 0), e);
		hear("slow", 0.7, 1);
		run.later(PULLS, () -> eat(e, true));
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				age++;
				if (age == CLOSED) {
					e.setInvisible(true);
					run.finishStar(AntKit.this, at);
					hear("finish", 0.9, 1.2);
					back();
					act("ant_pose", 30);
				}
				return age >= OVER;
			}

			@Override
			public void end() {
				if (star != null || ulting) {
					run.film(AntKit.this, "", 0, null, null);
					back();
				}
				run.hangOff(AntKit.this);
			}
		});
	}
}
