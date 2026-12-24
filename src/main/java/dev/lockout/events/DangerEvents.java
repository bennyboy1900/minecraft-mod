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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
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
		g.add("tsunami", "tube_coral", "bad", 8, 12, 1, "sky place push", s -> s.outside() && s.sameLevel() && s.grounded(), Tsunami::new);
		g.add("crumbling_floor", "suspicious_gravel", "bad", 5, 32, 1.1, "blocks ground floor", s -> s.grounded() && !s.end() && !s.nether(), CrumblingFloor::new);
		g.add("spikes", "pointed_dripstone", "bad", 5, 30, 1, "place", s -> s.grounded(), Spikes::new);
		g.add("arrow_rain", "arrow", "bad", 5, 27, 1, "sky", Scene::anyOutside, ArrowRain::new);
		g.add("thunderstorm", "lightning_rod", "bad", 5, 30, 1, "sky weather", Scene::anyOutside, Thunderstorm::new);
		return g.list;
	}

	static List<EventDef> challenges() {
		Group g = new Group("challenge");
		g.add("hole_wall", "bricks", "bad", 5, 30, 1.2, "place push sneak", s -> s.grounded() && s.sameLevel() && (!s.group() || s.close(12)) && ChallengeEvents.LaserRope.flat(s.players().getFirst()), HoleWall::new);
		g.add("sniper", "crossbow", "bad", 5, 34, 1.1, "sky", s -> s.outside() && s.grounded(), Sniper::new);
		g.add("land_shark", "tropical_fish", "bad", 5, 40, 1.1, "ground mobs", s -> s.grounded() && s.sameLevel() && !s.end(), LandShark::new);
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

	// ------------------------------------------------------------------ tsunami

	/** One wave, once across the land. A wall in front of you or enough height is all it takes. */
	private static final class Tsunami extends Run {
		private static final double FROM = 72, PACE = 0.62, HIGH = 6;
		private ServerLevel level;
		private Vec3 middle;
		private Vec3 dir;
		private final Set<UUID> done = new HashSet<>();

		@Override
		protected void warn(int left) {
			if (middle == null) {
				ServerPlayer p = players().getFirst();
				level = p.level();
				middle = p.position();
				double yaw = random.nextDouble() * Math.PI * 2;
				dir = new Vec3(Math.sin(yaw), 0, Math.cos(yaw));
				CompoundTag tag = at(middle);
				tag.putDouble("dx", dir.x);
				tag.putDouble("dz", dir.z);
				tag.putDouble("from", FROM);
				tag.putDouble("pace", PACE);
				data.put("wave", tag);
				match.markDirty();
			}
			if (left % 30 == 0) each(p -> sound(p, SoundEvents.BELL_BLOCK, 1.5F, 0.7F));
		}

		@Override
		protected void tick() {
			if (middle == null) warn(1);
			double front = -FROM + time * PACE;
			if (every(4)) sound(level, middle.add(dir.scale(front)), SoundEvents.WEATHER_RAIN, 5, 0.5F);
			for (ServerPlayer p : players()) {
				if (p.level() != level || done.contains(p.getUUID())) continue;
				double along = p.position().subtract(middle).dot(dir);
				if (Math.abs(along - front) > 1 || Math.abs(along) > FROM) continue;
				done.add(p.getUUID());
				if (p.getY() - middle.y > HIGH || behindWall(p)) {
					sound(p, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1, 0.8F);
					win(p, 2);
					continue;
				}
				launch(p, dir.scale(2.1).add(0, 0.9, 0));
				softLanding(p, 80);
				sound(p, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1.5F, 0.6F);
				deadly(p, 22);
			}
			for (Mob m : mobs(level, middle.add(dir.scale(front)), 24)) {
				if (Math.abs(m.position().subtract(middle).dot(dir) - front) < 1.2 && m.getY() - middle.y < HIGH) push(m, dir.scale(1.4).add(0, 0.5, 0));
			}
		}

		/** Something solid at the feet and at the head, on the side the wave comes from. */
		private boolean behindWall(ServerPlayer p) {
			for (double y : new double[]{0.4, 1.4}) {
				Vec3 from = p.position().add(0, y, 0);
				if (level.clip(new ClipContext(from, from.subtract(dir.scale(3)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS) return false;
			}
			return true;
		}
	}

	// ------------------------------------------------------------------ crumbling floor

	/** Block after block breaks away right under the feet and takes whoever is slow deeper and deeper. Everything comes back in the end. */
	private static final class CrumblingFloor extends Run {
		private static final int DEEP = 22;

		private static final class Digger {
			BlockPos pos;
			double progress;
			/** Height of the ground outside. */
			double rim;
			int out;
			boolean lost;
		}

		private final Map<UUID, Digger> diggers = new HashMap<>();
		private final Map<BlockPos, ServerLevel> holes = new LinkedHashMap<>();

		@Override
		protected void tick(ServerPlayer p) {
			Digger d = diggers.computeIfAbsent(p.getUUID(), id -> new Digger());
			if (!p.isAlive() || p.isPassenger()) return;
			if (d.pos == null && !inHole(p) && p.onGround()) d.rim = p.getY();
			boolean inside = inHole(p);
			if (p.onGround() && !inside) {
				if (d.out++ > 4) {
					d.rim = p.getY();
					d.lost = false;
				}
			} else d.out = 0;
			if (inside && !d.lost && d.rim - p.getY() > 2.5) {
				d.lost = true;
				number(p, 1);
				say(p, "deep");
				sound(p, SoundEvents.WARDEN_HEARTBEAT, 1, 0.8F);
			}
			if (time < 20 || left() < 25 || !p.onGround()) return;
			BlockPos under = under(p);
			BlockState state = p.level().getBlockState(under);
			if (state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(p.level(), under) < 0 || d.rim - under.getY() > DEEP) return;
			if (!under.equals(d.pos)) {
				if (d.pos != null) p.level().destroyBlockProgress(-7000 - p.getId(), d.pos, -1);
				// Walking on does not help for long: the next one is already a bit cracked.
				d.progress = d.pos == null ? 0 : Math.min(0.35, d.progress * 0.5);
				d.pos = under;
			}
			// Slow at the beginning, one can still get out with a jump. In the hole it goes faster and faster.
			double deep = Math.max(0, d.rim - p.getY());
			d.progress += (0.034 + 0.02 * time / length + 0.012 * Math.min(4, deep)) * (0.7 + 0.3 * power);
			if (every(4)) state.getSounds(p.level()).hitSound().ifPresent(s -> sound(p.level(), Vec3.atCenterOf(under), s, 0.6F, 0.6F));
			if (every(2)) particles(p.level(), dust(state), Vec3.atCenterOf(under).add(0, 0.55, 0), 3, 0.3, 0.02);
			p.level().destroyBlockProgress(-7000 - p.getId(), under, Math.min(9, (int) (d.progress * 10)));
			if (d.progress < 1) return;
			p.level().destroyBlockProgress(-7000 - p.getId(), under, -1);
			d.pos = null;
			d.progress = 0;
			crumble(p.level(), under);
			// Whoever stands on the edge falls as well, and every now and then a neighbour goes along.
			for (double x : new double[]{-0.29, 0.29}) for (double z : new double[]{-0.29, 0.29}) crumble(p.level(), BlockPos.containing(p.getX() + x, under.getY(), p.getZ() + z));
			if (random.nextInt(3) == 0) crumble(p.level(), under.relative(net.minecraft.core.Direction.Plane.HORIZONTAL.getRandomDirection(random)));
		}

		private void crumble(ServerLevel level, BlockPos pos) {
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0 || !state.getFluidState().isEmpty()) return;
			level.levelEvent(2001, pos, net.minecraft.world.level.block.Block.getId(state));
			match.temp.put(level, pos.immutable(), Blocks.AIR.defaultBlockState(), left() + 12);
			holes.put(pos.immutable(), level);
		}

		private boolean inHole(ServerPlayer p) {
			return holes.containsKey(p.blockPosition()) || holes.containsKey(p.blockPosition().above());
		}

		@Override
		protected void stop() {
			for (ServerPlayer p : match.online()) {
				Digger d = diggers.get(p.getUUID());
				if (d == null) continue;
				if (d.pos != null) p.level().destroyBlockProgress(-7000 - p.getId(), d.pos, -1);
				if (!p.isAlive() || !inHole(p)) continue;
				// The ground comes back where he stands. That hurts, but nobody is walled in.
				if (d.rim - p.getY() > 2.5) {
					failed(p);
					deadly(p, Math.min(18, 5 + (d.rim - p.getY()) * 0.8));
				}
				if (!p.isAlive()) continue;
				p.teleportTo(p.level(), p.getX(), d.rim, p.getZ(), Set.of(), p.getYRot(), p.getXRot(), true);
				p.fallDistance = 0;
				softLanding(p, 60);
			}
			holes.forEach((pos, level) -> match.temp.back(level, pos));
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

	/** Three volleys with a pause to find a roof. */
	private static final class ArrowRain extends Run {
		private static final int WAVE = 170, NOTICE = 70;

		@Override
		protected void tick(ServerPlayer p) {
			int t = time % WAVE;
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

	// ------------------------------------------------------------------ sniper

	/** The red line is always a little behind you. When it stops moving, you should not. */
	private static final class Sniper extends Run {
		private static final int CYCLE = 72, LOCK = 54, SHOT = 66;
		private final Map<UUID, Vec3> nests = new HashMap<>();
		private final Map<UUID, Vec3> aims = new HashMap<>();

		@Override
		protected void tick(ServerPlayer p) {
			int t = (time + 20) % CYCLE;
			Vec3 body = p.position().add(0, p.getBbHeight() * 0.6, 0);
			if (t == 0 || !nests.containsKey(p.getUUID())) {
				double a = random.nextDouble() * Math.PI * 2;
				nests.put(p.getUUID(), body.add(Math.sin(a) * 48, 24, Math.cos(a) * 48));
				aims.put(p.getUUID(), body.add(random.nextGaussian() * 5, 0, random.nextGaussian() * 5));
			}
			if (left() < 10) return;
			Vec3 nest = nests.get(p.getUUID());
			Vec3 aim = aims.get(p.getUUID());
			if (t < LOCK) {
				aim = aim.lerp(body, 0.13 + 0.05 * power);
				aims.put(p.getUUID(), aim);
				if (t % 12 == 0) sound(p, SoundEvents.NOTE_BLOCK_HAT.value(), 0.7F, 0.8F + t / 60F);
			} else if (t == LOCK) sound(p, SoundEvents.CROSSBOW_LOADING_END.value(), 1, 1.4F);
			Vec3 dir = aim.subtract(nest).normalize();
			var hit = p.level().clip(new ClipContext(nest, aim.add(dir.scale(8)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
			Vec3 end = hit.getLocation();
			if (t < SHOT && every(2) || t == SHOT) {
				CompoundTag tag = at(end);
				tag.put("from", at(nest));
				tag.putInt("entity", p.getId());
				tag.putInt("state", t == SHOT ? 2 : t >= LOCK ? 1 : 0);
				showAll("laser", tag);
			}
			if (t != SHOT) return;
			sound(p.level(), nest.lerp(body, 0.7), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 3, 0.7F);
			particles(p.level(), ParticleTypes.CRIT, end, 20, 0.2, 0.3);
			for (ServerPlayer o : players()) {
				if (o.level() != p.level()) continue;
				Vec3 at = o.position().add(0, o.getBbHeight() * 0.55, 0);
				double along = at.subtract(nest).dot(dir);
				Vec3 near = nest.add(dir.scale(along));
				if (along > nest.distanceTo(end) + 0.4 || Math.abs(near.y - at.y) > 1.1 || near.subtract(at).horizontalDistance() > 0.6) continue;
				show(o, "zap", new CompoundTag());
				deadly(o, 13 + 3 * count(o, 1));
			}
		}

		@Override
		protected void stop() {
			if (time >= length) each(p -> {
				if (number(p) == 0) reward(p, 3);
			});
		}
	}

	// ------------------------------------------------------------------ land shark

	/** Swims through earth like others through water, but it cannot get through anything that was built. */
	private static final class LandShark extends Run {
		private ServerLevel level;
		private Vec3 at;
		private double way;
		private int full;
		private double pace = 0.2;

		@Override
		protected void start() {
			ServerPlayer p = choose(players());
			level = p.level();
			BlockPos spot = spot(p, 14, 20);
			at = spot == null ? p.position().add(10, 0, 0) : center(spot);
			each(o -> Gifts.hand(o, new ItemStack(Items.OAK_PLANKS, 6)));
		}

		private static boolean edible(ServerPlayer p) {
			return natural(p.level().getBlockState(under(p))) || !p.onGround() && natural(p.level().getBlockState(p.blockPosition().below(2)));
		}

		@Override
		protected void tick() {
			ServerPlayer prey = players().stream().filter(p -> p.level() == level).min(Comparator.comparingDouble(p -> p.position().distanceToSqr(at) + (edible(p) ? 0 : 900))).orElse(null);
			if (prey == null) return;
			boolean hunting = time > full && edible(prey);
			Vec3 to = prey.position().subtract(at).multiply(1, 0, 1);
			double distance = to.horizontalDistance();
			double wanted = Math.atan2(to.x, to.z);
			// Without prey it circles at a safe distance.
			if (!hunting) wanted += distance > 9 ? 0 : distance < 6 ? 2.4 : Math.PI / 2;
			double off = wanted - way;
			way += Math.clamp(Math.atan2(Math.sin(off), Math.cos(off)), -0.13, 0.13);
			pace += Math.clamp((hunting ? distance < 6 ? 0.36 : 0.27 + 0.02 * power : 0.2) - pace, -0.01, 0.01);
			double x = at.x + Math.sin(way) * pace, z = at.z + Math.cos(way) * pace;
			BlockPos ground = ground(level, (int) Math.floor(x), (int) Math.floor(z), (int) Math.floor(at.y), 3, 5);
			at = new Vec3(x, ground == null ? at.y : at.y + Math.clamp(ground.getY() - at.y, -0.4, 0.4), z);
			boolean bite = hunting && distance < 1.5 && Math.abs(prey.getY() - at.y) < 2.2;
			if (every(2) || bite) {
				CompoundTag tag = at(at);
				tag.putDouble("way", way);
				tag.putBoolean("bite", bite);
				showAll("shark", tag);
				particles(level, dust(level.getBlockState(BlockPos.containing(at.x, at.y - 0.5, at.z))), at, 8, 0.4, 0.05);
			}
			if (every(8)) sound(level, at, named("block.gravel.break"), 0.8F, 0.6F);
			if (hunting && every(Math.max(4, (int) distance * 2))) sound(prey, SoundEvents.NOTE_BLOCK_BASS.value(), 1, time / 8 % 2 == 0 ? 0.6F : 0.65F);
			if (!bite) return;
			full = time + 60;
			sound(level, at, SoundEvents.EVOKER_FANGS_ATTACK, 2, 0.6F);
			launch(prey, new Vec3(Math.sin(way) * 0.5, 0.8, Math.cos(way) * 0.5));
			softLanding(prey, 60);
			deadly(prey, 11 + 4 * count(prey, 1));
		}

		@Override
		protected void stop() {
			if (time >= length) each(p -> {
				if (number(p) == 0) reward(p, 2);
			});
		}
	}

}
