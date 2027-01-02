package dev.lockout.events;

import com.mojang.math.Transformation;
import dev.lockout.events.Catalog.Group;
import dev.lockout.game.Marks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Things players can suddenly do, and creatures that should not exist. */
final class PowerEvents {
	private PowerEvents() {
	}

	static List<EventDef> mechanics() {
		Group g = new Group("mechanics");
		g.add("tnt_throw", "tnt_minecart", "mixed", 3, 35, 1.1, "swing", s -> true, TntThrow::new);
		g.add("cow_cannon", "beef", "good", 2, 40, 1.1, "swing", s -> true, CowCannon::new);
		g.add("be_creeper", "creeper_head", "mixed", 3, 45, 1.1, "sneak body", s -> true, BeCreeper::new);
		g.add("bulldozer", "iron_shovel", "good", 2, 35, 1, "mining speed", s -> !s.end(), Bulldozer::new);
		g.add("big_dig", "diamond_pickaxe", "good", 2, 50, 1.1, "drops mining", s -> true, BigDig::new);
		return g.list;
	}

	static List<EventDef> loot() {
		Group g = new Group("loot");
		g.add("item_rain", "hopper", "good", 2, 25, 1.1, "sky", s -> true, ItemRain::new);
		g.add("double_or_nothing", "gold_nugget", "mixed", 3, 30, 1, "sneak card", Scene::holding, DoubleOrNothing::new);
		g.add("loot_llama", "light_blue_carpet", "good", 3, 45, 1.1, "mobs", s -> s.grounded() && s.room(2), LootLlama::new);
		return g.list;
	}

	static List<EventDef> mobs() {
		Group g = new Group("mobs");
		g.add("creeper_rain", "gunpowder", "bad", 5, 24, 1, "sky mobs", Scene::anyOutside, CreeperRain::new);
		g.add("tnt_chickens", "egg", "bad", 4, 36, 1.1, "mobs", s -> s.grounded(), TntChickens::new);
		g.add("killer_bunnies", "carrot", "bad", 4, 40, 1, "mobs", s -> s.grounded(), KillerBunnies::new);
		g.add("bee_swarm", "honeycomb", "bad", 4, 35, 1, "mobs", s -> !s.nether() && !s.end(), BeeSwarm::new);
		g.add("ghast_tennis", "ghast_tear", "bad", 5, 50, 1, "mobs sky", s -> s.outside() && s.grounded(), GhastTennis::new);
		g.add("mini_wither", "wither_skeleton_skull", "bad", 5, 55, 0.8, "mobs", s -> s.grounded() && s.players().stream().allMatch(p -> p.getHealth() > 10), MiniWither::new);
		g.add("mob_tower", "ladder", "mixed", 2, 35, 1, "mobs", s -> s.players().stream().anyMatch(p -> MobTower.near(p).size() > 2), MobTower::new);
		return g.list;
	}

	static List<EventDef> rules() {
		Group g = new Group("rules");
		g.add("one_hit", "netherite_sword", "bad", 5, 35, 1.1, "health mobs", s -> s.grounded(), OneHit::new);
		return g.list;
	}

	static Level.ExplosionInteraction force(double power) {
		return power < 1 ? Level.ExplosionInteraction.NONE : Level.ExplosionInteraction.TNT;
	}

	// ------------------------------------------------------------------ powers

	/** Two seconds of fuse. It does not care who threw it. */
	private static final class TntThrow extends Run {
		private final Map<UUID, Integer> ready = new HashMap<>();

		@Override
		protected void punch(ServerPlayer p) {
			if (ready.getOrDefault(p.getUUID(), 0) > time) return;
			ready.put(p.getUUID(), time + 3);
			Vec3 look = p.getLookAngle();
			release(EntityTypes.TNT, p.level(), p.getEyePosition().add(look.scale(0.8)).add(0, -0.4, 0), t -> {
				t.setFuse(40);
				t.setDeltaMovement(look.scale(1.25).add(0, 0.25, 0));
			});
			sound(p, SoundEvents.TNT_PRIMED, 1, 1.2F);
			sound(p, SoundEvents.SNOWBALL_THROW, 1, 0.6F);
		}
	}

