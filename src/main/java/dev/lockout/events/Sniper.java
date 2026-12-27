package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Everybody gets a rifle, and somebody in the sky already has one. His red line is always a little behind you: when it stops
 * moving, you should not. Or you shoot first.
 */
public final class Sniper extends Run {
	public static final int ROUNDS = 5;
	/** Ticks from a shot to the next one, for a new magazine, and until the bolt starts to move. */
	public static final int BOLT = 24, RELOAD = 60, REST = 3;
	private static final double RANGE = 192, DAMAGE = 34, SPREAD = 0.045;
	private static final int PIERCE = 5;
	/** So much later than the client a shot may arrive here, or earlier. */
	private static final int GRACE = 8;
	/** The other one: his line follows, stops, shoots, and then he has to load as well. */
	private static final int CYCLE = 100, LOCK = 54, SHOT = 66, AGAIN = 150;
	private static final double AWAY = 46, HIGH = 19;

	/** What is in the rifle. Both sides count for themselves, that is how it feels immediate. */
	public static final class Magazine {
		public int rounds = ROUNDS;
		public int since = 1000;
		/** Ticks into moving the bolt or into changing the magazine, or -1. */
		public int bolt = -1, loading = -1;

		public void tick() {
			since++;
			if (bolt >= 0 && ++bolt >= BOLT) bolt = -1;
			if (loading >= 0 && ++loading >= RELOAD) fill();
			if (since == REST) {
				if (rounds > 0) bolt = 0;
				else loading = 0;
			}
		}

		public void fill() {
			rounds = ROUNDS;
			loading = bolt = -1;
		}

		public boolean load() {
			if (loading >= 0 || bolt >= 0 || rounds == ROUNDS || since < REST) return false;
			loading = 0;
			return true;
		}

		/** @param grace how many ticks too early is still all right */
		public boolean shoot(int grace) {
			if (loading >= RELOAD - grace) fill();
			if (rounds == 0 || loading >= 0 || since < REST + BOLT - grace) return false;
			bolt = -1;
			rounds--;
			since = 0;
			return true;
		}
	}

	/** The one in the sky who is after one of the players. */
	private static final class Nest {
		Mob shooter;
		Phantom mount;
		Vec3 at, aim;
		double way;
		int time, gone;
	}

	private record Hit(Entity entity, Vec3 at, double far) {
	}

	private final Loan loan = new Loan(Marks.SNIPER);
	private final Map<UUID, Magazine> magazines = new HashMap<>();
	private final Map<UUID, Nest> nests = new HashMap<>();
	private final Map<UUID, Integer> farthest = new HashMap<>();

	private Magazine magazine(ServerPlayer p) {
		return magazines.computeIfAbsent(p.getUUID(), k -> new Magazine());
	}

	@Override
	protected void join(ServerPlayer p) {
		magazines.put(p.getUUID(), new Magazine());
		if (loan.hotbar(this, p)) sound(p, SoundEvents.ARMOR_EQUIP_NETHERITE, 1, 0.8F);
	}

	@Override
	protected void leave(ServerPlayer p) {
		loan.back(p);
		Nest n = nests.remove(p.getUUID());
		if (n != null) vanish(n);
	}

	@Override
	protected void tick(ServerPlayer p) {
		magazine(p).tick();
		if (every(20) && loan.find(p) < 0) loan.hotbar(this, p);
		hunt(p, nests.computeIfAbsent(p.getUUID(), k -> new Nest()));
	}

	// ------------------------------------------------------------------ the one in the sky

	private static void vanish(Nest n) {
		for (Entity e : new Entity[]{n.shooter, n.mount}) if (e != null && !e.isRemoved()) {
			if (e.level() instanceof ServerLevel level) particles(level, ParticleTypes.POOF, e.position().add(0, 0.8, 0), 12, 0.5, 0.03);
			e.discard();
		}
		n.shooter = null;
		n.mount = null;
	}

