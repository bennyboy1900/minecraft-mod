package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.level.levelgen.Heightmap;

/** Events in which the world itself plays along. */
final class WorldEvents {
	private WorldEvents() {
	}

	static List<EventDef> list() {
		Group g = new Group("world");
		g.add("frozen_ground", "packed_ice", "mixed", 3, 40, 1, "ground floor", s -> !s.nether() && s.grounded(), FrozenGround::new);
		g.add("meteor_shower", "fire_charge", "bad", 7, 26, 1, "sky place", Scene::anyOutside, MeteorShower::new);
		g.add("acid_rain", "lime_dye", "bad", 8, 34, 1, "weather sky", s -> s.overworld() && s.anyOutside(), AcidRain::new);
		g.add("dense_fog", "gray_dye", "bad", 4, 40, 1, "fog", s -> !s.end(), DenseFog::new);
		g.add("time_lapse", "daylight_detector", "mixed", 3, 24, 0.9, "clock", Scene::overworld, TimeLapse::new);
		g.add("beanstalk", "wheat_seeds", "good", 3, 60, 1, "blocks place", s -> s.outside() && s.grounded(), Beanstalk::new);
		g.add("fish_rain", "cod", "good", 3, 25, 1, "sky", Scene::anyOutside, FishRain::new);
		g.add("earthquake", "cracked_stone_bricks", "bad", 6, 20, 1, "ground push camera", s -> s.grounded() && !s.end(), Earthquake::new);
		g.add("geysers", "prismarine_crystals", "mixed", 4, 34, 1, "push", s -> s.grounded() && !s.end(), Geysers::new);
		g.add("xray_floor", "glass", "good", 3, 40, 1, "floor", s -> !s.end(), XrayFloor::new);
		g.add("ore_bloom", "raw_gold", "good", 4, 20, 1.3, "blocks", s -> s.players().stream().anyMatch(p -> p.getY() < 45 && p.level().dimension() == net.minecraft.world.level.Level.OVERWORLD), OreBloom::new);
		g.add("disco_floor", "jukebox", "mixed", 4, 44, 1, "floor light", s -> s.grounded(), DiscoFloor::new);
		g.add("chunk_shuffle", "crafting_table", "mixed", 5, 45, 0.8, "blocks place ground", ChunkEvents::possible, ChunkEvents.Shuffle::new);
		g.add("chunk_delete", "structure_void", "bad", 15, 3, 0.8, "blocks place ground", ChunkEvents::possible, ChunkEvents.Delete::new);
		g.add("anvil_rain", "chipped_anvil", "bad", 5, 28, 1, "sky", Scene::anyOutside, FallingEvents.AnvilRain::new);
		g.add("tnt_snake", "tnt", "bad", 5, 30, 1, "push place", s -> !s.end(), FallingEvents.TntSnake::new);
		g.add("healing_rain", "ghast_tear", "good", 2, 20, 1, "weather health", s -> true, ClassicEvents.HealingRain::new);
		g.add("total_darkness", "sculk", "bad", 4, 22, 0.9, "light fog", s -> !s.end(), ClassicEvents.TotalDarkness::new);
		g.add("web_trap", "cobweb", "bad", 2, 12, 0.9, "blocks", s -> s.grounded() && !s.end(), ClassicEvents.WebTrap::new);
		g.add("chicken_rain", "feather", "good", 2, 24, 1, "sky", Scene::anyOutside, ClassicEvents.ChickenRain::new);
		return g.list;
	}

