package dev.lockout.game;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/** Applies what teams paid with. Values come from the loadout, so everything survives deaths and rejoining. */
public final class Handicaps {
	/** Attribute modifiers this class may set, needed for a complete clean up. */
	private static final String PREFIX = "handicap_";
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	private static final class State {
		BlockPos block = BlockPos.ZERO;
		int onBlock;
		int still;
		double x;
		double z;
		double peak;
		int landingSlow;
		int penalty;
		final List<Chicken> chickens = new ArrayList<>();
	}

	private final Match match;
	private final Function<PlayerData, Loadout> loadouts;
	private final Map<UUID, State> states = new HashMap<>();

	Handicaps(Match match, Function<PlayerData, Loadout> loadouts) {
		this.match = match;
		this.loadouts = loadouts;
	}

	private double value(ServerPlayer player, String id) {
		return loadouts.apply(match.data(player)).handicap(id);
	}

	/** Ticks since this player's own start. */
	private int played(ServerPlayer player) {
		return match.runningTicks() - match.data(player).startsAt;
	}

	/** Whether a handicap that only lasts for the first seconds still holds. */
	public boolean active(ServerPlayer player, String id) {
		return played(player) < value(player, id) * 20;
	}

	void apply(ServerPlayer player, boolean firstSpawn) {
		Match.modifier(player, Attributes.MAX_HEALTH, PREFIX + "health", -2 * value(player, "max_health"), Operation.ADD_VALUE);
		percent(player, Attributes.MOVEMENT_SPEED, "speed", value(player, "movement_speed"));
		percent(player, Attributes.BLOCK_BREAK_SPEED, "mining", value(player, "mining_speed"));
		percent(player, Attributes.JUMP_STRENGTH, "jump", value(player, "heavy_boots"));
		Match.modifier(player, Attributes.FALL_DAMAGE_MULTIPLIER, PREFIX + "fall", value(player, "fragile_bones") / 100, Operation.ADD_MULTIPLIED_BASE);
		lockSlots(player);
		if (firstSpawn) {
			player.setHealth(player.getMaxHealth());
			double cold = value(player, "cold_start");
			if (cold > 0) player.setHealth((float) Math.max(1, player.getMaxHealth() - cold * 2));
			double hungry = value(player, "starving_start");
			if (hungry > 0) {
				player.getFoodData().setFoodLevel((int) Math.max(2, 20 - hungry));
				player.getFoodData().setSaturation(0);
			}
		}
	}

