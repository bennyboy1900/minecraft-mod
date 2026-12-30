package dev.lockout.events;

import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What the game only does for real players, for bodies that shall move like one. */
final class Legs {
	private Legs() {
	}

	/** Whoever sneaks does not step off an edge. */
	static Vec3 hold(Avatar body, Vec3 delta, MoverType type) {
		float step = body.maxUpStep();
		if (delta.y > 0 || type != MoverType.SELF && type != MoverType.PLAYER || !body.isShiftKeyDown() || !body.onGround() && (body.fallDistance >= step || falls(body, 0, 0, step))) return delta;
		double x = delta.x, z = delta.z;
		while (x != 0 && falls(body, x, 0, step)) x = less(x);
		while (z != 0 && falls(body, 0, z, step)) z = less(z);
		while (x != 0 && z != 0 && falls(body, x, z, step)) {
			x = less(x);
			z = less(z);
		}
		return new Vec3(x, delta.y, z);
	}

	private static double less(double d) {
		return Math.abs(d) <= 0.05 ? 0 : d - Math.signum(d) * 0.05;
	}

	private static boolean falls(LivingEntity body, double x, double z, double deep) {
		AABB b = body.getBoundingBox();
		return body.level().noCollision(body, new AABB(b.minX + 1e-7 + x, b.minY - deep - 1e-7, b.minZ + 1e-7 + z, b.maxX - 1e-7 + x, b.minY, b.maxZ - 1e-7 + z));
	}

	static float air(LivingEntity body) {
		return body.isSprinting() ? 0.026F : 0.02F;
	}

	/** Swims where he looks. */
	static void swim(Avatar body) {
		if (!body.isSwimming()) return;
		double look = body.getLookAngle().y;
		if (look <= 0 || body.isJumping() || !body.level().getFluidState(BlockPos.containing(body.getX(), body.getY() + 0.9, body.getZ())).isEmpty())
			body.addDeltaMovement(new Vec3(0, (look - body.getDeltaMovement().y) * (look < -0.2 ? 0.085 : 0.06), 0));
	}

	static void pose(Avatar body) {
		Pose wish = body.isSwimming() ? Pose.SWIMMING : body.isShiftKeyDown() ? Pose.CROUCHING : Pose.STANDING;
		if (body.isPassenger()) wish = Pose.STANDING;
		else if (!fits(body, wish)) wish = fits(body, Pose.CROUCHING) ? Pose.CROUCHING : Pose.SWIMMING;
		if (body.getPose() != wish) body.setPose(wish);
	}

	private static boolean fits(Avatar body, Pose pose) {
		return body.level().noCollision(body, body.getDimensions(pose).makeBoundingBox(body.position()).deflate(1e-7));
	}
}
