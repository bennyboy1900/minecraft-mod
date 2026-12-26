package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A player made of the same boxes and the same skin as always, but with elbows, knees and a waist. Space and directions are those
 * of the models of the game: pixels, y points down, the face looks towards -z, the neck is at 0.
 */
final class HeroBody {
	static final int HEAD = 1, CHEST = 2, ARMS = 4, LEGS = 8, ALL = 15;
	/** How thick the chest, the arms, the forearms and the legs are and how big the head is, for each hero. */
	private static final float[][] BUILD = {{1, 1, 1, 1, 1}, {1.04F, 1.06F, 1.1F, 1.04F, 1}, {1.3F, 1.42F, 1.6F, 1.16F, 0.84F}, {0.97F, 0.96F, 1, 1, 1}, {1.06F, 1.08F, 1.12F, 1.02F, 1},
			{1.1F, 1.12F, 1.08F, 1.04F, 1}, {1, 1.02F, 1.06F, 1, 1.03F}, {1.16F, 1.2F, 1.34F, 1.08F, 1.02F}};
	private static final float[] PLAIN = {1, 1, 1, 1, 1};

	private HeroBody() {
	}

	private static float rad(float degrees) {
		return degrees * Mth.DEG_TO_RAD;
	}

	/** A limb in two pieces. */
	record Limb(Matrix4f upper, float bend, float side) {
		/** The space of the hand or the foot: where the limb ends, with +y along it. */
		Matrix4f end(float joint, float rest) {
			return new Matrix4f(upper).translate(0, joint, 0).rotateX(bend).translate(0, rest, 0);
		}

		/** The space of the elbow or knee, with +y along the lower half. */
		Matrix4f lower(float joint) {
			return new Matrix4f(upper).translate(0, joint, 0).rotateX(bend);
		}
	}

	/** Where every part of a body is. */
	static final class Rig {
		final float[] pose;
		final float[] build;
		final Matrix4f head, chest, waist, hips;
		final Limb right, left, rightLeg, leftLeg;
		/** For the parts of the game itself, so that things in the hand follow: x, y, z in pixels and the three angles. */
		final float[] rightPart, leftPart;

		private Rig(float[] pose, int hero, float yaw, float pitch) {
			this.pose = pose;
			build = hero < 0 ? PLAIN : BUILD[hero];
			Quaternionf turn = new Quaternionf().rotationZYX(rad(pose[HeroPose.TO + 2]), rad(pose[HeroPose.TO + 1]), rad(pose[HeroPose.TO])), third = new Quaternionf().slerp(turn, 0.35F), most = new Quaternionf().slerp(turn, 0.7F);
			Vector3f hip = new Vector3f(0, 12, 0), middle = new Vector3f(hip).sub(third.transform(new Vector3f(0, 5, 0))), neck = new Vector3f(middle).sub(turn.transform(new Vector3f(0, 7, 0)));
			hips = new Matrix4f().translation(hip);
			waist = new Matrix4f().translation(middle).rotate(most);
			chest = new Matrix4f().translation(neck).rotate(turn);
			head = new Matrix4f().translation(neck).rotate(new Quaternionf().rotationZYX(rad(pose[HeroPose.HD + 2]), rad(yaw + pose[HeroPose.HD + 1]), rad(Math.clamp(pitch + pose[HeroPose.HD], -89, 89)))).scale(build[4]);
			rightPart = new float[6];
			leftPart = new float[6];
			right = arm(pose, HeroPose.RA, -1, neck, turn, rightPart);
			left = arm(pose, HeroPose.LA, 1, neck, turn, leftPart);
			rightLeg = leg(pose, HeroPose.RL, -1);
			leftLeg = leg(pose, HeroPose.LL, 1);
		}

