package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Whoever does not react here is dead. Every one of them can be survived by doing the right thing. */
public final class DangerEvents {
	private static final DustParticleOptions RED = new DustParticleOptions(0xFF3020, 1.4F);

	private DangerEvents() {
	}

	static List<EventDef> world() {
		Group g = new Group("world");
		g.add("boulder", "cobblestone", "bad", 5, 26, 1.1, "place push", s -> s.outside() && s.sameLevel() && s.grounded(), Boulder::new);
		g.add("tsunami", "water_bucket", "mixed", 10, 50, 1, "sky weather place push gravity bend", s -> s.outside() && s.sameLevel() && s.grounded(), Tsunami::new);
		g.add("crumbling_floor", "suspicious_gravel", "bad", 5, 32, 1.1, "blocks ground floor", s -> s.grounded() && !s.end() && !s.nether(), CrumblingFloor::new);
		g.add("spikes", "pointed_dripstone", "bad", 5, 30, 1, "place", s -> s.grounded(), Spikes::new);
		g.add("arrow_rain", "arrow", "bad", 5, 21, 1, "sky", Scene::anyOutside, ArrowRain::new);
		g.add("thunderstorm", "lightning_rod", "bad", 5, 30, 1, "sky weather", Scene::anyOutside, Thunderstorm::new);
		return g.list;
	}

	static List<EventDef> challenges() {
		Group g = new Group("challenge");
		g.add("hole_wall", "bricks", "bad", 5, 30, 1.2, "place push sneak", s -> s.grounded() && s.sameLevel() && (!s.group() || s.close(12)) && ChallengeEvents.LaserRope.flat(s.players().getFirst()), HoleWall::new);
		g.add("sniper", "lockout:sniper", "mixed", 5, 75, 1.2, "sky hotbar", s -> s.outside() && s.grounded(), Sniper::new);
		g.add("railgun", "lockout:railgun", "mixed", 5, 60, 1.2, "sky hotbar", s -> s.grounded(), Railgun::new);
		g.add("prism", "lockout:prism", "mixed", 5, 60, 1.2, "hotbar", s -> true, Prism::new);
		return g.list;
	}

	private static void ring(ServerLevel level, Vec3 at, double radius) {
		for (int i = 0; i < 14; i++) {
			double a = i * Math.PI / 7;
			level.sendParticles(RED, true, true, at.x + Math.sin(a) * radius, at.y + 0.15, at.z + Math.cos(a) * radius, 1, 0, 0, 0, 0);
		}
	}

	// ------------------------------------------------------------------ boulder

	/** Slow to turn, faster every second. Run around it, not away from it. */
	private static final class Boulder extends Run {
		private static final double RADIUS = 3.2;
		private ServerLevel level;
		private Vec3 at;
		private double way;

		private record Lane(ServerLevel level, Vec3 from, double angle) {
		}

		/** A direction in which it can come rolling: wide, without cliffs and walls, and going on behind the player. */
		static Lane lane(List<ServerPlayer> players) {
			for (ServerPlayer p : players) {
				ServerLevel level = p.level();
				if (Math.abs(surface(level, p.getBlockX(), p.getBlockZ()) - p.getY()) > 3) continue;
				int turn = Math.floorMod(p.getBlockX() * 7 + p.getBlockZ() * 13, 16);
				for (int i = 0; i < 16; i++) {
					double angle = (i + turn) * Math.PI / 8;
					if (free(level, p, angle)) return new Lane(level, p.position().add(Math.sin(angle) * 28, 0, Math.cos(angle) * 28), angle);
				}
			}
			return null;
		}

		private static boolean free(ServerLevel level, ServerPlayer p, double angle) {
			double last = Double.NaN;
			for (int d = 28; d >= -18; d -= 2) {
				double low = 1e9, high = -1e9;
				for (int side = -3; side <= 3; side += 3) {
					int x = (int) Math.floor(p.getX() + Math.sin(angle) * d + Math.cos(angle) * side), z = (int) Math.floor(p.getZ() + Math.cos(angle) * d - Math.sin(angle) * side);
					if (!level.isLoaded(new BlockPos(x, p.getBlockY(), z))) return false;
					double y = surface(level, x, z);
					if (!level.getFluidState(new BlockPos(x, (int) y - 1, z)).isEmpty()) return false;
					low = Math.min(low, y);
					high = Math.max(high, y);
				}
				if (high - low > 3 || !Double.isNaN(last) && Math.abs(high - last) > 2.5) return false;
				last = high;
			}
			return true;
		}

