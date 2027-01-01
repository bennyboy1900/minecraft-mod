package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.stats.*;
import net.minecraft.tags.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.item.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.*;

import java.util.*;

/** Events that change how things move. */
final class PhysicsEvents {
	private PhysicsEvents() {
	}

	static List<EventDef> list() {
		Group g = new Group("physics");
		g.add("gravity_flip", "lodestone", "mixed", 7, 32, 1, "gravity camera ground", s -> s.grounded() && (s.outside() || s.underground()), GravityFlip::new);
		g.add("moon", "end_stone", "good", 3, 45, 1, "gravity", s -> true, Moon::new);
		g.add("jupiter", "netherite_block", "bad", 4, 30, 0.8, "gravity", s -> s.grounded(), Jupiter::new);
		g.add("ice_rink", "blue_ice", "mixed", 3, 40, 1, "ground", s -> s.grounded(), IceRink::new);
		g.add("wind_storm", "wind_charge", "bad", 5, 35, 1, "push weather", Scene::anyOutside, WindStorm::new);
		g.add("gravity_pulse", "heart_of_the_sea", "mixed", 4, 30, 1, "gravity push", s -> s.grounded() && s.room(5), GravityPulse::new);
		g.add("tilted_world", "compass", "mixed", 5, 30, 1, "push camera", s -> s.grounded() && !s.end(), TiltedWorld::new);
		g.add("recoil", "firework_rocket", "mixed", 3, 35, 1, "push swing", s -> !s.end(), Recoil::new);
		g.add("balloon", "string", "good", 3, 30, 1, "gravity", s -> s.outside() && s.grounded() && s.room(12), Balloon::new);
		g.add("slow_motion", "clock", "mixed", 2, 14, 0.9, "time", s -> true, () -> new TickRate(9));
		g.add("fast_forward", "sugar", "mixed", 3, 22, 0.9, "time", s -> true, () -> new TickRate(38));
		g.add("fast_forward_5x", "firework_rocket", "mixed", 3, 20, 0.7, "time", s -> true, () -> new TickRate(100));
		return g.list;
	}

	/** Up is down. Under the open sky an invisible ceiling catches everyone, so that the sky itself becomes a floor. */
	private static final class GravityFlip extends Run {
		private static final int CEILING = 22;
		private final Map<UUID, Integer> floor = new HashMap<>();

		@Override
		protected void warn(int left) {
			if (left % 4 != 0) return;
			each(p -> {
				for (int i = 0; i < 6; i++) {
					Vec3 at = p.position().add(random.nextGaussian() * 4, 0.1, random.nextGaussian() * 4);
					p.level().sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 0, 0, 1, 0, 0.12 + 0.2 * (1 - left / 140.0));
				}
				if (left % 20 == 0) sound(p, SoundEvents.BEACON_AMBIENT, 1, 0.6F + (140 - left) / 140F);
			});
		}

		@Override
		protected void join(ServerPlayer player) {
			floor.put(player.getUUID(), player.getBlockY());
			multiply(player, Attributes.GRAVITY, -0.7);
			player.fallDistance = 0;
			launch(player, new Vec3(0, 0.35, 0));
			particles(player.level(), ParticleTypes.GUST_EMITTER_SMALL, player.position(), 1, 0, 0);
			sound(player, SoundEvents.TRIDENT_RIPTIDE_2.value(), 0.8F, 0.6F);
		}

		@Override
		protected void tick(ServerPlayer player) {
			player.fallDistance = 0;
			ServerLevel level = player.level();
			int base = floor.getOrDefault(player.getUUID(), player.getBlockY());
			int ceiling = Math.min(base + CEILING, level.getMaxY() - 2);
			BlockPos head = new BlockPos(player.getBlockX(), ceiling, player.getBlockZ());
			boolean near = player.getY() > ceiling - 12;
			if (near && every(2)) {
				for (int x = -3; x <= 3; x++) {
					for (int z = -3; z <= 3; z++) {
						BlockPos pos = head.offset(x, 0, z);
						if (level.getBlockState(pos).isAir() || match.temp.contains(level, pos)) place(level, pos, Blocks.BARRIER.defaultBlockState(), 30);
					}
				}
			}
			if (player.getY() > ceiling - 3 && every(5)) particles(level, ParticleTypes.END_ROD, player.position().add(0, player.getBbHeight() + 0.05, 0), 5, 0.7, 0.01);
			if (left() == 60) sound(player, SoundEvents.BEACON_DEACTIVATE, 1, 1);
			// The last second already brakes the way back.
			softLanding(player, 200);
		}