		private Limb arm(float[] p, int at, int side, Vector3f neck, Quaternionf turn, float[] part) {
			Vector3f shoulder = new Vector3f(side * (4 * build[0] + build[1]), 2, 0);
			turn.transform(shoulder).add(neck);
			Quaternionf all = new Quaternionf(turn).mul(new Quaternionf().rotationZYX(rad(p[at + 2]), rad(p[at + 1]), rad(p[at])));
			Vector3f angles = all.getEulerAnglesZYX(new Vector3f());
			part[0] = shoulder.x;
			part[1] = shoulder.y;
			part[2] = shoulder.z;
			part[3] = angles.x;
			part[4] = angles.y;
			part[5] = angles.z;
			return new Limb(new Matrix4f().translation(shoulder).rotate(all), -rad(p[at + 3]), side * build[1]);
		}

		private Limb leg(float[] p, int at, int side) {
			return new Limb(new Matrix4f().translation(side * 1.95F * build[3], 12, 0).rotate(new Quaternionf().rotationZYX(rad(p[at + 2]), rad(p[at + 1]), rad(p[at]))), rad(p[at + 3]), 0);
		}

		/** Middle of the palm. */
		Matrix4f hand(boolean other) {
			Limb l = other ? left : right;
			return l.end(4, 5.5F).translate(l.side, 0, 0);
		}

		Matrix4f foot(boolean other) {
			return (other ? leftLeg : rightLeg).end(6, 6);
		}
	}

	/** @param yaw where the head looks compared to the body */
	static Rig rig(float[] pose, int hero, float yaw, float pitch) {
		return new Rig(pose, hero, yaw, pitch);
	}

	/** How many pixels the hips sink so that the lower foot stands on the ground. */
	static float sink(float[] p) {
		float low = Math.max(low(p, HeroPose.RL), low(p, HeroPose.LL));
		return Math.max(-1, 12 - low) * p[HeroPose.PL];
	}

	private static float low(float[] p, int leg) {
		float shin = rad(p[leg] + p[leg + 3]);
		return (6 * Mth.cos(rad(p[leg])) + 6 * Mth.cos(shin) + 1.6F * Math.abs(Mth.sin(shin))) * Mth.cos(rad(p[leg + 2]));
	}

	// ------------------------------------------------------------------ drawing

	/**
	 * Which picture and how. @param slim arms of three pixels @param grow pixels it stands out, so that several skins can lie on top of each other
	 *
	 * @param wobble how much the surface moves, for slime @param both draws the second layer of the skin too
	 */
	record Paint(RenderType type, boolean slim, int light, int overlay, int color, float grow, float wobble, float now, boolean both, int parts) {
	}

	static void draw(PoseStack pose, SubmitNodeCollector out, int order, Rig rig, Paint paint) {
		out.order(order).submitCustomGeometry(pose, paint.type, (p, buffer) -> {
			Pen pen = new Pen(p, buffer, paint);
			for (int layer = 0; layer < (paint.both ? 2 : 1); layer++) {
				float g = paint.grow + (layer == 0 ? 0 : 0.27F);
				boolean over = layer == 1;
				if ((paint.parts & HEAD) != 0) pen.box(rig.head, over ? 32 : 0, 0, 4, 4, 8, over ? g + 0.23F : g, -8);
				if ((paint.parts & CHEST) != 0) pen.chest(rig, over ? 32 : 16, g);
				if ((paint.parts & ARMS) != 0) {
					pen.limb(rig.right, 40, over ? 32 : 16, rig.build[1], rig.build[2], g, -2, 4, paint.slim ? 3 : 4, 1);
					pen.limb(rig.left, over ? 48 : 32, 48, rig.build[1], rig.build[2], g, -2, 4, paint.slim ? 3 : 4, -1);
				}
				if ((paint.parts & LEGS) != 0) {
					pen.limb(rig.rightLeg, 0, over ? 32 : 16, rig.build[3], rig.build[3], g, 0, 6, 4, 0);
					pen.limb(rig.leftLeg, over ? 0 : 16, 48, rig.build[3], rig.build[3], g, 0, 6, 4, 0);
				}
			}
		});
	}