	private static final class CowCannon extends Run {
		private record Shot(Cow cow, ServerPlayer owner, int at) {
		}

		private final List<Shot> shots = new ArrayList<>();
		private final Map<UUID, Integer> ready = new HashMap<>();

		@Override
		protected void tick(ServerPlayer p) {
			if (!swung(p) || ready.getOrDefault(p.getUUID(), 0) > time) return;
			ready.put(p.getUUID(), time + 4);
			Vec3 look = p.getLookAngle();
			Cow cow = spawn(EntityTypes.COW, p.level(), p.getEyePosition().add(look.scale(1.8)).add(0, -0.7, 0), c -> {
				c.setDeltaMovement(look.scale(2).add(0, 0.2, 0));
				c.setYRot(p.getYRot());
			});
			if (cow == null) return;
			shots.add(new Shot(cow, p, time));
			sound(p, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1, 0.6F);
			sound(p, named("entity.cow.hurt"), 1.2F, 0.7F + random.nextFloat() * 0.8F);
			particles(p.level(), ParticleTypes.CLOUD, cow.position().add(0, 0.7, 0), 12, 0.2, 0.08);
		}

		@Override
		protected void tick() {
			shots.removeIf(s -> {
				int age = time - s.at;
				Cow cow = s.cow;
				ServerLevel level = (ServerLevel) cow.level();
				farParticles(level, ParticleTypes.SMOKE, cow.position().add(0, 0.7, 0), 2, 0.2, 0.01);
				if (cow.isAlive() && age < 50 && (age < 3 || !cow.onGround() && !cow.horizontalCollision && !cow.isInWater())
						&& Run.mobs(level, cow.position(), 1.6).stream().allMatch(m -> m instanceof Cow)) return false;
				Vec3 at = cow.position().add(0, 0.6, 0);
				farParticles(level, ParticleTypes.EXPLOSION, at, 3, 0.6, 0);
				farParticles(level, dust(Blocks.REDSTONE_BLOCK.defaultBlockState()), at, 30, 0.5, 0.2);
				sound(level, at, SoundEvents.GENERIC_EXPLODE.value(), 1, 1.5F);
				sound(level, at, named("entity.cow.death"), 1.5F, 1);
				for (Mob m : Run.mobs(level, at, 4)) {
					if (m == cow || m instanceof Cow) continue;
					m.hurtServer(level, level.damageSources().playerAttack(s.owner), 11);
					push(m, m.position().subtract(at).normalize().scale(0.8).add(0, 0.4, 0));
				}
				if (random.nextInt(3) == 0) drop(level, at, new ItemStack(Items.COOKED_BEEF));
				cow.discard();
				return true;
			});
		}
	}

	/** Hiss, then boom. The best part: you are the one who walks away from it. */
	private static final class BeCreeper extends Run {
		private static final int FUSE = 26;
		private final Map<UUID, Integer> safe = new HashMap<>();

		@Override
		protected void tick(ServerPlayer p) {
			int charge = number(p);
			if (charge < 0) {
				number(p, charge + 1);
				return;
			}
			if (!p.isShiftKeyDown()) {
				if (charge > 0) number(p, 0);
				gauge(p, 0, FUSE);
				return;
			}
			number(p, ++charge);
			gauge(p, charge, FUSE);
			if (charge == 1) sound(p, SoundEvents.CREEPER_PRIMED, 1.2F, 1);
			if (charge % 4 == 0) particles(p.level(), ParticleTypes.SMOKE, p.position().add(0, 1, 0), 8, 0.3, 0.02);
			if (charge < FUSE) return;
			number(p, -50);
			gauge(p, 0, FUSE);
			safe.put(p.getUUID(), time + 1);
			p.level().explode(p, p.getX(), p.getY() + 0.4, p.getZ(), 4.2F, force(power));
			launch(p, new Vec3(0, 0.9, 0));
			softLanding(p, 80);
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return source.is(DamageTypeTags.IS_EXPLOSION) && source.getEntity() == player && safe.getOrDefault(player.getUUID(), -1) >= time ? 0 : amount;
		}
	}

