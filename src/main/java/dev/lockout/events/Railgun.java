package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/** Everybody may call a station in space and tell it where to shoot. What happens to that place is in {@link Strikes}. */
public final class Railgun extends Run {
	/** Same on the client: as far as one can aim. */
	public static final double RANGE = 220;

	private final Loan loan = new Loan(Marks.RAILGUN);
	private final OrbitMap.Sheets maps = new OrbitMap.Sheets(this);

	@Override
	protected void warn(int left) {
		each(maps::send);
	}

	@Override
	protected void join(ServerPlayer p) {
		maps.send(p);
		if (loan.hotbar(this, p)) sound(p, SoundEvents.ARMOR_EQUIP_NETHERITE, 1, 0.7F);
	}

	@Override
	protected void leave(ServerPlayer p) {
		loan.back(p);
	}

	@Override
	protected void tick(ServerPlayer p) {
		if (every(20) && loan.find(p) < 0) loan.hotbar(this, p);
		if (every(40) && !mode.strikes().away(p)) maps.send(p);
	}

	@Override
	protected float damageTaken(ServerPlayer p, net.minecraft.world.damagesource.DamageSource source, float amount) {
		return mode.strikes().away(p) ? 0 : amount;
	}

	public static String aim(float yaw, float pitch) {
		return String.format(Locale.ROOT, "rail %.3f %.3f", Mth.wrapDegrees(yaw), pitch);
	}

	@Override
	protected void action(ServerPlayer p, String what, int value) {
		if (!what.startsWith("rail ") || !p.isAlive() || p.isSpectator() || !p.getMainHandItem().is(Marks.RAILGUN) || mode.strikes().since(p) >= 0) return;
		String[] parts = what.split(" ");
		float yaw, pitch;
		try {
			yaw = Float.parseFloat(parts[1]);
			pitch = Float.parseFloat(parts[2]);
		} catch (RuntimeException e) {
			return;
		}
		if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) return;
		BlockPos at = target(p, Vec3.directionFromRotation(Math.clamp(pitch, -90, 90), yaw));
		if (at == null) {
			show(p, "rail_lost", new CompoundTag());
			return;
		}
		maps.send(p, at);
		mode.strikes().fire(this, p, at);
	}

	/** The block one looks at, as far as the land is there. */
	private static BlockPos target(ServerPlayer p, Vec3 look) {
		Vec3 eye = p.getEyePosition();
		double reach = RANGE;
		for (double d = 8; d < RANGE; d += 8) if (!p.level().hasChunkAt(BlockPos.containing(eye.add(look.scale(d))))) {
			reach = d - 8;
			break;
		}
		BlockHitResult hit = p.level().clip(new ClipContext(eye, eye.add(look.scale(reach)), ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, p));
		return hit.getType() == HitResult.Type.MISS ? null : hit.getBlockPos();
	}

	/** Called by the beam, maybe after the end of the event. */
	void burn(ServerPlayer p, double amount) {
		deadly(p, amount);
	}

	void counted(ServerPlayer p) {
		count(p, 1);
	}

	@Override
	protected void stop() {
		for (ServerPlayer p : match.online()) {
			if (loan.find(p) >= 0) sound(p, SoundEvents.ITEM_BREAK, 0.7F, 0.8F);
			loan.back(p);
			if (number(p) > 0) {
				say(p, "kills", number(p));
				reward(p, 2);
			}
		}
	}
}
