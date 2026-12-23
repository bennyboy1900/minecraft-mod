package dev.lockout.swap;

import dev.lockout.core.RewardDef;
import dev.lockout.game.Abilities;
import dev.lockout.game.Loadout;
import dev.lockout.game.Match;
import dev.lockout.game.PlayerData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** The abilities that only exist in Death Swap: building traps, getting out of them and playing with the clock. */
final class SwapAbilities extends Abilities {
	private static final Set<Block> NASTY = Set.of(Blocks.LAVA, Blocks.TNT, Blocks.FIRE, Blocks.SOUL_FIRE, Blocks.MAGMA_BLOCK, Blocks.POWDER_SNOW, Blocks.CACTUS,
			Blocks.COBWEB, Blocks.SWEET_BERRY_BUSH, Blocks.WITHER_ROSE, Blocks.POINTED_DRIPSTONE, Blocks.DISPENSER, Blocks.TRIPWIRE_HOOK, Blocks.CAMPFIRE,
			Blocks.SOUL_CAMPFIRE, Blocks.TRAPPED_CHEST, Blocks.RESPAWN_ANCHOR, Blocks.SCULK_SHRIEKER, Blocks.SPAWNER);
	private final SwapMode mode;

	SwapAbilities(SwapMode mode, Match match, Function<PlayerData, Loadout> loadouts) {
		super(match, loadouts);
		this.mode = mode;
	}

