package dev.lockout.events;

import dev.lockout.world.Chunks;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Short and clear ones: you know at once what they do. */
final class ClassicEvents {
	private ClassicEvents() {
	}

	/** Height above a player from which something can fall: under a roof it falls from the ceiling. */
	private static double above(ServerLevel level, double x, double y, double z, int most) {
		BlockPos.MutableBlockPos pos = BlockPos.containing(x, y + 1, z).mutable();
		if (!level.getBlockState(pos).isAir()) return -1;
		int free = 0;
		while (free < most && level.getBlockState(pos.move(0, 1, 0)).isAir()) free++;
		return free < 1 ? -1 : y + 1 + free;
	}

	private static Vec3 sky(ServerPlayer p, double spread, int most, net.minecraft.util.RandomSource random) {
		double x = p.getX() + random.nextGaussian() * spread;
		double z = p.getZ() + random.nextGaussian() * spread;
		double y = above(p.level(), x, p.getY(), z, most);
		return y < 0 ? null : new Vec3(x, y, z);
	}

	/** Full health at once, then a warm rain that also closes the wounds of animals and lets plants grow. */
	static final class HealingRain extends Run {
		@Override
		protected void join(ServerPlayer p) {
			p.setHealth(p.getMaxHealth());
			p.getActiveEffects().stream().map(MobEffectInstance::getEffect).filter(e -> e.value().getCategory() == MobEffectCategory.HARMFUL).toList().forEach(p::removeEffect);
			p.clearFire();
			sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, 1.5F, 0.8F);
			particles(p.level(), ParticleTypes.HEART, p.position().add(0, 1.4, 0), 14, 0.6, 0.1);
		}

