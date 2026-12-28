package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.game.Match;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * It is slow, it knows where you are, and it does not stop. Deliberately no entity: what is not in the list of entities
 * cannot be killed, pushed, caged in a boat or lost in a chunk that is not loaded.
 */
final class Snail {
	static final double SPEED = 0.045;
	private static final double DIG = 0.024;
	private static final int PORTAL = 120;
	private static final ResourceKey<net.minecraft.world.damagesource.DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, Lockout.id("snail"));

	private final Match match;
	private final EventsMode mode;
	private ServerLevel level;
	private Vec3 pos;
	private float yaw;
	private boolean climbing;
	/** Ticks until it follows again. */
	private int grace;
	/** Ticks until its portal is ready, -1 for none. */
	private int opening = -1;
	private BlockPos gate;
	private int age;

	Snail(EventsMode mode, Match match, ServerLevel level, Vec3 pos, int grace) {
		this.mode = mode;
		this.match = match;
		this.level = level;
		this.pos = pos;
		this.grace = grace;
	}

	static Snail load(EventsMode mode, Match match, CompoundTag tag) {
		ServerLevel level = match.server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(tag.getStringOr("level", "minecraft:overworld"))));
		if (level == null) level = match.server.overworld();
		return new Snail(mode, match, level, new Vec3(tag.getDoubleOr("x", 0), tag.getDoubleOr("y", 64), tag.getDoubleOr("z", 0)), 100);
	}

	CompoundTag save() {
		CompoundTag tag = Run.at(pos);
		tag.putString("level", level.dimension().identifier().toString());
		return tag;
	}

	/** For the picture on the clients. */
	CompoundTag view() {
		CompoundTag tag = save();
		tag.putFloat("yaw", yaw);
		tag.putBoolean("climb", climbing);
		tag.putBoolean("wait", grace > 0);
		return tag;
	}

	void tick() {
		age++;
		if (grace > 0) grace--;
		ServerPlayer prey = prey();
		if (prey == null) return;
		if (prey.level() != level) follow(prey);
		else {
			opening = -1;
			gate = null;
			if (grace == 0) crawl(prey.position());
		}
		if (age % 4 == 0) {
			CompoundTag tag = view();
			tag.putString("id", "snail");
			tag.putString("what", "snail");
			for (ServerPlayer p : match.online()) match.effect(p, "event", tag.copy());
		}
		if (!loaded(pos)) return;
		if (age % 9 == 0) level.sendParticles(ParticleTypes.ITEM_SLIME, pos.x, pos.y + 0.05, pos.z, 1, 0.1, 0, 0.1, 0);
		if (age % 50 == 0) level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.SLIME_SQUISH_SMALL, SoundSource.HOSTILE, 0.5F, 0.5F);
		if (grace > 0) return;
		for (ServerPlayer p : List.copyOf(match.playing())) {
			if (p.level() != level || !p.isAlive() || p.isCreative() || p.isSpectator()) continue;
			if (!p.getBoundingBox().inflate(0.12).intersects(AABB.ofSize(pos.add(0, 0.3, 0), 0.7, 0.6, 0.7))) continue;
			grace = 200;
			level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.WARDEN_ATTACK_IMPACT, SoundSource.HOSTILE, 1, 0.6F);
			level.sendParticles(ParticleTypes.SOUL, p.getX(), p.getY() + 1, p.getZ(), 40, 0.4, 0.6, 0.4, 0.05);
			mode.execute(p, new DamageSource(match.server.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DAMAGE)));
		}
	}

	/** The nearest one in its own world, otherwise somebody in another. */
	private ServerPlayer prey() {
		ServerPlayer best = null;
		double distance = Double.MAX_VALUE;
		for (ServerPlayer p : match.playing()) {
			if (!p.isAlive()) continue;
			double d = p.level() == level ? p.position().distanceToSqr(pos) : 1.0E15;
			if (d >= distance) continue;
			best = p;
			distance = d;
		}
		return best;
	}

	private boolean loaded(Vec3 at) {
		return level.isLoaded(BlockPos.containing(at));
	}

	private boolean solid(Vec3 at) {
		BlockPos p = BlockPos.containing(at);
		return !level.getBlockState(p).getCollisionShape(level, p).isEmpty();
	}

	private void crawl(Vec3 goal) {
		Vec3 way = goal.subtract(pos);
		Vec3 flat = way.multiply(1, 0, 1);
		if (flat.lengthSqr() > 0.05) yaw = (float) Math.toDegrees(Math.atan2(-flat.x, flat.z));
		climbing = false;
		if (!loaded(pos)) {
			// Nobody is there to see it, so it only has to arrive.
			if (way.length() > 0.1) pos = pos.add(way.normalize().scale(Math.min(way.length(), SPEED)));
			return;
		}
		boolean wet = !level.getFluidState(BlockPos.containing(pos)).isEmpty();
		boolean inside = solid(pos.add(0, 0.2, 0));
		Vec3 step = flat.length() < 0.05 ? Vec3.ZERO : flat.normalize().scale(Math.min(flat.length(), SPEED));
		if (wet) {
			pos = pos.add(way.length() < 0.1 ? Vec3.ZERO : way.normalize().scale(SPEED * 0.8));
		} else if (inside) {
			// Through the wall, slowly but surely.
			pos = pos.add(way.length() < 0.1 ? Vec3.ZERO : way.normalize().scale(DIG));
			if (age % 12 == 0) {
				BlockPos in = BlockPos.containing(pos.add(0, 0.2, 0));
				level.sendParticles(Run.dust(level.getBlockState(in)), pos.x, pos.y + 0.3, pos.z, 6, 0.4, 0.4, 0.4, 0);
				level.playSound(null, in, SoundEvents.GRINDSTONE_USE, SoundSource.HOSTILE, 0.25F, 0.5F);
			}
		} else {
			Vec3 front = flat.length() < 0.05 ? Vec3.ZERO : flat.normalize().scale(0.45);
			boolean wall = front != Vec3.ZERO && solid(pos.add(front).add(0, 0.2, 0));
			boolean support = solid(pos.add(0, -0.08, 0));
			if (wall && way.y > -2) {
				// Up the wall if there is room above, otherwise into it.
				if (solid(pos.add(0, 0.75, 0))) pos = pos.add(step.scale(DIG / SPEED));
				else {
					pos = pos.add(0, SPEED, 0);
					climbing = true;
				}
			} else if (wall) {
				pos = pos.add(way.normalize().scale(DIG));
			} else if (flat.length() < 0.8 && way.y > 0.6 && beside()) {
				pos = pos.add(0, SPEED, 0);
				climbing = true;
			} else if (support && flat.length() < 0.8 && way.y < -0.6) {
				pos = pos.add(0, -DIG, 0);
			} else if (support || climbingEdge(front)) {
				pos = pos.add(step);
			} else {
				pos = pos.add(step.scale(0.5)).add(0, -0.25, 0);
				if (solid(pos)) pos = new Vec3(pos.x, Math.floor(pos.y) + 1, pos.z);
			}
		}
		if (pos.y < level.getMinY() - 20) pos = new Vec3(pos.x, goal.y, pos.z);
	}

	/** Just over the top of a wall: the next step has ground again. */
	private boolean climbingEdge(Vec3 front) {
		return front != Vec3.ZERO && solid(pos.add(front).add(0, -0.12, 0));
	}

	private boolean beside() {
		for (Direction d : Direction.Plane.HORIZONTAL) if (solid(pos.add(d.getUnitVec3().scale(0.9)))) return true;
		return false;
	}

	/** Through a portal that is near, or through one it makes itself. */
	private void follow(ServerPlayer prey) {
		if (grace > 0) return;
		boolean nether = level.dimension() == Level.NETHER || prey.level().dimension() == Level.NETHER;
		if (opening < 0) {
			if (gate == null && nether && level.dimension() != Level.END && loaded(pos)) {
				gate = level.getPortalForcer().findClosestPortalPosition(BlockPos.containing(pos), level.dimension() == Level.NETHER, level.getWorldBorder())
						.filter(p -> p.closerToCenterThan(pos, 48)).orElse(null);
			}
			if (gate != null && Vec3.atBottomCenterOf(gate).distanceTo(pos) > 0.8 && age % 2400 != 0) {
				crawl(Vec3.atBottomCenterOf(gate));
				return;
			}
			opening = gate == null ? PORTAL : 10;
			if (gate == null && loaded(pos)) {
				level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.PORTAL_TRIGGER, SoundSource.HOSTILE, 0.7F, 0.8F);
				if (nether && level.dimension() != Level.END) level.getPortalForcer().createPortal(BlockPos.containing(pos).relative(Direction.NORTH, 3), Direction.Axis.X);
			}
			return;
		}
		if (loaded(pos)) level.sendParticles(gate == null ? ParticleTypes.PORTAL : ParticleTypes.REVERSE_PORTAL, pos.x, pos.y + 0.8, pos.z, 6, 0.4, 0.7, 0.4, 0.2);
		if (--opening > 0) return;
		arrive(prey, nether);
		opening = -1;
		gate = null;
	}

	private void arrive(ServerPlayer prey, boolean nether) {
		ServerLevel to = prey.level();
		Vec3 at;
		if (nether && level.dimension() != Level.END && to.dimension() != Level.END) {
			double scale = DimensionType.getTeleportationScale(level.dimensionType(), to.dimensionType());
			at = new Vec3(pos.x * scale, prey.getY(), pos.z * scale);
		} else {
			// No portal of the game leads there, so it lands at a fair distance.
			double angle = match.server.overworld().getRandom().nextDouble() * Math.PI * 2;
			at = prey.position().add(Math.sin(angle) * 40, 0, Math.cos(angle) * 40);
		}
		if (at.distanceTo(prey.position()) < 14) at = prey.position().add(14, 0, 0);
		level = to;
		pos = at;
		ChunkPos chunk = ChunkPos.containing(BlockPos.containing(at));
		if (level.hasChunk(chunk.x(), chunk.z())) {
			BlockPos ground = Run.ground(level, (int) Math.floor(at.x), (int) Math.floor(at.z), prey.getBlockY(), 12, 24);
			if (ground != null) pos = Vec3.atBottomCenterOf(ground);
			if (nether && level.dimension() != Level.END) {
				boolean known = level.getPortalForcer().findClosestPortalPosition(BlockPos.containing(pos), level.dimension() == Level.NETHER, level.getWorldBorder()).isPresent();
				if (!known) level.getPortalForcer().createPortal(BlockPos.containing(pos).relative(Direction.NORTH, 3), Direction.Axis.X);
			}
			level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.PORTAL_TRAVEL, SoundSource.HOSTILE, 0.25F, 1.3F);
			level.sendParticles(ParticleTypes.PORTAL, pos.x, pos.y + 0.8, pos.z, 60, 0.4, 0.7, 0.4, 0.4);
		}
		for (ServerPlayer p : match.playing()) if (p.level() == level) p.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("event.lockout.snail.followed").withColor(0xFF7A66));
	}

	/** The introduction. The snail itself belongs to the run, not to this event. */
	static final class Arrival extends Run {
		private BlockPos spot;

		@Override
		protected void start() {
			ServerPlayer p = choose(players());
			spot = spot(p, 22, 30);
			if (spot == null) spot = p.blockPosition().relative(p.getDirection(), 24);
			mode.release(new Snail(mode, match, p.level(), Vec3.atBottomCenterOf(spot), 60));
			each(x -> sound(x, SoundEvents.WARDEN_NEARBY_CLOSE, 1, 0.8F));
			farParticles(p.level(), ParticleTypes.POOF, Vec3.atBottomCenterOf(spot).add(0, 0.4, 0), 30, 0.4, 0.05);
		}
	}
}
