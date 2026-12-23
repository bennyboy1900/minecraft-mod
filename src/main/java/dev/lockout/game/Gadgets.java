package dev.lockout.game;

import com.mojang.serialization.Codec;
import dev.lockout.Lockout;
import dev.lockout.events.Run;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Items that only exist in the auction. The items are dumb; what they do lives here, one instance per match. */
public final class Gadgets {
	/** Ores and stone a growing pickaxe has eaten so far. */
	private static final DataComponentType<Integer> GROWTH = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Lockout.id("growth"),
			DataComponentType.<Integer>builder().persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT).build());
	private static final int[] STAGES = {35, 110, 250};
	private static final List<Item> FORMS = List.of(Items.STONE_PICKAXE, Items.IRON_PICKAXE, Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE);

	public static final Item STORM_STAFF = register("storm_staff", new Item.Properties().durability(12));
	public static final Item BUBBLE_WAND = register("bubble_wand", new Item.Properties().durability(24));
	public static final Item BEE_BLASTER = register("bee_blaster", new Item.Properties().durability(16));
	public static final Item WIND_CANNON = register("wind_cannon", new Item.Properties().durability(80));
	public static final Item LUCKY_DICE = register("lucky_dice", new Item.Properties().stacksTo(3));
	public static final Item POCKET_HOUSE = register("pocket_house", new Item.Properties().stacksTo(1));

	private record Strike(ServerLevel level, ServerPlayer by, Vec3 at, int when) {
	}

	private record Bubble(LivingEntity inside, int until) {
	}

	private record Swarm(Bee bee, LivingEntity prey, int until) {
	}

	private record Roll(ServerPlayer player, int number, int when) {
	}

	/** Blocks of a house in the order they are placed. */
	private record Site(ServerLevel level, ServerPlayer owner, List<Map.Entry<BlockPos, BlockState>> plan, int start) {
	}

	private final Match match;
	private final List<Strike> strikes = new ArrayList<>();
	private final List<Bubble> bubbles = new ArrayList<>();
	private final List<Swarm> bees = new ArrayList<>();
	private final List<Roll> rolls = new ArrayList<>();
	private final List<Site> sites = new ArrayList<>();
	/** Who was thrown by an own shot and may land once for free, and since when. */
	private final Map<UUID, Integer> soft = new HashMap<>();

	Gadgets(Match match) {
		this.match = match;
	}

	public static void init() {
	}

	private static Item register(String name, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Lockout.id(name));
		properties.setId(key).rarity(Rarity.EPIC).fireResistant()
				.component(DataComponents.LORE, new ItemLore(List.of(Component.translatable("item.lockout." + name + ".hint").withStyle(s -> s.withColor(0xC9C5BA).withItalic(false)))));
		return Registry.register(BuiltInRegistries.ITEM, key, new Item(properties) {
			@Override
			public InteractionResult use(Level level, Player player, InteractionHand hand) {
				if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
				return Hooks.ask(p, m -> m instanceof LockoutMode mode && mode.gadgets().use(p, p.getItemInHand(hand), hand), false) ? InteractionResult.SUCCESS : InteractionResult.FAIL;
			}
		});
	}

	private boolean use(ServerPlayer player, ItemStack stack, InteractionHand hand) {
		int wait;
		if (stack.is(STORM_STAFF)) wait = storm(player) ? 30 : 0;
		else if (stack.is(BUBBLE_WAND)) wait = bubble(player) ? 24 : 0;
		else if (stack.is(BEE_BLASTER)) wait = swarm(player) ? 40 : 0;
		else if (stack.is(WIND_CANNON)) wait = gust(player) ? 30 : 0;
		else if (stack.is(LUCKY_DICE)) wait = roll(player) ? 60 : 0;
		else if (stack.is(POCKET_HOUSE)) wait = build(player) ? 20 : 0;
		else return false;
		if (wait == 0) return false;
		player.getCooldowns().addCooldown(stack, wait);
		if (stack.isDamageableItem()) stack.hurtAndBreak(1, player, hand);
		else stack.shrink(1);
		return true;
	}

	// ------------------------------------------------------------------ storm staff

	private boolean storm(ServerPlayer player) {
		LivingEntity mob = Powers.target(player, 48, e -> !(e instanceof ServerPlayer p) || match.data(p).team != match.data(player).team);
		Vec3 at;
		if (mob != null) {
			at = mob.position();
		} else {
			Vec3 eye = player.getEyePosition();
			BlockHitResult hit = player.level().clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(48)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
			if (hit.getType() == HitResult.Type.MISS) {
				match.deny(player, "lockout.error.no_target");
				return false;
			}
			at = hit.getDirection() == Direction.DOWN ? hit.getLocation().add(0, -1, 0) : hit.getLocation();
		}
		strikes.add(new Strike(player.level(), player, at, match.runningTicks() + 18));
		CompoundTag tag = Powers.put(Powers.tag("storm"), "at", at);
		tag.putInt("ticks", 18);
		Powers.show(match, player.level(), tag);
		Powers.sound(player.level(), player.position(), SoundEvents.TRIDENT_RIPTIDE_1.value(), 0.6F, 1.6F);
		Powers.sound(player.level(), at, SoundEvents.CREEPER_PRIMED, 1, 1.7F);
		return true;
	}

	private void strike(Strike s) {
		LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(s.level, EntitySpawnReason.TRIGGERED);
		if (bolt == null) return;
		bolt.snapTo(s.at.x, s.at.y, s.at.z);
		bolt.setCause(s.by);
		s.level.addFreshEntity(bolt);
		for (LivingEntity victim : s.level.getEntitiesOfClass(LivingEntity.class, net.minecraft.world.phys.AABB.ofSize(s.at, 6, 6, 6), Powers::ordinary)) {
			victim.hurtServer(s.level, s.level.damageSources().indirectMagic(s.by, s.by), 9);
		}
	}

	// ------------------------------------------------------------------ bubble wand

	private boolean bubble(ServerPlayer player) {
		LivingEntity inside = player.isShiftKeyDown() ? player : Powers.target(player, 24, e -> Powers.ordinary(e) && bubbles.stream().noneMatch(b -> b.inside == e));
		if (inside == null) {
			match.deny(player, "lockout.error.no_mob");
			return false;
		}
		int ticks = inside == player ? 50 : 80;
		inside.stopRiding();
		bubbles.add(new Bubble(inside, match.runningTicks() + ticks));
		if (inside == player) player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, ticks, 4, false, false));
		CompoundTag tag = Powers.put(Powers.tag("bubble"), "from", player.getEyePosition().add(player.getLookAngle().scale(0.8)).add(0, -0.25, 0));
		tag.putInt("entity", inside.getId());
		tag.putInt("ticks", ticks);
		Powers.show(match, player.level(), tag);
		Powers.sound(player.level(), player.position(), SoundEvents.BUBBLE_COLUMN_UPWARDS_INSIDE, 0.8F, 1.6F);
		return true;
	}

	private boolean floating(Bubble b) {
		LivingEntity inside = b.inside;
		ServerLevel level = (ServerLevel) inside.level();
		int left = b.until - match.runningTicks();
		if (inside.isRemoved() || !inside.isAlive()) return true;
		if (left > 0) {
			inside.fallDistance = 0;
			if (inside instanceof ServerPlayer) return false;
			double sway = Math.sin(match.runningTicks() * 0.15 + inside.getId()) * 0.04;
			inside.setDeltaMovement(sway, left > 25 ? 0.24 : 0.02, Math.cos(match.runningTicks() * 0.15 + inside.getId()) * 0.04);
			inside.needsSync = true;
			return false;
		}
		Vec3 at = inside.getBoundingBox().getCenter();
		Powers.particles(level, ParticleTypes.SPLASH, at, 40, 0.5, 0.2);
		Powers.particles(level, ParticleTypes.BUBBLE_POP, at, 25, 0.6, 0.05);
		Powers.sound(level, at, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 3, 0.8F);
		if (inside instanceof ServerPlayer player) player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0, false, false));
		return true;
	}

	// ------------------------------------------------------------------ bee blaster

	private boolean swarm(ServerPlayer player) {
		ServerLevel level = player.level();
		Vec3 look = player.getLookAngle();
		LivingEntity prey = Powers.target(player, 32, Powers::ordinary);
		if (prey == null) {
			prey = level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(14), e -> Powers.ordinary(e) && e.getType().getCategory() == MobCategory.MONSTER && player.hasLineOfSight(e))
					.stream().min(java.util.Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
		}
		if (prey == null) {
			match.deny(player, "lockout.error.no_mob");
			return false;
		}
		Vec3 muzzle = player.getEyePosition().add(look.scale(1)).add(0, -0.4, 0);
		for (int i = 0; i < 4; i++) {
			Bee bee = EntityTypes.BEE.create(level, EntitySpawnReason.TRIGGERED);
			if (bee == null) continue;
			bee.snapTo(muzzle.x, muzzle.y, muzzle.z, player.getYRot(), 0);
			bee.setDeltaMovement(look.scale(1.1).add(player.getRandom().nextGaussian() * 0.15, 0.1 + player.getRandom().nextFloat() * 0.15, player.getRandom().nextGaussian() * 0.15));
			level.addFreshEntity(bee);
			bee.addTag(Run.TAG);
			bees.add(new Swarm(bee, prey, match.runningTicks() + 200));
			anger(bee, prey);
		}
		Powers.particles(level, ParticleTypes.FALLING_HONEY, muzzle, 12, 0.25, 0);
		Powers.particles(level, ParticleTypes.POOF, muzzle, 8, 0.1, 0.05);
		Powers.sound(level, muzzle, SoundEvents.BEEHIVE_EXIT, 1.2F, 0.8F);
		Powers.sound(level, muzzle, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.7F, 0.7F);
		return true;
	}

	private static void anger(Bee bee, LivingEntity prey) {
		bee.setPersistentAngerTarget(EntityReference.of(prey));
		bee.startPersistentAngerTimer();
		bee.setTarget(prey);
	}

	private boolean humming(Swarm s) {
		if (s.bee.isRemoved()) return true;
		boolean fed = s.bee.hasStung() || !s.bee.isAlive();
		if (match.runningTicks() < s.until && s.prey.isAlive() && !fed) {
			if (s.bee.getTarget() != s.prey) anger(s.bee, s.prey);
			return false;
		}
		Powers.particles((ServerLevel) s.bee.level(), ParticleTypes.POOF, s.bee.position().add(0, 0.3, 0), 6, 0.15, 0.02);
		s.bee.discard();
		return true;
	}

	// ------------------------------------------------------------------ wind cannon

	private boolean gust(ServerPlayer player) {
		ServerLevel level = player.level();
		Vec3 look = player.getLookAngle();
		Vec3 motion = player.getKnownMovement().scale(0.5);
		Abilities.push(player, new Vec3(motion.x - look.x * 1.25, Math.max(0, motion.y) * 0.3 - look.y * 1.15 + (player.onGround() ? 0.1 : 0.05), motion.z - look.z * 1.25));
		player.fallDistance = 0;
		soft.put(player.getUUID(), match.runningTicks());
		Vec3 eye = player.getEyePosition();
		for (Entity e : level.getEntities(player, player.getBoundingBox().inflate(9), e -> !(e instanceof LivingEntity living) || living instanceof ServerPlayer || Powers.ordinary(living))) {
			Vec3 way = e.getBoundingBox().getCenter().subtract(eye);
			double far = way.length();
			if (far > 9 || far > 0.1 && way.normalize().dot(look) < 0.72 || !player.hasLineOfSight(e)) continue;
			if (e instanceof ServerPlayer mate && match.data(mate).team == match.data(player).team) continue;
			double force = 2.1 * (1 - far / 13);
			Vec3 push = look.scale(force).add(0, 0.35, 0);
			if (e instanceof ServerPlayer other) Abilities.push(other, push);
			else e.setDeltaMovement(push);
			e.needsSync = true;
		}
		CompoundTag tag = Powers.put(Powers.put(Powers.tag("gust"), "from", eye.add(look.scale(0.9)).add(0, -0.25, 0)), "way", look);
		Powers.show(match, level, tag);
		Powers.sound(level, eye, SoundEvents.WIND_CHARGE_BURST.value(), 1.4F, 0.7F);
		Powers.sound(level, eye, SoundEvents.BREEZE_SHOOT, 0.8F, 0.9F);
		return true;
	}

	float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		if (source.is(DamageTypeTags.IS_FALL) && soft.remove(player.getUUID()) != null) return 0;
		// The own lightning tickles.
		return source.is(DamageTypeTags.IS_LIGHTNING) && source.getEntity() == player ? amount * 0.2F : amount;
	}

	// ------------------------------------------------------------------ lucky dice

	private boolean roll(ServerPlayer player) {
		if (rolls.stream().anyMatch(r -> r.player == player)) return false;
		int number = 1 + player.getRandom().nextInt(6);
		rolls.add(new Roll(player, number, match.runningTicks() + 52));
		Vec3 flat = player.getLookAngle().multiply(1, 0, 1).normalize();
		CompoundTag tag = Powers.put(Powers.put(Powers.tag("dice"), "from", player.getEyePosition().add(0, -0.3, 0)), "way", flat.lengthSqr() < 0.5 ? new Vec3(0, 0, 1) : flat);
		Vec3 over = player.position().add((flat.lengthSqr() < 0.5 ? new Vec3(0, 0, 1) : flat).scale(3)).add(0, 1.5, 0);
		BlockHitResult ground = player.level().clip(new ClipContext(over, over.add(0, -8, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
		Powers.put(tag, "to", ground.getType() == HitResult.Type.MISS ? over : ground.getLocation());
		tag.putInt("number", number);
		tag.putInt("ticks", 52);
		Powers.show(match, player.level(), tag);
		Powers.sound(player.level(), player.position(), SoundEvents.SNOWBALL_THROW, 0.8F, 0.7F);
		return true;
	}

	private void outcome(Roll r) {
		ServerPlayer player = r.player;
		if (player.isRemoved() || !player.isAlive()) return;
		ServerLevel level = player.level();
		switch (r.number) {
			case 1 -> {
				for (int i = 0; i < 3; i++) {
					double angle = i * Math.PI * 2 / 3;
					PrimedTnt tnt = new PrimedTnt(level, player.getX() + Math.cos(angle), player.getY() + 6, player.getZ() + Math.sin(angle), null);
					tnt.setFuse(65);
					level.addFreshEntity(tnt);
				}
				Powers.sound(level, player.position(), SoundEvents.TNT_PRIMED, 1.5F, 1);
			}
			case 2 -> {
				for (int i = 0; i < 9; i++) {
					Chicken chicken = EntityTypes.CHICKEN.create(level, EntitySpawnReason.TRIGGERED);
					if (chicken == null) continue;
					chicken.snapTo(player.getX() + player.getRandom().nextGaussian() * 2.5, player.getY() + 6 + i * 0.7, player.getZ() + player.getRandom().nextGaussian() * 2.5, i * 40, 0);
					if (level.noCollision(chicken)) level.addFreshEntity(chicken);
				}
				Powers.sound(level, player.position(), SoundEvents.CHICKEN_EGG, 2, 0.8F);
			}
			case 3 -> {
				player.getFoodData().eat(20, 1);
				player.heal(20);
				Powers.particles(level, ParticleTypes.HEART, player.position().add(0, 1.5, 0), 12, 0.5, 0);
				Powers.sound(level, player.position(), SoundEvents.PLAYER_BURP, 1, 0.8F);
			}
			case 4 -> gift(player, new ItemStack(Items.IRON_INGOT, 10));
			case 5 -> {
				player.addEffect(new MobEffectInstance(MobEffects.SPEED, 20 * 120, 1));
				player.addEffect(new MobEffectInstance(MobEffects.HASTE, 20 * 120, 1));
				player.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 20 * 120, 1));
				Powers.sound(level, player.position(), SoundEvents.BEACON_POWER_SELECT, 1, 1.4F);
			}
			default -> {
				gift(player, new ItemStack(Items.DIAMOND, 5));
				gift(player, new ItemStack(Items.GOLDEN_APPLE, 2));
				Powers.particles(level, ParticleTypes.TOTEM_OF_UNDYING, player.position().add(0, 1.2, 0), 80, 0.5, 0.4);
				Powers.sound(level, player.position(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 0.8F, 1.1F);
			}
		}
		player.sendOverlayMessage(Component.translatable("lockout.dice." + r.number).withColor(r.number == 1 ? 0xFF6B5E : r.number == 6 ? 0xFFC83D : 0xFFF3DC));
	}

	private void gift(ServerPlayer player, ItemStack stack) {
		stack.set(Marks.AUCTIONED, true);
		if (!player.getInventory().add(stack)) player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
		Powers.sound(player.level(), player.position(), SoundEvents.PLAYER_LEVELUP, 0.6F, 1.4F);
	}

	// ------------------------------------------------------------------ pocket house

	/** Rows from the back wall to the door, seen from above. One letter is one block, see {@link #part}. */
	private static final String[][] HOUSE = {
			{"CCCCCCC", "CPPPPPC", "CPPPPPC", "CPPPPPC", "CPPPPPC", "CCCCCCC", "...S..."},
			{"LWWWWWL", "WBb.KTW", "W.....W", "W.....W", "WF....W", "LWWDWWL", "......."},
			{"LWGGGWL", "W.....W", "G.....G", "G.....G", "Wq....W", "LWWdWWL", ".t...t."},
			{"LWWWWWL", "W.....W", "W.....W", "W..n..W", "W.....W", "LWWWWWL", "......."},
			{"^^^^^^^", "XXXXXXX", ".......", ".......", "XXXXXXX", "vvvvvvv", "......."},
			{".......", "^^^^^^^", "X.....X", "X.....X", "vvvvvvv", ".......", "......."},
			{".......", ".......", "^^^^^^^", "vvvvvvv", ".......", ".......", "......."},
	};

	private boolean build(ServerPlayer player) {
		BlockHitResult hit = ((ServerLevel) player.level()).clip(new ClipContext(player.getEyePosition(), player.getEyePosition().add(player.getLookAngle().scale(9)),
				ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		if (hit.getType() == HitResult.Type.MISS || hit.getDirection() != Direction.UP) {
			match.deny(player, "lockout.error.aim_at_ground");
			return false;
		}
		ServerLevel level = player.level();
		// The door looks at the player, and the house begins behind the block that was aimed at.
		Direction back = player.getDirection();
		Direction right = back.getClockWise();
		BlockPos door = hit.getBlockPos();
		List<Map.Entry<BlockPos, BlockState>> plan = new ArrayList<>();
		List<Map.Entry<BlockPos, BlockState>> details = new ArrayList<>();
		for (int y = 0; y < HOUSE.length; y++) {
			for (int row = 0; row < 7; row++) {
				for (int x = 0; x < 7; x++) {
					char c = HOUSE[y][row].charAt(x);
					boolean outside = row == 6;
					BlockPos pos = door.above(y).relative(back, 6 - row).relative(right, x - 3);
					BlockState now = level.getBlockState(pos);
					if (outside && c == '.') continue;
					if (now.hasBlockEntity() || now.getDestroySpeed(level, pos) < 0 || !level.getWorldBorder().isWithinBounds(pos) || !level.isInWorldBounds(pos)
							|| match.temp.contains(level, pos)) {
						match.deny(player, "lockout.error.no_building_site");
						return false;
					}
					BlockState part = part(c, back, x);
					boolean hangs = "BbDdntqKT".indexOf(c) >= 0;
					// Inside is cleared, but a roof does not cut into a tree that merely stands next to it.
					if (c == '.' && (now.isAir() || y >= 4 && !(row > 0 && row < 6))) continue;
					(hangs ? details : plan).add(Map.entry(pos, part));
				}
			}
		}
		// On a slope the foundation reaches down to the ground.
		for (int row = 0; row < 6; row++) {
			for (int x = 0; x < 7; x++) {
				for (int down = 1; down <= 5; down++) {
					BlockPos pos = door.below(down).relative(back, 6 - row).relative(right, x - 3);
					if (!level.getBlockState(pos).canBeReplaced()) break;
					plan.addFirst(Map.entry(pos, Blocks.COBBLESTONE.defaultBlockState()));
				}
			}
		}
		plan.addAll(details);
		sites.add(new Site(level, player, plan, match.runningTicks()));
		CompoundTag tag = Powers.tag("house");
		tag.putLongArray("at", plan.stream().mapToLong(e -> e.getKey().asLong()).toArray());
		tag.putIntArray("blocks", plan.stream().mapToInt(e -> Block.getId(e.getValue())).toArray());
		tag.putInt("speed", SPEED);
		tag.putInt("lead", LEAD);
		Powers.show(match, level, tag);
		Powers.sound(level, Vec3.atCenterOf(door), SoundEvents.VILLAGER_WORK_MASON, 1.5F, 0.8F);
		return true;
	}

	/** Blocks per tick, and how long each one falls into place. */
	private static final int SPEED = 5;
	private static final int LEAD = 9;

	private static BlockState part(char c, Direction back, int x) {
		Direction front = back.getOpposite();
		return switch (c) {
			case 'C' -> Blocks.STONE_BRICKS.defaultBlockState();
			case 'P' -> Blocks.SPRUCE_PLANKS.defaultBlockState();
			case 'S' -> facing(Blocks.STONE_BRICK_STAIRS, back);
			case 'L' -> Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState();
			case 'W' -> Blocks.OAK_PLANKS.defaultBlockState();
			case 'X' -> Blocks.OAK_PLANKS.defaultBlockState();
			case 'G' -> pane(back, x == 0 || x == 6);
			case 'B' -> bed(back, true);
			case 'b' -> bed(back, false);
			case 'K' -> facing(Blocks.CHEST, front);
			case 'T' -> Blocks.CRAFTING_TABLE.defaultBlockState();
			case 'F' -> facing(Blocks.FURNACE, back.getClockWise());
			case 'q' -> Blocks.POTTED_POPPY.defaultBlockState();
			case 'n' -> Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, false);
			case 't' -> facing(Blocks.WALL_TORCH, front);
			case 'D' -> facing(Blocks.SPRUCE_DOOR, back);
			case 'd' -> facing(Blocks.SPRUCE_DOOR, back).setValue(net.minecraft.world.level.block.DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
			case '^' -> facing(Blocks.DARK_OAK_STAIRS, front);
			case 'v' -> facing(Blocks.DARK_OAK_STAIRS, back);
			default -> Blocks.AIR.defaultBlockState();
		};
	}

	private static BlockState facing(Block block, Direction way) {
		return block.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, way);
	}

	/** The bed lies along the back wall, its head in the corner. */
	private static BlockState bed(Direction back, boolean head) {
		return facing(BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace("red_bed")), back.getCounterClockWise())
				.setValue(net.minecraft.world.level.block.BedBlock.PART, head ? net.minecraft.world.level.block.state.properties.BedPart.HEAD : net.minecraft.world.level.block.state.properties.BedPart.FOOT);
	}

	private static BlockState pane(Direction back, boolean side) {
		boolean alongZ = back.getAxis() == Direction.Axis.Z == side;
		return Blocks.GLASS_PANE.defaultBlockState().setValue(net.minecraft.world.level.block.CrossCollisionBlock.NORTH, alongZ).setValue(net.minecraft.world.level.block.CrossCollisionBlock.SOUTH, alongZ)
				.setValue(net.minecraft.world.level.block.CrossCollisionBlock.EAST, !alongZ).setValue(net.minecraft.world.level.block.CrossCollisionBlock.WEST, !alongZ);
	}

	private boolean building(Site site) {
		int step = match.runningTicks() - site.start - LEAD;
		for (int i = Math.max(0, step * SPEED); i < Math.min(site.plan.size(), (step + 1) * SPEED) && step >= 0; i++) {
			BlockPos pos = site.plan.get(i).getKey();
			BlockState state = site.plan.get(i).getValue();
			boolean two = state.getBlock() instanceof net.minecraft.world.level.block.BedBlock || state.getBlock() instanceof net.minecraft.world.level.block.DoorBlock;
			site.level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | (two || state.is(Blocks.WALL_TORCH) ? Block.UPDATE_KNOWN_SHAPE : Block.UPDATE_NEIGHBORS));
			// Whoever takes the house apart gets auction blocks, which finish no task.
			if (!state.isAir()) match.markedBlocks.add(GlobalPos.of(site.level.dimension(), pos));
			if (state.is(Blocks.CHEST) && site.level.getBlockEntity(pos) instanceof Container chest) {
				int slot = 10;
				for (ItemStack stack : List.of(new ItemStack(Items.BREAD, 8), new ItemStack(Items.TORCH, 16), new ItemStack(Items.COAL, 8), new ItemStack(Items.COOKIE, 12))) {
					stack.set(Marks.AUCTIONED, true);
					chest.setItem(slot, stack);
					slot += 2;
				}
			}
			if (i % 3 == 0 && !state.isAir()) Powers.sound(site.level, Vec3.atCenterOf(pos), Powers.named(state.is(Blocks.STONE_BRICKS) || state.is(Blocks.COBBLESTONE) ? "block.stone.place" : "block.wood.place"), 0.8F, 0.8F + 0.5F * i / site.plan.size());
			// Nobody is walled in.
			for (ServerPlayer p : match.playing()) {
				if (p.level() == site.level && !state.isAir() && !state.getCollisionShape(site.level, pos).isEmpty() && p.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(pos))) p.teleportTo(p.getX(), pos.getY() + 1.01, p.getZ());
			}
		}
		if (step * SPEED < site.plan.size()) return false;
		Vec3 door = Vec3.atCenterOf(site.plan.getLast().getKey());
		Powers.particles(site.level, ParticleTypes.HAPPY_VILLAGER, door, 40, 3, 0);
		Powers.sound(site.level, door, SoundEvents.PLAYER_LEVELUP, 0.7F, 1.2F);
		return true;
	}

	// ------------------------------------------------------------------ growing pickaxe

	static ItemStack growing(HolderLookup.Provider registries, int stage) {
		ItemStack stack = new ItemStack(FORMS.get(stage));
		stack.set(GROWTH, stage == 0 ? 0 : STAGES[stage - 1]);
		stack.set(DataComponents.CUSTOM_NAME, Component.translatable("item.lockout.growing_pickaxe", "I".repeat(stage + 1).replace("IIII", "IV")).withStyle(s -> s.withColor(0x9BEF4C).withItalic(false)));
		var enchantments = registries.lookupOrThrow(Registries.ENCHANTMENT);
		enchantments.get(ResourceKey.create(Registries.ENCHANTMENT, Identifier.withDefaultNamespace("efficiency"))).ifPresent(e -> stack.enchant(e, stage + 1));
		if (stage == 3) enchantments.get(ResourceKey.create(Registries.ENCHANTMENT, Identifier.withDefaultNamespace("fortune"))).ifPresent(e -> stack.enchant(e, 2));
		return stack;
	}

	void onBlockBroken(ServerPlayer player, BlockState state) {
		ItemStack stack = player.getMainHandItem();
		Integer eaten = stack.get(GROWTH);
		if (eaten == null || new ItemStack(Items.STONE_PICKAXE).getDestroySpeed(state) <= 1) return;
		int stage = Math.max(0, FORMS.indexOf(stack.getItem()));
		if (stage >= STAGES.length) return;
		// Ores are more nourishing.
		eaten += Tracker.isOre(state) ? 4 : 1;
		stack.set(GROWTH, eaten);
		int before = stage == 0 ? 0 : STAGES[stage - 1];
		if (eaten < STAGES[stage]) {
			int done = Math.round(10F * (eaten - before) / (STAGES[stage] - before));
			player.sendOverlayMessage(Component.translatable("lockout.gadget.growing", "■".repeat(done) + "□".repeat(10 - done)).withColor(0x9BEF4C));
			return;
		}
		ItemStack next = growing(player.registryAccess(), stage + 1);
		next.set(Marks.AUCTIONED, true);
		player.setItemInHand(InteractionHand.MAIN_HAND, next);
		player.sendOverlayMessage(Component.translatable("lockout.gadget.grown").withColor(0xFFC83D));
		Vec3 at = player.getEyePosition().add(player.getLookAngle());
		Powers.particles(player.level(), ParticleTypes.TOTEM_OF_UNDYING, at, 40, 0.3, 0.3);
		Powers.sound(player.level(), at, SoundEvents.SMITHING_TABLE_USE, 1, 1);
		Powers.sound(player.level(), at, SoundEvents.PLAYER_LEVELUP, 0.8F, 0.9F + stage * 0.15F);
	}

	// ------------------------------------------------------------------ running

	void tick() {
		int now = match.runningTicks();
		strikes.removeIf(s -> {
			if (now < s.when) return false;
			strike(s);
			return true;
		});
		bubbles.removeIf(this::floating);
		bees.removeIf(this::humming);
		for (Roll r : List.copyOf(rolls)) {
			if (now < r.when) continue;
			rolls.remove(r);
			outcome(r);
		}
		sites.removeIf(this::building);
		soft.entrySet().removeIf(e -> {
			ServerPlayer player = match.server.getPlayerList().getPlayer(e.getKey());
			return player == null || now - e.getValue() > 400 || now - e.getValue() > 8 && (player.onGround() || player.isInWater());
		});
	}

	void clear() {
		bees.forEach(s -> s.bee.discard());
		bees.clear();
		bubbles.clear();
		strikes.clear();
		rolls.clear();
		sites.clear();
	}
}
