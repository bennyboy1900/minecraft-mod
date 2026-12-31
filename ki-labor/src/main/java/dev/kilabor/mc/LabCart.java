package dev.kilabor.mc;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.vehicle.minecart.MinecartTNT;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** A minecart with TNT as it is in the game, except that the arena survives it. */
final class LabCart extends MinecartTNT {
	/** Whether a bot has put it there, so that it does not take it for one of the other side. */
	final boolean bot;

	LabCart(ServerLevel level, double x, double y, double z, boolean bot) {
		super(EntityTypes.TNT_MINECART, level);
		this.bot = bot;
		setInitialPos(x, y, z);
	}

	@Override
	protected void explode(@Nullable DamageSource source, double speedSqr) {
		if (isRemoved() || !(level() instanceof ServerLevel s)) return;
		// Gone first, or the blast sets it off once more.
		discard();
		double speed = Math.min(Math.sqrt(speedSqr), 5);
		s.explode(this, source, null, getX(), getY(), getZ(), (float) (4 + random.nextDouble() * 1.5 * speed), false, Level.ExplosionInteraction.NONE);
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}
}