	@Override
	protected boolean special(ServerPlayer player, RewardDef def) {
		return switch (def.id()) {
			case "trap_sense" -> sense(player, (int) def.param("radius", 10));
			case "fire_ward" -> {
				player.clearFire();
				player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, (int) def.param("duration", 10) * 20));
				lasting(player, def);
				play(player, SoundEvents.FIRE_EXTINGUISH, 0.7F, 1.2F);
				yield true;
			}
			case "iron_skin" -> {
				player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, (int) def.param("duration", 8) * 20, 2));
				lasting(player, def);
				play(player, SoundEvents.ARMOR_EQUIP_NETHERITE.value(), 1, 0.8F);
				yield true;
			}
			case "phase_step" -> phase(player, (int) def.param("distance", 8));
			case "tunnel" -> tunnel(player, (int) def.param("distance", 8));
			case "tnt_throw" -> {
				PrimedTnt tnt = new PrimedTnt(player.level(), player.getX(), player.getEyeY() - 0.3, player.getZ(), player);
				tnt.setFuse(60);
				tnt.setDeltaMovement(player.getLookAngle().scale(1.1).add(0, 0.15, 0));
				player.level().addFreshEntity(tnt);
				play(player, SoundEvents.TNT_PRIMED, 1, 1);
				yield true;
			}
			case "web_throw" -> web(player, (int) def.param("duration", 12) * 20);
			case "false_alarm" -> {
				mode.falseAlarm(player);
				yield true;
			}
			case "impatience" -> {
				if (mode.hasten()) yield true;
				match.deny(player, "lockout.error.swap_soon");
				yield false;
			}
			case "anchor" -> {
				match.data(player).stats.put("anchored", 1);
				say(player, "lockout.swap.anchored");
				play(player, SoundEvents.ANVIL_LAND, 0.5F, 0.6F);
				yield true;
			}
			case "spyhole" -> spy(player);
			case "ice_tomb" -> freeze(player, def);
			case "ejector_seat" -> {
				match.data(player).stats.put("ejector_seat", 1);
				say(player, "lockout.swap.ejector_seat");
				play(player, SoundEvents.CROSSBOW_LOADING_END.value(), 1, 0.6F);
				yield true;
			}
			case "camouflage" -> camouflage(player, (int) def.param("radius", 5), (int) def.param("duration", 300) * 20);
			case "pitfall" -> {
				match.data(player).stats.put("pitfall", 1);
				say(player, "lockout.swap.pitfall");
				play(player, SoundEvents.PISTON_CONTRACT, 0.8F, 0.6F);
				yield true;
			}
			default -> false;
		};
	}

	/** Lets the HUD show how long it still works. */
	private void lasting(ServerPlayer player, RewardDef def) {
		match.data(player).stats.put("until:" + def.id(), match.runningTicks() + (int) def.param("duration", 5) * 20);
	}

	/** Ice all around, floor and lid included, so that it also catches somebody who falls. */
	private boolean freeze(ServerPlayer player, RewardDef def) {
		ServerLevel level = player.level();
		int ticks = (int) def.param("duration", 5) * 20;
		player.stopRiding();
		BlockPos feet = player.blockPosition();
		player.teleportTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
		push(player, Vec3.ZERO);
		player.fallDistance = 0;
		player.clearFire();
		for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-1, -1, -1), feet.offset(1, 2, 1))) {
			boolean inside = pos.getX() == feet.getX() && pos.getZ() == feet.getZ() && (pos.getY() == feet.getY() || pos.getY() == feet.getY() + 1);
			BlockState state = level.getBlockState(pos);
			if (inside) {
				if (!state.getFluidState().isEmpty() || !state.getCollisionShape(level, pos).isEmpty()) match.temp.put(level, pos, Blocks.AIR.defaultBlockState(), ticks);
			} else if (state.canBeReplaced() || state.getCollisionShape(level, pos).isEmpty()) {
				boolean corner = pos.getX() != feet.getX() && pos.getZ() != feet.getZ();
				match.temp.put(level, pos, (corner ? Blocks.PACKED_ICE : Blocks.ICE).defaultBlockState(), ticks);
			}
		}
		lasting(player, def);
		level.sendParticles(ParticleTypes.SNOWFLAKE, player.getX(), player.getY() + 1, player.getZ(), 80, 0.8, 0.9, 0.8, 0.05);
		play(player, SoundEvents.PLAYER_HURT_FREEZE, 1, 0.8F);
		play(player, net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("block.glass.place")), 1, 0.6F);
		return true;
	}

	private boolean sense(ServerPlayer player, int radius) {
		ServerLevel level = player.level();
		BlockPos center = player.blockPosition();
		long[] found = BlockPos.betweenClosedStream(center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius))
				.filter(p -> p.closerThan(center, radius) && nasty(level.getBlockState(p))).limit(400).mapToLong(BlockPos::asLong).toArray();
		CompoundTag tag = new CompoundTag();
		tag.putLongArray("ores", found);
		match.effect(player, "ores", tag);
		if (found.length == 0) say(player, "lockout.swap.nothing_nasty");
		play(player, SoundEvents.AMETHYST_BLOCK_CHIME, 1, 0.5F);
		return true;
	}

	private static boolean nasty(BlockState state) {
		return NASTY.contains(state.getBlock()) || state.getFluidState().is(FluidTags.LAVA) || state.getBlock() instanceof BasePressurePlateBlock || state.getBlock() instanceof TripWireBlock;
	}

	/** Looks behind the first wall in the line of sight for enough room to stand or fall. */
	private boolean phase(ServerPlayer player, int distance) {
		ServerLevel level = player.level();
		Vec3 look = player.getLookAngle();
		boolean wall = false;
		for (double way = 0.5; way <= distance + 0.01; way += 0.25) {
			Vec3 feet = player.position().add(look.scale(way));
			BlockPos at = BlockPos.containing(feet.add(0, 0.05, 0));
			boolean room = free(level, at) && free(level, at.above());
			if (!room) {
				wall = true;
				continue;
			}
			if (!wall || !level.getWorldBorder().isWithinBounds(at) || !level.isInWorldBounds(at)) continue;
			Vec3 from = player.position();
			player.stopRiding();
			player.teleportTo(at.getX() + 0.5, at.getY() + 0.02, at.getZ() + 0.5);
			player.fallDistance = 0;
			level.sendParticles(ParticleTypes.REVERSE_PORTAL, from.x, from.y + 1, from.z, 40, 0.3, 0.6, 0.3, 0.05);
			level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 1, player.getZ(), 40, 0.3, 0.6, 0.3, 0.05);
			play(player, SoundEvents.CHORUS_FRUIT_TELEPORT, 1, 0.8F);
			return true;
		}
		match.deny(player, wall ? "lockout.error.no_safe_spot" : "lockout.error.no_wall");
		return false;
	}

	private static boolean free(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && !level.getFluidState(pos).is(FluidTags.LAVA);
	}

	private boolean tunnel(ServerPlayer player, int distance) {
		ServerLevel level = player.level();
		boolean any = false;
		for (int i = 0; i <= distance; i++) {
			BlockPos head = BlockPos.containing(player.getEyePosition().add(player.getLookAngle().scale(i)));
			for (BlockPos pos : List.of(head, head.below())) {
				BlockState state = level.getBlockState(pos);
				float hardness = state.getDestroySpeed(level, pos);
				if (state.isAir() || hardness < 0 || hardness > 30 || state.hasBlockEntity() || !state.getFluidState().isEmpty()) continue;
				any |= level.destroyBlock(pos, true, player);
			}
		}
		if (!any) match.deny(player, "lockout.error.no_wall");
		else play(player, SoundEvents.GENERIC_EXPLODE.value(), 0.3F, 1.8F);
		return any;
	}

	private boolean web(ServerPlayer player, int ticks) {
		var hit = aim(player, 28);
		if (hit.getType() == HitResult.Type.MISS) {
			match.deny(player, "lockout.error.no_target");
			return false;
		}
		BlockPos center = hit.getBlockPos().relative(hit.getDirection());
		boolean any = false;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-1, 0, -1), center.offset(1, 1, 1))) {
			if (player.level().getBlockState(pos).isAir()) any |= match.temp.put(player.level(), pos, Blocks.COBWEB.defaultBlockState(), ticks);
		}
		play(player, SoundEvents.SPIDER_AMBIENT, 0.8F, 1.4F);
		return any;
	}

	private boolean spy(ServerPlayer player) {
		List<ServerPlayer> others = mode.standing().stream().filter(p -> match.data(p).team != match.data(player).team).toList();
		if (others.isEmpty()) {
			match.deny(player, "lockout.error.no_target");
			return false;
		}
		ServerPlayer target = others.get(player.getRandom().nextInt(others.size()));
		CompoundTag tag = new CompoundTag();
		tag.putString("name", match.data(target).name);
		tag.putString("dimension", target.level().dimension().identifier().getPath());
		tag.putString("biome", target.level().getBiome(target.blockPosition()).unwrapKey().map(k -> k.identifier().toLanguageKey("biome")).orElse(""));
		tag.putInt("y", target.getBlockY());
		tag.putFloat("health", target.getHealth());
		BlockState below = target.level().getBlockState(target.getBlockPosBelowThatAffectsMyMovement());
		tag.putString("ground", below.getBlock().getDescriptionId());
		match.effect(player, "swap_spy", tag);
		play(player, SoundEvents.SPYGLASS_USE, 1, 1);
		return true;
	}

	// ------------------------------------------------------------------ traps that look harmless

	/** A block that pretends to be another one. Only what the players see changes. */
	private record Disguise(ServerLevel level, BlockPos pos, BlockState real, BlockState look, int until) {
	}

	/** A shaft that opens a moment after the swap. */
	private record Pit(ServerLevel level, BlockPos top, int at) {
	}

	private final List<Disguise> disguises = new ArrayList<>();
	private final List<Pit> pits = new ArrayList<>();
	/** Same record: the place and the moment somebody takes off. */
	private final List<Pit> seats = new ArrayList<>();
	private boolean mirroring;

	private boolean camouflage(ServerPlayer player, int radius, int ticks) {
		ServerLevel level = player.level();
		BlockPos center = player.blockPosition();
		int before = disguises.size();
		for (BlockPos p : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius))) {
			if (disguises.size() - before >= 120) break;
			BlockPos pos = p.immutable();
			BlockState real = level.getBlockState(pos);
			BlockState look = harmless(level, pos, real);
			if (look == null || match.temp.contains(level, pos) || disguises.stream().anyMatch(d -> d.level == level && d.pos.equals(pos))) continue;
			disguises.add(new Disguise(level, pos, real, look, match.runningTicks() + ticks));
			level.sendParticles(ParticleTypes.WITCH, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 3, 0.3, 0.2, 0.3, 0);
		}
		if (disguises.size() == before) {
			match.deny(player, "lockout.error.nothing_to_hide");
			return false;
		}
		player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("lockout.swap.hidden", disguises.size() - before).withColor(0xFFC83D));
		play(player, SoundEvents.ILLUSIONER_PREPARE_MIRROR, 1, 1.2F);
		paint();
		return true;
	}

	/**
	 * What a nasty block should look like, or null to leave it alone. A solid look on something soft would hold the victim
	 * on its own screen, so lava turns into water and never into grass.
	 */
	private static BlockState harmless(ServerLevel level, BlockPos pos, BlockState real) {
		if (real.is(Blocks.LAVA)) return Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, real.getValue(net.minecraft.world.level.block.LiquidBlock.LEVEL));
		if (real.getBlock() instanceof BasePressurePlateBlock || real.getBlock() instanceof TripWireBlock || real.is(Blocks.TRIPWIRE_HOOK) || real.is(Blocks.WITHER_ROSE)
				|| real.is(Blocks.REDSTONE_WIRE)) return Blocks.AIR.defaultBlockState();
		if (!real.is(Blocks.TNT) && !real.is(Blocks.MAGMA_BLOCK)) return null;
		// The most common solid neighbour is the best disguise.
		java.util.Map<BlockState, Integer> around = new java.util.HashMap<>();
		for (BlockPos p : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, 1, 2))) {
			BlockState state = level.getBlockState(p);
			if (state.isCollisionShapeFullBlock(level, p) && !nasty(state) && !state.hasBlockEntity()) around.merge(state, p.getY() == pos.getY() ? 3 : 1, Integer::sum);
		}
		return around.entrySet().stream().max(java.util.Map.Entry.comparingByValue()).map(java.util.Map.Entry::getKey).orElse(Blocks.STONE.defaultBlockState());
	}

	private void paint() {
		int now = match.runningTicks();
		disguises.removeIf(d -> {
			if (!d.level.isLoaded(d.pos)) return d.until <= now;
			boolean over = d.until <= now || d.level.getBlockState(d.pos) != d.real;
			if (!over) match.temp.paint(d.level, d.pos, d.look, 40);
			return over;
		});
	}

	private void open(Pit pit) {
		ServerLevel level = pit.level;
		int depth = Math.min(18, pit.top.getY() - level.getMinY() - 5);
		for (int down = 1; down <= depth; down++) {
			for (int x = -1; x <= 1; x++) {
				for (int z = -1; z <= 1; z++) {
					BlockPos pos = pit.top.offset(x, -down, z);
					BlockState state = level.getBlockState(pos);
					if (!state.getFluidState().isEmpty() || state.getDestroySpeed(level, pos) < 0) continue;
					match.temp.put(level, pos, Blocks.AIR.defaultBlockState(), 20 * 40);
				}
			}
		}
		Vec3 at = Vec3.atBottomCenterOf(pit.top);
		level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 40, 1, 0.1, 1, 0.02);
		level.playSound(null, pit.top, SoundEvents.PISTON_EXTEND, net.minecraft.sounds.SoundSource.PLAYERS, 1.5F, 0.5F);
		level.playSound(null, pit.top, SoundEvents.IRON_TRAPDOOR_OPEN, net.minecraft.sounds.SoundSource.PLAYERS, 1.5F, 0.5F);
	}

	@Override
	public void tickWorld() {
		super.tickWorld();
		int now = match.runningTicks();
		if (now % 20 == 0) paint();
		seats.removeIf(seat -> {
			Vec3 at = Vec3.atBottomCenterOf(seat.top);
			if (now < seat.at) {
				if (now % 5 == 0) seat.level.playSound(null, seat.top, SoundEvents.NOTE_BLOCK_HAT.value(), net.minecraft.sounds.SoundSource.PLAYERS, 1, 1.6F);
				seat.level.sendParticles(ParticleTypes.SMOKE, at.x, at.y + 0.1, at.z, 4, 0.3, 0.05, 0.3, 0.02);
				return false;
			}
			for (ServerPlayer p : match.playing()) {
				if (p.level() != seat.level || p.position().distanceTo(at) > 3) continue;
				p.stopRiding();
				push(p, new Vec3(0, 2, 0));
			}
			seat.level.sendParticles(ParticleTypes.FIREWORK, at.x, at.y + 0.5, at.z, 60, 0.2, 0.4, 0.2, 0.25);
			seat.level.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 0.2, at.z, 40, 0.6, 0.1, 0.6, 0.1);
			seat.level.playSound(null, seat.top, SoundEvents.FIREWORK_ROCKET_LAUNCH, net.minecraft.sounds.SoundSource.PLAYERS, 2, 0.8F);
			return true;
		});
		pits.removeIf(pit -> {
			if (now < pit.at) {
				// A short crumbling is all the warning there is.
				if (now % 5 == 0) {
					BlockState ground = pit.level.getBlockState(pit.top.below());
					if (!ground.isAir()) pit.level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, ground), pit.top.getX() + 0.5, pit.top.getY() + 0.1, pit.top.getZ() + 0.5, 25, 1, 0.05, 1, 0.02);
					pit.level.playSound(null, pit.top, net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("block.gravel.break")), net.minecraft.sounds.SoundSource.PLAYERS, 1, 0.6F);
				}
				return false;
			}
			open(pit);
			return true;
		});
	}

	void karma(ServerPlayer victim, ServerPlayer builder, float damage) {
		// Two players who took each other's place would otherwise hurt each other forever.
		if (mirroring) return;
		mirroring = true;
		try {
			builder.hurtServer(builder.level(), builder.damageSources().magic(), damage * (float) dev.lockout.Lockout.data().rewards.get("karma").param("share", 0.5));
		} finally {
			mirroring = false;
		}
		builder.level().sendParticles(ParticleTypes.SOUL, builder.getX(), builder.getY() + 1, builder.getZ(), 10, 0.3, 0.5, 0.3, 0.05);
		play(builder, SoundEvents.SOUL_ESCAPE.value(), 1.5F, 0.8F);
		builder.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("lockout.swap.karma", match.data(victim).name).withColor(0x4FD3BF));
	}

	/** Explosions reach the Demolisher only a little. */
	@Override
	public float damageTaken(ServerPlayer player, net.minecraft.world.damagesource.DamageSource source, float amount) {
		if (running(player, "ice_tomb") && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return 0;
		float left = super.damageTaken(player, source, amount);
		return source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION) && has(player, "demolisher") ? left * 0.25F : left;
	}

	/** Everything that belongs to the moment of a swap. */
	void swapped(ServerPlayer player, ServerLevel leftLevel, Vec3 left) {
		powers.forget(player);
		if (match.data(player).stat("pitfall") == 1) {
			match.data(player).stats.put("pitfall", 0);
			pits.add(new Pit(leftLevel, BlockPos.containing(left.x, left.y + 0.2, left.z), match.runningTicks() + 25));
		}
		if (match.data(player).stat("ejector_seat") == 1) {
			match.data(player).stats.put("ejector_seat", 0);
			seats.add(new Pit(leftLevel, BlockPos.containing(left.x, left.y + 0.2, left.z), match.runningTicks() + 25));
		}
		if (has(player, "parting_gift")) {
			PrimedTnt tnt = new PrimedTnt(leftLevel, left.x, left.y + 0.2, left.z, player);
			tnt.setFuse(50);
			leftLevel.addFreshEntity(tnt);
			leftLevel.playSound(null, left.x, left.y, left.z, SoundEvents.TNT_PRIMED, net.minecraft.sounds.SoundSource.PLAYERS, 1, 1);
		}
		if (has(player, "arrival_shield")) {
			player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 100, 1));
			player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100));
		}
		if (has(player, "trap_supply")) {
			String[][] loads = {{"tnt:3", "flint_and_steel:1"}, {"lava_bucket:1", "sand:16"}, {"cobweb:6", "gravel:24"}, {"oak_pressure_plate:3", "tnt:2", "redstone:6"},
					{"water_bucket:1", "ladder:12"}, {"pointed_dripstone:10", "oak_trapdoor:6"}, {"powder_snow_bucket:2", "white_wool:16"}, {"obsidian:8", "magma_block:8"}};
			for (String load : loads[player.getRandom().nextInt(loads.length)]) {
				String[] parts = load.split(":");
				var stack = new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(
						net.minecraft.resources.Identifier.withDefaultNamespace(parts[0])), Integer.parseInt(parts[1]));
				if (!player.getInventory().add(stack)) player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
			}
		}
	}
}
