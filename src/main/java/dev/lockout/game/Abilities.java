package dev.lockout.game;

import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.core.RewardDef;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/** Server side of all abilities. The client only asks; range, cooldown and uses are always checked here. */
public class Abilities {
	private static final class State {
		Vec3 hook;
		int hookUntil;
		/** Did not sneak at some point since the throw. Only then sneaking lets go of the rope. */
		boolean hookStood;
		int scoutUntil;
		double peak;
		int vampireAt;
		boolean chaining;
		SimpleContainer storage;
	}

	protected final Match match;
	private final Function<PlayerData, Loadout> loadouts;
	private final Map<UUID, State> states = new HashMap<>();
	protected final Powers powers;
	/** Personal storages outlive logging out. */
	private final Map<UUID, CompoundTag> saved = new HashMap<>();

	public Abilities(Match match, Function<PlayerData, Loadout> loadouts) {
		this.match = match;
		this.loadouts = loadouts;
		powers = new Powers(match, this);
	}

	private State state(ServerPlayer player) {
		return states.computeIfAbsent(player.getUUID(), k -> new State());
	}

	public boolean has(ServerPlayer player, String id) {
		return loadouts.apply(match.data(player)).has(id);
	}

	private static double param(String id, String name, double fallback) {
		return Lockout.data().rewards.get(id).param(name, fallback);
	}

	// ------------------------------------------------------------------ use counting

	protected boolean running(ServerPlayer player, String id) {
		return match.data(player).stat("until:" + id) > match.runningTicks();
	}

	public int usesLeft(PlayerData data, RewardDef def) {
		return def.uses() == 0 ? -1 : def.uses() - data.stat("used:" + def.id());
	}

	private boolean ready(ServerPlayer player, RewardDef def) {
		PlayerData data = match.data(player);
		return data.stat("ready:" + def.id()) <= match.runningTicks() && usesLeft(data, def) != 0;
	}

	public void spend(ServerPlayer player, RewardDef def) {
		PlayerData data = match.data(player);
		data.stats.put("ready:" + def.id(), match.runningTicks() + def.cooldown() * 20);
		data.count("used:" + def.id(), 1);
		data.count("abilities", 1);
		match.markDirty();
	}

	/** Strategic rewards belong to the whole team, so their uses are shared. */
	public boolean spendForTeam(ServerPlayer player, RewardDef def) {
		if (!ready(player, def)) {
			match.deny(player, usesLeft(match.data(player), def) == 0 ? "lockout.error.no_uses" : "lockout.error.cooldown");
			return false;
		}
		for (PlayerData mate : match.players()) {
			if (mate.team != match.data(player).team) continue;
			mate.stats.put("ready:" + def.id(), match.runningTicks() + def.cooldown() * 20);
			mate.count("used:" + def.id(), 1);
		}
		match.data(player).count("abilities", 1);
		match.markDirty();
		return true;
	}

	public void write(ServerPlayer player, CompoundTag tag) {
		PlayerData data = match.data(player);
		ListTag list = new ListTag();
		for (RewardDef def : loadouts.apply(data).defs()) {
			CompoundTag entry = new CompoundTag();
			entry.putString("id", def.id());
			if (def.active()) {
				entry.putInt("ready", data.stat("ready:" + def.id()));
				entry.putInt("until", data.stat("until:" + def.id()));
				entry.putInt("uses", usesLeft(data, def));
			} else if (def.uses() > 0) {
				entry.putInt("uses", usesLeft(data, def));
			}
			if (def.id().equals("mob_pocket")) entry.putString("note", powers.pocketed(player));
			if (def.id().equals("frost_walker")) entry.putBoolean("off", data.stat("frost_off") == 1);
			list.add(entry);
		}
		tag.put("abilities", list);
		tag.putFloat("swim", swim(player));
	}

	// ------------------------------------------------------------------ active abilities

	/** Whether it may be used right now. Says why not. */
	boolean available(ServerPlayer player, RewardDef def) {
		if (ready(player, def)) return true;
		match.deny(player, usesLeft(match.data(player), def) == 0 ? "lockout.error.no_uses" : "lockout.error.cooldown");
		return false;
	}

