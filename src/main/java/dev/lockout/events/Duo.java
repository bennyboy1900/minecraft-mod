package dev.lockout.events;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Events in which two players do something with each other for a moment. Meanwhile they stand face to face, and nothing can happen to them. */
abstract class Duo extends Run {
	/** Two players in the middle of it. */
	protected static class Act {
		final ServerPlayer a, b;
		private final Vec3 fromA, fromB;
		final int ticks;
		private Vec3 atA, atB;
		int age;

		Act(ServerPlayer a, ServerPlayer b, int ticks) {
			this.a = a;
			this.b = b;
			this.ticks = ticks;
			fromA = atA = a.position();
			fromB = atB = b.position();
		}

		private boolean broken() {
			return !a.isAlive() || !b.isAlive() || a.hasDisconnected() || b.hasDisconnected() || a.level() != b.level() || a.isSpectator() || b.isSpectator();
		}
	}

	private final List<Act> acts = new ArrayList<>();

	/** Once per tick, from 1 to the length of the act. */
	protected abstract void act(Act act);

	/** @param whole false if something came in between */
	protected void done(Act act, boolean whole) {
	}

	protected final boolean busy(LivingEntity e) {
		for (Act act : acts) if (act.a == e || act.b == e) return true;
		return false;
	}

	/** Puts both face to face, if there is room. @param share how much of the way the first one goes, 0 to 1 */
	protected final void begin(Act act, double apart, double share, float pitch) {
		ServerPlayer a = act.a, b = act.b;
		Vec3 way = b.position().subtract(a.position()).multiply(1, 0, 1);
		Vec3 dir = way.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, a.getYRot()) : way.normalize();
		double far = way.length() - apart;
		// The usual way first. Where a wall is in between, one of them has to go all of it.
		for (double s : new double[]{share, 1, 0}) {
			Vec3 toA = a.position().add(dir.scale(far * s)), toB = b.position().subtract(dir.scale(far * (1 - s)));
			if (!fits(a, toA) || !fits(b, toB)) continue;
			act.atA = toA;
			act.atB = toB;
			break;
		}
		stand(a, act.atA, dir, pitch);
		stand(b, act.atB, dir.scale(-1), pitch);
		acts.add(act);
		// Nobody is torn out of it by the end of the event.
		if (left() < act.ticks + 4) {
			length = time + act.ticks + 4;
			match.markDirty();
		}
	}

	private static boolean fits(ServerPlayer p, Vec3 at) {
		return p.level().noCollision(p, p.getBoundingBox().move(at.subtract(p.position())).deflate(0.01));
	}

	private static void stand(ServerPlayer p, Vec3 at, Vec3 dir, float pitch) {
		p.stopRiding();
		p.stopUsingItem();
		p.closeContainer();
		p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), (float) Math.toDegrees(Math.atan2(-dir.x, dir.z)), pitch, true);
		p.setDeltaMovement(Vec3.ZERO);
		p.resetFallDistance();
	}

	/** Middle between both, that many blocks above their feet. */
	protected static Vec3 middle(Act act, double up) {
		return act.atA.add(act.atB).scale(0.5).add(0, up, 0);
	}

	protected static CompoundTag tag(Act act, Vec3 at) {
		Vec3 dir = act.atB.subtract(act.atA).multiply(1, 0, 1).normalize();
		CompoundTag tag = at(at);
		tag.putInt("a", act.a.getId());
		tag.putInt("b", act.b.getId());
		tag.putInt("ticks", act.ticks);
		tag.putDouble("dx", dir.x);
		tag.putDouble("dz", dir.z);
		return tag;
	}

	@Override
	protected void tick() {
		for (Act act : List.copyOf(acts)) {
			if (act.broken()) {
				end(act, false);
				continue;
			}
			act.age++;
			act.a.resetFallDistance();
			act.b.resetFallDistance();
			act(act);
			if (act.age >= act.ticks) end(act, true);
		}
	}

	private void end(Act act, boolean whole) {
		if (!acts.remove(act)) return;
		if (!whole) {
			CompoundTag tag = new CompoundTag();
			tag.putInt("a", act.a.getId());
			tag.putInt("b", act.b.getId());
			showAll("duo_over", tag);
		}
		back(act.a, act.atA, act.fromA);
		back(act.b, act.atB, act.fromB);
		done(act, whole);
	}

	/** Whoever was fetched to a place without a floor goes back to where they stood. */
	private void back(ServerPlayer p, Vec3 at, Vec3 from) {
		if (!p.isAlive() || p.hasDisconnected()) return;
		softLanding(p, 60);
		boolean floor = !p.level().noCollision(p, p.getBoundingBox().expandTowards(0, -1.2, 0));
		if (!floor && p.position().distanceToSqr(at) < 4 && at.distanceToSqr(from) > 0.01) p.teleportTo(from.x, from.y, from.z);
	}

	@Override
	protected void leave(ServerPlayer player) {
		for (Act act : List.copyOf(acts)) if (act.a == player || act.b == player) end(act, false);
	}

	@Override
	protected void stop() {
		for (Act act : List.copyOf(acts)) end(act, false);
	}

	// ---- nothing gets in between

	/** The fist of a friend does not hurt. */
	private static boolean friendly(LivingEntity victim, DamageSource source) {
		return victim instanceof ServerPlayer && source.getDirectEntity() instanceof Player && source.getDirectEntity() != victim;
	}

	/** Whether fists between players are part of the event. */
	protected boolean fists() {
		return false;
	}

	@Override
	protected float harm(LivingEntity victim, DamageSource source, float amount) {
		return busy(victim) || fists() && friendly(victim, source) ? 0 : amount;
	}

	@Override
	protected double knockback(LivingEntity victim, DamageSource source, double power) {
		return busy(victim) || fists() && friendly(victim, source) ? 0 : power;
	}

	@Override
	protected double visibility(ServerPlayer player) {
		return busy(player) ? 0 : 1;
	}

	@Override
	protected boolean allowUse(ServerPlayer player, ItemStack stack) {
		return !busy(player);
	}

	@Override
	protected boolean allowBreak(ServerPlayer player) {
		return !busy(player);
	}
}