	/** Sprint through hills. Chests and everything harder than obsidian's little brother stay where they are. */
	private static final class Bulldozer extends Run {
		@Override
		protected void join(ServerPlayer p) {
			multiply(p, Attributes.MOVEMENT_SPEED, 1.35);
			add(p, Attributes.STEP_HEIGHT, 0.5);
		}

		@Override
		protected void tick(ServerPlayer p) {
			if (!p.isSprinting()) return;
			Vec3 dir = Vec3.directionFromRotation(0, p.getYRot()), right = new Vec3(dir.z, 0, -dir.x);
			boolean any = false;
			for (double far = 0.7; far <= 2.2; far += 0.7) for (int side = -1; side <= 1; side++) for (int y = 0; y <= 2; y++) {
				BlockPos pos = BlockPos.containing(p.position().add(dir.scale(far)).add(right.scale(side)).add(0, y + 0.1, 0));
				BlockState state = p.level().getBlockState(pos);
				if (!mineable(p.level(), pos, state, 5) || state.getCollisionShape(p.level(), pos).isEmpty()) continue;
				p.level().destroyBlock(pos, true, p);
				any = true;
			}
			if (any && every(3)) sound(p, named("block.deepslate.break"), 0.8F, 0.6F);
			for (Mob m : Run.mobs(p.level(), p.position().add(dir), 1.6)) {
				if (!(m instanceof Enemy)) continue;
				m.hurtServer(p.level(), p.damageSources().playerAttack(p), 7);
				push(m, dir.scale(1.1).add(0, 0.5, 0));
			}
		}
	}

	private static boolean mineable(ServerLevel level, BlockPos pos, BlockState state, double hardest) {
		float hardness = state.getDestroySpeed(level, pos);
		return !state.isAir() && hardness >= 0 && hardness <= hardest && !state.hasBlockEntity() && state.getFluidState().isEmpty();
	}

	/** One block takes 26 others with it. */
	private static final class BigDig extends Run {
		private boolean busy;