		@Override
		protected void start() {
			Lane lane = lane(players());
			if (lane == null) {
				endNow();
				return;
			}
			level = lane.level;
			way = lane.angle + Math.PI;
			at = new Vec3(lane.from.x, surface(level, (int) Math.floor(lane.from.x), (int) Math.floor(lane.from.z)), lane.from.z);
			each(o -> sound(o, SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(1).value(), 0.8F, 0.7F));
		}

		@Override
		protected void tick() {
			ServerPlayer prey = players().stream().filter(p -> p.level() == level).min(Comparator.comparingDouble(p -> p.position().distanceToSqr(at))).orElse(null);
			if (prey != null) {
				Vec3 to = prey.position().subtract(at);
				double wanted = Math.atan2(to.x, to.z) - way;
				double turn = to.horizontalDistance() < 7 ? 0.018 : 0.045;
				way += Math.clamp(Math.atan2(Math.sin(wanted), Math.cos(wanted)), -turn, turn);
			}
			double pace = (0.17 + 0.17 * time / length) * (0.8 + 0.2 * power);
			double x = at.x + Math.sin(way) * pace, z = at.z + Math.cos(way) * pace;
			double ground = surface(level, (int) Math.floor(x), (int) Math.floor(z));
			at = new Vec3(x, at.y + Math.clamp(ground - at.y, -0.6, 0.35), z);
			if (every(2)) {
				CompoundTag tag = at(at);
				tag.putDouble("way", way);
				showAll("boulder", tag);
				farParticles(level, dust(level.getBlockState(BlockPos.containing(at.x, at.y - 0.5, at.z))), at, 10, 1.4, 0.1);
			}
			if (every(5)) sound(level, at, named("block.deepslate.break"), 3, 0.5F);
			if (every(12)) each(p -> {
				if (p.level() == level && p.position().distanceTo(at) < 14) show(p, "step", new CompoundTag());
			});
			Vec3 middle = at.add(0, RADIUS, 0);
			if (every(3)) crush(middle);
			for (ServerPlayer p : players()) {
				if (p.level() != level || p.position().add(0, 0.9, 0).distanceTo(middle) > RADIUS + 0.4) continue;
				if (time - number(p) < 20 && number(p) > 0) continue;
				number(p, Math.max(1, time));
				launch(p, new Vec3(Math.sin(way) * 1.1, 0.6, Math.cos(way) * 1.1));
				sound(p, SoundEvents.MACE_SMASH_GROUND_HEAVY, 1.5F, 0.6F);
				deadly(p, 26);
			}
			for (Mob m : mobs(level, middle, RADIUS)) if (m.position().distanceTo(middle) < RADIUS + 0.5) m.hurtServer(level, level.damageSources().flyIntoWall(), 12);
		}

		/** Trees do not stop it. They stand again when it is over. */
		private void crush(Vec3 middle) {
			int r = (int) Math.ceil(RADIUS);
			BlockPos center = BlockPos.containing(middle);
			for (BlockPos pos : BlockPos.betweenClosed(center.offset(-r, -r + 1, -r), center.offset(r, r, r))) {
				if (Vec3.atCenterOf(pos).distanceTo(middle) > RADIUS + 0.3) continue;
				BlockState state = level.getBlockState(pos);
				if (!state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS)) continue;
				if (random.nextInt(4) == 0) level.levelEvent(2001, pos, net.minecraft.world.level.block.Block.getId(state));
				match.temp.put(level, pos.immutable(), Blocks.AIR.defaultBlockState(), left() + 40);
			}
		}

