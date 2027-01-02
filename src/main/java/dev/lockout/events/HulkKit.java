package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Twice as big, and the angrier the bigger. */
final class HulkKit extends Kit {
	private static final int[] WAIT = {10, 90, 0, 90, 0};
	private static final double STONE = 6;
	private double rage, size = 1;
	private LivingEntity grabbed;
	private Rock rock;
	private int leaping = -1;
	private boolean ducked;
	private double force;
	private Vec3 landing;

	HulkKit(Heroes run) {
		super(run, Hero.HULK);
	}

	@Override
	int wait(int power) {
		return WAIT[power];
	}

	@Override
	void passive() {
		run.add(p, Attributes.KNOCKBACK_RESISTANCE, 0.85);
		run.add(p, Attributes.STEP_HEIGHT, 1.1);
		run.add(p, Attributes.JUMP_STRENGTH, 0.2);
		run.multiply(p, Attributes.MOVEMENT_SPEED, 1.25);
		run.multiply(p, Attributes.MAX_HEALTH, 2);
		p.heal(p.getMaxHealth());
		size = 1;
		grabbed = null;
		rock = null;
		leaping = -1;
		// It grows out of the old skin, and the eyes go up with it.
		run.fresh.add(() -> {
			if (p.isRemoved() || !p.isAlive()) return true;
			grow();
			return size >= goal() - 0.02;
		});
	}

	private double goal() {
		return hero.size + rage * 0.0055;
	}

	private void grow() {
		double before = size;
		size += Math.clamp(goal() - size, -0.01, 0.026);
		if (Math.abs(before - size) > 1e-4 || run.time % 40 == 0) run.multiply(p, Attributes.SCALE, size);
	}

