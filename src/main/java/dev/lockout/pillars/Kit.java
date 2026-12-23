package dev.lockout.pillars;

import dev.lockout.Lockout;
import dev.lockout.game.Abilities;
import dev.lockout.game.Match;
import dev.lockout.game.PlayerData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** What items, abilities, tasks and events have in common: finding things, pushing them, changing blocks, showing something. */
final class Kit {
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	final PillarsMode mode;
	final Match match;
	final ServerLevel level;

	Kit(PillarsMode mode, Match match) {
		this.mode = mode;
		this.match = match;
		this.level = match.stage();
	}

	// ------------------------------------------------------------------ finding

	BlockHitResult wall(ServerPlayer p, double reach) {
		Vec3 eye = p.getEyePosition();
		return level.clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
	}

	/** Block somebody looks at, or null. */
	BlockPos block(ServerPlayer p, double reach) {
		BlockHitResult hit = wall(p, reach);
		return hit.getType() == HitResult.Type.MISS ? null : hit.getBlockPos();
	}

	/** Whether something may be harmed by this player. */
	boolean foe(ServerPlayer by, LivingEntity e) {
		if (e == by || !e.isAlive() || e.isSpectator() || mode.shielded(e)) return false;
		if (!(e instanceof ServerPlayer other)) return true;
		return by == null || mode.settings().on("pl_friendly") || match.data(other).team != match.data(by).team;
	}

	List<LivingEntity> foes(ServerPlayer by, Vec3 at, double radius) {
		return living(at, radius).stream().filter(e -> foe(by, e)).toList();
	}

