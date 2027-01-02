package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Flies as if it were nothing. The flying itself happens on the client. */
final class SuperKit extends Kit {
	private static final int[] WAIT = {11, 0, 70, 110, 0};
	private int looking = -1, heat;
	private BlockPos hot;
	private final Set<LivingEntity> frozen = new HashSet<>();

	SuperKit(Heroes run) {
		super(run, Hero.SUPERMAN);
	}

	@Override
	int wait(int power) {
		return WAIT[power];
	}

	@Override
	void passive() {
		run.multiply(p, Attributes.MOVEMENT_SPEED, 1.4);
		run.add(p, Attributes.KNOCKBACK_RESISTANCE, 1);
		run.add(p, Attributes.JUMP_STRENGTH, 0.2);
	}

	@Override
	float hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
		run.particles(level(), ParticleTypes.CRIT, middle(), 5, 0.3, 0.2);
		return amount * 0.12F;
	}

	@Override
	void action(String what, int value) {
		if (what.equals("boom")) {
			hear("sonic", 1.4, 0.9);
			run.burst("sonic", middle(), 3);
		} else if (what.equals("jets")) hear("fly", 0.7, 1.1);
	}

	// ------------------------------------------------------------------ fists

	@Override
	boolean punch() {
		if (mode.equals("fly_fast")) {
			ram();
			return false;
		}
		LivingEntity e = run.aimed(this, 6.5, 0.6);
		int step = step(3, 34);
		act("super_" + step, 12);
		if (e == null) {
			Vec3 eye = p.getEyePosition();
			var wall = Heroes.wall(level(), eye, eye.add(look().scale(3.4)));
			run.sound(p, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8F, 0.7F);
			if (wall.getType() != HitResult.Type.MISS && mode.startsWith("fly")) run.later(3, () -> {
				hear("punch", 0.8, 1);
				run.boom(this, level(), wall.getLocation(), 1.6, false, 0);
			});
			return true;
		}
		if (e.distanceTo(p) > 3) run.launch(p, e.position().subtract(p.position()).scale(0.26).add(0, 0.05, 0));
		run.later(3, () -> {
			if (!e.isAlive()) return;
			hear("punch", 1.1, 0.95 + step * 0.06);
			Vec3 way = step == 2 ? new Vec3(look().x * 0.25, 1, look().z * 0.25).normalize() : look().add(0, 0.05, 0).normalize();
			if (run.strike(this, e, 15, Vec3.ZERO, 4)) run.later(4, () -> comet(e, way));
		});
		return true;
	}

	/** The fist first and everything else behind it. Whoever is in the way comes along. */
	private void ram() {
		act("super_ram", 16);
		hear("sonic", 0.9, 1.2);
		run.burst("sonic", middle(), 1.8);
		run.launch(p, look().scale(3));
		Set<LivingEntity> hit = new HashSet<>();
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				Vec3 way = look();
				for (LivingEntity e : run.foes(SuperKit.this, middle().add(way.scale(1.5)), 2.4)) if (hit.add(e)) {
					hear("punch", 1.3, 0.85);
					run.quake(e.position(), 0.7);
					if (run.strike(SuperKit.this, e, 20, Vec3.ZERO, hit.size() == 1 ? 5 : 0)) run.later(5, () -> comet(e, way.add(0, 0.12, 0).normalize()));
				}
				return ++age > 11 || !p.isAlive();
			}
		});
		run.rest(this, Hero.PUNCH, 24);
	}

	/** Straight away, without falling, until something is in the way. */
	private void comet(LivingEntity e, Vec3 way) {
		if (e instanceof EnderDragon || !e.isAlive()) return;
		if (e instanceof net.minecraft.server.level.ServerPlayer) {
			run.move(e, way.scale(2.2));
			return;
		}
		run.burst("sonic", e.getBoundingBox().getCenter(), 1.6);
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				age++;
				if (!e.isAlive() || run.holds(e)) return true;
				ServerLevel level = (ServerLevel) e.level();
				if (age > 2 && (e.horizontalCollision || e.verticalCollision && age > 3) || !level.noBlockCollision(e, e.getBoundingBox().deflate(0.1).expandTowards(way.scale(1.4)))) {
					Vec3 at = e.getBoundingBox().getCenter();
					run.hear(level, at, "slam", 0.9, 1.2);
					run.boom(SuperKit.this, level, at.add(way.scale(0.8)), 2.1, false, 0);
					run.strike(SuperKit.this, e, 9, way.scale(-0.25).add(0, 0.3, 0), 2);
					return true;
				}
				e.setDeltaMovement(way.scale(2.3));
				e.needsSync = true;
				run.farParticles(level, ParticleTypes.CLOUD, e.getBoundingBox().getCenter(), 3, 0.15, 0.01);
				for (LivingEntity o : run.foes(SuperKit.this, e.getBoundingBox().getCenter(), 1.6)) if (o != e) run.strike(SuperKit.this, o, 6, way.scale(1.1).add(0, 0.4, 0));
				return age > 16;
			}
		});
	}

	// ------------------------------------------------------------------ heat

	@Override
	boolean skill() {
		if (run.time < ready[Hero.SKILL]) return false;
		looking = run.time;
		heat = 0;
		run.beam(this, "eyes", null, 90);
		act("super_eyes", 90);
		hear("eyes", 1, 1);
		return false;
	}

	@Override
	void skillHeld(int ticks) {
		if (looking < 0) return;
		if (ticks > 84) {
			stare();
			return;
		}
		if (ticks % 30 == 29) hear("eyes", 1, 1);
		ServerLevel level = level();
		Vec3 eye = p.getEyePosition(), look = look();
		var wall = Heroes.wall(level, eye, eye.add(look.scale(52)));
		Vec3 end = wall.getLocation();
		if (ticks % 3 == 0) {
			LivingEntity first = null;
			double near = 99;
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(1), e -> run.enemy(p, e))) {
				var hit = e.getBoundingBox().inflate(0.35).clip(eye, end);
				if (hit.isEmpty() || hit.get().distanceTo(eye) > near) continue;
				near = hit.get().distanceTo(eye);
				first = e;
			}
			if (first != null) {
				run.strike(this, first, 3.4, look.multiply(1, 0, 1).scale(0.1));
				first.igniteForSeconds(6);
				run.farParticles(level, ParticleTypes.FLAME, first.getBoundingBox().getCenter(), 8, 0.25, 0.04);
				return;
			}
		}
		if (wall.getType() == HitResult.Type.MISS) return;
		run.farParticles(level, ParticleTypes.FLAME, end, 3, 0.1, 0.03);
		run.farParticles(level, ParticleTypes.SMOKE, end, 2, 0.1, 0.02);
		BlockPos pos = wall.getBlockPos();
		if (ticks % 2 == 0) for (BlockPos b : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) if (b.equals(pos) || run.random.nextInt(4) == 0) melt(level, b.immutable());
		heat = hot != null && hot.closerThan(pos, 1.6) ? heat + 1 : 0;
		hot = pos;
		if (heat == 16) {
			run.boom(this, level, end, 1.7, true, 0.5);
			heat = 0;
		}
	}

	private void melt(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.is(BlockTags.SAND)) level.setBlock(pos, Blocks.GLASS.defaultBlockState(), 3);
		else if (state.is(Blocks.ICE) || state.is(Blocks.FROSTED_ICE) || state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.POWDER_SNOW)) level.removeBlock(pos, false);
		else if (state.is(Blocks.COBBLESTONE)) level.setBlock(pos, Blocks.STONE.defaultBlockState(), 3);
		else if (state.ignitedByLava() && run.breaks(level, pos, state)) {
			for (Direction d : Direction.values()) {
				BlockPos beside = pos.relative(d);
				if (level.getBlockState(beside).isAir() && run.random.nextInt(3) == 0) level.setBlock(beside, BaseFireBlock.getState(level, beside), 3);
			}
		}
	}

	private void stare() {
		if (looking < 0) return;
		int used = run.time - looking;
		looking = -1;
		run.beam(this, "eyes", null, 0);
		act("none", 1);
		run.rest(this, Hero.SKILL, Math.min(90, 14 + used));
	}

	@Override
	void skillReleased(int ticks) {
		stare();
	}

	// ------------------------------------------------------------------ shout and ice

	private void cone(String kind, Vec3 from, Vec3 look) {
		CompoundTag tag = Run.at(from);
		tag.putDouble("dx", look.x);
		tag.putDouble("dy", look.y);
		tag.putDouble("dz", look.z);
		tag.putInt("entity", p.getId());
		tag.putString("kind", kind);
		run.showAll("hero_cone", tag);
	}

	@Override
	boolean move() {
		ServerLevel level = level();
		Vec3 eye = p.getEyePosition(), look = look();
		act("super_shout", 16);
		hear("shout", 1.4, 1);
		cone("shout", eye.add(look.scale(0.6)), look);
		run.quake(p.position(), 0.8);
		for (LivingEntity e : run.foes(this, eye, 16)) {
			Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
			if (to.length() > 3 && to.normalize().dot(look) < 0.7) continue;
			run.strike(this, e, 5, look.scale(1.7).add(0, 0.3, 0));
			e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 3));
		}
		for (var shot : Heroes.shots(level, eye.add(look.scale(6)), 8, p)) run.turnBack(this, shot, 1.3);
		// Whatever is not nailed down.
		run.fresh.add(new Heroes.Move() {
			double far = 2;
			int torn;

			@Override
			public boolean tick() {
				for (int i = 0; i < 26 && torn < 60; i++) {
					double d = far + run.random.nextDouble() * 1.6;
					Vec3 at = eye.add(look.scale(d)).add(run.random.nextGaussian() * d * 0.2, run.random.nextGaussian() * d * 0.2, run.random.nextGaussian() * d * 0.2);
					BlockPos pos = BlockPos.containing(at);
					BlockState state = level.getBlockState(pos);
					if (state.isAir() || state.getDestroySpeed(level, pos) > 1 || Heroes.wall(level, eye, Vec3.atCenterOf(pos)).getLocation().distanceTo(Vec3.atCenterOf(pos)) > 1.6) continue;
					if (run.smash(level, pos, look.scale(0.9).add(0, 0.35, 0), 1)) torn++;
				}
				far += 1.6;
				return far > 14;
			}
		});
		return true;
	}

	@Override
	boolean guard() {
		ServerLevel level = level();
		act("super_ice", 26);
		hear("ice", 1.2, 1);
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				age++;
				if (!p.isAlive() || p.level() != level) return true;
				Vec3 eye = p.getEyePosition(), look = look();
				if (age % 4 == 1) cone("ice", eye.add(look.scale(0.5)).add(0, -0.15, 0), look);
				double far = Math.min(14, 2 + age * 1.1);
				for (LivingEntity e : run.foes(SuperKit.this, eye, far)) {
					Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
					if (to.length() > 2.5 && to.normalize().dot(look) < 0.8 || frozen.contains(e) || !p.hasLineOfSight(e)) continue;
					ice(e);
				}
				for (int i = 0; i < 40; i++) {
					double d = run.random.nextDouble() * far;
					BlockPos pos = BlockPos.containing(eye.add(look.scale(d)).add(run.random.nextGaussian() * d * 0.16, run.random.nextGaussian() * d * 0.16, run.random.nextGaussian() * d * 0.16));
					freeze(level, pos);
				}
				var ground = Heroes.wall(level, eye, eye.add(look.scale(far)));
				var wet = level.clip(new net.minecraft.world.level.ClipContext(eye, eye.add(look.scale(far)), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.ANY, p));
				for (var hit : new net.minecraft.world.phys.BlockHitResult[]{ground, wet}) if (hit.getType() != HitResult.Type.MISS) for (BlockPos b : BlockPos.betweenClosed(hit.getBlockPos().offset(-2, -1, -2), hit.getBlockPos().offset(2, 1, 2))) if (run.random.nextInt(3) == 0) freeze(level, b.immutable());
				return age >= 22;
			}
		});
		return true;
	}

	private void freeze(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.is(Blocks.WATER)) run.place(level, pos, (state.getFluidState().isSource() ? Blocks.PACKED_ICE : Blocks.ICE).defaultBlockState(), 400);
		else if (state.is(Blocks.LAVA)) run.place(level, pos, (state.getFluidState().isSource() ? Blocks.OBSIDIAN : Blocks.COBBLESTONE).defaultBlockState(), 400);
		else if (state.is(BlockTags.FIRE)) level.removeBlock(pos, false);
		else if (state.isAir() && level.getBlockState(pos.below()).isCollisionShapeFullBlock(level, pos.below()) && !level.getBlockState(pos.below()).is(BlockTags.ICE)) run.place(level, pos, Blocks.SNOW.defaultBlockState(), 300);
	}

	private void ice(LivingEntity e) {
		frozen.add(e);
		run.cover(e, "ice", 110);
		run.hear(level(), e.position(), "ice", 0.6, 1.4);
		run.strike(this, e, 3, Vec3.ZERO);
		e.setTicksFrozen(300);
		if (e instanceof net.minecraft.server.level.ServerPlayer) {
			e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 5));
			run.later(60, () -> frozen.remove(e));
			return;
		}
		run.hold(e);
		// Ice does not protect anybody.
		e.setPermanentlyInvulnerable(false);
		run.later(110, () -> {
			frozen.remove(e);
			run.release(e);
			if (e.isAlive()) run.sound((ServerLevel) e.level(), e.position(), Run.named("block.glass.break"), 1, 1.2F);
		});
	}

	// ------------------------------------------------------------------ out of space

	/** When he has it, when he is at the top, when he falls, when he arrives, and how long one looks at what is left. */
	private static final int GRABS = 14, TOP = 80, FALLS = 112, LANDS = 150, LOOKS = 30;
	/** Ticks for the way to a roof and from a roof down. */
	private static final int ROOF = 14;

	/** The height at which the sky begins above a place. */
	private static double sky(ServerLevel level, Vec3 at) {
		return level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z)) + 2;
	}

	@Override
	boolean ulti() {
		ServerLevel level = level();
		LivingEntity prey = run.foes(this, p.position(), 26).stream().filter(e -> !(e instanceof EnderDragon) && !(e instanceof net.minecraft.server.level.ServerPlayer)).max(java.util.Comparator.comparingDouble(Heroes::weight)).orElse(null);
		LivingEntity dragon = run.foes(this, p.position(), 60).stream().filter(e -> e instanceof EnderDragon).findFirst().orElse(null);
		ulting = true;
		Vec3 home = p.position(), ground = prey == null ? Heroes.aim(this, 20) : prey.position();
		BlockPos low = Heroes.floor(level, ground.x, ground.y + 1, ground.z, 1, 30);
		Vec3 target = low == null ? home : Vec3.atBottomCenterOf(low.above());
		if (prey != null) run.hold(prey);
		if (stareOff()) act("none", 1);
		Phase.ghost(p, 2);
		CompoundTag ghost = new CompoundTag();
		ghost.putInt("ghost", 2);
		run.show(p, "hero_ghost", ghost);
		act("super_grab", GRABS + 2);
		hear("fly", 1.2, 1);
		run.stage(this, Heroes.open(level, target, p.getYRot(), 12, 0), 400);
		// Out of a cave there are two pictures: how he breaks through the roof, and how he goes on above it. Nobody wants to look at the inside of a rock.
		double roof = Heroes.room(level, home.add(0, 2, 0), 48), roofDown = Heroes.room(level, target.add(0, 1, 0), 48);
		boolean covered = roof < 48 && sky(level, home) > home.y + 4, coveredDown = roofDown < 48 && sky(level, target) > target.y + 4;
		// Only as high as he can fall in the time of the picture, or the bang comes before him.
		double top = Math.max(home.y, Math.max(covered ? sky(level, home) : home.y, coveredDown ? sky(level, target) : target.y)) + 84;
		run.fresh.add(new Heroes.Move() {
			int age;
			Vec3 at = home;

			private void space() {
				CompoundTag tag = new CompoundTag();
				tag.putInt("ticks", FALLS + 16 - age);
				run.show(p, "hero_space", tag);
			}

			private double smooth(double t) {
				return t * t * (3 - 2 * t);
			}

			@Override
			public boolean tick() {
				age++;
				if (!p.isAlive() || p.level() != level) return true;
				if (age <= GRABS) {
					Vec3 beside = prey == null ? home : prey.position().subtract(Heroes.out(home, prey, flat()).scale(1 + prey.getBbWidth() / 2));
					at = home.lerp(beside, smooth(age / (double) GRABS));
					run.hang(SuperKit.this, at, 30);
				} else if (age <= TOP) {
					if (age == GRABS + 1) {
						act("super_rise", TOP - GRABS + 2);
						run.film(SuperKit.this, "rise", covered ? ROOF + 2 : FALLS - age + 2, at, prey);
						hear("sonic", 1.4, 0.8);
						run.dustRing(level, at, 2, 30);
						if (!covered) space();
					}
					double begin = at.y;
					int since = GRABS;
					if (covered) {
						if (age <= GRABS + ROOF) {
							double t = (age - GRABS) / (double) ROOF;
							run.lead(SuperKit.this, new Vec3(at.x, at.y + Math.max(0, roof - 0.5) * t * t, at.z), 30);
							hold();
							return false;
						}
						begin = sky(level, at);
						since += ROOF;
						if (age == since + 1) {
							Vec3 hole = new Vec3(at.x, at.y + roof + 2, at.z), out = new Vec3(at.x, begin, at.z);
							run.boom(SuperKit.this, level, hole, 3, false, 0);
							run.farParticles(level, ParticleTypes.EXPLOSION, out, 4, 1, 0);
							p.teleportTo(out.x, out.y, out.z);
							run.film(SuperKit.this, "rise", FALLS - age + 2, out, prey);
							run.hear(level, out, "sonic", 1.2, 0.9);
							space();
						}
					}
					double y = begin + (top - begin) * smooth((age - since) / (double) (TOP - since));
					run.lead(SuperKit.this, new Vec3(at.x, y, at.z), 30);
					run.farParticles(level, ParticleTypes.CLOUD, new Vec3(at.x, y, at.z), 2, 0.3, 0.02);
				} else if (age <= FALLS) {
					// Nothing at all, and a look into its face.
					if (age == TOP + 1) {
						act("super_still", FALLS - TOP + 2);
						hear("space", 1, 1);
					}
					run.lead(SuperKit.this, new Vec3(at.x, top, at.z), 30);
				} else if (age <= LANDS) {
					int ends = coveredDown ? LANDS - ROOF : LANDS;
					if (age == FALLS + 1) {
						act("super_dive", LANDS - FALLS + 2);
						run.film(SuperKit.this, "dive", ends - FALLS - (coveredDown ? -1 : 11), at, prey);
						hear("reentry", 1.5, 1);
						CompoundTag tag = new CompoundTag();
						tag.putInt("entity", p.getId());
						tag.putInt("ticks", LANDS - FALLS);
						run.showAll("hero_fire", tag);
					}
					Vec3 now;
					if (age <= ends) now = new Vec3(at.x, top, at.z).lerp(coveredDown ? new Vec3(target.x, sky(level, target), target.z) : target, Math.pow((age - FALLS) / (double) (ends - FALLS), 1.5));
					else {
						double high = Math.max(1, Math.min(18, roofDown - 1));
						if (age == ends + 1) {
							// Through the roof, and from here on one sees him from below.
							run.boom(SuperKit.this, level, target.add(0, roofDown + 1.5, 0), 3, false, 0);
							p.teleportTo(target.x, target.y + high, target.z);
						}
						now = target.add(0, high * (1 - Math.pow((age - ends) / (double) ROOF, 1.5)), 0);
					}
					// The last moments are seen from the place where he arrives.
					if (age == (coveredDown ? ends + 1 : LANDS - 11)) run.film(SuperKit.this, "plunge", LANDS - age + LOOKS, target, null);
					run.lead(SuperKit.this, now, 30);
					run.farParticles(level, ParticleTypes.FLAME, now.add(0, 1, 0), 8, 0.5, 0.05);
					run.farParticles(level, ParticleTypes.LAVA, now.add(0, 1, 0), 2, 0.4, 0.1);
				}
				if (age <= LANDS) {
					hold();
					return false;
				}
				if (age == LANDS + 1) impact(level, target, prey, dragon);
				// Down into the crater with both of them.
				BlockPos floor = Heroes.floor(level, target.x, target.y, target.z, 0, 14);
				if (floor != null) run.lead(SuperKit.this, new Vec3(target.x, Math.max(floor.getY() + 1, target.y - (age - LANDS) * 0.8), target.z), 30);
				if (star != null && run.holds(star)) run.carry(star, star.position().add(0, -0.5, 0), false);
				return age >= LANDS + LOOKS;
			}

			/** What he holds in his hands, and below himself on the way down. */
			private void hold() {
				if (prey == null || prey.isRemoved() || age <= GRABS - 2) return;
				boolean down = age > FALLS;
				Vec3 offset = new Vec3(0, down ? -0.9 : 0.05, down ? 0.3 : 0.75 + prey.getBbWidth() / 2);
				run.put(prey, Heroes.local(SuperKit.this, offset));
				if (age % 4 == 0 || age == GRABS - 1 || age == FALLS + 1) run.grip(prey, p, offset, down ? 90 : 0, 0, 8);
			}

			@Override
			public void end() {
				if (prey != null) run.release(prey);
				if (age <= LANDS && p.isAlive()) p.teleportTo(target.x, target.y + 0.1, target.z);
				Phase.ghost(p, 0);
				CompoundTag tag = new CompoundTag();
				tag.putInt("ghost", 0);
				run.show(p, "hero_ghost", tag);
				CompoundTag space = new CompoundTag();
				space.putInt("ticks", 0);
				run.show(p, "hero_space", space);
				if (age > LANDS && p.isAlive() && p.level() == level) after(level, target);
				else {
					run.finishStar(SuperKit.this, null);
					run.hangOff(SuperKit.this);
					ulting = false;
				}
			}
		});
		return true;
	}

	private boolean stareOff() {
		boolean was = looking >= 0;
		stare();
		return was;
	}

	private void impact(ServerLevel level, Vec3 at, LivingEntity prey, LivingEntity dragon) {
		run.hear(level, at, "meteor", 2.4, 0.9);
		act("land_big", LOOKS);
		run.farParticles(level, ParticleTypes.EXPLOSION_EMITTER, at.add(0, 1, 0), 2, 1, 0);
		// Deep, not only wide.
		for (int i = 0; i < 4; i++) {
			double down = i * 3;
			int n = i;
			run.later(i, () -> run.boom(this, level, at.add(0, 0.5 - down, 0), 5.4 - n * 0.7, n == 0, 0));
		}
		for (int i = 0; i < 8; i++) {
			double a = i * Math.PI / 4;
			run.boom(this, level, at.add(Math.cos(a) * 4.6, 0, Math.sin(a) * 4.6), 2.8, i % 2 == 0, 0);
		}
		run.quake(at, 1.6);
		run.wave(this, level, at, 20, 1.6, 22, 0.5);
		if (prey != null && prey.isAlive()) {
			run.release(prey);
			run.put(prey, at.add(0, 0.2, 0));
			run.ultiHit(this, prey, 90, new Vec3(0, 0.9, 0));
		}
		for (LivingEntity e : run.foes(this, at, 10)) if (e != prey) run.ultiHit(this, e, 34 - 2 * e.position().distanceTo(at), Heroes.out(at, e, flat()).scale(1.6).add(0, 0.9, 0));
		if (dragon != null && dragon.isAlive()) run.hurt(this, dragon, 200);
	}

	/** The dust settles, and there somebody floats with crossed arms. */
	private void after(ServerLevel level, Vec3 at) {
		boolean won = star != null;
		if (star != null) run.finishStar(this, at.add(0, 0.6, 0));
		Vec3 high = at.add(0, Math.min(4, 0.6 + Heroes.room(level, at.add(0, 1, 0), 5) - 1.6), 0);
		run.hang(this, high, won ? 64 : 24);
		act("super_float", won ? 64 : 24);
		if (won) {
			run.film(this, "hero", 60, high.add(0, 1, 0), null);
			run.later(10, () -> hear("finish", 0.9, 0.9));
		}
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				age++;
				if (age < 40 && age % 2 == 0) run.farParticles(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, at.add(run.random.nextGaussian() * 4, -1 + run.random.nextDouble() * 2, run.random.nextGaussian() * 4), 2, 0.4, 0.02);
				return age >= (won ? 62 : 22);
			}

			@Override
			public void end() {
				run.hangOff(SuperKit.this);
				ulting = false;
			}
		});
	}

	@Override
	void end() {
		stare();
	}
}