	/** Everything that does not need a board field. Returns false when the id is not one of those. */
	public boolean use(ServerPlayer player, RewardDef def) {
		if (!available(player, def)) return true;
		Boolean power = powers.use(player, def);
		boolean done = power != null ? power : switch (def.id()) {
			case "frost_walker" -> toggleFrost(player);
			case "thunder_dash" -> dash(player);
			case "ender_shift" -> shift(player);
			case "dolphin_boost", "time_warp" -> timed(player, def);
			case "ore_pulse" -> orePulse(player, (int) def.param("radius", 12));
			case "hunters_vision" -> vision(player, def.param("radius", 40));
			case "recall" -> recall(player);
			case "pocket_crafting" -> crafting(player);
			case "portable_storage" -> storage(player);
			case "grappling_hook" -> hook(player, def.param("distance", 32));
			case "emergency_platform" -> platform(player);
			case "spectral_scout" -> scout(player, def);
			default -> special(player, def);
		};
		if (!done) return true;
		if (!def.id().equals("recall") || match.data(player).stat("recall_set") == 0) spend(player, def);
		match.sound(player, Sounds.ABILITY, 0.5F, 1);
		return true;
	}

	/** Abilities that only one mode knows. Returns true when it worked and counts as a use. */
	protected boolean special(ServerPlayer player, RewardDef def) {
		return false;
	}

	private boolean toggleFrost(ServerPlayer player) {
		PlayerData data = match.data(player);
		boolean off = data.stat("frost_off") == 0;
		data.stats.put("frost_off", off ? 1 : 0);
		say(player, off ? "lockout.ability.frost_off" : "lockout.ability.frost_on");
		return true;
	}

	/** Pushes a player; the client has to be told, because it owns its movement. */
	public static void push(ServerPlayer player, Vec3 motion) {
		player.setDeltaMovement(motion);
		player.connection.send(new ClientboundSetEntityMotionPacket(player));
	}