	/** Ice creeps out from under every foot. Water freezes, mobs get stiff, fire goes out. */
	private static final class FrozenGround extends Run {
		@Override
		protected void tick(ServerPlayer player) {
			ServerLevel level = player.level();
			int radius = Math.min(5, 1 + time / 30);
			if (every(3)) for (int i = 0; i < 26; i++) {
				double a = random.nextDouble() * Math.PI * 2;
				double r = Math.sqrt(random.nextDouble()) * radius;
				BlockPos column = BlockPos.containing(player.getX() + Math.sin(a) * r, player.getY(), player.getZ() + Math.cos(a) * r);
				for (int y = 2; y >= -4; y--) {
					BlockPos pos = column.above(y);
					BlockState state = level.getBlockState(pos);
					if (state.isAir()) continue;
					if (state.is(Blocks.FIRE)) level.removeBlock(pos, false);
					if (state.is(Blocks.WATER)) {
						if (level.getBlockState(pos.above()).isAir()) place(level, pos, Blocks.FROSTED_ICE.defaultBlockState(), left() + 60 + random.nextInt(60));
						break;
					}
					if (!natural(state) || !level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) {
						if (state.getCollisionShape(level, pos).isEmpty()) continue;
						break;
					}
					place(level, pos, (r > radius - 1 ? Blocks.ICE : random.nextInt(4) == 0 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE).defaultBlockState(), left() + 40 + random.nextInt(80));
					if (random.nextInt(4) == 0) particles(level, ParticleTypes.SNOWFLAKE, Vec3.atCenterOf(pos).add(0, 0.7, 0), 3, 0.3, 0.01);
					break;
				}
			}
			if (every(12)) sound(player, named("block.glass.step"), 0.5F, 0.6F + random.nextFloat() * 0.4F);
			if (every(20)) for (Mob mob : mobs(level, player.position(), 6)) {
				mob.setTicksFrozen(Math.min(300, mob.getTicksFrozen() + 60));
				mob.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1, false, false));
			}
		}
	}

	/** Every meteor marks its target first. What cools down in the crater is worth the walk. */
	private static final class MeteorShower extends Run {
		private record Impact(ServerLevel level, BlockPos pos, int at) {
		}

		private final List<Impact> impacts = new ArrayList<>();

		@Override
		protected void tick() {
			if (left() > 70 && every((int) Math.max(8, 18 / power))) {
				ServerPlayer near = choose(players());
				if (near.level().canSeeSky(near.blockPosition().above())) {
					double a = random.nextDouble() * Math.PI * 2;
					double r = random.nextInt(4) == 0 ? random.nextDouble() * 3 : 5 + random.nextDouble() * 22;
					int x = (int) (near.getX() + Math.sin(a) * r);
					int z = (int) (near.getZ() + Math.cos(a) * r);
					BlockPos pos = new BlockPos(x, surface(near.level(), x, z), z);
					Impact impact = new Impact(near.level(), pos, time + 46);
					impacts.add(impact);
					CompoundTag tag = at(center(pos));
					tag.putInt("ticks", 46);
					showAll("meteor", tag);
					sound(near.level(), center(pos).add(0, 14, 0), SoundEvents.FIREWORK_ROCKET_LAUNCH, 3, 0.5F);
				}
			}
			for (Impact i : List.copyOf(impacts)) {
				if (i.at > time) continue;
				impacts.remove(i);
				hit(i);
			}
		}

		private void hit(Impact i) {
			Vec3 at = center(i.pos);
			farParticles(i.level, ParticleTypes.EXPLOSION_EMITTER, at, 1, 0, 0);
			farParticles(i.level, ParticleTypes.LAVA, at, 24, 1, 0.2);
			farParticles(i.level, ParticleTypes.CAMPFIRE_COSY_SMOKE, at, 14, 0.8, 0.05);
			sound(i.level, at, SoundEvents.GENERIC_EXPLODE.value(), 3, 0.7F);
			for (int x = -2; x <= 2; x++) {
				for (int z = -2; z <= 2; z++) {
					if (x * x + z * z > 5 || random.nextInt(4) == 0) continue;
					BlockPos pos = i.pos.offset(x, -1, z);
					if (natural(i.level.getBlockState(pos))) place(i.level, pos, (random.nextInt(3) == 0 ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE).defaultBlockState(), 20 * 60);
				}
			}
			BlockState ore = switch (random.nextInt(12)) {
				case 0 -> Blocks.DIAMOND_ORE.defaultBlockState();
				case 1, 2 -> Blocks.GOLD_ORE.defaultBlockState();
				case 3 -> Blocks.EMERALD_ORE.defaultBlockState();
				case 4, 5 -> Blocks.OBSIDIAN.defaultBlockState();
				default -> Blocks.IRON_ORE.defaultBlockState();
			};
			if (i.level.getBlockState(i.pos).canBeReplaced()) i.level.setBlockAndUpdate(i.pos, ore);
			for (Entity e : i.level.getEntities((Entity) null, AABB.ofSize(at, 9, 7, 9))) {
				double distance = e.position().distanceTo(at);
				if (distance > 4.5 || e instanceof ItemEntity) continue;
				push(e, e.position().subtract(at).normalize().scale(1.1).add(0, 0.5, 0));
				double damage = (4.8 - distance) * 2.4 * power;
				if (e instanceof ServerPlayer p) hurtBy(p, i.level.damageSources().explosion(null, null), damage);
				else if (e instanceof LivingEntity living) living.hurtServer(i.level, i.level.damageSources().explosion(null, null), (float) damage * 2);
			}
			match.online().stream().filter(p -> p.level() == i.level && p.distanceToSqr(at) < 900).forEach(p -> show(p, "shake", new CompoundTag()));
		}
	}

	private static final class AcidRain extends Run {
		private boolean before;

		@Override
		protected void warn(int left) {
			if (left == 159) before = match.server.overworld().isRaining();
			if (left == 100) match.server.setWeatherParameters(0, 20 * 120, true, false);
			if (left % 40 == 0) each(p -> sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 1, 0.5F));
		}

		private boolean wet(ServerPlayer p) {
			return p.level().canSeeSky(p.blockPosition().above((int) Math.ceil(p.getBbHeight())));
		}

		@Override
		protected void tick(ServerPlayer player) {
			ServerLevel level = player.level();
			if (every(9)) {
				// It hisses all around.
				BlockPos pos = player.blockPosition().offset(random.nextInt(17) - 8, 0, random.nextInt(17) - 8);
				Vec3 at = new Vec3(pos.getX() + 0.5, surface(level, pos.getX(), pos.getZ()) + 0.1, pos.getZ() + 0.5);
				sound(level, at, SoundEvents.LAVA_EXTINGUISH, 0.18F, 1.7F + 0.3F * random.nextFloat());
			}
			if (!wet(player) || !every(30)) return;
			ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
			sound(player, SoundEvents.FIRE_EXTINGUISH, 0.4F, 1.6F);
			if (!helmet.isEmpty() && helmet.isDamageableItem()) helmet.hurtAndBreak(4, player, EquipmentSlot.HEAD);
			else punish(player, 1.5, 0.2);
		}

		@Override
		protected void tick() {
			if (every(30)) each(p -> monsters(p.level(), p.position(), 24).forEach(m -> {
				if (p.level().canSeeSky(m.blockPosition().above())) m.hurtServer(p.level(), p.damageSources().magic(), 2);
			}));
		}

		@Override
		protected void stop() {
			if (!before) match.server.setWeatherParameters(20 * 600, 0, false, false);
		}
	}

	/** Shapes in the fog. Most of them are nothing. */
	private static final class DenseFog extends Run {
		@Override
		protected void tick() {
			if (!every(70)) return;
			each(p -> {
				Vec3 at = p.position().subtract(p.getLookAngle().multiply(1, 0, 1).normalize().scale(6));
				SoundEvent noise = choose(List.of(SoundEvents.ENDERMAN_STARE, SoundEvents.WITCH_CELEBRATE, SoundEvents.GHAST_WARN, SoundEvents.CREEPER_PRIMED, SoundEvents.CHEST_OPEN));
				p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(net.minecraft.core.Holder.direct(noise), SoundSource.AMBIENT, at.x, at.y, at.z, 0.6F, 0.7F, random.nextLong()));
				if (random.nextInt(3) == 0) {
					BlockPos spot = spot(p, 7, 10);
					if (spot != null) spawn(EntityTypes.HUSK, p.level(), center(spot), m -> m.setTarget(p));
				}
			});
		}

		/** The fog hides both sides. */
		@Override
		protected double visibility(ServerPlayer player) {
			return 0.45;
		}
	}

	/** Two days in twenty seconds. Fields ripen, shadows race. */
	private static final class TimeLapse extends Run {
		static void rate(net.minecraft.server.MinecraftServer server, float rate) {
			var clock = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.WORLD_CLOCK).getOrThrow(WorldClocks.OVERWORLD);
			server.clockManager().setRate(clock, rate);
		}

		@Override
		protected void start() {
			rate(match.server, 75);
		}

		@Override
		protected void tick(ServerPlayer player) {
			ServerLevel level = player.level();
			for (int i = 0; i < 60; i++) {
				BlockPos pos = player.blockPosition().offset(random.nextInt(33) - 16, random.nextInt(13) - 6, random.nextInt(33) - 16);
				BlockState state = level.getBlockState(pos);
				if ((state.getBlock() instanceof CropBlock || state.getBlock() instanceof SaplingBlock || state.getBlock() instanceof StemBlock || state.is(Blocks.SUGAR_CANE)) && state.isRandomlyTicking()) {
					for (int k = 0; k < 6 && level.getBlockState(pos).is(state.getBlock()); k++) level.getBlockState(pos).randomTick(level, pos, random);
					particles(level, ParticleTypes.HAPPY_VILLAGER, Vec3.atCenterOf(pos), 3, 0.3, 0);
				}
			}
			if (every(20)) level.getEntitiesOfClass(AgeableMob.class, player.getBoundingBox().inflate(16)).forEach(a -> {
				if (a.isBaby()) a.ageUp(120, true);
			});
			if (every(4)) sound(player, SoundEvents.NOTE_BLOCK_HAT.value(), 0.3F, time % 8 == 0 ? 1 : 1.3F);
		}

		@Override
		protected void stop() {
			rate(match.server, 1);
		}
	}

	private static final class Beanstalk extends Run {
		private static final int HEIGHT = 26;
		private BlockPos root;
		private ServerLevel level;
		private boolean opened;

		@Override
		protected void start() {
			ServerPlayer p = players().getFirst();
			level = p.level();
			root = spot(p, 3, 6);
			if (root == null) root = p.blockPosition().relative(p.getDirection(), 2);
			data.put("spot", at(center(root.above(HEIGHT + 2))));
		}

		@Override
		protected void tick() {
			int y = time - 5;
			if (y >= 0 && y <= HEIGHT) {
				int stay = length - time + 60;
				double a = y * 0.42;
				BlockPos trunk = root.above(y);
				place(level, trunk, Blocks.MOSS_BLOCK.defaultBlockState(), stay);
				for (Direction side : Direction.Plane.HORIZONTAL) {
					place(level, trunk.relative(side), Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(side.getOpposite()), true), stay);
				}
				BlockPos leaf = BlockPos.containing(root.getX() + 0.5 + Math.sin(a) * 2.2, root.getY() + y, root.getZ() + 0.5 + Math.cos(a) * 2.2);
				if (y > 2 && y % 2 == 0) {
					place(level, leaf, state("azalea_leaves"), stay);
					if (y % 4 == 0) place(level, leaf.above(), state("flowering_azalea_leaves"), stay);
				}
				particles(level, ParticleTypes.HAPPY_VILLAGER, Vec3.atCenterOf(trunk), 10, 0.8, 0);
				if (y % 2 == 0) sound(level, Vec3.atCenterOf(trunk), SoundEvents.BONE_MEAL_USE, 2, 0.7F + y * 0.03F);
				if (y == HEIGHT) crown(stay);
			}
		}

		private void crown(int stay) {
			for (int x = -4; x <= 4; x++) {
				for (int z = -4; z <= 4; z++) {
					double r = Math.hypot(x, z);
					if (r > 4.3 || Math.abs(x) + Math.abs(z) == 1) continue;
					place(level, root.offset(x, HEIGHT, z), (r > 3.4 ? state("flowering_azalea_leaves") : Blocks.MOSS_BLOCK.defaultBlockState()), stay);
				}
			}
			place(level, root.offset(2, HEIGHT + 1, 2), Blocks.ENDER_CHEST.defaultBlockState(), stay);
			farParticles(level, ParticleTypes.FIREWORK, Vec3.atCenterOf(root.above(HEIGHT + 2)), 60, 1, 0.2);
		}

		@Override
		protected void tick(ServerPlayer player) {
			softLanding(player, 40);
			if (hasWon(player) || time < 40 || player.level() != level || player.getY() < root.getY() + HEIGHT + 0.9 || player.position().distanceTo(center(root.above(HEIGHT + 1))) > 6) return;
			if (!opened) {
				opened = true;
				for (int i = 0; i < 5; i++) spawn(EntityTypes.RABBIT, level, center(root.offset(random.nextInt(5) - 2, HEIGHT + 1, random.nextInt(5) - 2)), r -> {
				});
			}
			reward(player, 3);
			winnersOnTop.add(player.getUUID());
			number(player, 1);
		}

		private final Set<UUID> winnersOnTop = new HashSet<>();

		@Override
		protected boolean hasWon(ServerPlayer player) {
			return winnersOnTop.contains(player.getUUID());
		}

		@Override
		protected void stop() {
			each(p -> {
				softLanding(p, 160);
				if (p.getY() > root.getY() + 6) p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 240, 0, false, false));
			});
		}
	}

	private static final class FishRain extends Run {
		private int count;

		@Override
		protected void tick() {
			if (!every(3) || left() < 20) return;
			ServerPlayer p = choose(players());
			if (!p.level().canSeeSky(p.blockPosition().above()) || count > 110) return;
			Vec3 at = new Vec3(p.getX() + random.nextGaussian() * 6, p.getY() + 20, p.getZ() + random.nextGaussian() * 6);
			EntityType<? extends Mob> type = random.nextInt(30) == 0 ? EntityTypes.DOLPHIN : choose(List.of(EntityTypes.COD, EntityTypes.SALMON, EntityTypes.TROPICAL_FISH, EntityTypes.COD, EntityTypes.PUFFERFISH));
			count++;
			spawn(type, p.level(), at, f -> f.setDeltaMovement(random.nextGaussian() * 0.1, -0.6, random.nextGaussian() * 0.1));
			particles(p.level(), ParticleTypes.SPLASH, at.add(0, -16, 0), 10, 1, 0.1);
			if (count % 4 == 0) sound(p.level(), at.add(0, -18, 0), SoundEvents.COD_FLOP, 1.5F, 0.8F + random.nextFloat() * 0.5F);
			// The best catch of the day.
			if (count % 28 == 0) drop(p.level(), at, Gifts.roll(2, random));
		}
	}

	/** The ground heaves. Loose blocks jump up, monsters stumble, cracks show what lies below. */
	private static final class Earthquake extends Run {
		@Override
		protected void warn(int left) {
			if (left % 30 == 0) each(p -> {
				sound(p, SoundEvents.WARDEN_DIG, 1, 0.5F);
				show(p, "rumble", new CompoundTag());
			});
		}

		@Override
		protected void tick(ServerPlayer player) {
			ServerLevel level = player.level();
			double force = Math.sin(Math.PI * time / length) * power;
			if (every(5)) {
				sound(player, named("block.deepslate.break"), 1.2F, 0.4F);
				if (player.onGround()) push(player, new Vec3(random.nextGaussian() * 0.13 * force, random.nextInt(3) == 0 ? 0.24 : 0, random.nextGaussian() * 0.13 * force));
			}
			if (every(2)) for (int i = 0; i < 3; i++) {
				BlockPos column = player.blockPosition().offset((int) (random.nextGaussian() * 9), 0, (int) (random.nextGaussian() * 9));
				BlockPos top = ground(level, column.getX(), column.getZ(), player.getBlockY(), 6, 8);
				if (top == null) continue;
				BlockState state = level.getBlockState(top.below());
				particles(level, dust(state), center(top), 8, 0.4, 0.1);
				if (!natural(state) || !level.getBlockState(top).isAir() || top.below().distManhattan(player.blockPosition()) < 2 || match.temp.contains(level, top.below())) continue;
				FallingBlockEntity block = FallingBlockEntity.fall(level, top.below(), state);
				block.setDeltaMovement(random.nextGaussian() * 0.03, 0.35 + random.nextDouble() * 0.4 * force, random.nextGaussian() * 0.03);
				block.needsSync = true;
			}
			if (every(20)) mobs(level, player.position(), 16).forEach(m -> push(m, new Vec3(random.nextGaussian() * 0.3, 0.4, random.nextGaussian() * 0.3)));
		}
	}

	/** One after the other, always right in front of somebody. It bubbles first, then the jet breaks through. A free lift for the brave. */
	private static final class Geysers extends Run {
		private record Vent(ServerLevel level, BlockPos pos, int at) {
		}

		private final List<Vent> vents = new ArrayList<>();
		private int turn;

		@Override
		protected void tick() {
			if (left() > 60 && vents.isEmpty() && every((int) (16 / Math.sqrt(power)))) {
				ServerPlayer p = players().get(turn++ % players().size());
				// Whoever runs needs it a little further away, otherwise they are past it before it breaks out.
				double ahead = 3 + Math.min(8, p.getKnownMovement().horizontalDistance() * 30);
				BlockPos spot = spot(p, ahead, ahead + 2);
				if (spot != null) {
					vents.add(new Vent(p.level(), spot, time + 36));
					CompoundTag tag = at(center(spot));
					tag.putInt("ticks", 36);
					showAll("geyser_vent", tag);
				}
			}
			for (Vent v : List.copyOf(vents)) {
				Vec3 at = center(v.pos);
				int left = v.at - time;
				if (left > 0) {
					if (left % 3 == 0) particles(v.level, ParticleTypes.CLOUD, at, 3, 0.35, 0.03);
					if (left % 6 == 0) particles(v.level, ParticleTypes.SPLASH, at.add(0, 0.1, 0), 14, 0.35, 0.1);
					if (left == 30) sound(v.level, at, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 2, 0.6F);
					continue;
				}
				if (left < -14) {
					vents.remove(v);
					continue;
				}
				if (left == 0) sound(v.level, at, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 2, 0.7F);
				for (int y = 0; y < 9; y++) farParticles(v.level, y == 8 && left % 2 == 0 ? ParticleTypes.CLOUD : ParticleTypes.SPLASH, at.add(0, y * 1.05, 0), y == 8 ? 2 : 5, 0.35, 0.12);
				if (left != 0 && left != -5) continue;
				for (Entity e : v.level.getEntities((Entity) null, AABB.ofSize(at.add(0, 2, 0), 2.2, 5, 2.2))) {
					if (e instanceof ServerPlayer p && !match.isPlaying(p)) continue;
					push(e, new Vec3(0, 1.35, 0));
					e.clearFire();
					if (e instanceof ServerPlayer p) {
						softLanding(p, 120);
						if (left == 0) sound(p, SoundEvents.TRIDENT_RIPTIDE_1.value(), 0.8F, 1.2F);
					}
				}
				if (left == 0 && random.nextInt(3) == 0) release(EntityTypes.ITEM, v.level, at.add(0, 1, 0), i -> {
					i.setItem(Gifts.roll(1, random));
					i.setDeltaMovement(random.nextGaussian() * 0.15, 0.9, random.nextGaussian() * 0.15);
				});
			}
		}
	}

	/** The ground turns to glass and shows every cave and every vein, all the way down to the bedrock. */
	private static final class XrayFloor extends Run {
		private static final int RADIUS = 6, STAYS = 160, COLUMNS = 14;
		private final Map<Long, Integer> shown = new HashMap<>();
		private final List<BlockPos> order = new ArrayList<>();

		private static long column(ServerLevel level, int x, int z) {
			return ((long) x << 32 | z & 0xFFFFFFFFL) * 31 + level.dimension().hashCode();
		}

		@Override
		protected void start() {
			for (int x = -RADIUS; x <= RADIUS; x++) for (int z = -RADIUS; z <= RADIUS; z++) if (x * x + z * z <= RADIUS * RADIUS + 2) order.add(new BlockPos(x, 0, z));
			// It opens from the middle.
			order.sort(java.util.Comparator.comparingInt(p -> p.getX() * p.getX() + p.getZ() * p.getZ()));
		}

		@Override
		protected void tick(ServerPlayer player) {
			// Down there it is pitch black.
			if (every(20)) player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, false, false, false));
			if (!every(2) || left() < 20) return;
			ServerLevel level = player.level();
			int todo = COLUMNS;
			for (BlockPos p : order) {
				int x = player.getBlockX() + p.getX(), z = player.getBlockZ() + p.getZ();
				long key = column(level, x, z);
				if (shown.getOrDefault(key, 0) > time + 30) continue;
				shown.put(key, time + STAYS);
				open(level, x, player.getBlockY() + 1, z);
				if (--todo == 0) return;
			}
		}

		/** Everything ordinary in a column disappears. Only its surface stays as glass, and ores, liquids and what somebody built stay as they are. */
		private void open(ServerLevel level, int x, int top, int z) {
			BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, top, z);
			boolean covered = false;
			int ticks = Math.min(STAYS, left() + 2);
			for (int y = top; y > level.getMinY(); y--) {
				BlockState state = level.getBlockState(pos.setY(y));
				if (!natural(state) && !state.is(Blocks.TUFF) && !state.is(Blocks.DRIPSTONE_BLOCK) && !state.is(BlockTags.TERRACOTTA)) {
					if (state.isCollisionShapeFullBlock(level, pos)) covered = true;
					continue;
				}
				match.temp.paint(level, pos.immutable(), (covered ? Blocks.BARRIER : Blocks.GLASS).defaultBlockState(), ticks);
				covered = true;
			}
		}

		@Override
		protected void leave(ServerPlayer player) {
			player.removeEffect(MobEffects.NIGHT_VISION);
		}
	}

	private static final class OreBloom extends Run {
		private static final List<String> ORES = List.of("coal_ore", "iron_ore", "iron_ore", "copper_ore", "gold_ore", "lapis_ore", "redstone_ore", "iron_ore", "coal_ore", "gold_ore", "diamond_ore");

		@Override
		protected void tick(ServerPlayer player) {
			if (!every(10) || player.getY() > 60) return;
			ServerLevel level = player.level();
			for (int tries = 0; tries < 60; tries++) {
				BlockPos pos = player.blockPosition().offset(random.nextInt(15) - 7, random.nextInt(9) - 3, random.nextInt(15) - 7);
				BlockState state = level.getBlockState(pos);
				if (!state.is(BlockTags.BASE_STONE_OVERWORLD) || match.temp.contains(level, pos)) continue;
				boolean open = false;
				for (Direction d : Direction.values()) open |= level.getBlockState(pos.relative(d)).isAir();
				if (!open) continue;
				String ore = choose(ORES);
				level.setBlockAndUpdate(pos, state(state.is(Blocks.DEEPSLATE) ? "deepslate_" + ore : ore));
				particles(level, ParticleTypes.WAX_ON, Vec3.atCenterOf(pos), 16, 0.5, 0.2);
				sound(level, Vec3.atCenterOf(pos), named("block.amethyst_cluster.place"), 1.5F, 0.7F + random.nextFloat() * 0.6F);
				return;
			}
		}
	}

	/** Four colours, one beat. When the music stops, only the called colour is safe. */
	private static final class DiscoFloor extends Run {
		private static final List<String> COLORS = List.of("red", "yellow", "lime", "light_blue");
		private static final int ROUND = 100;
		private int seed;
		private int called;

		private int color(int x, int z) {
			return Math.floorMod(Objects.hash(Math.floorDiv(x, 2) * 31, Math.floorDiv(z, 2) * 17, seed) * 0x9E3779B9 >>> 13, COLORS.size());
		}

		@Override
		protected void tick() {
			int beat = time % ROUND;
			if (beat == 0 && left() > 70) {
				seed = random.nextInt();
				called = random.nextInt(4);
				data.putString("color", COLORS.get(called));
				data.putInt("change", match.runningTicks() + 80);
				match.markDirty();
			}
			if (beat < 80 && time % 10 == 0) {
				each(p -> {
					sound(p, time % 20 == 0 ? SoundEvents.NOTE_BLOCK_BASEDRUM.value() : SoundEvents.NOTE_BLOCK_SNARE.value(), 0.9F, 1);
					float[] tune = {1, 1.19F, 1.5F, 1.33F, 1.78F, 1.5F, 1.19F, 1.33F};
					sound(p, SoundEvents.NOTE_BLOCK_BIT.value(), 0.6F, tune[time / 10 % 8]);
					particles(p.level(), ParticleTypes.NOTE, p.position().add(random.nextGaussian() * 2, 2.2, random.nextGaussian() * 2), 1, 0, 1);
				});
			}
			if (every(5)) floor(beat < 80 ? -1 : called);
			if (beat == 80) each(p -> {
				BlockPos below = under(p);
				sound(p, SoundEvents.NOTE_BLOCK_BASS.value(), 1, 0.5F);
				if (color(below.getX(), below.getZ()) == called) {
					count(p, 1);
					particles(p.level(), ParticleTypes.HAPPY_VILLAGER, p.position().add(0, 1, 0), 12, 0.4, 0);
					sound(p, SoundEvents.EXPERIENCE_ORB_PICKUP, 1, 1.4F);
				} else {
					punish(p, 3, 0.8);
					launch(p, new Vec3(0, 0.6, 0));
				}
				gauge(p, number(p), (length + 30) / ROUND);
			});
		}

		private void floor(int only) {
			each(p -> {
				ServerLevel level = p.level();
				for (int x = -6; x <= 6; x++) {
					for (int z = -6; z <= 6; z++) {
						if (x * x + z * z > 38) continue;
						for (int y = 2; y >= -4; y--) {
							BlockPos pos = p.blockPosition().offset(x, y, z);
							if (level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() || !free(level, pos.above())) continue;
							int color = color(pos.getX(), pos.getZ());
							if (level.getBlockState(pos).isCollisionShapeFullBlock(level, pos)) {
								match.temp.paint(level, pos, state(only >= 0 && color != only ? "black_concrete" : COLORS.get(color) + "_concrete"), 14);
							}
							break;
						}
					}
				}
			});
		}

		@Override
		protected void stop() {
			if (time >= length) each(p -> {
				if (number(p) >= 3) reward(p, number(p) >= 4 ? 2 : 1);
			});
		}
	}

	static void normalClock(net.minecraft.server.MinecraftServer server) {
		clock(server, 1);
	}

	static void clock(net.minecraft.server.MinecraftServer server, float rate) {
		TimeLapse.rate(server, rate);
	}
}