	private void appear(ServerPlayer p, Nest n) {
		// Best where both can see each other.
		Vec3 eye = p.getEyePosition();
		for (int i = 0; i < 14; i++) {
			n.way = random.nextDouble() * Math.PI * 2;
			n.at = place(p, n);
			if (p.level().hasChunkAt(BlockPos.containing(n.at)) && p.level().clip(new ClipContext(eye, n.at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS) break;
		}
		n.aim = p.position().add(random.nextGaussian() * 5, 0, random.nextGaussian() * 5);
		n.time = 0;
		n.mount = spawn(EntityTypes.PHANTOM, p.level(), n.at, m -> {
			m.setNoAi(true);
			m.setPhantomSize(3);
			m.setSilent(true);
			m.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 4000, 0, false, false));
			// Nobody sees it, but it keeps the daylight from setting the phantom on fire.
			m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
			m.setDropChance(EquipmentSlot.HEAD, 0);
		});
		n.shooter = spawn(EntityTypes.SKELETON, p.level(), n.at, m -> {
			m.setNoAi(true);
			m.setAggressive(true);
			m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Marks.SNIPER));
			m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
			m.setDropChance(EquipmentSlot.MAINHAND, 0);
			m.setDropChance(EquipmentSlot.HEAD, 0);
			m.addEffect(new MobEffectInstance(MobEffects.GLOWING, 4000, 0, false, false));
		});
		if (n.shooter != null && n.mount != null) n.shooter.startRiding(n.mount, true, true);
	}

	private Vec3 place(ServerPlayer p, Nest n) {
		return p.position().add(Math.sin(n.way) * AWAY, HIGH, Math.cos(n.way) * AWAY);
	}

	private void hunt(ServerPlayer p, Nest n) {
		if (n.gone > 0) {
			n.gone--;
			return;
		}
		if (n.shooter != null && (!n.shooter.isAlive() || n.shooter.level() != p.level())) {
			vanishMount(n);
			n.shooter = null;
			n.at = null;
			n.gone = AGAIN;
			return;
		}
		if (n.at == null) {
			if (left() < 60) return;
			appear(p, n);
		}
		// Whoever loses his phantom falls out of the sky.
		if (n.mount != null && !n.mount.isAlive()) {
			n.mount = null;
			if (n.shooter != null) n.shooter.hurtServer(p.level(), p.damageSources().playerAttack(p), 1000);
			return;
		}
		n.way += 0.0035;
		Vec3 to = place(p, n), step = to.subtract(n.at);
		n.at = step.length() > 40 ? to : n.at.add(step.length() > 0.7 ? step.normalize().scale(0.7) : step);
		int t = n.time++ % CYCLE;
		Vec3 body = p.position().add(0, p.getBbHeight() * 0.6, 0), nest = n.at.add(0, 1.6, 0);
		float yaw = (float) Math.toDegrees(Math.atan2(-(body.x - n.at.x), body.z - n.at.z)), pitch = (float) -Math.toDegrees(Math.atan2(body.y - nest.y, body.subtract(nest).horizontalDistance()));
		if (n.mount != null) {
			n.mount.setPos(n.at.x, n.at.y, n.at.z);
			turn(n.mount, yaw, 0);
		}
		if (n.shooter != null) turn(n.shooter, yaw, pitch);
		if (t > SHOT) {
			n.aim = n.aim.lerp(body, 0.05);
			return;
		}
		if (left() < 10 && t < SHOT) return;
		if (t < LOCK) {
			n.aim = n.aim.lerp(body, 0.13 + 0.05 * power);
			if (t % 12 == 0) sound(p, SoundEvents.NOTE_BLOCK_HAT.value(), 0.7F, 0.8F + t / 60F);
		} else if (t == LOCK) sound(p, SoundEvents.CROSSBOW_LOADING_END.value(), 1, 1.4F);
		Vec3 dir = n.aim.subtract(nest).normalize();
		Vec3 end = p.level().clip(new ClipContext(nest, n.aim.add(dir.scale(8)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation();
		if (t % 2 == 0) {
			CompoundTag tag = at(end);
			tag.put("from", at(nest.add(dir.scale(1.6))));
			tag.putInt("entity", p.getId());
			tag.putInt("state", t == SHOT ? 2 : t >= LOCK ? 1 : 0);
			showAll("laser", tag);
		}
		if (t != SHOT) return;
		sound(p.level(), nest.lerp(body, 0.7), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 3, 0.7F);
		particles(p.level(), ParticleTypes.CRIT, end, 20, 0.2, 0.3);
		for (ServerPlayer o : players()) {
			if (o.level() != p.level()) continue;
			Vec3 at = o.position().add(0, o.getBbHeight() * 0.55, 0);
			double along = at.subtract(nest).dot(dir);
			Vec3 near = nest.add(dir.scale(along));
			if (along > nest.distanceTo(end) + 0.4 || Math.abs(near.y - at.y) > 1.1 || near.subtract(at).horizontalDistance() > 0.6) continue;
			show(o, "zap", new CompoundTag());
			deadly(o, 13 + 3 * count(o, 1));
		}
	}

	private static void vanishMount(Nest n) {
		if (n.mount != null && !n.mount.isRemoved()) {
			if (n.mount.level() instanceof ServerLevel level) farParticles(level, ParticleTypes.POOF, n.mount.position(), 24, 0.8, 0.05);
			n.mount.discard();
		}
		n.mount = null;
	}

	private static void turn(Mob m, float yaw, float pitch) {
		m.setYRot(yaw);
		m.setXRot(pitch);
		m.setYHeadRot(yaw);
		m.setYBodyRot(yaw);
	}

	@Override
	protected void kill(ServerPlayer player, LivingEntity victim) {
		if (nests.values().stream().noneMatch(n -> n.shooter == victim)) return;
		farParticles(player.level(), ParticleTypes.EXPLOSION, victim.position().add(0, 1, 0), 2, 0.4, 0);
		say(player, "down");
		reward(player, 2);
	}

	// ------------------------------------------------------------------ the own rifle

	/** The client says where it was aiming, otherwise a fast turn of the head would miss. The value is 1 through the scope. */
	@Override
	protected void action(ServerPlayer p, String what, int value) {
		if (!what.startsWith("sniper") || !p.isAlive() || p.isSpectator() || !p.getMainHandItem().is(Marks.SNIPER)) return;
		if (what.equals("sniper_load")) {
			if (magazine(p).load()) for (ServerPlayer o : near(p)) if (o != p) show(o, "sniper_load", who(p));
			return;
		}
		String[] parts = what.split(" ");
		float yaw, pitch;
		try {
			yaw = Float.parseFloat(parts[1]);
			pitch = Float.parseFloat(parts[2]);
		} catch (RuntimeException e) {
			return;
		}
		if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) return;
		if (magazine(p).shoot(GRACE)) shoot(p, Vec3.directionFromRotation(Math.clamp(pitch, -90, 90), yaw), value == 1);
	}

	public static String aim(float yaw, float pitch) {
		return String.format(Locale.ROOT, "sniper %.3f %.3f", Mth.wrapDegrees(yaw), pitch);
	}

	private static CompoundTag who(ServerPlayer p) {
		CompoundTag tag = at(p.position());
		tag.putInt("entity", p.getId());
		return tag;
	}

	private List<ServerPlayer> near(ServerPlayer p) {
		return match.online().stream().filter(o -> o.level() == p.level() && o.distanceToSqr(p) < 160 * 160).toList();
	}

	/** Nobody shoots into land that is not there yet. */
	private static double reach(ServerLevel level, Vec3 eye, Vec3 look) {
		for (double d = 8; d < RANGE; d += 8) if (!level.hasChunkAt(BlockPos.containing(eye.add(look.scale(d))))) return d - 8;
		return RANGE;
	}

	private void shoot(ServerPlayer p, Vec3 look, boolean scoped) {
		ServerLevel level = p.level();
		if (!scoped) look = look.add(random.nextGaussian() * SPREAD, random.nextGaussian() * SPREAD, random.nextGaussian() * SPREAD).normalize();
		Vec3 eye = p.getEyePosition(), most = eye.add(look.scale(reach(level, eye, look)));
		BlockHitResult wall = level.clip(new ClipContext(eye, most, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
		Vec3 end = wall.getLocation();
		List<Hit> hits = new ArrayList<>();
		for (Entity e : level.getEntities(p, new AABB(eye, end).inflate(2), e -> e.isAlive() && !e.isSpectator() && (e.isPickable() || e instanceof LivingEntity) && e != p.getVehicle())) {
			AABB body = e.getBoundingBox().inflate(0.1 + 0.0015 * eye.distanceTo(e.position()));
			Optional<Vec3> at = body.contains(eye) ? Optional.of(eye) : body.clip(eye, end);
			at.ifPresent(v -> hits.add(new Hit(e, v, eye.distanceTo(v))));
		}
		hits.sort(Comparator.comparingDouble(Hit::far));
		double strong = 1;
		int through = 0;
		for (Hit hit : hits) {
			if (through++ >= PIERCE) {
				end = hit.at;
				break;
			}
			strike(p, hit, look, strong);
			strong *= 0.75;
		}
		if (through <= PIERCE && wall.getType() != HitResult.Type.MISS) {
			farParticles(level, dust(level.getBlockState(wall.getBlockPos())), end, 26, 0.12, 0.2);
			farParticles(level, ParticleTypes.SMOKE, end, 6, 0.08, 0.03);
			sound(level, end, SoundEvents.ANVIL_LAND, 0.35F, 2);
		}
		p.gameEvent(net.minecraft.world.level.gameevent.GameEvent.EXPLODE);
		CompoundTag tag = who(p);
		tag.put("end", at(end));
		for (ServerPlayer o : near(p)) show(o, "sniper_shot", tag.copy());
	}

	private void strike(ServerPlayer p, Hit hit, Vec3 look, double strong) {
		Entity e = hit.entity;
		// Friends only fly.
		if (e instanceof ServerPlayer friend) {
			if (match.isPlaying(friend)) push(friend, look.scale(1.1).add(0, 0.35, 0));
			return;
		}
		boolean head = e instanceof LivingEntity living && hit.at.y > living.getEyeY() - 0.16 * living.getBbHeight();
		if (e instanceof Mob mob) mob.setInvulnerableTime(0);
		boolean hurt = e.hurtServer(p.level(), p.damageSources().playerAttack(p), (float) (DAMAGE * strong * (head ? 2 : 1)));
		if (!hurt) return;
		if (e.isPushable()) push(e, look.scale(0.9).add(0, 0.25, 0));
		farParticles(p.level(), head ? ParticleTypes.ENCHANTED_HIT : ParticleTypes.CRIT, hit.at, head ? 24 : 14, 0.15, 0.4);
		boolean killed = e instanceof LivingEntity living && living.isDeadOrDying();
		int far = (int) hit.far;
		if (killed) farthest.merge(p.getUUID(), far, Math::max);
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("head", head);
		tag.putBoolean("kill", killed);
		tag.putInt("far", far);
		show(p, "sniper_hit", tag);
	}

	@Override
	protected void stop() {
		nests.values().forEach(Sniper::vanish);
		for (ServerPlayer p : match.online()) {
			if (loan.find(p) >= 0) sound(p, SoundEvents.ITEM_BREAK, 0.7F, 0.8F);
			loan.back(p);
			int far = farthest.getOrDefault(p.getUUID(), 0);
			if (far > 0) say(p, "best", far);
		}
		if (time >= length) each(p -> {
			if (number(p) == 0) reward(p, 3);
		});
	}
}
