package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** An arrow with a will of its own: goes through one enemy after the other. With nobody left to hunt it is an ordinary arrow again. */
public final class HomingArrow extends Arrow {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Lockout.id("homing_arrow"));
	public static final EntityType<HomingArrow> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<HomingArrow>of(HomingArrow::new, MobCategory.MISC)
			.sized(0.5F, 0.5F).eyeHeight(0.13F).noSummon().noLootTable().clientTrackingRange(8).updateInterval(1).build(KEY));

	/** Enough for a whole herd, or for one boss a few times. */
	private static final int HITS = 12, SAME = 3;
	private static final double SIGHT = 56, JUMP = 20, STEP = 0.2;
	/** So long nobody can be chased without being hit. */
	private static final int PATIENCE = 50;

	private final Map<Integer, Integer> hits = new HashMap<>();
	private final Map<Integer, Integer> last = new HashMap<>();
	private LivingEntity prey;
	private int chase, struck, age;
	/** Somebody who has just been hit is left alone for so many ticks, so that the arrow comes round in a loop. */
	private int coast;
	private float pull = -1;
	/** Whoever aims at a cow wants cows. Everybody else keeps the cows. */
	private boolean anything;
	private boolean spent;

	public HomingArrow(EntityType<? extends Arrow> type, Level level) {
		super(type, level);
	}

	/** Only here so that the type exists early enough. */
	public static void init() {
	}

	static HomingArrow shot(Level level, LivingEntity shooter, ItemStack ammo, ItemStack bow, boolean crit) {
		HomingArrow arrow = new HomingArrow(TYPE, level);
		// The ordinary arrow knows what kind it is, whether it may be picked up and how hard the bow hits.
		Arrow plain = new Arrow(level, shooter, ammo.copyWithCount(1), bow);
		arrow.setOwner(shooter);
		arrow.setPos(plain.position());
		arrow.load(ammo, plain.pickup, bow);
		arrow.setCritArrow(crit);
		return arrow;
	}

	private ItemStack weapon = ItemStack.EMPTY;

	private void load(ItemStack ammo, Pickup pickup, ItemStack bow) {
		setPickupItemStack(ammo.copyWithCount(1));
		this.pickup = pickup;
		weapon = bow.copy();
	}

	@Override
	public ItemStack getWeaponItem() {
		return weapon.isEmpty() ? super.getWeaponItem() : weapon;
	}

	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this, 1);
	}

	@Override
	public void tick() {
		if (level().isClientSide()) {
			// The server says where it is. Guessing would only make it jitter.
			if (isInGround()) super.tick();
			return;
		}
		HomingBow event = HomingBow.running((ServerLevel) level(), getOwner());
		if (event == null || spent || isInGround()) {
			super.tick();
			return;
		}
		if (pull < 0) pull = Math.clamp((float) getDeltaMovement().length() / 3, 0.15F, 1);
		age++;
		Vec3 before = position();
		List<Vec3> path = new ArrayList<>(List.of(before));
		if (!hunt(event, path)) {
			setCritArrow(false);
			super.tick();
			path.add(position());
		}
		event.trail(this, path);
	}

	/** One tick of flight. False if there is nobody to go for. */
	private boolean hunt(HomingBow event, List<Vec3> path) {
		ServerLevel level = (ServerLevel) level();
		if (prey != null && (!fair(prey) || ++chase > PATIENCE)) prey = null;
		if (prey == null && !choose(level)) return false;
		Vec3 dir = getDeltaMovement().normalize();
		if (dir.lengthSqr() < 0.5) dir = getLookAngle();
		double speed = 0.7 + 0.9 * pull;
		if (coast > 0) coast--;
		for (double way = 0; way < speed; way += STEP) {
			Vec3 at = position(), to = heart(prey).subtract(at);
			double far = to.length();
			// Swings round in a curve that gets tighter and tighter, until there is no way past.
			double turn = coast > 0 ? 0 : Math.min(1, 0.05 + chase * 0.018 + 0.5 / Math.max(0.5, far));
			Vec3 next = dir.lerp(to.normalize(), turn).normalize();
			if (blocked(level, at, next)) next = to.normalize();
			if (blocked(level, at, next)) {
				// A wall. Somebody else, or the way every arrow goes.
				prey = null;
				if (choose(level)) continue;
				setDeltaMovement(dir.scale(speed));
				if (struck > 0) finish(dir);
				break;
			}
			dir = next;
			setPos(at.add(dir.scale(STEP)));
			if (coast > 0 || !body(prey).inflate(0.25).contains(position())) continue;
			path.add(position());
			strike(event, level, prey, dir);
			if (isRemoved()) return true;
			if (struck >= HITS || !choose(level)) {
				finish(dir);
				break;
			}
		}
		path.add(position());
		if (!spent) setDeltaMovement(dir.scale(speed));
		float yaw = (float) Math.toDegrees(Mth.atan2(dir.x, dir.z)), pitch = (float) Math.toDegrees(Mth.atan2(dir.y, dir.horizontalDistance()));
		setRot(yaw, pitch);
		return true;
	}

	/** Tired. Flies on a bit and falls down, where it can be picked up. */
	private void finish(Vec3 dir) {
		spent = true;
		prey = null;
		setCritArrow(false);
		setDeltaMovement(dir.scale(0.35));
	}

	private void strike(HomingBow event, ServerLevel level, LivingEntity victim, Vec3 dir) {
		Entity owner = getOwner();
		DamageSource arrow = damageSources().arrow(this, owner == null ? this : owner), magic = damageSources().indirectMagic(this, owner);
		// Endermen dodge arrows, and some others let them bounce off. Not this one.
		DamageSource source = victim instanceof Enderman ? magic : arrow;
		float damage = 4 + 7 * pull;
		if (!getWeaponItem().isEmpty()) damage = EnchantmentHelper.modifyDamage(level, getWeaponItem(), victim, source, damage);
		if (isOnFire()) victim.igniteForSeconds(5);
		if (owner instanceof LivingEntity shooter) shooter.setLastHurtMob(victim);
		victim.setInvulnerableTime(0);
		boolean hit = wound(level, victim, source, damage);
		if (!hit && source == arrow) hit = wound(level, victim, source = magic, damage);
		if (hit) {
			doKnockback(victim, source);
			if (!getWeaponItem().isEmpty()) EnchantmentHelper.doPostAttackEffectsWithItemSource(level, victim, source, getWeaponItem());
			doPostHurtEffects(victim);
		}
		hits.merge(victim.getId(), 1, Integer::sum);
		last.put(victim.getId(), age);
		struck++;
		chase = 0;
		prey = null;
		event.struck(level, position(), owner, struck, dir);
	}

	/** Where it hurts. A dragon hardly feels anything outside of its head. */
	private static AABB body(LivingEntity e) {
		// The head only knows where it belongs once the dragon has moved.
		return (e instanceof EnderDragon dragon && dragon.head.distanceToSqr(dragon) < 144 ? dragon.head : e).getBoundingBox();
	}

	private static Vec3 heart(LivingEntity e) {
		return body(e).getCenter();
	}

	private static boolean wound(ServerLevel level, LivingEntity victim, DamageSource source, float damage) {
		return victim instanceof EnderDragon dragon ? dragon.hurt(level, dragon.head, source, damage) : victim.hurtServer(level, source, damage);
	}

	private boolean blocked(ServerLevel level, Vec3 at, Vec3 dir) {
		return level.clip(new ClipContext(at, at.add(dir.scale(STEP + 0.1)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS;
	}

	private boolean sees(ServerLevel level, LivingEntity e) {
		return level.clip(new ClipContext(position(), heart(e), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
	}

	private static boolean enemy(LivingEntity e) {
		if (e instanceof VapeKid) return true;
		if (!(e instanceof Mob mob)) return false;
		if (mob.getTarget() instanceof Player) return true;
		// Endermen and piglins stay peaceful as long as nobody shoots at them.
		return e instanceof Enemy && !(e instanceof NeutralMob);
	}

	private boolean fair(LivingEntity e) {
		if (!e.isAlive() || e.isRemoved() || e.isInvulnerable() || e.isSpectator() || e == getOwner()) return false;
		if (e.level() != level()) return false;
		if (enemy(e)) return true;
		if (!(e instanceof Mob mob) || e instanceof AbstractVillager || e instanceof AbstractGolem || e.hasCustomName() || mob.isLeashed() || e.isVehicle() || e.isPassenger()) return false;
		return !(e instanceof TamableAnimal pet && pet.isTame()) && !(e instanceof AbstractHorse horse && horse.isTamed());
	}

	private boolean choose(ServerLevel level) {
		boolean first = struck == 0;
		// The first one is where the bow points. Later everybody around counts.
		double reach = first && age <= 2 ? SIGHT : JUMP;
		Vec3 at = position(), dir = getDeltaMovement().normalize();
		LivingEntity best = null;
		double least = Double.MAX_VALUE;
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(reach), this::fair)) {
			boolean enemy = enemy(e);
			int before = hits.getOrDefault(e.getId(), 0);
			if (before >= SAME) continue;
			boolean fresh = age - last.getOrDefault(e.getId(), -100) < 6;
			Vec3 to = heart(e).subtract(at);
			double far = to.length(), angle = far < 0.01 ? 0 : Math.acos(Math.clamp(to.dot(dir) / far, -1, 1));
			if (far > reach) continue;
			double cost = far + before * 40 + (fresh ? 1000 : 0);
			if (first) {
				// An animal has to be meant.
				double wide = age <= 2 ? enemy ? 1 : 0.35 : Math.PI;
				if (angle > wide || !enemy && age > 2) continue;
				cost += angle * 45 + (enemy || angle < 0.1 ? 0 : 30);
			} else {
				if (!enemy && !anything) continue;
				cost += angle * 1.5;
			}
			if (cost >= least || !sees(level, e)) continue;
			least = cost;
			best = e;
		}
		if (best == null) return false;
		if (first) anything = !enemy(best);
		prey = best;
		chase = 0;
		coast = least >= 1000 ? 5 : 0;
		if (!first) level.playSound(null, at.x, at.y, at.z, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.35F, 1.7F + random.nextFloat() * 0.2F);
		return true;
	}
}