		@Override
		protected void broken(ServerPlayer p, BlockPos center, BlockState state) {
			if (busy || p.isShiftKeyDown() || state.getDestroySpeed(p.level(), center) <= 0) return;
			busy = true;
			try {
				// Away from the player, so nobody digs away the ground below the own feet.
				Direction dir = Direction.getApproximateNearest(p.getLookAngle());
				BlockPos middle = center.relative(dir);
				double hardest = Math.max(1.5, state.getDestroySpeed(p.level(), center) + 1.5);
				for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-1, -1, -1), middle.offset(1, 1, 1))) {
					if (mineable(p.level(), pos, p.level().getBlockState(pos), hardest)) p.level().destroyBlock(pos.immutable(), true, p);
				}
				sound(p.level(), Vec3.atCenterOf(center), SoundEvents.GENERIC_EXPLODE.value(), 0.4F, 1.6F);
			} finally {
				busy = false;
			}
		}
	}

	// ------------------------------------------------------------------ loot

	/** Truly random. A diamond, a dead bush, whatever. */
	private static final class ItemRain extends Run {
		private static final List<String> NEVER = List.of("command", "barrier", "bedrock", "structure", "jigsaw", "light", "debug", "spawner", "portal", "reinforced", "ender_dragon", "wither_spawn", "knowledge", "vault", "test_", "air",
				"end_crystal", "dragon_egg", "elytra", "potion", "tipped");
		private List<Item> pool;

		@Override
		protected void start() {
			pool = BuiltInRegistries.ITEM.stream().filter(i -> {
				var id = BuiltInRegistries.ITEM.getKey(i);
				return id.getNamespace().equals("minecraft") && NEVER.stream().noneMatch(id.getPath()::contains);
			}).toList();
		}

		@Override
		protected void tick(ServerPlayer p) {
			if (!every(7)) return;
			BlockPos from = p.blockPosition().offset((int) (random.nextGaussian() * 4), 2, (int) (random.nextGaussian() * 4));
			if (!p.level().getBlockState(from).isAir()) return;
			for (int i = 0; i < 12 && p.level().getBlockState(from.above()).isAir(); i++) from = from.above();
			Item item = Gifts.pick(pool, random);
			drop(p.level(), Vec3.atCenterOf(from), new ItemStack(item, 1 + random.nextInt(Math.min(6, item.getDefaultMaxStackSize()))));
			sound(p.level(), Vec3.atCenterOf(from), SoundEvents.ITEM_PICKUP, 0.8F, 0.6F);
		}
	}

	private static final class DoubleOrNothing extends Run {
		private static final int WAIT = 44;

		private record Bet(ItemStack stack, int until) {
		}

		private final Map<UUID, Bet> bets = new HashMap<>();

		@Override
		protected void join(ServerPlayer p) {
			gauge(p, 3 - number(p), 3);
		}

		@Override
		protected void tick(ServerPlayer p) {
			Bet bet = bets.get(p.getUUID());
			if (bet == null) {
				if (!sneaked(p) || number(p) >= 3 || left() < WAIT + 5) return;
				ItemStack held = p.getMainHandItem();
				if (held.isEmpty() || Marks.borrowed(held) || held.has(DataComponents.CONTAINER) || held.has(DataComponents.BUNDLE_CONTENTS)) return;
				count(p, 1);
				gauge(p, 3 - number(p), 3);
				bets.put(p.getUUID(), new Bet(held.copy(), time + WAIT));
				p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				say(p, "bet", held.getCount(), bets.get(p.getUUID()).stack.getHoverName());
				return;
			}
			int left = bet.until - time;
			if (left > 0) {
				if (left % Math.max(2, 9 - left / 6) == 0) sound(p, SoundEvents.NOTE_BLOCK_HAT.value(), 1, 2 - left / 40F);
				return;
			}
			bets.remove(p.getUUID());
			if (random.nextBoolean()) {
				Gifts.hand(p, bet.stack.copy());
				Gifts.hand(p, bet.stack.copy());
				say(p, "won");
				sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 1, 1.2F);
				particles(p.level(), ParticleTypes.TOTEM_OF_UNDYING, p.position().add(0, 1.4, 0), 60, 0.3, 0.4);
			} else {
				say(p, "lost");
				sound(p, SoundEvents.VILLAGER_NO, 1, 0.8F);
				sound(p, SoundEvents.ITEM_BREAK.value(), 1, 0.7F);
				particles(p.level(), ParticleTypes.LARGE_SMOKE, p.position().add(0, 1.2, 0), 20, 0.3, 0.03);
			}
		}

		/** A bet that was never decided goes back. */
		@Override
		protected void stop() {
			for (ServerPlayer p : match.online()) {
				Bet bet = bets.remove(p.getUUID());
				if (bet != null) Gifts.hand(p, bet.stack.copy());
			}
		}
	}

	private static final class LootLlama extends Run {
		private static final int HITS = 6;
		private Llama llama;
		private int hits;

		@Override
		protected void start() {
			ServerPlayer p = choose(players());
			BlockPos spot = spot(p, 6, 12);
			llama = spawn(EntityTypes.LLAMA, p.level(), spot == null ? p.position() : center(spot), l -> {
				l.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
				l.setHealth(200);
				l.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.34);
				l.addEffect(new MobEffectInstance(MobEffects.GLOWING, length, 0, false, false));
				l.setItemSlot(net.minecraft.world.entity.EquipmentSlot.BODY, Gifts.parse("light_blue_carpet"));
			});
			each(o -> gauge(o, HITS, HITS));
		}

		@Override
		protected void tick() {
			if (llama == null || !llama.isAlive()) {
				endNow();
				return;
			}
			if (every(3)) farParticles((ServerLevel) llama.level(), ParticleTypes.HAPPY_VILLAGER, llama.position().add(0, 1.2, 0), 2, 0.6, 0);
			if (!every(8)) return;
			ServerPlayer near = players().stream().filter(p -> p.level() == llama.level()).min(Comparator.comparingDouble(p -> p.distanceToSqr(llama))).orElse(null);
			if (near == null || near.distanceTo(llama) > 22) return;
			Vec3 away = llama.position().subtract(near.position()).multiply(1, 0, 1).normalize().yRot((float) (random.nextGaussian() * 0.6)).scale(9).add(llama.position());
			llama.getNavigation().moveTo(away.x, away.y, away.z, 1.25);
			if (llama.horizontalCollision && llama.onGround()) llama.setDeltaMovement(llama.getDeltaMovement().add(0, 0.5, 0));
		}

		@Override
		protected float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
			if (victim != llama) return amount;
			hits++;
			each(o -> gauge(o, Math.max(0, HITS - hits), HITS));
			drop((ServerLevel) llama.level(), llama.position().add(0, 1.2, 0), Gifts.roll(1, random));
			sound(llama, named("entity.llama.hurt"), 1.5F, 1.2F);
			if (hits == HITS) {
				Vec3 at = llama.position().add(0, 1, 0);
				ServerLevel level = (ServerLevel) llama.level();
				farParticles(level, ParticleTypes.TOTEM_OF_UNDYING, at, 120, 0.4, 0.6);
				sound(level, at, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 2, 1);
				for (int i = 0; i < 4 + players().size() * 3; i++) drop(level, at.add(random.nextGaussian() * 0.6, 0.4, random.nextGaussian() * 0.6), Gifts.roll(i < players().size() ? 2 : 1, random));
				endNow();
			}
			return 0.1F;
		}
	}

	// ------------------------------------------------------------------ mobs

	/** They come down silently. That is the last silent thing about them. */
	private static final class CreeperRain extends Run {
		private final List<Creeper> falling = new ArrayList<>();

		@Override
		protected void tick(ServerPlayer p) {
			if (left() < 50 || !every(power > 1 ? 9 : power < 1 ? 22 : 14) || !p.level().canSeeSky(p.blockPosition().above())) return;
			Vec3 at = p.position().add(p.getKnownMovement().multiply(20, 0, 20)).add(random.nextGaussian() * 5, 24, random.nextGaussian() * 5);
			if (!p.level().getBlockState(BlockPos.containing(at)).isAir()) return;
			Creeper creeper = spawn(EntityTypes.CREEPER, p.level(), at, c -> c.setDeltaMovement(0, -0.6, 0));
			if (creeper != null) falling.add(creeper);
		}

		@Override
		protected void tick() {
			falling.removeIf(c -> {
				if (c.isRemoved()) return true;
				farParticles((ServerLevel) c.level(), ParticleTypes.CLOUD, c.position().add(0, 1.8, 0), 1, 0.1, 0);
				if (!c.onGround() && !c.isInWater()) return false;
				c.ignite();
				return true;
			});
		}
	}

	/** They only want to cuddle. With a lit fuse on the head. */
	private static final class TntChickens extends Run {
		private final Map<Chicken, Integer> fuses = new HashMap<>();
		private final Map<Chicken, Entity> hats = new HashMap<>();

		@Override
		protected void tick(ServerPlayer p) {
			if (left() < 60 || !every(power > 1 ? 24 : power < 1 ? 55 : 36)) return;
			BlockPos spot = spot(p, 9, 16);
			if (spot == null) return;
			Chicken chicken = spawn(EntityTypes.CHICKEN, p.level(), center(spot), c -> {
				c.getAttribute(Attributes.SCALE).setBaseValue(1.3);
				c.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40);
				c.setHealth(40);
			});
			if (chicken == null) return;
			var hat = spawn(EntityTypes.BLOCK_DISPLAY, p.level(), chicken.position(), d -> {
				d.setBlockState(Blocks.TNT.defaultBlockState());
				d.setTransformation(new Transformation(new Vector3f(-0.35F, 0, -0.35F), new Quaternionf(), new Vector3f(0.7F, 0.7F, 0.7F), new Quaternionf()));
			});
			if (hat != null) {
				hat.startRiding(chicken, true, true);
				hats.put(chicken, hat);
			}
			fuses.put(chicken, 0);
			sound(p.level(), chicken.position(), named("entity.chicken.ambient"), 2, 0.6F);
		}

		@Override
		protected void tick() {
			fuses.entrySet().removeIf(entry -> {
				Chicken c = entry.getKey();
				ServerLevel level = (ServerLevel) c.level();
				if (c.isRemoved()) {
					takeHat(c);
					return true;
				}
				ServerPlayer prey = players().stream().filter(p -> p.level() == level).min(Comparator.comparingDouble(p -> p.distanceToSqr(c))).orElse(null);
				int fuse = entry.getValue();
				if (fuse == 0) {
					if (prey == null) return false;
					if (every(4)) c.getNavigation().moveTo(prey, 1);
					if (every(5)) particles(level, ParticleTypes.SMOKE, c.position().add(0, 1.8, 0), 2, 0.05, 0.01);
					if (prey.distanceTo(c) < 2.6 || !c.isAlive()) light(c, 18);
					return false;
				}
				if (fuse > time && c.isAlive()) return false;
				Vec3 at = c.position().add(0, 0.6, 0);
				takeHat(c);
				c.discard();
				level.explode(null, at.x, at.y, at.z, 2.9F, force(power));
				farParticles(level, ParticleTypes.POOF, at, 20, 0.6, 0.1);
				return true;
			});
		}

		/** The TNT goes with its chicken. Left alone it would hang in the air. */
		private void takeHat(Chicken c) {
			Entity hat = hats.remove(c);
			if (hat != null) hat.discard();
		}

		private void light(Chicken c, int ticks) {
			fuses.put(c, time + ticks);
			sound(c, SoundEvents.TNT_PRIMED, 1.4F, 1.4F);
		}

		@Override
		protected float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
			if (!(victim instanceof Chicken c) || !fuses.containsKey(c)) return amount;
			// A good hit sends the problem somewhere else.
			c.setDeltaMovement(player.getLookAngle().multiply(1, 0, 1).normalize().scale(1.5).add(0, 0.6, 0));
			c.needsSync = true;
			if (fuses.get(c) == 0) light(c, 16);
			return 0.1F;
		}
	}

	private static final class KillerBunnies extends Run {
		@Override
		protected void tick(ServerPlayer p) {
			if (time % 160 != 5 || left() < 100) return;
			for (int i = 0; i < 3; i++) {
				BlockPos spot = spot(p, 7, 14);
				if (spot == null) continue;
				Rabbit rabbit = spawn(EntityTypes.RABBIT, p.level(), center(spot), r -> {
					r.setComponent(DataComponents.RABBIT_VARIANT, Rabbit.Variant.EVIL);
					r.getAttribute(Attributes.SCALE).setBaseValue(1.5);
				});
				if (rabbit != null) rabbit.setTarget(p);
			}
			sound(p, named("entity.rabbit.attack"), 1.5F, 0.6F);
		}

		@Override
		protected void kill(ServerPlayer player, LivingEntity victim) {
			if (victim instanceof Rabbit && victim.entityTags().contains(TAG)) drop((ServerLevel) victim.level(), victim.position().add(0, 0.4, 0), Gifts.roll(random.nextInt(3) == 0 ? 2 : 1, random));
		}
	}

	private static final class BeeSwarm extends Run {
		private final Map<Bee, ServerPlayer> bees = new HashMap<>();

		@Override
		protected void start() {
			each(p -> {
				for (int i = 0; i < (power > 1 ? 16 : power < 1 ? 7 : 11); i++) {
					Vec3 at = p.position().add(new Vec3(0, 3.5 + random.nextDouble() * 2, 11).yRot(random.nextFloat() * 0.7F + p.getId()));
					if (!p.level().getBlockState(BlockPos.containing(at)).isAir()) continue;
					Bee bee = spawn(EntityTypes.BEE, p.level(), at, b -> {
					});
					if (bee != null) bees.put(bee, p);
				}
				sound(p, SoundEvents.BEEHIVE_EXIT, 2, 0.6F);
			});
		}

		@Override
		protected void tick() {
			if (!every(20)) return;
			bees.forEach((bee, p) -> {
				if (!bee.isAlive() || bee.hasStung() || p.isRemoved()) return;
				// They wait above the water, but they do not come in.
				if (p.isInWater()) {
					bee.setTarget(null);
					return;
				}
				bee.setPersistentAngerTarget(EntityReference.of(p));
				bee.startPersistentAngerTimer();
				bee.setTarget(p);
			});
		}
	}

	/** Hit the ball back. There is no second set. */
	private static final class GhastTennis extends Run {
		private Ghast ghast;
		private boolean beaten;

		@Override
		protected void start() {
			ServerPlayer p = choose(players());
			Vec3 at = p.position().add(Vec3.directionFromRotation(0, p.getYRot()).scale(22)).add(0, 13, 0);
			ghast = spawn(EntityTypes.GHAST, p.level(), at, g -> {
				g.getAttribute(Attributes.MAX_HEALTH).setBaseValue(30);
				g.setHealth(30);
				g.addEffect(new MobEffectInstance(MobEffects.GLOWING, length, 0, false, false));
			});
			if (ghast != null) sound(ghast, SoundEvents.GHAST_SCREAM, 6, 1);
		}

		@Override
		protected void tick() {
			if (ghast == null || !ghast.isAlive()) {
				endNow();
				return;
			}
			if (every(20)) players().stream().filter(p -> p.level() == ghast.level()).min(Comparator.comparingDouble(p -> p.distanceToSqr(ghast))).ifPresent(ghast::setTarget);
			ServerLevel level = (ServerLevel) ghast.level();
			for (LargeFireball ball : level.getEntitiesOfClass(LargeFireball.class, ghast.getBoundingBox().inflate(64))) if (ball.getOwner() instanceof ServerPlayer p) returned(level, ball, p);
		}

		/** A ball that was hit back in the right direction finds its way, and it never goes through. */
		private void returned(ServerLevel level, LargeFireball ball, ServerPlayer by) {
			Vec3 at = ball.position(), way = ball.getDeltaMovement(), to = ghast.getBoundingBox().getCenter().subtract(at);
			double speed = way.length();
			if (speed > 0.01 && way.normalize().dot(to.normalize()) > 0.75) {
				way = way.normalize().lerp(to.normalize(), 0.35).normalize().scale(Math.max(speed, 1.1));
				ball.setDeltaMovement(way);
				ball.needsSync = true;
			}
			AABB body = ghast.getBoundingBox().inflate(0.6);
			if (!body.contains(at) && body.clip(at, at.add(way.scale(1.3))).isEmpty()) return;
			Vec3 hit = body.contains(at) ? at : body.clip(at, at.add(way.scale(1.3))).get();
			ball.discard();
			level.explode(null, hit.x, hit.y, hit.z, 1, false, net.minecraft.world.level.Level.ExplosionInteraction.NONE);
			ghast.hurtServer(level, level.damageSources().fireball(ball, by), 1000);
		}

		@Override
		protected void kill(ServerPlayer player, LivingEntity victim) {
			if (victim != ghast || beaten) return;
			beaten = true;
			each(p -> reward(p, p == player ? 3 : 1));
		}
	}

	private static final class MiniWither extends Run {
		private WitherBoss wither;

		@Override
		protected void start() {
			ServerPlayer p = choose(players());
			BlockPos spot = spot(p, 8, 13);
			wither = spawn(EntityTypes.WITHER, p.level(), (spot == null ? p.position() : center(spot)).add(0, 3, 0), w -> {
				w.getAttribute(Attributes.SCALE).setBaseValue(0.35);
				w.getAttribute(Attributes.MAX_HEALTH).setBaseValue(28);
				w.setHealth(28);
			});
			if (wither == null) return;
			wither.setTarget(p);
			sound(wither, SoundEvents.WITHER_SPAWN, 1.5F, 1.9F);
		}

		@Override
		protected void tick() {
			if (wither == null || !wither.isAlive()) {
				endNow();
				return;
			}
			// Small wings: it follows, but one can walk away from it.
			Vec3 v = wither.getDeltaMovement();
			double most = 0.16, flat = v.horizontalDistance();
			if (flat > most) wither.setDeltaMovement(v.x * most / flat, v.y, v.z * most / flat);
			if (every(40) && wither.getTarget() == null) players().stream().filter(p -> p.level() == wither.level()).findAny().ifPresent(wither::setTarget);
		}

		@Override
		protected void kill(ServerPlayer player, LivingEntity victim) {
			if (victim == wither) each(p -> reward(p, p == player ? 3 : 2));
		}
	}

	/** Everything nearby climbs on top of each other. Why? Nobody asks why. */
	private static final class MobTower extends Run {
		private final List<Mob> stacked = new ArrayList<>();

		static List<Mob> near(ServerPlayer p) {
			return Run.mobs(p.level(), p.position(), 26).stream().filter(m -> !m.isPassenger() && !m.isVehicle() && !m.entityTags().contains(TAG) && !m.isLeashed() && !m.isInWater()
					&& !(m instanceof WitherBoss) && !(m instanceof EnderDragon) && m.getBbWidth() < 3).toList();
		}

		@Override
		protected void start() {
			each(p -> {
				List<Mob> list = new ArrayList<>(near(p));
				list.sort(Comparator.comparingDouble(m -> -m.getBbWidth() * m.getBbHeight()));
				if (list.size() > 14) list = list.subList(0, 14);
				if (list.size() < 2) return;
				Mob below = list.getFirst();
				BlockPos spot = spot(p, 5, 9);
				if (spot != null) below.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
				for (Mob m : list.subList(1, list.size())) {
					m.teleportTo(below.getX(), below.getY() + below.getBbHeight(), below.getZ());
					if (!m.startRiding(below, true, true)) continue;
					stacked.add(m);
					below = m;
				}
				farParticles(p.level(), ParticleTypes.POOF, list.getFirst().position().add(0, 2, 0), 60, 1, 0.1);
				sound(p, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.5F, 1.2F);
			});
		}

		@Override
		protected void stop() {
			for (Mob m : stacked) {
				if (m.isRemoved()) continue;
				m.stopRiding();
				m.fallDistance = 0;
				m.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 160, 0, false, false));
				push(m, new Vec3(random.nextGaussian() * 0.25, 0.2, random.nextGaussian() * 0.25));
			}
		}
	}

	// ------------------------------------------------------------------ one hit

	private static final class OneHit extends Run {
		@Override
		protected void start() {
			each(p -> {
				for (int i = 0; i < 4; i++) {
					BlockPos spot = spot(p, 9, 16);
					if (spot == null) continue;
					Mob mob = i == 3 ? spawn(EntityTypes.STRAY, p.level(), center(spot), m -> m.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET)))
							: spawn(EntityTypes.HUSK, p.level(), center(spot), m -> {
					});
					if (mob != null) mob.setTarget(p);
				}
				sound(p, SoundEvents.WITHER_SPAWN, 0.5F, 1.6F);
			});
		}

		@Override
		protected float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
			if (victim instanceof EnderDragon || victim instanceof WitherBoss) return amount;
			particles(player.level(), ParticleTypes.CRIT, victim.position().add(0, victim.getBbHeight() / 2, 0), 30, 0.3, 0.5);
			sound(victim, SoundEvents.PLAYER_ATTACK_CRIT, 1.5F, 0.6F);
			return 100000;
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return source.getEntity() == null || source.getEntity() == player || amount <= 0 ? amount : splat(player, amount);
		}

		@Override
		protected void stop() {
			if (time >= length) each(p -> reward(p, 3));
		}
	}
}
