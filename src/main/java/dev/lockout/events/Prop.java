package dev.lockout.events;

import com.mojang.math.Transformation;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** An item that flies around for the show. Nobody can pick it up. */
final class Prop {
	private final Display.ItemDisplay display;
	private final ServerLevel level;
	private final Item item;
	Vec3 at;

	Prop(Run run, ServerLevel level, Vec3 at, Item item, float size) {
		this.level = level;
		this.item = item;
		this.at = at;
		display = run.spawn(EntityTypes.ITEM_DISPLAY, level, at, d -> {
			d.setYRot(0);
			d.setItemStack(new ItemStack(item));
			d.setTransformation(shape(new Quaternionf(), size));
			d.setPosRotInterpolationDuration(1);
			d.setTransformationInterpolationDuration(1);
			d.setBrightnessOverride(Brightness.FULL_BRIGHT);
			d.setViewRange(3);
		});
	}

	private static Transformation shape(Quaternionf turn, float size) {
		return new Transformation(new Vector3f(), turn, new Vector3f(size), new Quaternionf());
	}

	/** To this place within a tick. */
	void to(Vec3 at, Quaternionf turn, float size) {
		this.at = at;
		if (gone()) return;
		display.setPos(at);
		display.setTransformationInterpolationDelay(0);
		display.setTransformation(shape(turn, size));
	}

	boolean gone() {
		return display == null || display.isRemoved();
	}

	void remove() {
		if (!gone()) display.discard();
	}

	/** Falls into crumbs. */
	void burst(int count, double speed) {
		if (gone()) return;
		crumbs(level, item, at, count, speed);
		remove();
	}

	static void crumbs(ServerLevel level, Item item, Vec3 at, int count, double speed) {
		level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, item), at.x, at.y, at.z, count, 0.15, 0.15, 0.15, speed);
	}
}
