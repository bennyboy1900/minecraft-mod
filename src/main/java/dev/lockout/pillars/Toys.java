package dev.lockout.pillars;

import dev.lockout.game.Match;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntPredicate;

/** What the items of the pillars do. Every one can be seen coming, and every one can be answered. */
public final class Toys {
	private static final int MEMORY = 100;

	private record Frame(Vec3 pos, float yaw, float pitch, float health) {
	}

	/** Something that goes on for a while. It returns true when it is over. */
	private static final class Going {
		final IntPredicate step;
		final ServerPlayer owner;
		int age;

		Going(ServerPlayer owner, IntPredicate step) {
			this.owner = owner;
			this.step = step;
		}
	}

	/** Blocks that give way under everybody but their owner. */
	private record Trick(UUID owner, int until) {
	}

	private final PillarsMode mode;
	private final Kit kit;
	private final List<Going> going = new ArrayList<>();
	private final List<Going> fresh = new ArrayList<>();
	private final Map<UUID, ArrayDeque<Frame>> past = new HashMap<>();
	private final Map<BlockPos, Trick> tricks = new HashMap<>();
	private final Map<UUID, Integer> mirrors = new HashMap<>();
	private final Map<UUID, Integer> reverse = new HashMap<>();
	private final Map<UUID, Integer> grown = new HashMap<>();
	private final Map<UUID, Integer> small = new HashMap<>();
	private final Map<UUID, Integer> chutes = new HashMap<>();
	private final Map<UUID, Integer> held = new HashMap<>();
	private final Map<UUID, Integer> soft = new HashMap<>();
	private final Map<UUID, Integer> boots = new HashMap<>();
	private final Set<UUID> crouched = new HashSet<>();
	private final List<Entity> made = new ArrayList<>();

	Toys(PillarsMode mode, Kit kit) {
		this.mode = mode;
		this.kit = kit;
	}

	private int now() {
		return mode.match().runningTicks();
	}

	void go(ServerPlayer owner, IntPredicate step) {
		fresh.add(new Going(owner, step));
	}

	void later(ServerPlayer owner, int ticks, Runnable action) {
		go(owner, t -> {
			if (t < ticks) return false;
			action.run();
			return true;
		});
	}

	private static ItemStack look(String id) {
		return new ItemStack(Kit.toy(id));
	}

	// ------------------------------------------------------------------ using

	boolean use(ServerPlayer p, ItemStack stack, InteractionHand hand) {
		Toy toy = Toy.of(stack);
		if (toy == null || busy(p)) return false;
		if (!act(p, toy.id())) return false;
		mode.match().data(p).count("toys_used", 1);
		if (toy.cooldown() > 0) p.getCooldowns().addCooldown(stack, toy.cooldown());
		if (stack.isDamageableItem()) stack.hurtAndBreak(1, p, hand);
		else stack.shrink(1);
		return true;
	}

	/** Also used by the lucky block and by abilities that copy an item. */
	boolean act(ServerPlayer p, String id) {
		return switch (id) {
			case "gravity_orb" -> gravityOrb(p);
			case "swap_pearl" -> swapPearl(p);
			case "bridge_blaster" -> bridge(p);
			case "rewind_clock" -> rewind(p);
			case "pocket_black_hole" -> blackHole(p);
			case "fake_floor" -> fakeFloor(p);
			case "magnet_glove" -> magnet(p);
			case "portable_pillar" -> pillar(p);
			case "inventory_grenade" -> grenade(p);
			case "bounce_pad" -> bouncePad(p);
			case "mirror_shield" -> mirror(p);
			case "block_eater" -> eater(p);
			case "dimension_door" -> door(p);
			case "midas_touch" -> midas(p);
			case "tnt_delivery" -> drone(p);
			case "chicken_taxi" -> taxi(p);
			case "banana_peel" -> banana(p);
			case "harpoon" -> harpoon(p);
			case "cloud_bottle" -> cloud(p);
			case "shrink_ray" -> shrink(p);
			case "giant_mushroom" -> grow(p);
			case "glue_gun" -> glue(p);
			case "snow_globe" -> globe(p);
			case "boxing_glove" -> box(p);
			case "long_fingers" -> steal(p);
			case "lucky_block" -> lucky(p);
			case "piano_remote" -> piano(p);
			case "voodoo_doll" -> voodoo(p);
			case "pillar_saw" -> saw(p);
			case "hot_potato" -> potato(p);
			case "boombox" -> boombox(p);
			case "leaf_blower" -> blow(p);
			case "lasso" -> lasso(p);
			case "pinata" -> pinata(p);
			case "storm_cloud" -> storm(p);
			case "trap_gift" -> gift(p);
			case "rubber_band" -> rubber(p);
			case "magic_beans" -> beans(p);
			case "vanishing_ink" -> ink(p);
			case "reverse_card" -> card(p);
			default -> false;
		};
	}

	private boolean nothing(ServerPlayer p) {
		kit.tell(p, "no_target");
		kit.sound(p.position(), SoundEvents.DISPENSER_FAIL, 0.6F, 1.2F);
		return false;
	}

	/** Place on the ground somebody looks at, just above the surface. */
	private Vec3 spot(ServerPlayer p, double reach) {
		BlockHitResult hit = kit.wall(p, reach);
		if (hit.getType() == HitResult.Type.MISS) return null;
		return hit.getDirection() == Direction.UP ? hit.getLocation() : Vec3.atBottomCenterOf(hit.getBlockPos().relative(hit.getDirection()));
	}

	// ------------------------------------------------------------------ thrown

