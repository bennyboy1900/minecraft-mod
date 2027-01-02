package dev.lockout.events;

import com.mojang.math.Transformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A block that flies around: it looks like the real one, turns around its own middle and moves smoothly for everybody. */
final class Lump {
	final BlockState state;
	final Display.BlockDisplay display;
	final Quaternionf turn = new Quaternionf();
	Vec3 at;
	Vec3 motion = Vec3.ZERO;
	float size;
	/** Free for whoever uses it. */
	int since;

	Lump(Run run, ServerLevel level, Vec3 middle, BlockState state, float size) {
		this.state = state;
		this.size = size;
		at = middle;
		display = run.spawn(EntityTypes.BLOCK_DISPLAY, level, middle, d -> {
			d.setYRot(0);
			d.setBlockState(state);
			d.setTransformation(shape());
			d.setPosRotInterpolationDuration(2);
			d.setTransformationInterpolationDuration(2);
			d.setViewRange(3);
			d.setBrightnessOverride(light(level, middle));
		});
	}

	/** Inside of the ground it is dark, so it takes the light from the brightest side. */
	private static net.minecraft.util.Brightness light(ServerLevel level, Vec3 at) {
		net.minecraft.core.BlockPos pos = net.minecraft.core.BlockPos.containing(at);
		int block = level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos), sky = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos);
		for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) for (int far = 1; far <= 2; far++) {
			block = Math.max(block, level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos.relative(d, far)));
			sky = Math.max(sky, level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos.relative(d, far)));
		}
		return new net.minecraft.util.Brightness(Math.max(block, 3), sky);
	}

	/** Takes the light of where it is going, not of where it comes from. */
	void lit(ServerLevel level, Vec3 there) {
		if (!gone()) display.setBrightnessOverride(light(level, there));
	}

	private Transformation shape() {
		Vector3f corner = new Vector3f(-0.5F * size).rotate(turn);
		return new Transformation(corner, new Quaternionf(turn), new Vector3f(size), new Quaternionf());
	}

	/** To this place within the given ticks, turned by this much on the way. */
	void to(Vec3 middle, float x, float y, float z, int ticks) {
		at = middle;
		if (gone()) return;
		display.setPosRotInterpolationDuration(ticks);
		display.setPos(middle);
		if (x == 0 && y == 0 && z == 0) return;
		turn.rotateLocalX(x).rotateLocalY(y).rotateLocalZ(z).normalize();
		reshape(ticks);
	}

	void reshape(int ticks) {
		if (gone()) return;
		display.setTransformationInterpolationDuration(ticks);
		display.setTransformationInterpolationDelay(0);
		display.setTransformation(shape());
	}

	/** Straight again, like a block in the world. */
	void straight(int ticks) {
		turn.identity();
		reshape(ticks);
	}

	/** One tick of flying with weight. */
	void fly(double gravity, double drag, float spin) {
		motion = motion.scale(drag).add(0, -gravity, 0);
		to(at.add(motion), spin, spin * 0.6F, 0, 2);
	}

	boolean gone() {
		return display == null || display.isRemoved();
	}

	void remove() {
		if (!gone()) display.discard();
	}
}