	/** Boxes with the usual places on the skin, bent where they have to. */
	private static final class Pen {
		private final PoseStack.Pose p;
		private final VertexConsumer buffer;
		private final Paint paint;

		Pen(PoseStack.Pose p, VertexConsumer buffer, Paint paint) {
			this.p = p;
			this.buffer = buffer;
			this.paint = paint;
		}

		/** Four corners: right front, left front, left back, right back. */
		private Vector3f[] ring(Matrix4f at, float y, float x0, float x1, float z, float tilt) {
			Vector3f[] r = {new Vector3f(x0, y, -z), new Vector3f(x1, y, -z), new Vector3f(x1, y, z), new Vector3f(x0, y, z)};
			for (Vector3f v : r) {
				if (tilt != 0) {
					// The cut through the joint lies halfway between both pieces.
					float stretch = Math.min(1.55F, 1 / Math.max(0.2F, Mth.cos(tilt)));
					float d = v.z * stretch;
					v.set(v.x, y + d * -Mth.sin(tilt), d * Mth.cos(tilt));
				}
				at.transformPosition(v);
				if (paint.wobble > 0) {
					float w = paint.wobble * Mth.sin(v.x * 0.9F + v.y * 0.7F + v.z * 1.1F + paint.now * 0.33F);
					v.add(w * Mth.sin(v.y * 1.7F + paint.now * 0.21F), w * 0.5F, w * Mth.cos(v.y * 1.3F + paint.now * 0.27F));
				}
			}
			return r;
		}

		void box(Matrix4f at, int u, int v, float hx, float hz, int high, float g, float y0) {
			Vector3f[] top = ring(at, y0 - g, -hx - g, hx + g, hz + g, 0), low = ring(at, y0 + high + g, -hx - g, hx + g, hz + g, 0);
			int w = Math.round(hx * 2), d = Math.round(hz * 2);
			sides(top, low, u, v + d, w, d, 0, high);
			lid(top, u + d, v, w, d, true);
			lid(low, u + d + w, v, w, d, false);
		}

		void chest(Rig rig, int v, float g) {
			float x = 4 * rig.build[0] + g, z = 2 * (0.4F + 0.6F * rig.build[0]) + g, hip = 4 * rig.build[3] + g;
			Vector3f[] top = ring(rig.chest, -g, -x, x, z, 0), middle = ring(rig.waist, 0, -(x + hip) / 2, (x + hip) / 2, (z + 2 + g) / 2, 0), low = ring(rig.hips, g * 0.5F, -hip, hip, 2 * rig.build[3] + g, 0);
			sides(top, middle, 16, v + 4, 8, 4, 0, 7);
			sides(middle, low, 16, v + 4, 8, 4, 7, 12);
			lid(top, 20, v, 8, 4, true);
			lid(low, 28, v, 8, 4, false);
		}

		/** @param inward 1 or -1 for the slim arms, which lose their pixel on the outside */
		void limb(Limb limb, int u, int v, float wide, float below, float g, float from, float joint, int w, int inward) {
			float m = limb.side, r = 2 * wide + g, q = 2 * below + g, x0 = m - r, x1 = m + r, y0 = m - q, y1 = m + q;
			if (w == 3) {
				if (inward > 0) {
					x0 += wide;
					y0 += below;
				} else {
					x1 -= wide;
					y1 -= below;
				}
			}
			float first = joint - from, rest = 12 - first;
			Vector3f[] top = ring(limb.upper, from - g, x0, x1, r, 0), elbow = ring(limb.upper, joint, (x0 + y0) / 2, (x1 + y1) / 2, (r + q) / 2, limb.bend / 2);
			Vector3f[] end = ring(new Matrix4f(limb.upper).translate(0, joint, 0).rotateX(limb.bend), rest + g, y0, y1, q, 0);
			sides(top, elbow, u, v + 4, w, 4, 0, first);
			sides(elbow, end, u, v + 4, w, 4, first, 12);
			lid(top, u + 4, v, w, 4, true);
			lid(end, u + 4 + w, v, w, 4, false);
		}

