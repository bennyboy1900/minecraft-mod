package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.animal.chicken.Chicken;

/** Rare moments. Most runs only see one or two of them. */
final class SpecialEvents {
	private SpecialEvents() {
	}

	static List<EventDef> list() {
		Group g = new Group("special");
		g.add("black_hole", "dragon_egg", "bad", 8, 30, 1, "sky place push gravity", s -> s.outside(), BlackHole::new);
		g.add("kaiju_chicken", "cooked_chicken", "mixed", 7, 50, 1, "mobs place", s -> s.outside() && s.grounded(), KaijuChicken::new);
		g.add("sky_island", "grass_block", "good", 6, 60, 1, "blocks place gravity", s -> s.outside() && s.sameLevel(), SkyIsland::new);
		g.add("snail", "nautilus_shell", "bad", 0, 8, 1.2, "card", s -> s.grounded() && !s.end(), Snail.Arrival::new);
		g.add("hunter", "compass", "bad", 5, 8, 1.2, "card", s -> s.grounded() && !s.end(), Hunter.Arrival::new);
		return g.list;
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
}