		@Override
		protected void stop() {
			if (at == null) return;
			farParticles(level, dust(Blocks.STONE.defaultBlockState()), at.add(0, RADIUS, 0), 300, 1.6, 0.3);
			sound(level, at, SoundEvents.GENERIC_EXPLODE.value(), 2, 0.6F);
			if (time >= length) each(p -> {
				if (number(p) == 0) reward(p, 2);
			});
		}
	}

	// ------------------------------------------------------------------ crumbling floor

	/** Block after block breaks away right under the feet and takes whoever is slow deeper and deeper. Everything comes back in the end. */
	private static final class CrumblingFloor extends Run {
		private static final int DEEP = 22, CRACKS = 24;
		private static final double WIDEST = 5.2;

		private static final class Digger {
			final Map<BlockPos, Double> progress = new HashMap<>();
			/** Height of the ground outside. */
			double rim;
			boolean lost;
		}

		private final Map<UUID, Digger> diggers = new HashMap<>();

		private double radius() {
			return 1.1 + (WIDEST - 1.1) * Math.min(1, time / (length * 0.85));
		}

		@Override
		protected void tick(ServerPlayer p) {
			Digger d = diggers.computeIfAbsent(p.getUUID(), id -> {
				Digger made = new Digger();
				made.rim = p.getY();
				return made;
			});
			if (p.isPassenger()) return;
			if (p.onGround() && every(10)) {
				// The ground around him, not the one in the hole.
				int around = surface(p.level(), p.getBlockX() + 9, p.getBlockZ()) + surface(p.level(), p.getBlockX() - 9, p.getBlockZ());
				d.rim = Math.max(p.getY(), Math.min(d.rim, Math.max(p.getY(), around / 2.0)));
			}
			if (!d.lost && d.rim - p.getY() > 3.5) {
				d.lost = true;
				number(p, 1);
				say(p, "deep");
				sound(p, SoundEvents.WARDEN_HEARTBEAT, 1, 0.8F);
			} else if (d.lost && d.rim - p.getY() < 1) d.lost = false;
			if (time < 20) return;
			double radius = radius();
			int most = (int) Math.ceil(radius), broken = 0;
			Vec3 feet = p.position();
			Map<BlockPos, Double> next = new HashMap<>();
			for (BlockPos pos : BlockPos.betweenClosed(p.blockPosition().offset(-most, -most, -most), p.blockPosition().offset(most, 1, most))) {
				double far = Math.sqrt(Vec3.atCenterOf(pos).distanceToSqr(feet));
				if (far > radius + 0.3 || d.rim - pos.getY() > DEEP || !breaks(p.level(), pos)) continue;
				BlockPos at = pos.immutable();
				// Everything in reach cracks, the closest the fastest.
				double done = d.progress.getOrDefault(at, 0.0) + (0.7 + 0.3 * power) / (11 + 5 * far);
				if (done < 1) next.put(at, done);
				else crumble(p.level(), at, broken++ < 2);
			}
			d.progress.clear();
			d.progress.putAll(next);
			if (!every(3)) return;
			next.forEach((pos, done) -> {
				if (done > 0.25) p.level().destroyBlockProgress(crack(p, pos), pos, Math.min(9, (int) (done * 10)));
			});
			if (every(6)) particles(p.level(), dust(p.level().getBlockState(under(p))), feet.add(0, 0.1, 0), 4, radius * 0.4, 0.02);
		}

		private static int crack(ServerPlayer p, BlockPos pos) {
			return -7000 - p.getId() * CRACKS - Math.floorMod(pos.hashCode(), CRACKS);
		}

		private static boolean breaks(ServerLevel level, BlockPos pos) {
			BlockState state = level.getBlockState(pos);
			return !state.isAir() && !state.hasBlockEntity() && state.getDestroySpeed(level, pos) >= 0 && state.getFluidState().isEmpty();
		}

		/** Gone for good, so nobody has to be brought back up. */
		private void crumble(ServerLevel level, BlockPos pos, boolean heard) {
			BlockState state = level.getBlockState(pos);
			if (heard) level.levelEvent(2001, pos, net.minecraft.world.level.block.Block.getId(state));
			level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		}

		@Override
		protected void stop() {
			for (ServerPlayer p : match.online()) {
				for (int i = 0; i < CRACKS; i++) p.level().destroyBlockProgress(-7000 - p.getId() * CRACKS - i, p.blockPosition(), -1);
				softLanding(p, 60);
			}
			if (time >= length) each(p -> {
				if (number(p) == 0) reward(p, 2);
			});
		}
	}


	// ------------------------------------------------------------------ spikes

	private static final class Spikes extends Run {
		private static final int NOTICE = 20;

		private record Spike(ServerLevel level, BlockPos pos, int at) {
		}

		private final List<Spike> spikes = new ArrayList<>();

		@Override
		protected void tick(ServerPlayer p) {
			if (left() < 30 || !every(power > 1 ? 9 : power < 1 ? 18 : 13)) return;
			boolean aimed = time % 2 == 0 || random.nextBoolean();
			Vec3 goal = aimed ? p.position().add(p.getKnownMovement().multiply(NOTICE * 0.8, 0, NOTICE * 0.8)) : p.position().add(random.nextGaussian() * 4, 0, random.nextGaussian() * 4);
			BlockPos ground = ground(p.level(), (int) Math.floor(goal.x), (int) Math.floor(goal.z), p.getBlockY(), 4, 5);
			if (ground == null) return;
			spikes.add(new Spike(p.level(), ground, time + NOTICE));
			sound(p.level(), center(ground), SoundEvents.POINTED_DRIPSTONE_LAND, 1, 0.5F);
		}

		@Override
		protected void tick() {
			for (Spike s : List.copyOf(spikes)) {
				Vec3 at = center(s.pos);
				if (s.at > time) {
					if ((s.at - time) % 4 == 0) {
						ring(s.level, at, 1.4);
						particles(s.level, dust(s.level.getBlockState(s.pos.below())), at, 8, 0.6, 0.05);
					}
					continue;
				}
				spikes.remove(s);
				for (BlockPos pos : List.of(s.pos, s.pos.north(), s.pos.south(), s.pos.east(), s.pos.west())) {
					if (s.level.getBlockState(pos).isAir() && s.level.getBlockState(pos.below()).isFaceSturdy(s.level, pos.below(), net.minecraft.core.Direction.UP)) {
						place(s.level, pos, Blocks.POINTED_DRIPSTONE.defaultBlockState(), 26);
					}
				}
				sound(s.level, at, SoundEvents.TRIDENT_HIT, 1.5F, 0.6F);
				sound(s.level, at, named("block.dripstone_block.break"), 1.5F, 0.7F);
				for (ServerPlayer p : players()) {
					if (p.level() != s.level || p.position().distanceTo(at) > 1.7) continue;
					launch(p, new Vec3(0, 0.75, 0));
					softLanding(p, 40);
					deadly(p, 9 + 3 * count(p, 1));
				}
			}
		}

		@Override
		protected void stop() {
			if (time >= length) each(p -> {
				if (number(p) == 0) reward(p, 2);
			});
		}
	}

	// ------------------------------------------------------------------ arrows

	/** Three volleys with a pause to find a roof. The first one comes right after the countdown of the event. */
	private static final class ArrowRain extends Run {
		private static final int WAVE = 170, NOTICE = 70;

		@Override
		protected void warn(int left) {
			if (left > 0 && left <= 60 && left % 20 == 0) each(p -> sound(p, SoundEvents.CROSSBOW_LOADING_MIDDLE.value(), 1, 1.5F - left / 90F));
		}

		@Override
		protected void tick(ServerPlayer p) {
			int t = (time + NOTICE) % WAVE;
			if (t < NOTICE) {
				if (t % 20 == 0) {
					say(p, "cover", (NOTICE - t + 19) / 20);
					sound(p, SoundEvents.CROSSBOW_LOADING_MIDDLE.value(), 1, 0.7F + t / 90F);
				}
				return;
			}
			if (t == NOTICE) {
				say(p, "now");
				sound(p, SoundEvents.CROSSBOW_SHOOT, 2, 0.6F);
			}
			if (t > NOTICE + 55 || left() < 15) return;
			for (int i = 0; i < (power > 1 ? 6 : 4); i++) {
				double x = p.getX() + random.nextGaussian() * 5, z = p.getZ() + random.nextGaussian() * 5;
				Arrow arrow = new Arrow(p.level(), x, p.getY() + 30, z, new ItemStack(Items.ARROW), null);
				arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
				arrow.setBaseDamage(2.2 * power);
				arrow.setDeltaMovement(random.nextGaussian() * 0.05, -2.2, random.nextGaussian() * 0.05);
				adopt(arrow);
				p.level().addFreshEntity(arrow);
			}
		}
	}

	// ------------------------------------------------------------------ thunderstorm

	private static final class Thunderstorm extends Run {
		private static final int NOTICE = 24;

		private record Strike(ServerLevel level, Vec3 at, int when) {
		}

		private final List<Strike> strikes = new ArrayList<>();

		@Override
		protected void tick(ServerPlayer p) {
			if (left() < 30 || !every(power > 1 ? 12 : power < 1 ? 26 : 18)) return;
			Vec3 goal = random.nextInt(3) == 0 ? p.position().add(random.nextGaussian() * 6, 0, random.nextGaussian() * 6) : p.position().add(p.getKnownMovement().multiply(NOTICE * 0.8, 0, NOTICE * 0.8));
			int y = surface(p.level(), (int) Math.floor(goal.x), (int) Math.floor(goal.z));
			strikes.add(new Strike(p.level(), new Vec3(goal.x, y, goal.z), time + NOTICE));
		}

		@Override
		protected void tick() {
			for (Strike s : List.copyOf(strikes)) {
				if (s.when > time) {
					if (time % 3 == 0) {
						ring(s.level, s.at, 0.4 + 2.4 * (s.when - time) / NOTICE);
						farParticles(s.level, ParticleTypes.ELECTRIC_SPARK, s.at.add(0, 0.3, 0), 6, 0.5, 0.2);
					}
					continue;
				}
				strikes.remove(s);
				var bolt = EntityTypes.LIGHTNING_BOLT.create(s.level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
				if (bolt != null) {
					bolt.snapTo(s.at.x, s.at.y, s.at.z);
					bolt.setVisualOnly(true);
					s.level.addFreshEntity(bolt);
				}
				for (ServerPlayer p : players()) {
					if (p.level() != s.level || p.position().distanceTo(s.at) > 2.6) continue;
					show(p, "shake", new CompoundTag());
					deadly(p, 11 + 3 * count(p, 1));
				}
				for (Mob m : mobs(s.level, s.at, 2.5)) m.hurtServer(s.level, s.level.damageSources().lightningBolt(), 14);
			}
		}

		@Override
		protected void stop() {
			if (time >= length) each(p -> {
				if (number(p) == 0) reward(p, 2);
			});
		}
	}

	// ------------------------------------------------------------------ hole in the wall

	/** Walls rush through the arena. One gap in each: walk through, duck through or jump through. */
	private static final class HoleWall extends Run {
		static final double FAR = 17, HALF = 5.5;
		private Vec3 middle;
		private ServerLevel level;
		private Vec3 dir;
		private double lane;
		private int kind;
		private int begin;
		private int ticks;
		private int walls;
		private final Set<UUID> done = new HashSet<>();

		@Override
		protected void warn(int left) {
			if (middle != null) return;
			middle = players().getFirst().position();
			level = players().getFirst().level();
			data.put("spot", at(middle));
			match.markDirty();
		}

		private void next() {
			walls++;
			double yaw = random.nextInt(4) * Math.PI / 2;
			dir = new Vec3(Math.round(Math.sin(yaw)), 0, Math.round(Math.cos(yaw)));
			lane = (random.nextInt(5) - 2) * 2;
			kind = walls == 1 ? 0 : random.nextInt(3);
			begin = time;
			ticks = Math.max(42, 84 - walls * 7);
			done.clear();
			CompoundTag tag = at(middle);
			tag.putDouble("dx", dir.x);
			tag.putDouble("dz", dir.z);
			tag.putDouble("lane", lane);
			tag.putInt("kind", kind);
			tag.putInt("ticks", ticks);
			showAll("wall", tag);
			sound(level, middle.subtract(dir.scale(FAR)), SoundEvents.PISTON_EXTEND, 3, 0.5F);
		}

		@Override
		protected void tick() {
			if (middle == null) warn(0);
			if (walls == 0 || time > begin + ticks + 4) {
				if (left() < 50) return;
				next();
			}
			double before = -FAR + 2 * FAR * (time - 1 - begin) / ticks, now = -FAR + 2 * FAR * (time - begin) / ticks;
			if (every(4)) sound(level, middle.add(dir.scale(now)), named("block.deepslate.break"), 1.5F, 0.6F);
			Vec3 right = new Vec3(dir.z, 0, -dir.x);
			for (ServerPlayer p : players()) {
				Vec3 way = p.position().subtract(middle);
				double along = way.dot(dir), side = way.dot(right);
				if (p.level() != level || along < before - 0.25 || along > now + 0.25 || way.horizontalDistance() > 13 || !done.add(p.getUUID())) continue;
				boolean through = Math.abs(side - lane) < 0.95 && switch (kind) {
					case 1 -> p.getBbHeight() < 1.6;
					case 2 -> way.y > 0.6;
					default -> true;
				};
				if (through) {
					sound(p, SoundEvents.NOTE_BLOCK_PLING.value(), 1, 1.6F);
					continue;
				}
				count(p, 1);
				launch(p, dir.scale(1.1).add(0, 0.45, 0));
				softLanding(p, 60);
				sound(p, SoundEvents.ANVIL_LAND, 1, 0.6F);
				punish(p, 5, 0.6);
			}
		}

		@Override
		protected void stop() {
			if (time >= length) each(p -> {
				if (number(p) <= 1) reward(p, number(p) == 0 ? 3 : 2);
			});
		}
	}

	// ------------------------------------------------------------------ land shark

}
