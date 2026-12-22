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
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;

/** Events with company. */
final class MobEvents {
	private MobEvents() {
	}

	static List<EventDef> list() {
		Group g = new Group("mobs");
		g.add("chicken_army", "egg", "good", 3, 45, 1, "mobs", s -> s.grounded(), ChickenArmy::new);
		g.add("mob_scale", "turtle_scute", "mixed", 3, 50, 1, "mobs", s -> s.players().stream().anyMatch(p -> Run.mobs(p.level(), p.position(), 24).size() > 2), MobScale::new);
		g.add("cavalry", "saddle", "good", 3, 45, 1, "ride", s -> s.anyOutside() && s.grounded(), Cavalry::new);
		g.add("truce", "white_wool", "good", 3, 45, 1, "mobs", s -> s.night() || s.nether() || s.underground(), Truce::new);
		g.add("creeper_party", "creeper_head", "good", 4, 30, 1, "mobs", s -> s.grounded(), CreeperParty::new);
		g.add("statue", "armor_stand", "bad", 6, 34, 1, "mobs", s -> s.grounded(), Statue::new);
		g.add("bodyguard", "iron_chestplate", "good", 3, 60, 1, "mobs", s -> s.grounded() && s.room(2), Bodyguard::new);
		g.add("parachute", "white_carpet", "good", 3, 24, 1, "sky", Scene::anyOutside, Parachute::new);
		g.add("hunters", "crossbow", "bad", 7, 45, 0.9, "mobs", s -> s.grounded() && s.players().stream().allMatch(p -> p.getHealth() > 10), Hunters::new);
		g.add("chameleon", "glass_bottle", "bad", 4, 45, 0.9, "mobs", s -> s.night() || s.nether() || s.underground(), Chameleon::new);
		g.add("thief", "sweet_berries", "mixed", 3, 40, 1, "mobs", s -> s.grounded() && s.players().stream().anyMatch(p -> Thief.loot(p) >= 0), Thief::new);
		g.add("zombie_swarm", "zombie_head", "bad", 5, 45, 1, "mobs", s -> s.grounded(), ClassicEvents.ZombieSwarm::new);
		return g.list;
	}

	private static void walk(Mob mob, Vec3 to, double speed) {
		mob.getNavigation().moveTo(to.x, to.y, to.z, speed);
	}

	/** They follow in step, throw themselves at every monster and lay useful eggs. */
	private static final class ChickenArmy extends Run {
		private final Map<Mob, ServerPlayer> army = new HashMap<>();

