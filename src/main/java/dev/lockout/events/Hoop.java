package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A hoop around the hips that only stays up as long as they swing: left, right, left, right. The faster it goes the wider it gets, and
 * whatever it meets flies away. As with a real one the body touches the inside, so it reaches far out on the other side.
 */
public final class Hoop extends Run {
	/** Half the width of the hips, and how high they are, for somebody of normal size. */
	public static final double WAIST = 0.24, HIGH = 0.95;
	/** Ticks a thrown hoop flies out and comes back. */
	public static final int OUT = 11, HOME = 9;
	public static final double FAR = 10;
	private static final double START = 0.5, FULL = 0.9;

	private static final class Ring {
		double pace = START;
		int side, since, burst = -1000;
		boolean down, dropped;
		final Map<Integer, Integer> hits = new HashMap<>();
	}

	private final Map<UUID, Ring> rings = new HashMap<>();

	/** Radius of the hoop itself. */
	public static double radius(double pace) {
		return 0.55 + 1.1 * Math.clamp(pace, 0, 1);
	}

	/** So far from the middle of the body it still hits something. */
	public static double reach(double pace) {
		return radius(pace) * 2 - WAIST;
	}

	/** Ticks for once around the body. */
	public static double period(double pace) {
		return 19 - 10 * Math.clamp(pace, 0, 1);
	}

	/** How far a thrown one has come, after so many ticks. */
	public static double thrown(double age) {
		if (age <= OUT) {
			double u = 1 - age / OUT;
			return reach(1) + (FAR - reach(1)) * (1 - u * u);
		}
		double t = Math.min(1, (age - OUT) / HOME);
		return FAR + (reach(0.45) - FAR) * t * t * (3 - 2 * t);
	}

	private static Vec3 waist(Entity e) {
		return e.position().add(0, HIGH * e.getBbHeight() / 1.8, 0);
	}

	@Override
	protected void join(ServerPlayer p) {
		rings.computeIfAbsent(p.getUUID(), id -> new Ring());
		tell(p);
	}

	@Override
	protected void leave(ServerPlayer p) {
		rings.remove(p.getUUID());
	}

	private void tell(ServerPlayer p) {
		Ring r = rings.get(p.getUUID());
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", p.getId());
		tag.putDouble("pace", r.pace);
		tag.putBoolean("down", r.down);
		showAll("hoop", tag);
	}

	@Override
	protected void tick(ServerPlayer p) {
		Ring r = rings.get(p.getUUID());
		if (r == null) return;
		boolean sneaked = sneaked(p);
		int age = time - r.burst;
		if (age <= OUT + HOME) {
			if (age <= OUT) wave(p, r, age);
			return;
		}
		if (r.down) {
			if (sneaked) {
				r.down = false;
				r.pace = START;
				r.since = time;
				sound(p, SoundEvents.ITEM_PICKUP, 0.8F, 0.8F);
				tell(p);
			}
			if (every(20)) tell(p);
			return;
		}
		swing(p, r);
		// Stays where it is while nobody can move.
		r.pace -= p.isPassenger() ? 0 : 0.0038 + 0.0042 * r.pace;
		if (r.pace <= 0) {
			r.pace = 0;
			r.down = r.dropped = true;
			sound(p, named("block.bamboo_wood.fall"), 1, 1.4F);
			tell(p);
			gauge(p, 0, 100);
			return;
		}
		if (sneaked && r.pace >= FULL) {
			r.burst = time;
			r.pace = 0.45;
			r.since = time + OUT + HOME;
			r.hits.clear();
			CompoundTag tag = new CompoundTag();
			tag.putInt("entity", p.getId());
			showAll("hoop_throw", tag);
			sound(p, SoundEvents.TRIDENT_RIPTIDE_1, 0.8F, 1.3F);
			sound(p, SoundEvents.PLAYER_ATTACK_SWEEP, 1, 0.6F);
			return;
		}
		sweep(p, r);
		if (every(2)) tell(p);
		if (every(4)) gauge(p, (int) Math.round(r.pace * 100), 100);
	}

	/** Every change of side in time gives it a push. Hammering on the keys does nothing. */
	private void swing(ServerPlayer p, Ring r) {
		Input in = p.getLastClientInput();
		int side = in.left() == in.right() ? 0 : in.left() ? -1 : 1;
		if (side == 0 || side == r.side) return;
		int gap = time - r.since;
		r.side = side;
		r.since = time;
		if (gap < 3) return;
		r.pace = Math.min(1, r.pace + (gap >= 5 && gap <= 13 ? 0.125 : 0.07));
	}

