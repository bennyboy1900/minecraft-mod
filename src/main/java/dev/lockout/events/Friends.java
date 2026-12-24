package dev.lockout.events;

import dev.lockout.game.Match;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Vexes that fight for a player. They outlive the event that called them. */
final class Friends {
	static final String TAG = "lockout_friend";
	static final int LIFE = 180 * 20;
	private static final int MOST = 12;

	private record Friend(Vex vex, UUID owner, int until) {
	}

	private final Match match;
	private final List<Friend> friends = new ArrayList<>();
	/** What the owner has hit last. */
	private final Map<UUID, LivingEntity> prey = new HashMap<>();

	Friends(Match match) {
		this.match = match;
	}

	static boolean is(Entity entity) {
		return entity != null && entity.entityTags().contains(TAG);
	}

	void call(ServerPlayer owner, Vec3 at) {
		if (friends.stream().filter(f -> f.owner.equals(owner.getUUID())).count() >= MOST) return;
		ServerLevel level = owner.level();
		Vex vex = EntityTypes.VEX.create(level, EntitySpawnReason.EVENT);
		if (vex == null) return;
		vex.snapTo(at.x, at.y + 0.5, at.z, owner.getYRot(), 0);
		vex.finalizeSpawn(level, level.getCurrentDifficultyAt(vex.blockPosition()), EntitySpawnReason.EVENT, null);
		vex.addTag(TAG);
		vex.setPersistenceRequired();
		vex.setLimitedLife(LIFE);
		level.addFreshEntity(vex);
		level.sendParticles(ParticleTypes.SOUL, at.x, at.y + 0.8, at.z, 24, 0.3, 0.5, 0.3, 0.05);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.EVOKER_PREPARE_SUMMON, owner.getSoundSource(), 0.8F, 1.3F);
		friends.add(new Friend(vex, owner.getUUID(), match.runningTicks() + LIFE));
	}

	/** Like wolves: whatever the owner hits with the hand is what all of them go for, at once. */
	void attack(ServerPlayer owner, LivingEntity victim) {
		if (!(victim instanceof Mob) || is(victim) || friends.stream().noneMatch(f -> f.owner.equals(owner.getUUID()))) return;
		prey.put(owner.getUUID(), victim);
		for (Friend f : friends) if (f.owner.equals(owner.getUUID()) && f.vex.getTarget() != victim) f.vex.setTarget(victim);
	}

	void tick() {
		if (friends.isEmpty()) return;
		int now = match.runningTicks();
		friends.removeIf(f -> {
			if (f.vex.isRemoved()) return true;
			if (now < f.until) return false;
			if (f.vex.level() instanceof ServerLevel level) level.sendParticles(ParticleTypes.POOF, f.vex.getX(), f.vex.getY() + 0.4, f.vex.getZ(), 10, 0.2, 0.2, 0.2, 0.02);
			f.vex.discard();
			return true;
		});
		for (Friend f : friends) guide(f);
	}

	private void guide(Friend f) {
		Vex vex = f.vex;
		if (vex.getTarget() instanceof Player || is(vex.getTarget())) vex.setTarget(null);
		if (match.runningTicks() % 5 != 0) return;
		ServerPlayer owner = match.server.getPlayerList().getPlayer(f.owner);
		if (owner == null || owner.level() != vex.level()) return;
		LivingEntity target = vex.getTarget(), wanted = prey.get(f.owner);
		if (wanted != null && (!wanted.isAlive() || wanted.level() != vex.level() || wanted.distanceTo(owner) > 32)) {
			prey.remove(f.owner);
			wanted = null;
		}
		if (wanted != null) {
			if (target != wanted) vex.setTarget(wanted);
			return;
		}
		if (target == null || !target.isAlive() || target.distanceTo(owner) > 28) {
			vex.setTarget(null);
			// First whoever attacks the owner, then whatever the owner attacks, then the nearest monster.
			LivingEntity best = foe(owner.getLastHurtByMob()) ? owner.getLastHurtByMob() : foe(owner.getLastHurtMob()) ? owner.getLastHurtMob()
					: Run.monsters(owner.level(), owner.position(), 14).stream().filter(Friends::foe).filter(m -> !(m instanceof Creeper c && c.isIgnited())).min(Comparator.comparingDouble(m -> m.distanceToSqr(owner))).orElse(null);
			if (best != null && best.distanceTo(owner) < 24) vex.setTarget(best);
		}
		if (vex.getTarget() != null) return;
		vex.setIsCharging(false);
		double angle = vex.getId() * 1.7 + match.runningTicks() * 0.04;
		Vec3 seat = owner.position().add(Math.sin(angle) * 2.2, 1.9 + Math.sin(angle * 2.3) * 0.4, Math.cos(angle) * 2.2);
		if (vex.position().distanceTo(owner.position()) > 30) vex.snapTo(seat.x, seat.y, seat.z, 0, 0);
		vex.getMoveControl().setWantedPosition(seat.x, seat.y, seat.z, 1);
	}

	private static boolean foe(LivingEntity e) {
		return e instanceof Mob && e.isAlive() && !is(e) && (e instanceof Enemy || !(e instanceof net.minecraft.world.entity.TamableAnimal));
	}

	void clear() {
		friends.forEach(f -> f.vex.discard());
		friends.clear();
		prey.clear();
	}
}