	List<LivingEntity> living(Vec3 at, double radius) {
		return level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, radius * 2, radius * 2, radius * 2),
				e -> e.isAlive() && !e.isSpectator() && e.position().add(0, e.getBbHeight() / 2, 0).distanceToSqr(at) <= radius * radius);
	}

	// ------------------------------------------------------------------ harming

	/** Moves somebody. The thrower gets the credit if they do not survive it. */
	void push(LivingEntity e, Vec3 motion, ServerPlayer by, String how) {
		double weight = 1 - Math.min(0.8, e.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE));
		mode.credit(e, by, how);
		launch(e, e.getDeltaMovement().scale(0.3).add(motion.scale(weight * (by == null || by == e ? 1 : mode.knockback()))));
	}

	/** Sets a speed without any blame, also for players. */
	void launch(Entity e, Vec3 motion) {
		if (e instanceof ServerPlayer p) Abilities.push(p, motion);
		else {
			e.setDeltaMovement(motion);
			e.needsSync = true;
		}
	}

	void hurt(LivingEntity e, float amount, ServerPlayer by, String how) {
		mode.credit(e, by, how);
		DamageSource source = by == null ? level.damageSources().magic() : level.damageSources().indirectMagic(by, by);
		e.setInvulnerableTime(0);
		e.hurtServer(level, source, amount);
	}

	// ------------------------------------------------------------------ blocks

	boolean inside(BlockPos pos) {
		Arena a = mode.arena();
		double dx = pos.getX(), dz = pos.getZ() - Arena.Z;
		return Math.max(Math.abs(dx), Math.abs(dz)) < a.border() && pos.getY() > level.getMinY() && pos.getY() <= mode.ceiling();
	}

	/** Whether items and events may take this block away. */
	boolean soft(BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return !state.isAir() && state.getDestroySpeed(level, pos) >= 0 && state.getDestroySpeed(level, pos) < 60 && !mode.guarded(pos);
	}

	boolean solid(BlockPos pos) {
		return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}

	boolean free(BlockPos pos) {
		return inside(pos) && level.getBlockState(pos).canBeReplaced();
	}

	/** Puts a block where there is room. */
	boolean place(BlockPos pos, BlockState state) {
		if (!free(pos) || !level.isUnobstructed(state, pos, net.minecraft.world.phys.shapes.CollisionContext.empty())) return false;
		return level.setBlock(pos, state, Block.UPDATE_ALL);
	}

	/** Like place, but the block fades away after a while. */
	boolean lend(BlockPos pos, BlockState state, int ticks) {
		return free(pos) && match.temp.put(level, pos, state, ticks);
	}

	boolean shatter(BlockPos pos) {
		if (!soft(pos)) return false;
		BlockState state = level.getBlockState(pos);
		level.levelEvent(2001, pos, Block.getId(state));
		return level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIET);
	}

	/** The block comes loose and flies. It hurts whoever it lands on. */
	FallingBlockEntity loosen(BlockPos pos, Vec3 motion) {
		if (!soft(pos) || level.getBlockState(pos).hasBlockEntity() || level.getBlockState(pos).liquid()) return null;
		BlockState state = level.getBlockState(pos);
		FallingBlockEntity block = FallingBlockEntity.fall(level, pos, state);
		// Waterlogged things would leave their water behind.
		level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIET);
		block.disableDrop();
		block.setHurtsEntities(1.5F, 12);
		block.setDeltaMovement(motion);
		return block;
	}

	/** Surface below a place, or null over nothing. */
	BlockPos ground(BlockPos from, int depth) {
		BlockPos.MutableBlockPos at = from.mutable();
		for (int i = 0; i <= depth; i++, at.move(Direction.DOWN)) if (solid(at)) return at.immutable();
		return null;
	}

	// ------------------------------------------------------------------ things

	Prop prop(ItemStack look, Vec3 at, int life, Prop.Brain brain) {
		Prop prop = new Prop(Prop.TYPE, level);
		prop.item(look).life(life);
		prop.setPos(at.subtract(0, 0.3, 0));
		prop.brain = brain;
		level.addFreshEntity(prop);
		return prop;
	}

	void drop(ItemStack stack, Vec3 at, Vec3 motion) {
		ItemEntity item = new ItemEntity(level, at.x, at.y, at.z, stack, motion.x, motion.y, motion.z);
		item.setDefaultPickUpDelay();
		level.addFreshEntity(item);
	}

	// ------------------------------------------------------------------ showing

	void sound(Vec3 at, SoundEvent sound, float volume, float pitch) {
		level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
	}

	void sound(Vec3 at, Holder<SoundEvent> sound, float volume, float pitch) {
		sound(at, sound.value(), volume, pitch);
	}

	void particles(ParticleOptions type, Vec3 at, int count, double spread, double speed) {
		level.sendParticles(type, true, false, at.x, at.y, at.z, count, spread, spread, spread, speed);
	}

	void crumbs(BlockState state, Vec3 at, int count, double spread) {
		if (!state.isAir()) particles(new BlockParticleOption(ParticleTypes.BLOCK, state), at, count, spread, 0.12);
	}

	private void draw(String what, Vec3 at, Vec3 to, double radius, int color, int ticks) {
		CompoundTag tag = new CompoundTag();
		tag.putString("what", what);
		tag.putDouble("x", at.x);
		tag.putDouble("y", at.y);
		tag.putDouble("z", at.z);
		tag.putDouble("tx", to.x);
		tag.putDouble("ty", to.y);
		tag.putDouble("tz", to.z);
		tag.putDouble("radius", radius);
		tag.putInt("color", color);
		tag.putInt("ticks", ticks);
		match.effect("pillars", tag);
	}

	/** A ring on the ground that grows to this radius. */
	void ring(Vec3 at, double radius, int color, int ticks) {
		draw("ring", at, at, radius, color, ticks);
	}

	/** Marks a place on the ground until something happens there. */
	void mark(Vec3 at, double radius, int color, int ticks) {
		draw("mark", at, at, radius, color, ticks);
	}

	void dome(Vec3 at, double radius, int color, int ticks) {
		draw("dome", at, at, radius, color, ticks);
	}

	/** A line that stays tied to two entities. */
	void rope(Entity from, Entity to, int color, int ticks) {
		CompoundTag tag = new CompoundTag();
		tag.putString("what", "rope");
		tag.putInt("from", from.getId());
		tag.putInt("to", to.getId());
		tag.putInt("color", color);
		tag.putInt("ticks", ticks);
		match.effect("pillars", tag);
	}

	void shake(Vec3 at, double radius, float strength) {
		for (ServerPlayer p : match.online()) {
			double d = p.position().distanceTo(at);
			if (d > radius || p.level() != level) continue;
			CompoundTag tag = new CompoundTag();
			tag.putString("what", "shake");
			tag.putFloat("strength", (float) (strength * (1 - d / radius)));
			match.effect(p, "pillars", tag);
		}
	}

	void tell(ServerPlayer p, String key, Object... args) {
		p.sendOverlayMessage(Component.translatable("lockout.pillars." + key, args));
	}

	static String name(LivingEntity e, Match match) {
		if (!(e instanceof ServerPlayer p)) return e.getName().getString();
		PlayerData data = match.data(p);
		return data.name;
	}

	static SoundEvent noise(String id) {
		return net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(id));
	}

	static BlockState block(String id) {
		return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(id)).defaultBlockState();
	}

	static net.minecraft.world.item.Item toy(String id) {
		return net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Lockout.id(id));
	}
}
