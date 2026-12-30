package dev.lockout.events;

import com.mojang.math.Transformation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * What people make clips of. Only for somebody with real pockets: he needs the item for every one of these, uses it up
 * or picks it up again, and gets it wrong as often as he gets everything else wrong.
 */
final class Tricks {
	/** What can catch a fall. */
	enum Save {WATER, BOAT, SLIME, HAY, LADDER, PEARL}

	private final Human h;

	Tricks(Human human) {
		h = human;
	}

	private boolean on() {
		return h.purse != null;
	}

	private ItemStack has(java.util.function.Predicate<ItemStack> what) {
		return h.purse == null ? ItemStack.EMPTY : h.purse.first(what);
	}

	private static boolean boat(ItemStack s) {
		return s.is(ItemTags.BOATS);
	}

	private static boolean spear(ItemStack s) {
		return s.is(ItemTags.SPEARS);
	}

	private ServerLevel level() {
		return h.level();
	}

	/** 0 to 3 instead of -1 to 2. */
	private int grade() {
		return h.skill + 1;
	}

	private boolean chance(double... byGrade) {
		return h.random.nextDouble() < byGrade[grade()];
	}

	// ------------------------------------------------------------------ on the way down

	private Save save, before;
	/** What he has put down there and wants back. */
	private BlockPos left;
	private int leftAt = -999;
	private AbstractBoat boat;
	private int boated;
	private ThrownEnderpearl thrown;
	private int threw = -999;

	/** Something that catches a fall from any height, for somebody who thinks about jumping. */
	boolean sure() {
		return on() && h.skill >= 0 && (!has(s -> s.is(Items.SLIME_BLOCK)).isEmpty() || !has(Tricks::boat).isEmpty());
	}

	/** A new fall, a new idea. */
	void fresh() {
		save = null;
	}

	/** Something down there is soft already. */
	boolean soft(BlockPos to) {
		BlockState s = level().getBlockState(to.below());
		return on() && s.is(Blocks.SLIME_BLOCK);
	}

	boolean ready(BlockPos to, double high) {
		return on() && (save != null || pick(to, high, false) != null);
	}

	/** Nothing in his pockets for this place. Is there a better one he can still steer to? @return true while he does */
	boolean steer(BlockPos to, double high) {
		if (!on() || high < 4) return false;
		boolean ladder = h.skill >= 0 && !has(s -> s.is(Items.LADDER)).isEmpty();
		int wide = (int) Math.min(h.skill < 0 ? 2 : 5, high * 0.22);
		BlockPos best = null;
		double least = 1e9;
		for (int x = -wide; x <= wide; x++) for (int z = -wide; z <= wide; z++) for (int y = 2; y >= -4; y--) {
			BlockPos p = to.offset(x, y, z);
			BlockState s = level().getBlockState(p.below());
			if (s.isAir()) continue;
			boolean soft = s.is(Blocks.SLIME_BLOCK) || s.is(Blocks.HAY_BLOCK) || s.is(Blocks.COBWEB) || s.getFluidState().is(FluidTags.WATER) || s.is(Blocks.LADDER) || s.is(Blocks.VINE);
			double d = Math.sqrt(x * x + z * z) + (soft ? 0 : 1);
			if ((soft || ladder && level().getBlockState(p).isAir() && wall(p) != null) && d < least) {
				least = d;
				best = p.immutable();
			}
			break;
		}
		if (best == null) return false;
		h.doing = "steer";
		h.brave = true;
		h.sprint = true;
		h.dir = Vec3.atBottomCenterOf(best).subtract(h.body.position()).multiply(1, 0, 1);
		if (h.dir.length() < 0.15) h.dir = null;
		h.look(Vec3.atBottomCenterOf(best));
		return true;
	}

	private Save pick(BlockPos to, double high, boolean water) {
		List<Save> all = new ArrayList<>();
		List<Double> weights = new ArrayList<>();
		double hurts = h.body.fallDistance + high - 3;
		boolean good = h.skill >= 0, free = level().getBlockState(to).canBeReplaced();
		if (water) add(all, weights, Save.WATER, h.skill > 1 ? 4 : 3);
		if (free && !has(s -> s.is(Items.SLIME_BLOCK)).isEmpty()) add(all, weights, Save.SLIME, 3);
		if (free && !has(s -> s.is(Items.HAY_BLOCK)).isEmpty() && hurts * 0.2 < h.body.getHealth() - 2) add(all, weights, Save.HAY, 3);
		if (good && !has(s -> s.is(Items.LADDER)).isEmpty() && wall(to) != null) add(all, weights, Save.LADDER, 4);
		if (good && !has(Tricks::boat).isEmpty() && level().noCollision(new AABB(to.getX() - 0.2, to.getY() + 0.01, to.getZ() - 0.2, to.getX() + 1.2, to.getY() + 0.6, to.getZ() + 1.2))) add(all, weights, Save.BOAT, 3);
		if (good && h.pearls > 0 && high > 9 && (all.isEmpty() || h.pearls > 2)) add(all, weights, Save.PEARL, all.isEmpty() ? 1 : 0.8);
		double sum = weights.stream().mapToDouble(d -> d).sum(), at = h.random.nextDouble() * sum;
		for (int i = 0; i < all.size(); i++) if ((at -= weights.get(i)) <= 0) return all.get(i);
		return all.isEmpty() ? null : all.getLast();
	}

