package dev.lockout.events;

import dev.lockout.mixin.EntityAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Falls, blows and explosions take all strength out of a body, and sneaking does it on purpose. Players move themselves in
 * Minecraft, so their own client lets them fall, and the server does it for everybody else. The others only watch.
 */
public final class Ragdoll extends Run {
	/** How long somebody has to lie before they get up. */
	private static final int LIE = 20;
	/** Nobody can be knocked over again right after getting up. */
	private static final int SAFE = 30;
	/** How far around somebody the ground is looked at to tell where the mountain goes down. */
	private static final int[] REACH = {1, 2, 3, 5, 7};

	/** Somebody without any strength. */
	public static final class Limp {
		/** Only where the falling is really worked out. */
		public Doll doll;
		private final float width, height;
		private Vec3 set = Vec3.ZERO, left;

		// Only for the server.
		private LivingEntity body;
		private EntityDimensions full;
		private Vec3 last, room;
		private int down, since;
		private boolean brace;

		private Limp(LivingEntity e) {
			EntityDimensions usual = e.getDimensions(Pose.STANDING);
			full = usual;
			width = usual.width();
			height = e instanceof Player ? usual.width() : Math.min(usual.height(), Math.max(0.35F, usual.height() * 0.4F));
		}
	}

	private static final Map<Integer, Limp> SERVER = new ConcurrentHashMap<>(), CLIENT = new ConcurrentHashMap<>();
	private final Map<UUID, Integer> risen = new HashMap<>();

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("body");
		g.add("ragdoll", "armor_stand", "mixed", 3, 75, 1.4, "body push sneak gravity", s -> true, Ragdoll::new);
		return g.list;
	}

	// ------------------------------------------------------------------ both sides

	public static Limp get(Entity entity) {
		if (SERVER.isEmpty() && CLIENT.isEmpty() || entity.level() == null) return null;
		return (entity.level().isClientSide() ? CLIENT : SERVER).get(((EntityAccessor) entity).lockout$rawId());
	}

	public static boolean is(Entity entity) {
		return get(entity) != null;
	}

	/** Neither thoughts nor jumps. Players on the server are left alone, they decide for themselves. */
	public static boolean still(LivingEntity entity) {
		return is(entity) && !(entity instanceof ServerPlayer);
	}

	static EntityDimensions measure(LivingEntity entity, Pose pose, EntityDimensions usual) {
		Limp l = get(entity);
		return l == null ? usual : EntityDimensions.fixed(l.width, l.height).withEyeHeight(l.height * 0.7F);
	}

	/** On the client: takes the strength out of a body or gives it back. The doll is only for the own player. */
	public static void client(LivingEntity entity, boolean on, Doll doll) {
		if (on) {
			Limp l = new Limp(entity);
			l.doll = doll;
			if (doll != null) l.set = doll.speed();
			CLIENT.put(entity.getId(), l);
		} else if (CLIENT.remove(entity.getId()) == null) return;
		entity.refreshDimensions();
	}

	public static void forget() {
		CLIENT.clear();
	}

	/** One tick of falling instead of walking. @return false if this body still has its strength */
	public static boolean travel(LivingEntity e) {
		Limp l = get(e);
		if (l == null || l.doll == null) return false;
		Doll doll = l.doll;
		// Somebody has teleported the body away. The doll has to come along instead of pulling it back.
		if (l.left != null && l.left.distanceToSqr(e.position()) > 1) doll.jump(e.position().subtract(l.left));
		// Whatever has pushed somebody since the last tick goes on in the doll. What only slows down is not meant for it.
		Vec3 now = e.getDeltaMovement(), more = now.subtract(l.set);
		if (more.lengthSqr() > 0.0025 && now.length() > l.set.length() + 0.05) doll.push(more);
		tick(doll, e);
		Vec3 goal = doll.center().subtract(0, doll.low(), 0), way = goal.subtract(e.position());
		// A bit further down, otherwise the game would not notice the ground.
		e.move(MoverType.SELF, doll.grounded ? way.add(0, -0.04, 0) : way);
		// The doll fits through gaps that are too narrow for the game.
		Vec3 left = goal.subtract(e.position());
		if (left.lengthSqr() > 0.2) doll.carry(left.scale(-0.4));
		l.left = e.position();
		l.set = doll.speed();
		e.setDeltaMovement(l.set);
		return true;
	}

	public static void tick(Doll doll, Entity e) {
		Level level = e.level();
		doll.slope(doll.grounded ? slope(level, e, doll.center()) : Vec3.ZERO);
		doll.tick(space -> walls(level, e, space), pos -> water(level, pos));
	}

	/** How the ground lies around somebody, as if it was smooth: the way down, as long as it goes down per block. */
	private static Vec3 slope(Level level, Entity e, Vec3 at) {
		double x = 0, z = 0;
		for (int r : REACH) for (int i = 0; i < 4; i++) {
			int dx = i == 0 ? r : i == 1 ? -r : 0, dz = i == 2 ? r : i == 3 ? -r : 0;
			double y = ground(level, e, at.add(dx, 0, dz)) - at.y;
			x -= Integer.signum(dx) * y / r;
			z -= Integer.signum(dz) * y / r;
		}
		return new Vec3(x, 0, z).scale(0.5 / REACH.length);
	}

	private static double ground(Level level, Entity e, Vec3 at) {
		BlockPos.MutableBlockPos pos = BlockPos.containing(at).mutable().move(0, 4, 0);
		for (int i = 0; i < 13; i++, pos.move(0, -1, 0)) {
			BlockState state = level.getBlockState(pos);
			// Trees stand in the way, but they are not the mountain.
			if (state.isAir() || state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)) continue;
			VoxelShape shape = state.getCollisionShape(level, pos, CollisionContext.of(e));
			if (!shape.isEmpty()) return Math.min(at.y + 4, pos.getY() + shape.max(Direction.Axis.Y));
		}
		return at.y - 8;
	}

	private static List<AABB> walls(Level level, Entity e, AABB space) {
		List<AABB> list = new ArrayList<>();
		for (var shape : level.getBlockCollisions(e, space)) list.addAll(shape.toAabbs());
		return list;
	}

	private static Vec3 water(Level level, Vec3 pos) {
		BlockPos at = BlockPos.containing(pos);
		FluidState f = level.getFluidState(at);
		if (f.isEmpty() || pos.y > at.getY() + f.getHeight(level, at)) return null;
		return f.getFlow(level, at).scale(0.02).add(0, 0.012, 0);
	}

	// ------------------------------------------------------------------ who falls

	private static boolean able(LivingEntity e) {
		if (!e.isAlive() || e.isSpectator() || e.getBbHeight() > 5 || e instanceof ArmorStand || e instanceof Mannequin || e instanceof EnderDragon || e instanceof WitherBoss || e instanceof Shulker) return false;
		// Sellers and other figures that only stand there.
		if (e instanceof Mob mob && mob.isNoAi()) return false;
		return !(e instanceof Player p && (p.getAbilities().flying || p.isSleeping()));
	}

	/** The server only needs to know where the body goes, so a simple one will do. */
	private static Doll coarse(LivingEntity e, EntityDimensions d) {
		double w = d.width(), h = d.height();
		boolean tall = h > w * 1.3;
		Quaterniond turn = new Quaterniond().rotationY(Math.toRadians(180 - e.yBodyRot));
		Vector3d feet = new Vector3d(e.getX(), e.getY(), e.getZ());
		if (!tall) return new Doll(new Vector3d(feet).add(0, h * 0.55, 0), turn, new Vector3d(w * 0.38, h * 0.3, w * 0.45));
		Doll doll = new Doll(new Vector3d(feet).add(0, h * 0.6, 0), turn, new Vector3d(Math.min(0.4 * w, 0.2 * h), h * 0.18, w * 0.22));
		doll.limb(new Vector3d(feet).add(0, h * 0.88, 0), turn, new Vector3d(w * 0.3), new Vector3d(feet).add(0, h * 0.78, 0), new Vector3d(0, 1, 0), 0.75, new Quaterniond(), 0.4);
		for (int s = -1; s <= 1; s += 2) {
			Vector3d side = turn.transform(new Vector3d(s * w * 0.2, 0, 0)).add(feet);
			doll.limb(new Vector3d(side).add(0, h * 0.21, 0), turn, new Vector3d(w * 0.18, h * 0.2, w * 0.18), new Vector3d(side).add(0, h * 0.42, 0), new Vector3d(0.15 * s, -1, -0.35), 1.15, new Quaterniond(), 0.9);
		}
		return doll;
	}

	/**
	 * @param by    change of the speed
	 * @param where what has been hit, or null for the whole body
	 */
	private void limp(LivingEntity e, Vec3 by, Vec3 where, Vec3 spin) {
		if (!able(e)) return;
		Limp l = SERVER.get(e.getId());
		if (l == null) {
			e.stopRiding();
			e.ejectPassengers();
			if (e instanceof ServerPlayer p) p.stopFallFlying();
			l = new Limp(e);
			l.body = e;
			l.last = e.position();
			l.since = time;
			if (e instanceof Mob mob) {
				mob.getNavigation().stop();
				if (mob instanceof Creeper c) c.setSwellDir(-1);
				l.doll = coarse(e, l.full);
				l.set = e.getDeltaMovement();
				l.doll.push(l.set);
			}
			SERVER.put(e.getId(), l);
			e.refreshDimensions();
		}
		if (l.doll != null) {
			if (where == null) l.doll.push(by);
			else l.doll.hit(where, by);
			l.doll.spin(spin);
			l.set = l.doll.speed();
			e.setDeltaMovement(l.set);
		}
		CompoundTag tag = tag(e, true);
		tag.putBoolean("now", true);
		put(tag, "by", by);
		put(tag, "spin", spin);
		if (where != null) put(tag, "where", where.subtract(e.position()));
		showAll("ragdoll", tag);
	}

	private static CompoundTag tag(Entity e, boolean on) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", e.getId());
		tag.putBoolean("on", on);
		return tag;
	}

	private static void put(CompoundTag tag, String name, Vec3 v) {
		tag.put(name, at(v));
	}

	/** Back on the feet. Players crawl if there is no room, mobs go back to where there was some. */
	private void rise(Limp l) {
		LivingEntity e = l.body;
		SERVER.remove(e.getId());
		risen.put(e.getUUID(), time);
		if (e.isRemoved()) return;
		e.resetFallDistance();
		e.refreshDimensions();
		showAll("ragdoll", tag(e, false));
		if (!(e instanceof Mob) || !e.isAlive()) return;
		e.setDeltaMovement(Vec3.ZERO);
		if (l.room != null && !e.level().noBlockCollision(e, e.getBoundingBox().deflate(0.05))) e.teleportTo(l.room.x, l.room.y, l.room.z);
	}

	// ------------------------------------------------------------------ the event

	@Override
	protected void start() {
		SERVER.clear();
	}

	@Override
	protected void tick() {
		for (Limp l : List.copyOf(SERVER.values())) {
			LivingEntity e = l.body;
			if (e.isRemoved()) {
				SERVER.remove(e.getId(), l);
				showAll("ragdoll", tag(e, false));
				continue;
			}
			Vec3 at = e.position();
			double went = at.distanceTo(l.last);
			l.last = at;
			// The dead stay as they are until they vanish.
			if (!e.isAlive()) continue;
			if (l.doll != null && e.level().noBlockCollision(e, l.full.makeBoundingBox(at).deflate(0.02))) l.room = at;
			// Nobody hits the short moment at which they touch the ground, so the key counts until then.
			if (e instanceof ServerPlayer p && p.getLastClientInput().jump()) l.brace = true;
			if (l.brace && time - l.since > 10 && !e.level().noBlockCollision(e, e.getBoundingBox().inflate(0.5))) {
				rise(l);
				continue;
			}
			boolean lies = went < 0.1 && (e.onGround() || e.isInWater() || e.isInLava() || l.doll != null && l.doll.grounded) || went < 0.06 && time - l.since > 5;
			l.down = lies ? l.down + 1 : went > 0.2 ? 0 : Math.max(0, l.down - 1);
			if (l.down >= LIE && !(e instanceof ServerPlayer p && p.isShiftKeyDown())) rise(l);
			else if ((time - l.since) % 20 == 19) showAll("ragdoll", tag(e, true));
		}
	}

	@Override
	protected void tick(ServerPlayer p) {
		if (!sneaked(p) || is(p) || p.isPassenger()) return;
		Vec3 ahead = Vec3.directionFromRotation(0, p.getYRot());
		// Tips over to the front.
		limp(p, ahead.scale(0.14), null, new Vec3(ahead.z, 0, -ahead.x).scale(0.2));
		sound(p, SoundEvents.ARMOR_EQUIP_LEATHER, 0.8F, 0.7F);
	}

	@Override
	protected void struck(ServerPlayer p, Entity target) {
		if (!(target instanceof LivingEntity e) || is(p) || !able(e)) return;
		if (e instanceof ServerPlayer && !is(e) && time - risen.getOrDefault(e.getUUID(), -SAFE) < SAFE) return;
		Vec3 look = p.getLookAngle(), flat = look.multiply(1, 0, 1).normalize(), eye = p.getEyePosition();
		Vec3 where = e.getBoundingBox().clip(eye, eye.add(look.scale(6))).orElse(e.getBoundingBox().getCenter());
		// A chicken flies further than a golem.
		double size = Math.max(0.02, (double) e.getBbWidth() * e.getBbWidth() * e.getBbHeight()), light = is(e) ? 1 : Math.clamp(Math.pow(0.65 / size, 0.25), 0.5, 1.5);
		double force = (0.4 + 0.6 * p.getAttackStrengthScale(0.5F)) * (p.isSprinting() ? 1.5 : 1) * light;
		limp(e, flat.scale(0.5 * force).add(0, 0.26 * force + 0.06 + Math.max(0, look.y) * 0.3, 0), where, Vec3.ZERO);
		sound(e, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1, 0.8F + random.nextFloat() * 0.2F);
		sound(e, SoundEvents.PLAYER_ATTACK_STRONG, 0.8F, 0.6F);
		particles(p.level(), ParticleTypes.CRIT, where, 10, 0.15, 0.3);
	}

	@Override
	protected void harmed(LivingEntity victim, DamageSource source, float taken) {
		// Whoever has just caught themselves on a slope may not go down again with the next step.
		if (is(victim) || source.is(DamageTypeTags.IS_FALL) && time - risen.getOrDefault(victim.getUUID(), -SAFE) < SAFE) return;
		double angle = random.nextDouble() * Math.PI * 2;
		Vec3 spin = new Vec3(Math.cos(angle), 0, Math.sin(angle));
		if (source.is(DamageTypeTags.IS_FALL)) {
			// As fast as somebody is who has fallen that far.
			double fast = Math.min(2.2, Math.sqrt(2 * 0.08 * (taken + 3)));
			limp(victim, new Vec3(spin.z * 0.12, -fast, spin.x * 0.12), null, spin.scale(0.12 + fast * 0.1));
		} else if (source.is(DamageTypeTags.IS_EXPLOSION)) {
			Vec3 from = source.getSourcePosition(), away = from == null ? Vec3.ZERO : victim.position().subtract(from).multiply(1, 0, 1).normalize();
			limp(victim, away.scale(0.45).add(0, 0.4, 0), null, spin.scale(0.3));
		}
	}

	/** A whole mountain is meant to be fun, so only the first fall counts in full. */
	@Override
	protected float harm(LivingEntity victim, DamageSource source, float amount) {
		return source.is(DamageTypeTags.IS_FALL) && is(victim) ? amount * 0.15F : amount;
	}

	/** The blow itself has already thrown them. */
	@Override
	protected double knockback(LivingEntity victim, DamageSource source, double power) {
		return is(victim) ? 0 : power;
	}

	@Override
	protected void leave(ServerPlayer p) {
		Limp l = SERVER.get(p.getId());
		if (l != null) rise(l);
	}

	@Override
	protected void stop() {
		for (Limp l : List.copyOf(SERVER.values())) rise(l);
		SERVER.clear();
	}
}