	private boolean gravityOrb(ServerPlayer p) {
		kit.throwing(p, look("gravity_orb"), 1.1, 0.03, new Prop.Brain() {
			@Override
			public void land(Prop orb, BlockHitResult block, LivingEntity victim) {
				Vec3 at = orb.position().add(0, 1.6, 0);
				orb.discard();
				Prop core = kit.prop(look("gravity_orb"), at, 110, new Prop.Brain() {
				}).motion(Prop.HOVER).size(1.8F);
				kit.dome(at, 6, 0x9A6BFF, 100);
				kit.sound(at, SoundEvents.BEACON_ACTIVATE, 1, 1.6F);
				go(p, t -> {
					if (t % 3 == 0) kit.particles(ParticleTypes.REVERSE_PORTAL, at, 6, 3, 0.02);
					for (LivingEntity e : kit.living(at, 6)) {
						if (mode.shielded(e)) continue;
						if (e != p && kit.foe(p, e)) mode.credit(e, p, "gravity_orb");
						double lift = Math.clamp((at.y + 1.5 - e.getY()) * 0.09, -0.1, 0.28);
						e.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 6, 0, false, false));
						if (t % 2 == 0) kit.launch(e, e.getDeltaMovement().multiply(0.92, 0, 0.92).add(0, lift, 0));
						e.fallDistance = 0;
					}
					if (t % 8 == 0) {
						BlockPos loose = BlockPos.containing(at.add(mode.random().nextGaussian() * 2.6, -1 - mode.random().nextInt(4), mode.random().nextGaussian() * 2.6));
						if (kit.level.getBlockState(loose.above()).isAir()) {
							FallingBlockEntity up = kit.loosen(loose, new Vec3(0, 0.45, 0));
							if (up != null) up.setNoGravity(true);
							if (up != null) later(p, 100 - t, () -> up.setNoGravity(false));
						}
					}
					if (t < 100) return false;
					// Whatever was up comes down hard.
					for (LivingEntity e : kit.living(at, 7)) if (!mode.shielded(e)) kit.launch(e, new Vec3(e.getDeltaMovement().x, -1.3, e.getDeltaMovement().z));
					kit.ring(at.add(0, -2, 0), 6, 0x9A6BFF, 14);
					kit.sound(at, SoundEvents.MACE_SMASH_GROUND_HEAVY, 1, 0.7F);
					core.discard();
					return true;
				});
			}
		});
		kit.sound(p.position(), SoundEvents.ENDER_EYE_LAUNCH, 0.8F, 0.7F);
		return true;
	}

	private boolean swapPearl(ServerPlayer p) {
		kit.throwing(p, look("swap_pearl"), 1.7, 0.03, new Prop.Brain() {
			@Override
			public void tick(Prop pearl) {
				kit.particles(ParticleTypes.WITCH, pearl.middle(), 1, 0.05, 0);
			}

			@Override
			public void land(Prop pearl, BlockHitResult block, LivingEntity victim) {
				pearl.discard();
				LivingEntity other = victim != null ? victim : kit.foes(p, pearl.position(), 2.5).stream().findFirst().orElse(null);
				if (other == null || !p.isAlive() || p.isSpectator()) {
					kit.particles(ParticleTypes.PORTAL, pearl.position(), 25, 0.2, 0.4);
					return;
				}
				exchange(p, other);
				mode.credit(other, p, "swap_pearl");
			}
		});
		kit.sound(p.position(), SoundEvents.ENDER_PEARL_THROW, 0.7F, 0.6F);
		return true;
	}

	/** Two trade places, with their speed. */
	void exchange(LivingEntity a, LivingEntity b) {
		Vec3 pa = a.position(), pb = b.position(), va = a.getDeltaMovement(), vb = b.getDeltaMovement();
		a.stopRiding();
		b.stopRiding();
		kit.beam(pa.add(0, 1, 0), pb.add(0, 1, 0), 0xE05CFF, 14);
		for (Vec3 at : List.of(pa, pb)) {
			kit.particles(ParticleTypes.REVERSE_PORTAL, at.add(0, 1, 0), 40, 0.3, 0.1);
			kit.sound(at, SoundEvents.PLAYER_TELEPORT, 0.8F, 1.4F);
		}
		a.teleportTo(pb.x, pb.y, pb.z);
		b.teleportTo(pa.x, pa.y, pa.z);
		double fall = a.fallDistance;
		a.fallDistance = b.fallDistance;
		b.fallDistance = fall;
		kit.launch(a, vb);
		kit.launch(b, va);
	}

	private boolean blackHole(ServerPlayer p) {
		kit.throwing(p, look("pocket_black_hole"), 0.9, 0.02, new Prop.Brain() {
			@Override
			public void land(Prop shot, BlockHitResult block, LivingEntity victim) {
				Vec3 at = shot.position().add(0, 2, 0);
				shot.discard();
				Prop hole = kit.prop(look("pocket_black_hole"), at, 105, new Prop.Brain() {
				}).motion(Prop.SPIN).size(2.6F);
				List<BlockState> eaten = new ArrayList<>();
				kit.sound(at, SoundEvents.END_PORTAL_SPAWN, 0.5F, 1.8F);
				go(p, t -> {
					double r = 4 + t * 0.05;
					if (t % 20 == 0) {
						kit.ring(at, r, 0x7B4DFF, 18);
						kit.sound(at, SoundEvents.PORTAL_TRIGGER, 0.35F, 1.7F);
					}
					kit.particles(ParticleTypes.PORTAL, at, 12, 1.2, 1.4);
					for (Entity e : kit.level.getEntities((Entity) null, AABB.ofSize(at, r * 2, r * 2, r * 2), e -> e != hole && !(e instanceof LivingEntity l && (l.isSpectator() || mode.shielded(l))))) {
						if (!(e instanceof LivingEntity || e instanceof ItemEntity || e instanceof Projectile || e instanceof FallingBlockEntity || e instanceof PrimedTnt)) continue;
						Vec3 way = at.subtract(e.position().add(0, e.getBbHeight() / 2, 0));
						double d = Math.max(0.6, way.length());
						if (d > r) continue;
						if (e instanceof LivingEntity l && kit.foe(p, l)) mode.credit(l, p, "pocket_black_hole");
						// Who stands on the ground and crouches holds on much better.
						double grip = e.isCrouching() && e.onGround() ? 0.35 : e == p ? 0.6 : 1;
						if (t % 2 == 0) kit.launch(e, e.getDeltaMovement().scale(0.86).add(way.scale(grip * 0.24 / d)));
						if (e instanceof ItemEntity item && d < 1) item.discard();
						if (e instanceof LivingEntity l && kit.foe(p, l) && d < 1.6 && t % 12 == 0) kit.hurt(l, 2, p, "pocket_black_hole");
					}
					if (t % 2 == 0 && eaten.size() < 45) {
						BlockPos pos = BlockPos.containing(at.add(mode.random().nextGaussian() * r * 0.5, mode.random().nextGaussian() * r * 0.5, mode.random().nextGaussian() * r * 0.5));
						BlockState state = kit.level.getBlockState(pos);
						if (kit.soft(pos) && !state.liquid() && !state.hasBlockEntity() && kit.shatter(pos)) eaten.add(state);
					}
					if (t < 100) return false;
					hole.discard();
					// It cannot keep any of it.
					kit.sound(at, SoundEvents.GENERIC_EXPLODE, 1, 1.5F);
					kit.ring(at, 7, 0xC9A6FF, 12);
					for (LivingEntity e : kit.living(at, 6)) if (!mode.shielded(e)) kit.push(e, e.position().add(0, 1, 0).subtract(at).normalize().scale(1.1).add(0, 0.35, 0), p, "pocket_black_hole");
					Collections.shuffle(eaten, mode.random());
					for (int i = 0; i < eaten.size(); i++) {
						double a = Math.PI * 2 * i / eaten.size();
						spit(at, eaten.get(i), new Vec3(Math.cos(a) * 0.45, 0.35 + mode.random().nextDouble() * 0.4, Math.sin(a) * 0.45));
					}
					return true;
				});
			}
		});
		kit.sound(p.position(), SoundEvents.ENDER_EYE_LAUNCH, 0.8F, 0.5F);
		return true;
	}

	/** Throws a block into the air that is nowhere yet. */
	private void spit(Vec3 at, BlockState state, Vec3 motion) {
		BlockPos pos = BlockPos.containing(at);
		if (!kit.level.getBlockState(pos).isAir()) return;
		FallingBlockEntity block = FallingBlockEntity.fall(kit.level, pos, state);
		kit.level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		block.disableDrop();
		block.setHurtsEntities(1, 8);
		block.setDeltaMovement(motion);
	}

	private boolean grenade(ServerPlayer p) {
		kit.throwing(p, look("inventory_grenade"), 1.2, 0.04, new Prop.Brain() {
			@Override
			public void land(Prop shot, BlockHitResult block, LivingEntity victim) {
				Vec3 at = shot.position().add(0, 0.5, 0);
				shot.discard();
				kit.sound(at, SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.2F, 1);
				kit.sound(at, SoundEvents.CHEST_OPEN, 1, 1.6F);
				kit.ring(at, 4.5, 0xFFB13D, 12);
				kit.particles(ParticleTypes.POOF, at, 30, 0.6, 0.15);
				for (LivingEntity e : kit.foes(p, at, 4.5)) {
					kit.push(e, e.position().subtract(at).multiply(1, 0, 1).normalize().scale(0.35).add(0, 0.3, 0), p, "inventory_grenade");
					if (mode.reversed(e, p) instanceof ServerPlayer other) rummage(other, 3);
				}
			}
		});
		kit.sound(p.position(), SoundEvents.SNOWBALL_THROW, 0.8F, 0.6F);
		return true;
	}

	/** Everything in another place, and a few things on the floor. */
	void rummage(ServerPlayer p, int lose) {
		var inventory = p.getInventory();
		List<ItemStack> all = new ArrayList<>();
		for (int i = 0; i < 36; i++) all.add(inventory.removeItemNoUpdate(i));
		Collections.shuffle(all, mode.random());
		List<ItemStack> real = all.stream().filter(s -> !s.isEmpty()).toList();
		for (int i = 0; i < Math.min(lose, real.size() - 1); i++) {
			ItemStack stack = real.get(i);
			all.set(all.indexOf(stack), ItemStack.EMPTY);
			kit.drop(stack, p.position().add(0, 1.4, 0), new Vec3(mode.random().nextGaussian() * 0.16, 0.35, mode.random().nextGaussian() * 0.16));
		}
		for (int i = 0; i < 36; i++) inventory.setItem(i, all.get(i));
		kit.sound(p.position(), SoundEvents.ARMOR_EQUIP_LEATHER, 1, 0.7F);
	}

	private boolean banana(ServerPlayer p) {
		kit.throwing(p, look("banana_peel"), 0.8, 0.05, new Prop.Brain() {
			@Override
			public void land(Prop peel, BlockHitResult block, LivingEntity victim) {
				if (victim != null) {
					slip(peel, victim);
					return;
				}
				peel.stop();
				peel.motion(Prop.STILL).life(peel.age + 20 * 60);
				kit.sound(peel.position(), SoundEvents.SLIME_SQUISH_SMALL, 0.7F, 1.3F);
			}

			@Override
			public void tick(Prop peel) {
				if (peel.velocity != Vec3.ZERO) return;
				if (kit.ground(BlockPos.containing(peel.position()), 1) == null) {
					peel.gravity = 0.05;
					peel.velocity = new Vec3(0, -0.01, 0);
				}
				for (LivingEntity e : kit.living(peel.middle(), 0.95)) {
					// Even the owner has to watch their step, but not right after the throw.
					if (e == p && peel.age < 40 || mode.shielded(e) || e.isCrouching()) continue;
					slip(peel, e);
					return;
				}
			}

			private void slip(Prop peel, LivingEntity e) {
				Vec3 way = e.getDeltaMovement().multiply(1, 0, 1).length() > 0.03 ? e.getDeltaMovement().multiply(1, 0, 1).normalize() : Vec3.directionFromRotation(0, e.getYRot());
				kit.push(e, way.scale(1.25).add(0, 0.42, 0), e == p ? null : p, "banana_peel");
				kit.sound(e.position(), SoundEvents.SLIME_JUMP, 1, 1.7F);
				kit.sound(e.position(), SoundEvents.VILLAGER_HURT, 0.6F, 1.5F);
				peel.discard();
			}
		});
		return true;
	}

	private boolean glue(ServerPlayer p) {
		kit.throwing(p, look("glue_gun"), 1.4, 0.04, new Prop.Brain() {
			@Override
			public void land(Prop blob, BlockHitResult block, LivingEntity victim) {
				Vec3 at = blob.position();
				blob.discard();
				kit.crumbs(Blocks.HONEY_BLOCK.defaultBlockState(), at, 24, 0.4);
				kit.sound(at, Kit.noise("block.honey_block.place"), 1, 0.8F);
				if (victim != null && kit.foe(p, victim)) {
					LivingEntity real = mode.reversed(victim, p);
					mode.credit(real, p, "glue_gun");
					stick(real, 60);
					return;
				}
				BlockPos middle = block == null ? BlockPos.containing(at) : block.getBlockPos();
				for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-1, 0, -1), middle.offset(1, 0, 1))) {
					if (kit.solid(pos) && kit.soft(pos) && !kit.level.getBlockState(pos).hasBlockEntity()) mode.match().temp.put(kit.level, pos, Blocks.HONEY_BLOCK.defaultBlockState(), 240);
				}
			}
		}).size(0.45F).item(new ItemStack(Items.HONEY_BLOCK));
		kit.sound(p.position(), SoundEvents.HONEY_BLOCK_SLIDE, 0.8F, 1.5F);
		return true;
	}

	/** Feet glued to the ground: no walking, no jumping, but also no being pushed around as easily. */
	void stick(LivingEntity e, int ticks) {
		modify(e, Attributes.MOVEMENT_SPEED, "glue", -0.85, Operation.ADD_MULTIPLIED_TOTAL);
		modify(e, Attributes.JUMP_STRENGTH, "glue", -0.9, Operation.ADD_MULTIPLIED_TOTAL);
		modify(e, Attributes.KNOCKBACK_RESISTANCE, "glue", 0.6, Operation.ADD_VALUE);
		go(null, t -> {
			if (t % 5 == 0) kit.crumbs(Blocks.HONEY_BLOCK.defaultBlockState(), e.position(), 3, 0.25);
			if (t < ticks && e.isAlive() && !e.isInWater()) return false;
			unstick(e);
			return true;
		});
	}

	private static void unstick(LivingEntity e) {
		modify(e, Attributes.MOVEMENT_SPEED, "glue", 0, Operation.ADD_VALUE);
		modify(e, Attributes.JUMP_STRENGTH, "glue", 0, Operation.ADD_VALUE);
		modify(e, Attributes.KNOCKBACK_RESISTANCE, "glue", 0, Operation.ADD_VALUE);
	}

	static void modify(LivingEntity e, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute, String name, double amount, Operation operation) {
		var instance = e.getAttribute(attribute);
		if (instance == null) return;
		var id = dev.lockout.Lockout.id("pillars_" + name);
		if (amount == 0) instance.removeModifier(id);
		else instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, operation));
	}

	private boolean globe(ServerPlayer p) {
		kit.throwing(p, look("snow_globe"), 1, 0.04, new Prop.Brain() {
			@Override
			public void land(Prop shot, BlockHitResult block, LivingEntity victim) {
				Vec3 at = shot.position();
				shot.discard();
				kit.sound(at, Kit.noise("block.glass.break"), 1, 1.4F);
				kit.sound(at, Kit.noise("block.powder_snow.break"), 1, 0.8F);
				kit.dome(at, 6, 0xBFE8FF, 200);
				BlockPos middle = BlockPos.containing(at);
				for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-6, -4, -6), middle.offset(6, 4, 6))) {
					if (pos.distSqr(middle) > 36 || !kit.soft(pos)) continue;
					BlockState state = kit.level.getBlockState(pos);
					if (state.is(Blocks.WATER)) kit.level.setBlockAndUpdate(pos, Blocks.ICE.defaultBlockState());
					else if (state.is(Blocks.LAVA)) kit.level.setBlockAndUpdate(pos, Blocks.MAGMA_BLOCK.defaultBlockState());
					else if (state.isCollisionShapeFullBlock(kit.level, pos) && kit.level.getBlockState(pos.above()).isAir() && !state.hasBlockEntity()) {
						mode.match().temp.put(kit.level, pos.immutable(), (kit.level.getRandom().nextInt(4) == 0 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE).defaultBlockState(), 200 + kit.level.getRandom().nextInt(40));
					}
				}
				go(p, t -> {
					kit.particles(ParticleTypes.SNOWFLAKE, at.add(0, 3, 0), 14, 2.6, 0.02);
					if (t % 30 == 0) kit.sound(at, SoundEvents.ELYTRA_FLYING, 0.25F, 1.6F);
					for (LivingEntity e : kit.foes(p, at, 6)) {
						mode.credit(e, p, "snow_globe");
						e.setTicksFrozen(Math.min(e.getTicksRequiredToFreeze() + 30, e.getTicksFrozen() + 4));
						if (t % 40 == 20) kit.push(e, new Vec3(Math.sin(t * 0.05), 0.15, Math.cos(t * 0.05)).scale(0.55), p, "snow_globe");
					}
					return t >= 200;
				});
			}
		});
		kit.sound(p.position(), SoundEvents.SNOWBALL_THROW, 0.8F, 0.8F);
		return true;
	}

	// ------------------------------------------------------------------ building

	private boolean bridge(ServerPlayer p) {
		Direction way = p.getDirection();
		ItemStack other = p.getOffhandItem();
		BlockState block = other.getItem() instanceof BlockItem b && b.getBlock().defaultBlockState().isCollisionShapeFullBlock(kit.level, p.blockPosition()) ? b.getBlock().defaultBlockState() : null;
		BlockPos start = BlockPos.containing(p.position().add(0, -0.6, 0));
		BlockState[] planks = {Blocks.OAK_PLANKS.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState(), Blocks.STRIPPED_OAK_LOG.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, way.getClockWise().getAxis())};
		kit.sound(p.position(), SoundEvents.CROSSBOW_SHOOT, 1, 0.6F);
		go(p, t -> {
			if (t % 2 != 0) return false;
			int i = t / 2;
			BlockPos pos = start.relative(way, i);
			boolean open = i < 1 || kit.free(pos) || kit.solid(pos);
			for (int side = 0; side <= (i % 5 == 0 ? 1 : 0); side++) {
				BlockPos at = pos.relative(way.getClockWise(), side);
				if (kit.place(at, block != null ? block : planks[i % 3])) kit.particles(ParticleTypes.CRIT, Vec3.atCenterOf(at), 5, 0.3, 0.1);
			}
			kit.sound(Vec3.atCenterOf(pos), Kit.noise("block.wood.place"), 0.7F, 0.8F + i * 0.05F);
			return !open || i >= 14;
		});
		return true;
	}

	private boolean fakeFloor(ServerPlayer p) {
		BlockHitResult hit = kit.wall(p, 7);
		if (hit.getType() == HitResult.Type.MISS) return nothing(p);
		int count = 0;
		for (BlockPos pos : BlockPos.betweenClosed(hit.getBlockPos().offset(-1, 0, -1), hit.getBlockPos().offset(1, 0, 1))) {
			if (!kit.solid(pos) || !kit.soft(pos)) continue;
			tricks.put(pos.immutable(), new Trick(p.getUUID(), now() + 20 * 90));
			count++;
		}
		if (count == 0) return nothing(p);
		kit.particles(ParticleTypes.WHITE_SMOKE, Vec3.atCenterOf(hit.getBlockPos()).add(0, 0.6, 0), 18, 0.8, 0.01);
		kit.sound(p.position(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 0.8F, 0.8F);
		return true;
	}

	/** Trick blocks crumble under the first one who is not in on it. A small puff now and then gives them away. */
	private void tricks(int now) {
		if (tricks.isEmpty()) return;
		tricks.entrySet().removeIf(e -> e.getValue().until <= now || kit.level.getBlockState(e.getKey()).isAir());
		if (now % 50 == 0) tricks.keySet().forEach(pos -> {
			if (kit.level.getRandom().nextInt(4) == 0) kit.particles(ParticleTypes.WHITE_ASH, Vec3.atCenterOf(pos).add(0, 0.6, 0), 4, 0.25, 0);
		});
		for (LivingEntity e : mode.fighters()) {
			if (!e.onGround()) continue;
			Trick trick = tricks.get(BlockPos.containing(e.position().add(0, -0.3, 0)));
			if (trick == null || trick.owner.equals(e.getUUID())) continue;
			ServerPlayer owner = mode.match().server.getPlayerList().getPlayer(trick.owner);
			if (owner != null && !kit.foe(owner, e)) continue;
			mode.credit(e, owner, "fake_floor");
			kit.sound(e.position(), SoundEvents.WITCH_CELEBRATE, 0.7F, 1.3F);
			for (BlockPos pos : List.copyOf(tricks.keySet())) {
				if (pos.distManhattan(e.blockPosition()) > 5) continue;
				tricks.remove(pos);
				kit.loosen(pos, new Vec3(0, -0.1, 0));
			}
		}
	}

	boolean touched(ServerPlayer p, BlockPos pos) {
		tricks.remove(pos);
		return true;
	}

	private boolean pillar(ServerPlayer p) {
		if (!p.onGround()) {
			// In the air it becomes the ground somebody is missing.
			BlockPos under = BlockPos.containing(p.position().add(p.getDeltaMovement().multiply(3, 0, 3))).below(2);
			for (int k = 0; k < 7; k++) for (BlockPos pos : BlockPos.betweenClosed(under.offset(-1, -k, -1), under.offset(1, -k, 1))) {
				if (k > 0 && pos.distManhattan(under.below(k)) > (k < 3 ? 1 : 0)) continue;
				kit.place(pos.immutable(), (k == 0 ? Blocks.CHISELED_STONE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState());
			}
			p.fallDistance = 0;
			kit.sound(p.position(), Kit.noise("block.deepslate_bricks.place"), 1, 0.6F);
			return true;
		}
		BlockHitResult hit = kit.wall(p, 24);
		BlockPos base = hit.getType() == HitResult.Type.MISS || hit.getDirection() != Direction.UP ? BlockPos.containing(p.position().add(0, -0.3, 0)) : hit.getBlockPos();
		if (!kit.solid(base) || !kit.soft(base)) return nothing(p);
		rise(p, base, 7);
		return true;
	}

	/** Pushes a column out of the ground, together with everybody who stands on it. */
	void rise(ServerPlayer p, BlockPos base, int height) {
		kit.shake(Vec3.atCenterOf(base), 14, 0.4F);
		go(p, t -> {
			if (t % Shift.TICKS != 0) return false;
			int step = t / Shift.TICKS;
			List<BlockPos> column = new ArrayList<>();
			for (BlockPos pos : BlockPos.betweenClosed(base.offset(-1, step, -1), base.offset(1, step + 3, 1))) {
				boolean core = pos.getX() == base.getX() && pos.getZ() == base.getZ() || pos.distManhattan(new BlockPos(base.getX(), pos.getY(), base.getZ())) == 1 && pos.getY() == base.getY() + step;
				if (core && kit.soft(pos) && kit.solid(pos)) column.add(pos.immutable());
			}
			if (column.isEmpty() || base.getY() + step >= mode.ceiling()) return true;
			for (LivingEntity e : kit.foes(p, Vec3.atCenterOf(base.above(step + 1)), 1.6)) mode.credit(e, p, "portable_pillar");
			kit.shift(column, Direction.UP);
			later(p, Shift.TICKS - 1, () -> {
				kit.place(base.above(step), Blocks.STONE_BRICKS.defaultBlockState());
			});
			kit.sound(Vec3.atCenterOf(base), SoundEvents.PISTON_EXTEND, 0.7F, 0.5F + step * 0.06F);
			return step >= height - 1;
		});
	}

	private boolean cloud(ServerPlayer p) {
		BlockPos under = BlockPos.containing(p.position().add(p.getDeltaMovement().multiply(4, 0, 4))).below(p.onGround() ? 1 : 2);
		if (p.onGround()) under = under.relative(p.getDirection(), 4);
		int count = 0;
		for (BlockPos pos : BlockPos.betweenClosed(under.offset(-3, 0, -3), under.offset(3, 1, 3))) {
			double d = Math.hypot(pos.getX() - under.getX(), pos.getZ() - under.getZ());
			boolean puff = pos.getY() > under.getY();
			if (puff ? d < 2.2 || d > 3.1 || kit.level.getRandom().nextInt(3) > 0 : d > 2.9) continue;
			if (kit.lend(pos.immutable(), (kit.level.getRandom().nextInt(5) == 0 ? Kit.block("white_stained_glass") : Kit.block("white_wool")), 260 + kit.level.getRandom().nextInt(60))) count++;
		}
		if (count == 0) return nothing(p);
		soft(p, 60);
		kit.particles(ParticleTypes.CLOUD, Vec3.atCenterOf(under), 60, 1.6, 0.05);
		kit.sound(p.position(), SoundEvents.BOTTLE_EMPTY, 1, 0.8F);
		kit.sound(p.position(), Kit.noise("block.wool.place"), 1, 1.4F);
		return true;
	}

	private boolean beans(ServerPlayer p) {
		BlockHitResult hit = kit.wall(p, 6);
		if (hit.getType() == HitResult.Type.MISS) return nothing(p);
		BlockPos root = hit.getBlockPos().relative(hit.getDirection());
		BlockState stem = Blocks.MOSSY_COBBLESTONE.defaultBlockState();
		BlockState wood = Blocks.JUNGLE_WOOD.defaultBlockState();
		BlockState leaf = Blocks.AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
		BlockState bloom = Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
		kit.sound(Vec3.atCenterOf(root), Kit.noise("block.rooted_dirt.place"), 1, 0.8F);
		go(p, t -> {
			if (t < 10 || t % 2 != 0) return false;
			int k = (t - 10) / 2;
			// The stalk winds around its own axis.
			BlockPos at = root.offset((int) Math.round(Math.sin(k * 0.55) * 0.9), k, (int) Math.round(Math.cos(k * 0.55) * 0.9 - 0.9));
			if (!kit.free(at) && !kit.level.getBlockState(at).is(Blocks.VINE) && k > 0) return true;
			kit.level.setBlockAndUpdate(at, k == 0 ? stem : wood);
			for (Direction d : Direction.Plane.HORIZONTAL) {
				BlockPos side = at.relative(d);
				if (kit.free(side)) kit.level.setBlock(side, Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(d.getOpposite()), true), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
			if (k % 6 == 5) leaves(at, 2, leaf, bloom);
			kit.particles(ParticleTypes.HAPPY_VILLAGER, Vec3.atCenterOf(at), 5, 0.5, 0);
			kit.sound(Vec3.atCenterOf(at), Kit.noise("block.azalea_leaves.place"), 0.8F, 0.7F + k * 0.04F);
			for (LivingEntity e : kit.living(Vec3.atCenterOf(at), 1.3)) kit.launch(e, new Vec3(0, 0.45, 0));
			if (k < 17) return false;
			leaves(at, 3, leaf, bloom);
			return true;
		});
		return true;
	}

	private void leaves(BlockPos at, int r, BlockState leaf, BlockState bloom) {
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-r, 0, -r), at.offset(r, 0, r))) {
			if (pos.distSqr(at) <= r * r + 1 && pos.distManhattan(at) > 1) kit.place(pos.immutable(), kit.level.getRandom().nextInt(4) == 0 ? bloom : leaf);
		}
	}

	private boolean ink(ServerPlayer p) {
		BlockPos middle = kit.block(p, 12);
		if (middle == null) return nothing(p);
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-2, -2, -2), middle.offset(2, 2, 2))) {
			if (pos.distSqr(middle) <= 6 && kit.solid(pos)) mode.match().temp.paint(kit.level, pos.immutable(), Blocks.BARRIER.defaultBlockState(), 300 + kit.level.getRandom().nextInt(30));
		}
		kit.particles(ParticleTypes.SQUID_INK, Vec3.atCenterOf(middle), 40, 1, 0.03);
		kit.sound(Vec3.atCenterOf(middle), SoundEvents.INK_SAC_USE, 1.2F, 0.7F);
		return true;
	}

	private boolean midas(ServerPlayer p) {
		LivingEntity e = kit.target(p, 4);
		if (e != null) {
			LivingEntity real = mode.reversed(e, p);
			mode.credit(real, p, "midas_touch");
			real.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 5));
			real.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 2));
			real.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0));
			for (BlockPos pos : BlockPos.betweenClosed(real.blockPosition().offset(-1, -1, -1), real.blockPosition().offset(1, -1, 1))) gild(p, pos.immutable());
			kit.crumbs(Blocks.GOLD_BLOCK.defaultBlockState(), real.position().add(0, 1, 0), 40, 0.4);
			kit.sound(real.position(), SoundEvents.ARMOR_EQUIP_GOLD, 1.2F, 0.7F);
			return true;
		}
		BlockPos middle = kit.block(p, 7);
		if (middle == null) return nothing(p);
		int count = 0;
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-1, -1, -1), middle.offset(1, 1, 1))) if (gild(p, pos.immutable())) count++;
		if (count == 0) return nothing(p);
		kit.sound(Vec3.atCenterOf(middle), SoundEvents.ARMOR_EQUIP_GOLD, 1, 1.2F);
		return true;
	}

	/** Gold is worth something, but nothing holds it up for long. */
	private boolean gild(ServerPlayer p, BlockPos pos) {
		if (!kit.soft(pos) || !kit.solid(pos) || kit.level.getBlockState(pos).hasBlockEntity() || kit.level.getBlockState(pos).is(Blocks.GOLD_BLOCK)) return false;
		kit.level.setBlockAndUpdate(pos, Blocks.GOLD_BLOCK.defaultBlockState());
		kit.particles(ParticleTypes.WAX_ON, Vec3.atCenterOf(pos), 6, 0.5, 0.3);
		later(p, 70 + mode.random().nextInt(15), () -> {
			if (!kit.level.getBlockState(pos).is(Blocks.GOLD_BLOCK) || kit.solid(pos.below()) && !kit.level.getBlockState(pos.below()).is(Blocks.GOLD_BLOCK)) return;
			for (LivingEntity e : kit.foes(p, Vec3.atCenterOf(pos.above()), 1.5)) mode.credit(e, p, "midas_touch");
			FallingBlockEntity gold = kit.loosen(pos, Vec3.ZERO);
			if (gold != null) gold.setHurtsEntities(2.5F, 20);
		});
		return true;
	}

	// ------------------------------------------------------------------ placed

	private boolean bouncePad(ServerPlayer p) {
		Vec3 at = spot(p, 7);
		if (at == null) return nothing(p);
		kit.sound(at, Kit.noise("block.slime_block.place"), 1, 1);
		Prop pad = kit.prop(look("bounce_pad"), at.add(0, 0.3, 0), 20 * 90, new Prop.Brain() {
			int ready;

			@Override
			public void tick(Prop pad) {
				if (!kit.solid(BlockPos.containing(pad.position().add(0, -0.2, 0)))) {
					pad.discard();
					return;
				}
				if (pad.age < ready) return;
				for (LivingEntity e : kit.living(pad.position().add(0, 0.6, 0), 1.15)) {
					if (e.isCrouching() || e.getY() - pad.getY() > 0.7) continue;
					Vec3 way = Vec3.directionFromRotation(0, e.getYRot());
					if (kit.foe(p, e)) mode.credit(e, p, "bounce_pad");
					kit.launch(e, way.scale(0.95).add(0, 1.15, 0));
					soft(e, 100);
					kit.sound(pad.position(), SoundEvents.SLIME_JUMP, 1.2F, 0.7F);
					kit.ring(pad.position().add(0, 0.2, 0), 1.6, 0x7CFF6B, 8);
					ready = pad.age + 12;
				}
			}

			@Override
			public void struck(Prop pad, ServerPlayer by) {
				kit.crumbs(Blocks.SLIME_BLOCK.defaultBlockState(), pad.position(), 20, 0.4);
				kit.sound(pad.position(), Kit.noise("block.slime_block.break"), 1, 1);
				pad.discard();
			}
		});
		pad.width(0.9F).size(1.2F);
		return true;
	}

	private boolean door(ServerPlayer p) {
		BlockHitResult hit = kit.wall(p, 40);
		Vec3 far = spot(p, 40);
		if (far == null || far.distanceTo(p.position()) < 4 || !kit.inside(BlockPos.containing(far))) return nothing(p);
		Vec3 near = p.position().add(Vec3.directionFromRotation(0, p.getYRot()).scale(1.6));
		if (hit.getDirection() == Direction.DOWN) far = far.add(0, -1, 0);
		Prop[] doors = new Prop[2];
		Map<UUID, Integer> through = new HashMap<>();
		for (int i = 0; i < 2; i++) {
			int side = i;
			Vec3 at = i == 0 ? near : far;
			doors[i] = kit.prop(look("dimension_door"), at.add(0, 0.3, 0), 20 * 40, new Prop.Brain() {
				int hits;

				@Override
				public void tick(Prop door) {
					if (door.age % 4 == 0) kit.particles(ParticleTypes.PORTAL, door.position().add(0, 1, 0), 4, 0.4, 0.3);
					Prop other = doors[1 - side];
					if (other == null || other.isRemoved()) {
						door.discard();
						return;
					}
					for (LivingEntity e : kit.living(door.position().add(0, 1, 0), 0.95)) {
						if (through.getOrDefault(e.getUUID(), 0) > now()) continue;
						through.put(e.getUUID(), now() + 30);
						Vec3 out = Vec3.directionFromRotation(0, e.getYRot()).scale(0.9);
						Vec3 to = other.position().add(out);
						if (kit.solid(BlockPos.containing(to.add(0, 0.5, 0)))) to = other.position();
						kit.sound(e.position(), SoundEvents.PORTAL_TRAVEL, 0.25F, 1.8F);
						e.teleportTo(to.x, to.y + 0.05, to.z);
						if (kit.foe(p, e)) mode.credit(e, p, "dimension_door");
						kit.sound(to, SoundEvents.WOODEN_DOOR_CLOSE, 1, 0.8F);
						kit.particles(ParticleTypes.REVERSE_PORTAL, to.add(0, 1, 0), 30, 0.3, 0.1);
					}
				}

				@Override
				public void struck(Prop door, ServerPlayer by) {
					kit.sound(door.position(), SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.6F, 1.2F);
					kit.crumbs(Blocks.WARPED_DOOR.defaultBlockState(), door.position().add(0, 1, 0), 12, 0.4);
					if (++hits < 3) return;
					door.discard();
				}

				@Override
				public void over(Prop door) {
					kit.sound(door.position(), SoundEvents.WOODEN_DOOR_CLOSE, 1, 0.5F);
				}
			});
			doors[i].width(1.1F).size(2.3F).setYRot(p.getYRot());
			kit.sound(at, SoundEvents.WOODEN_DOOR_OPEN, 1, 0.7F);
		}
		return true;
	}

	private boolean eater(ServerPlayer p) {
		Direction way = p.getDirection();
		LivingEntity prey = kit.rivals(p, 60).stream().findFirst().orElse(null);
		BlockHitResult hit = kit.wall(p, 30);
		Vec3 at = hit.getType() == HitResult.Type.MISS ? prey == null ? null : prey.position() : hit.getLocation();
		if (at == null) return nothing(p);
		List<BlockState> belly = new ArrayList<>();
		Prop pet = kit.prop(look("block_eater"), at.add(0, 0.4, 0), 20 * 12, new Prop.Brain() {
			int hits;

			@Override
			public void tick(Prop pet) {
				if (pet.age % 5 != 0) return;
				BlockPos here = pet.blockPosition();
				BlockPos best = null;
				double score = Double.MAX_VALUE;
				for (BlockPos pos : BlockPos.betweenClosed(here.offset(-3, -3, -3), here.offset(3, 2, 3))) {
					if (!kit.soft(pos) || !kit.solid(pos)) continue;
					double d = pos.distSqr(here) + kit.level.getRandom().nextDouble() * 3 - (pos.getY() - here.getY());
					if (d < score) {
						score = d;
						best = pos.immutable();
					}
				}
				if (best == null) {
					pet.life = Math.min(pet.life, pet.age + 10);
					return;
				}
				Vec3 to = Vec3.atCenterOf(best);
				pet.face(to.subtract(pet.position()));
				pet.setPos(to.subtract(0, 0.2, 0));
				for (LivingEntity e : kit.foes(p, to, 2)) mode.credit(e, p, "block_eater");
				belly.add(kit.level.getBlockState(best));
				kit.crumbs(kit.level.getBlockState(best), to, 8, 0.3);
				kit.shatter(best);
				kit.sound(to, SoundEvents.GENERIC_EAT, 1, 0.6F + kit.level.getRandom().nextFloat() * 0.3F);
				pet.size(Math.min(2.2F, 1.1F + belly.size() * 0.03F));
				if (belly.size() >= 40) pet.life = pet.age;
			}

			@Override
			public void struck(Prop pet, ServerPlayer by) {
				kit.sound(pet.position(), SoundEvents.SILVERFISH_HURT, 1, 0.6F);
				kit.particles(ParticleTypes.CRIT, pet.middle(), 10, 0.3, 0.2);
				if (++hits >= 3) {
					over(pet);
					pet.discard();
				}
			}

			@Override
			public void over(Prop pet) {
				kit.sound(pet.position(), SoundEvents.PLAYER_BURP, 1.2F, 0.6F);
				kit.particles(ParticleTypes.POOF, pet.middle(), 20, 0.3, 0.08);
				for (int i = 0; i < belly.size(); i += 2) {
					ItemStack stack = new ItemStack(belly.get(i).getBlock());
					if (!stack.isEmpty()) kit.drop(stack, pet.middle(), new Vec3(mode.random().nextGaussian() * 0.12, 0.3, mode.random().nextGaussian() * 0.12));
				}
			}
		});
		pet.motion(Prop.WOBBLE).width(0.9F).size(1.1F).setYRot(way.toYRot());
		kit.sound(at, SoundEvents.HOGLIN_ANGRY, 0.7F, 1.7F);
		return true;
	}

	private boolean drone(ServerPlayer p) {
		LivingEntity prey = kit.target(p, 60);
		if (prey == null) prey = kit.rivals(p, 60).stream().findFirst().orElse(null);
		if (prey == null) return nothing(p);
		LivingEntity goal = mode.reversed(prey, p);
		if (goal instanceof ServerPlayer other && other != p) kit.tell(other, "drone_coming");
		Prop drone = kit.prop(look("tnt_delivery"), p.position().add(0, 2.6, 0), 20 * 15, new Prop.Brain() {
			@Override
			public void tick(Prop drone) {
				Vec3 to = goal.position().add(0, 6, 0);
				Vec3 way = to.subtract(drone.position());
				if (drone.age % 6 == 0) kit.sound(drone.position(), SoundEvents.BEE_LOOP_AGGRESSIVE, 0.35F, 1.8F);
				if (drone.age % 3 == 0) kit.particles(ParticleTypes.SMOKE, drone.middle(), 2, 0.1, 0.01);
				drone.velocity = way.length() < 0.3 ? Vec3.ZERO : drone.velocity.scale(0.8).add(way.normalize().scale(0.075));
				drone.ghost = true;
				if (way.length() > 0.5) drone.face(way);
				if (way.horizontalDistance() < 0.8 && drone.age > 20 || !goal.isAlive()) deliver(drone);
			}

			private void deliver(Prop drone) {
				bomb(p, drone.position().add(0, -0.4, 0), "tnt_delivery", 45);
				kit.sound(drone.position(), SoundEvents.NOTE_BLOCK_BELL, 1, 1.4F);
				drone.discard();
			}

			@Override
			public void struck(Prop drone, ServerPlayer by) {
				kit.particles(ParticleTypes.LARGE_SMOKE, drone.middle(), 15, 0.2, 0.05);
				kit.sound(drone.position(), SoundEvents.BEE_DEATH, 1, 0.6F);
				bomb(by, drone.position(), "tnt_delivery", 25);
				drone.discard();
			}
		});
		drone.width(1.1F).size(1.5F);
		kit.sound(p.position(), SoundEvents.BEE_LOOP_AGGRESSIVE, 0.8F, 1.6F);
		return true;
	}

	private void bomb(ServerPlayer by, Vec3 at, String how, int fuse) {
		PrimedTnt tnt = new PrimedTnt(kit.level, at.x, at.y, at.z, by);
		tnt.setFuse(fuse);
		tnt.setDeltaMovement(0, 0, 0);
		kit.level.addFreshEntity(tnt);
		kit.sound(at, SoundEvents.TNT_PRIMED, 1, 1);
		go(by, t -> {
			if (tnt.isRemoved()) return true;
			for (LivingEntity e : kit.foes(by, tnt.position(), 5)) mode.credit(e, by, how);
			return false;
		});
	}

	private boolean lucky(ServerPlayer p) {
		Vec3 at = spot(p, 7);
		if (at == null) return nothing(p);
		Prop block = kit.prop(look("lucky_block"), at.add(0, 0.3, 0), 20 * 60, new Prop.Brain() {
			@Override
			public void struck(Prop block, ServerPlayer by) {
				open(block, by);
			}

			@Override
			public void used(Prop block, ServerPlayer by) {
				open(block, by);
			}

			private void open(Prop block, ServerPlayer by) {
				Vec3 at = block.middle();
				block.discard();
				kit.crumbs(Blocks.GOLD_BLOCK.defaultBlockState(), at, 40, 0.3);
				kit.sound(at, Kit.noise("block.chiseled_bookshelf.break"), 1, 1.2F);
				luck(by, at);
			}
		});
		block.width(1).motion(Prop.HOVER);
		kit.sound(at, SoundEvents.AMETHYST_BLOCK_CHIME, 1, 1.2F);
		return true;
	}

	/** Good for whoever is brave, bad for whoever stands too close. */
	private void luck(ServerPlayer by, Vec3 at) {
		switch (mode.random().nextInt(9)) {
			case 0 -> {
				for (int i = 0; i < 5; i++) kit.drop(mode.pool().loot(mode.random(), 1), at, new Vec3(mode.random().nextGaussian() * 0.15, 0.4, mode.random().nextGaussian() * 0.15));
				kit.sound(at, SoundEvents.PLAYER_LEVELUP, 1, 1);
			}
			case 1 -> kit.drop(mode.pool().prize(mode.random()), at, new Vec3(0, 0.4, 0));
			case 2 -> bomb(null, at, "lucky_block", 35);
			case 3 -> {
				for (int i = 0; i < 9; i++) {
					Chicken chicken = EntityTypes.CHICKEN.create(kit.level, EntitySpawnReason.EVENT);
					if (chicken == null) continue;
					chicken.snapTo(at.x, at.y, at.z, i * 40, 0);
					chicken.setDeltaMovement(Math.sin(i) * 0.4, 0.5, Math.cos(i) * 0.4);
					kit.level.addFreshEntity(chicken);
				}
			}
			case 4 -> {
				for (int i = 0; i < 24; i++) spit(at.add(0, 1 + i * 0.05, 0), Blocks.SLIME_BLOCK.defaultBlockState(), new Vec3(mode.random().nextGaussian() * 0.25, 0.5, mode.random().nextGaussian() * 0.25));
			}
			case 5 -> {
				by.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 300, 3));
				by.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 300, 0));
				kit.sound(at, SoundEvents.BEACON_POWER_SELECT, 1, 1.4F);
			}
			case 6 -> piano(by, by.position(), null);
			case 7 -> rise(by, BlockPos.containing(at.add(0, -1, 0)), 10);
			default -> {
				List<LivingEntity> others = kit.rivals(by, 200);
				if (others.isEmpty()) kit.drop(mode.pool().prize(mode.random()), at, new Vec3(0, 0.4, 0));
				else exchange(by, others.get(mode.random().nextInt(others.size())));
			}
		}
	}

	private boolean boombox(ServerPlayer p) {
		Vec3 at = spot(p, 7);
		if (at == null) return nothing(p);
		var note = List.of(SoundEvents.NOTE_BLOCK_BASEDRUM, SoundEvents.NOTE_BLOCK_SNARE);
		Prop box = kit.prop(look("boombox"), at.add(0, 0.3, 0), 20 * 9, new Prop.Brain() {
			int hits;

			@Override
			public void tick(Prop box) {
				int beat = box.age / 5;
				if (box.age % 5 != 0) return;
				float[] tune = {1, 1.19F, 1.5F, 1.19F, 1.78F, 1.5F, 1.19F, 1};
				kit.sound(box.position(), SoundEvents.NOTE_BLOCK_BIT, 0.9F, tune[beat % 8] * 0.7F);
				kit.sound(box.position(), note.get(beat % 2), 1.4F, 1);
				kit.particles(ParticleTypes.NOTE, box.middle().add(0, 0.6, 0), 1, 0.3, 1);
				if (beat % 4 != 0) return;
				// Every fourth beat throws everything around it. Jumping over the wave helps.
				kit.ring(box.position().add(0, 0.2, 0), 6, 0xFF4FA3, 10);
				kit.sound(box.position(), SoundEvents.WARDEN_SONIC_BOOM, 0.35F, 1.8F);
				for (LivingEntity e : kit.foes(p, box.middle(), 6)) {
					if (!e.onGround()) continue;
					Vec3 way = e.position().subtract(box.position()).multiply(1, 0, 1);
					kit.push(e, way.normalize().scale(0.95 - way.length() * 0.07).add(0, 0.38, 0), p, "boombox");
				}
			}

			@Override
			public void struck(Prop box, ServerPlayer by) {
				kit.sound(box.position(), SoundEvents.NOTE_BLOCK_DIDGERIDOO, 1, 0.5F);
				if (++hits < 3) return;
				kit.particles(ParticleTypes.LARGE_SMOKE, box.middle(), 20, 0.2, 0.05);
				box.discard();
			}
		});
		box.width(0.9F).size(1.3F).motion(Prop.WOBBLE).setYRot(p.getYRot() + 180);
		return true;
	}

	private boolean pinata(ServerPlayer p) {
		Vec3 aim = p.getEyePosition().add(p.getLookAngle().scale(5));
		Vec3 home = new Vec3(aim.x, Math.max(aim.y, p.getY() + 1.5), aim.z);
		Prop toy = kit.prop(look("pinata"), home, 20 * 40, new Prop.Brain() {
			int hits;

			@Override
			public void tick(Prop toy) {
				toy.setPos(home.add(Math.sin(toy.age * 0.05) * 1.2, Math.sin(toy.age * 0.09) * 0.4, Math.cos(toy.age * 0.05) * 1.2));
			}

			@Override
			public void struck(Prop toy, ServerPlayer by) {
				hits++;
				kit.crumbs(Kit.block("pink_wool"), toy.middle(), 12, 0.4);
				kit.crumbs(Kit.block("yellow_wool"), toy.middle(), 12, 0.4);
				kit.sound(toy.position(), Kit.noise("block.wool.hit"), 1.4F, 0.7F);
				Vec3 way = by.getEyePosition().subtract(toy.middle()).normalize().scale(0.22).add(0, 0.22, 0);
				kit.drop(hits % 3 == 0 ? mode.pool().toy(mode.random(), 0.5) : mode.pool().loot(mode.random(), 0), toy.middle(), way);
				toy.bar(1 - hits / 7F);
				if (hits < 7) return;
				kit.particles(ParticleTypes.FIREWORK, toy.middle(), 60, 0.3, 0.25);
				kit.sound(toy.position(), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.4F, 1.2F);
				kit.drop(mode.pool().prize(mode.random()), toy.middle(), way);
				for (LivingEntity e : kit.living(toy.middle(), 4)) kit.push(e, e.position().add(0, 1, 0).subtract(toy.middle()).normalize().scale(0.9), by, "pinata");
				toy.discard();
			}
		});
		toy.width(1.3F).size(1.7F).motion(Prop.WOBBLE);
		kit.sound(home, SoundEvents.DONKEY_AMBIENT, 1, 1.5F);
		return true;
	}

	private boolean gift(ServerPlayer p) {
		kit.throwing(p, look("trap_gift"), 0.75, 0.05, new Prop.Brain() {
			@Override
			public void land(Prop gift, BlockHitResult block, LivingEntity victim) {
				if (victim != null) return;
				gift.stop();
				gift.motion(Prop.HOVER).width(0.8F).life(gift.age + 20 * 60);
			}

			@Override
			public void tick(Prop gift) {
				if (gift.velocity != Vec3.ZERO) return;
				for (LivingEntity e : kit.living(gift.middle(), 1.2)) {
					if (!kit.foe(p, e)) continue;
					spring(gift, e);
					return;
				}
			}

			@Override
			public void struck(Prop gift, ServerPlayer by) {
				// Poked from a distance it goes off harmlessly and leaves its wrapping.
				kit.sound(gift.position(), SoundEvents.FIREWORK_ROCKET_BLAST, 1, 1.4F);
				kit.particles(ParticleTypes.FIREWORK, gift.middle(), 20, 0.2, 0.12);
				kit.drop(new ItemStack(Items.SLIME_BALL, 3), gift.middle(), new Vec3(0, 0.3, 0));
				gift.discard();
			}

			private void spring(Prop gift, LivingEntity e) {
				kit.push(e, Vec3.directionFromRotation(0, e.getYRot()).scale(-1.1).add(0, 0.85, 0), p, "trap_gift");
				kit.sound(gift.position(), SoundEvents.PISTON_EXTEND, 1.2F, 1.6F);
				kit.sound(gift.position(), SoundEvents.WITCH_CELEBRATE, 1, 1.5F);
				kit.particles(ParticleTypes.FIREWORK, gift.middle(), 40, 0.2, 0.2);
				gift.discard();
			}
		});
		return true;
	}

	// ------------------------------------------------------------------ on others

	private boolean magnet(ServerPlayer p) {
		kit.sound(p.position(), SoundEvents.LODESTONE_COMPASS_LOCK, 1, 0.8F);
		kit.ring(p.position().add(0, 0.8, 0), 12, 0xFF5146, 12);
		go(p, t -> {
			Vec3 at = p.position().add(0, 1, 0);
			for (Entity e : kit.level.getEntities(p, p.getBoundingBox().inflate(14), e -> e instanceof ItemEntity || e instanceof Projectile || e instanceof LivingEntity)) {
				Vec3 way = at.subtract(e.position());
				if (e instanceof LivingEntity l) {
					if (!kit.foe(p, l) || t % 4 != 0) continue;
					int metal = 0;
					for (EquipmentSlot slot : EquipmentSlot.values()) if (metal(l.getItemBySlot(slot))) metal++;
					if (metal == 0) continue;
					kit.push(l, way.normalize().scale(0.16 + metal * 0.09).add(0, 0.1, 0), p, "magnet_glove");
				} else {
					e.setDeltaMovement(way.normalize().scale(Math.min(1.1, 0.35 + way.length() * 0.06)));
					e.needsSync = true;
					if (e instanceof ItemEntity item) item.setNoPickUpDelay();
				}
				if (t % 3 == 0) kit.particles(new DustParticleOptions(0xFF5146, 0.7F), e.position().add(0, 0.3, 0), 1, 0.1, 0);
			}
			return t > 30 || !p.isAlive();
		});
		return true;
	}

	private static boolean metal(ItemStack stack) {
		String name = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		return name.contains("iron") || name.contains("gold") || name.contains("netherite") || name.contains("chain") || name.contains("copper") || name.contains("bucket") || name.equals("shears") || name.equals("mace") || name.equals("anvil");
	}

	private boolean harpoon(ServerPlayer p) {
		kit.throwing(p, look("harpoon"), 2.4, 0.01, new Prop.Brain() {
			@Override
			public void land(Prop shot, BlockHitResult block, LivingEntity victim) {
				shot.stop();
				if (victim == null || !kit.foe(p, victim)) {
					kit.sound(shot.position(), SoundEvents.TRIDENT_HIT_GROUND, 1, 1);
					shot.life = shot.age + 15;
					return;
				}
				shot.discard();
				LivingEntity real = mode.reversed(victim, p);
				LivingEntity puller = real == p ? victim : p;
				kit.rope(puller, real, 0xD9C08A, 24);
				kit.hurt(victim, 3, p, "harpoon");
				kit.sound(real.position(), SoundEvents.TRIDENT_HIT, 1, 0.8F);
				go(p, t -> {
					Vec3 way = puller.position().add(0, 0.6, 0).subtract(real.position());
					if (t % 3 == 0) kit.launch(real, way.normalize().scale(Math.min(1.35, 0.35 + way.length() * 0.09)).add(0, 0.16, 0));
					mode.credit(real, p, "harpoon");
					return t > 22 || way.length() < 2.2 || !real.isAlive();
				});
			}
		}).motion(Prop.FORWARD).face(p.getLookAngle());
		kit.sound(p.position(), SoundEvents.TRIDENT_THROW, 1, 0.7F);
		return true;
	}

	private boolean shrink(ServerPlayer p) {
		LivingEntity e = kit.target(p, 30);
		Vec3 from = p.getEyePosition().add(0, -0.25, 0);
		Vec3 to = e == null ? kit.wall(p, 30).getLocation() : e.position().add(0, e.getBbHeight() / 2, 0);
		kit.beam(from, to, 0x59F0FF, 10);
		kit.sound(p.position(), SoundEvents.BEACON_DEACTIVATE, 0.9F, 1.9F);
		if (e == null) return true;
		LivingEntity real = mode.reversed(e, p);
		mode.credit(real, p, "shrink_ray");
		if (grown.remove(real.getUUID()) != null) modify(real, Attributes.SCALE, "grow", 0, Operation.ADD_VALUE);
		modify(real, Attributes.SCALE, "small", -0.62, Operation.ADD_MULTIPLIED_TOTAL);
		// Light as a feather: every hit sends them twice as far.
		modify(real, Attributes.KNOCKBACK_RESISTANCE, "small", -1, Operation.ADD_VALUE);
		modify(real, Attributes.JUMP_STRENGTH, "small", -0.25, Operation.ADD_MULTIPLIED_TOTAL);
		small.put(real.getUUID(), now() + 200);
		kit.particles(ParticleTypes.POOF, to, 20, 0.3, 0.05);
		kit.sound(to, SoundEvents.PUFFER_FISH_BLOW_OUT, 1, 1.6F);
		return true;
	}

	private boolean grow(ServerPlayer p) {
		if (small.remove(p.getUUID()) != null) unshrink(p);
		modify(p, Attributes.SCALE, "grow", 1.3, Operation.ADD_MULTIPLIED_TOTAL);
		modify(p, Attributes.KNOCKBACK_RESISTANCE, "grow", 0.7, Operation.ADD_VALUE);
		modify(p, Attributes.ENTITY_INTERACTION_RANGE, "grow", 2.5, Operation.ADD_VALUE);
		modify(p, Attributes.STEP_HEIGHT, "grow", 1, Operation.ADD_VALUE);
		modify(p, Attributes.ATTACK_KNOCKBACK, "grow", 1, Operation.ADD_VALUE);
		grown.put(p.getUUID(), now() + 220);
		kit.sound(p.position(), SoundEvents.PUFFER_FISH_BLOW_UP, 1.2F, 0.6F);
		kit.particles(ParticleTypes.POOF, p.position().add(0, 1, 0), 30, 0.6, 0.05);
		return true;
	}

	private static void ungrow(LivingEntity e) {
		for (var a : List.of(Attributes.SCALE, Attributes.KNOCKBACK_RESISTANCE, Attributes.ENTITY_INTERACTION_RANGE, Attributes.STEP_HEIGHT, Attributes.ATTACK_KNOCKBACK)) modify(e, a, "grow", 0, Operation.ADD_VALUE);
	}

	private static void unshrink(LivingEntity e) {
		for (var a : List.of(Attributes.SCALE, Attributes.KNOCKBACK_RESISTANCE, Attributes.JUMP_STRENGTH)) modify(e, a, "small", 0, Operation.ADD_VALUE);
	}

	/** A giant is hard to move, but the ground suffers from every step. */
	private void giants(int now) {
		for (var entry : List.copyOf(grown.entrySet())) {
			LivingEntity e = alive(entry.getKey());
			if (e == null || entry.getValue() <= now) {
				grown.remove(entry.getKey());
				if (e != null) {
					ungrow(e);
					kit.sound(e.position(), SoundEvents.PUFFER_FISH_BLOW_OUT, 1, 0.8F);
				}
				continue;
			}
			if (now % 7 != 0 || !e.onGround() || e.getDeltaMovement().horizontalDistance() < 0.02 && now % 21 != 0) continue;
			kit.sound(e.position(), SoundEvents.RAVAGER_STEP, 0.9F, 0.8F);
			BlockPos under = BlockPos.containing(e.position().add(mode.random().nextGaussian() * 0.7, -0.4, mode.random().nextGaussian() * 0.7));
			if (mode.random().nextInt(3) == 0) kit.loosen(under, Vec3.ZERO);
		}
		for (var entry : List.copyOf(small.entrySet())) {
			LivingEntity e = alive(entry.getKey());
			if (e != null && entry.getValue() > now) continue;
			small.remove(entry.getKey());
			if (e != null) unshrink(e);
		}
	}

	private LivingEntity alive(UUID id) {
		return kit.level.getEntity(id) instanceof LivingEntity e && e.isAlive() ? e : null;
	}

	private boolean box(ServerPlayer p) {
		Vec3 from = p.getEyePosition().add(0, -0.3, 0);
		LivingEntity e = kit.target(p, 7);
		Prop glove = kit.prop(look("boxing_glove"), from, 12, new Prop.Brain() {
			@Override
			public void tick(Prop glove) {
				double t = glove.age < 5 ? glove.age / 5.0 : 1 - (glove.age - 5) / 7.0;
				glove.setPos(p.getEyePosition().add(p.getLookAngle().scale(1 + 5.5 * Math.max(0, t))).add(0, -0.6, 0));
				glove.face(p.getLookAngle());
			}
		});
		glove.size(1.6F).motion(Prop.FORWARD);
		kit.rope(p, glove, 0xC9C9C9, 12);
		kit.sound(p.position(), SoundEvents.PISTON_EXTEND, 1, 1.5F);
		if (e == null) return true;
		later(p, 4, () -> {
			Vec3 way = p.getLookAngle().multiply(1, 0, 1).normalize();
			kit.hurt(e, 2, p, "boxing_glove");
			kit.push(e, way.scale(1.65).add(0, 0.45, 0), p, "boxing_glove");
			kit.sound(e.position(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.4F, 0.7F);
			kit.particles(ParticleTypes.CRIT, e.position().add(0, 1, 0), 20, 0.2, 0.4);
		});
		return true;
	}

	private boolean steal(ServerPlayer p) {
		LivingEntity e = kit.target(p, 14);
		if (e == null) return nothing(p);
		kit.rope(p, e, 0xF2B48C, 12);
		LivingEntity real = mode.reversed(e, p);
		LivingEntity thief = real == p ? e : p;
		ItemStack loot = real.getMainHandItem();
		if (loot.isEmpty() || loot.is(Items.SHIELD) || Toy.of(loot) != null && real == p) {
			kit.tell(p, "nothing_to_steal");
			kit.sound(p.position(), SoundEvents.SHIELD_BLOCK, 0.8F, 1.4F);
			return true;
		}
		ItemStack taken = loot.copy();
		real.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		kit.sound(real.position(), SoundEvents.BUNDLE_REMOVE_ONE, 1.4F, 0.8F);
		later(p, 6, () -> {
			if (thief instanceof ServerPlayer t && t.isAlive()) mode.give(t, taken, false);
			kit.sound(thief.position(), SoundEvents.VILLAGER_CELEBRATE, 0.5F, 1.6F);
		});
		if (real instanceof ServerPlayer victim) kit.tell(victim, "stolen", thief.getName());
		return true;
	}

	private boolean piano(ServerPlayer p) {
		LivingEntity e = kit.target(p, 50);
		Vec3 at = e != null ? e.position() : spot(p, 50);
		if (at == null) return nothing(p);
		piano(p, at, e == null ? null : mode.reversed(e, p));
		return true;
	}

	/** The shadow follows for a moment, then it is too late to aim and just early enough to run. */
	private void piano(ServerPlayer p, Vec3 start, LivingEntity follow) {
		Vec3[] at = {start};
		kit.sound(start, SoundEvents.NOTE_BLOCK_PLING, 1.5F, 1.8F);
		go(p, t -> {
			if (follow != null && follow.isAlive() && t < 22) at[0] = follow.position();
			if (t == 0 || t == 22) {
				BlockPos ground = kit.ground(BlockPos.containing(at[0]), 20);
				if (ground != null) at[0] = new Vec3(at[0].x, ground.getY() + 1, at[0].z);
				kit.mark(at[0], 1.8, 0xFF3B30, t == 0 ? 22 : 26);
			}
			if (t % 5 == 0) kit.sound(at[0], SoundEvents.NOTE_BLOCK_HARP, 1.2F, 2 - t * 0.03F);
			if (t < 30) return false;
			Prop piano = kit.prop(look("piano_remote"), at[0].add(0, 24, 0), 100, new Prop.Brain() {
				@Override
				public void land(Prop piano, BlockHitResult block, LivingEntity victim) {
					Vec3 hit = piano.position();
					piano.discard();
					for (float f : new float[] {0.5F, 0.53F, 0.75F, 0.79F, 1.06F, 1.41F}) kit.sound(hit, SoundEvents.NOTE_BLOCK_HARP, 2, f);
					kit.sound(hit, SoundEvents.ANVIL_LAND, 1.2F, 0.6F);
					kit.sound(hit, Kit.noise("block.chiseled_bookshelf.break"), 1.5F, 0.6F);
					kit.crumbs(Blocks.DARK_OAK_PLANKS.defaultBlockState(), hit.add(0, 0.5, 0), 80, 0.9);
					kit.particles(ParticleTypes.NOTE, hit.add(0, 1, 0), 12, 1.4, 1);
					kit.ring(hit.add(0, 0.2, 0), 4, 0xE8D9B0, 10);
					kit.shake(hit, 24, 1);
					for (LivingEntity e : kit.living(hit.add(0, 0.5, 0), 2.7)) {
						if (e != p && !kit.foe(p, e)) continue;
						kit.hurt(e, 11, e == p ? null : p, "piano_remote");
						kit.push(e, e.position().subtract(hit).multiply(1, 0, 1).normalize().scale(0.5).add(0, 0.3, 0), e == p ? null : p, "piano_remote");
					}
					BlockPos middle = BlockPos.containing(hit.add(0, -0.5, 0));
					for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-1, 0, -1), middle.offset(1, 0, 1))) if (mode.random().nextInt(3) > 0) kit.loosen(pos.immutable(), new Vec3(0, -0.2, 0));
				}
			});
			piano.size(3.4F).velocity = new Vec3(0, -0.6, 0);
			piano.gravity = 0.09;
			return true;
		});
	}

	private boolean voodoo(ServerPlayer p) {
		LivingEntity e = kit.target(p, 40);
		if (e == null) return nothing(p);
		LivingEntity real = mode.reversed(e, p);
		if (real instanceof ServerPlayer victim) kit.tell(victim, "voodoo", p.getName());
		kit.sound(real.position(), SoundEvents.EVOKER_PREPARE_ATTACK, 0.8F, 1.3F);
		mode.credit(real, p, "voodoo_doll");
		Prop doll = kit.prop(look("voodoo_doll"), p.position().add(p.getLookAngle().multiply(1.4, 0, 1.4)).add(0, 1.3, 0), 20 * 12, new Prop.Brain() {
			int next;

			@Override
			public void tick(Prop doll) {
				if (doll.age % 10 == 0) kit.particles(ParticleTypes.SOUL, doll.middle(), 1, 0.15, 0.01);
				if (doll.age % 6 == 0 && real.isAlive()) kit.particles(ParticleTypes.WITCH, real.position().add(0, real.getBbHeight() + 0.2, 0), 2, 0.2, 0);
				if (!real.isAlive() || real.isSpectator()) doll.discard();
			}

			/** Whoever hits the doll, hits the one it looks like. Even if it is the victim. */
			@Override
			public void struck(Prop doll, ServerPlayer by) {
				if (doll.age < next) return;
				next = doll.age + 14;
				Vec3 way = by.getLookAngle();
				kit.sound(doll.position(), Kit.noise("block.wool.hit"), 1, 1.4F);
				kit.sound(real.position(), SoundEvents.PLAYER_HURT, 1, 1.2F);
				kit.hurt(real, 1.5F, by == real ? null : by, "voodoo_doll");
				kit.push(real, new Vec3(way.x, 0, way.z).normalize().scale(0.8).add(0, 0.38, 0), by == real ? null : by, "voodoo_doll");
			}
		});
		doll.width(0.8F).size(1.2F).motion(Prop.HOVER).setYRot(p.getYRot() + 180);
		return true;
	}

	private boolean saw(ServerPlayer p) {
		BlockHitResult hit = kit.wall(p, 45);
		if (hit.getType() == HitResult.Type.MISS || !kit.soft(hit.getBlockPos())) return nothing(p);
		BlockPos cut = hit.getBlockPos();
		// It cuts the whole trunk: every connected block of this layer.
		Set<BlockPos> layer = new HashSet<>();
		ArrayDeque<BlockPos> open = new ArrayDeque<>(List.of(cut));
		while (!open.isEmpty() && layer.size() < 60) {
			BlockPos pos = open.poll();
			if (!kit.solid(pos) || !kit.soft(pos) || !layer.add(pos)) continue;
			for (Direction d : Direction.Plane.HORIZONTAL) open.add(pos.relative(d));
		}
		Vec3 middle = layer.stream().map(Vec3::atCenterOf).reduce(Vec3.ZERO, Vec3::add).scale(1.0 / layer.size());
		Vec3 way = p.getLookAngle().multiply(1, 0, 1).normalize();
		List<BlockPos> order = new ArrayList<>(layer);
		order.sort(java.util.Comparator.comparingDouble(pos -> Vec3.atCenterOf(pos).subtract(middle).dot(way)));
		int time = 50;
		Prop blade = kit.prop(look("pillar_saw"), Vec3.atCenterOf(order.getFirst()).subtract(way), time + 5, new Prop.Brain() {
			int hits;

			@Override
			public void tick(Prop saw) {
				double t = Math.min(1, saw.age / (double) time);
				Vec3 from = Vec3.atCenterOf(order.getFirst()).subtract(way), to = Vec3.atCenterOf(order.getLast()).add(way);
				saw.setPos(from.lerp(to, t).subtract(0, 0.3, 0));
				if (saw.age % 3 == 0) {
					kit.sound(saw.position(), SoundEvents.UI_STONECUTTER_TAKE_RESULT, 1.3F, 0.7F + (float) t * 0.5F);
					kit.crumbs(kit.level.getBlockState(order.get((int) (t * (order.size() - 1)))), saw.middle(), 14, 0.5);
					kit.particles(ParticleTypes.ELECTRIC_SPARK, saw.middle(), 6, 0.4, 0.3);
				}
				if (saw.age == time) topple(p, layer, cut.getY(), way);
			}

			@Override
			public void struck(Prop saw, ServerPlayer by) {
				kit.sound(saw.position(), SoundEvents.ANVIL_LAND, 0.7F, 1.7F);
				if (++hits < 2) return;
				kit.particles(ParticleTypes.LARGE_SMOKE, saw.middle(), 15, 0.3, 0.02);
				saw.discard();
			}
		});
		blade.width(1.6F).size(2.4F).motion(Prop.SPIN);
		blade.setYRot(p.getYRot());
		return true;
	}

	/** Everything above the cut tips over in one direction, the higher the farther. */
	private void topple(ServerPlayer p, Set<BlockPos> layer, int y, Vec3 way) {
		layer.forEach(kit::shatter);
		List<BlockPos> above = new ArrayList<>();
		Set<BlockPos> seen = new HashSet<>();
		ArrayDeque<BlockPos> open = new ArrayDeque<>();
		layer.forEach(pos -> open.add(pos.above()));
		while (!open.isEmpty() && above.size() < 260) {
			BlockPos pos = open.poll();
			if (pos.getY() <= y || !seen.add(pos) || !kit.solid(pos) || !kit.soft(pos)) continue;
			above.add(pos);
			for (Direction d : Direction.values()) open.add(pos.relative(d));
		}
		kit.sound(Vec3.atCenterOf(layer.iterator().next()), SoundEvents.GENERIC_EXPLODE, 1, 0.6F);
		for (LivingEntity e : mode.fighters()) {
			if (!seen.contains(e.blockPosition().below()) || !kit.foe(p, e)) continue;
			mode.credit(e, p, "pillar_saw");
		}
		for (BlockPos pos : above) {
			int h = pos.getY() - y;
			if (kit.level.getBlockState(pos).hasBlockEntity()) kit.shatter(pos);
			else kit.loosen(pos, way.scale(0.045 * h).add(0, 0.05, 0));
		}
	}

	private boolean potato(ServerPlayer p) {
		LivingEntity e = kit.target(p, 20);
		if (e == null) return nothing(p);
		LivingEntity[] holder = {mode.reversed(e, p)};
		int[] passed = {0};
		Prop potato = kit.prop(look("hot_potato"), holder[0].position().add(0, 2.4, 0), 200, new Prop.Brain() {
		}).size(1.2F).motion(Prop.SPIN);
		kit.sound(p.position(), SoundEvents.FIRECHARGE_USE, 0.8F, 1.3F);
		if (holder[0] instanceof ServerPlayer other) kit.tell(other, "potato");
		go(p, t -> {
			LivingEntity h = holder[0];
			if (!h.isAlive() || h.isSpectator()) {
				potato.discard();
				return true;
			}
			potato.setPos(h.position().add(0, h.getBbHeight() + 0.35, 0));
			int left = 160 - t;
			if (t % Math.max(3, left / 12) == 0) kit.sound(h.position(), SoundEvents.NOTE_BLOCK_HAT, 1, 2 - left / 160F);
			kit.particles(ParticleTypes.FLAME, potato.middle(), 1, 0.15, 0.01);
			if (t - passed[0] > 12) {
				for (LivingEntity next : kit.living(h.position().add(0, 1, 0), 2.1)) {
					if (next == h || mode.shielded(next)) continue;
					holder[0] = next;
					passed[0] = t;
					kit.sound(next.position(), SoundEvents.ITEM_PICKUP, 1, 0.6F);
					if (next instanceof ServerPlayer other) kit.tell(other, "potato");
					break;
				}
			}
			if (left > 0) return false;
			potato.discard();
			kit.hurt(h, 6, h == p ? null : p, "hot_potato");
			kit.blast(h.position().add(0, 0.2, 0), 2.4F, p, "hot_potato", true);
			return true;
		});
		return true;
	}

	private boolean blow(ServerPlayer p) {
		Vec3 look = p.getLookAngle();
		Vec3 eye = p.getEyePosition();
		for (int i = 1; i < 5; i++) kit.particles(ParticleTypes.CLOUD, eye.add(look.scale(i * 1.4)).add(0, -0.3, 0), 1, 0.12 * i, 0.04);
		if (kit.level.getRandom().nextInt(3) == 0) kit.sound(eye, SoundEvents.BREEZE_IDLE_AIR, 0.5F, 1.5F);
		for (Entity e : kit.level.getEntities(p, p.getBoundingBox().inflate(9), e -> !e.isSpectator())) {
			Vec3 way = e.position().add(0, e.getBbHeight() / 2, 0).subtract(eye);
			double d = way.length();
			if (d > 8.5 || way.normalize().dot(look) < 0.82) continue;
			double force = 0.42 * (1 - d / 11);
			if (e instanceof LivingEntity l) {
				if (kit.foe(p, l)) {
					mode.credit(l, p, "leaf_blower");
					kit.launch(l, l.getDeltaMovement().scale(0.8).add(look.multiply(1, 0.3, 1).scale(force * 0.55)).add(0, l.onGround() ? 0.07 : 0.01, 0));
				}
			} else if (e instanceof Prop prop) {
				if (prop.velocity != Vec3.ZERO) prop.velocity = prop.velocity.add(look.scale(0.35));
			} else {
				e.setDeltaMovement(e.getDeltaMovement().add(look.scale(force * 1.3)));
				e.needsSync = true;
			}
		}
		// Recoil: in the air it doubles as a weak engine.
		if (!p.onGround()) kit.launch(p, p.getDeltaMovement().add(look.scale(-0.11)));
		return true;
	}

	private boolean lasso(ServerPlayer p) {
		LivingEntity e = kit.target(p, 14);
		if (e == null) return nothing(p);
		LivingEntity real = mode.reversed(e, p);
		LivingEntity cowboy = real == p ? e : p;
		kit.rope(cowboy, real, 0xC79A5B, 34);
		kit.sound(p.position(), SoundEvents.LEAD_TIED, 1.4F, 0.8F);
		if (real instanceof ServerPlayer s) held.put(s.getUUID(), now() + 30);
		go(p, t -> {
			if (!real.isAlive() || !cowboy.isAlive() || cowboy.isSpectator()) return true;
			mode.credit(real, p, "lasso");
			double a = Math.toRadians(cowboy.getYRot()) + t * 0.42;
			Vec3 to = cowboy.position().add(-Math.sin(a) * 3.2, 2.4, Math.cos(a) * 3.2);
			if (t < 30) {
				if (t % 2 == 0) kit.launch(real, to.subtract(real.position()).scale(0.42));
				if (t % 6 == 0) kit.sound(cowboy.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.7F, 0.6F + t * 0.02F);
				real.fallDistance = 0;
				return false;
			}
			Vec3 look = cowboy.getLookAngle().multiply(1, 0, 1).normalize();
			kit.push(real, look.scale(1.5).add(0, 0.55, 0), cowboy == p ? p : null, "lasso");
			kit.sound(cowboy.position(), SoundEvents.LEAD_BREAK, 1.2F, 0.8F);
			return true;
		});
		return true;
	}

	private boolean storm(ServerPlayer p) {
		LivingEntity e = kit.target(p, 60);
		if (e == null) e = kit.rivals(p, 60).stream().findFirst().orElse(null);
		if (e == null) return nothing(p);
		LivingEntity prey = mode.reversed(e, p);
		if (prey instanceof ServerPlayer other) kit.tell(other, "storm");
		kit.sound(prey.position(), SoundEvents.LIGHTNING_BOLT_THUNDER, 0.4F, 1.6F);
		Prop cloud = kit.prop(look("storm_cloud"), prey.position().add(0, 6, 0), 20 * 11, new Prop.Brain() {
			@Override
			public void tick(Prop cloud) {
				if (!prey.isAlive() || prey.isSpectator()) {
					cloud.discard();
					return;
				}
				Vec3 way = prey.position().add(0, 5.5, 0).subtract(cloud.position());
				// It is slower than somebody who runs.
				cloud.setPos(cloud.position().add(way.scale(Math.min(1, 0.19 / Math.max(0.19, way.length())))));
				kit.particles(ParticleTypes.FALLING_WATER, cloud.position().add(0, 0.1, 0), 3, 0.7, 0);
				int beat = cloud.age % 60;
				if (beat == 35) {
					Vec3 under = cloud.position();
					BlockPos ground = kit.ground(BlockPos.containing(under).below(), 14);
					if (ground != null) kit.mark(Vec3.atBottomCenterOf(ground.above()), 1.6, 0x8FD3FF, 24);
				}
				if (beat != 59) return;
				BlockPos ground = kit.ground(BlockPos.containing(cloud.position()).below(), 14);
				if (ground == null) return;
				Vec3 at = Vec3.atBottomCenterOf(ground.above());
				LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(kit.level, EntitySpawnReason.EVENT);
				if (bolt == null) return;
				bolt.snapTo(at);
				bolt.setVisualOnly(true);
				kit.level.addFreshEntity(bolt);
				for (LivingEntity l : kit.living(at.add(0, 1, 0), 2)) {
					if (l == p || !kit.foe(p, l)) continue;
					kit.hurt(l, 5, p, "storm_cloud");
					l.igniteForSeconds(2);
				}
				if (kit.level.getBlockState(ground).is(Blocks.TNT)) kit.blast(at, 3, p, "storm_cloud", true);
				else kit.loosen(ground, new Vec3(0, 0.25, 0));
			}

			@Override
			public void struck(Prop cloud, ServerPlayer by) {
				kit.particles(ParticleTypes.CLOUD, cloud.middle(), 30, 0.6, 0.05);
				cloud.discard();
			}
		});
		cloud.size(2.6F).width(1.4F).motion(Prop.HOVER);
		return true;
	}

	// ------------------------------------------------------------------ on oneself

	private boolean rewind(ServerPlayer p) {
		ArrayDeque<Frame> frames = past.get(p.getUUID());
		if (frames == null || frames.size() < 20) return nothing(p);
		List<Frame> way = new ArrayList<>(frames);
		Collections.reverse(way);
		frames.clear();
		held.put(p.getUUID(), now() + 17);
		p.stopRiding();
		kit.sound(p.position(), SoundEvents.BELL_RESONATE, 1, 1.7F);
		go(p, t -> {
			if (!p.isAlive() || p.isSpectator()) return true;
			Frame f = way.get(Math.min(way.size() - 1, t * way.size() / 16));
			kit.particles(ParticleTypes.REVERSE_PORTAL, p.position().add(0, 1, 0), 6, 0.2, 0.02);
			kit.particles(new DustParticleOptions(0x7DF9FF, 1.1F), p.position().add(0, 1, 0), 4, 0.2, 0);
			p.connection.teleport(f.pos.x, f.pos.y, f.pos.z, f.yaw, f.pitch);
			p.setDeltaMovement(Vec3.ZERO);
			p.fallDistance = 0;
			if (t % 3 == 0) kit.sound(p.position(), SoundEvents.NOTE_BLOCK_HAT, 0.8F, 1.9F - t * 0.05F);
			if (t < 16) return false;
			p.setHealth(Math.max(p.getHealth(), f.health));
			p.clearFire();
			soft(p, 20);
			kit.launch(p, Vec3.ZERO);
			return true;
		});
		return true;
	}

	private void remember(ServerPlayer p) {
		ArrayDeque<Frame> frames = past.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
		frames.add(new Frame(p.position(), p.getYRot(), p.getXRot(), p.getHealth()));
		if (frames.size() > MEMORY) frames.poll();
	}

	private boolean mirror(ServerPlayer p) {
		mirrors.put(p.getUUID(), now() + 70);
		Prop shield = kit.prop(look("mirror_shield"), p.position().add(0, 1, 0), 70, new Prop.Brain() {
			@Override
			public void tick(Prop shield) {
				double a = shield.age * 0.35;
				shield.setPos(p.position().add(Math.cos(a) * 1.15, 0.75, Math.sin(a) * 1.15));
				shield.setYRot((float) Math.toDegrees(a) - 90);
			}
		});
		shield.size(1.1F);
		kit.sound(p.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1.3F, 1.5F);
		return true;
	}

	/** Whatever flies at a mirror flies back at whoever sent it. */
	private void mirrors(int now) {
		mirrors.values().removeIf(until -> until <= now);
		for (UUID id : mirrors.keySet()) {
			if (!(kit.level.getEntity(id) instanceof ServerPlayer p)) continue;
			for (Entity e : kit.level.getEntities(p, p.getBoundingBox().inflate(2.6), e -> e instanceof Projectile || e instanceof Prop prop && prop.seeks && prop.velocity != Vec3.ZERO)) {
				Entity sender = e instanceof Projectile shot ? shot.getOwner() : ((Prop) e).owner;
				if (sender == p) continue;
				Vec3 speed = e instanceof Prop prop ? prop.velocity : e.getDeltaMovement();
				Vec3 back = sender == null ? speed.scale(-1) : sender.getEyePosition().subtract(e.position()).normalize().scale(Math.max(0.8, speed.length()));
				if (e instanceof Projectile shot) {
					shot.setOwner(p);
					shot.setDeltaMovement(back);
					shot.needsSync = true;
				} else {
					Prop prop = (Prop) e;
					prop.velocity = back;
					prop.owner = p;
					prop.age = 0;
				}
				kit.sound(p.position(), SoundEvents.SHIELD_BLOCK, 1, 1.7F);
				kit.particles(ParticleTypes.ELECTRIC_SPARK, e.position(), 15, 0.1, 0.3);
			}
		}
	}

	private boolean taxi(ServerPlayer p) {
		Chicken bird = EntityTypes.CHICKEN.create(kit.level, EntitySpawnReason.EVENT);
		if (bird == null) return false;
		bird.snapTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0);
		modify(bird, Attributes.SCALE, "taxi", 1.6, Operation.ADD_MULTIPLIED_TOTAL);
		modify(bird, Attributes.MAX_HEALTH, "taxi", 10, Operation.ADD_VALUE);
		bird.setHealth(14);
		bird.setNoAi(true);
		kit.level.addFreshEntity(bird);
		made.add(bird);
		p.startRiding(bird, true, true);
		kit.sound(p.position(), Kit.noise("entity.chicken.ambient"), 1.4F, 0.6F);
		go(p, t -> {
			boolean over = t > 20 * 10 || !bird.isAlive() || !p.isAlive() || p.getVehicle() != bird;
			if (over) {
				if (p.getVehicle() == bird) p.stopRiding();
				soft(p, 60);
				kit.particles(ParticleTypes.CLOUD, bird.position().add(0, 1, 0), 25, 0.4, 0.06);
				kit.sound(bird.position(), Kit.noise("entity.chicken.hurt"), 1.2F, 0.7F);
				bird.discard();
				return true;
			}
			// It flaps up well at first and gets tired quickly.
			Vec3 look = p.getLookAngle();
			double lift = t < 100 ? Math.clamp(look.y * 0.3, -0.3, 0.16) : Math.min(-0.06, look.y * 0.3);
			Vec3 step = new Vec3(look.x, 0, look.z).normalize().scale(0.36).add(0, lift, 0);
			bird.move(net.minecraft.world.entity.MoverType.SELF, step);
			bird.setYRot(p.getYRot());
			bird.yBodyRot = p.getYRot();
			bird.yHeadRot = p.getYRot();
			bird.fallDistance = 0;
			p.fallDistance = 0;
			if (t % 9 == 0) {
				kit.sound(bird.position(), t > 100 ? Kit.noise("entity.chicken.hurt") : SoundEvents.PHANTOM_FLAP, 0.6F, t > 100 ? 1.3F : 1.7F);
				kit.particles(new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM, net.minecraft.world.item.ItemStackTemplate.fromNonEmptyStack(new ItemStack(Items.FEATHER))), bird.position().add(0, 0.8, 0), 4, 0.4, 0.05);
			}
			return false;
		});
		return true;
	}

	private boolean rubber(ServerPlayer p) {
		Vec3 home = p.position();
		Prop peg = kit.prop(look("rubber_band"), home.add(0, 0.5, 0), 95, new Prop.Brain() {
		});
		kit.rope(peg, p, 0xE8503A, 90);
		kit.sound(home, SoundEvents.LEAD_TIED, 1, 1.5F);
		go(p, t -> {
			if (!p.isAlive() || p.isSpectator()) return true;
			Vec3 way = home.subtract(p.position());
			if (t < 90 && way.length() < 26) {
				if (t > 60 && t % 6 == 0) kit.sound(p.position(), SoundEvents.CROSSBOW_LOADING_START, 0.8F, 0.8F + t * 0.01F);
				return false;
			}
			peg.discard();
			kit.sound(p.position(), SoundEvents.CROSSBOW_SHOOT, 1.2F, 0.6F);
			for (LivingEntity e : kit.foes(p, p.position().add(0, 1, 0), 2.5)) kit.push(e, way.normalize().scale(1.1).add(0, 0.4, 0), p, "rubber_band");
			soft(p, 60);
			go(p, k -> {
				Vec3 rest = home.add(0, 0.4, 0).subtract(p.position());
				if (k % 2 == 0) kit.launch(p, rest.scale(0.24).add(0, 0.1, 0));
				p.fallDistance = 0;
				if (rest.length() > 1.4 && k < 26) return false;
				kit.launch(p, new Vec3(0, 0.1, 0));
				return true;
			});
			return true;
		});
		return true;
	}

	private boolean card(ServerPlayer p) {
		reverse.put(p.getUUID(), now() + 160);
		Prop card = kit.prop(look("reverse_card"), p.position().add(0, 2.4, 0), 160, new Prop.Brain() {
			@Override
			public void tick(Prop card) {
				card.setPos(p.position().add(0, p.getBbHeight() + 0.35, 0));
				if (!reverse.containsKey(p.getUUID())) card.discard();
			}
		});
		card.size(0.9F).motion(Prop.SPIN);
		kit.sound(p.position(), SoundEvents.BOOK_PAGE_TURN, 1.4F, 0.8F);
		kit.sound(p.position(), SoundEvents.ENCHANTMENT_TABLE_USE, 0.8F, 1.6F);
		return true;
	}

	/** Uses the card up. Anything that asks has already decided to do something bad. */
	boolean reverses(LivingEntity victim, ServerPlayer by) {
		Integer until = reverse.get(victim.getUUID());
		if (until == null || until <= now()) return false;
		later(null, 8, () -> reverse.remove(victim.getUUID()));
		kit.sound(victim.position(), SoundEvents.SHIELD_BLOCK, 0.9F, 0.6F);
		kit.beam(victim.position().add(0, 1.2, 0), by.position().add(0, 1.2, 0), 0xFFD23D, 14);
		return true;
	}

	// ------------------------------------------------------------------ carried

	/** The next landing does not hurt. */
	void soft(LivingEntity e, int ticks) {
		soft.put(e.getUUID(), now() + ticks);
	}

	private int find(ServerPlayer p, String id) {
		var inventory = p.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) if (inventory.getItem(i).is(Kit.toy(id))) return i;
		return -1;
	}

	private void parachute(ServerPlayer p) {
		if (p.onGround() || p.isPassenger() || p.fallDistance < 6 || chutes.containsKey(p.getUUID()) || p.getDeltaMovement().y > -0.4) return;
		if (kit.ground(p.blockPosition(), 9) != null) return;
		int slot = find(p, "emergency_parachute");
		if (slot < 0) return;
		p.getInventory().getItem(slot).shrink(1);
		mode.match().data(p).count("toys_used", 1);
		chutes.put(p.getUUID(), now() + 160);
		kit.sound(p.position(), SoundEvents.ARMOR_EQUIP_ELYTRA, 1.4F, 0.7F);
		kit.launch(p, new Vec3(p.getDeltaMovement().x, 0.55, p.getDeltaMovement().z));
		Prop chute = kit.prop(look("emergency_parachute"), p.position().add(0, 3.4, 0), 160, new Prop.Brain() {
			@Override
			public void tick(Prop chute) {
				chute.setPos(p.position().add(0, p.getBbHeight() + 0.5, 0));
				chute.setYRot(p.getYRot());
				if (!chutes.containsKey(p.getUUID())) chute.discard();
			}

			/** Somebody shot a hole into it. */
			@Override
			public void struck(Prop chute, ServerPlayer by) {
				if (by == p) return;
				kit.sound(chute.position(), Kit.noise("block.wool.break"), 1.3F, 0.7F);
				mode.credit(p, by, "");
				chutes.remove(p.getUUID());
			}
		});
		chute.size(2.8F).width(1.8F);
	}

	private void gliding(int now) {
		for (var entry : List.copyOf(chutes.entrySet())) {
			if (!(kit.level.getEntity(entry.getKey()) instanceof ServerPlayer p) || entry.getValue() <= now || p.onGround() || p.isInWater()) {
				chutes.remove(entry.getKey());
				continue;
			}
			p.fallDistance = 0;
			if (now % 3 != 0) continue;
			Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
			Vec3 v = p.getDeltaMovement();
			kit.launch(p, new Vec3(v.x * 0.8 + look.x * 0.09, Math.max(v.y, -0.13), v.z * 0.8 + look.z * 0.09));
		}
	}

	private void rockets(ServerPlayer p, int now) {
		ItemStack feet = p.getItemBySlot(EquipmentSlot.FEET);
		boolean down = p.isShiftKeyDown();
		boolean fresh = down && !crouched.contains(p.getUUID());
		if (down) crouched.add(p.getUUID());
		else crouched.remove(p.getUUID());
		if (!feet.is(Kit.toy("rocket_boots"))) return;
		int fuel = boots.getOrDefault(p.getUUID(), 3);
		if (p.onGround() && now % 25 == 0 && fuel < 3) boots.put(p.getUUID(), fuel + 1);
		if (!fresh || p.onGround() || p.isInWater()) return;
		if (fuel <= 0) {
			kit.sound(p.position(), SoundEvents.FIRE_EXTINGUISH, 0.6F, 1.6F);
			kit.particles(ParticleTypes.SMOKE, p.position(), 6, 0.1, 0.02);
			return;
		}
		boots.put(p.getUUID(), fuel - 1);
		Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
		kit.launch(p, new Vec3(look.x * 0.45, 0.78, look.z * 0.45));
		p.fallDistance = 0;
		feet.hurtAndBreak(1, p, EquipmentSlot.FEET);
		kit.particles(ParticleTypes.FLAME, p.position(), 24, 0.12, 0.08);
		kit.particles(ParticleTypes.LARGE_SMOKE, p.position(), 8, 0.12, 0.03);
		kit.sound(p.position(), SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.9F, 0.8F);
		for (LivingEntity e : kit.foes(p, p.position().add(0, -1, 0), 1.6)) {
			kit.hurt(e, 2, p, "rocket_boots");
			e.igniteForSeconds(3);
		}
	}

	/** Second chance: one fall is forgiven, for half of what somebody carries. */
	boolean saves(ServerPlayer p) {
		int slot = find(p, "second_chance");
		if (slot < 0) return false;
		p.getInventory().getItem(slot).shrink(1);
		mode.match().data(p).count("toys_used", 1);
		for (int i = 0; i < 36; i++) if (mode.random().nextBoolean()) p.getInventory().removeItemNoUpdate(i);
		p.setHealth(p.getMaxHealth());
		p.clearFire();
		p.stopRiding();
		Vec3 up = safe(p);
		p.teleportTo(up.x, up.y, up.z);
		kit.launch(p, new Vec3(0, 0.4, 0));
		p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0));
		soft(p, 100);
		kit.particles(ParticleTypes.TOTEM_OF_UNDYING, up.add(0, 1, 0), 80, 0.5, 0.5);
		kit.sound(up, SoundEvents.TOTEM_USE, 0.8F, 1.2F);
		mode.announce("saved", mode.match().data(p).name);
		return true;
	}

	/** Above the highest ground of the nearest pillar that still stands. */
	Vec3 safe(LivingEntity e) {
		return mode.arena().pads.stream().sorted(java.util.Comparator.comparingDouble(pad -> pad.distSqr(new BlockPos(e.getBlockX(), pad.getY(), e.getBlockZ()))))
				.map(pad -> kit.ground(pad.above(8), 24)).filter(java.util.Objects::nonNull).findFirst().map(pos -> Vec3.atBottomCenterOf(pos.above()))
				.orElseGet(() -> {
					BlockPos pad = mode.arena().pads.getFirst();
					kit.level.setBlockAndUpdate(pad.below(), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
					return Vec3.atBottomCenterOf(pad);
				});
	}

	// ------------------------------------------------------------------ running

	/** Somebody who is being carried off cannot do anything else. */
	boolean busy(ServerPlayer p) {
		return held.getOrDefault(p.getUUID(), -1) > now();
	}

	boolean moved(ServerPlayer p, String how) {
		return false;
	}

	void tick(int now) {
		going.addAll(fresh);
		fresh.clear();
		for (var it = going.iterator(); it.hasNext(); ) {
			Going g = it.next();
			if (g.step.test(g.age++)) it.remove();
		}
		for (ServerPlayer p : mode.standing()) {
			if (!busy(p)) remember(p);
			parachute(p);
			rockets(p, now);
		}
		gliding(now);
		tricks(now);
		mirrors(now);
		giants(now);
		reverse.values().removeIf(until -> until <= now);
		held.values().removeIf(until -> until <= now);
	}

	float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		if (source.is(DamageTypeTags.IS_FALL) && soft.getOrDefault(p.getUUID(), -1) > now()) {
			soft.remove(p.getUUID());
			return 0;
		}
		if (grown.containsKey(p.getUUID()) && source.is(DamageTypeTags.IS_FALL)) return amount * 0.4F;
		return amount;
	}

	void dealt(ServerPlayer by, LivingEntity victim, DamageSource source) {
		// Punching a mirror hurts the fist.
		if (mirrors.containsKey(victim.getUUID()) && source.isDirect()) {
			kit.push(by, by.position().subtract(victim.position()).multiply(1, 0, 1).normalize().scale(0.9).add(0, 0.35, 0), victim instanceof ServerPlayer p ? p : null, "mirror_shield");
			kit.sound(victim.position(), SoundEvents.SHIELD_BLOCK, 1, 1.4F);
		}
	}

	void forget(ServerPlayer p) {
		past.remove(p.getUUID());
		for (Map<UUID, ?> map : List.of(mirrors, reverse, chutes, held, soft, boots)) map.remove(p.getUUID());
		if (grown.remove(p.getUUID()) != null) ungrow(p);
		if (small.remove(p.getUUID()) != null) unshrink(p);
		unstick(p);
	}

	void end() {
		going.clear();
		fresh.clear();
		made.forEach(Entity::discard);
		made.clear();
		tricks.clear();
	}

}
