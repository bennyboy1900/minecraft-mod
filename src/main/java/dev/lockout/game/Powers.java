package dev.lockout.game;

import dev.lockout.core.RewardDef;
import dev.lockout.events.Run;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/** The bigger abilities: everything here goes on for a while after the key was pressed. The clients draw it from "power" effects. */
public final class Powers {
	/** How far back the rewind reaches, and how long it takes to get there. */
	private static final int MEMORY = 120;
	private static final int REWIND = 16;
	private static final int OUT = 18;
	private static final int BACK = 14;
	private static final int HOLD = 20 * 20;

	private record Frame(Vec3 pos, float yaw, float pitch, float health) {
	}

	private static final class State {
		final ArrayDeque<Frame> past = new ArrayDeque<>();
		ServerLevel level;
		List<Frame> rewinding;
		int step;
		BlockState held;
		int heldUntil;
		int hits;
		int lastHit;
	}

	/** A tool on its way through the rock and back. */
	private static final class Boomerang {
		ServerPlayer owner;
		ServerLevel level;
		ItemStack tool;
		Vec3 from;
		Vec3 way;
		double reach;
		int age;
		int turned = -1;
		Vec3 at;
		final List<ItemEntity> carried = new ArrayList<>();
		final Set<UUID> hit = new HashSet<>();
	}

	private record Thrown(Entity block, ServerPlayer owner, int until, Set<UUID> hit) {
	}

	private record Decoy(Mannequin doll, ServerPlayer owner, int until) {
	}

	/** Rows of a wall come out of the ground one after the other. */
	private record Rising(ServerLevel level, List<BlockPos> row, BlockState block, Vec3 way, ServerPlayer owner, int at, int until) {
	}

	private record Pack(List<Wolf> wolves, ServerPlayer owner, int until) {
	}

	/** A place where time stands still, and everybody it holds. */
	private record Halt(ServerLevel level, Vec3 center, double radius, ServerPlayer owner, int until, Set<Mob> frozen, Map<Projectile, Vec3> shots) {
	}

	private final Match match;
	private final Abilities abilities;
	private final Map<UUID, State> states = new HashMap<>();
	private final Map<UUID, CompoundTag> pockets = new HashMap<>();
	private final List<Boomerang> boomerangs = new ArrayList<>();
	private final List<Thrown> thrown = new ArrayList<>();
	private final List<Decoy> decoys = new ArrayList<>();
	private final List<Rising> rising = new ArrayList<>();
	private final List<Pack> packs = new ArrayList<>();
	private final List<Halt> halts = new ArrayList<>();
	private boolean arcing;

	Powers(Match match, Abilities abilities) {
		this.match = match;
		this.abilities = abilities;
	}

	private State state(ServerPlayer player) {
		return states.computeIfAbsent(player.getUUID(), k -> new State());
	}

	/** @return true when it worked and counts as a use, null when it is not one of these */
	Boolean use(ServerPlayer player, RewardDef def) {
		return switch (def.id()) {
			case "boomerang" -> boomerang(player, def.param("distance", 14));
			case "rewind" -> rewind(player);
			case "magic_carpet" -> carpet(player, def);
			case "mob_pocket" -> pocket(player);
			case "decoy" -> decoy(player, (int) def.param("duration", 12) * 20);
			case "telekinesis" -> telekinesis(player);
			case "earth_wall" -> wall(player, (int) def.param("duration", 12) * 20);
			case "wolf_pack" -> pack(player, (int) def.param("duration", 25) * 20);
			case "time_bubble" -> stop(player, def.param("radius", 7), (int) def.param("duration", 6) * 20);
			case "green_thumb" -> grow(player, (int) def.param("radius", 6));
			default -> null;
		};
	}

	// ------------------------------------------------------------------ helpers

	static CompoundTag tag(String what) {
		CompoundTag tag = new CompoundTag();
		tag.putString("what", what);
		return tag;
	}

	static CompoundTag put(CompoundTag tag, String name, Vec3 value) {
		tag.putDouble(name + "x", value.x);
		tag.putDouble(name + "y", value.y);
		tag.putDouble(name + "z", value.z);
		return tag;
	}

	static void show(Match match, ServerLevel level, CompoundTag tag) {
		tag.putString("dimension", level.dimension().identifier().toString());
		match.effect("power", tag);
	}