		@Override
		protected void start() {
			each(p -> {
				for (int i = 0; i < 12; i++) {
					BlockPos spot = spot(p, 1.5, 5);
					if (spot == null) continue;
					Chicken c = spawn(EntityTypes.CHICKEN, p.level(), center(spot), m -> m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET)));
					if (c != null) army.put(c, p);
				}
				sound(p, SoundEvents.GOAT_HORN_SOUND_VARIANTS.getFirst().value(), 1, 1.4F);
			});
		}

		@Override
		protected void tick() {
			int index = 0;
			for (var entry : army.entrySet()) {
				Mob chicken = entry.getKey();
				ServerPlayer owner = entry.getValue();
				index++;
				if (!chicken.isAlive() || chicken.level() != owner.level()) continue;
				if ((time + index) % 8 != 0) continue;
				Mob enemy = monsters(owner.level(), owner.position(), 14).stream().min(Comparator.comparingDouble(m -> m.distanceToSqr(chicken))).orElse(null);
				if (enemy != null) {
					walk(chicken, enemy.position(), 2.2);
					if (chicken.distanceTo(enemy) < 2.2) {
						enemy.setInvulnerableTime(0);
						enemy.hurtServer(owner.level(), owner.damageSources().playerAttack(owner), 2.5F);
						push(chicken, new Vec3(0, 0.45, 0));
						particles(owner.level(), ParticleTypes.CRIT, enemy.position().add(0, 1, 0), 5, 0.3, 0.2);
						sound(chicken, SoundEvents.PARROT_IMITATE_VINDICATOR, 0.4F, 2);
					}
				} else {
					double a = index * Math.PI * 2 / 12;
					Vec3 place = owner.position().add(Math.sin(a) * 2.4, 0, Math.cos(a) * 2.4);
					if (chicken.distanceToSqr(place) > 2) walk(chicken, place, 1.9);
				}
				if (random.nextInt(130) == 0) {
					drop(owner.level(), chicken.position(), Gifts.roll(1, random));
					sound(chicken, SoundEvents.CHICKEN_EGG, 1, 1);
				}
			}
		}
	}

	private static final class MobScale extends Run {
		@Override
		protected void tick() {
			if (!every(15)) return;
			each(p -> mobs(p.level(), p.position(), 32).forEach(m -> {
				if (isChanged(m)) return;
				boolean small = random.nextBoolean();
				double factor = small ? 0.25 + random.nextDouble() * 0.3 : 1.7 + random.nextDouble() * 1.6;
				change(m, Attributes.SCALE, factor);
				change(m, Attributes.MOVEMENT_SPEED, small ? 1.5 : 0.75);
				change(m, Attributes.ATTACK_DAMAGE, small ? 0.4 : 1.3);
				change(m, Attributes.JUMP_STRENGTH, small ? 0.9 : 1.5);
				particles(p.level(), ParticleTypes.WITCH, m.position().add(0, m.getBbHeight() / 2, 0), 16, 0.4, 0.05);
				sound(m, small ? SoundEvents.PUFFER_FISH_BLOW_OUT : SoundEvents.PUFFER_FISH_BLOW_UP, 0.7F, small ? 1.6F : 0.6F);
			}));
		}

		/** Size counts at the harvest. */
		@Override
		protected void kill(ServerPlayer player, LivingEntity victim) {
			if (victim.getScale() < 1.5) return;
			for (int i = 0; i < 2; i++) drop(player.level(), victim.position().add(0, 1, 0), Gifts.roll(1, random));
		}
	}

	/** One fast horse for everyone. It only knows one direction: far away. */
	private static final class Cavalry extends Run {
		private final Map<UUID, net.minecraft.world.entity.animal.equine.Horse> horses = new HashMap<>();

		@Override
		protected void join(ServerPlayer player) {
			if (horses.containsKey(player.getUUID())) return;
			var horse = spawn(EntityTypes.HORSE, player.level(), player.position(), h -> {
				h.setTamed(true);
				h.setAge(0);
				h.setPermanentlyInvulnerable(true);
				h.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
				h.setItemSlot(EquipmentSlot.BODY, new ItemStack(Items.GOLDEN_HORSE_ARMOR));
				h.setDropChance(EquipmentSlot.SADDLE, 0);
				h.setDropChance(EquipmentSlot.BODY, 0);
				h.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.44);
				h.getAttribute(Attributes.JUMP_STRENGTH).setBaseValue(1.15);
				h.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(1.6);
				h.setYRot(player.getYRot());
			});
			if (horse == null) return;
			horses.put(player.getUUID(), horse);
			player.startRiding(horse, true, true);
			particles(player.level(), ParticleTypes.POOF, player.position(), 40, 0.8, 0.05);
			sound(player, SoundEvents.HORSE_ANGRY, 1, 1);
			sound(player, SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(2).value(), 1, 1);
		}

		@Override
		protected void tick(ServerPlayer player) {
			var horse = horses.get(player.getUUID());
			if (horse == null || player.getVehicle() != horse) return;
			softLanding(player, 60);
			if (horse.getKnownMovement().horizontalDistanceSqr() > 0.04) {
				if (every(2)) particles(player.level(), new DustParticleOptions(java.awt.Color.HSBtoRGB(time * 0.03F, 0.9F, 1) & 0xFFFFFF, 1.6F), horse.position().add(0, 0.6, 0), 4, 0.35, 0);
				for (Mob mob : monsters(player.level(), horse.position(), 2.2)) {
					mob.hurtServer(player.level(), player.damageSources().playerAttack(player), 6);
					push(mob, player.getLookAngle().multiply(1, 0, 1).scale(1.2).add(0, 0.6, 0));
				}
			}
		}
	}

	/** Monsters hold flowers and dance. The peace is as good as you are. */
	private static final class Truce extends Run {
		private boolean broken;
		private final Map<Mob, ItemStack> hands = new HashMap<>();

		@Override
		protected void tick() {
			if (broken) return;
			if (every(10)) each(p -> monsters(p.level(), p.position(), 32).forEach(m -> {
				m.setTarget(null);
				if (!hands.containsKey(m)) {
					hands.put(m, m.getMainHandItem().copy());
					m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(choose(List.of(Items.POPPY, Items.DANDELION, Items.CORNFLOWER))));
				}
				particles(p.level(), random.nextInt(3) == 0 ? ParticleTypes.HEART : ParticleTypes.NOTE, m.position().add(0, m.getBbHeight() + 0.3, 0), 1, 0.2, 1);
				if (m.onGround()) push(m, new Vec3(0, 0.3, 0));
				m.setYRot(m.getYRot() + 45);
			}));
			if (every(20)) each(p -> sound(p, time % 40 == 0 ? SoundEvents.NOTE_BLOCK_FLUTE.value() : SoundEvents.NOTE_BLOCK_HARP.value(), 0.5F, 0.8F + random.nextFloat() * 0.6F));
		}

		@Override
		protected double visibility(ServerPlayer player) {
			return broken ? 1.5 : 0;
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return !broken && source.getEntity() instanceof Enemy ? 0 : amount;
		}

		@Override
		protected float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
			if (broken || !(victim instanceof Enemy)) return amount;
			broken = true;
			each(p -> {
				say(p, "broken");
				sound(p, SoundEvents.WITHER_SPAWN, 0.5F, 1.6F);
				monsters(p.level(), p.position(), 32).forEach(m -> {
					m.setTarget(player);
					m.addEffect(new MobEffectInstance(MobEffects.SPEED, 300, 0));
					particles(p.level(), ParticleTypes.ANGRY_VILLAGER, m.position().add(0, m.getBbHeight(), 0), 6, 0.3, 0);
				});
			});
			returnHands();
			return amount;
		}

		private void returnHands() {
			hands.forEach((m, stack) -> {
				if (m.isAlive()) m.setItemSlot(EquipmentSlot.MAINHAND, stack);
			});
			hands.clear();
		}

		@Override
		protected void stop() {
			returnHands();
			if (!broken && time >= length) each(p -> Gifts.give(p, 1, random));
		}
	}

	/** They look like creepers and hiss like creepers, but they only want to celebrate. */
	private static final class CreeperParty extends Run {
		private final List<Creeper> guests = new ArrayList<>();

		@Override
		protected void start() {
			each(p -> {
				for (int i = 0; i < 4; i++) {
					BlockPos spot = spot(p, 7, 13);
					if (spot == null) continue;
					Creeper c = spawn(EntityTypes.CREEPER, p.level(), center(spot), m -> {
						m.setCustomName(Component.translatable("event.lockout.creeper_party.guest"));
						m.setTarget(p);
					});
					if (c != null) {
						guests.add(c);
						change(c, Attributes.SCALE, 0.7 + random.nextDouble() * 0.6);
						change(c, Attributes.FOLLOW_RANGE, 3);
					}
				}
			});
		}

		@Override
		protected void tick() {
			for (Creeper c : List.copyOf(guests)) {
				if (!c.isAlive()) {
					guests.remove(c);
					continue;
				}
				ServerLevel level = (ServerLevel) c.level();
				if (every(8)) particles(level, ParticleTypes.NOTE, c.position().add(0, 2, 0), 1, 0.3, 1);
				if (c.getSwelling(1) < 0.75F && left() > 5) continue;
				guests.remove(c);
				CompoundTag tag = at(c.position().add(0, 1, 0));
				showAll("confetti", tag);
				sound(c, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 2, 1);
				sound(c, SoundEvents.PLAYER_LEVELUP, 1, 1.6F);
				for (int i = 0; i < 2; i++) drop(level, c.position().add(0, 0.8, 0), Gifts.roll(random.nextInt(4) == 0 ? 2 : 1, random));
				for (ServerPlayer p : players()) if (p.level() == level && p.distanceTo(c) < 6) {
					launch(p, p.position().subtract(c.position()).normalize().scale(0.6).add(0, 0.65, 0));
					softLanding(p, 60);
				}
				c.discard();
			}
			if (guests.isEmpty() && time > 20) endNow();
		}
	}

	/** It never moves while someone looks. Turn around and it is closer. */
	private static final class Statue extends Run {
		private Mob statue;
		private ServerPlayer prey;

		@Override
		protected void start() {
			prey = choose(players());
			Vec3 behind = prey.position().subtract(prey.getLookAngle().multiply(1, 0, 1).normalize().scale(14));
			BlockPos spot = ground(prey.level(), (int) behind.x, (int) behind.z, prey.getBlockY(), 8, 8);
			if (spot == null) spot = spot(prey, 10, 16);
			if (spot == null) spot = prey.blockPosition();
			statue = spawn(EntityTypes.WITHER_SKELETON, prey.level(), center(spot), m -> {
				m.setNoAi(true);
				m.setPermanentlyInvulnerable(true);
				m.setSilent(true);
				m.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
				m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
				m.setDropChance(EquipmentSlot.HEAD, 0);
				m.getAttribute(Attributes.SCALE).setBaseValue(1.15);
			});
			each(p -> sound(p, SoundEvents.CREAKING_SPAWN, 2, 0.6F));
		}

		private boolean seen() {
			for (ServerPlayer p : players()) {
				if (p.level() != statue.level() || p.distanceTo(statue) > 60) continue;
				Vec3 to = statue.position().add(0, statue.getBbHeight() * 0.6, 0).subtract(p.getEyePosition());
				if (to.normalize().dot(p.getLookAngle()) > 0.45 && p.hasLineOfSight(statue)) return true;
			}
			return false;
		}

		@Override
		protected void tick() {
			if (statue == null || time < 20) return;
			if (!prey.isAlive() || prey.level() != statue.level()) {
				prey = players().stream().filter(p -> p.level() == statue.level()).findFirst().orElse(null);
				if (prey == null) {
					endNow();
					return;
				}
			}
			if (seen()) {
				number(prey, 0);
				return;
			}
			Vec3 way = prey.position().subtract(statue.position());
			double distance = way.horizontalDistance();
			if (distance < 1.3) {
				hurtBy(prey, prey.damageSources().mobAttack(statue), 7 * power);
				prey.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 70, 0, false, false));
				sound(prey, SoundEvents.ELDER_GUARDIAN_CURSE, 1, 1.4F);
				show(prey, "zap", new CompoundTag());
				BlockPos back = spot(prey, 12, 18);
				if (back != null) statue.snapTo(center(back));
				caught.add(prey.getUUID());
				prey = choose(players().stream().filter(p -> p.level() == statue.level()).toList());
				return;
			}
			Vec3 step = way.multiply(1, 0, 1).normalize().scale(Math.min(0.3 * power, distance));
			BlockPos to = ground((ServerLevel) statue.level(), (int) Math.floor(statue.getX() + step.x), (int) Math.floor(statue.getZ() + step.z), statue.getBlockY(), 3, 12);
			double y = to == null ? prey.getY() : to.getY();
			statue.snapTo(statue.getX() + step.x, y, statue.getZ() + step.z, (float) Math.toDegrees(Math.atan2(-way.x, way.z)), 0);
			statue.setYHeadRot(statue.getYRot());
			statue.setYBodyRot(statue.getYRot());
			if (count(prey, 1) % 7 == 1) sound(statue, SoundEvents.GRINDSTONE_USE, 1, 0.5F);
		}

		private final Set<UUID> caught = new HashSet<>();

		@Override
		protected void stop() {
			if (time >= length) each(p -> {
				if (!caught.contains(p.getUUID())) reward(p, 2);
			});
		}
	}

	private static final class Bodyguard extends Run {
		private final Map<UUID, Mob> guards = new HashMap<>();

		@Override
		protected void join(ServerPlayer player) {
			if (guards.containsKey(player.getUUID())) return;
			BlockPos spot = spot(player, 2, 4);
			var golem = spawn(EntityTypes.IRON_GOLEM, player.level(), center(spot == null ? player.blockPosition() : spot), g -> {
				g.setPlayerCreated(true);
				g.setCustomName(Component.translatable("event.lockout.bodyguard.name", player.getName()));
				g.setCustomNameVisible(true);
				g.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
				g.setDropChance(EquipmentSlot.HEAD, 0);
			});
			if (golem == null) return;
			change(golem, Attributes.SCALE, 0.8);
			change(golem, Attributes.MOVEMENT_SPEED, 1.7);
			guards.put(player.getUUID(), golem);
			sound(golem, SoundEvents.IRON_GOLEM_REPAIR, 1, 0.8F);
		}

		@Override
		protected void tick(ServerPlayer player) {
			Mob golem = guards.get(player.getUUID());
			if (golem == null || !golem.isAlive() || !every(10)) return;
			if (golem.level() == player.level() && golem.distanceTo(player) > 20) golem.snapTo(player.position());
			Mob enemy = monsters(player.level(), player.position(), 12).stream().min(Comparator.comparingDouble(m -> m.distanceToSqr(player))).orElse(null);
			golem.setTarget(enemy);
			if (enemy == null && golem.distanceTo(player) > 4) walk(golem, player.position(), 1.2);
		}

		/** Bullets are his job. */
		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			Mob golem = guards.get(player.getUUID());
			if (golem == null || !golem.isAlive() || golem.distanceTo(player) > 10 || source.getEntity() == null) return amount;
			golem.hurtServer(player.level(), golem.damageSources().generic(), amount);
			particles(player.level(), ParticleTypes.CRIT, golem.position().add(0, 1.5, 0), 12, 0.4, 0.2);
			return amount * 0.35F;
		}
	}

	/** A farm falls from the sky, gently. */
	private static final class Parachute extends Run {
		private int count;

		@Override
		protected void tick() {
			if (!every(22) || left() < 160 || count >= 14) return;
			ServerPlayer p = choose(players());
			if (!p.level().canSeeSky(p.blockPosition().above())) return;
			count++;
			Vec3 at = new Vec3(p.getX() + random.nextGaussian() * 9, p.getY() + 28, p.getZ() + random.nextGaussian() * 9);
			EntityType<? extends Mob> type = choose(List.of(EntityTypes.COW, EntityTypes.SHEEP, EntityTypes.PIG, EntityTypes.COW, EntityTypes.CHICKEN, EntityTypes.GOAT, EntityTypes.LLAMA));
			Mob animal = release(type, p.level(), at, m -> m.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 600, 0, false, false)));
			if (animal == null) return;
			CompoundTag tag = new CompoundTag();
			tag.putInt("entity", animal.getId());
			showAll("chute", tag);
			if (random.nextInt(3) == 0) release(EntityTypes.ITEM, p.level(), at, i -> i.setItem(Gifts.roll(1, random)));
		}
	}

	/** Someone paid for your head. They come with torches and a horn, and they carry what they were paid. */
	private static final class Hunters extends Run {
		private int alive;

		@Override
		protected void warn(int left) {
			if (left % 40 == 0) each(p -> sound(p, SoundEvents.RAID_HORN.value(), 4, 0.8F + (140 - left) / 400F));
		}

		@Override
		protected void start() {
			each(p -> {
				int count = (int) Math.round(2 * power) + 1;
				for (int i = 0; i < count; i++) {
					BlockPos spot = spot(p, 15, 22);
					if (spot == null) spot = spot(p, 6, 14);
					if (spot == null) continue;
					int role = i;
					EntityType<? extends Mob> type = i == 0 ? EntityTypes.VINDICATOR : i == 1 ? EntityTypes.PILLAGER : EntityTypes.HUSK;
					Mob m = spawn(type, p.level(), center(spot), h -> {
						h.setCustomName(Component.translatable("event.lockout.hunters.role" + Math.min(2, role)));
						h.setCustomNameVisible(true);
						h.setTarget(p);
						h.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TORCH));
						h.setDropChance(EquipmentSlot.OFFHAND, 0);
						h.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0, false, false));
					});
					if (m == null) continue;
					change(m, Attributes.FOLLOW_RANGE, 3);
					change(m, Attributes.ATTACK_DAMAGE, 0.55);
					alive++;
				}
			});
		}

		@Override
		protected void tick(ServerPlayer player) {
			if (every(30)) monsters(player.level(), player.position(), 30).stream().filter(m -> m.entityTags().contains(TAG) && m.getTarget() == null).forEach(m -> m.setTarget(player));
		}

		@Override
		protected void kill(ServerPlayer player, LivingEntity victim) {
			if (!victim.entityTags().contains(TAG)) return;
			drop(player.level(), victim.position().add(0, 0.5, 0), Gifts.roll(2, random));
			if (--alive > 0) return;
			each(p -> reward(p, 2));
			endNow();
		}
	}

	/** All monsters are invisible. Footprints and breath give them away. */
	private static final class Chameleon extends Run {
		private final Set<Mob> hidden = new HashSet<>();

		@Override
		protected void tick() {
			if (every(10)) each(p -> monsters(p.level(), p.position(), 32).forEach(m -> {
				if (hidden.add(m)) particles(p.level(), ParticleTypes.POOF, m.position().add(0, 1, 0), 12, 0.3, 0.02);
				m.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30, 0, false, false));
			}));
			if (every(4)) hidden.forEach(m -> {
				if (!m.isAlive() || !(m.level() instanceof ServerLevel level)) return;
				if (m.getDeltaMovement().horizontalDistanceSqr() > 0.0005) particles(level, dust(level.getBlockState(under(m))), m.position(), 3, 0.15, 0.02);
				if (random.nextInt(4) == 0) particles(level, new DustParticleOptions(0xFF3030, 0.7F), m.getEyePosition(), 2, 0.08, 0);
			});
		}

		@Override
		protected void kill(ServerPlayer player, LivingEntity victim) {
			drop(player.level(), victim.position().add(0, 0.5, 0), Gifts.roll(1, random));
		}

		@Override
		protected void stop() {
			hidden.forEach(m -> m.removeEffect(MobEffects.INVISIBILITY));
		}
	}

	/** A masked fox helps itself. What it carries always comes back in the end. */
	private static final class Thief extends Run {
		private Fox fox;
		private ServerPlayer victim;
		private ItemStack stolen = ItemStack.EMPTY;

		/** A full stack that hurts a little, never the held item, armour or something special. */
		static int loot(ServerPlayer p) {
			List<Integer> slots = new ArrayList<>();
			for (int i = 0; i < 36; i++) {
				if (i != p.getInventory().getSelectedSlot() && !p.getInventory().getItem(i).isEmpty()) slots.add(i);
			}
			return slots.isEmpty() ? -1 : slots.get(p.getRandom().nextInt(slots.size()));
		}

		@Override
		protected void start() {
			List<ServerPlayer> rich = players().stream().filter(p -> loot(p) >= 0).toList();
			if (rich.isEmpty()) {
				endNow();
				return;
			}
			victim = choose(rich);
			BlockPos spot = spot(victim, 2, 3);
			fox = spawn(EntityTypes.FOX, victim.level(), center(spot == null ? victim.blockPosition() : spot), f -> {
				f.setCustomName(Component.translatable("event.lockout.thief.name"));
				f.setCustomNameVisible(true);
				f.setGlowingTag(true);
			});
			change(fox, Attributes.MOVEMENT_SPEED, 1.1);
			int slot = loot(victim);
			stolen = victim.getInventory().getItem(slot).copy();
			victim.getInventory().setItem(slot, ItemStack.EMPTY);
			fox.setItemSlot(EquipmentSlot.MAINHAND, stolen.copyWithCount(1));
			fox.setDropChance(EquipmentSlot.MAINHAND, 0);
			sound(fox, SoundEvents.FOX_SNIFF, 2, 1.2F);
			sound(victim, SoundEvents.ITEM_PICKUP, 1, 0.6F);
			data.putInt("thief", fox.getId());
		}

		@Override
		protected void tick() {
			if (stolen.isEmpty()) return;
			if (!fox.isAlive()) {
				giveBack(fox.position().add(0, 0.5, 0), true);
				endNow();
				return;
			}
			if (every(12)) {
				ServerPlayer hunter = players().stream().filter(p -> p.level() == fox.level()).min(Comparator.comparingDouble(p -> p.distanceToSqr(fox))).orElse(victim);
				Vec3 away = fox.position().subtract(hunter.position()).multiply(1, 0, 1).normalize().yRot((random.nextFloat() - 0.5F) * 1.6F).scale(9);
				if (fox.distanceTo(hunter) < 16) walk(fox, fox.position().add(away), 1.5);
				if (random.nextInt(5) == 0) sound(fox, SoundEvents.FOX_SCREECH, 1, 1.4F);
			}
			if (every(3)) particles((ServerLevel) fox.level(), ParticleTypes.WAX_ON, fox.position().add(0, 0.4, 0), 1, 0.2, 0.1);
		}

		private void giveBack(Vec3 at, boolean caught) {
			if (stolen.isEmpty()) return;
			if (caught) {
				drop((ServerLevel) fox.level(), at, stolen);
				drop((ServerLevel) fox.level(), at, Gifts.roll(2, random));
			} else {
				Gifts.hand(victim, stolen);
				say(victim, "back");
			}
			stolen = ItemStack.EMPTY;
		}

		@Override
		protected void stop() {
			giveBack(Vec3.ZERO, false);
		}
	}
}