	void remove(ServerPlayer player) {
		for (var attribute : List.of(Attributes.MAX_HEALTH, Attributes.MOVEMENT_SPEED, Attributes.BLOCK_BREAK_SPEED, Attributes.JUMP_STRENGTH,
				Attributes.FALL_DAMAGE_MULTIPLIER, Attributes.FRICTION_MODIFIER)) {
			for (String name : List.of("health", "speed", "mining", "jump", "fall", "weight", "landing", "restless", "slippery", "leaps")) {
				Match.modifier(player, attribute, PREFIX + name, 0, Operation.ADD_VALUE);
			}
		}
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			if (Marks.locked(player.getInventory().getItem(i))) player.getInventory().setItem(i, ItemStack.EMPTY);
		}
		State state = states.remove(player.getUUID());
		if (state != null) state.chickens.forEach(c -> c.discard());
	}

	private static void percent(ServerPlayer player, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute, String name, double percent) {
		Match.modifier(player, attribute, PREFIX + name, -percent / 100, Operation.ADD_MULTIPLIED_TOTAL);
	}

	/** Slots 27 to 35 for the inventory tax from the back, hotbar slots 7 to 9 for the bedrock pockets. */
	private boolean shouldLock(ServerPlayer player, int slot) {
		if (slot >= 6 && slot <= 8) return active(player, "bedrock_pockets");
		return slot <= 35 && slot >= 9 && slot > 35 - (int) value(player, "inventory_tax");
	}

	private void lockSlots(ServerPlayer player) {
		var inventory = player.getInventory();
		for (int slot = 0; slot < 36; slot++) {
			boolean lock = shouldLock(player, slot);
			ItemStack there = inventory.getItem(slot);
			if (lock == Marks.locked(there)) continue;
			if (!lock) {
				inventory.setItem(slot, ItemStack.EMPTY);
				continue;
			}
			inventory.setItem(slot, new ItemStack(Marks.LOCKED_SLOT));
			if (!there.isEmpty() && !inventory.add(there)) player.spawnAtLocation(player.level(), there);
		}
	}

	void tick(ServerPlayer player) {
		int time = match.runningTicks() + player.getId();
		State state = states.computeIfAbsent(player.getUUID(), k -> new State());
		if (active(player, "no_sprint") && player.isSprinting()) player.setSprinting(false);
		if (active(player, "no_shield") && player.isUsingItem() && player.getUseItem().is(Items.SHIELD)) player.stopUsingItem();
		if (time % 5 == 0) {
			if (active(player, "armor_lock")) takeArmorOff(player);
			lockSlots(player);
		}
		if (time % 20 == 0) weight(player);
		movement(player, state, time);
		chickens(player, state, time);
		if (value(player, "darkness_pulse") > 0) darkness(player, time);
		if (value(player, "golden_touch") > 0) goldenTrail(player);
	}

	private void takeArmorOff(ServerPlayer player) {
		for (EquipmentSlot slot : ARMOR) {
			ItemStack worn = player.getItemBySlot(slot);
			if (worn.isEmpty() || !worn.has(DataComponents.EQUIPPABLE)) continue;
			player.setItemSlot(slot, ItemStack.EMPTY);
			if (!player.getInventory().add(worn)) player.spawnAtLocation(player.level(), worn);
			match.deny(player, "handicap.lockout.armor_lock.desc");
		}
	}

	private void weight(ServerPlayer player) {
		double malus = value(player, "weighted_inventory");
		if (malus <= 0) return;
		int full = 0;
		for (int i = 0; i < 36; i++) if (!player.getInventory().getItem(i).isEmpty()) full++;
		percent(player, Attributes.MOVEMENT_SPEED, "weight", full >= 28 ? malus : 0);
	}

	private void movement(ServerPlayer player, State state, int time) {
		boolean busy = player.isPassenger() || player.isInWater() || player.containerMenu != player.inventoryMenu;
		double slippery = value(player, "slippery_feet");
		if (slippery > 0) {
			// Twenty second cycle, of which the paid share is icy.
			boolean icy = time % 400 < slippery * 4;
			if (icy && time % 400 == 0) player.sendOverlayMessage(Component.translatable("handicap.lockout.slippery_feet.desc").withColor(0x8FD8FF));
			Match.modifier(player, Attributes.FRICTION_MODIFIER, PREFIX + "slippery", icy ? -0.82 : 0, Operation.ADD_MULTIPLIED_TOTAL);
		}
		double bouncy = value(player, "bouncy");
		if (bouncy > 0 && time % (int) (420 - bouncy * 30) == 0 && !busy && player.onGround() && safeToHop(player)) {
			player.setDeltaMovement(player.getDeltaMovement().add(0, 0.42, 0));
			player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(player));
			player.level().playSound(null, player.blockPosition(), SoundEvents.SLIME_JUMP, net.minecraft.sounds.SoundSource.PLAYERS, 0.6F, 1.3F);
		}
		hotFeet(player, state, busy);
		restless(player, state);
		heavyLanding(player, state);
		double leaps = value(player, "tiny_leaps");
		if (leaps > 0 && time % 300 == 0) {
			double change = (player.getRandom().nextDouble() * 1.6 - 0.6) * leaps * 0.035;
			Match.modifier(player, Attributes.JUMP_STRENGTH, PREFIX + "leaps", Math.max(-0.1, change), Operation.ADD_MULTIPLIED_TOTAL);
			player.sendOverlayMessage(Component.translatable(change > 0 ? "lockout.handicap.leap_high" : "lockout.handicap.leap_low").withColor(0xFFC83D));
		}
	}

	private static boolean safeToHop(ServerPlayer player) {
		// No hop next to lava or a drop.
		for (BlockPos pos : BlockPos.betweenClosed(player.blockPosition().offset(-2, -1, -2), player.blockPosition().offset(2, -1, 2))) {
			BlockState state = player.level().getBlockState(pos);
			if (state.isAir() && player.level().getBlockState(pos.below(2)).isAir() || state.is(Blocks.LAVA) || state.is(Blocks.MAGMA_BLOCK)) return false;
		}
		return true;
	}

	private void hotFeet(ServerPlayer player, State state, boolean busy) {
		double hot = value(player, "hot_feet");
		if (hot <= 0) return;
		BlockPos pos = player.blockPosition();
		state.onBlock = pos.equals(state.block) && player.onGround() ? state.onBlock + 1 : 0;
		state.block = pos;
		int limit = (int) (20 * (14 - hot));
		if (state.onBlock < limit - 60 || busy && state.onBlock < limit) return;
		ServerLevel level = player.level();
		if (state.onBlock % 5 == 0) level.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 0.05, player.getZ(), 4, 0.3, 0, 0.3, 0.01);
		if (state.onBlock == limit - 60) {
			match.temp.paint(level, player.getOnPos(), Blocks.MAGMA_BLOCK.defaultBlockState(), 100);
			player.sendOverlayMessage(Component.translatable("lockout.handicap.hot_feet").withColor(0xFF8A2B));
			player.playSound(SoundEvents.FIRE_AMBIENT, 1, 1.4F);
		}
		if (state.onBlock >= limit && state.onBlock % 20 == 0 && player.getHealth() > 2) player.hurtServer(level, level.damageSources().hotFloor(), 1);
	}

	private void restless(ServerPlayer player, State state) {
		double restless = value(player, "restless");
		if (restless <= 0) return;
		boolean moved = Math.hypot(player.getX() - state.x, player.getZ() - state.z) > 0.02;
		state.x = player.getX();
		state.z = player.getZ();
		state.still = Math.clamp(state.still + (moved ? -3 : 1), 0, 20 * 12);
		double full = 20 * (12 - restless * 0.7);
		if (state.still >= full) state.penalty = 100;
		if (state.penalty > 0) state.penalty--;
		percent(player, Attributes.MOVEMENT_SPEED, "restless", state.penalty > 0 ? 15 : 0);
	}

	/** Fill level of the restless gauge for the HUD, 0 to 1. */
	double restlessGauge(ServerPlayer player) {
		State state = states.get(player.getUUID());
		double restless = value(player, "restless");
		return state == null || restless <= 0 ? 0 : Math.min(1, state.still / (20 * (12 - restless * 0.7)));
	}

	private void heavyLanding(ServerPlayer player, State state) {
		double heavy = value(player, "heavy_landing");
		if (heavy <= 0) return;
		if (!player.onGround()) {
			state.peak = Math.max(state.peak, player.getY());
		} else {
			if (state.peak - player.getY() > 1.6 && !player.isInWater()) {
				state.landingSlow = (int) (20 + heavy * 6);
				player.level().playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, net.minecraft.sounds.SoundSource.PLAYERS, 0.15F, 0.7F);
			}
			state.peak = player.getY();
		}
		percent(player, Attributes.MOVEMENT_SPEED, "landing", state.landingSlow-- > 0 ? 40 : 0);
		if (state.landingSlow < 0) state.landingSlow = 0;
	}

	private void chickens(ServerPlayer player, State state, int time) {
		double curse = value(player, "chicken_curse");
		if (curse <= 0) return;
		state.chickens.removeIf(c -> {
			if (c.isRemoved()) return true;
			if (c.tickCount > 20 * 25 || c.level() != player.level()) {
				player.level().sendParticles(ParticleTypes.POOF, c.getX(), c.getY() + 0.3, c.getZ(), 8, 0.2, 0.2, 0.2, 0.02);
				c.discard();
				return true;
			}
			if (c.tickCount % 10 == 0) c.getNavigation().moveTo(player, 1.5);
			if (c.tickCount % 50 == 0) c.playAmbientSound();
			return false;
		});
		if (time % (int) (1500 - curse * 120) != 0 || state.chickens.size() > 5) return;
		Chicken chicken = EntityTypes.CHICKEN.create(player.level(), EntitySpawnReason.EVENT);
		if (chicken == null) return;
		chicken.snapTo(player.getX() - player.getLookAngle().x * 2, player.getY(), player.getZ() - player.getLookAngle().z * 2, 0, 0);
		chicken.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 20 * 60, 100, true, false));
		chicken.eggTime = Integer.MAX_VALUE;
		chicken.addTag("lockout_decor");
		player.level().addFreshEntity(chicken);
		state.chickens.add(chicken);
	}

	private void darkness(ServerPlayer player, int time) {
		int period = (int) (20 * (95 - value(player, "darkness_pulse") * 6));
		if (time % period == period - 60) {
			player.sendOverlayMessage(Component.translatable("lockout.handicap.darkness").withColor(0x9B9EA8));
			player.playSound(SoundEvents.WARDEN_HEARTBEAT, 1, 1);
		}
		if (time % period == 0) player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 45, 0, true, false));
	}

	private void goldenTrail(ServerPlayer player) {
		BlockPos on = player.getOnPos();
		BlockState state = player.level().getBlockState(on);
		if (!player.onGround() || !state.isCollisionShapeFullBlock(player.level(), on)) return;
		match.temp.paint(player.level(), on, Blocks.GOLD_BLOCK.defaultBlockState(), (int) (100 + value(player, "golden_touch") * 60));
	}

	// ------------------------------------------------------------------ hooks

	float damageTaken(ServerPlayer player, float amount) {
		return (float) (amount * (1 + value(player, "glass_cannon") / 100));
	}

	float damageDealt(ServerPlayer player, boolean melee, float amount) {
		return melee ? (float) (amount * (1 - value(player, "weakness") / 100)) : amount;
	}

	float exhaustion(ServerPlayer player, float amount) {
		return (float) (amount * (1 + value(player, "hunger") / 100));
	}

	float healing(ServerPlayer player, float amount) {
		return (float) (amount * (1 - value(player, "slow_recovery") / 100));
	}

	float lungs(ServerPlayer player) {
		return (float) (1 - value(player, "short_breath") / 100);
	}

	/** Fractions are paid by chance, so that small percentages count too. */
	static int scaled(ServerPlayer player, int amount, double factor) {
		double exact = amount * factor;
		int whole = (int) exact;
		return whole + (player.getRandom().nextDouble() < exact - whole ? 1 : 0);
	}

	int experience(ServerPlayer player, int amount) {
		return scaled(player, amount, 1 - value(player, "xp_tax") / 100);
	}

	int durability(ServerPlayer player, int amount) {
		return scaled(player, amount, 1 + value(player, "fragile_tools") / 100);
	}

	private static boolean common(BlockState state) {
		return state.is(BlockTags.LOGS) || state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD)
				|| state.is(Blocks.GRAVEL) || state.is(Blocks.COBBLESTONE) || state.is(Blocks.NETHERRACK) || state.is(Blocks.COAL_ORE) || state.is(Blocks.COPPER_ORE);
	}

	List<ItemStack> drops(ServerPlayer player, BlockState state, List<ItemStack> drops) {
		double unlucky = value(player, "unlucky") / 100;
		return unlucky > 0 && common(state) && player.getRandom().nextDouble() < unlucky ? List.of() : drops;
	}

	/** A placed block sometimes costs a second one. */
	void onPlaced(ServerPlayer player, net.minecraft.world.item.Item item) {
		double tax = value(player, "torch_tax") / 100;
		if (tax <= 0 || player.getRandom().nextDouble() >= tax) return;
		ItemStack stack = player.getMainHandItem().is(item) ? player.getMainHandItem() : player.getOffhandItem();
		if (!stack.is(item) || stack.getCount() < 2 || stack.getMaxStackSize() == 1) return;
		stack.shrink(1);
		player.level().sendParticles(ParticleTypes.SMOKE, player.getX(), player.getEyeY() - 0.3, player.getZ(), 6, 0.2, 0.2, 0.2, 0.01);
	}

	boolean allowUse(ServerPlayer player, ItemStack stack, BlockState block) {
		if (block.is(Blocks.CRAFTING_TABLE) && !player.isShiftKeyDown() && active(player, "crafting_delay")) {
			match.deny(player, "handicap.lockout.crafting_delay.desc");
			return false;
		}
		if (stack.is(Items.SHIELD) && active(player, "no_shield")) {
			match.deny(player, "handicap.lockout.no_shield.desc");
			return false;
		}
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		if (stack.has(DataComponents.EQUIPPABLE) && !id.equals("shield") && block.isAir() && active(player, "armor_lock")) {
			match.deny(player, "handicap.lockout.armor_lock.desc");
			return false;
		}
		return !Marks.locked(stack);
	}

	/** Shortens running time limits, the prize of a bounty. Returns false when there is none. */
	boolean shorten(int team, int seconds) {
		boolean any = false;
		Loadout loadout = loadouts.apply(match.players().stream().filter(d -> d.team == team).findFirst().orElseThrow());
		for (ServerPlayer player : match.members(team)) {
			for (String id : List.of("no_sprint", "armor_lock", "crafting_delay", "bedrock_pockets", "no_shield")) {
				if (!active(player, id)) continue;
				loadout.handicaps.computeIfPresent(id, (k, v) -> Math.max(0, v - seconds));
				any = true;
			}
			if (any) return true;
		}
		return false;
	}

	/** Remaining time limits for the HUD. */
	void write(ServerPlayer player, CompoundTag tag) {
		CompoundTag timers = new CompoundTag();
		for (String id : List.of("no_sprint", "armor_lock", "crafting_delay", "bedrock_pockets", "no_shield")) {
			if (value(player, id) > 0 && active(player, id)) timers.putInt(id, (int) (match.data(player).startsAt + value(player, id) * 20));
		}
		tag.put("limits", timers);
		tag.putBoolean("noSprint", active(player, "no_sprint"));
		tag.putDouble("restless", restlessGauge(player));
	}

	static Identifier icon(String id) {
		return Identifier.parse(dev.lockout.Lockout.data().handicaps.get(id).icon());
	}
}
