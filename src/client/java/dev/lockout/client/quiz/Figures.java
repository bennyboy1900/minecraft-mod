package dev.lockout.client.quiz;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.Lockout;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/**
 * People made of nothing but a picture: host, audience and computer candidates. They are no entities, so hundreds of them
 * cost next to nothing, and all with the same skin go to the graphics card together.
 */
final class Figures {
	static final int GUESTS = 24;
	static final Identifier HOST = Lockout.id("textures/quiz/rainer.png");
	private static final Identifier[] SKINS = new Identifier[GUESTS];
	private static final float P = 1 / 16F;

	static {
		for (int i = 0; i < GUESTS; i++) SKINS[i] = Lockout.id("textures/quiz/guest_" + i + ".png");
	}

	/** Turns of the joints in radians. Arms and legs swing around x (positive to the back), arms also away from the body. The right one reaches across the chest as well. */
	static final class Posture {
		Vec3 at = Vec3.ZERO;
		float yaw, headYaw, headPitch, bodyPitch, lean, size = 1;
		float rightArm, rightOut, rightIn, rightTurn, leftArm, leftOut, leftTurn, rightLeg, leftLeg;
		/** 0 is far away: the second layer of the skin is left out. */
		boolean detailed = true;
		int light;

		Posture reset(Vec3 at, float yaw, int light) {
			this.at = at;
			this.yaw = yaw;
			this.light = light;
			headYaw = headPitch = bodyPitch = lean = rightArm = rightOut = rightIn = rightTurn = leftArm = leftOut = leftTurn = rightLeg = leftLeg = 0;
			size = 1;
			detailed = true;
			return this;
		}
	}

	private Figures() {
	}

	static Identifier guest(int number) {
		return SKINS[Math.floorMod(number, GUESTS)];
	}

	/** Everybody with this skin in one go. The camera has to be taken off the places already. */
	static void draw(PoseStack pose, SubmitNodeCollector out, Identifier skin, Vec3 camera, List<Posture> people) {
		if (people.isEmpty()) return;
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(skin), (p, buffer) -> {
			Writer w = new Writer(p, buffer);
			for (Posture one : people) w.person(one, camera);
		});
	}

	private static final class Writer {
		private final PoseStack.Pose base;
		private final VertexConsumer buffer;
		private final Matrix4f body = new Matrix4f(), part = new Matrix4f();
		private final Vector3f point = new Vector3f(), normal = new Vector3f();
		private int light;

		private Writer(PoseStack.Pose base, VertexConsumer buffer) {
			this.base = base;
			this.buffer = buffer;
		}

		private void person(Posture o, Vec3 camera) {
			light = o.light;
			float s = 0.9375F * o.size;
			body.translation((float) (o.at.x - camera.x), (float) (o.at.y - camera.y), (float) (o.at.z - camera.z)).rotateY((float) Math.toRadians(-o.yaw)).scale(s);
			body.rotateZ(o.lean);
			// Legs hang from the hips, everything else leans with the body. x runs to the left hand.
			part.set(body).translate(-2 * P, 12 * P, 0).rotateX(o.rightLeg);
			limb(-2, -12, -2, 4, 12, 4, 0, 16, 0, 32, o.detailed);
			part.set(body).translate(2 * P, 12 * P, 0).rotateX(o.leftLeg);
			limb(-2, -12, -2, 4, 12, 4, 16, 48, 0, 48, o.detailed);
			body.translate(0, 12 * P, 0).rotateX(o.bodyPitch);
			part.set(body);
			limb(-4, 0, -2, 8, 12, 4, 16, 16, 16, 32, o.detailed);
			part.set(body).translate(-5 * P, 10 * P, 0).rotateZ(-o.rightOut).rotateY(o.rightIn).rotateX(o.rightArm).rotateY(o.rightTurn);
			limb(-3, -10, -2, 4, 12, 4, 40, 16, 40, 32, o.detailed);
			part.set(body).translate(5 * P, 10 * P, 0).rotateZ(o.leftOut).rotateX(o.leftArm).rotateY(o.leftTurn);
			limb(-1, -10, -2, 4, 12, 4, 32, 48, 48, 48, o.detailed);
			part.set(body).translate(0, 12 * P, 0).rotateY(o.headYaw).rotateX(o.headPitch - o.bodyPitch);
			limb(-4, 0, -4, 8, 8, 8, 0, 0, 32, 0, true);
		}

		private void limb(int x, int y, int z, int w, int h, int d, int u, int v, int u2, int v2, boolean over) {
			box(x, y, z, w, h, d, u, v, 0);
			if (over) box(x, y, z, w, h, d, u2, v2, w == 8 && h == 8 ? 0.5F : 0.27F);
		}

		/** The usual layout of a skin: right side, front, left side, back in one row, top and bottom above it. The front looks to +z. */
		private void box(float x, float y, float z, int w, int h, int d, int u, int v, float grow) {
			float x0 = (x - grow) * P, x1 = (x + w + grow) * P, y0 = (y - grow) * P, y1 = (y + h + grow) * P, z0 = (z - grow) * P, z1 = (z + d + grow) * P;
			// front, seen from +z: the right hand (-x) is on the left of the picture
			face(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, u + d, v + d, w, h);
			face(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, u + d + w + d, v + d, w, h);
			face(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, u, v + d, d, h);
			face(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, u + d + w, v + d, d, h);
			face(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, u + d, v, w, d);
			face(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, u + d + w, v, w, d);
		}

		/** Corners: lower left, lower right, upper right, upper left of the picture. */
		private void face(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, float nx, float ny, float nz, float u, float v, float w, float h) {
			part.transformDirection(nx, ny, nz, normal).normalize();
			corner(ax, ay, az, u, v + h);
			corner(bx, by, bz, u + w, v + h);
			corner(cx, cy, cz, u + w, v);
			corner(dx, dy, dz, u, v);
		}

		private void corner(float x, float y, float z, float u, float v) {
			part.transformPosition(x, y, z, point);
			buffer.addVertex(base, point.x, point.y, point.z).setColor(-1).setUv(u / 64, v / 64).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(base, normal.x, normal.y, normal.z);
		}
	}
}
