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
		g.add("zone", "purple_stained_glass_pane", "bad", 5, 44, 1, "place", s -> s.outside() && s.sameLevel() && s.grounded() && (!s.group() || s.close(60)), Zone::new);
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

		@Override
		protected void start() {
			ServerPlayer p = choose(players());
			level = p.level();
			double angle = random.nextDouble() * Math.PI * 2;
			Vec3 far = p.position().add(Math.sin(angle) * 28, 0, Math.cos(angle) * 28);
			at = new Vec3(far.x, surface(level, (int) Math.floor(far.x), (int) Math.floor(far.z)), far.z);
			way = angle + Math.PI;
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

	// ------------------------------------------------------------------ zone

	private static final class Zone extends Run {
		private Vec3 middle;
		private ServerLevel level;

		/** The client draws the wall with the same formula. */
		static double radius(double part) {
			double t = Math.clamp((part - 0.12) / 0.78, 0, 1);
			return 44 + (4 - 44) * t;
		}

		@Override
		protected void warn(int left) {
			if (middle != null) return;
			ServerPlayer p = choose(players());
			level = p.level();
			BlockPos spot = spot(p, 14, 26);
			middle = spot == null ? p.position() : center(spot);
			data.put("spot", at(middle));
			match.markDirty();
		}

		@Override
		protected void tick(ServerPlayer p) {
			if (middle == null || p.level() != level || !every(20)) return;
			double over = p.position().subtract(middle).horizontalDistance() - radius(time / (double) length);
			if (over < 0) return;
			count(p, 1);
			sound(p, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.6F, 1.6F);
			particles(p.level(), ParticleTypes.ELECTRIC_SPARK, p.position().add(0, 1, 0), 24, 0.4, 0.3);
			show(p, "zap", new CompoundTag());
			deadly(p, 2 + time / 160.0);
		}

		@Override
		protected void stop() {
			if (middle != null && time >= length) each(p -> {
				if (p.level() == level && p.position().subtract(middle).horizontalDistance() < 6) reward(p, 3);
			});
		}
	}

	// ------------------------------------------------------------------ crumbling floor

	/** Whatever you stand on is gone a moment later. Everything comes back in the end. */
	private static final class CrumblingFloor extends Run {
		private static final int DEEP = 7;

		private record Loose(ServerLevel level, BlockPos pos, int at) {
		}

		private final Map<BlockPos, Loose> loose = new LinkedHashMap<>();
		private final Map<UUID, Vec3> top = new HashMap<>();

		@Override
		protected void tick(ServerPlayer p) {
			Vec3 best = top.get(p.getUUID());
			if (best != null && p.getY() < best.y - 3.5 && inHole(p)) {
				lift(p, best);
				sound(p, SoundEvents.PLAYER_BIG_FALL, 1, 0.7F);
				deadly(p, 9 + 4 * count(p, 1));
				return;
			}
			if (!p.onGround()) return;
			if (!inHole(p)) top.put(p.getUUID(), p.position());
			if (time < 10 || left() < 25) return;
			for (double x : new double[]{-0.3, 0.3}) for (double z : new double[]{-0.3, 0.3}) {
				BlockPos pos = BlockPos.containing(p.getX() + x, p.getY() - 0.2, p.getZ() + z);
				if (loose.containsKey(pos) || !natural(p.level().getBlockState(pos))) continue;
				loose.put(pos, new Loose(p.level(), pos, time + (power > 1 ? 7 : power < 1 ? 16 : 11)));
				particles(p.level(), dust(p.level().getBlockState(pos)), Vec3.atCenterOf(pos).add(0, 0.55, 0), 6, 0.25, 0.02);
			}
		}

		private boolean inHole(ServerPlayer p) {
			for (int y = 0; y <= DEEP; y++) if (loose.containsKey(p.blockPosition().above(y))) return true;
			return false;
		}

		/** Back to the last safe place, or to the next one that still stands. */
		private void lift(ServerPlayer p, Vec3 best) {
			BlockPos spot = standable(p.level(), BlockPos.containing(best)) ? BlockPos.containing(best) : spot(p.level(), BlockPos.containing(best), 2, 12);
			Vec3 to = spot == null ? best.add(0, 1, 0) : center(spot);
			p.teleportTo(p.level(), to.x, to.y, to.z, Set.of(), p.getYRot(), p.getXRot(), true);
			p.fallDistance = 0;
			softLanding(p, 60);
		}

		@Override
		protected void tick() {
			for (Loose l : loose.values()) {
				if (l.at != time) continue;
				BlockState state = l.level.getBlockState(l.pos);
				particles(l.level, dust(state), Vec3.atCenterOf(l.pos), 14, 0.35, 0.05);
				sound(l.level, Vec3.atCenterOf(l.pos), named("block.gravel.break"), 0.7F, 0.7F);
				for (int y = 0; y < DEEP; y++) {
					BlockPos pos = l.pos.below(y);
					BlockState below = l.level.getBlockState(pos);
					if (!natural(below)) break;
					match.temp.put(l.level, pos, Blocks.AIR.defaultBlockState(), left() + 12);
				}
			}
		}

		@Override
		protected void stop() {
			for (ServerPlayer p : match.online()) {
				Vec3 best = top.get(p.getUUID());
				if (best != null && p.isAlive() && p.getY() < best.y - 0.5 && inHole(p)) {
					p.teleportTo(p.level(), best.x, best.y + 1, best.z, Set.of(), p.getYRot(), p.getXRot(), true);
					p.fallDistance = 0;
				}
				softLanding(p, 60);
			}
			for (Loose l : loose.values()) for (int y = 0; y < DEEP; y++) match.temp.back(l.level, l.pos.below(y));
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

	/** Radius of the zone for a part of its time, used by both sides. */
	public static double zone(double part) {
		return Zone.radius(part);
	}
}