		@Override
		protected void tick(ServerPlayer p) {
			for (int i = 0; i < 5; i++) {
				Vec3 from = sky(p, 6, 9, random);
				if (from != null) particles(p.level(), i == 0 && every(4) ? ParticleTypes.HEART : ParticleTypes.FALLING_WATER, from, 1, 0.1, 0);
			}
			if (every(15)) p.heal(1);
			if (every(30)) sound(p, SoundEvents.WEATHER_RAIN, 0.3F, 1.4F);
			if (every(20)) for (Mob mob : mobs(p.level(), p.position(), 12)) if (!(mob instanceof net.minecraft.world.entity.monster.Enemy)) mob.heal(2);
			if (every(5)) {
				BlockPos at = p.blockPosition().offset(random.nextInt(13) - 6, random.nextInt(3) - 1, random.nextInt(13) - 6);
				BlockState state = p.level().getBlockState(at);
				if (state.is(BlockTags.CROPS) && state.getBlock() instanceof BonemealableBlock plant && plant.isValidBonemealTarget(p.level(), at, state, BonemealSource.MOB)) {
					plant.performBonemeal(p.level(), random, at, state, BonemealSource.MOB);
					p.level().levelEvent(1505, at, 5);
				}
			}
		}
	}

	/** Dinner is served from above. */
	static final class FoodDrop extends Run {
		private static final List<String> MENU = List.of("cooked_beef", "cooked_porkchop", "cooked_chicken", "cooked_mutton", "cooked_salmon", "cooked_rabbit", "baked_potato", "bread", "pumpkin_pie", "golden_carrot");

		@Override
		protected void tick(ServerPlayer p) {
			if (!every(14) || left() < 20) return;
			Vec3 from = sky(p, 4.5, 16, random);
			if (from == null) return;
			drop(p.level(), from, Gifts.parse(choose(MENU) + " " + (1 + random.nextInt(2))));
			particles(p.level(), ParticleTypes.CLOUD, from, 6, 0.2, 0.02);
			sound(p.level(), from, SoundEvents.CHICKEN_EGG, 1, 0.8F);
		}
	}

	/** Speed II, no more and no less. */
	static final class SpeedBoost extends Run {
		@Override
		protected void join(ServerPlayer p) {
			p.addEffect(new MobEffectInstance(MobEffects.SPEED, left(), 1, false, false));
			sound(p, SoundEvents.HORSE_GALLOP, 1, 1.3F);
		}

		@Override
		protected void tick(ServerPlayer p) {
			if (every(2) && p.getKnownMovement().horizontalDistanceSqr() > 0.03) particles(p.level(), ParticleTypes.CLOUD, p.position().add(0, 0.1, 0), 1, 0.1, 0.01);
		}
	}

	/** So fast that the world has a hard time keeping up. */
	static final class Sonic extends Run {
		private final Map<UUID, Integer> hits = new HashMap<>();

		@Override
		protected void join(ServerPlayer p) {
			multiply(p, Attributes.MOVEMENT_SPEED, power > 1 ? 7 : power < 1 ? 4 : 5.5);
			add(p, Attributes.STEP_HEIGHT, 1);
			sound(p, SoundEvents.WARDEN_SONIC_BOOM, 0.7F, 1.6F);
			particles(p.level(), ParticleTypes.SONIC_BOOM, p.position().add(0, 1, 0), 1, 0, 0);
		}

		@Override
		protected void tick(ServerPlayer p) {
			softLanding(p, 80);
			Vec3 v = p.getKnownMovement().multiply(1, 0, 1);
			if (v.lengthSqr() < 0.3) return;
			particles(p.level(), ParticleTypes.ELECTRIC_SPARK, p.position().add(0, 0.6, 0), 4, 0.3, 0.1);
			if (every(3)) particles(p.level(), ParticleTypes.GUST, p.position().add(0, 0.5, 0), 1, 0, 0);
			if (every(8)) sound(p, SoundEvents.ELYTRA_FLYING, 0.15F, 1.8F);
			// Whatever stands in the way does not stand there for long.
			for (Mob mob : mobs(p.level(), p.position(), 2.2)) {
				if (time - hits.getOrDefault(mob.getUUID(), -40) < 20) continue;
				hits.put(mob.getUUID(), time);
				push(mob, v.normalize().scale(1.4).add(0, 0.6, 0));
				if (mob instanceof net.minecraft.world.entity.monster.Enemy) mob.hurtServer(p.level(), p.damageSources().playerAttack(p), 7);
				sound(mob, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1, 0.8F);
			}
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return source.is(net.minecraft.tags.DamageTypeTags.IS_FALL) || source.is(net.minecraft.world.damagesource.DamageTypes.FLY_INTO_WALL) ? 0 : amount;
		}
	}

	/** Knowledge falls from the sky. */
	static final class XpRain extends Run {
		@Override
		protected void tick(ServerPlayer p) {
			if (!every(3)) return;
			Vec3 from = sky(p, 5, 14, random);
			if (from == null) return;
			p.level().addFreshEntity(new ExperienceOrb(p.level(), from.x, from.y, from.z, 1 + random.nextInt(3)));
			particles(p.level(), ParticleTypes.HAPPY_VILLAGER, from, 2, 0.2, 0);
		}
	}

	/** Luck II, and the feeling that everything works out. */
	static final class LuckyMinute extends Run {
		@Override
		protected void join(ServerPlayer p) {
			p.addEffect(new MobEffectInstance(MobEffects.LUCK, left(), 1, false, true));
			sound(p, SoundEvents.PLAYER_LEVELUP, 0.7F, 1.6F);
		}

		@Override
		protected void tick(ServerPlayer p) {
			if (every(6)) particles(p.level(), ParticleTypes.HAPPY_VILLAGER, p.position().add(0, 1, 0), 2, 0.5, 0);
		}

		@Override
		protected List<ItemStack> drops(ServerPlayer player, BlockState state, BlockPos pos, List<ItemStack> drops) {
			if (drops.isEmpty() || state.hasBlockEntity() || random.nextInt(4) != 0) return drops;
			List<ItemStack> twice = new ArrayList<>(drops);
			drops.forEach(s -> twice.add(s.copy()));
			particles(player.level(), ParticleTypes.HAPPY_VILLAGER, Vec3.atCenterOf(pos), 8, 0.4, 0);
			sound(player.level(), Vec3.atCenterOf(pos), SoundEvents.AMETHYST_BLOCK_CHIME, 1, 1.5F);
			return twice;
		}

		@Override
		protected void kill(ServerPlayer player, LivingEntity victim) {
			if (random.nextInt(3) != 0) return;
			drop(player.level(), victim.position().add(0, 0.5, 0), Gifts.roll(random.nextInt(4) == 0 ? 2 : 1, random));
			particles(player.level(), ParticleTypes.TOTEM_OF_UNDYING, victim.position().add(0, 0.5, 0), 20, 0.3, 0.2);
		}
	}

	/** Jump Boost V up, Slow Falling down. */
	static final class SuperJump extends Run {
		@Override
		protected void join(ServerPlayer p) {
			p.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, left(), 4, false, false));
			p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, left() + 60, 0, false, false));
			sound(p, SoundEvents.SLIME_JUMP, 1, 1.2F);
		}

		@Override
		protected void tick(ServerPlayer p) {
			if (every(3) && !p.onGround()) particles(p.level(), ParticleTypes.CLOUD, p.position(), 1, 0.15, 0);
		}
	}

	/** For no reason at all. */
	static final class Fireshow extends Run {
		private static final int[] COLORS = {0xFF4D5E, 0xFFC83D, 0x5CE08A, 0x4DB8FF, 0xC77DFF, 0xFF8AD0, 0xFFFFFF};

		private ItemStack rocket(int flight, int bursts) {
			List<FireworkExplosion> list = new ArrayList<>();
			for (int i = 0; i < bursts; i++) {
				list.add(new FireworkExplosion(FireworkExplosion.Shape.values()[random.nextInt(FireworkExplosion.Shape.values().length)],
						IntArrayList.of(color(), color()), IntArrayList.of(color()), random.nextBoolean(), random.nextInt(3) == 0));
			}
			ItemStack stack = new ItemStack(Items.FIREWORK_ROCKET);
			stack.set(DataComponents.FIREWORKS, new Fireworks(flight, list));
			return stack;
		}

		private int color() {
			return COLORS[random.nextInt(COLORS.length)];
		}

		@Override
		protected void join(ServerPlayer p) {
			ItemStack own = rocket(1, 2);
			own.setCount(6);
			Gifts.hand(p, own);
		}

		@Override
		protected void tick(ServerPlayer p) {
			// Denser towards the end, as it should be.
			if (!every(left() < 80 ? 3 : time < 160 ? 9 : 6) || !p.level().canSeeSky(p.blockPosition().above())) return;
			double angle = Math.toRadians(-p.getYRot()) + random.nextGaussian() * 0.9;
			double distance = 12 + random.nextDouble() * 16;
			int x = (int) (p.getX() + Math.sin(angle) * distance);
			int z = (int) (p.getZ() + Math.cos(angle) * distance);
			p.level().addFreshEntity(new FireworkRocketEntity(p.level(), x + 0.5, Math.max(surface(p.level(), x, z), p.getY()), z + 0.5, rocket(1 + random.nextInt(2), 1 + random.nextInt(left() < 80 ? 3 : 2))));
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return source.is(net.minecraft.world.damagesource.DamageTypes.FIREWORKS) ? 0 : amount;
		}
	}

	/** One potion for all, and only good ones in the box. */
	static final class MysteryPotion extends Run {
		private record Brew(Holder<MobEffect> effect, int level) {
		}

		private static final List<Brew> SHELF = List.of(new Brew(MobEffects.STRENGTH, 1), new Brew(MobEffects.HASTE, 2), new Brew(MobEffects.REGENERATION, 1), new Brew(MobEffects.RESISTANCE, 1),
				new Brew(MobEffects.FIRE_RESISTANCE, 0), new Brew(MobEffects.WATER_BREATHING, 0), new Brew(MobEffects.INVISIBILITY, 0), new Brew(MobEffects.NIGHT_VISION, 0), new Brew(MobEffects.ABSORPTION, 3),
				new Brew(MobEffects.HEALTH_BOOST, 2), new Brew(MobEffects.DOLPHINS_GRACE, 0), new Brew(MobEffects.HERO_OF_THE_VILLAGE, 2));
		private Brew brew;

		@Override
		protected void tick() {
			if (time < 40) {
				// The label spins before it stops.
				if (every(4)) each(p -> {
					p.sendOverlayMessage(Component.translatable(choose(SHELF).effect.value().getDescriptionId()).withColor(0xB98CFF));
					sound(p, SoundEvents.BREWING_STAND_BREW, 0.8F, 0.8F + time / 50F);
					particles(p.level(), ParticleTypes.WITCH, p.position().add(0, 1.6, 0), 5, 0.4, 0);
				});
				return;
			}
			if (time > 40) return;
			brew = choose(SHELF);
			each(this::pour);
		}

		private void pour(ServerPlayer p) {
			p.addEffect(new MobEffectInstance(brew.effect, left(), brew.level, false, true));
			p.sendOverlayMessage(Component.translatable("event.lockout.mystery_potion.got", Component.translatable(brew.effect.value().getDescriptionId())).withColor(0xFFC83D));
			sound(p, SoundEvents.PLAYER_BURP, 0.8F, 1.1F);
			sound(p, SoundEvents.SPLASH_POTION_BREAK, 0.8F, 1);
			particles(p.level(), ParticleTypes.WITCH, p.position().add(0, 1, 0), 40, 0.5, 0.2);
		}

		@Override
		protected void join(ServerPlayer player) {
			if (brew != null) pour(player);
		}
	}

	/** One drumstick is left. */
	static final class SuddenHunger extends Run {
		@Override
		protected void tick(ServerPlayer p) {
			var food = p.getFoodData();
			if (time < 40 && every(2) && food.getFoodLevel() > 2) {
				food.setSaturation(0);
				food.setFoodLevel(food.getFoodLevel() - 1);
				sound(p, SoundEvents.GENERIC_EAT.value(), 0.5F, 0.5F);
			}
			if (time == 42) sound(p, SoundEvents.RAVAGER_STUNNED, 0.7F, 0.6F);
		}
	}

	/** You see nothing, and something is breathing. It never touches you. */
	static final class TotalDarkness extends Run {
		@Override
		protected void join(ServerPlayer p) {
			p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, left(), 0, false, false));
			p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, left(), 0, false, false));
			sound(p, SoundEvents.WARDEN_EMERGE, 1, 0.9F);
		}

		@Override
		protected void tick(ServerPlayer p) {
			float close = time / (float) length;
			Vec3 at = p.position().add(new Vec3(0, 0, 14 - 11 * close).yRot(time * 0.02F));
			if (time % Math.max(12, (int) (36 - 24 * close)) == 0) sound(p.level(), at, SoundEvents.WARDEN_HEARTBEAT, 2, 1);
			if (time % 90 == 45) sound(p.level(), at, choose(List.of(SoundEvents.WARDEN_NEARBY_CLOSE, SoundEvents.WARDEN_NEARBY_CLOSER, SoundEvents.WARDEN_SNIFF, SoundEvents.WARDEN_LISTENING)), 1.6F, 1);
			if (left() == 30) {
				sound(p.level(), p.position().subtract(p.getLookAngle().scale(2)), SoundEvents.WARDEN_ROAR, 1.4F, 1);
				show(p, "shake", new CompoundTag());
			}
			if (every(8)) particles(p.level(), ParticleTypes.SCULK_SOUL, at.add(0, 1, 0), 1, 0.2, 0);
		}
	}

	/** Five for each of you, straight out of the ground: first two hands, then the rest. */
	static final class ZombieSwarm extends Run {
		private static final double DEEP = 2.45;

		private static final class Riser {
			final ServerPlayer prey;
			final Vec3 at;
			final int begin;
			final boolean husk;
			Zombie zombie;

			Riser(ServerPlayer prey, Vec3 at, int begin, boolean husk) {
				this.prey = prey;
				this.at = at;
				this.begin = begin;
				this.husk = husk;
			}
		}

		private final List<Riser> risers = new ArrayList<>();
		private final Map<UUID, List<Mob>> packs = new HashMap<>();
		private final Map<UUID, Integer> sizes = new HashMap<>();

		@Override
		protected void start() {
			each(p -> {
				int size = 0;
				List<BlockPos> taken = new ArrayList<>();
				for (int i = 0; i < 12 && size < 5; i++) {
					BlockPos at = spot(p, 5, 11);
					if (at == null || i < 7 && taken.stream().anyMatch(t -> t.closerThan(at, 2.5))) continue;
					taken.add(at);
					risers.add(new Riser(p, center(at), time + 1 + size * 7 + random.nextInt(5), size == 0));
					size++;
				}
				packs.put(p.getUUID(), new ArrayList<>());
				sizes.put(p.getUUID(), size);
				gauge(p, 0, Math.max(1, size));
			});
		}

		/** How far it is out of the ground, 0 to 1. It comes in heaves. */
		private static double out(double t) {
			double[][] steps = {{0, 0.2, 0, 0.26}, {0.36, 0.6, 0.26, 0.62}, {0.68, 1, 0.62, 1}};
			double y = 0;
			for (double[] s : steps) if (t > s[0]) {
				double q = Math.min(1, (t - s[0]) / (s[1] - s[0]));
				y = s[2] + (s[3] - s[2]) * q * q * (3 - 2 * q);
			}
			return y;
		}

		private void appear(Riser r) {
			ServerLevel level = r.prey.level();
			EntityType<? extends Zombie> type = level.dimension() == net.minecraft.world.level.Level.NETHER ? EntityTypes.ZOMBIFIED_PIGLIN : r.husk ? EntityTypes.HUSK : EntityTypes.ZOMBIE;
			BlockState ground = level.getBlockState(BlockPos.containing(r.at).below());
			r.zombie = spawn(type, level, r.at.add(0, -DEEP, 0), z -> {
				if (z.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) z.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
				// A few always come as children and would never get out of there.
				z.setBaby(false);
				z.setNoAi(true);
				z.noPhysics = true;
				Vec3 way = r.prey.position().subtract(r.at);
				z.snapTo(r.at.x, r.at.y - DEEP, r.at.z, (float) Math.toDegrees(Math.atan2(-way.x, way.z)), 0);
				z.setYBodyRot(z.getYRot());
				z.setYHeadRot(z.getYRot());
			});
			if (r.zombie == null) return;
			packs.get(r.prey.getUUID()).add(r.zombie);
			CompoundTag tag = at(r.at);
			tag.putInt("entity", r.zombie.getId());
			tag.putInt("block", net.minecraft.world.level.block.Block.getId(ground));
			showAll("dig_out", tag);
		}

		private void free(Riser r) {
			r.zombie.noPhysics = false;
			r.zombie.setNoAi(false);
			r.zombie.setTarget(r.prey);
		}

		@Override
		protected void tick() {
			for (Riser r : List.copyOf(risers)) {
				int t = time - r.begin;
				if (t < 0) continue;
				if (t == 0) appear(r);
				if (r.zombie == null || !r.zombie.isAlive()) {
					risers.remove(r);
					continue;
				}
				double q = Math.min(1, t / (double) Phase.RISES), y = out(q);
				Zombie z = r.zombie;
				z.setPos(r.at.x + (q < 0.95 ? 0.03 * Math.sin(t * 1.3) : 0), r.at.y - DEEP * (1 - y), r.at.z);
				ServerLevel level = (ServerLevel) z.level();
				BlockState ground = level.getBlockState(BlockPos.containing(r.at).below());
				boolean heaves = q < 0.2 || q > 0.36 && q < 0.6 || q > 0.68 && q < 0.95;
				if (heaves && !ground.isAir()) {
					particles(level, dust(ground), r.at.add(0, 0.12, 0), 7, 0.28, 0.12);
					if (t % 5 == 0) sound(level, r.at, named("block.gravel.break"), 0.9F, 0.6F + 0.2F * random.nextFloat());
				}
				if (t == 1 || t == 17) sound(level, r.at, named("item.shovel.flatten"), 0.8F, 0.5F);
				if (t == 20) sound(z, SoundEvents.ZOMBIE_AMBIENT, 1, 0.7F);
				if (t < Phase.RISES) continue;
				free(r);
				risers.remove(r);
			}
		}

		@Override
		protected void tick(ServerPlayer p) {
			List<Mob> pack = packs.get(p.getUUID());
			int size = sizes.getOrDefault(p.getUUID(), 0);
			if (pack == null || size == 0 || hasWon(p) || !every(10)) return;
			boolean waits = risers.stream().anyMatch(r -> r.prey == p && r.zombie == null);
			int down = (int) pack.stream().filter(m -> !m.isAlive()).count();
			gauge(p, down, size);
			if (!waits && down >= pack.size() && !pack.isEmpty()) win(p, 2);
			else pack.stream().filter(m -> m.isAlive() && !m.isNoAi() && m.getTarget() == null).forEach(m -> m.setTarget(p));
		}

		@Override
		protected void stop() {
			for (Riser r : risers) if (r.zombie != null) free(r);
		}
	}

	/** The body forgets that it is heavy, in waves. */
	static final class Float extends Run {
		@Override
		protected void tick(ServerPlayer p) {
			if (left() == 40) p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 400, 0, false, false));
			if (left() <= 40) return;
			if (time % 80 == 0) {
				p.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 50, power > 1 ? 4 : 2, false, false));
				sound(p, SoundEvents.SHULKER_SHOOT, 0.8F, 0.7F);
			}
			p.fallDistance = 0;
			if (every(4)) particles(p.level(), ParticleTypes.END_ROD, p.position(), 1, 0.3, 0.01);
		}

		@Override
		protected void stop() {
			for (ServerPlayer p : match.online()) softLanding(p, 300);
		}
	}

	/** Webs all around, one step in every direction. */
	static final class WebTrap extends Run {
		@Override
		protected void start() {
			each(p -> {
				BlockPos feet = p.blockPosition();
				for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-2, 0, -2), feet.offset(2, 2, 2))) {
					int far = Math.max(Math.abs(pos.getX() - feet.getX()), Math.abs(pos.getZ() - feet.getZ()));
					if (!p.level().getBlockState(pos).isAir() || far > 0 && random.nextInt(far == 1 ? 6 : 3) == 0) continue;
					place(p.level(), pos.immutable(), Blocks.COBWEB.defaultBlockState(), length + random.nextInt(20));
				}
				sound(p, SoundEvents.SPIDER_AMBIENT, 1.2F, 0.6F);
				sound(p, named("block.wool.place"), 1.2F, 0.6F);
			});
		}
	}

	/** A block of ice with a player inside. */
	static final class Frozen extends Run {
		@Override
		protected void start() {
			each(p -> {
				BlockPos feet = p.blockPosition();
				p.teleportTo(feet.getX() + 0.5, p.getY(), feet.getZ() + 0.5);
				for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-1, 0, -1), feet.offset(1, 2, 1))) {
					boolean body = pos.getX() == feet.getX() && pos.getZ() == feet.getZ() && pos.getY() < feet.getY() + 2;
					boolean corner = pos.getX() != feet.getX() && pos.getZ() != feet.getZ();
					if (body || corner && (pos.getY() == feet.getY() + 2 || random.nextBoolean()) || !p.level().getBlockState(pos).canBeReplaced()) continue;
					place(p.level(), pos.immutable(), (corner ? Blocks.PACKED_ICE : Blocks.ICE).defaultBlockState(), length + random.nextInt(12));
				}
				p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, length, 3, false, false));
				sound(p, named("block.glass.break"), 1.2F, 0.5F);
				sound(p, SoundEvents.PLAYER_HURT_FREEZE, 1, 0.8F);
				particles(p.level(), ParticleTypes.SNOWFLAKE, p.position().add(0, 1, 0), 60, 0.8, 0.1);
			});
		}

		@Override
		protected void tick(ServerPlayer p) {
			// Frost on the screen, without the damage that comes with it.
			p.setTicksFrozen(Math.min(p.getTicksRequiredToFreeze() - 2, time * 6));
			if (every(25)) sound(p, named("block.powder_snow.step"), 1, 0.6F);
		}

		@Override
		protected void stop() {
			for (ServerPlayer p : match.online()) p.setTicksFrozen(0);
		}
	}

	/** Do not ask where they come from. */
	static final class ChickenRain extends Run {
		@Override
		protected void tick(ServerPlayer p) {
			if (left() < 60 || !every(3) || number(p) >= 45) return;
			Vec3 from = sky(p, 6, 8 + random.nextInt(5), random);
			if (from == null) return;
			count(p, 1);
			spawn(EntityTypes.CHICKEN, p.level(), from, c -> c.setDeltaMovement(random.nextGaussian() * 0.2, -0.6, random.nextGaussian() * 0.2));
			sound(p.level(), from, random.nextInt(4) == 0 ? SoundEvents.CHICKEN_EGG : named("entity.chicken.hurt"), 1.4F, 0.8F + random.nextFloat() * 0.6F);
			particles(p.level(), ParticleTypes.CLOUD, from, 5, 0.3, 0.02);
			if (random.nextInt(5) == 0) drop(p.level(), from, new ItemStack(random.nextBoolean() ? Items.EGG : Items.FEATHER));
		}
	}

	static boolean loose(Scene s) {
		return s.grounded() && s.players().stream().noneMatch(p -> Chunks.precious(p.level().getChunk(p.chunkPosition().x(), p.chunkPosition().z())));
	}
}
