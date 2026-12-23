package dev.lockout.pillars;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
	private final Map<UUID, Integer> grown = new HashMap<>();
	private final Map<UUID, Integer> small = new HashMap<>();
	private final Map<UUID, Integer> chutes = new HashMap<>();
	private final Map<UUID, Integer> held = new HashMap<>();
	private final Map<UUID, Integer> soft = new HashMap<>();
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
			case "bridge_blaster" -> bridge(p);
			case "rewind_clock" -> rewind(p);
			case "fake_floor" -> fakeFloor(p);
			case "portable_pillar" -> pillar(p);
			case "bounce_pad" -> bouncePad(p);
			case "mirror_shield" -> mirror(p);
			case "banana_peel" -> banana(p);
			case "cloud_bottle" -> cloud(p);
			case "shrink_ray" -> shrink(p);
			case "giant_mushroom" -> grow(p);
			case "glue_gun" -> glue(p);
			case "snow_globe" -> globe(p);
			case "boxing_glove" -> box(p);
			case "lucky_block" -> lucky(p);
			case "hot_potato" -> potato(p);
			case "boombox" -> boombox(p);
			case "leaf_blower" -> blow(p);
			case "pinata" -> pinata(p);
			case "trap_gift" -> gift(p);
			case "rubber_band" -> rubber(p);
			case "magic_beans" -> beans(p);
			case "rope_ladder" -> ladder(p);
			case "soap_bubble" -> bubble(p);
			case "duplicator" -> duplicate(p);
			case "rescue_net" -> net(p);
			case "smoke_bomb" -> smoke(p);
			case "pumpkin_bomb" -> pumpkin(p);
			case "lunchbox" -> lunch(p);
			case "firecracker" -> crackers(p);
			case "bee_jar" -> bees(p);
			case "ram_horn" -> ram(p);
			case "block_printer" -> printer(p);
			case "snowman" -> snowman(p);
			case "water_balloon" -> balloon(p);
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
					LivingEntity real = victim;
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
			return !open || i >= 5;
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
				for (int i = 0; i < 3; i++) kit.drop(mode.pool().loot(mode.random(), 1), at, new Vec3(mode.random().nextGaussian() * 0.15, 0.4, mode.random().nextGaussian() * 0.15));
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
				for (int i = 0; i < 8; i++) spit(at.add(0, 1 + i * 0.05, 0), Blocks.SLIME_BLOCK.defaultBlockState(), new Vec3(mode.random().nextGaussian() * 0.25, 0.5, mode.random().nextGaussian() * 0.25));
			}
			case 5 -> {
				by.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 300, 3));
				by.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 300, 0));
				kit.sound(at, SoundEvents.BEACON_POWER_SELECT, 1, 1.4F);
			}
			case 6 -> {
				FallingBlockEntity anvil = FallingBlockEntity.fall(kit.level, BlockPos.containing(by.position()).above(16), Blocks.DAMAGED_ANVIL.defaultBlockState());
				anvil.setHurtsEntities(0.6F, 9);
				anvil.disableDrop();
				kit.mark(by.position().add(0, 0.1, 0), 1, 0xFF5146, 30);
			}
			case 7 -> rise(by, BlockPos.containing(at.add(0, -1, 0)), 10);
			default -> kit.drop(mode.pool().prize(mode.random()), at, new Vec3(0, 0.4, 0));
		}
	}

	private boolean boombox(ServerPlayer p) {
		Vec3 at = spot(p, 7);
		if (at == null) return nothing(p);
		var note = List.of(SoundEvents.NOTE_BLOCK_BASEDRUM, SoundEvents.NOTE_BLOCK_SNARE);
		Prop box = kit.prop(look("boombox"), at.add(0, 0.3, 0), 20 * 6, new Prop.Brain() {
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
					kit.push(e, way.normalize().scale(0.7 - way.length() * 0.05).add(0, 0.34, 0), p, "boombox");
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
				kit.drop(mode.pool().loot(mode.random(), 0), toy.middle(), way);
				toy.bar(1 - hits / 5F);
				if (hits < 5) return;
				kit.particles(ParticleTypes.FIREWORK, toy.middle(), 60, 0.3, 0.25);
				kit.sound(toy.position(), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.4F, 1.2F);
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
				kit.drop(new ItemStack(Items.SLIME_BALL), gift.middle(), new Vec3(0, 0.3, 0));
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

	private boolean shrink(ServerPlayer p) {
		LivingEntity e = kit.target(p, 30);
		Vec3 from = p.getEyePosition().add(0, -0.25, 0);
		Vec3 to = e == null ? kit.wall(p, 30).getLocation() : e.position().add(0, e.getBbHeight() / 2, 0);
		kit.beam(from, to, 0x59F0FF, 10);
		kit.sound(p.position(), SoundEvents.BEACON_DEACTIVATE, 0.9F, 1.9F);
		if (e == null) return true;
		LivingEntity real = e;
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
			kit.push(e, way.scale(1.15).add(0, 0.4, 0), p, "boxing_glove");
			kit.sound(e.position(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.4F, 0.7F);
			kit.particles(ParticleTypes.CRIT, e.position().add(0, 1, 0), 20, 0.2, 0.4);
		});
		return true;
	}

	private boolean potato(ServerPlayer p) {
		LivingEntity e = kit.target(p, 20);
		if (e == null) return nothing(p);
		LivingEntity[] holder = {e};
		int[] passed = {0};
		Prop potato = kit.prop(look("hot_potato"), holder[0].position().add(0, 2.4, 0), 240, new Prop.Brain() {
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
			int left = 200 - t;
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
			kit.hurt(h, 3, h == p ? null : p, "hot_potato");
			kit.blast(h.position().add(0, 0.2, 0), 1.5F, p, "hot_potato", false);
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

	// ------------------------------------------------------------------ everyday helpers

	/** Unrolls downwards along the wall somebody looks at, or next to them while they fall. */
	private boolean ladder(ServerPlayer p) {
		BlockHitResult hit = kit.wall(p, 7);
		if (hit.getType() == HitResult.Type.MISS || hit.getDirection().getAxis().isVertical()) return nothing(p);
		Direction face = hit.getDirection();
		BlockPos top = hit.getBlockPos().relative(face);
		BlockState rung = Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, face);
		int length = 0;
		while (length < 12 && kit.free(top.below(length)) && kit.solid(top.below(length).relative(face.getOpposite()))) length++;
		if (length == 0) return nothing(p);
		int end = length;
		go(p, t -> {
			BlockPos pos = top.below(t);
			if (kit.place(pos, rung)) kit.sound(Vec3.atCenterOf(pos), Kit.noise("block.ladder.place"), 0.8F, 0.9F + t * 0.03F);
			return t >= end - 1;
		});
		return true;
	}

	/** A bubble carries its owner up for a moment and sets them down gently. */
	private boolean bubble(ServerPlayer p) {
		p.fallDistance = 0;
		kit.sound(p.position(), SoundEvents.BUBBLE_COLUMN_UPWARDS_INSIDE, 1, 1.4F);
		go(p, t -> {
			boolean over = t >= 45 || !p.isAlive() || p.isSpectator() || t > 6 && p.isShiftKeyDown();
			if (over) {
				kit.particles(ParticleTypes.BUBBLE_POP, p.position().add(0, 1, 0), 40, 0.6, 0.05);
				kit.sound(p.position(), Kit.noise("block.bubble_column.bubble_pop"), 1.4F, 0.9F);
				p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40, 0, false, false));
				return true;
			}
			p.fallDistance = 0;
			if (t % 2 == 0) kit.launch(p, new Vec3(p.getDeltaMovement().x * 0.8, Math.min(0.2, 0.04 + t * 0.01), p.getDeltaMovement().z * 0.8));
			for (int i = 0; i < 6; i++) {
				double a = i * Math.PI / 3 + t * 0.2, h = Math.sin(t * 0.3 + i);
				kit.particles(ParticleTypes.BUBBLE_POP, p.position().add(Math.cos(a) * 1.1, 1 + h, Math.sin(a) * 1.1), 1, 0, 0);
			}
			return false;
		});
		return true;
	}

	/** One more of whatever is in the other hand. */
	private boolean duplicate(ServerPlayer p) {
		InteractionHand other = Toy.of(p.getMainHandItem()) != null && Toy.of(p.getMainHandItem()).id().equals("duplicator") ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
		return twin(p, p.getItemInHand(other));
	}

	/** Shared with the ability of the same kind. Things of this mode cannot be copied. */
	boolean twin(ServerPlayer p, ItemStack of) {
		if (of.isEmpty() || Toy.of(of) != null) {
			kit.tell(p, "nothing_to_copy");
			kit.sound(p.position(), SoundEvents.DISPENSER_FAIL, 0.6F, 1.2F);
			return false;
		}
		kit.particles(ParticleTypes.ENCHANT, p.position().add(0, 1.6, 0), 40, 0.4, 0.6);
		kit.sound(p.position(), SoundEvents.UI_LOOM_TAKE_RESULT, 1.3F, 1.2F);
		mode.give(p, of.copyWithCount(1), false);
		return true;
	}

	/** Hangs below the feet and catches whoever comes down, friend or not. */
	private boolean net(ServerPlayer p) {
		int depth = p.onGround() ? 7 : 5;
		Vec3 ahead = p.onGround() ? p.getLookAngle().multiply(1, 0, 1).normalize().scale(3.5) : p.getDeltaMovement().multiply(5, 0, 5);
		BlockPos middle = BlockPos.containing(p.position().add(ahead)).below(depth);
		int count = 0;
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-2, 0, -2), middle.offset(2, 0, 2))) {
			boolean corner = Math.abs(pos.getX() - middle.getX()) == 2 && Math.abs(pos.getZ() - middle.getZ()) == 2;
			boolean edge = Math.abs(pos.getX() - middle.getX()) == 2 || Math.abs(pos.getZ() - middle.getZ()) == 2;
			if (kit.lend(pos.immutable(), (corner || edge ? Blocks.OAK_PLANKS : Blocks.SLIME_BLOCK).defaultBlockState(), 20 * 40)) count++;
		}
		if (count == 0) return nothing(p);
		soft(p, 80);
		kit.sound(Vec3.atCenterOf(middle), Kit.noise("block.wool.place"), 1.2F, 0.7F);
		kit.sound(p.position(), SoundEvents.LEAD_TIED, 1, 0.8F);
		return true;
	}

	private boolean smoke(ServerPlayer p) {
		kit.throwing(p, look("smoke_bomb"), 1, 0.05, new Prop.Brain() {
			@Override
			public void land(Prop shot, BlockHitResult block, LivingEntity victim) {
				Vec3 at = shot.position().add(0, 0.8, 0);
				shot.discard();
				kit.sound(at, SoundEvents.FIRE_EXTINGUISH, 1.2F, 0.6F);
				go(p, t -> {
					if (t % 3 == 0) kit.particles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at, 14, 1.5, 0.004);
					if (t % 10 == 0) for (LivingEntity e : kit.living(at, 3.6)) {
						if (e == p || !kit.foe(p, e)) e.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30, 0, false, false));
						else e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false));
					}
					return t > 120;
				});
			}
		});
		kit.sound(p.position(), SoundEvents.SNOWBALL_THROW, 0.8F, 0.6F);
		return true;
	}

	/** Harmless, but it is hard to aim with a pumpkin on. */
	private boolean pumpkin(ServerPlayer p) {
		kit.throwing(p, look("pumpkin_bomb"), 1.3, 0.04, new Prop.Brain() {
			@Override
			public void land(Prop shot, BlockHitResult block, LivingEntity victim) {
				Vec3 at = shot.position();
				shot.discard();
				kit.crumbs(Blocks.PUMPKIN.defaultBlockState(), at, 40, 0.4);
				kit.sound(at, SoundEvents.PUMPKIN_CARVE, 1.2F, 0.8F);
				LivingEntity e = victim != null ? victim : kit.foes(p, at, 1.8).stream().findFirst().orElse(null);
				if (e == null || !kit.foe(p, e)) return;
				ItemStack hat = e.getItemBySlot(EquipmentSlot.HEAD);
				if (hat.is(Items.CARVED_PUMPKIN)) return;
				ItemStack before = hat.copy();
				e.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
				kit.push(e, shot.velocity.multiply(1, 0, 1).normalize().scale(0.3).add(0, 0.2, 0), p, "pumpkin_bomb");
				later(p, 160, () -> {
					// Whoever took it off already has put something else there.
					if (e.isAlive() && e.getItemBySlot(EquipmentSlot.HEAD).is(Items.CARVED_PUMPKIN)) e.setItemSlot(EquipmentSlot.HEAD, before);
					else if (e.isAlive() && e instanceof ServerPlayer other && !before.isEmpty()) other.getInventory().add(before);
				});
			}
		});
		kit.sound(p.position(), SoundEvents.EGG_THROW, 0.9F, 0.6F);
		return true;
	}

	private boolean lunch(ServerPlayer p) {
		p.heal(5);
		p.getFoodData().eat(6, 0.6F);
		p.clearFire();
		var bonus = List.of(MobEffects.SPEED, MobEffects.JUMP_BOOST, MobEffects.HASTE, MobEffects.FIRE_RESISTANCE).get(mode.random().nextInt(4));
		p.addEffect(new MobEffectInstance(bonus, 20 * 12, 0));
		kit.particles(ParticleTypes.HEART, p.position().add(0, 1.8, 0), 4, 0.3, 0);
		kit.sound(p.position(), SoundEvents.GENERIC_EAT, 1, 1);
		later(p, 8, () -> kit.sound(p.position(), SoundEvents.PLAYER_BURP, 0.8F, 1));
		return true;
	}

	/** Worn, not used: higher jumps, softer landings. */
	private void springs(ServerPlayer p, int now) {
		ItemStack feet = p.getItemBySlot(EquipmentSlot.FEET);
		boolean on = feet.is(Kit.toy("spring_boots"));
		modify(p, Attributes.JUMP_STRENGTH, "springs", on ? 0.45 : 0, Operation.ADD_MULTIPLIED_TOTAL);
		modify(p, Attributes.SAFE_FALL_DISTANCE, "springs", on ? 7 : 0, Operation.ADD_VALUE);
		if (!on || p.onGround() || p.getDeltaMovement().y < 0.45 || p.fallDistance > 0 || now % 4 != 0) return;
		feet.hurtAndBreak(1, p, EquipmentSlot.FEET);
		kit.sound(p.position(), SoundEvents.SLIME_JUMP_SMALL, 0.7F, 1.5F);
	}

	/** A string of small bangs. None of them hurts, but nobody keeps their feet still. */
	private boolean crackers(ServerPlayer p) {
		kit.throwing(p, look("firecracker"), 1, 0.05, new Prop.Brain() {
			@Override
			public void land(Prop shot, BlockHitResult block, LivingEntity victim) {
				Vec3 at = shot.position();
				shot.discard();
				go(p, t -> {
					if (t % 7 != 0) return false;
					Vec3 pop = at.add(mode.random().nextGaussian() * 0.7, 0.2, mode.random().nextGaussian() * 0.7);
					kit.particles(ParticleTypes.FIREWORK, pop, 14, 0.1, 0.12);
					kit.sound(pop, SoundEvents.FIREWORK_ROCKET_BLAST, 1, 1.1F + mode.random().nextFloat() * 0.5F);
					for (LivingEntity e : kit.living(pop.add(0, 0.6, 0), 2)) {
						if (e != p && !kit.foe(p, e)) continue;
						kit.push(e, e.position().subtract(pop).multiply(1, 0, 1).normalize().scale(0.34).add(0, 0.26, 0), e == p ? null : p, "firecracker");
					}
					return t >= 35;
				});
			}
		});
		kit.sound(p.position(), SoundEvents.TNT_PRIMED, 0.8F, 1.6F);
		return true;
	}

	/** Three bees with a clear idea of who shook the jar. */
	private boolean bees(ServerPlayer p) {
		kit.throwing(p, look("bee_jar"), 1.1, 0.04, new Prop.Brain() {
			@Override
			public void land(Prop shot, BlockHitResult block, LivingEntity victim) {
				Vec3 at = shot.position().add(0, 0.6, 0);
				shot.discard();
				kit.sound(at, Kit.noise("block.glass.break"), 1, 1.2F);
				LivingEntity prey = victim != null && kit.foe(p, victim) ? victim : kit.foes(p, at, 12).stream().min(java.util.Comparator.comparingDouble(e -> e.position().distanceToSqr(at))).orElse(null);
				for (int i = 0; i < 3; i++) {
					net.minecraft.world.entity.animal.bee.Bee bee = EntityTypes.BEE.create(kit.level, EntitySpawnReason.EVENT);
					if (bee == null) continue;
					bee.snapTo(at.x + i * 0.4 - 0.4, at.y, at.z, i * 120, 0);
					kit.level.addFreshEntity(bee);
					made.add(bee);
					if (prey != null) {
						bee.setTimeToRemainAngry(20 * 14);
						bee.setTarget(prey);
						mode.credit(prey, p, "bee_jar");
					}
					later(null, 20 * 14, () -> {
						kit.particles(ParticleTypes.POOF, bee.position(), 6, 0.1, 0.02);
						bee.discard();
					});
				}
			}
		});
		kit.sound(p.position(), SoundEvents.BEE_LOOP_AGGRESSIVE, 0.8F, 1);
		return true;
	}

	/** A goat runs straight ahead, over air if it has to. It does not steer. */
	private boolean ram(ServerPlayer p) {
		var goat = EntityTypes.GOAT.create(kit.level, EntitySpawnReason.EVENT);
		if (goat == null) return false;
		Vec3 way = p.getLookAngle().multiply(1, 0, 1).normalize();
		Vec3 from = p.position().add(way.scale(1.4));
		goat.snapTo(from.x, from.y, from.z, p.getYRot(), 0);
		goat.setNoAi(true);
		goat.setNoGravity(true);
		kit.level.addFreshEntity(goat);
		made.add(goat);
		kit.sound(from, SoundEvents.GOAT_PREPARE_RAM, 1.3F, 1);
		go(p, t -> {
			if (t < 12) return false;
			Vec3 to = goat.position().add(way.scale(0.62));
			boolean blocked = kit.solid(BlockPos.containing(to.add(way.scale(0.5)).add(0, 0.6, 0)));
			if (!blocked) goat.setPos(to);
			goat.setYBodyRot(goat.getYRot());
			goat.setYHeadRot(goat.getYRot());
			if (t % 4 == 0) {
				kit.sound(to, SoundEvents.GOAT_STEP, 1, 1);
				kit.particles(ParticleTypes.CLOUD, to, 3, 0.2, 0.02);
			}
			boolean hit = false;
			for (LivingEntity e : kit.foes(p, to.add(0, 0.7, 0), 1.6)) {
				if (e == goat) continue;
				kit.hurt(e, 2, p, "ram_horn");
				kit.push(e, way.scale(0.95).add(0, 0.38, 0), p, "ram_horn");
				hit = true;
			}
			if (!hit && !blocked && t < 44) return false;
			kit.sound(to, SoundEvents.GOAT_RAM_IMPACT, 1.4F, 1);
			kit.particles(ParticleTypes.POOF, to.add(0, 0.7, 0), 20, 0.4, 0.05);
			goat.discard();
			return true;
		});
		return true;
	}

	/** Spits out ten building blocks, one at a time. For whoever stands next to it. */
	private boolean printer(ServerPlayer p) {
		Vec3 at = spot(p, 7);
		if (at == null) return nothing(p);
		List<Item> paper = List.of(Items.OAK_PLANKS, Items.COBBLESTONE, Items.BRICKS, Items.STONE_BRICKS, Kit.block("white_wool").getBlock().asItem(), Items.SANDSTONE);
		Prop printer = kit.prop(look("block_printer"), at.add(0, 0.3, 0), 20 * 41, new Prop.Brain() {
			int hits;

			@Override
			public void tick(Prop printer) {
				if (printer.age % 80 == 60) kit.sound(printer.position(), SoundEvents.PISTON_CONTRACT, 0.6F, 1.6F);
				if (printer.age % 80 != 79) return;
				kit.drop(new ItemStack(paper.get(mode.random().nextInt(paper.size()))), printer.middle().add(0, 0.6, 0), new Vec3(0, 0.22, 0));
				kit.particles(ParticleTypes.CRIT, printer.middle().add(0, 0.6, 0), 8, 0.2, 0.1);
				kit.sound(printer.position(), SoundEvents.CRAFTER_CRAFT, 1, 1.2F);
				printer.bar(1 - printer.age / (20 * 40F));
			}

			@Override
			public void struck(Prop printer, ServerPlayer by) {
				kit.sound(printer.position(), SoundEvents.ANVIL_LAND, 0.5F, 1.8F);
				if (!kit.foe(p, by) || ++hits < 4) return;
				kit.particles(ParticleTypes.LARGE_SMOKE, printer.middle(), 20, 0.2, 0.05);
				printer.discard();
			}
		});
		printer.width(0.9F).size(1.3F).setYRot(p.getYRot() + 180);
		kit.sound(at, SoundEvents.COPPER_BULB_TURN_ON, 1.2F, 1);
		return true;
	}

	/** Stands there and throws snowballs at everybody else. */
	private boolean snowman(ServerPlayer p) {
		Vec3 at = spot(p, 7);
		if (at == null) return nothing(p);
		Prop man = kit.prop(look("snowman"), at.add(0, 0.3, 0), 20 * 20, new Prop.Brain() {
			int hits;

			@Override
			public void tick(Prop man) {
				LivingEntity e = kit.rivals(p, 60).stream().filter(x -> x.distanceTo(man) < 24).findFirst().orElse(null);
				if (e == null) return;
				Vec3 way = e.getEyePosition().subtract(man.middle());
				man.face(way);
				if (man.age % 30 != 29) return;
				var ball = new net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball(kit.level, p, new ItemStack(Items.SNOWBALL));
				ball.setPos(man.middle().add(0, 0.7, 0));
				ball.shoot(way.x, way.y + way.horizontalDistance() * 0.12, way.z, 1.4F, 3);
				kit.level.addFreshEntity(ball);
				kit.sound(man.position(), SoundEvents.SNOW_GOLEM_SHOOT, 1, 1);
			}

			@Override
			public void struck(Prop man, ServerPlayer by) {
				kit.crumbs(Blocks.SNOW_BLOCK.defaultBlockState(), man.middle(), 20, 0.3);
				kit.sound(man.position(), SoundEvents.SNOW_GOLEM_HURT, 1, 1);
				if (++hits >= 3) man.discard();
			}

			@Override
			public void over(Prop man) {
				kit.sound(man.position(), SoundEvents.SNOW_GOLEM_DEATH, 1, 1);
				kit.particles(ParticleTypes.SPLASH, man.middle(), 30, 0.3, 0.1);
			}
		});
		man.width(0.9F).size(1.6F);
		kit.sound(at, Kit.noise("block.snow.place"), 1.2F, 0.8F);
		return true;
	}

	/** Bursts into a puddle. Good against fire and lava, and for landing in it. */
	private boolean balloon(ServerPlayer p) {
		kit.throwing(p, look("water_balloon"), p.getXRot() > 50 ? 2.6 : 1.2, 0.04, new Prop.Brain() {
			@Override
			public void land(Prop shot, BlockHitResult block, LivingEntity victim) {
				Vec3 at = shot.position();
				BlockPos pos = block == null ? BlockPos.containing(at) : block.getBlockPos().relative(block.getDirection());
				shot.discard();
				kit.sound(at, SoundEvents.PLAYER_SPLASH, 1.2F, 1.3F);
				kit.particles(ParticleTypes.SPLASH, at, 60, 0.7, 0.2);
				for (LivingEntity e : kit.living(at, 2.6)) {
					e.clearFire();
					if (e != p && kit.foe(p, e)) kit.push(e, e.position().subtract(at).multiply(1, 0, 1).normalize().scale(0.45).add(0, 0.25, 0), p, "water_balloon");
				}
				for (BlockPos near : BlockPos.betweenClosed(pos.offset(-2, -2, -2), pos.offset(2, 2, 2))) if (kit.level.getBlockState(near).is(Blocks.LAVA)) kit.level.setBlockAndUpdate(near, Blocks.OBSIDIAN.defaultBlockState());
				for (BlockPos wet : List.of(pos, pos.north(), pos.south(), pos.east(), pos.west())) kit.lend(wet, Blocks.WATER.defaultBlockState(), 50);
			}
		});
		kit.sound(p.position(), SoundEvents.SLIME_SQUISH_SMALL, 1, 1.4F);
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
			springs(p, now);
		}
		gliding(now);
		tricks(now);
		mirrors(now);
		giants(now);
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
		for (Map<UUID, ?> map : List.of(mirrors, chutes, held, soft)) map.remove(p.getUUID());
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
