package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.render.Glow;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.phys.Vec3;

/** Small lights inside a pose that is already in place. */
public final class Glows {
	private Glows() {
	}

	/** Three crossed squares of light, bright in the middle. */
	public static void dot(PoseStack pose, SubmitNodeCollector out, Vec3 at, float size, int color) {
		if (size <= 0) return;
		out.order(30).submitCustomGeometry(pose, Glow.TYPE, (p, v) -> {
			Vec3[] axes = {new Vec3(size, 0, 0), new Vec3(0, size, 0), new Vec3(0, 0, size)};
			for (int i = 0; i < 3; i++) {
				Vec3 a = axes[i], b = axes[(i + 1) % 3];
				for (Vec3 c : new Vec3[]{at.add(a), at.add(b), at.subtract(a), at.subtract(b)}) v.addVertex(p, (float) c.x, (float) c.y, (float) c.z).setColor(color);
			}
		});
	}
}