	@Override
	float hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
		anger(12 + amount * 2);
		return amount * 0.5F;
	}

	private void anger(double much) {
		int before = (int) (rage / 34);
		rage = Math.min(100, rage + much);
		if ((int) (rage / 34) > before) {
			hear("grunt", 1.1, 1.1 - rage * 0.003);
			run.burst("rage", middle(), 1.5);
		}
	}

	private double strong() {
		return 1 + rage * 0.006;
	}

	@Override
	void tick() {
		rage = Math.max(0, rage - 0.06);
		if (run.time % 2 == 0) grow();
		if (!ulting && run.time % 2 == 0) squeeze();
		if (leaping >= 0 && diving < 0) leap();
		// Heavy steps.
		if (p.onGround() && run.time % 9 == 0 && p.getKnownMovement().horizontalDistanceSqr() > 0.02) {
			run.quake(p.position(), 0.16);
			run.hear(level(), p.position(), "land", 0.25, 0.7);
		}
	}

	/** Doors are only a suggestion, and what is too narrow gets wide enough. */
	private void squeeze() {
		if (p.isCrouching() && moveSince < 0) return;
		ServerLevel level = level();
		double w = 0.32 * size, h = 1.82 * size;
		Vec3 at = p.position(), v = p.getKnownMovement();
		boolean tight = p.horizontalCollision || p.isInWall();
		AABB body = new AABB(at.x - w, at.y + 0.05, at.z - w, at.x + w, at.y + h, at.z + w);
		if (!level.noBlockCollision(p, body.deflate(0.05))) tight = true;
		if (!tight) {
			// Never slowed down by a door.
			AABB ahead = body.move(v.scale(2.5)).inflate(0.2, 0, 0.2);
			for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(ahead.minX, ahead.minY, ahead.minZ), BlockPos.containing(ahead.maxX, ahead.maxY, ahead.maxZ))) {
				BlockState state = level.getBlockState(pos);
				if (state.getBlock() instanceof DoorBlock || state.is(BlockTags.FENCE_GATES) || state.is(BlockTags.LEAVES) || state.is(BlockTags.IMPERMEABLE)) run.smash(level, pos.immutable(), null, 6);
			}
			return;
		}
		Vec3 way = v.horizontalDistanceSqr() > 1e-4 ? v.multiply(1, 0, 1).normalize() : flat();
		AABB push = held(Hero.HOLD_AHEAD) ? body.expandTowards(way.scale(0.7)) : body;
		push = new AABB(push.minX, Math.max(push.minY, at.y + (p.horizontalCollision ? 1.05 : 0.1)), push.minZ, push.maxX, push.maxY, push.maxZ);
		int n = run.clear(level, push, way.scale(0.5), STONE);
		if (n > 0) {
			run.quake(at, 0.35);
			if (n > 3) hear("smash", 0.5, 0.9);
		}
	}

	// ------------------------------------------------------------------ fists

	@Override
	boolean punch() {
		if (rock != null) return rock.hurl();
		if (grabbed != null) {
			hurl();
			return true;
		}
		if (!p.onGround() && !p.isInWater() && diving < 0 && Heroes.room(level(), p.position().add(0, 0.2, 0), 1) >= 1 && high() > 2.2) {
			dive();
			return true;
		}
		LivingEntity e = run.aimed(this, 4.2 + size * 1.4, 0.8);
		int step = step(4, 30);
		if (step == 3 && (e == null || e.getBbWidth() > 2.6 || e instanceof net.minecraft.server.level.ServerPlayer)) again(step = 0);
		act("hulk_" + step, 13);
		if (run.random.nextInt(3) == 0) hear("grunt", 0.7, 0.9 + run.random.nextDouble() * 0.2);
		int s = step;
		run.later(4, () -> {
			Vec3 look = look(), flat = flat();
			if (s == 2) {
				// Both fists into the ground.
				Vec3 at = p.position().add(flat.scale(1.4 + size * 0.7));
				run.hear(level(), at, "smash", 1.2, 0.85);
				run.boom(this, level(), at.add(0, -0.3, 0), 1.7 + rage * 0.01, false, 0);
				run.wave(this, level(), at, 6, 0.6, 9 * strong(), 0.25);
				return;
			}
			if (e == null || !e.isAlive() || e.distanceTo(p) > 8) {
				// Into the wall instead.
				Vec3 eye = p.getEyePosition();
				var wall = Heroes.wall(level(), eye, eye.add(look.scale(2.4 + size)));
				if (wall.getType() != HitResult.Type.MISS && look.y > -0.7) run.boom(this, level(), wall.getLocation(), 1.4, false, 0);
				return;
			}
			if (s == 3) {
				grab(e);
				return;
			}
			hear("smash", 1, 1);
			run.strike(this, e, 11 * strong(), new Vec3(look.x, 0, look.z).normalize().scale(1.9 * strong()).add(0, 0.42, 0), 3);
			bowl(e, look.multiply(1, 0, 1).normalize());
			anger(2);
		});
		return true;
	}

	private int diving = -1;

	private double high() {
		return p.getY() - Heroes.wall(level(), p.position().add(0, 0.1, 0), p.position().subtract(0, 30, 0)).getLocation().y;
	}

	/** From the air with both fists first. The higher, the harder. */
	private void dive() {
		double from = p.getY();
		diving = 0;
		leaping = -1;
		act("hulk_dive", 60);
		hear("roar", 0.7, 1.2);
		run.fresh.add(new Heroes.Move() {
			@Override
			public boolean tick() {
				diving++;
				if (!p.isAlive() || diving > 60 || p.isInWater()) return true;
				if (diving < 5) {
					run.launch(p, new Vec3(0, 0.12, 0));
					return false;
				}
				if (!p.onGround()) {
					run.launch(p, flat().scale(0.35).add(0, -Math.min(3, 1.4 + diving * 0.12), 0));
					return false;
				}
				double deep = Math.clamp((from - p.getY()) / 22, 0.15, 1);
				ServerLevel level = level();
				act("hulk_slam", 18);
				run.hear(level, p.position(), "slam", 1.3, 1);
				run.quake(p.position(), 0.8 + deep);
				run.boom(HulkKit.this, level, p.position().add(0, 0.2, 0), 1.8 + 2 * deep, false, 0);
				run.wave(HulkKit.this, level, p.position(), 7 + 6 * deep, 0.9, (10 + 14 * deep) * strong(), 0.35);
				anger(6);
				return true;
			}

			@Override
			public void end() {
				diving = -1;
			}
		});
	}

	/** Whoever flies goes through walls, and the walls go with it. */
	private void bowl(LivingEntity e, Vec3 dir) {
		run.fresh.add(new Heroes.Move() {
			int age, walls;
			double speed = 1.5 * strong();

			@Override
			public boolean tick() {
				age++;
				if (!e.isAlive() || age > 24 || run.holds(e)) return true;
				if (age < 4) return false;
				ServerLevel level = (ServerLevel) e.level();
				AABB ahead = e.getBoundingBox().inflate(0.15).move(dir.scale(0.75));
				AABB high = new AABB(ahead.minX, ahead.minY + 0.3, ahead.minZ, ahead.maxX, ahead.maxY, ahead.maxZ);
				if (!level.noBlockCollision(e, high) && walls < 3 + rage / 25) {
					if (run.clear(level, high.inflate(0.4, 0.2, 0.4), dir.scale(0.8), STONE) == 0) return true;
					walls++;
					run.hear(level, e.position(), "smash", 0.8, 1.2);
					run.strike(HulkKit.this, e, 5, Vec3.ZERO);
					run.move(e, dir.scale(speed).add(0, 0.2, 0));
					speed *= 0.86;
				}
				return e.onGround() && age > 9;
			}
		});
	}

	private void grab(LivingEntity e) {
		grabbed = e;
		run.hold(e);
		act("hulk_hold", 60);
		hear("grunt", 1, 0.8);
		// At arm's length in front of him. The picture hangs in the hand itself.
		Vec3 over = new Vec3(0.35 * size, 0.5 * size, 0.85 * size + e.getBbWidth() * 0.5);
		run.grip(e, p, over, 0, 0, 70, true);
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				age++;
				if (grabbed != e || !e.isAlive() || !p.isAlive()) return true;
				run.carry(e, Heroes.local(HulkKit.this, over), true);
				if (age == 44) hurl();
				return age > 44;
			}

			@Override
			public void end() {
				if (grabbed != e) return;
				grabbed = null;
				run.release(e);
				run.grip(e, null, Vec3.ZERO, 0, 0, 0);
			}
		});
	}

	private void hurl() {
		LivingEntity e = grabbed;
		if (e == null) return;
		grabbed = null;
		run.release(e);
		run.grip(e, null, Vec3.ZERO, 0, 40, 26);
		act("hulk_throw", 14);
		hear("roar", 0.7, 1.25);
		Vec3 look = look();
		run.strike(this, e, 12 * strong(), look.scale(2.8 * strong()).add(0, 0.3, 0));
		bowl(e, look.multiply(1, 0, 1).normalize());
		run.later(6, () -> land(e));
		again(0);
	}

	private void land(LivingEntity e) {
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				if (!e.isAlive() || ++age > 60) return true;
				if (!e.onGround()) return false;
				run.boom(HulkKit.this, (ServerLevel) e.level(), e.position(), 1.8, false, 0.8);
				run.strike(HulkKit.this, e, 8, new Vec3(0, 0.3, 0));
				return true;
			}
		});
	}

	// ------------------------------------------------------------------ a piece of the ground

	/** Torn out, held over the head, thrown, and back to blocks where it lands. */
	private final class Rock implements Heroes.Move {
		final ServerLevel level = level();
		final List<Lump> lumps = new ArrayList<>();
		final List<Vec3> places = new ArrayList<>();
		final org.joml.Quaternionf roll = new org.joml.Quaternionf();
		Vec3 middle, motion;
		int age, flying;

		Rock(List<BlockPos> from) {
			middle = above();
			for (BlockPos pos : from) {
				BlockState state = level.getBlockState(pos);
				if (level.getBlockState(pos.above()).canBeReplaced() && !level.getBlockState(pos.above()).isAir() && level.getFluidState(pos.above()).isEmpty()) level.destroyBlock(pos.above(), false);
				Fling.take(level, pos);
				run.particles(level, Run.dust(state), Vec3.atCenterOf(pos).add(0, 0.6, 0), 14, 0.35, 0.12);
				lumps.add(new Lump(run, level, Vec3.atCenterOf(pos), state, 1));
				int i = places.size();
				// A lump, not a wall: around a middle in three layers.
				places.add(i == 0 ? Vec3.ZERO : new Vec3(Math.cos(i * 2.4) * (0.75 + i % 3 * 0.18), (i % 5 - 2) * 0.42, Math.sin(i * 2.4) * (0.75 + i % 3 * 0.18)));
			}
		}

		Vec3 above() {
			return p.position().add(0, p.getBbHeight() + 1.4, 0);
		}

		Vec3 place(int i) {
			Vec3 s = places.get(i);
			var v = new org.joml.Vector3f((float) s.x, (float) s.y, (float) s.z).mul(1.05F).rotate(roll);
			return middle.add(v.x, v.y, v.z);
		}

		boolean hurl() {
			if (flying > 0 || age < 11) return false;
			flying = 1;
			rock = null;
			motion = p.getEyePosition().add(look().scale(30)).subtract(middle).normalize().scale(1.75 * strong()).add(0, 0.12, 0);
			act("hulk_throw", 14);
			hear("roar", 0.8, 1.2);
			run.rest(HulkKit.this, Hero.SKILL, WAIT[Hero.SKILL]);
			return true;
		}

		@Override
		public boolean tick() {
			age++;
			if (flying == 0) {
				if (!p.isAlive() || p.level() != level) return true;
				middle = above();
				for (int i = 0; i < lumps.size(); i++) if (age > i / 2) lumps.get(i).to(lumps.get(i).at.lerp(place(i), Math.min(1, 0.15 + age * 0.06)), 0, 0.02F, 0, 2);
				if (age == 120) hurl();
				return false;
			}
			flying++;
			Vec3 before = middle;
			motion = motion.add(0, -0.04, 0);
			middle = middle.add(motion);
			roll.rotateX(0.25F).rotateZ(0.1F);
			for (int i = 0; i < lumps.size(); i++) lumps.get(i).to(place(i), 0.25F, 0, 0.1F, 2);
			var wall = Heroes.wall(level, before, middle);
			boolean body = Heroes.near(level, before.lerp(middle, 0.5), 2.1).stream().anyMatch(e -> run.enemy(p, e));
			if (wall.getType() == HitResult.Type.MISS && !body && flying < 90) return false;
			if (wall.getType() != HitResult.Type.MISS) middle = wall.getLocation().subtract(motion.normalize().scale(0.6));
			run.hear(level, middle, "slam", 1.3, 1);
			run.boom(HulkKit.this, level, middle, 2.6 + rage * 0.01, false, 0);
			for (LivingEntity e : run.foes(HulkKit.this, middle, 4.6)) {
				double close = 1 - Math.min(1, e.position().distanceTo(middle) / 6);
				run.strike(HulkKit.this, e, (6 + 13 * close) * strong(), Heroes.out(middle, e, motion.normalize()).scale(1.1).add(0, 0.65, 0));
			}
			return true;
		}

		@Override
		public void end() {
			if (rock == this) rock = null;
			for (Lump l : lumps) {
				Vec3 at = level.noCollision(AABB.ofSize(l.at, 0.9, 0.9, 0.9)) ? l.at : middle;
				Fling.fly(level, at.subtract(0, 0.5, 0), l.state, new Vec3(run.random.nextGaussian() * 0.28, 0.3 + run.random.nextDouble() * 0.3, run.random.nextGaussian() * 0.28), null);
				l.remove();
			}
		}
	}

	@Override
	boolean skill() {
		if (rock != null) {
			rock.hurl();
			return false;
		}
		if (grabbed != null) return false;
		ServerLevel level = level();
		Vec3 middle = p.position().add(flat().scale(2 + size * 0.6));
		List<BlockPos> found = new ArrayList<>();
		BlockPos feet = p.blockPosition();
		for (int r = 0; r <= 4 && found.size() < 16; r++) for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
			if (Math.max(Math.abs(x), Math.abs(z)) != r || found.size() >= 16) continue;
			BlockPos pos = Heroes.floor(level, middle.x + x, p.getY(), middle.z + z, 2, 3);
			if (pos == null || Math.abs(pos.getX() - feet.getX()) < 2 && Math.abs(pos.getZ() - feet.getZ()) < 2) continue;
			BlockState state = level.getBlockState(pos);
			if (state.isCollisionShapeFullBlock(level, pos) && run.breaks(level, pos, state) && state.getDestroySpeed(level, pos) <= STONE && Fling.whole(state)) found.add(pos);
		}
		if (found.size() < 5) {
			run.tell(p, "no_ground");
			return false;
		}
		rock = new Rock(found);
		run.fresh.add(rock);
		act("hulk_lift", 130);
		hear("rip", 1.2, 1);
		run.quake(p.position(), 0.9);
		return false;
	}

	// ------------------------------------------------------------------ the leap

	@Override
	boolean move() {
		ducked = false;
		return false;
	}

	@Override
	void moveHeld(int ticks) {
		// Also when the key was already down before he touched the ground.
		if (!ducked && !ulting && p.onGround()) {
			ducked = true;
			act("hulk_crouch", 200);
		}
		if (ticks == 8 || ticks == 20 || ticks == 32) {
			run.dustRing(level(), p.position(), size * 0.8, 14);
			run.quake(p.position(), 0.2 + ticks * 0.01);
		}
	}

	@Override
	void moveReleased(int ticks) {
		if (ulting || grabbed == null && !p.onGround() && leaping >= 0) return;
		force = Math.clamp(ticks / 32.0, 0.18, 1);
		Vec3 look = look();
		double up = Math.max(0.62, look.y > 0.75 ? 1.5 : 0.75 + look.y * 0.8) * (0.62 + force * 1.05), ahead = Math.sqrt(Math.max(0, 1 - Math.max(0, look.y) * Math.max(0, look.y)));
		run.launch(p, flat().scale(ahead * (0.5 + force * 2.1)).add(0, up, 0));
		leaping = 0;
		act("hulk_leap", 300);
		hear("leap", 0.6 + force * 0.7, 1.15 - force * 0.25);
		run.dustRing(level(), p.position(), 1.5, 24);
		run.quake(p.position(), 0.3 + force * 0.6);
		if (force > 0.6) hear("roar", 0.8, 1.1);
	}

	private void leap() {
		leaping++;
		Vec3 v = p.getKnownMovement();
		ServerLevel level = level();
		// Up through the ceiling as well.
		AABB above = p.getBoundingBox().deflate(0.05).expandTowards(v.x * 1.5, Math.max(0.6, v.y * 2), v.z * 1.5);
		if (leaping < 26 && force > 0.3 && !level.noBlockCollision(p, above) && v.y > -0.2) {
			int n = run.clear(level, new AABB(above.minX, above.minY + 0.6, above.minZ, above.maxX, above.maxY + 0.7, above.maxZ).inflate(0.2, 0, 0.2), new Vec3(0, 0.6, 0), STONE);
			if (n > 0) {
				hear("smash", 0.8, 1);
				run.quake(p.position(), 0.6);
				run.launch(p, new Vec3(flat().x * 0.35, Math.max(0.95, 1.5 * force), flat().z * 0.35));
			}
		}
		if (leaping < 5 || !p.onGround() && !p.isInWater() && leaping < 400) return;
		leaping = -1;
		if (!p.onGround()) return;
		act("land_big", 16);
		run.hear(level, p.position(), force > 0.5 ? "slam" : "land", 0.7 + force * 0.6, 1.1);
		run.boom(this, level, p.position().add(0, 0.3, 0), 1.3 + 2 * force, false, 0);
		run.wave(this, level, p.position(), 4 + 5 * force, 0.8, (6 + 9 * force) * strong(), 0.25 * force);
	}

	// ------------------------------------------------------------------ the clap

	@Override
	boolean guard() {
		act("hulk_clap", 16);
		run.later(6, () -> {
			if (!p.isAlive()) return;
			ServerLevel level = level();
			Vec3 look = look(), from = p.getEyePosition();
			hear("clap", 1.5, 1);
			run.quake(p.position(), 1.2);
			CompoundTag tag = Run.at(from.add(look.scale(1.4)));
			tag.putDouble("dx", look.x);
			tag.putDouble("dy", look.y);
			tag.putDouble("dz", look.z);
			tag.putString("kind", "clap");
			run.showAll("hero_cone", tag);
			for (LivingEntity e : run.foes(this, from, 14)) {
				Vec3 to = e.getBoundingBox().getCenter().subtract(from);
				if (to.length() > 3 && to.normalize().dot(look) < 0.55) continue;
				run.strike(this, e, 9 * strong(), look.multiply(1, 0.2, 1).normalize().scale(2.4 - to.length() * 0.08).add(0, 0.45, 0));
			}
			for (Projectile shot : Heroes.shots(level, from.add(look.scale(6)), 9, p)) run.turnBack(this, shot, 1.4);
			level.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(8)).forEach(i -> run.push(i, look.scale(0.5)));
			BlockPos middle = BlockPos.containing(from.add(look.scale(5)));
			for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-7, -6, -7), middle.offset(7, 5, 7))) {
				Vec3 to = Vec3.atCenterOf(pos).subtract(from);
				if (to.length() > 11 || to.normalize().dot(look) < 0.6 && to.length() > 4) continue;
				BlockState state = level.getBlockState(pos);
				// Even the sea steps back, and comes again when it dares to.
				if (!state.getFluidState().isEmpty() && state.canBeReplaced()) run.place(level, pos.immutable(), Blocks.AIR.defaultBlockState(), 90 + (int) (to.length() * 3));
				else if (state.is(BlockTags.LEAVES) || state.is(BlockTags.FIRE) || state.is(BlockTags.IMPERMEABLE) || !state.isAir() && state.canBeReplaced()) run.smash(level, pos.immutable(), null, 1);
			}
		});
		return true;
	}

	// ------------------------------------------------------------------ everything goes to pieces

	@Override
	void action(String what, int value) {
		if (what.startsWith("aim:") && ulting) {
			String[] parts = what.substring(4).split(",");
			if (parts.length != 3) return;
			try {
				Vec3 at = new Vec3(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]), Double.parseDouble(parts[2]));
				if (Double.isFinite(at.lengthSqr()) && at.distanceTo(p.position().multiply(1, 0, 1).add(0, at.y, 0)) < 90) landing = at;
			} catch (NumberFormatException e) {
				// Then it stays where it was.
			}
		}
	}

	/** When he begins to fall, when he arrives, and from how high he comes. */
	private static final int FALLS = 84, LANDS = 114, HIGH = 32;

	@Override
	boolean ulti() {
		if (!p.onGround() && Heroes.floor(level(), p.getX(), p.getY(), p.getZ(), 0, 12) == null) return false;
		ServerLevel level = level();
		ulting = true;
		Vec3 home = p.position();
		landing = home;
		BlockPos below = Heroes.floor(level, home.x, home.y, home.z, 1, 14);
		if (below != null) landing = Vec3.atBottomCenterOf(below.above());
		act("hulk_crouch", 16);
		hear("grunt", 1.2, 0.7);
		run.hang(this, home, 14);
		run.film(this, "launch", 26, home, null);
		run.fresh.add(new Heroes.Move() {
			int age;
			double top, high;
			Vec3 spot;
			/** Below rock he does not fly through it: he jumps to the roof and comes straight down again. Leaves do not count. */
			final boolean roofed = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(home.x), (int) Math.floor(home.z)) > home.y + 2.5;

			@Override
			public boolean tick() {
				age++;
				if (!p.isAlive() || p.level() != level) return true;
				if (roofed && age >= 14 && age < 24) {
					if (age == 14) {
						act("hulk_leap", 12);
						hear("leap", 1.2, 0.9);
						hear("roar", 1.4, 1);
						run.boom(HulkKit.this, level, home, 1.8, false, 0);
					}
					double up = Math.max(0.5, Math.min(HIGH, Heroes.room(level, landing.add(0, 1, 0), HIGH) + 1 - size * 1.9)), t = (age - 13) / 10.0;
					run.lead(HulkKit.this, landing.add(0, up * t * (2 - t), 0), 8);
					return false;
				}
				if (roofed && age == 24) age = FALLS;
				if (age == 14) {
					act("hulk_leap", 40);
					hear("leap", 1.5, 0.8);
					hear("roar", 1.4, 1);
					run.boom(HulkKit.this, level, home, 2.4, false, 0);
					run.shaft(HulkKit.this, level, home.add(0, 3, 0), 40);
					Phase.ghost(p, 2);
					CompoundTag tag = new CompoundTag();
					tag.putInt("ghost", 2);
					run.show(p, "hero_ghost", tag);
					top = Math.min(level.getMaxY() + 40, home.y + 64);
					run.hang(HulkKit.this, new Vec3(home.x, top, home.z), 90);
				}
				if (age == 24) {
					CompoundTag tag = Run.at(landing);
					tag.putInt("ticks", 60);
					tag.putDouble("r", 9);
					run.show(p, "hero_target", tag);
				}
				if (age >= 24 && age < 84 && age % 2 == 0) {
					CompoundTag tag = Run.at(landing);
					tag.putInt("entity", p.getId());
					tag.putDouble("r", 9 * Math.max(0.12, (age - 24) / 60.0));
					run.showAll("hero_shadow", tag);
				}
				if (age == 74) run.hear(level, landing, "reentry", 1, 1.3);
				if (age == FALLS) {
					// For a moment he hangs high above the place, so that everybody sees where he comes from.
					spot = landing;
					// In a cave he comes through the roof, and not out of the middle of the rock.
					double room = Heroes.room(level, spot.add(0, 1, 0), HIGH);
					high = room >= HIGH ? HIGH : Math.max(0.5, room + 1 - size * 1.9);
					if (room < HIGH) {
						Vec3 roof = spot.add(0, room + 1, 0);
						run.boom(HulkKit.this, level, roof, 2.6, false, 0);
						run.hear(level, roof, "smash", 1.2, 0.8);
					}
					run.stage(HulkKit.this, Heroes.open(level, spot, p.getYRot(), 4, 12), 400);
					p.teleportTo(spot.x, spot.y + high, spot.z);
					run.lead(HulkKit.this, spot.add(0, high, 0), 8);
					run.film(HulkKit.this, "plunge", LANDS - FALLS + 46, spot, null);
					act("hulk_fall", LANDS - FALLS + 2);
				}
				if (age > FALLS && age < LANDS) {
					double t = Math.max(0, (age + 1 - FALLS - 10) / (double) (LANDS - FALLS - 10));
					run.lead(HulkKit.this, spot.add(0, high * (1 - Math.pow(t, 1.8)), 0), 8);
				}
				if (age < LANDS) return false;
				if (age == LANDS) impact(level, spot);
				return age >= LANDS + 42;
			}

			@Override
			public void end() {
				Phase.ghost(p, 0);
				CompoundTag tag = new CompoundTag();
				tag.putInt("ghost", 0);
				run.show(p, "hero_ghost", tag);
				run.hangOff(HulkKit.this);
				if (age < LANDS && p.isAlive()) p.teleportTo(home.x, home.y, home.z);
				if (star != null && p.isAlive() && age >= LANDS) finisher(level);
				else {
					run.finishStar(HulkKit.this, null);
					ulting = false;
				}
			}
		});
		return true;
	}

	private void impact(ServerLevel level, Vec3 at) {
		run.hear(level, at, "meteor", 2, 1.1);
		act("land_big", 44);
		run.farParticles(level, ParticleTypes.EXPLOSION_EMITTER, at, 1, 0, 0);
		// One clean crater, and little that flies around in front of the picture.
		run.boom(this, level, at.add(0, 0.5, 0), 5.2, false, 0);
		// Down into the crater, but only as deep as it is wide enough for him.
		double deep = 0;
		while (deep < 4 && at.y - deep - 1 > level.getMinY() + 1 && level.noCollision(new AABB(at.x - 2.2, at.y - deep - 1, at.z - 2.2, at.x + 2.2, at.y - deep, at.z + 2.2))) deep++;
		p.teleportTo(at.x, at.y - deep, at.z);
		run.lead(this, new Vec3(at.x, at.y - deep, at.z), 48);
		air(level);
		for (LivingEntity e : run.foes(this, at, 9)) {
			double close = 1 - Math.min(1, e.position().distanceTo(at) / 11);
			run.ultiHit(this, e, 16 + 34 * close, Heroes.out(at, e, flat()).scale(1.1).add(0, 1.1, 0));
		}
		run.quake(at, 1.6);
		run.wave(this, level, at, 18, 1.4, 22, 0.12);
	}

	/** In a cave he has to get his head in, and what the blow threw up comes down on him again. */
	private void air(ServerLevel level) {
		Vec3 at = p.position();
		run.clear(level, new AABB(at.x - 3, at.y + 0.1, at.z - 3, at.x + 3, at.y + size * 1.9 + 1.5, at.z + 3), null, 50);
	}

	/** When he has it by the leg, when the blows of the finisher land, and when he lets go. */
	private static final int TAKES = 14, GONE = 98;
	private static final int[] BLOWS = {36, 68};

	/** By the leg: once to the left, once to the right, and then further than anybody can see. Each of it has its time. */
	private void finisher(ServerLevel level) {
		LivingEntity e = star;
		run.stage(this, Heroes.open(level, p.position(), yaw(), 18, 0), 240);
		run.film(this, "low", BLOWS[1] + 12, p.position(), e);
		run.hang(this, p.position(), 240);
		act("hulk_finish", 190);
		hear("slow", 0.6, 0.9);
		// Now the hands are free, so nobody else may kill it any more.
		run.fresh.add(new Heroes.Move() {
			int age;
			final Vec3 home = p.position(), begin = e.position();
			Heroes.Flight flight;

			/** Where it hangs, seen from him: over his head on the way from one side to the other, and then flat on the ground. */
			private Vec3 place() {
				double reach = size * 1.5;
				if (age <= BLOWS[0]) return bow(0.25, -1, (age - TAKES) / (double) (BLOWS[0] - TAKES), reach);
				// After each blow it lies there for a moment, so that one sees it.
				if (age <= BLOWS[1]) return bow(-1, 1, (age - BLOWS[0] - 10) / (double) (BLOWS[1] - BLOWS[0] - 10), reach);
				// Back behind the shoulder, and then forward.
				double back = smooth((age - BLOWS[1] - 10) / 14.0), on = Math.clamp((age - GONE + 4) / 4.0, 0, 1);
				return new Vec3(reach, 0.1, size * 0.75).lerp(new Vec3(reach * 0.5, size * 1.9, -size * 1.1), back).lerp(new Vec3(0, size * 1.6, size), on);
			}

			private double smooth(double t) {
				t = Math.clamp(t, 0, 1);
				return t * t * (3 - 2 * t);
			}

			private Vec3 bow(double from, double to, double t, double reach) {
				double k = Math.pow(Math.clamp(t, 0, 1), 2.2);
				return new Vec3((from + (to - from) * k) * reach, Math.sin(k * Math.PI) * size * 2.2 + 0.1, size * 0.75);
			}

			@Override
			public boolean tick() {
				age++;
				if (e.isRemoved() || !p.isAlive()) return true;
				if (age < GONE) {
					if (age % 3 == 0) air(level);
					Vec3 local = place();
					if (age <= TAKES) {
						// He pulls it to himself first.
						run.carry(e, begin.lerp(Heroes.local(HulkKit.this, local), smooth(age / (double) TAKES)), true);
						return false;
					}
					run.carry(e, Heroes.local(HulkKit.this, local), true);
					// The picture hangs where the body really is, so it is never inside of a wall.
					run.grip(e, p, Heroes.seen(HulkKit.this, e.position()), 180, 0, 6);
					for (int i = 0; i < 2; i++) if (age == BLOWS[i]) {
						Vec3 spot = e.position();
						run.hear(level, spot, "smash", 1.2, 0.85 + i * 0.1);
						run.quake(spot, 0.9);
						run.dustRing(level, spot, 1.4, 26);
						run.farParticles(level, ParticleTypes.EXPLOSION, spot.add(0, 0.5, 0), 2, 0.4, 0);
					}
					if (age == BLOWS[1] + 10) run.film(HulkKit.this, "throw", 100, home, e);
					return false;
				}
				if (flight == null) {
					hear("roar", 1, 1.05);
					hear("leap", 1, 0.9);
					flight = run.new Flight(HulkKit.this, e, 14);
				}
				return flight.tick();
			}

			@Override
			public void end() {
				run.finishStar(HulkKit.this, home.add(flat().scale(2)).add(0, 0.5, 0));
				run.hangOff(HulkKit.this);
				ulting = false;
			}
		});
	}

	@Override
	void end() {
		if (grabbed != null) run.release(grabbed);
		grabbed = null;
	}
}