	static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
		level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
	}

	static SoundEvent named(String id) {
		return net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getValue(net.minecraft.resources.Identifier.parse(id));
	}

	static void particles(ServerLevel level, ParticleOptions type, Vec3 at, int count, double spread, double speed) {
		level.sendParticles(type, at.x, at.y, at.z, count, spread, spread, spread, speed);
	}

	/** The mob somebody looks at, unless a wall is in the way. */
	static LivingEntity target(ServerPlayer player, double distance, Predicate<LivingEntity> wanted) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getLookAngle().scale(distance));
		HitResult wall = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
		EntityHitResult hit = ProjectileUtil.getEntityHitResult(player.level(), player, eye, end, new AABB(eye, end).inflate(1),
				e -> e instanceof LivingEntity living && living.isAlive() && wanted.test(living), 0.35F);
		return hit == null ? null : (LivingEntity) hit.getEntity();
	}

	/** Bosses and the like cannot be carried, bubbled or thrown around. */
	static boolean ordinary(LivingEntity entity) {
		return entity instanceof Mob && entity.getMaxHealth() <= 100 && !entity.entityTags().contains("lockout_decor") && !entity.entityTags().contains(Run.TAG)
				&& !entity.is(EntityTypes.WITHER) && !entity.is(EntityTypes.ENDER_DRAGON) && !entity.is(EntityTypes.WARDEN);
	}

	// ------------------------------------------------------------------ boomerang

	private boolean boomerang(ServerPlayer player, double reach) {
		ItemStack tool = player.getMainHandItem();
		if (!tool.has(DataComponents.TOOL)) {
			match.deny(player, "lockout.error.hold_tool");
			return false;
		}
		Boomerang b = new Boomerang();
		b.owner = player;
		b.level = player.level();
		b.tool = tool;
		b.from = player.getEyePosition().add(0, -0.35, 0);
		b.way = player.getLookAngle();
		b.reach = reach;
		b.at = b.from;
		boomerangs.add(b);
		CompoundTag tag = put(put(tag("boomerang"), "from", b.from), "way", b.way);
		tag.putInt("player", player.getId());
		tag.putString("item", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(tool.getItem()).toString());
		tag.putDouble("reach", reach);
		show(match, b.level, tag);
		sound(b.level, b.from, SoundEvents.TRIDENT_THROW.value(), 0.9F, 0.8F);
		return true;
	}

	/** Slows down towards the turning point. The clients use the same curve. */
	public static double out(int age) {
		double t = Math.min(1, age / (double) OUT);
		return 1 - (1 - t) * (1 - t);
	}

	private boolean fly(Boomerang b) {
		b.age++;
		boolean lost = b.owner.isRemoved() || !b.owner.isAlive() || b.owner.level() != b.level;
		if (lost) return true;
		Vec3 before = b.at;
		if (b.turned < 0) {
			Vec3 next = b.from.add(b.way.scale(b.reach * out(b.age)));
			int steps = Math.max(1, (int) Math.ceil(next.distanceTo(before) / 0.4));
			for (int i = 1; i <= steps && b.turned < 0; i++) {
				Vec3 at = before.lerp(next, i / (double) steps);
				if (cut(b, BlockPos.containing(at)) && cut(b, BlockPos.containing(at.add(0, -1, 0)), true)) b.at = at;
				else turn(b);
			}
			if (b.age >= OUT && b.turned < 0) turn(b);
		} else {
			double t = (b.age - b.turned) / (double) BACK;
			Vec3 home = b.owner.position().add(0, 1, 0);
			b.at = b.at.lerp(home, Math.min(1, t * t + 0.08));
			if (t >= 1 || b.at.distanceTo(home) < 0.8) {
				for (ItemEntity item : b.carried) {
					if (item.isRemoved()) continue;
					item.setPos(b.owner.position().add(0, 0.3, 0));
					item.setDeltaMovement(Vec3.ZERO);
					item.setNoPickUpDelay();
				}
				sound(b.level, home, SoundEvents.ITEM_PICKUP, 0.8F, 0.8F);
				return true;
			}
		}
		for (ItemEntity item : b.level.getEntitiesOfClass(ItemEntity.class, new AABB(before, b.at).inflate(1.3))) if (!b.carried.contains(item)) b.carried.add(item);
		for (ItemEntity item : b.carried) {
			item.setPos(b.at);
			item.setDeltaMovement(Vec3.ZERO);
		}
		for (LivingEntity victim : b.level.getEntitiesOfClass(LivingEntity.class, new AABB(before, b.at).inflate(0.6), e -> e != b.owner && !(e instanceof ServerPlayer p && match.data(p).team == match.data(b.owner).team))) {
			if (!b.hit.add(victim.getUUID())) continue;
			victim.hurtServer(b.level, b.level.damageSources().playerAttack(b.owner), (float) b.owner.getAttributeValue(Attributes.ATTACK_DAMAGE));
		}
		if (b.age % 3 == 0) sound(b.level, b.at, SoundEvents.PLAYER_ATTACK_SWEEP, 0.5F, 1.5F);
		return false;
	}

	private void turn(Boomerang b) {
		b.turned = b.age;
		CompoundTag tag = put(tag("boomerang_turn"), "at", b.at);
		tag.putInt("player", b.owner.getId());
		show(match, b.level, tag);
	}

	private boolean cut(Boomerang b, BlockPos pos) {
		return cut(b, pos, false);
	}

	/** @param optional the row below makes room to walk, but never stops the flight */
	private boolean cut(Boomerang b, BlockPos pos, boolean optional) {
		BlockState state = b.level.getBlockState(pos);
		if (state.getCollisionShape(b.level, pos).isEmpty() && state.getDestroySpeed(b.level, pos) <= 0 || !state.getFluidState().isEmpty()) return true;
		float hardness = state.getDestroySpeed(b.level, pos);
		// The tool has to stay in hand, because it is what breaks the blocks.
		if (b.owner.getMainHandItem() != b.tool || b.tool.isEmpty()) return optional;
		if (hardness < 0 || hardness > 5 || state.hasBlockEntity() || !b.tool.isCorrectToolForDrops(state) && state.requiresCorrectToolForDrops()) return optional;
		if (optional && b.tool.getDestroySpeed(state) <= 1) return true;
		b.level.levelEvent(2001, pos, Block.getId(state));
		return b.owner.gameMode.destroyBlock(pos) || optional;
	}

	// ------------------------------------------------------------------ rewind

	/** A swap or a new life has no past. */
	public void forget(ServerPlayer player) {
		State state = state(player);
		state.past.clear();
		state.rewinding = null;
	}

	private void remember(ServerPlayer player, State state) {
		if (state.level != player.level()) state.past.clear();
		state.level = player.level();
		state.past.add(new Frame(player.position(), player.getYRot(), player.getXRot(), player.getHealth()));
		if (state.past.size() > MEMORY) state.past.poll();
	}

	private boolean rewind(ServerPlayer player) {
		State state = state(player);
		if (state.past.size() < 30 || state.level != player.level()) {
			match.deny(player, "lockout.error.no_past");
			return false;
		}
		state.rewinding = new ArrayList<>(state.past).reversed();
		state.step = 0;
		CompoundTag tag = tag("rewind");
		tag.putInt("player", player.getId());
		tag.putInt("ticks", REWIND);
		ListTag path = new ListTag();
		for (int i = 0; i < state.rewinding.size(); i += 4) {
			Frame f = state.rewinding.get(i);
			for (double d : new double[] {f.pos.x, f.pos.y, f.pos.z, f.yaw}) path.add(DoubleTag.valueOf(d));
		}
		tag.put("path", path);
		show(match, player.level(), tag);
		player.stopRiding();
		sound(player.level(), player.position(), SoundEvents.BEACON_DEACTIVATE, 0.9F, 1.8F);
		return true;
	}

	private void rewinding(ServerPlayer player, State state) {
		state.step++;
		List<Frame> frames = state.rewinding;
		double t = Math.min(1, state.step / (double) REWIND);
		double eased = t * t * (3 - 2 * t);
		Frame frame = frames.get((int) Math.round(eased * (frames.size() - 1)));
		player.teleportTo(player.level(), frame.pos.x, frame.pos.y, frame.pos.z, Set.of(), frame.yaw, frame.pitch, true);
		player.setDeltaMovement(Vec3.ZERO);
		player.fallDistance = 0;
		if (state.step % 3 == 0) sound(player.level(), frame.pos, SoundEvents.NOTE_BLOCK_HAT.value(), 0.7F, 2 - (float) t);
		if (t < 1) return;
		Frame oldest = frames.getLast();
		player.setHealth(Math.max(player.getHealth(), Math.min(player.getMaxHealth(), oldest.health)));
		player.clearFire();
		forget(player);
		sound(player.level(), player.position(), SoundEvents.BEACON_ACTIVATE, 0.8F, 1.8F);
		particles(player.level(), ParticleTypes.REVERSE_PORTAL, player.position().add(0, 1, 0), 50, 0.4, 0.06);
	}

	// ------------------------------------------------------------------ magic carpet

	private boolean carpet(ServerPlayer player, RewardDef def) {
		int ticks = (int) def.param("duration", 10) * 20;
		player.stopRiding();
		match.data(player).stats.put("until:magic_carpet", match.runningTicks() + ticks);
		CompoundTag tag = tag("carpet");
		tag.putInt("player", player.getId());
		tag.putInt("ticks", ticks);
		show(match, player.level(), tag);
		Abilities.push(player, new Vec3(player.getDeltaMovement().x, 0.55, player.getDeltaMovement().z));
		sound(player.level(), player.position(), SoundEvents.ELYTRA_FLYING, 0.25F, 1.6F);
		sound(player.level(), player.position(), named("block.wool.place"), 1, 0.7F);
		return true;
	}

	private void riding(ServerPlayer player) {
		int left = match.data(player).stat("until:magic_carpet") - match.runningTicks();
		if (left < 0) return;
		player.fallDistance = 0;
		if (left == 60) player.sendOverlayMessage(Component.translatable("lockout.ability.carpet_ends").withColor(0xFF8A2B));
		// Nobody is dropped out of the sky.
		if (left <= 1) player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 160, 0, true, false));
	}

	// ------------------------------------------------------------------ mob in the pocket

	private boolean pocket(ServerPlayer player) {
		CompoundTag inside = pockets.get(player.getUUID());
		return inside == null ? catchMob(player) : release(player, inside);
	}

	private boolean catchMob(ServerPlayer player) {
		LivingEntity mob = target(player, 8, Powers::ordinary);
		if (mob == null) {
			match.deny(player, "lockout.error.no_mob");
			return false;
		}
		ServerLevel level = player.level();
		mob.stopRiding();
		mob.ejectPassengers();
		TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
		if (!mob.save(out)) {
			match.deny(player, "lockout.error.no_mob");
			return false;
		}
		pockets.put(player.getUUID(), out.buildResult());
		CompoundTag tag = put(tag("pocket"), "at", mob.getBoundingBox().getCenter());
		tag.putInt("player", player.getId());
		tag.putFloat("size", Math.max(mob.getBbWidth(), mob.getBbHeight()));
		show(match, level, tag);
		sound(level, mob.position(), SoundEvents.BUNDLE_INSERT, 1.5F, 0.7F);
		player.sendOverlayMessage(Component.translatable("lockout.ability.pocketed", mob.getDisplayName()).withColor(0xFFC83D));
		mob.discard();
		match.markDirty();
		return false;
	}

	private boolean release(ServerPlayer player, CompoundTag inside) {
		ServerLevel level = player.level();
		Vec3 look = player.getLookAngle();
		Entity mob = EntityType.loadEntityRecursive(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), inside), level, EntitySpawnReason.BUCKET, EntityProcessor.NOP);
		if (mob == null) {
			pockets.remove(player.getUUID());
			return false;
		}
		Vec3 at = player.getEyePosition().add(look.scale(1 + mob.getBbWidth() / 2)).add(0, -mob.getBbHeight() / 2, 0);
		mob.snapTo(at.x, at.y, at.z, player.getYRot(), 0);
		if (!level.noCollision(mob)) mob.snapTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0);
		mob.setDeltaMovement(look.scale(1.15).add(0, 0.2, 0));
		mob.fallDistance = 0;
		if (!level.tryAddFreshEntityWithPassengers(mob)) {
			match.deny(player, "lockout.error.no_safe_spot");
			return false;
		}
		pockets.remove(player.getUUID());
		mob.needsSync = true;
		// Being unpacked is not something a creeper takes calmly.
		if (mob instanceof Creeper creeper) creeper.ignite();
		particles(level, ParticleTypes.POOF, at.add(0, mob.getBbHeight() / 2, 0), 20, 0.3, 0.05);
		sound(level, at, SoundEvents.BUNDLE_DROP_CONTENTS, 1.5F, 0.8F);
		sound(level, at, SoundEvents.SNOWBALL_THROW, 1, 0.6F);
		return true;
	}

	/** Translation key of what is in the pocket, for the HUD. */
	String pocketed(ServerPlayer player) {
		CompoundTag inside = pockets.get(player.getUUID());
		return inside == null ? "" : "entity." + inside.getStringOr("id", "").replace(':', '.');
	}

	// ------------------------------------------------------------------ decoy

	private boolean decoy(ServerPlayer player, int ticks) {
		ServerLevel level = player.level();
		Mannequin doll = EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.COMMAND);
		if (doll == null) return false;
		doll.setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(player.getGameProfile()));
		for (EquipmentSlot slot : EquipmentSlot.values()) if (slot != EquipmentSlot.BODY && slot != EquipmentSlot.SADDLE) doll.setItemSlot(slot, player.getItemBySlot(slot).copy());
		doll.snapTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
		doll.setYHeadRot(player.getYHeadRot());
		doll.setYBodyRot(player.getYRot());
		doll.setCustomName(player.getDisplayName());
		level.addFreshEntity(doll);
		// Marked only now: a doll that comes back with a loaded chunk belongs to nobody and vanishes.
		doll.addTag(Run.TAG);
		decoys.add(new Decoy(doll, player, match.runningTicks() + ticks));
		player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 80, 0, false, false));
		player.addEffect(new MobEffectInstance(MobEffects.SPEED, 80, 0, false, false));
		particles(level, ParticleTypes.LARGE_SMOKE, player.position().add(0, 1, 0), 30, 0.4, 0.02);
		sound(level, player.position(), SoundEvents.ILLUSIONER_MIRROR_MOVE, 1, 1.1F);
		return true;
	}

	private boolean lure(Decoy d) {
		ServerLevel level = (ServerLevel) d.doll.level();
		boolean over = match.runningTicks() >= d.until;
		if (!d.doll.isAlive() || d.doll.isRemoved() || over) {
			Vec3 at = d.doll.position().add(0, 0.9, 0);
			for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, d.doll.getBoundingBox().inflate(4), Powers::ordinary)) {
				Vec3 away = mob.position().subtract(d.doll.position()).multiply(1, 0, 1).normalize();
				mob.setDeltaMovement(away.x * 0.9, 0.4, away.z * 0.9);
				mob.needsSync = true;
			}
			show(match, level, put(tag("decoy_pop"), "at", at));
			particles(level, ParticleTypes.CLOUD, at, 30, 0.3, 0.15);
			sound(level, at, SoundEvents.CHICKEN_EGG, 1.2F, 0.6F);
			sound(level, at, SoundEvents.WIND_CHARGE_BURST.value(), 0.8F, 1.3F);
			d.doll.discard();
			return true;
		}
		if (match.runningTicks() % 5 == 0) {
			for (Mob mob : level.getEntitiesOfClass(Mob.class, d.doll.getBoundingBox().inflate(20, 8, 20), m -> m.getType().getCategory() == MobCategory.MONSTER && ordinary(m))) {
				if (mob.getTarget() == null || mob.getTarget() == d.owner) mob.setTarget(d.doll);
			}
		}
		if (match.runningTicks() % 30 == 0) d.doll.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
		return false;
	}

	/** Mobs do not see somebody whose double is right there. */
	double visibility(ServerPlayer player) {
		return decoys.stream().anyMatch(d -> d.owner == player) ? 0.1 : 1;
	}

	// ------------------------------------------------------------------ telekinesis

	private boolean telekinesis(ServerPlayer player) {
		State state = state(player);
		return state.held == null ? lift(player, state) : hurl(player, state, 1.7);
	}

	private boolean lift(ServerPlayer player, State state) {
		ServerLevel level = player.level();
		var hit = abilities.aim(player, 16);
		BlockPos pos = hit.getBlockPos();
		BlockState block = level.getBlockState(pos);
		float hardness = block.getDestroySpeed(level, pos);
		if (hit.getType() == HitResult.Type.MISS || block.isAir() || hardness < 0 || hardness > 5 || block.hasBlockEntity() || !block.isCollisionShapeFullBlock(level, pos)
				|| match.temp.contains(level, pos) || match.markedBlocks.contains(GlobalPos.of(level.dimension(), pos))) {
			match.deny(player, "lockout.error.not_liftable");
			return false;
		}
		level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		state.held = block;
		state.heldUntil = match.runningTicks() + HOLD;
		CompoundTag tag = put(tag("lift"), "at", Vec3.atCenterOf(pos));
		tag.putInt("player", player.getId());
		tag.putInt("block", Block.getId(block));
		tag.putInt("ticks", HOLD);
		show(match, level, tag);
		particles(level, new BlockParticleOption(ParticleTypes.BLOCK, block), Vec3.atCenterOf(pos), 40, 0.35, 0.05);
		level.levelEvent(2001, pos, Block.getId(block));
		sound(level, player.position(), SoundEvents.EVOKER_CAST_SPELL, 0.6F, 1.4F);
		return false;
	}

	private boolean hurl(ServerPlayer player, State state, double speed) {
		ServerLevel level = player.level();
		Vec3 look = player.getLookAngle();
		BlockPos start = null;
		for (double way : new double[] {1.8, 1, 0}) {
			BlockPos at = BlockPos.containing(player.getEyePosition().add(look.scale(way)));
			if (level.getBlockState(at).isAir()) {
				start = at;
				break;
			}
		}
		if (start == null) {
			match.deny(player, "lockout.error.no_room");
			return false;
		}
		BlockState block = state.held;
		state.held = null;
		Entity flying;
		if (block.is(Blocks.TNT)) {
			PrimedTnt tnt = new PrimedTnt(level, start.getX() + 0.5, start.getY(), start.getZ() + 0.5, player);
			tnt.setFuse(45);
			level.addFreshEntity(tnt);
			flying = tnt;
			sound(level, tnt.position(), SoundEvents.TNT_PRIMED, 1, 1);
		} else {
			FallingBlockEntity falling = FallingBlockEntity.fall(level, start, block);
			// What finds no place to land is gone. Otherwise ores could be collected this way.
			falling.dropItem = false;
			flying = falling;
		}
		flying.setDeltaMovement(look.scale(speed).add(0, 0.12, 0));
		flying.needsSync = true;
		thrown.add(new Thrown(flying, player, match.runningTicks() + 80, new HashSet<>()));
		CompoundTag tag = tag("drop");
		tag.putInt("player", player.getId());
		tag.putInt("entity", flying.getId());
		show(match, level, tag);
		sound(level, player.position(), SoundEvents.WIND_CHARGE_THROW.value(), 1, 0.6F);
		sound(level, player.position(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1, 0.7F);
		return true;
	}

	private boolean crash(Thrown t) {
		Entity block = t.block;
		ServerLevel level = (ServerLevel) block.level();
		if (block.isRemoved() || match.runningTicks() > t.until) {
			if (block instanceof FallingBlockEntity f && block.isRemoved()) {
				particles(level, new BlockParticleOption(ParticleTypes.BLOCK, f.getBlockState()), block.position().add(0, 0.5, 0), 30, 0.4, 0.1);
				level.levelEvent(2001, block.blockPosition(), Block.getId(f.getBlockState()));
				sound(level, block.position(), SoundEvents.MACE_SMASH_GROUND, 0.5F, 0.8F);
			}
			return true;
		}
		double speed = block.getDeltaMovement().length();
		if (speed < 0.4) return false;
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, block.getBoundingBox().expandTowards(block.getDeltaMovement()).inflate(0.25),
				e -> e != t.owner && !(e instanceof ServerPlayer p && match.data(p).team == match.data(t.owner).team))) {
			if (!t.hit.add(victim.getUUID())) continue;
			victim.hurtServer(level, level.damageSources().thrown(block, t.owner), (float) Math.min(14, 7 * speed));
			victim.setDeltaMovement(block.getDeltaMovement().scale(0.8).add(0, 0.35, 0));
			victim.needsSync = true;
			sound(level, victim.position(), SoundEvents.MACE_SMASH_GROUND, 0.8F, 1.2F);
			block.setDeltaMovement(block.getDeltaMovement().scale(0.45));
		}
		return false;
	}

	// ------------------------------------------------------------------ earth wall

	private boolean wall(ServerPlayer player, int ticks) {
		ServerLevel level = player.level();
		Vec3 look = player.getLookAngle().multiply(1, 0, 1);
		if (look.length() < 0.01) look = Vec3.directionFromRotation(0, player.getYRot());
		look = look.normalize();
		Vec3 side = new Vec3(-look.z, 0, look.x);
		List<BlockPos> feet = new ArrayList<>();
		for (double i = -2; i <= 2; i += 0.5) {
			BlockPos pos = BlockPos.containing(player.position().add(0, 0.1, 0).add(look.scale(2.6 + 0.12 * (4 - i * i))).add(side.scale(i)));
			// Follows a slope, but does not climb a cliff.
			for (int k = 0; k < 3 && !level.getBlockState(pos).canBeReplaced(); k++) pos = pos.above();
			for (int k = 0; k < 4 && level.getBlockState(pos.below()).canBeReplaced(); k++) pos = pos.below();
			if (level.getBlockState(pos).canBeReplaced() && !level.getBlockState(pos.below()).canBeReplaced() && !feet.contains(pos)) feet.add(pos);
		}
		if (feet.isEmpty()) {
			match.deny(player, "lockout.error.no_ground");
			return false;
		}
		BlockState ground = level.getBlockState(feet.get(feet.size() / 2).below());
		BlockState block = (ground.is(net.minecraft.tags.BlockTags.SAND) ? Blocks.SANDSTONE : ground.is(net.minecraft.tags.BlockTags.BASE_STONE_NETHER) ? Blocks.NETHER_BRICKS
				: ground.is(Blocks.DEEPSLATE) ? Blocks.COBBLED_DEEPSLATE : ground.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD) ? Blocks.STONE
				: ground.is(net.minecraft.tags.BlockTags.ICE) || ground.is(net.minecraft.tags.BlockTags.SNOW) ? Blocks.PACKED_ICE : Blocks.PACKED_MUD).defaultBlockState();
		for (int up = 0; up < 3; up++) {
			int height = up;
			rising.add(new Rising(level, feet.stream().map(p -> p.above(height)).toList(), block, look, player, match.runningTicks() + up * 3, match.runningTicks() + ticks));
		}
		sound(level, player.position(), named("entity.ravager.step"), 1, 0.5F);
		return true;
	}

	private boolean rise(Rising r) {
		int now = match.runningTicks();
		if (now < r.at) return false;
		for (BlockPos pos : r.row) {
			if (!r.level.getBlockState(pos).canBeReplaced()) continue;
			for (LivingEntity e : r.level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(0.3), e -> e != r.owner)) {
				Vec3 push = r.way.scale(0.9).add(0, 0.5, 0);
				if (e instanceof ServerPlayer p) Abilities.push(p, push);
				else {
					e.setDeltaMovement(push);
					e.needsSync = true;
				}
			}
			match.temp.put(r.level, pos, r.block, r.until - now);
			particles(r.level, new BlockParticleOption(ParticleTypes.BLOCK, r.block), Vec3.atCenterOf(pos), 10, 0.4, 0.08);
		}
		sound(r.level, Vec3.atCenterOf(r.row.get(r.row.size() / 2)), named("block.packed_mud.place"), 1.5F, 0.5F + 0.12F * (r.at % 5));
		return true;
	}

	// ------------------------------------------------------------------ wolf pack

	private boolean pack(ServerPlayer player, int ticks) {
		ServerLevel level = player.level();
		Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
		Vec3 side = new Vec3(-look.z, 0, look.x);
		List<Wolf> wolves = new ArrayList<>();
		for (int i = -1; i <= 1; i++) {
			Wolf wolf = EntityTypes.WOLF.create(level, EntitySpawnReason.MOB_SUMMONED);
			if (wolf == null) continue;
			Vec3 at = player.position().add(side.scale(i * 1.6)).add(look.scale(i == 0 ? 1.4 : 0.3)).add(0, 0.1, 0);
			wolf.snapTo(at.x, at.y, at.z, player.getYRot(), 0);
			if (!level.noCollision(wolf)) wolf.snapTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0);
			// Not tame(), which would complete the task "Tame a wolf".
			wolf.setTame(true, true);
			wolf.setOwner(player);
			wolf.setItemSlot(EquipmentSlot.BODY, new ItemStack(net.minecraft.world.item.Items.WOLF_ARMOR));
			wolf.setDropChance(EquipmentSlot.BODY, 0);
			wolf.setHealth(wolf.getMaxHealth());
			wolf.addEffect(new MobEffectInstance(MobEffects.SPEED, ticks, 1, false, false));
			wolf.addEffect(new MobEffectInstance(MobEffects.STRENGTH, ticks, 0, false, false));
			level.addFreshEntity(wolf);
			// Like the double: whatever comes back with a loaded chunk belongs to nobody and vanishes.
			wolf.addTag(Run.TAG);
			wolves.add(wolf);
			particles(level, ParticleTypes.CLOUD, wolf.position().add(0, 0.5, 0), 25, 0.4, 0.04);
			particles(level, ParticleTypes.SOUL, wolf.position().add(0, 0.6, 0), 8, 0.3, 0.04);
		}
		if (wolves.isEmpty()) return false;
		packs.add(new Pack(wolves, player, match.runningTicks() + ticks));
		match.data(player).stats.put("until:wolf_pack", match.runningTicks() + ticks);
		sound(level, player.position(), named("entity.wolf.growl"), 1.5F, 0.8F);
		sound(level, player.position(), named("entity.allay.ambient_without_item"), 0.8F, 0.6F);
		return true;
	}

	private boolean hunt(Pack pack) {
		int now = match.runningTicks();
		boolean over = now >= pack.until || pack.owner.isRemoved();
		pack.wolves.removeIf(wolf -> {
			if (!wolf.isAlive() || wolf.isRemoved()) return true;
			if (!over && wolf.level() == pack.owner.level()) return false;
			ServerLevel level = (ServerLevel) wolf.level();
			particles(level, ParticleTypes.CLOUD, wolf.position().add(0, 0.5, 0), 25, 0.4, 0.04);
			sound(level, wolf.position(), named("entity.wolf.whine"), 0.7F, 1);
			wolf.discard();
			return true;
		});
		if (pack.wolves.isEmpty()) {
			match.data(pack.owner).stats.remove("until:wolf_pack");
			return true;
		}
		if (now % 10 != 0) return false;
		for (Wolf wolf : pack.wolves) {
			wolf.setOrderedToSit(false);
			if (wolf.getTarget() != null && wolf.getTarget().isAlive() && wolf.distanceTo(wolf.getTarget()) < 20) continue;
			// Creepers are left alone, otherwise the pack would blow up its own master.
			wolf.setTarget(wolf.level().getEntitiesOfClass(Mob.class, wolf.getBoundingBox().inflate(14, 6, 14),
							m -> m.getType().getCategory() == MobCategory.MONSTER && m.isAlive() && !(m instanceof Creeper) && !m.entityTags().contains(Run.TAG) && wolf.hasLineOfSight(m))
					.stream().min(Comparator.comparingDouble(wolf::distanceToSqr)).orElse(null));
		}
		return false;
	}

	// ------------------------------------------------------------------ time bubble

	private boolean stop(ServerPlayer player, double radius, int ticks) {
		ServerLevel level = player.level();
		Vec3 center = player.position().add(0, 1, 0);
		halts.add(new Halt(level, center, radius, player, match.runningTicks() + ticks, new HashSet<>(), new HashMap<>()));
		match.data(player).stats.put("until:time_bubble", match.runningTicks() + ticks);
		CompoundTag tag = put(tag("time_bubble"), "at", center);
		tag.putInt("ticks", ticks);
		tag.putDouble("radius", radius);
		show(match, level, tag);
		sound(level, center, SoundEvents.BEACON_DEACTIVATE, 1.2F, 0.6F);
		sound(level, center, SoundEvents.BELL_RESONATE, 0.8F, 1.6F);
		return true;
	}

	private boolean halted(Halt h) {
		int now = match.runningTicks();
		if (now >= h.until) {
			resume(h);
			sound(h.level, h.center, SoundEvents.BEACON_ACTIVATE, 1, 1.6F);
			return true;
		}
		AABB box = AABB.ofSize(h.center, h.radius * 2, h.radius * 2, h.radius * 2);
		int team = match.data(h.owner).team;
		for (Mob mob : h.level.getEntitiesOfClass(Mob.class, box, m -> ordinary(m) && !m.isNoAi() && m.position().add(0, 0.8, 0).distanceTo(h.center) < h.radius && !(m instanceof Wolf w && w.isTame()))) {
			mob.setNoAi(true);
			mob.setDeltaMovement(Vec3.ZERO);
			h.frozen.add(mob);
			particles(h.level, ParticleTypes.WAX_OFF, mob.position().add(0, 1, 0), 8, 0.4, 0.5);
		}
		// Frozen creepers do not go on hissing.
		for (Mob mob : h.frozen) if (mob instanceof Creeper creeper) creeper.setSwellDir(-1);
		for (Projectile shot : h.level.getEntitiesOfClass(Projectile.class, box, p -> p.position().distanceTo(h.center) < h.radius && !h.shots.containsKey(p))) {
			if (shot.getOwner() instanceof ServerPlayer p && match.data(p).team == team || shot.getDeltaMovement().length() < 0.1) continue;
			h.shots.put(shot, shot.getDeltaMovement());
			shot.setNoGravity(true);
		}
		for (Projectile shot : h.shots.keySet()) {
			shot.setDeltaMovement(h.shots.get(shot).normalize().scale(0.004));
			shot.needsSync = true;
		}
		for (ServerPlayer p : match.playing()) {
			if (p.level() != h.level || match.data(p).team == team || p.position().add(0, 1, 0).distanceTo(h.center) > h.radius) continue;
			p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 10, 4, false, false));
			p.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 10, 2, false, false));
		}
		if (now % 20 == 0) sound(h.level, h.center, SoundEvents.NOTE_BLOCK_HAT.value(), 1, (h.until - now) / 20 % 2 == 0 ? 0.8F : 1);
		return false;
	}

	/** Everything goes on where it stopped. */
	private static void resume(Halt h) {
		h.frozen.forEach(mob -> mob.setNoAi(false));
		h.shots.forEach((shot, motion) -> {
			shot.setNoGravity(false);
			shot.setDeltaMovement(motion);
			shot.needsSync = true;
		});
	}

	// ------------------------------------------------------------------ green thumb

	private boolean grow(ServerPlayer player, int radius) {
		ServerLevel level = player.level();
		var random = player.getRandom();
		int grown = 0;
		for (BlockPos p : BlockPos.betweenClosed(player.blockPosition().offset(-radius, -2, -radius), player.blockPosition().offset(radius, 3, radius))) {
			BlockPos pos = p.immutable();
			BlockState state = level.getBlockState(pos);
			if (match.temp.contains(level, pos)) continue;
			boolean any = false;
			if (state.is(Blocks.SUGAR_CANE) || state.is(Blocks.CACTUS)) {
				// These two do not care for bone meal, but they do for a green thumb.
				if (level.getBlockState(pos.below()).is(state.getBlock())) continue;
				for (int up = 1; up < 3 && (level.getBlockState(pos.above(up)).isAir() || level.getBlockState(pos.above(up)).is(state.getBlock())); up++) {
					BlockState more = state.getBlock().defaultBlockState();
					if (level.getBlockState(pos.above(up)).isAir() && more.canSurvive(level, pos.above(up))) any |= level.setBlockAndUpdate(pos.above(up), more);
				}
			} else if (state.is(net.minecraft.tags.BlockTags.CROPS) || state.is(net.minecraft.tags.BlockTags.SAPLINGS) || state.is(Blocks.COCOA) || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.CAVE_VINES)
					|| state.is(Blocks.CAVE_VINES_PLANT)) {
				// A sapling needs several tries, and when there is no room for a tree it stays what it is.
				for (int i = 0; i < 12; i++) {
					BlockState now = level.getBlockState(pos);
					if (now.getBlock() != state.getBlock() || !(now.getBlock() instanceof BonemealableBlock plant) || !plant.isValidBonemealTarget(level, pos, now, BonemealSource.INTERACTION)) break;
					plant.performBonemeal(level, random, pos, now, BonemealSource.INTERACTION);
					any = true;
				}
			}
			if (!any) continue;
			grown++;
			particles(level, ParticleTypes.HAPPY_VILLAGER, Vec3.atCenterOf(pos), 6, 0.35, 0);
		}
		for (AgeableMob baby : level.getEntitiesOfClass(AgeableMob.class, player.getBoundingBox().inflate(radius, 3, radius), AgeableMob::isBaby)) {
			baby.setAge(0);
			grown++;
			particles(level, ParticleTypes.HAPPY_VILLAGER, baby.position().add(0, 0.6, 0), 14, 0.4, 0);
		}
		if (grown == 0) {
			match.deny(player, "lockout.error.nothing_grows");
			return false;
		}
		CompoundTag tag = put(tag("grow"), "at", player.position());
		tag.putDouble("radius", radius);
		show(match, level, tag);
		sound(level, player.position(), SoundEvents.BONE_MEAL_USE, 1.2F, 0.8F);
		sound(level, player.position(), named("block.azalea_leaves.place"), 1.2F, 0.7F);
		player.sendOverlayMessage(Component.translatable("lockout.ability.grown", grown).withColor(0x6BD65F));
		return true;
	}

	// ------------------------------------------------------------------ chain lightning

	/** Every third blow jumps on to up to four more monsters. */
	void struck(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
		if (arcing || source.getDirectEntity() != player || !abilities.has(player, "chain_lightning") || victim instanceof ServerPlayer || victim.isInvulnerable()) return;
		State state = state(player);
		// Hasty clicking does hardly any damage and does not count either.
		if (match.runningTicks() - state.lastHit < 8 || amount < player.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.6) return;
		state.lastHit = match.runningTicks();
		if (++state.hits % 3 != 0) return;
		ServerLevel level = player.level();
		List<LivingEntity> chain = new ArrayList<>(List.of(victim));
		while (chain.size() < 5) {
			LivingEntity last = chain.getLast();
			LivingEntity next = level.getEntitiesOfClass(LivingEntity.class, last.getBoundingBox().inflate(6), e -> e instanceof Mob && e.isAlive()
							&& (e.getType().getCategory() == MobCategory.MONSTER || e.getType() == victim.getType()) && !chain.contains(e) && last.hasLineOfSight(e))
					.stream().min(Comparator.comparingDouble(last::distanceToSqr)).orElse(null);
			if (next == null) break;
			chain.add(next);
		}
		ListTag points = new ListTag();
		Vec3 hand = player.getEyePosition().add(player.getLookAngle().scale(0.6)).add(0, -0.4, 0);
		for (double d : new double[] {hand.x, hand.y, hand.z}) points.add(DoubleTag.valueOf(d));
		arcing = true;
		try {
			for (LivingEntity e : chain) {
				Vec3 at = e.getBoundingBox().getCenter();
				for (double d : new double[] {at.x, at.y, at.z}) points.add(DoubleTag.valueOf(d));
				particles(level, ParticleTypes.ELECTRIC_SPARK, at, 14, 0.3, 0.25);
				if (e != victim) e.hurtServer(level, level.damageSources().indirectMagic(player, player), 5);
			}
		} finally {
			arcing = false;
		}
		CompoundTag tag = tag("arc");
		tag.put("points", points);
		show(match, level, tag);
		sound(level, victim.position(), SoundEvents.LIGHTNING_BOLT_IMPACT, 0.5F, 1.8F);
		sound(level, victim.position(), SoundEvents.TRIDENT_THUNDER.value(), 0.25F, 2);
	}

	// ------------------------------------------------------------------ hooks

	float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		State state = state(player);
		if (state.rewinding != null) return 0;
		if (!source.is(DamageTypeTags.IS_FALL)) return amount;
		return abilities.has(player, "rubber_body") ? 0 : amount;
	}

	void bounced(ServerPlayer player) {
		particles(player.level(), ParticleTypes.ITEM_SLIME, player.position().add(0, 0.1, 0), 16, 0.3, 0.1);
		sound(player.level(), player.position(), named("block.slime_block.fall"), 1, 0.8F + player.getRandom().nextFloat() * 0.3F);
	}

	void tick(ServerPlayer player) {
		State state = state(player);
		if (state.rewinding != null) rewinding(player, state);
		else if (abilities.has(player, "rewind")) remember(player, state);
		riding(player);
		if (state.held == null) return;
		if (match.runningTicks() == state.heldUntil - 60) player.sendOverlayMessage(Component.translatable("lockout.ability.hold_ends").withColor(0xFF8A2B));
		if (match.runningTicks() >= state.heldUntil) letGo(player, state);
	}

	private void letGo(ServerPlayer player, State state) {
		if (state.held == null) return;
		if (hurl(player, state, 0.3)) return;
		state.held = null;
		CompoundTag tag = tag("drop");
		tag.putInt("player", player.getId());
		show(match, player.level(), tag);
	}

	/** Called once per tick for everything that flies or stands around on its own. */
	void tickWorld() {
		boomerangs.removeIf(this::fly);
		thrown.removeIf(this::crash);
		decoys.removeIf(this::lure);
		rising.removeIf(this::rise);
		packs.removeIf(this::hunt);
		halts.removeIf(this::halted);
	}

	void died(ServerPlayer player) {
		letGo(player, state(player));
		forget(player);
		match.data(player).stats.remove("until:magic_carpet");
	}

	void remove(ServerPlayer player) {
		State state = states.remove(player.getUUID());
		if (state != null && state.held != null && match.state().isPlaying()) letGo(player, state);
	}

	void clear() {
		decoys.forEach(d -> d.doll.discard());
		decoys.clear();
		boomerangs.clear();
		thrown.clear();
		rising.clear();
		packs.forEach(p -> p.wolves.forEach(Entity::discard));
		packs.clear();
		halts.forEach(Powers::resume);
		halts.clear();
	}

	CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		pockets.forEach((id, t) -> tag.put(id.toString(), t.copy()));
		return tag;
	}

	void load(CompoundTag tag) {
		tag.keySet().forEach(k -> pockets.put(UUID.fromString(k), tag.getCompoundOrEmpty(k)));
	}
}