	private void sweep(ServerPlayer p, Ring r) {
		ServerLevel level = p.level();
		Vec3 middle = waist(p);
		double size = p.getBbHeight() / 1.8, far = reach(r.pace) * size;
		for (Entity e : level.getEntities(p, AABB.ofSize(middle, far * 2 + 1, 1.6 * size, far * 2 + 1))) {
			Vec3 way = e.getBoundingBox().getCenter().subtract(middle).multiply(1, 0, 1);
			if (way.length() > far + e.getBbWidth() / 2) continue;
			if (e instanceof Projectile shot) {
				if (r.pace > 0.3 && shot.getOwner() != p && shot.getDeltaMovement().lengthSqr() > 0.04 && shot.deflect(ProjectileDeflection.REVERSE, p, null, true, Vec3.ZERO)) {
					sound(shot, named("block.bamboo_wood.hit"), 1, 1.6F);
					bump(p, e, 0.6);
				}
				continue;
			}
			if (!(e instanceof LivingEntity victim) || !victim.isAlive() || r.hits.getOrDefault(e.getId(), -100) > time - Math.max(8, period(r.pace)) || !p.hasLineOfSight(e)) continue;
			// The hoop is as high as the hips. What crawls below it is not hit.
			if (e.getBoundingBox().maxY < middle.y - 0.5 * size) continue;
			r.hits.put(e.getId(), time);
			hit(p, victim, way, 2 + 5 * r.pace, 0.35 + 0.5 * r.pace, 0.22);
			r.pace = Math.max(0.05, r.pace - 0.025);
			bump(p, e, r.pace);
		}
		if (every(2)) for (int i = 0; i < 6; i++) {
			double a = random.nextDouble() * Math.PI * 2, d = Math.sqrt(random.nextDouble()) * far;
			mow(p, BlockPos.containing(middle.add(Math.cos(a) * d, random.nextInt(3) == 0 ? -0.8 * size : 0, Math.sin(a) * d)));
		}
	}

	private void hit(ServerPlayer p, LivingEntity victim, Vec3 way, double damage, double push, double up) {
		Vec3 out = way.lengthSqr() < 1e-4 ? p.getLookAngle().multiply(1, 0, 1).normalize() : way.normalize();
		// Along with the turn of the hoop, not only straight away.
		push(victim, out.scale(push).add(new Vec3(-out.z, 0, out.x).scale(push * 0.4)).add(0, up, 0));
		if (victim instanceof Player || victim instanceof AbstractVillager || victim instanceof TamableAnimal t && t.isTame()) return;
		victim.hurtServer(p.level(), p.damageSources().playerAttack(p), (float) (damage * power));
	}

	private void bump(ServerPlayer p, Entity e, double strong) {
		Vec3 middle = waist(p), way = e.getBoundingBox().getCenter().subtract(middle).multiply(1, 0, 1);
		CompoundTag tag = at(middle.add(way.normalize().scale(Math.max(0.2, way.length() - e.getBbWidth() / 2))));
		tag.putInt("entity", p.getId());
		tag.putDouble("strong", strong);
		showAll("hoop_hit", tag);
	}

	private void mow(ServerPlayer p, BlockPos pos) {
		BlockState state = p.level().getBlockState(pos);
		if (state.isAir() || !state.getFluidState().isEmpty()) return;
		if (state.is(BlockTags.LEAVES) || state.is(Blocks.COBWEB) || state.canBeReplaced()) {
			if (!state.is(Blocks.FIRE) && !state.is(Blocks.SOUL_FIRE)) p.level().destroyBlock(pos, true, p, 512);
		}
	}

	/** The hoop has been let go: a ring that gets wider and takes everything along. */
	private void wave(ServerPlayer p, Ring r, int age) {
		ServerLevel level = p.level();
		Vec3 middle = waist(p);
		double far = thrown(age), before = age == 0 ? 0 : thrown(age - 1);
		for (Mob m : mobs(level, middle, far + 2)) {
			Vec3 way = m.getBoundingBox().getCenter().subtract(middle).multiply(1, 0, 1);
			if (way.length() > far + m.getBbWidth() / 2 || r.hits.containsKey(m.getId()) || Math.abs(m.getY() + m.getBbHeight() / 2 - middle.y) > 1.2 + m.getBbHeight() / 2 || !p.hasLineOfSight(m)) continue;
			r.hits.put(m.getId(), time);
			hit(p, m, way, 11, 1.1, 0.45);
			bump(p, m, 1);
		}
		int parts = (int) (far * 5);
		for (int i = 0; i < parts; i++) {
			double a = Math.PI * 2 * i / parts, d = before + (far - before) * random.nextDouble();
			mow(p, BlockPos.containing(middle.add(Math.cos(a) * d, 0, Math.sin(a) * d)));
		}
	}

	@Override
	protected void fallen(LivingEntity victim) {
		if (victim instanceof ServerPlayer p) rings.remove(p.getUUID());
	}

	/** For those who never let it touch the ground. */
	@Override
	protected void stop() {
		Set<UUID> good = new HashSet<>();
		rings.forEach((id, r) -> {
			if (!r.dropped && time > 600) good.add(id);
		});
		each(p -> {
			if (good.contains(p.getUUID())) reward(p, 2);
		});
	}
}