		@Override
		protected void stop() {
			each(p -> {
				softLanding(p, 200);
				p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 50, 0, false, false));
			});
		}
	}

	private static final class Moon extends Run {
		@Override
		protected void join(ServerPlayer player) {
			multiply(player, Attributes.GRAVITY, 0.18);
			multiply(player, Attributes.JUMP_STRENGTH, 1.25);
			multiply(player, Attributes.MOVEMENT_SPEED, 1.15);
			multiply(player, Attributes.FALL_DAMAGE_MULTIPLIER, 0.1);
		}

		@Override
		protected void tick() {
			if (!every(20)) return;
			each(p -> mobs(p.level(), p.position(), 24).forEach(m -> change(m, Attributes.GRAVITY, 0.18)));
		}

		@Override
		protected void tick(ServerPlayer player) {
			if (player.onGround() && player.getKnownMovement().horizontalDistanceSqr() > 0.01 && every(3)) {
				particles(player.level(), ParticleTypes.WHITE_ASH, player.position(), 5, 0.3, 0.02);
				particles(player.level(), ParticleTypes.DUST_PLUME, player.position(), 1, 0.2, 0.02);
			}
		}

		@Override
		protected void stop() {
			each(p -> softLanding(p, 100));
		}
	}

	private static final class Jupiter extends Run {
		@Override
		protected void join(ServerPlayer player) {
			multiply(player, Attributes.GRAVITY, 3.2);
			multiply(player, Attributes.JUMP_STRENGTH, 0.92);
			multiply(player, Attributes.MOVEMENT_SPEED, 0.75);
			multiply(player, Attributes.SAFE_FALL_DISTANCE, 0.8);
			multiply(player, Attributes.KNOCKBACK_RESISTANCE, 1);
			add(player, Attributes.KNOCKBACK_RESISTANCE, 1);
			add(player, Attributes.STEP_HEIGHT, 0.5);
		}

		@Override
		protected float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
			return player.fallDistance > 0.4 ? amount * 2 : amount;
		}

		@Override
		protected void tick(ServerPlayer player) {
			boolean ground = player.onGround();
			if (ground && number(player) > 6) {
				BlockPos below = under(player);
				particles(player.level(), dust(player.level().getBlockState(below)), player.position(), 40, 0.9, 0.2);
				sound(player, SoundEvents.MACE_SMASH_GROUND, 0.6F, 0.7F);
				show(player, "shake", new CompoundTag());
				for (Mob mob : mobs(player.level(), player.position(), 3.5)) push(mob, new Vec3(0, 0.45, 0));
			}
			number(player, ground ? 0 : number(player) + 1);
		}
	}

	/** The ground around everybody is real ice, and what cannot freeze is just as slippery. */
	private static final class IceRink extends Run {
		private static final int RADIUS = 7;
		private final Map<UUID, Boolean> onIce = new HashMap<>();

		@Override
		protected void join(ServerPlayer player) {
			onIce.remove(player.getUUID());
			multiply(player, Attributes.MOVEMENT_SPEED, 1.1);
		}

		@Override
		protected void tick(ServerPlayer player) {
			freeze(player);
			if (!player.onGround()) return;
			boolean ice = player.level().getBlockState(under(player)).is(BlockTags.ICE);
			// Ice is slippery by itself. Together with the full effect nobody would ever stop again.
			Boolean before = onIce.put(player.getUUID(), ice);
			if (before == null || before != ice) multiply(player, Attributes.FRICTION_MODIFIER, ice ? 1.5 : 0.08);
			double speed = player.getKnownMovement().horizontalDistance();
			if (speed > 0.12 && every(2)) {
				particles(player.level(), ParticleTypes.SNOWFLAKE, player.position().add(0, 0.05, 0), 3, 0.15, 0.03);
				if (every(8)) sound(player, named("block.glass.step"), 0.4F, 1.7F);
			}
			for (Mob mob : mobs(player.level(), player.position(), 1.3)) {
				if (speed > 0.25) push(mob, player.getKnownMovement().multiply(2.4, 0, 2.4).add(0, 0.3, 0));
			}
		}

		/** Grows from the feet outwards, then it runs along. Behind everybody it melts again. */
		private void freeze(ServerPlayer player) {
			if (!every(2)) return;
			ServerLevel level = player.level();
			double radius = Math.min(RADIUS, 1.5 + time / 5.0);
			int r = (int) Math.ceil(radius);
			for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
				if (x * x + z * z > radius * radius) continue;
				for (int y = 1; y >= -6; y--) {
					BlockPos pos = player.blockPosition().offset(x, y, z);
					BlockState state = level.getBlockState(pos);
					if (state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty()) continue;
					if (freezes(level, pos, state)) {
						int roll = Math.floorMod(pos.hashCode() * 31 + pos.getX() * 7, 9);
						if (!state.is(BlockTags.ICE) && random.nextInt(5) == 0) particles(level, ParticleTypes.SNOWFLAKE, Vec3.atCenterOf(pos).add(0, 0.7, 0), 2, 0.3, 0.01);
						place(level, pos, state.is(BlockTags.ICE) ? state : (roll < 2 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE).defaultBlockState(), Math.min(left() + 20, 160) + random.nextInt(40));
					}
					break;
				}
			}
		}

		/** Full blocks with room above them. Chests stay what they are, and so do ores, somebody may be looking for them. */
		private static boolean freezes(ServerLevel level, BlockPos pos, BlockState state) {
			return state.isCollisionShapeFullBlock(level, pos) && !state.hasBlockEntity() && state.getDestroySpeed(level, pos) >= 0
					&& !net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("_ore") && free(level, pos.above());
		}
	}

	/** It never stops, it only swells. Three times the wind turns, a whistle announces it. Right behind a wall there is shelter. */
	private static final class WindStorm extends Run {
		private static final int TURNS = 3;
		/** The client paints the same swell. */
		private static final double SWELL = 0.09;
		private Vec3 wind;

		@Override
		protected void start() {
			turn(random.nextDouble() * Math.PI * 2);
		}

		private void turn(double angle) {
			wind = new Vec3(Math.sin(angle), 0, Math.cos(angle));
			data.putDouble("wx", wind.x);
			data.putDouble("wz", wind.z);
			match.markDirty();
			each(p -> sound(p, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 1.4F, 0.5F));
		}

		@Override
		protected void tick() {
			int part = length / (TURNS + 1);
			if (time % part == part - 30 && left() > part / 2) each(p -> sound(p, SoundEvents.BREEZE_INHALE, 1, 0.7F));
			// Far enough around that everybody notices it.
			if (time % part == 0 && time > 0 && left() > part / 2) turn(Math.atan2(wind.x, wind.z) + (random.nextBoolean() ? 1 : -1) * (1.3 + random.nextDouble() * 1.8));
			double force = (0.15 + 0.045 * Math.sin(time * SWELL)) * power;
			each(p -> {
				if (!sheltered(p)) push(p, wind.scale(p.onGround() ? force : force * 0.36).add(0, p.onGround() && time % 20 == 0 ? 0.12 : 0, 0));
			});
			if (every(4)) each(p -> p.level().getEntities(p, p.getBoundingBox().inflate(16), e -> !(e instanceof ServerPlayer)).forEach(e -> {
				if (p.level().canSeeSky(e.blockPosition().above())) push(e, wind.scale(0.2 * power));
			}));
			if (every(50)) each(p -> sound(p, SoundEvents.BREEZE_IDLE_GROUND, 0.8F, 0.6F));
		}

		private boolean sheltered(ServerPlayer p) {
			Vec3 eye = p.getEyePosition().add(0, -0.4, 0);
			return p.level().clip(new net.minecraft.world.level.ClipContext(eye, eye.subtract(wind.scale(1.5)), net.minecraft.world.level.ClipContext.Block.COLLIDER,
					net.minecraft.world.level.ClipContext.Fluid.NONE, p)).getType() != HitResult.Type.MISS;
		}
	}

	/** Every few seconds everything nearby is lifted for a moment, blocks of loot included. */
	private static final class GravityPulse extends Run {
		@Override
		protected void tick() {
			int beat = time % 80;
			if (beat == 40 || beat == 50 || beat == 60) each(p -> sound(p, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1, 0.5F + beat / 100F));
			if (beat != 70) return;
			showAll("pulse", new CompoundTag());
			each(p -> {
				sound(p, SoundEvents.WARDEN_SONIC_BOOM, 0.5F, 1.6F);
				particles(p.level(), ParticleTypes.REVERSE_PORTAL, p.position(), 60, 1.5, 0.2);
				p.level().getEntities(p, p.getBoundingBox().inflate(18), e -> !(e instanceof ServerPlayer)).forEach(e -> push(e, new Vec3(0, 1.0, 0)));
				push(p, new Vec3(0, 1.05, 0));
				p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 26, 0, false, false));
				softLanding(p, 80);
			});
		}
	}

	/** Down is slightly sideways for a while. */
	private static final class TiltedWorld extends Run {
		private Vec3 pull = Vec3.ZERO;

		@Override
		protected void tick() {
			if (!every(200)) return;
			double angle = random.nextInt(4) * Math.PI / 2;
			pull = new Vec3(Math.sin(angle), 0, Math.cos(angle));
			data.putDouble("wx", pull.x);
			data.putDouble("wz", pull.z);
			match.markDirty();
			each(p -> sound(p, named("block.chain.place"), 1, 0.5F));
		}

		@Override
		protected void tick(ServerPlayer player) {
			double ease = Math.min(1, time % 200 / 30.0);
			boolean holds = player.isShiftKeyDown() && player.onGround();
			if (!holds) push(player, pull.scale((player.onGround() ? 0.062 : 0.014) * ease * Math.min(1.2, power)));
			if (every(4)) player.level().getEntities(player, player.getBoundingBox().inflate(12), e -> !(e instanceof ServerPlayer)).forEach(e -> push(e, pull.scale(0.16 * ease)));
		}
	}

	/** Every punch has a kick. Pointed at the ground it is a rocket jump. */
	private static final class Recoil extends Run {
		@Override
		protected void tick(ServerPlayer player) {
			if (!swung(player)) return;
			Vec3 kick = player.getLookAngle().scale(-1.15);
			launch(player, player.getKnownMovement().scale(0.4).add(kick.x, Math.clamp(kick.y, -0.4, 1.15) + 0.15, kick.z));
			softLanding(player, 100);
			Vec3 at = player.getEyePosition().add(player.getLookAngle());
			particles(player.level(), ParticleTypes.GUST, at, 1, 0, 0);
			particles(player.level(), ParticleTypes.SMOKE, at, 10, 0.15, 0.06);
			sound(player, SoundEvents.WIND_CHARGE_BURST.value(), 0.8F, 1.3F);
		}
	}

	/** Hold jump to rise, sneak to let go. The string is not made for eternity. */
	private static final class Balloon extends Run {
		private static final int MOST = 3, EVERY = 200;
		/** How heavy one still is, how strong a jump lifts and how high it goes, with one, two and three of them. */
		private static final double[] GRAVITY = {0.3, 0.16, 0.06}, LIFT = {0.042, 0.055, 0.07}, HIGH = {14, 24, 36};
		private final Map<UUID, Integer> balloons = new HashMap<>();

		@Override
		protected void join(ServerPlayer player) {
			number(player, player.getBlockY());
			have(player, 1);
			sound(player, SoundEvents.PUFFER_FISH_BLOW_UP, 1, 1.2F);
		}

		private void have(ServerPlayer player, int count) {
			balloons.put(player.getUUID(), count);
			multiply(player, Attributes.GRAVITY, count == 0 ? 1 : GRAVITY[count - 1]);
			gauge(player, count, MOST);
			tell(player);
		}

		private void tell(ServerPlayer player) {
			CompoundTag tag = at(player.position());
			tag.putInt("entity", player.getId());
			tag.putInt("count", balloons.getOrDefault(player.getUUID(), 0));
			showAll("balloons", tag);
		}

		@Override
		protected void tick(ServerPlayer player) {
			if (hasWon(player)) return;
			int count = balloons.getOrDefault(player.getUUID(), 0);
			player.fallDistance = 0;
			softLanding(player, 120);
			boolean over = left() == 20;
			// One press, one balloon.
			if (count > 0 && (sneaked(player) && time > 20 || over)) {
				sound(player, SoundEvents.CHICKEN_EGG, 1, 0.5F);
				particles(player.level(), ParticleTypes.POOF, player.position().add(0, 3.6, 0), 16, 0.4, 0.05);
				have(player, count = over ? 0 : count - 1);
				if (count == 0) player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 160, 0, false, false));
			} else if (time > 0 && time % EVERY == 0 && left() > 60 && count < MOST) {
				have(player, ++count);
				player.removeEffect(MobEffects.SLOW_FALLING);
				sound(player, SoundEvents.PUFFER_FISH_BLOW_UP, 1, 1 + count * 0.15F);
			} else if (every(40)) tell(player);
			if (count == 0) return;
			if (player.getLastClientInput().jump() && player.getY() < number(player) + HIGH[count - 1]) push(player, new Vec3(0, LIFT[count - 1], 0));
			Vec3 look = player.getLookAngle();
			if (!player.onGround() && player.getLastClientInput().forward()) push(player, new Vec3(look.x, 0, look.z).normalize().scale(0.018));
		}
	}


	/** The whole world runs at another speed, clients follow by themselves. */
	private static final class TickRate extends Run {
		private final float rate;

		TickRate(float rate) {
			this.rate = rate;
		}

		@Override
		protected void start() {
			// The length is meant in real seconds.
			length = (int) (def.seconds() * rate);
			match.server.tickRateManager().setTickRate(rate);
			each(p -> sound(p, rate < 20 ? SoundEvents.BEACON_DEACTIVATE : SoundEvents.BEACON_ACTIVATE, 1, rate < 20 ? 0.5F : 1.8F));
		}

		@Override
		protected void stop() {
			match.server.tickRateManager().setTickRate(20);
		}
	}
}
