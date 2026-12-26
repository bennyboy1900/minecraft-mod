package dev.lockout.events;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Jump again right when you land, and every jump is faster and higher than the one before. The jumps themselves happen on the client. */
final class BunnyHop extends Run {
	/** From here on a landing is felt by everybody around. */
	private static final int HEAVY = 4;

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("body");
		g.add("bunny_hop", "rabbit_foot", "good", 3, 60, 1.3, "speed push gravity ground", s -> s.grounded() && !s.end(), BunnyHop::new);
		return g.list;
	}

	@Override
	protected void join(ServerPlayer p) {
		add(p, Attributes.STEP_HEIGHT, 0.5);
		number(p, 0);
		Phase.perch(p, true);
	}

	@Override
	protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		return source.is(DamageTypeTags.IS_FALL) ? 0 : amount;
	}

	/** @param value how many good jumps in a row, 0 for a missed one */
	@Override
	protected void action(ServerPlayer p, String what, int value) {
		if (!what.equals("hop") || !p.isAlive()) return;
		int before = number(p), now = value <= 0 ? 0 : Math.min(value, before + 1);
		number(p, now);
		p.resetFallDistance();
		CompoundTag tag = at(p.position());
		tag.putInt("entity", p.getId());
		tag.putInt("value", now);
		showAll("hop", tag);
		if (now == 0) return;
		ServerLevel level = p.level();
		farParticles(level, ParticleTypes.CLOUD, p.position(), 6 + now, 0.2 + now * 0.03, 0.05 + now * 0.01);
		if (now >= HEAVY) for (Mob mob : monsters(level, p.position(), 2 + now * 0.2)) {
			mob.hurtServer(level, p.damageSources().playerAttack(p), Math.min(12, now));
			push(mob, mob.position().subtract(p.position()).multiply(1, 0, 1).normalize().scale(0.6).add(0, 0.4, 0));
			sound(mob, SoundEvents.PLAYER_ATTACK_CRIT, 0.8F, 1.2F);
		}
		if (now == 10 && !hasWon(p)) win(p, 2);
	}

	/** Winning is no reason to stop. */
	@Override
	protected void endNow() {
	}

	/** Somebody may be far above the trees at the end. */
	@Override
	protected void stop() {
		for (ServerPlayer p : match.online()) {
			Phase.perch(p, false);
			if (!p.onGround()) featherLanding(p, 300);
		}
	}
}
