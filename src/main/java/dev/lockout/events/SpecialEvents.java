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
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.component.ResolvableProfile;

/** Rare moments. Most runs only see one or two of them. */
final class SpecialEvents {
	private SpecialEvents() {
	}

	static List<EventDef> list() {
		Group g = new Group("special");
		g.add("ufo", "beacon", "mixed", 8, 40, 1, "sky place push gravity", s -> s.outside() && s.grounded(), Ufo::new);
		g.add("black_hole", "dragon_egg", "bad", 8, 30, 1, "sky place push gravity", s -> s.outside(), BlackHole::new);
		g.add("titan", "netherite_boots", "bad", 7, 34, 1, "sky place push", s -> s.outside() && s.grounded(), Titan::new);
		g.add("kaiju_chicken", "cooked_chicken", "mixed", 7, 50, 1, "mobs place", s -> s.outside() && s.grounded(), KaijuChicken::new);
		g.add("sky_island", "grass_block", "good", 6, 60, 1, "blocks place gravity", s -> s.outside() && s.sameLevel(), SkyIsland::new);
		g.add("shadow", "echo_shard", "bad", 6, 45, 1, "mobs card", s -> s.grounded(), Shadow::new);
		g.add("snail", "nautilus_shell", "bad", 5, 8, 1.2, "card", s -> s.grounded() && !s.end(), Snail.Arrival::new);
		g.add("hunter", "compass", "bad", 5, 8, 1.2, "card", s -> s.grounded() && !s.end(), Hunter.Arrival::new);
		return g.list;
	}

	/** Hovers in, takes cows and careless players on board for a moment and pays for the visit. */
	private static final class Ufo extends Run {
		private static final double HEIGHT = 24;
		private ServerLevel level;
		private Vec3 pos;
		private ServerPlayer target;
		private int aboard = -1;

		@Override
		protected void warn(int left) {
			if (left % 40 == 0) each(p -> sound(p, SoundEvents.BEACON_AMBIENT, 2, 0.5F));
		}

		@Override
		protected void start() {
			target = choose(players());
			level = target.level();
			pos = target.position().add(Vec3.directionFromRotation(0, target.getYRot() + 20).scale(75)).add(0, HEIGHT + 14, 0);
			send();
		}

		private void send() {
			CompoundTag tag = at(pos);
			tag.putBoolean("beam", time > 60 && left() > 60);
			showAll("ufo", tag);
		}

		@Override
		protected void tick() {
			if (!target.isAlive() || target.level() != level) target = players().stream().filter(p -> p.level() == level).findFirst().orElse(target);
			Vec3 goal = left() > 60 ? new Vec3(target.getX(), level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, target.getBlockX(), target.getBlockZ()) + HEIGHT, target.getZ())
					: pos.add(6, 4, 5);
			Vec3 way = goal.subtract(pos);
			pos = pos.add(way.normalize().scale(Math.min(way.length(), time < 60 ? 1.6 : left() < 60 ? 2.4 : 0.2)));
			if (every(2)) send();
			if (every(14)) sound(level, pos.add(0, -14, 0), SoundEvents.BEACON_AMBIENT, 3, 1.6F);
			if (time < 60 || left() <= 60) return;
			for (Entity e : level.getEntities((Entity) null, new AABB(pos.x - 3.4, pos.y - HEIGHT - 6, pos.z - 3.4, pos.x + 3.4, pos.y, pos.z + 3.4))) {
				if (e.isSpectator() || e instanceof ServerPlayer p && !match.isPlaying(p)) continue;
				double rise = e instanceof ServerPlayer p ? p.getKnownMovement().y : e.getDeltaMovement().y;
				double speed = rise < 0.42 ? 0.13 : 0;
				Vec3 in = new Vec3(pos.x - e.getX(), 0, pos.z - e.getZ()).scale(0.03);
				push(e, in.add(0, speed, 0));
				if (e instanceof ServerPlayer p) {
					p.fallDistance = 0;
					softLanding(p, 160);
				}
				if (e.getY() < pos.y - 4) continue;
				if (e instanceof ServerPlayer p) probe(p);
				else if (e instanceof Mob mob && !(mob instanceof net.minecraft.world.entity.monster.Enemy)) {
					// Cows are what they came for.
					particles(level, ParticleTypes.END_ROD, e.position(), 40, 0.4, 0.2);
					mob.discard();
					level.playSound(null, e.blockPosition(), SoundEvents.PLAYER_TELEPORT, SoundSource.AMBIENT, 2, 0.6F);
					drop(level, pos.add(0, -3, 0), Gifts.roll(2, random));
				}
			}
		}