	/** Twice the same is boring. */
	private void add(List<Save> all, List<Double> weights, Save what, double weight) {
		all.add(what);
		weights.add(what == before ? weight * 0.4 : weight);
	}

	/** @return true when he does it with something else than water */
	boolean clutch(BlockPos to, double high, double down, boolean water, boolean late) {
		if (!on()) return false;
		if (thrown != null) {
			if (thrown.isAlive()) {
				h.look(Vec3.atBottomCenterOf(to));
				return true;
			}
			return false;
		}
		if (time() - leftAt < 14 && left != null || boat != null && time() - boated < 6) return true;
		if (save == null || save == Save.WATER && !water) save = pick(to, high, water);
		if (save == null || save == Save.WATER) return false;
		if (before != save) before = save;
		h.quick = h.brave = true;
		h.doing = "clutch " + save.name().toLowerCase(java.util.Locale.ROOT);
		double next = (down - 0.08) * 0.98;
		Vec3 middle = Vec3.atBottomCenterOf(to);
		if (h.body.position().subtract(middle).horizontalDistance() > 0.2 && high > 1) h.dir = middle.subtract(h.body.position());
		h.look(high > 14 ? middle : new Vec3(h.body.getX(), to.getY() - 1, h.body.getZ()));
		switch (save) {
			case SLIME, HAY -> {
				var item = save == Save.SLIME ? Items.SLIME_BLOCK : Items.HAY_BLOCK;
				h.hold(new ItemStack(item));
				if (late) {
					// The finger was too slow.
					if (high + next <= 0.3) h.swing();
				} else if (high <= 2.9 && h.body.getXRot() > 55 || high + next < 1.15) {
					if (high < 1.01 || !level().getBlockState(to).canBeReplaced()) {
						save = null;
						return true;
					}
					h.place(to, Block.byItem(item).defaultBlockState());
					h.used(item, 1);
					keep(to);
				}
			}
			case LADDER -> {
				h.hold(new ItemStack(Items.LADDER));
				Direction side = wall(to);
				if (side == null) {
					save = null;
					return true;
				}
				h.look(Vec3.atCenterOf(high > 4 ? to : h.body.blockPosition()).add(side.getUnitVec3().scale(0.45)).add(0, high > 4 ? 0 : -0.6, 0));
				if (late) {
					if (high + next <= 0.3) h.swing();
				} else if (high <= 2.3 || high + next <= 0.4) {
					BlockPos in = h.body.blockPosition();
					if (in.getY() < to.getY()) in = to;
					if (!holds(in, side) || !level().getBlockState(in).canBeReplaced()) {
						if (high + next <= 0.4) save = null;
						return true;
					}
					h.place(in, Blocks.LADDER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, side.getOpposite()));
					h.used(Items.LADDER, 1);
					keep(in);
				}
			}
			case BOAT -> {
				ItemStack item = has(Tricks::boat);
				if (item.isEmpty() && boat == null) {
					save = null;
					return true;
				}
				if (boat == null) h.hold(item);
				if (late) {
					if (high + next <= 0.9) h.swing();
				} else if (boat == null && (high <= 2.9 || high + next * 2 <= 0.7)) {
					boat = launch(item, Vec3.atBottomCenterOf(to));
					if (boat != null && high + next * 2 <= 0.7) board();
				} else if (boat != null && !h.body.isPassenger()) board();
			}
			case PEARL -> {
				h.hold(new ItemStack(Items.ENDER_PEARL));
				if (late && high > 7) return true;
				if (high < 17 && (h.body.getXRot() > 62 || high < 9)) {
					Vec3 aim = middle.subtract(h.body.getEyePosition()).normalize();
					h.pearls--;
					h.used(Items.ENDER_PEARL, 1);
					h.swing();
					thrown = new ThrownEnderpearl(level(), h.body, new ItemStack(Items.ENDER_PEARL));
					Projectile.spawnProjectileUsingShoot(thrown, level(), new ItemStack(Items.ENDER_PEARL), aim.x, aim.y, aim.z, (float) (1.5 - down), 0.4F);
					h.noise(h.body.blockPosition(), SoundEvents.ENDER_PEARL_THROW, 0.6F, 0.5F);
					threw = time();
				}
			}
			default -> {
			}
		}
		return true;
	}

	private int time() {
		return h.time;
	}

	private void keep(BlockPos pos) {
		left = pos.immutable();
		leftAt = time();
	}

	private boolean holds(BlockPos in, Direction side) {
		BlockPos on = in.relative(side);
		return level().getBlockState(on).isFaceSturdy(level(), on, side.getOpposite());
	}

	private Direction wall(BlockPos to) {
		for (Direction d : Direction.Plane.HORIZONTAL) if (holds(to, d) && holds(to.above(), d)) return d;
		for (Direction d : Direction.Plane.HORIZONTAL) if (holds(to, d)) return d;
		return null;
	}

	private AbstractBoat launch(ItemStack item, Vec3 at) {
		var type = BuiltInRegistries.ENTITY_TYPE.getValue(BuiltInRegistries.ITEM.getKey(item.getItem()));
		if (!(type.create(level(), EntitySpawnReason.EVENT) instanceof AbstractBoat b)) return null;
		b.setPos(at);
		b.setYRot(h.body.getYRot());
		level().addFreshEntity(b);
		h.swing();
		h.used(item.getItem(), 1);
		boated = time();
		return b;
	}

	private void board() {
		h.body.startRiding(boat, true, true);
		h.body.resetFallDistance();
		boated = time();
	}

	/** Nothing at all under him, not even far down: the only thing left is a pearl back to where there is ground. */
	boolean rescue() {
		if (!on() || h.skill < 0 || h.pearls <= 0 || h.body.fallDistance < 2.5 || thrown != null || time() - threw < 50) return false;
		BlockPos me = h.body.blockPosition();
		for (int y = me.getY(); y > level().getMinY(); y--) if (!level().getBlockState(me.atY(y)).isAir()) return false;
		BlockPos best = null;
		double least = 1e9;
		for (int x = -22; x <= 22; x++) for (int z = -22; z <= 22; z++) {
			double flat = Math.sqrt(x * x + z * z);
			if (flat > 22 || flat >= least) continue;
			for (int y = 9; y >= -14; y--) {
				BlockPos p = me.offset(x, y, z);
				if (!h.floor(p) || !h.empty(p.above()) || !h.empty(p.above(2))) continue;
				double d = flat + Math.max(0, y) * 1.2;
				if (d < least) {
					least = d;
					best = p.above();
				}
				break;
			}
		}
		if (best == null) return false;
		h.doing = "clutch void";
		h.quick = true;
		Vec3 aim = arc(h.body.getEyePosition(), Vec3.atBottomCenterOf(best).add(0, 0.3, 0), 1.5, 0.03, 0.99);
		if (aim == null) return false;
		h.look(h.body.getEyePosition().add(aim.scale(6)));
		h.hold(new ItemStack(Items.ENDER_PEARL));
		if (h.body.getLookAngle().dot(aim) < 0.93) return true;
		h.pearls--;
		h.used(Items.ENDER_PEARL, 1);
		h.swing();
		thrown = new ThrownEnderpearl(level(), h.body, new ItemStack(Items.ENDER_PEARL));
		Projectile.spawnProjectileUsingShoot(thrown, level(), new ItemStack(Items.ENDER_PEARL), aim.x, aim.y, aim.z, 1.5F, (float) h.clumsy);
		h.noise(me, SoundEvents.ENDER_PEARL_THROW, 0.6F, 0.5F);
		threw = time();
		return true;
	}

	/** Which way to throw something so that it comes down there, or null. */
	private static Vec3 arc(Vec3 from, Vec3 to, double speed, double gravity, double drag) {
		Vec3 d = to.subtract(from), flat = d.multiply(1, 0, 1);
		double far = flat.length(), least = 1.5;
		if (far < 0.01) return d.normalize();
		Vec3 on = flat.scale(1 / far), best = null;
		for (int pitch = -80; pitch <= 72; pitch += 2) {
			double vx = Math.cos(Math.toRadians(pitch)) * speed, vy = Math.sin(Math.toRadians(pitch)) * speed, x = 0, y = 0;
			for (int t = 0; t < 90 && x < far + 2; t++) {
				x += vx;
				y += vy;
				vx *= drag;
				vy = vy * drag - gravity;
				double miss = Math.hypot(x - far, y - d.y) + t * 0.008;
				if (miss >= least) continue;
				least = miss;
				best = on.scale(Math.cos(Math.toRadians(pitch))).add(0, Math.sin(Math.toRadians(pitch)), 0);
			}
		}
		return best;
	}

	/** Afterwards: out of the boat, and everything back into the pockets. @return true while he is at it */
	boolean tidy() {
		if (thrown != null && !thrown.isAlive()) {
			// A person pays for it.
			thrown = null;
			if (time() - threw < 60 && h.body.level() == level()) h.body.hurtServer(level(), h.body.damageSources().enderPearl(), 5);
		}
		if (boat != null && !sails) {
			if (!boat.isAlive()) boat = null;
			else if (time() - boated > 8 + (h.skill < 1 ? 7 : 0)) {
				if (h.body.isPassenger()) h.body.stopRiding();
				h.swing();
				boat.hurtServer(level(), h.body.damageSources().mobAttack(h.body), 100);
				h.purse.claim(boat.getBoundingBox().inflate(0.6));
				boat = null;
			} else {
				h.doing = "clutch boat";
				if (h.target != null) h.look(h.target.getEyePosition());
				return h.body.isPassenger();
			}
		}
		if (left == null) return false;
		BlockState s = level().getBlockState(left);
		boolean busy = h.target != null && h.target.distanceTo(h.body) < 3.4 && h.sees(h.target);
		if (!s.is(Blocks.SLIME_BLOCK) && !s.is(Blocks.HAY_BLOCK) && !s.is(Blocks.LADDER) || time() - leftAt > 170 || busy && time() - leftAt > 20 || Vec3.atCenterOf(left).distanceTo(h.body.getEyePosition()) > 4.4) {
			if (h.body.onGround() || time() - leftAt > 60) left = null;
			return false;
		}
		if (!h.body.onGround() || h.body.getDeltaMovement().y > 0.1) return false;
		h.quick = true;
		h.mine(left, s);
		h.doing = "scoop";
		if (level().getBlockState(left).isAir()) left = null;
		return true;
	}

	// ------------------------------------------------------------------ on the water

	private boolean sails;
	private int slow, trying, sailed = -999;
	private Vec3 wake = Vec3.ZERO;

	boolean sailing() {
		return boat != null;
	}

	/** After somebody by boat. The boat is already in the pocket and the water within reach, or he sits in it. @return false when there is nothing to sail on */
	boolean sail(LivingEntity foe, Vec3 to, BlockPos water) {
		if (!on()) return false;
		if (boat != null && !boat.isAlive()) {
			boat = null;
			sails = false;
		}
		if (boat == null) {
			ItemStack item = has(Tricks::boat);
			if (item.isEmpty() || water == null || time() - sailed < 60) return false;
			h.doing = "sail";
			h.hold(item);
			h.look(Vec3.atCenterOf(water).add(0, 0.4, 0));
			h.quick = true;
			h.jump = h.body.isInWater();
			if (++trying < 16 && h.body.getLookAngle().dot(Vec3.atCenterOf(water).subtract(h.body.getEyePosition()).normalize()) < 0.9) return true;
			trying = 0;
			boat = launch(item, new Vec3(water.getX() + 0.5, water.getY() + 0.9, water.getZ() + 0.5));
			if (boat == null) return false;
			sails = true;
			slow = 0;
			Vec3 d = to.subtract(boat.position());
			boat.setYRot(h.yaw(d));
			return true;
		}
		h.doing = "sail";
		if (!h.body.isPassenger()) {
			h.look(boat.position().add(0, 0.4, 0));
			if (time() - boated < 6) return true;
			if (boat.distanceTo(h.body) > 5) {
				boat = null;
				sails = false;
				return false;
			}
			board();
			return true;
		}
		Vec3 d = to.subtract(boat.position());
		double far = foe == null ? 99 : foe.distanceTo(h.body);
		float off = Mth.wrapDegrees(h.yaw(d) - boat.getYRot());
		boat.setYRot(boat.getYRot() + Math.clamp(off * 0.25F, -4, 4));
		boolean pull = Math.abs(off) < 70 && d.horizontalDistance() > 1.5;
		if (pull) {
			float yaw = boat.getYRot() * Mth.DEG_TO_RAD;
			boat.setDeltaMovement(boat.getDeltaMovement().add(-Mth.sin(yaw) * 0.04, 0, Mth.cos(yaw) * 0.04));
		}
		boat.setPaddleState(pull || off < 0, pull || off > 0);
		h.quick = far < 6;
		if (foe != null && far < 30) h.look(h.aim(foe));
		else h.look(h.body.getEyePosition().add(d.multiply(1, 0, 1).normalize().scale(6)).add(0, -0.4, 0));
		h.hold(far < 8 ? h.weapon : has(s -> s.is(Items.COMPASS)));
		if (foe != null && far < 3.6 && h.ready() > 0.95 && h.sees(foe)) {
			// The boat first. Without it the other one is slow.
			if (foe.getVehicle() instanceof AbstractBoat b && b.isAlive() && b != boat) {
				h.swing();
				h.lastHit = time();
				b.hurtServer(level(), h.body.damageSources().mobAttack(h.body), (float) (1 + Human.damage(h.weapon)));
			} else if (h.points(foe, 3.2)) h.hit(foe, false, h.weapon);
		}
		slow = boat.position().distanceTo(wake) < 0.05 ? slow + 1 : Math.max(0, slow - 1);
		wake = boat.position();
		boolean ashore = foe != null && !foe.isPassenger() && !foe.isInWater() && far < 9 || slow > 30;
		if (ashore) land();
		return true;
	}

	/** Out of it, and the boat comes along. */
	void land() {
		if (boat == null) return;
		sailed = time();
		sails = false;
		slow = 0;
		// The rest happens by itself.
		boated = time() - 40;
	}

	// ------------------------------------------------------------------ tricks on the other one

	private int cast = -1, reeled = -999, hooked;
	private Vec3 bob = Vec3.ZERO, bobV = Vec3.ZERO;
	private Display.BlockDisplay line, floats;
	private LivingEntity caught;
	private int bomb = -1, bombed = -999, step;
	private BlockPos foot, guard;
	private Direction side;
	private int charge = -1, charged = -999;
	private boolean air;
	/** When the tip hit somebody last. */
	int stabbed = -999;
	private int guess, guessed = -999;
	private Vec3 lands;
	private java.util.UUID pearl;

	boolean bombing() {
		return bomb >= 0;
	}

	void quit() {
		reel();
		if (boat != null && boat.isAlive() && h.body.getVehicle() == boat) h.body.stopRiding();
		boat = null;
	}

	/** @return true when he is doing one of them */
	boolean act(LivingEntity foe, double far, boolean sees) {
		if (!on() || foe != h.target) {
			reel();
			return false;
		}
		if (bomb >= 0) return bomb(foe, far);
		if (cast >= 0) return fish(foe, far);
		if (charge >= 0) return lance(foe, far);
		if (follow(foe, far)) return true;
		if (h.body.isPassenger() || h.body.isInWater()) return false;
		if (starts(foe, far, sees)) return bomb(foe, far);
		if (couches(foe, far, sees)) return lance(foe, far);
		if (casts(foe, far, sees)) return fish(foe, far);
		return false;
	}

	/** Somebody has thrown a pearl. He works out where it comes down and is there. */
	private boolean follow(LivingEntity foe, double far) {
		if (h.skill < 0) return false;
		if (time() % 2 == 0) for (var p : level().getEntitiesOfClass(ThrownEnderpearl.class, foe.getBoundingBox().inflate(48), p -> p.getOwner() == foe)) {
			if (p.getUUID().equals(pearl)) break;
			pearl = p.getUUID();
			if (!chance(0, 0.6, 0.9, 1) || !h.body.hasLineOfSight(p) && far > 12) break;
			Vec3 at = p.position(), v = p.getDeltaMovement();
			lands = null;
			for (int t = 0; t < 120 && lands == null; t++) {
				Vec3 to = at.add(v);
				var hit = level().clip(new ClipContext(at, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, h.body));
				if (hit.getType() != HitResult.Type.MISS) lands = hit.getLocation();
				at = to;
				v = v.scale(0.99).add(0, -0.03, 0);
			}
			if (lands == null) break;
			// Nobody hits the exact spot in his head.
			double off = new double[]{3, 2, 0.8, 0.2}[grade()];
			lands = lands.add(h.random.nextGaussian() * off, 0, h.random.nextGaussian() * off);
			guessed = time();
			guess = 0;
			break;
		}
		if (lands == null) return false;
		if (time() - guessed > 90 || lands.distanceTo(h.body.position()) < 1.8 || foe.position().distanceTo(lands) < 6 && time() - guessed > 8 || h.pearlOut()) {
			lands = null;
			return false;
		}
		double way = lands.distanceTo(h.body.position());
		if (guess++ == 3 && h.pearls > 0 && way > 13 && way < 50 && h.body.onGround() && chance(0, 0.4, 0.8, 1)) {
			h.pearl(lands);
			lands = null;
			return true;
		}
		h.travel(lands, 1);
		h.doing = "read";
		return true;
	}

	// ---- a rod

	private boolean casts(LivingEntity foe, double far, boolean sees) {
		if (h.skill < 0 || !sees || time() < reeled || far < 3.7 || far > 13 || has(s -> s.is(Items.FISHING_ROD)).isEmpty() || !h.body.onGround() || foe.isInWater()) return false;
		boolean edge = foe.getY() - h.body.getY() > 2.5 || !h.safe(foe.position().add(h.body.position().subtract(foe.position()).multiply(1, 0, 1).normalize().scale(1.6)));
		if (h.random.nextInt(edge ? 6 : h.skill > 1 ? 8 : h.skill > 0 ? 14 : 35) != 0) return false;
		if (aimRod(foe) == null) {
			reeled = time() + 10;
			return false;
		}
		cast = 0;
		hooked = 0;
		caught = null;
		h.stopMining();
		h.path = List.of();
		return true;
	}

	private Vec3 aimRod(LivingEntity foe) {
		double wait = foe.distanceTo(h.body) / 1.2;
		Vec3 to = foe.getBoundingBox().getCenter().add(foe.getKnownMovement().multiply(1, 0, 1).scale(wait * (h.skill > 0 ? 1 : 0.6)));
		return arc(h.body.getEyePosition(), to, 1.5, 0.03, 0.94);
	}

	private boolean fish(LivingEntity foe, double far) {
		ItemStack rod = has(s -> s.is(Items.FISHING_ROD));
		if (rod.isEmpty() || !foe.isAlive() || foe.level() != level() || cast > 40) {
			reel();
			return false;
		}
		h.doing = "rod";
		h.hold(rod);
		h.quick = true;
		if (caught == null || hooked < 3) {
			// Goes on moving while the hook is in the air.
			Vec3 to = foe.position().subtract(h.body.position()).multiply(1, 0, 1);
			if (far > 4 && to.length() > 1 && h.safe(h.body.position().add(to.normalize()))) h.dir = to;
		}
		Vec3 aim = caught == null && cast < 5 ? aimRod(foe) : null;
		h.look(aim == null ? h.aim(foe) : h.body.getEyePosition().add(aim.scale(5)));
		if (line == null) {
			cast++;
			if (cast < 3 || aim == null || h.body.getLookAngle().dot(aim) < 0.985 && cast < 9) {
				if (cast > 12) reel();
				return true;
			}
			bob = hand();
			Vec3 shake = new Vec3(h.random.nextGaussian(), h.random.nextGaussian(), h.random.nextGaussian()).scale(0.05 * h.clumsy);
			bobV = aim.scale(1.5).add(shake);
			line = thread(Blocks.IRON_BLOCK.defaultBlockState());
			floats = thread(Blocks.REDSTONE_BLOCK.defaultBlockState());
			h.swing();
			h.noise(h.body.blockPosition(), SoundEvents.FISHING_BOBBER_THROW, 0.6F, 0.8F);
			cast = 10;
		}
		cast++;
		if (caught != null) {
			bob = caught.position().add(0, caught.getBbHeight() * 0.6, 0);
			if (++hooked >= (h.skill > 0 ? 3 : 6)) {
				// And now pulls.
				Vec3 pull = h.body.position().subtract(caught.position()).scale(0.1);
				caught.setDeltaMovement(caught.getDeltaMovement().add(pull.x, pull.y + (caught.onGround() ? 0.12 : 0), pull.z));
				caught.syncVelocity = true;
				caught.setLastHurtByMob(h.body);
				h.swing();
				h.purse.wear(rod, 5);
				h.noise(h.body.blockPosition(), SoundEvents.FISHING_BOBBER_RETRIEVE, 0.8F, 1);
				reel();
				// Right behind it comes the blow.
				h.opener();
				return true;
			}
		} else {
			Vec3 to = bob.add(bobV);
			var wall = level().clip(new ClipContext(bob, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, h.body));
			var box = foe.getBoundingBox().inflate(0.3);
			if (box.contains(to) || box.clip(bob, to).isPresent()) {
				caught = foe;
				h.noise(foe.blockPosition(), SoundEvents.FISHING_BOBBER_SPLASH, 0.25F, 1.6F);
			} else if (wall.getType() != HitResult.Type.MISS || bob.distanceTo(h.body.position()) > 16) {
				reel();
				return false;
			}
			bob = to;
			bobV = bobV.scale(0.94).add(0, -0.03, 0);
		}
		draw();
		return true;
	}

	private Vec3 hand() {
		float yaw = h.body.getYHeadRot() * Mth.DEG_TO_RAD;
		Vec3 front = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), right = new Vec3(-front.z, 0, front.x);
		return h.body.position().add(front.scale(0.85)).add(right.scale(0.35)).add(0, h.body.isShiftKeyDown() ? 1.35 : 1.65, 0);
	}

	private Display.BlockDisplay thread(BlockState state) {
		var d = EntityTypes.BLOCK_DISPLAY.create(level(), EntitySpawnReason.EVENT);
		d.setPos(hand());
		d.setBlockState(state);
		d.setPosRotInterpolationDuration(1);
		d.setTransformationInterpolationDuration(1);
		d.setViewRange(2);
		d.addTag(Run.TAG);
		Run.guard(d);
		level().addFreshEntity(d);
		return d;
	}

	/** The line from the tip of the rod to the hook, a little slack, and the hook itself. */
	private void draw() {
		Vec3 from = hand(), way = bob.subtract(from);
		float far = (float) Math.max(0.05, way.length()), thin = 0.02F;
		Quaternionf turn = new Quaternionf().rotationTo(new Vector3f(0, 0, 1), way.scale(1 / far).toVector3f());
		line.setPos(from);
		line.setTransformationInterpolationDelay(0);
		line.setTransformation(new Transformation(new Vector3f(-thin / 2, -thin / 2, 0).rotate(turn), turn, new Vector3f(thin, thin, far), new Quaternionf()));
		floats.setPos(bob);
		floats.setTransformation(new Transformation(new Vector3f(-0.07F), new Quaternionf(), new Vector3f(0.14F), new Quaternionf()));
	}

	private void reel() {
		if (line != null) line.discard();
		if (floats != null) floats.discard();
		line = floats = null;
		caught = null;
		if (cast >= 0) reeled = time() + (h.skill > 1 ? 45 : h.skill > 0 ? 80 : 140) + h.random.nextInt(80);
		cast = -1;
	}

	// ---- a spear

	private static boolean drops(LivingEntity foe) {
		return !foe.onGround() && foe.getKnownMovement().y < -0.06 && !foe.isInWater() && !foe.isFallFlying() && !foe.onClimbable();
	}

	private boolean couches(LivingEntity foe, double far, boolean sees) {
		if (time() < charged || has(Tricks::spear).isEmpty() || !sees) return false;
		double up = foe.getY() - h.body.getY(), flat = foe.position().subtract(h.body.position()).horizontalDistance();
		if (h.skill >= 0 && drops(foe) && up > 3 && flat < 11) {
			// Somebody comes down from above. The tip waits for him.
			air = true;
			charge = 0;
			return true;
		}
		if (far < 7 || far > 17 || Math.abs(up) > 1.2 || !h.body.onGround() || h.body.getHealth() < 7 || h.random.nextInt(h.skill > 0 ? 12 : 45) != 0 || !h.straight(foe.position())) return false;
		air = false;
		charge = 0;
		return true;
	}

	private boolean lance(LivingEntity foe, double far) {
		ItemStack spear = has(Tricks::spear);
		double up = foe.getY() - h.body.getY();
		Vec3 to = foe.position().subtract(h.body.position()).multiply(1, 0, 1);
		boolean over = air ? foe.onGround() || foe.isInWater() || up < -1.5 : far < 1.3 || charge > 60 || far > 20 || Math.abs(up) > 2.5 || !h.sees(foe);
		if (spear.isEmpty() || over || charge > 90 || !h.sees(foe)) {
			if (h.body.isUsingItem()) h.body.stopUsingItem();
			charge = -1;
			charged = time() + (air ? 10 : 140 + h.random.nextInt(160));
			h.opener();
			return false;
		}
		h.doing = air ? "skewer" : "lance";
		h.hold(spear);
		h.quick = true;
		if (charge++ == 0 && h.body.isUsingItem()) h.body.stopUsingItem();
		if (!h.body.isUsingItem()) h.body.startUsingItem(InteractionHand.MAIN_HAND);
		// Low gets the legs, high gets the head. Everybody aims for the middle.
		double y = foe.getY() + foe.getBbHeight() * 0.5;
		h.look(new Vec3(foe.getX(), y, foe.getZ()).add(foe.getKnownMovement().scale(h.skill > 0 ? 1 : 0.3)));
		if (air) {
			Vec3 under = to.add(foe.getKnownMovement().multiply(1, 0, 1).scale(4));
			if (under.length() > 0.4 && h.safe(h.body.position().add(under.normalize()))) h.dir = under;
			h.sprint = under.length() > 3;
		} else {
			if (!h.safe(h.body.position().add(to.normalize().scale(1.5)))) {
				charge = 999;
				return true;
			}
			h.dir = to;
			h.ahead = true;
			h.sprint = true;
			h.jump = far > 5 && h.body.onGround() && charge > 6;
		}
		return true;
	}

	/** Comes down on somebody with the tip first. @return true while there is still time for it */
	boolean dive(double high) {
		LivingEntity foe = h.target;
		ItemStack spear = has(Tricks::spear);
		if (h.skill < 0 || foe == null || spear.isEmpty() || foe.level() != level()) return false;
		double under = h.body.getY() - foe.getY(), flat = foe.position().subtract(h.body.position()).horizontalDistance();
		double down = h.body.getDeltaMovement().y;
		if (high + down < 1.5 || stabbed > time() - 20 || under < 1.5 || flat > 3.5 + under * 0.25 || !h.sees(foe)) {
			if (h.body.isUsingItem() && spear(h.body.getUseItem())) h.body.stopUsingItem();
			return false;
		}
		h.doing = "dive";
		h.hold(spear);
		h.quick = h.brave = true;
		if (!h.body.isUsingItem()) h.body.startUsingItem(InteractionHand.MAIN_HAND);
		h.look(foe.getBoundingBox().getCenter());
		h.dir = foe.position().subtract(h.body.position()).multiply(1, 0, 1);
		if (h.dir.length() < 0.3) h.dir = null;
		return true;
	}

	// ---- a bed where one should not sleep

	private boolean starts(LivingEntity foe, double far, boolean sees) {
		if (h.skill < 0 || level().dimension() == Level.OVERWORLD || !sees || time() < bombed || far > 4.6 || far < 1.6 || !h.body.onGround() || h.body.getHealth() < (h.skill > 0 ? 8 : 6) || has(s -> s.is(ItemTags.BEDS)).isEmpty() || Math.abs(foe.getY() - h.body.getY()) > 1.6) return false;
		if (foot != null && level().getBlockState(foot).is(net.minecraft.tags.BlockTags.BEDS) && Vec3.atCenterOf(foot).distanceTo(h.body.getEyePosition()) < 4.6) {
			// There is still one lying there.
			if (Vec3.atCenterOf(foot).distanceTo(foe.position()) > 4) return false;
			bomb = 0;
			step = 2;
			return true;
		}
		if (h.random.nextInt(h.skill > 0 ? 6 : 18) != 0) return false;
		if (!spot(foe)) {
			bombed = time() + 8;
			return false;
		}
		bomb = step = 0;
		h.stopMining();
		h.path = List.of();
		if (h.body.isUsingItem()) h.body.stopUsingItem();
		h.block = 0;
		return true;
	}

	/** Two free places right next to the other one, as far from himself as his arm reaches, and one for the stone in between. */
	private boolean spot(LivingEntity foe) {
		foot = guard = null;
		double most = 0;
		BlockPos at = foe.blockPosition(), me = h.body.blockPosition();
		Vec3 eye = h.body.getEyePosition();
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-2, -1, -2), at.offset(2, 1, 2))) for (Direction d : Direction.Plane.HORIZONTAL) {
			BlockPos head = p.relative(d);
			if (!free(p) || !free(head) || !h.floor(p.below())) continue;
			double near = Vec3.atCenterOf(p).distanceTo(eye), hurts = Vec3.atCenterOf(head).distanceTo(foe.position().add(0, 0.5, 0)), self = Vec3.atCenterOf(head).distanceTo(h.body.position().add(0, 0.5, 0));
			if (near > 4.4 || hurts > 2.4 || self < 2.2) continue;
			var hit = level().clip(new ClipContext(eye, Vec3.atCenterOf(p), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, h.body));
			if (hit.getType() != HitResult.Type.MISS) continue;
			if (10 + self * 1.2 - hurts <= most) continue;
			// With a stone in between he is still alive afterwards.
			Vec3 to = Vec3.atCenterOf(p).subtract(h.body.position()).multiply(1, 0, 1);
			BlockPos in = me.relative(Direction.getApproximateNearest(to.x, 0, to.z));
			if (h.blocks <= 0 || in.equals(p) || in.equals(head) || !free(in) || new AABB(in).intersects(h.body.getBoundingBox())) in = null;
			if (pain(Vec3.atCenterOf(head), in) > h.body.getHealth() - (h.skill > 0 ? 8 : 6)) continue;
			most = 10 + self * 1.2 - hurts;
			foot = p.immutable();
			side = d;
			guard = in;
		}
		return foot != null;
	}

	/** A bed he has put there himself. It only goes off when he wants it to. */
	boolean mine(BlockPos p) {
		return foot != null && (p.equals(foot) || p.equals(foot.relative(side)));
	}

	/** What it would cost him if something that big went off there. */
	private double pain(Vec3 at) {
		return pain(at, null);
	}

	private double pain(Vec3 at, BlockPos stone) {
		// The bed itself is gone by then and protects nobody.
		AABB b = h.body.getBoundingBox();
		int seen = 0, all = 0;
		for (int x = 0; x < 3; x++) for (int y = 0; y < 5; y++) for (int z = 0; z < 3; z++) {
			Vec3 to = new Vec3(Mth.lerp(x / 2.0, b.minX, b.maxX), Mth.lerp(y / 4.0, b.minY, b.maxY), Mth.lerp(z / 2.0, b.minZ, b.maxZ)), from = at, way = to.subtract(at).normalize();
			all++;
			if (stone != null && new AABB(stone).clip(at, to).isPresent()) continue;
			for (int i = 0; i < 4; i++) {
				var in = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, h.body));
				if (in.getType() == HitResult.Type.MISS) {
					seen++;
					break;
				}
				if (!level().getBlockState(in.getBlockPos()).is(net.minecraft.tags.BlockTags.BEDS)) break;
				from = in.getLocation().add(way.scale(0.3));
			}
		}
		double hit = (1 - at.distanceTo(h.body.position()) / 10) * seen / all;
		if (hit <= 0) return 0;
		// Armour helps very little against something that big.
		float raw = (float) ((hit * hit + hit) / 2 * 70 + 1);
		return net.minecraft.world.damagesource.CombatRules.getDamageAfterAbsorb(h.body, raw, level().damageSources().badRespawnPointExplosion(at), h.body.getArmorValue(), (float) h.body.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS));
	}

	private boolean free(BlockPos p) {
		return level().getBlockState(p).canBeReplaced() && level().getFluidState(p).isEmpty() && level().getEntitiesOfClass(LivingEntity.class, new AABB(p), LivingEntity::isAlive).isEmpty();
	}

	private boolean bomb(LivingEntity foe, double far) {
		int pace = h.skill > 1 ? 3 : h.skill > 0 ? 5 : 9;
		BlockPos head = foot.relative(side);
		ItemStack bed = has(s -> s.is(ItemTags.BEDS));
		boolean lies = level().getBlockState(foot).is(net.minecraft.tags.BlockTags.BEDS);
		if (bed.isEmpty() && !lies || ++bomb > 70 || !lies && Vec3.atCenterOf(foot).distanceTo(foe.position()) > 4.5 || Vec3.atCenterOf(foot).distanceTo(h.body.getEyePosition()) > 5) {
			bomb = -1;
			bombed = time() + 30;
			return false;
		}
		h.doing = "bomb";
		h.quick = true;
		h.sneak = false;
		if (step == 0) {
			// The stone comes first. Without it he goes up as well.
			if (guard == null || !level().getBlockState(guard).canBeReplaced()) {
				step = 1;
				bomb = 0;
			} else {
				h.hold(new ItemStack(h.material.getBlock()));
				h.look(Vec3.atCenterOf(guard).add(0, -0.3, 0));
				if (bomb < pace) return true;
				h.put(guard);
				step = 1;
				bomb = 0;
				return true;
			}
		}
		if (step == 1) {
			h.hold(bed);
			h.look(Vec3.atCenterOf(foot).add(0, -0.2, 0));
			if (bomb < pace) return true;
			if (!free(foot) || !free(head)) {
				// He has moved. Another place, or never mind.
				if (!spot(foe)) {
					bomb = -1;
					bombed = time() + 20;
					return false;
				}
				guard = null;
				return true;
			}
			BlockState s = Block.byItem(bed.getItem()).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, side);
			level().setBlock(foot, s.setValue(BlockStateProperties.BED_PART, BedPart.FOOT), 18);
			h.place(head, s.setValue(BlockStateProperties.BED_PART, BedPart.HEAD));
			h.used(bed.getItem(), 1);
			step = 2;
			bomb = 0;
			return true;
		}
		h.look(Vec3.atCenterOf(foot));
		if (bomb > pace && bomb < pace + 26 && lies && pain(Vec3.atCenterOf(head)) > h.body.getHealth() - (h.skill > 0 ? 7 : 5)) {
			// Not while he would go up with it. One step further back, or down behind the stone.
			Vec3 off = h.body.position().subtract(Vec3.atCenterOf(head)).multiply(1, 0, 1).normalize();
			if (Vec3.atCenterOf(foot).distanceTo(h.body.getEyePosition()) < 4.6 && h.safe(h.body.position().add(off))) h.dir = off;
			h.sneak = Vec3.atCenterOf(foot).distanceTo(h.body.getEyePosition()) > 4.2;
			return true;
		}
		// Backs off as far as his arm still reaches.
		Vec3 away = h.body.position().subtract(Vec3.atCenterOf(foot)).multiply(1, 0, 1);
		if (away.length() < 3.4 && h.safe(h.body.position().add(away.normalize()))) h.dir = away;
		if (bomb < pace + 1) return true;
		bomb = -1;
		bombed = time() + (h.skill > 1 ? 12 : h.skill > 0 ? 25 : 60);
		if (!lies || pain(Vec3.atCenterOf(head)) > h.body.getHealth() - 3) return false;
		h.swing();
		Vec3 at = Vec3.atCenterOf(head);
		level().removeBlock(foot, false);
		level().removeBlock(head, false);
		if (foe.distanceToSqr(at) < 64) foe.setLastHurtByMob(h.body);
		level().explode(null, level().damageSources().badRespawnPointExplosion(at), null, at, 5, true, Level.ExplosionInteraction.BLOCK);
		return true;
	}
}