		/** Right, front, left and back between two rings. */
		private void sides(Vector3f[] a, Vector3f[] b, int u, int v, int w, int d, float from, float to) {
			face(a[3], a[0], b[0], b[3], u, v + from, u + d, v + to);
			face(a[0], a[1], b[1], b[0], u + d, v + from, u + d + w, v + to);
			face(a[1], a[2], b[2], b[1], u + d + w, v + from, u + 2 * d + w, v + to);
			face(a[2], a[3], b[3], b[2], u + 2 * d + w, v + from, u + 2 * d + 2 * w, v + to);
		}

		private void lid(Vector3f[] r, int u, int v, int w, int d, boolean top) {
			if (top) face(r[3], r[2], r[1], r[0], u, v, u + w, v + d);
			else face(r[0], r[1], r[2], r[3], u, v + d, u + w, v);
		}

		/** Top left, top right, bottom right, bottom left as seen from outside. */
		private void face(Vector3f a, Vector3f b, Vector3f c, Vector3f d, float u0, float v0, float u1, float v1) {
			Vector3f n = new Vector3f(d).sub(b).cross(new Vector3f(c).sub(a));
			if (n.lengthSquared() < 1e-9F) n.set(0, -1, 0);
			else n.normalize();
			vertex(a, u0, v0, n);
			vertex(d, u0, v1, n);
			vertex(c, u1, v1, n);
			vertex(b, u1, v0, n);
		}

		private void vertex(Vector3f at, float u, float v, Vector3f n) {
			buffer.addVertex(p, at.x / 16, at.y / 16, at.z / 16).setColor(paint.color).setUv(u / 64, v / 64).setOverlay(paint.overlay).setLight(paint.light).setNormal(p, n.x, n.y, n.z);
		}
	}

	/** A box in plain colour with real light, for everything that is attached to a hero. Pixels in the space of a part. */
	static void plate(PoseStack.Pose p, VertexConsumer buffer, Matrix4f at, float x0, float y0, float z0, float x1, float y1, float z1, int color, int light) {
		Vector3f[] c = new Vector3f[8];
		for (int i = 0; i < 8; i++) c[i] = at.transformPosition(new Vector3f((i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1));
		int[][] faces = {{0, 1, 3, 2}, {5, 4, 6, 7}, {4, 0, 2, 6}, {1, 5, 7, 3}, {4, 5, 1, 0}, {2, 3, 7, 6}};
		for (int[] f : faces) quad(p, buffer, c[f[0]], c[f[1]], c[f[2]], c[f[3]], color, light);
	}

	/** One face in plain colour. */
	static void quad(PoseStack.Pose p, VertexConsumer buffer, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int color, int light) {
		Vector3f n = new Vector3f(d).sub(b).cross(new Vector3f(c).sub(a));
		if (n.lengthSquared() < 1e-9F) n.set(0, -1, 0);
		else n.normalize();
		if (light == net.minecraft.util.LightCoordsUtil.FULL_BRIGHT && (color >> 8 & 255) > 0xB0) {
			// Whatever is white and bright, a web for example, has no dark side.
			for (Vector3f v : new Vector3f[]{a, d, c, b}) buffer.addVertex(p, v.x / 16, v.y / 16, v.z / 16).setColor(color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 1, 0);
			return;
		}
		for (Vector3f v : new Vector3f[]{a, d, c, b}) buffer.addVertex(p, v.x / 16, v.y / 16, v.z / 16).setColor(color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, n.x, n.y, n.z);
	}

	/** A place inside of a part, in blocks and in the space of the whole model. */
	static Vec3 point(Matrix4f part, float x, float y, float z) {
		Vector3f v = part.transformPosition(new Vector3f(x, y, z)).div(16);
		return new Vec3(v.x, v.y, v.z);
	}
}