		/** A friendly examination: strange lights, a present, a gentle way back down. */
		private void probe(ServerPlayer p) {
			launch(p, new Vec3(random.nextGaussian() * 0.5, -0.1, random.nextGaussian() * 0.5 + 0.8));
			p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 200, 0, false, false));
			p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0, false, false));
			show(p, "blink", new CompoundTag());
			sound(p, SoundEvents.PLAYER_TELEPORT, 1, 0.6F);
			if (!hasWon(p)) {
				say(p, "probe");
				win(p, 3);
				length = Math.max(length, time + 61);
			}
		}

		@Override
		protected void stop() {
			each(p -> softLanding(p, 200));
		}
	}

	/** Grows, pulls, swallows. Hold on to something, sneaking helps. At the end it gives everything back. */
	private static final class BlackHole extends Run {
		private ServerLevel level;
		private Vec3 pos;
		private int swallowed;

		@Override
		protected void warn(int left) {
			if (pos == null) {
				ServerPlayer p = choose(players());
				level = p.level();
				double a = Math.toRadians(-p.getYRot()) + (random.nextDouble() - 0.5);
				int x = (int) (p.getX() + Math.sin(a) * 18);
				int z = (int) (p.getZ() + Math.cos(a) * 18);
				pos = new Vec3(x, Math.max(surface(level, x, z), p.getY()) + 13, z);
				data.put("spot", at(pos));
				match.markDirty();
			}
			if (left % 30 == 0) sound(level, pos, SoundEvents.WARDEN_HEARTBEAT, 6, 0.5F);
		}

		@Override
		protected void tick() {
			double grow = Math.min(1, time / 200.0) * Math.min(1, left() / 30.0);
			double reach = 12 + 26 * grow;
			for (Entity e : level.getEntities((Entity) null, AABB.ofSize(pos, reach * 2, reach * 2, reach * 2))) {
				if (e.isSpectator() || e instanceof ServerPlayer p && !match.isPlaying(p)) continue;
				Vec3 way = pos.subtract(e.position());
				double distance = way.length();
				if (distance > reach) continue;
				double pull = 0.16 * grow * (1 - distance / reach) * Math.min(1.3, power);
				if (e instanceof ServerPlayer p) {
					// Shelter: a roof breaks the pull almost completely.
					if (!level.canSeeSky(p.blockPosition().above())) pull *= 0.2;
					if (p.isShiftKeyDown() && p.onGround()) pull *= 0.3;
					softLanding(p, 200);
					p.fallDistance = 0;
					if (distance < 3) spit(p);
				} else {
					pull *= 2;
					if (distance < 2 && !(e instanceof LivingEntity)) {
						if (e instanceof ItemEntity item && !item.getItem().isEmpty()) kept.add(item.getItem().copy());
						e.discard();
						swallowed++;
						continue;
					}
				}
				push(e, way.normalize().scale(pull).add(0, pull > 0.05 ? 0.035 : 0, 0));
			}
			// Loose ground takes off. The holes are only borrowed.
			if (every(3) && grow > 0.2) for (int i = 0; i < 4; i++) {
				double a = random.nextDouble() * Math.PI * 2;
				double r = random.nextDouble() * 14 * grow;
				int x = (int) (pos.x + Math.sin(a) * r);
				int z = (int) (pos.z + Math.cos(a) * r);
				BlockPos top = new BlockPos(x, surface(level, x, z) - 1, z);
				BlockState state = level.getBlockState(top);
				if (!natural(state)) continue;
				place(level, top, Blocks.AIR.defaultBlockState(), left() + 60 + random.nextInt(80));
				CompoundTag tag = at(Vec3.atCenterOf(top));
				tag.putInt("block", Block.getId(state));
				showAll("debris", tag);
			}
			if (every(20)) sound(level, pos, SoundEvents.PORTAL_AMBIENT, 6, 0.5F);
		}

		private final List<ItemStack> kept = new ArrayList<>();

		private void spit(ServerPlayer p) {
			double a = random.nextDouble() * Math.PI * 2;
			launch(p, new Vec3(Math.sin(a) * 2, 0.8, Math.cos(a) * 2));
			hurtBy(p, p.damageSources().magic(), 5 * power);
			p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 120, 0, false, false));
			sound(p, SoundEvents.PLAYER_TELEPORT, 1, 0.4F);
			show(p, "blink", new CompoundTag());
		}

		@Override
		protected void stop() {
			if (level == null) return;
			farParticles(level, ParticleTypes.EXPLOSION_EMITTER, pos, 3, 1, 0);
			farParticles(level, ParticleTypes.END_ROD, pos, 200, 0.5, 0.8);
			sound(level, pos, SoundEvents.WARDEN_SONIC_BOOM, 8, 0.6F);
			for (int i = 0; i < 6 * players().size(); i++) kept.add(Gifts.roll(random.nextInt(5) == 0 ? 3 : 2, random));
			for (ItemStack stack : kept) release(EntityTypes.ITEM, level, pos, i -> {
				i.setItem(stack);
				i.setDeltaMovement(random.nextGaussian() * 0.35, random.nextDouble() * 0.3, random.nextGaussian() * 0.35);
			});
			kept.clear();
			each(p -> softLanding(p, 200));
		}
	}

	/** Something very large walks past. The next step is always marked on the ground. */
	private static final class Titan extends Run {
		private ServerLevel level;
		private Vec3 walk;
		private Vec3 pos;
		private int step;
		private int done;
		private Vec3 mark;

		@Override
		protected void warn(int left) {
			if (left % 35 == 0) each(p -> {
				sound(p, SoundEvents.WARDEN_STEP, 2, 0.4F);
				show(p, "step", new CompoundTag());
			});
		}

		@Override
		protected void start() {
			ServerPlayer p = choose(players());
			level = p.level();
			double a = random.nextDouble() * Math.PI * 2;
			walk = new Vec3(Math.sin(a), 0, Math.cos(a));
			pos = p.position().subtract(walk.scale(42));
			next();
		}

		private void next() {
			step++;
			// It drifts towards the nearest player, but turns slowly.
			ServerPlayer near = players().stream().filter(p -> p.level() == level).min(Comparator.comparingDouble(p -> p.position().distanceToSqr(pos))).orElse(null);
			if (near != null) walk = walk.scale(2.2).add(near.position().subtract(pos).multiply(1, 0, 1).normalize()).normalize();
			pos = pos.add(walk.scale(11));
			Vec3 side = new Vec3(walk.z, 0, -walk.x).scale(step % 2 == 0 ? 3.6 : -3.6);
			int x = (int) (pos.x + side.x);
			int z = (int) (pos.z + side.z);
			mark = new Vec3(x + 0.5, surface(level, x, z), z + 0.5);
			done = time + 44;
			CompoundTag tag = at(mark);
			tag.putInt("ticks", 44);
			tag.putDouble("yaw", Math.atan2(walk.x, walk.z));
			showAll("foot", tag);
		}

		@Override
		protected void tick() {
			if (time < done) return;
			for (int i = 0; i < 40; i++) {
				double a = i * Math.PI / 20;
				Vec3 rim = mark.add(Math.sin(a) * 4.5, 0.2, Math.cos(a) * 4.5);
				farParticles(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, rim, 1, 0.3, 0.03);
			}
			farParticles(level, dust(level.getBlockState(BlockPos.containing(mark).below())), mark, 160, 3, 0.5);
			sound(level, mark, SoundEvents.MACE_SMASH_GROUND_HEAVY, 8, 0.5F);
			sound(level, mark, SoundEvents.GENERIC_EXPLODE.value(), 5, 0.4F);
			for (int x = -4; x <= 4; x++) for (int z = -5; z <= 5; z++) {
				if (x * x / 14.0 + z * z / 25.0 > 1) continue;
				Vec3 at = mark.add(new Vec3(x, 0, z).yRot((float) Math.atan2(walk.x, walk.z)));
				BlockPos top = new BlockPos((int) Math.floor(at.x), surface(level, (int) Math.floor(at.x), (int) Math.floor(at.z)) - 1, (int) Math.floor(at.z));
				BlockState state = level.getBlockState(top);
				if (natural(state) && Math.abs(top.getY() - mark.y) < 4) {
					place(level, top, Blocks.AIR.defaultBlockState(), 20 * 40);
					if (natural(level.getBlockState(top.below()))) place(level, top.below(), Blocks.COARSE_DIRT.defaultBlockState(), 20 * 40);
				}
			}
			for (Entity e : level.getEntities((Entity) null, AABB.ofSize(mark, 26, 12, 26))) {
				double distance = e.position().subtract(mark).horizontalDistance();
				if (e instanceof ItemEntity) continue;
				Vec3 away = e.position().subtract(mark).multiply(1, 0, 1).normalize();
				if (distance < 4.6) {
					if (e instanceof ServerPlayer p) hurtBy(p, p.damageSources().anvil(p), 11 * power);
					else if (e instanceof LivingEntity living) living.hurtServer(level, level.damageSources().generic(), 30);
					push(e, away.scale(1.2).add(0, 0.7, 0));
				} else if (e.onGround()) push(e, away.scale(0.3).add(0, 0.55, 0));
			}
			match.online().stream().filter(p -> p.level() == level && p.distanceToSqr(mark) < 3600).forEach(p -> show(p, "shake", new CompoundTag()));
			// Whatever sticks to the sole falls off.
			for (int i = 0; i < 2; i++) drop(level, mark.add(random.nextGaussian() * 3, 5, random.nextGaussian() * 3), Gifts.roll(2, random));
			if (left() > 50) next();
			else endNow();
		}
	}

	/** Fifteen times the size, the same small brain. Its eggs tick. */
	private static final class KaijuChicken extends Run {
		private record Egg(Vec3 pos, int at) {
		}

		private Chicken chicken;
		private ServerLevel level;
		private int hits;
		private int jump = 60;
		private final List<Egg> eggs = new ArrayList<>();

		@Override
		protected void warn(int left) {
			if (left % 30 == 0) each(p -> {
				sound(p, named("entity.chicken.ambient"), 2, 0.3F);
				show(p, "step", new CompoundTag());
			});
		}

		@Override
		protected void start() {
			ServerPlayer p = choose(players());
			level = p.level();
			BlockPos spot = spot(p, 18, 26);
			if (spot == null) spot = p.blockPosition().relative(p.getDirection(), 12);
			spot = spot.atY(surface(level, spot.getX(), spot.getZ()));
			chicken = spawn(EntityTypes.CHICKEN, level, center(spot).add(0, 26, 0), c -> {
				c.getAttribute(Attributes.SCALE).setBaseValue(13);
				c.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400);
				c.setHealth(400);
				c.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(5);
				c.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
				c.setCustomName(Component.translatable("event.lockout.kaiju_chicken.name"));
			});
		}

		private int goal() {
			return 12 + players().size() * 6;
		}

		@Override
		protected void tick() {
			if (chicken == null || !chicken.isAlive()) {
				endNow();
				return;
			}
			ServerPlayer near = players().stream().filter(p -> p.level() == level).min(Comparator.comparingDouble(p -> p.distanceToSqr(chicken))).orElse(null);
			if (near != null && time > 40) {
				Vec3 way = near.position().subtract(chicken.position()).multiply(1, 0, 1);
				float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
				chicken.setYRot(yaw);
				chicken.setYBodyRot(yaw);
				chicken.setYHeadRot(yaw);
				if (time >= jump && chicken.onGround()) {
					jump = time + 45;
					Vec3 hop = way.normalize().scale(Math.min(1.1, way.length() * 0.06));
					chicken.setDeltaMovement(hop.x, 1.15, hop.z);
					chicken.needsSync = true;
					air = true;
				}
			}
			if (air && chicken.onGround() && time > jump - 38) {
				air = false;
				sound(chicken, SoundEvents.MACE_SMASH_GROUND_HEAVY, 5, 0.5F);
				farParticles(level, ParticleTypes.CLOUD, chicken.position(), 60, 3, 0.2);
				for (ServerPlayer p : players()) {
					double d = p.distanceTo(chicken);
					if (p.level() != level || d > 14) continue;
					show(p, "shake", new CompoundTag());
					if (p.onGround()) push(p, p.position().subtract(chicken.position()).normalize().scale(0.6).add(0, 0.45, 0));
					if (d < 5) deadly(p, 12);
				}
			}
			if (every(power > 1 ? 24 : 36) && time > 60) {
				ServerPlayer prey = players().stream().filter(p -> p.level() == level && p.distanceTo(chicken) < 60).min(Comparator.comparingDouble(p -> random.nextDouble())).orElse(null);
				if (prey != null) lay(prey);
				sound(chicken, SoundEvents.CHICKEN_EGG, 4, 0.4F);
			}
			for (Egg egg : List.copyOf(eggs)) {
				if (egg.at - time == REST) {
					sound(level, egg.pos, named("entity.turtle.egg_crack"), 3, 0.6F);
					farParticles(level, ParticleTypes.CLOUD, egg.pos, 14, 0.7, 0.04);
					sound(level, egg.pos, SoundEvents.TNT_PRIMED, 3, 0.8F);
				}
				if (egg.at > time) continue;
				eggs.remove(egg);
				farParticles(level, ParticleTypes.EXPLOSION_EMITTER, egg.pos, 1, 0, 0);
				farParticles(level, new ItemParticleOption(ParticleTypes.ITEM, Items.EGG), egg.pos.add(0, 1, 0), 60, 0.8, 0.3);
				sound(level, egg.pos, SoundEvents.GENERIC_EXPLODE.value(), 3, 1.2F);
				for (int i = 0; i < 3; i++) spawn(EntityTypes.CHICKEN, level, egg.pos.add(0, 0.5, 0), c -> {
					c.setBaby(true);
					c.setDeltaMovement(random.nextGaussian() * 0.3, 0.6, random.nextGaussian() * 0.3);
				});
				for (ServerPlayer p : players()) {
					double d = p.position().distanceTo(egg.pos);
					if (d > 5.5) continue;
					deadly(p, (6 - d) * 3.4);
					push(p, p.position().subtract(egg.pos).normalize().scale(1.1).add(0, 0.5, 0));
				}
			}
			chicken.setHealth(400);
		}

		private static final int FLIGHT = 28;
		private static final int REST = 18;

		/** Throws an egg to where the player will be. Whoever keeps changing direction is fine. */
		private void lay(ServerPlayer prey) {
			Vec3 from = chicken.position().add(0, 5, 0);
			Vec3 goal = prey.position().add(prey.getKnownMovement().multiply(FLIGHT * 0.7, 0, FLIGHT * 0.7)).add(random.nextGaussian(), 0, random.nextGaussian());
			BlockPos ground = ground(level, (int) Math.floor(goal.x), (int) Math.floor(goal.z), prey.getBlockY(), 6, 12);
			Vec3 to = ground == null ? prey.position() : new Vec3(goal.x, ground.getY(), goal.z);
			eggs.add(new Egg(to, time + FLIGHT + REST));
			CompoundTag tag = at(to);
			tag.put("from", at(from));
			tag.putDouble("arc", 5);
			tag.putInt("ticks", FLIGHT);
			tag.putInt("rest", REST);
			showAll("egg", tag);
		}

		private boolean air = true;

		@Override
		protected float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
			if (victim != chicken) return amount;
			hits++;
			each(p -> gauge(p, Math.max(0, goal() - hits), goal()));
			farParticles(level, new ItemParticleOption(ParticleTypes.ITEM, Items.FEATHER), victim.position().add(0, 5, 0), 30, 2.5, 0.2);
			if (hits >= goal()) beaten = true;
			if (beaten) endNow();
			return 0.1F;
		}

		private boolean beaten;

		@Override
		protected void stop() {
			if (!beaten || chicken == null) return;
			Vec3 at = chicken.position().add(0, 5, 0);
			farParticles(level, new ItemParticleOption(ParticleTypes.ITEM, Items.FEATHER), at, 400, 3, 0.5);
			farParticles(level, ParticleTypes.EXPLOSION_EMITTER, at, 4, 2, 0);
			for (int i = 0; i < 12; i++) drop(level, at.add(random.nextGaussian() * 2, 0, random.nextGaussian() * 2), i < 4 ? Gifts.roll(2, random) : new ItemStack(Items.COOKED_CHICKEN, 2));
			each(p -> reward(p, 3));
		}
	}

	/** The piece of ground under the group gets a view. */
	private static final class SkyIsland extends Run {
		private static final int HEIGHT = 34;
		private ServerLevel level;
		private BlockPos middle;
		private final Map<UUID, Vec3> home = new HashMap<>();
		private final Set<BlockPos> chests = new HashSet<>();

		@Override
		protected void warn(int left) {
			if (left % 30 == 0) each(p -> {
				sound(p, SoundEvents.PORTAL_TRIGGER, 0.3F, 1.4F);
				particles(p.level(), ParticleTypes.CLOUD, p.position(), 20, 1, 0.05);
			});
		}

		@Override
		protected void start() {
			ServerPlayer first = players().getFirst();
			level = first.level();
			middle = new BlockPos(first.getBlockX(), Math.min(level.getMaxY() - 20, surface(level, first.getBlockX(), first.getBlockZ()) + HEIGHT), first.getBlockZ());
			int stay = length + 40;
			for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) {
				double r = Math.hypot(x, z) + Math.sin(Math.atan2(z, x) * 5) * 0.8;
				if (r > 8) continue;
				int depth = (int) (1 + (8 - r) * 0.75 + random.nextDouble());
				for (int y = 0; y <= depth; y++) {
					BlockState state = y == 0 ? Blocks.GRASS_BLOCK.defaultBlockState() : y < 3 ? Blocks.DIRT.defaultBlockState() : random.nextInt(9) == 0 ? state(choose(List.of("iron_ore", "gold_ore", "coal_ore", "lapis_ore"))) : Blocks.STONE.defaultBlockState();
					place(level, middle.offset(x, -y, z), state, stay);
				}
				if (r > 2 && random.nextInt(7) == 0) place(level, middle.offset(x, 1, z), state(choose(List.of("short_grass", "poppy", "cornflower", "dandelion", "allium"))), stay);
			}
			// One tree, one pond, three chests.
			for (int y = 1; y <= 5; y++) place(level, middle.offset(4, y, -3), Blocks.CHERRY_LOG.defaultBlockState(), stay);
			for (int x = -2; x <= 2; x++) for (int y = 4; y <= 7; y++) for (int z = -2; z <= 2; z++) {
				if (Math.abs(x) + Math.abs(z) + Math.abs(y - 5) > 3 || x == 0 && z == 0 && y < 6) continue;
				place(level, middle.offset(4 + x, y, z - 3), Blocks.CHERRY_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), stay);
			}
			for (int i = 0; i < 2 + players().size(); i++) {
				double a = i * Math.PI * 2 / (2 + players().size()) + 0.7;
				BlockPos chest = middle.offset((int) (Math.sin(a) * 5.4), 1, (int) (Math.cos(a) * 5.4));
				place(level, chest, Blocks.ENDER_CHEST.defaultBlockState(), stay);
				chests.add(chest);
			}
			for (int i = 0; i < 3; i++) spawn(EntityTypes.PARROT, level, center(middle.above(5)), p -> {
			});
			each(p -> {
				home.put(p.getUUID(), p.position());
				p.teleportTo(level, middle.getX() + 0.5 + random.nextGaussian() * 0.5, middle.getY() + 1, middle.getZ() + 0.5 + random.nextGaussian() * 0.5, Set.of(), p.getYRot(), p.getXRot(), true);
				sound(p, SoundEvents.PLAYER_TELEPORT, 1, 0.6F);
				show(p, "blink", new CompoundTag());
			});
		}

		@Override
		protected void tick(ServerPlayer player) {
			softLanding(player, 60);
			if (player.level() != level) return;
			BlockPos near = chests.stream().filter(c -> center(c).distanceTo(player.position()) < 2.2).findFirst().orElse(null);
			if (near != null) {
				chests.remove(near);
				level.setBlockAndUpdate(near, Blocks.AIR.defaultBlockState());
				particles(level, ParticleTypes.TOTEM_OF_UNDYING, center(near).add(0, 0.7, 0), 40, 0.2, 0.3);
				drop(level, center(near).add(0, 0.5, 0), Gifts.roll(3, random));
				drop(level, center(near).add(0, 0.5, 0), Gifts.roll(2, random));
				sound(level, center(near), SoundEvents.ENDER_CHEST_OPEN, 1, 1.2F);
			}
			if (left() < 100 && every(10)) {
				particles(level, ParticleTypes.CLOUD, player.position(), 10, 2, 0.05);
				sound(player, named("block.gravel.break"), 0.8F, 0.6F);
			}
		}

		/** The ride down is slow and safe, whoever fell earlier is not moved again. */
		@Override
		protected void stop() {
			each(p -> {
				softLanding(p, 300);
				if (p.getY() > middle.getY() - 10) p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 500, 0, false, false));
			});
		}
	}

	/** A dark copy walks exactly where you walked, three seconds later. */
	private static final class Shadow extends Run {
		private static final int DELAY = 60;

		private record Frame(ServerLevel level, Vec3 pos, float yaw, float pitch, Pose pose) {
		}

		private final Map<UUID, ArrayDeque<Frame>> paths = new HashMap<>();
		private final Map<UUID, Mannequin> shadows = new HashMap<>();
		private final Set<UUID> touched = new HashSet<>();

		@Override
		protected void tick(ServerPlayer player) {
			ArrayDeque<Frame> path = paths.computeIfAbsent(player.getUUID(), k -> new ArrayDeque<>());
			path.add(new Frame(player.level(), player.position(), player.getYRot(), player.getXRot(), player.getPose()));
			if (path.size() < DELAY) return;
			Frame frame = path.poll();
			Mannequin shadow = shadows.get(player.getUUID());
			if (shadow == null || shadow.level() != frame.level || shadow.isRemoved()) {
				if (shadow != null) shadow.discard();
				shadow = spawn(EntityTypes.MANNEQUIN, frame.level, frame.pos, m -> {
					m.setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(player.getGameProfile()));
					m.setPermanentlyInvulnerable(true);
					m.setNoGravity(true);
				});
				shadows.put(player.getUUID(), shadow);
				sound(player, SoundEvents.ILLUSIONER_CAST_SPELL, 1, 0.5F);
				CompoundTag tag = new CompoundTag();
				tag.putInt("entity", shadow.getId());
				showAll("shadow", tag);
			}
			shadow.snapTo(frame.pos.x, frame.pos.y, frame.pos.z, frame.yaw, frame.pitch);
			shadow.setYHeadRot(frame.yaw);
			shadow.setYBodyRot(frame.yaw);
			shadow.setPose(frame.pose);
			if (every(2)) particles(frame.level, ParticleTypes.LARGE_SMOKE, frame.pos.add(0, 0.9, 0), 3, 0.25, 0.01);
			if (every(16)) sound(shadow, SoundEvents.WARDEN_HEARTBEAT, 1.2F, 0.7F);
			if (time < DELAY + 20) return;
			Mannequin own = shadow;
			for (ServerPlayer p : players()) {
				if (p.level() != own.level() || !p.getBoundingBox().inflate(0.1).intersects(own.getBoundingBox()) || number(p) > time) continue;
				number(p, time + 30);
				touched.add(p.getUUID());
				punish(p, 3, 0.7);
				push(p, p.getLookAngle().multiply(1, 0, 1).normalize().scale(0.9).add(0, 0.4, 0));
				p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 50, 0, false, false));
				sound(p, SoundEvents.WARDEN_ATTACK_IMPACT, 1, 0.8F);
				show(p, "zap", new CompoundTag());
			}
		}

		@Override
		protected void stop() {
			if (time >= length) each(p -> {
				if (!touched.contains(p.getUUID())) reward(p, 3);
			});
		}
	}
}
