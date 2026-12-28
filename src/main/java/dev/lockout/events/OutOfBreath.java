package dev.lockout.events;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The bubbles that are only there under water otherwise. Running, jumping and hitting use them up, standing still brings them back. */
public final class OutOfBreath extends BaseStats {
	private static final float RUN = 2.3F, JUMP = 24, HIT = 14, STAND = 4.2F, WALK = 0.7F;
	/** Below this share a runner is done and has to get some air first. */
	public static final float SPENT = 0.02F, AGAIN = 0.2F;

	private static final class Lungs {
		float air;
		boolean spent;
		int hurt = -100;
		Vec3 last;
	}

	private final Map<UUID, Lungs> lungs = new HashMap<>();

	private Lungs of(ServerPlayer p) {
		return lungs.computeIfAbsent(p.getUUID(), id -> {
			Lungs l = new Lungs();
			l.air = p.getMaxAirSupply();
			return l;
		});
	}

	@Override
	protected void tick(ServerPlayer p) {
		super.tick(p);
		Lungs l = of(p);
		int most = p.getMaxAirSupply();
		Vec3 at = p.position();
		double moved = l.last == null ? 0 : at.subtract(l.last).horizontalDistance();
		l.last = at;
		if (p.isEyeInFluid(net.minecraft.tags.FluidTags.WATER)) {
			// Down there the game itself takes care of it.
			l.air = Math.min(l.air, p.getAirSupply());
			return;
		}
		if (p.isSprinting() && moved > 0.08 && !p.isPassenger()) use(p, l, RUN);
		else l.air = Math.min(most, l.air + (moved < 0.03 || p.isPassenger() ? STAND : WALK));
		if (l.spent && l.air > most * AGAIN) {
			l.spent = false;
			multiply(p, Attributes.MOVEMENT_SPEED, 1);
		}
		p.setAirSupply(Math.round(l.air));
	}

	private void use(ServerPlayer p, Lungs l, float amount) {
		l.air = Math.max(0, l.air - amount);
		if (l.air > p.getMaxAirSupply() * SPENT) return;
		if (!l.spent) {
			l.spent = true;
			multiply(p, Attributes.MOVEMENT_SPEED, 0.7);
			sound(p, SoundEvents.PLAYER_BREATH, 1, 0.8F);
		}
		if (time - l.hurt < 20) return;
		l.hurt = time;
		hurtBy(p, p.damageSources().drown(), 2 * power);
	}

	@Override
	protected void stat(ServerPlayer p, Stat<?> stat, int amount) {
		if (stat.getValue().equals(Stats.JUMP) && !p.isInWater()) use(p, of(p), JUMP);
	}

	@Override
	protected void punch(ServerPlayer p) {
		use(p, of(p), HIT);
	}

	@Override
	protected void leave(ServerPlayer p) {
		if (!p.isEyeInFluid(net.minecraft.tags.FluidTags.WATER)) p.setAirSupply(p.getMaxAirSupply());
	}
}