	private boolean dash(ServerPlayer player) {
		Vec3 look = player.getLookAngle();
		Vec3 flat = new Vec3(look.x, Math.clamp(look.y, -0.25, 0.45), look.z).normalize();
		push(player, flat.scale(player.onGround() ? 2.1 : 1.5).add(0, player.onGround() ? 0.18 : 0, 0));
		player.fallDistance = 0;
		ServerLevel level = player.level();
		for (int i = 0; i < 14; i++) {
			Vec3 at = player.position().add(flat.scale(i * 0.55)).add(0, 0.9, 0);
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 5, 0.15, 0.3, 0.15, 0.2);
		}
		play(player, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.35F, 1.7F);
		return true;
	}

	protected BlockHitResult aim(ServerPlayer player, double distance) {
		Vec3 eye = player.getEyePosition();
		return player.level().clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(distance)), ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, player));
	}

	private boolean shift(ServerPlayer player) {
		BlockHitResult hit = aim(player, 16);
		Vec3 target = hit.getType() == HitResult.Type.MISS ? hit.getLocation()
				: hit.getDirection() == Direction.UP ? hit.getLocation() : hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i()).scale(0.6));
		// Look for standing room down to four blocks below the aimed spot.
		for (int down = 0; down <= 4; down++) {
			BlockPos feet = BlockPos.containing(target).below(down);
			if (!safe(player, feet)) continue;
			Vec3 from = player.position();
			player.stopRiding();
			player.teleportTo(feet.getX() + 0.5, player.level().getBlockState(feet.below()).getCollisionShape(player.level(), feet.below()).max(Direction.Axis.Y) + feet.getY() - 1, feet.getZ() + 0.5);
			player.fallDistance = 0;
			player.level().sendParticles(ParticleTypes.REVERSE_PORTAL, from.x, from.y + 1, from.z, 40, 0.3, 0.6, 0.3, 0.05);
			player.level().sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1, player.getZ(), 40, 0.3, 0.6, 0.3, 0.4);
			play(player, SoundEvents.PLAYER_TELEPORT, 0.8F, 1.1F);
			return true;
		}
		match.deny(player, "lockout.error.no_safe_spot");
		return false;
	}

	protected static boolean safe(ServerPlayer player, BlockPos feet) {
		ServerLevel level = player.level();
		BlockState ground = level.getBlockState(feet.below());
		if (ground.getCollisionShape(level, feet.below()).isEmpty() || ground.is(Blocks.MAGMA_BLOCK) || ground.is(Blocks.CACTUS)) return false;
		return level.getBlockState(feet).getCollisionShape(level, feet).isEmpty() && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
				&& !level.getFluidState(feet).is(FluidTags.LAVA) && level.getWorldBorder().isWithinBounds(feet);
	}

	private boolean timed(ServerPlayer player, RewardDef def) {
		match.data(player).stats.put("until:" + def.id(), match.runningTicks() + (int) (def.param("duration", 10) * 20));
		play(player, def.id().equals("time_warp") ? SoundEvents.BEACON_POWER_SELECT : SoundEvents.DOLPHIN_PLAY, 0.7F, 1.4F);
		return true;
	}

	private boolean orePulse(ServerPlayer player, int radius) {
		ListTag list = new ListTag();
		BlockPos center = player.blockPosition();
		long[] found = BlockPos.betweenClosedStream(center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius))
				.filter(p -> p.closerThan(center, radius) && Tracker.isOre(player.level().getBlockState(p))).limit(400).mapToLong(BlockPos::asLong).toArray();
		CompoundTag tag = new CompoundTag();
		tag.putLongArray("ores", found);
		match.effect(player, "ores", tag);
		play(player, SoundEvents.AMETHYST_BLOCK_CHIME, 1, 0.7F);
		return true;
	}

	private boolean vision(ServerPlayer player, double radius) {
		CompoundTag tag = new CompoundTag();
		tag.putIntArray("entities", player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(radius)).stream().mapToInt(Mob::getId).toArray());
		tag.putInt("ticks", 100);
		match.effect(player, "glow", tag);
		return true;
	}

	private boolean recall(ServerPlayer player) {
		PlayerData data = match.data(player);
		if (data.stat("recall_set") == 0) {
			data.stats.put("recall_set", 1);
			data.stats.put("recall_x", player.getBlockX());
			data.stats.put("recall_y", player.getBlockY());
			data.stats.put("recall_z", player.getBlockZ());
			data.stats.put("recall_dim", player.level().dimension() == net.minecraft.world.level.Level.NETHER ? 1 : player.level().dimension() == net.minecraft.world.level.Level.END ? 2 : 0);
			say(player, "lockout.ability.recall_set");
			player.level().sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 0.2, player.getZ(), 30, 0.4, 0.1, 0.4, 0.05);
			return true;
		}
		ServerLevel level = match.server.getLevel(switch (data.stat("recall_dim")) {
			case 1 -> net.minecraft.world.level.Level.NETHER;
			case 2 -> net.minecraft.world.level.Level.END;
			default -> net.minecraft.world.level.Level.OVERWORLD;
		});
		player.stopRiding();
		player.teleportTo(level, data.stat("recall_x") + 0.5, data.stat("recall_y"), data.stat("recall_z") + 0.5, Set.of(), player.getYRot(), player.getXRot(), true);
		player.fallDistance = 0;
		data.stats.put("recall_set", 0);
		play(player, SoundEvents.PLAYER_TELEPORT, 1, 0.8F);
		return true;
	}

	private boolean crafting(ServerPlayer player) {
		player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new CraftingMenu(id, inventory, net.minecraft.world.inventory.ContainerLevelAccess.create(p.level(), p.blockPosition())) {
			@Override
			public boolean stillValid(Player any) {
				return true;
			}
		}, Component.translatable("reward.lockout.pocket_crafting")));
		return true;
	}

	private boolean storage(ServerPlayer player) {
		SimpleContainer container = storageOf(player);
		player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new ChestMenu(MenuType.GENERIC_9x1, id, inventory, container, 1),
				Component.translatable("reward.lockout.portable_storage")));
		return true;
	}

	private SimpleContainer storageOf(ServerPlayer player) {
		State state = state(player);
		if (state.storage == null) {
			state.storage = new SimpleContainer(9) {
				@Override
				public void setChanged() {
					super.setChanged();
					saved.put(player.getUUID(), store(player, this));
				}
			};
			CompoundTag old = saved.get(player.getUUID());
			var ops = player.registryAccess().createSerializationContext(NbtOps.INSTANCE);
			if (old != null) {
				for (int i = 0; i < 9; i++) {
					int slot = i;
					old.getCompound(Integer.toString(i)).ifPresent(t -> ItemStack.CODEC.parse(ops, t).result().ifPresent(s -> state.storage.setItem(slot, s)));
				}
			}
		}
		return state.storage;
	}

	private static CompoundTag store(ServerPlayer player, SimpleContainer container) {
		CompoundTag tag = new CompoundTag();
		var ops = player.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		for (int i = 0; i < 9; i++) {
			if (container.getItem(i).isEmpty()) continue;
			String key = Integer.toString(i);
			ItemStack.CODEC.encodeStart(ops, container.getItem(i)).result().ifPresent(t -> tag.put(key, t));
		}
		return tag;
	}

	private boolean hook(ServerPlayer player, double distance) {
		BlockHitResult hit = aim(player, distance);
		if (hit.getType() == HitResult.Type.MISS) {
			match.deny(player, "lockout.error.no_target");
			return false;
		}
		State state = state(player);
		state.hook = hit.getLocation();
		state.hookUntil = match.runningTicks() + 50;
		state.hookStood = false;
		CompoundTag tag = new CompoundTag();
		tag.putInt("player", player.getId());
		tag.putDouble("x", state.hook.x);
		tag.putDouble("y", state.hook.y);
		tag.putDouble("z", state.hook.z);
		tag.putInt("ticks", 50);
		match.effect("hook", tag);
		play(player, SoundEvents.CROSSBOW_SHOOT, 0.8F, 0.8F);
		return true;
	}

	private void pull(ServerPlayer player, State state) {
		if (state.hook == null) return;
		Vec3 way = state.hook.subtract(player.position().add(0, 1, 0));
		if (!player.isShiftKeyDown()) state.hookStood = true;
		if (way.length() < 1.6 || match.runningTicks() > state.hookUntil || state.hookStood && player.isShiftKeyDown()) {
			state.hook = null;
			CompoundTag tag = new CompoundTag();
			tag.putInt("player", player.getId());
			tag.putInt("ticks", 0);
			match.effect("hook", tag);
			push(player, player.getDeltaMovement().scale(0.4).add(0, 0.35, 0));
			player.fallDistance = 0;
			return;
		}
		push(player, player.getDeltaMovement().scale(0.55).add(way.normalize().scale(0.5)).add(0, 0.04, 0));
		player.fallDistance = 0;
	}

	private boolean platform(ServerPlayer player) {
		if (player.onGround() || player.getDeltaMovement().y > -0.25) {
			match.deny(player, "lockout.error.only_falling");
			return false;
		}
		int lead = (int) Math.ceil(-player.getDeltaMovement().y * 2);
		BlockPos center = player.blockPosition().below(1 + lead);
		boolean any = false;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-1, 0, -1), center.offset(1, 0, 1))) {
			if (player.level().getBlockState(pos).canBeReplaced()) any |= match.temp.put(player.level(), pos, Blocks.TINTED_GLASS.defaultBlockState(), 160);
		}
		if (!any) return false;
		player.fallDistance = 0;
		push(player, new Vec3(player.getDeltaMovement().x * 0.3, -0.3, player.getDeltaMovement().z * 0.3));
		play(player, SoundEvents.AMETHYST_BLOCK_RESONATE, 1, 0.8F);
		return true;
	}

	private boolean scout(ServerPlayer player, RewardDef def) {
		if (!player.onGround()) {
			match.deny(player, "lockout.error.stand_first");
			return false;
		}
		int ticks = (int) def.param("duration", 8) * 20;
		state(player).scoutUntil = match.runningTicks() + ticks;
		CompoundTag tag = new CompoundTag();
		tag.putInt("ticks", ticks);
		tag.putDouble("radius", def.param("radius", 48));
		match.effect(player, "scout", tag);
		return true;
	}

	// ------------------------------------------------------------------ permanent abilities

	public void apply(ServerPlayer player) {
		Match.modifier(player, Attributes.FALL_DAMAGE_MULTIPLIER, "ability_feather", has(player, "featherweight") ? -param("featherweight", "reduction", 0.7) : 0, Operation.ADD_MULTIPLIED_TOTAL);
		boolean jumper = has(player, "spring_boots") || has(player, "double_jump");
		Match.modifier(player, Attributes.SAFE_FALL_DISTANCE, "ability_jumper", has(player, "rubber_body") ? 1000 : jumper ? 3 : 0, Operation.ADD_VALUE);
	}

	public void remove(ServerPlayer player) {
		Match.modifier(player, Attributes.FALL_DAMAGE_MULTIPLIER, "ability_feather", 0, Operation.ADD_VALUE);
		Match.modifier(player, Attributes.SAFE_FALL_DISTANCE, "ability_jumper", 0, Operation.ADD_VALUE);
		Match.modifier(player, Attributes.MOVEMENT_SPEED, "ability_warp", 0, Operation.ADD_VALUE);
		Match.modifier(player, Attributes.MOVEMENT_SPEED, "ability_ice", 0, Operation.ADD_VALUE);
		Match.modifier(player, Attributes.BLOCK_BREAK_SPEED, "ability_warp", 0, Operation.ADD_VALUE);
		powers.remove(player);
		states.remove(player.getUUID());
	}

	/** Factor for swimming, combined with the handicap by the client. */
	private float swim(ServerPlayer player) {
		float factor = 1;
		if (has(player, "aquatic")) factor *= 1.25F;
		if (running(player, "dolphin_boost")) factor *= 2.6F;
		return factor * (float) (1 - loadouts.apply(match.data(player)).handicap("slow_swimmer") / 100);
	}

	public void tick(ServerPlayer player) {
		State state = state(player);
		ServerLevel level = player.level();
		int time = match.runningTicks();
		pull(player, state);
		powers.tick(player);
		boolean warp = running(player, "time_warp");
		Match.modifier(player, Attributes.MOVEMENT_SPEED, "ability_warp", warp ? 0.6 : 0, Operation.ADD_MULTIPLIED_TOTAL);
		Match.modifier(player, Attributes.BLOCK_BREAK_SPEED, "ability_warp", warp ? 1.2 : 0, Operation.ADD_MULTIPLIED_TOTAL);
		if (warp && time % 3 == 0) level.sendParticles(ParticleTypes.WAX_ON, player.getX(), player.getY() + 0.4, player.getZ(), 2, 0.3, 0.3, 0.3, 0);
		if (has(player, "frost_walker") && match.data(player).stat("frost_off") == 0) walkOn(player, true);
		if (has(player, "lava_walker")) walkOn(player, false);
		if (has(player, "ice_trail")) iceTrail(player);
		if (has(player, "aquatic")) player.setAirSupply(player.getMaxAirSupply());
		if (has(player, "night_owl") && time % 100 == 0) player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 420, 0, true, false));
		if (has(player, "magnet") && time % 2 == 0) magnet(player);
		if (has(player, "mob_whisperer") && time % 20 == 0) calm(player);
		if (has(player, "shockwave")) shockwave(player, state);
	}

	/** Once per tick and not per player. */
	public void tickWorld() {
		powers.tickWorld();
	}

	public void end() {
		powers.clear();
	}

	public void onDeath(ServerPlayer player) {
		powers.died(player);
	}

	public float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		return powers.damageTaken(player, source, amount);
	}

	public void onHit(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
		powers.struck(player, victim, source, amount);
	}

	private void walkOn(ServerPlayer player, boolean water) {
		if (player.isInWater() && water || player.isInLava() || player.isPassenger()) return;
		if (!player.onGround() && player.getDeltaMovement().y < -0.6) return;
		ServerLevel level = player.level();
		BlockPos center = player.blockPosition().below();
		int radius = water ? 2 : 1;
		Vec3 ahead = player.getDeltaMovement().multiply(3, 0, 3);
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, 0, -radius), center.offset(radius, 0, radius))) {
			BlockPos at = pos.offset((int) Math.round(ahead.x), 0, (int) Math.round(ahead.z));
			BlockState state = level.getBlockState(at);
			if (!(state.getBlock() instanceof LiquidBlock) || !state.getFluidState().isSource() || !level.getBlockState(at.above()).isAir()) continue;
			if (water && state.getFluidState().is(FluidTags.WATER)) match.temp.put(level, at, Blocks.PACKED_ICE.defaultBlockState(), 60);
			if (!water && state.getFluidState().is(FluidTags.LAVA)) match.temp.put(level, at, Blocks.BLACKSTONE.defaultBlockState(), 80);
		}
		// The crust under a standing player renews itself only once, so warn before it melts.
		if (!water && match.temp.contains(level, center) && match.runningTicks() % 20 == 0) {
			level.sendParticles(ParticleTypes.LAVA, player.getX(), player.getY() + 0.1, player.getZ(), 3, 0.8, 0, 0.8, 0);
			player.sendOverlayMessage(Component.translatable("lockout.ability.lava_warning").withColor(0xFF8A2B));
		}
		if (match.temp.contains(level, center)) match.temp.put(level, center, level.getBlockState(center), 40);
	}

	private void iceTrail(ServerPlayer player) {
		boolean on = player.isSprinting() && player.onGround() && !player.isInWater();
		Match.modifier(player, Attributes.MOVEMENT_SPEED, "ability_ice", on ? 0.15 : 0, Operation.ADD_MULTIPLIED_TOTAL);
		if (!on) return;
		Vec3 ahead = player.getDeltaMovement().multiply(4, 0, 4);
		for (int i = 0; i <= 2; i++) {
			BlockPos pos = BlockPos.containing(player.position().add(ahead.scale(i / 2.0))).below();
			if (player.level().getBlockState(pos).isCollisionShapeFullBlock(player.level(), pos)) match.temp.paint(player.level(), pos, Blocks.PACKED_ICE.defaultBlockState(), 50);
		}
		player.level().sendParticles(ParticleTypes.SNOWFLAKE, player.getX(), player.getY() + 0.1, player.getZ(), 1, 0.2, 0, 0.2, 0.01);
	}

	private void magnet(ServerPlayer player) {
		double radius = param("magnet", "radius", 6);
		for (ItemEntity item : player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(radius))) {
			if (item.hasPickUpDelay() || item.getOwner() != null && item.getOwner() != player && item.tickCount < 100) continue;
			Vec3 way = player.position().add(0, 0.7, 0).subtract(item.position());
			item.setDeltaMovement(item.getDeltaMovement().scale(0.8).add(way.normalize().scale(Math.min(0.22, 0.6 / Math.max(1, way.length())))));
			item.needsSync = true;
		}
	}

	private void calm(ServerPlayer player) {
		for (Mob mob : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(24))) {
			// Neutral mobs forget the player unless they were just hit.
			if (mob instanceof NeutralMob neutral && mob.getTarget() == player && mob.getLastHurtByMob() != player) neutral.stopBeingAngry();
		}
	}

	private void shockwave(ServerPlayer player, State state) {
		if (!player.onGround()) {
			state.peak = Math.max(state.peak, player.getY());
			return;
		}
		double height = state.peak - player.getY();
		state.peak = player.getY();
		if (height < 5) return;
		ServerLevel level = player.level();
		level.sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY() + 0.2, player.getZ(), 3, 1, 0.1, 1, 0);
		level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.1, player.getZ(), 60, 0.3, 0, 0.3, 0.45);
		play(player, SoundEvents.GENERIC_EXPLODE.value(), 0.6F, 1.4F);
		for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(5, 2, 5), e -> e instanceof Mob && e.getType().getCategory() == MobCategory.MONSTER)) {
			Vec3 away = mob.position().subtract(player.position()).normalize();
			mob.setDeltaMovement(away.x * 1.1, 0.55, away.z * 1.1);
			mob.needsSync = true;
			mob.hurtServer(level, level.damageSources().playerAttack(player), 2);
		}
	}

	// ------------------------------------------------------------------ hooks

	public boolean allowDeath(ServerPlayer player) {
		RewardDef life = Lockout.data().rewards.get("second_life");
		if (!has(player, "second_life") || usesLeft(match.data(player), life) == 0) return true;
		spend(player, life);
		player.setHealth(8);
		player.removeAllEffects();
		player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 100, 4));
		player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 200));
		player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
		if (player.getY() < player.level().getMinY()) {
			BlockPos home = match.spawnOf(player);
			player.teleportTo(match.server.overworld(), home.getX() + 0.5, home.getY(), home.getZ() + 0.5, Set.of(), 0, 0, true);
		}
		player.fallDistance = 0;
		player.level().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY() + 1, player.getZ(), 120, 0.4, 0.8, 0.4, 0.4);
		play(player, SoundEvents.TOTEM_USE, 0.8F, 1.2F);
		say(player, "lockout.ability.second_life");
		return false;
	}

	public void onKill(ServerPlayer player, LivingEntity victim) {
		State state = state(player);
		if (!has(player, "vampire") || victim.getType().getCategory() != MobCategory.MONSTER || state.vampireAt > match.runningTicks()) return;
		state.vampireAt = match.runningTicks() + 30;
		player.heal(1);
		player.level().sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.6, player.getZ(), 2, 0.3, 0.2, 0.3, 0);
	}

	public int experience(ServerPlayer player, int amount) {
		return has(player, "xp_engine") ? Handicaps.scaled(player, amount, 1 + param("xp_engine", "bonus", 0.5)) : amount;
	}

	public double visibility(ServerPlayer player) {
		return (has(player, "mob_whisperer") ? 0.45 : 1) * powers.visibility(player);
	}

	public List<ItemStack> drops(ServerPlayer player, BlockState state, BlockPos pos, ItemStack tool, List<ItemStack> drops) {
		if (!Tracker.isOre(state) || drops.isEmpty()) return drops;
		List<ItemStack> result = new ArrayList<>(drops);
		boolean silk = drops.stream().anyMatch(s -> s.is(state.getBlock().asItem()));
		if (has(player, "lucky_miner") && !silk && player.getRandom().nextDouble() < param("lucky_miner", "chance", 0.25)) {
			result.getFirst().grow(1);
			player.level().sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0);
		}
		return has(player, "auto_smelt") ? smelt(player.level(), result) : result;
	}

	/** Runs every stack through the furnace recipes and leaves alone what cannot be smelted. */
	public static List<ItemStack> smelt(ServerLevel level, List<ItemStack> drops) {
		return new ArrayList<>(drops.stream().map(stack -> level.recipeAccess().getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(stack), level).map(recipe -> {
			ItemStack out = recipe.value().assemble(new SingleRecipeInput(stack));
			out.setCount(out.getCount() * stack.getCount());
			return out;
		}).orElse(stack)).toList());
	}

	public void onBlockBroken(ServerPlayer player, BlockPos pos, BlockState state) {
		State own = state(player);
		if (own.chaining) return;
		boolean timber = has(player, "timber") && state.is(BlockTags.LOGS) && player.getMainHandItem().is(ItemTags.AXES) && !player.level().getBlockState(pos.below()).is(BlockTags.LOGS);
		boolean vein = has(player, "vein_miner") && player.isShiftKeyDown() && Tracker.isOre(state) && player.hasCorrectToolForDrops(state);
		if (!timber && !vein) return;
		own.chaining = true;
		try {
			breakConnected(player, pos, s -> timber ? s.is(BlockTags.LOGS) : s.getBlock() == state.getBlock(), timber ? 160 : (int) param("vein_miner", "limit", 8) - 1, timber);
		} finally {
			own.chaining = false;
		}
	}

	/** Breaks connected blocks as if the player had mined each of them. */
	public static void breakConnected(ServerPlayer player, BlockPos start, java.util.function.Predicate<BlockState> same, int limit, boolean tree) {
		ServerLevel level = player.level();
		Deque<BlockPos> open = new ArrayDeque<>(List.of(start));
		Set<BlockPos> seen = new HashSet<>(open);
		List<BlockPos> chain = new ArrayList<>();
		boolean leaves = !tree;
		while (!open.isEmpty() && chain.size() < limit) {
			BlockPos at = open.poll();
			for (BlockPos near : BlockPos.betweenClosed(at.offset(-1, tree ? 0 : -1, -1), at.offset(1, 1, 1))) {
				BlockPos next = near.immutable();
				if (!seen.add(next)) continue;
				BlockState state = level.getBlockState(next);
				if (state.is(BlockTags.LEAVES)) leaves = true;
				if (!same.test(state)) continue;
				open.add(next);
				chain.add(next);
			}
		}
		// Without leaves it is a building and not a tree.
		if (!leaves) return;
		for (BlockPos pos : chain) {
			if (player.getMainHandItem().isEmpty() && tree) break;
			player.gameMode.destroyBlock(pos);
			if (tree) player.causeFoodExhaustion(0.005F);
		}
	}

	/** The client moved itself with one of its movement abilities. */
	public void onMoved(ServerPlayer player, String how) {
		boolean allowed = switch (how) {
			case "double" -> has(player, "double_jump");
			case "climb" -> has(player, "wall_climber");
			case "glide" -> has(player, "air_glider");
			case "spring" -> has(player, "spring_boots");
			case "bounce" -> has(player, "rubber_body");
			default -> false;
		};
		if (!allowed) return;
		player.fallDistance = 0;
		ServerLevel level = player.level();
		switch (how) {
			case "double" -> {
				level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY(), player.getZ(), 12, 0.25, 0.05, 0.25, 0.03);
				play(player, SoundEvents.WIND_CHARGE_BURST.value(), 0.4F, 1.5F);
			}
			case "bounce" -> powers.bounced(player);
			case "spring" -> play(player, SoundEvents.SLIME_JUMP, 0.8F, 1.3F);
			case "climb" -> level.sendParticles(ParticleTypes.CRIT, player.getX(), player.getY() + 0.3, player.getZ(), 2, 0.2, 0.1, 0.2, 0);
			default -> level.sendParticles(ParticleTypes.WHITE_ASH, player.getX(), player.getY() + 1.8, player.getZ(), 4, 0.5, 0.1, 0.5, 0);
		}
	}

	protected static void play(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
	}

	protected static void say(ServerPlayer player, String key) {
		player.sendOverlayMessage(Component.translatable(key).withColor(0xFFC83D));
	}

	// ------------------------------------------------------------------ handing out

	/** Kits and items, marked so that they never complete a task. */
	public void give(ServerPlayer player, RewardDef def, boolean onlyOnce) {
		for (var json : def.items()) {
			ItemStack stack = stack(player, json);
			if (def.params().has("per_team") && !onlyOnce) continue;
			hand(player, stack);
		}
		if (def.params().has("random")) {
			var pool = new ArrayList<>(List.of("iron_ingot:6", "golden_apple:1", "ender_pearl:2", "diamond:1", "cooked_beef:16", "iron_pickaxe:1", "shield:1", "obsidian:4",
					"tnt:4", "spyglass:1", "oak_boat:1", "torch:32", "experience_bottle:8", "crossbow:1", "bucket:1", "name_tag:1", "slime_ball:4", "white_bed:1"));
			java.util.Collections.shuffle(pool, new java.util.Random(player.getRandom().nextLong()));
			for (int i = 0; i < def.param("random", 3); i++) {
				String[] parts = pool.get(i).split(":");
				hand(player, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(parts[0])), Integer.parseInt(parts[1])));
			}
		}
		if (def.params().has("levels")) player.giveExperienceLevels((int) def.param("levels", 0));
		if (def.params().has("random_tool")) {
			String[] tools = {"iron_pickaxe/efficiency/3", "iron_axe/sharpness/2", "iron_shovel/efficiency/4", "bow/power/3", "iron_sword/looting/2", "fishing_rod/luck_of_the_sea/3"};
			String[] tool = tools[player.getRandom().nextInt(tools.length)].split("/");
			ItemStack stack = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(tool[0])));
			enchant(player, stack, tool[1], Integer.parseInt(tool[2]));
			hand(player, stack);
		}
		if (def.id().equals("scout_map") && onlyOnce) hand(player, scoutMap(player));
	}

	protected void hand(ServerPlayer player, ItemStack stack) {
		stack.set(Marks.AUCTIONED, true);
		if (!player.getInventory().add(stack)) player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
	}

	private static void enchant(ServerPlayer player, ItemStack stack, String id, int level) {
		player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(ResourceKey.create(Registries.ENCHANTMENT, Identifier.withDefaultNamespace(id)))
				.ifPresent(e -> stack.enchant(e, level));
	}

	private static ItemStack stack(ServerPlayer player, com.google.gson.JsonObject json) {
		var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Identifier.parse(json.get("id").getAsString()));
		ItemStack stack = new ItemStack(item, json.get("count").getAsInt());
		if (json.has("growing")) return Gadgets.growing(player.registryAccess(), 0);
		if (json.has("potion")) {
			var potion = net.minecraft.core.registries.BuiltInRegistries.POTION.get(Identifier.withDefaultNamespace(json.get("potion").getAsString())).orElseThrow();
			stack = net.minecraft.world.item.alchemy.PotionContents.createItemStack(item, potion);
		}
		if (json.has("enchantments")) {
			for (var entry : json.getAsJsonObject("enchantments").entrySet()) enchant(player, stack, entry.getKey(), entry.getValue().getAsInt());
		}
		if (json.has("durability")) stack.setDamageValue(stack.getMaxDamage() - json.get("durability").getAsInt());
		return stack;
	}

	private ItemStack scoutMap(ServerPlayer player) {
		BlockPos home = match.spawnOf(player);
		ItemStack map = net.minecraft.world.item.MapItem.create(match.server.overworld(), home.getX(), home.getZ(), (byte) 2, true, true);
		net.minecraft.world.item.MapItem.renderBiomePreviewMap(match.server.overworld(), map);
		return map;
	}

	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		saved.forEach((id, t) -> tag.put(id.toString(), t));
		tag.put("powers", powers.save());
		return tag;
	}

	public void load(CompoundTag tag) {
		powers.load(tag.getCompoundOrEmpty("powers"));
		tag.keySet().stream().filter(k -> !k.equals("powers")).forEach(k -> saved.put(UUID.fromString(k), tag.getCompoundOrEmpty(k)));
	}
}
