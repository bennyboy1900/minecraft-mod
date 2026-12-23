package dev.lockout.client.quiz;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.Lockout;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.function.Consumer;

/** Plain coloured bodies for the furniture of the studio: boxes, tapered columns, domes. Everything of one call goes out in one piece. */
final class Mesh {
	static final int GLOW = LightCoordsUtil.FULL_BRIGHT;
	private static final RenderType SOLID = RenderTypes.entitySolid(Lockout.id("textures/quiz/white.png"));

	private final PoseStack.Pose base;
	private final VertexConsumer buffer;
	private final Matrix4f at = new Matrix4f();
	private final Vector3f point = new Vector3f(), normal = new Vector3f();
	/** Light of everything that does not glow by itself. */
	int light;

	private Mesh(PoseStack.Pose base, VertexConsumer buffer, int light) {
		this.base = base;
		this.buffer = buffer;
		this.light = light;
	}

	/** Coordinates inside are blocks, seen from the given place and turned by yaw: z points to where it looks, x to its left. */
	static void draw(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 place, float yaw, int light, Consumer<Mesh> shape) {
		pose.pushPose();
		pose.translate(place.x - camera.x, place.y - camera.y, place.z - camera.z);
		pose.rotate(com.mojang.math.Axis.YP.rotationDegrees(-yaw));
		out.submitCustomGeometry(pose, SOLID, (p, buffer) -> shape.accept(new Mesh(p, buffer, light)));
		pose.popPose();
	}

	/** Where the next bodies go, relative to the place. */
	Matrix4f at() {
		return at.identity();
	}

	private void corner(float x, float y, float z, float nx, float ny, float nz, int color, int light) {
		at.transformPosition(x, y, z, point);
		at.transformDirection(nx, ny, nz, normal).normalize();
		buffer.addVertex(base, point.x, point.y, point.z).setColor(color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(base, normal.x, normal.y, normal.z);
	}

	void box(float x0, float y0, float z0, float x1, float y1, float z1, int color) {
		box(x0, y0, z0, x1, y1, z1, color, light);
	}

	/** Box whose upper side may be smaller than the lower one. */
	void box(float x0, float y0, float z0, float x1, float y1, float z1, int color, int light) {
		side(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, color, light);
		side(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, color, light);
		side(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, color, light);
		side(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, color, light);
		side(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, color, light);
		side(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, color, light);
	}

	/** Corners against the clock, seen from outside. */
	void side(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, float nx, float ny, float nz, int color, int light) {
		corner(ax, ay, az, nx, ny, nz, color, light);
		corner(bx, by, bz, nx, ny, nz, color, light);
		corner(cx, cy, cz, nx, ny, nz, color, light);
		corner(dx, dy, dz, nx, ny, nz, color, light);
	}

	/** Column around the vertical axis through x and z, with a lid. */
	void column(float x, float z, float y0, float y1, float r0, float r1, int parts, int color, int light) {
		for (int i = 0; i < parts; i++) {
			float a = Mth.TWO_PI * i / parts, b = Mth.TWO_PI * (i + 1) / parts, m = (a + b) / 2;
			float sa = Mth.sin(a), ca = Mth.cos(a), sb = Mth.sin(b), cb = Mth.cos(b);
			side(x + sa * r0, y0, z + ca * r0, x + sb * r0, y0, z + cb * r0, x + sb * r1, y1, z + cb * r1, x + sa * r1, y1, z + ca * r1, Mth.sin(m), (r0 - r1) / Math.max(0.01F, y1 - y0), Mth.cos(m), color, light);
			if (r1 > 0) side(x, y1, z, x + sa * r1, y1, z + ca * r1, x + sb * r1, y1, z + cb * r1, x, y1, z, 0, 1, 0, color, light);
		}
	}

	/** Flat ring, seen from above. */
	void ring(float x, float z, float y, float inner, float outer, int parts, int color, int light) {
		for (int i = 0; i < parts; i++) {
			float a = Mth.TWO_PI * i / parts, b = Mth.TWO_PI * (i + 1) / parts;
			side(x + Mth.sin(a) * inner, y, z + Mth.cos(a) * inner, x + Mth.sin(a) * outer, y, z + Mth.cos(a) * outer, x + Mth.sin(b) * outer, y, z + Mth.cos(b) * outer,
					x + Mth.sin(b) * inner, y, z + Mth.cos(b) * inner, 0, 1, 0, color, light);
		}
	}

	/** Upper half of a ball, pressed flat by the height. */
	void dome(float x, float z, float y, float radius, float height, int parts, int rows, int color, int light) {
		for (int j = 0; j < rows; j++) {
			float v0 = Mth.HALF_PI * j / rows, v1 = Mth.HALF_PI * (j + 1) / rows;
			float r0 = Mth.cos(v0) * radius, r1 = Mth.cos(v1) * radius, y0 = y + Mth.sin(v0) * height, y1 = y + Mth.sin(v1) * height, up = Mth.sin((v0 + v1) / 2) * radius / height, flat = Mth.cos((v0 + v1) / 2);
			for (int i = 0; i < parts; i++) {
				float a = Mth.TWO_PI * i / parts, b = Mth.TWO_PI * (i + 1) / parts, m = (a + b) / 2;
				side(x + Mth.sin(a) * r0, y0, z + Mth.cos(a) * r0, x + Mth.sin(b) * r0, y0, z + Mth.cos(b) * r0, x + Mth.sin(b) * r1, y1, z + Mth.cos(b) * r1, x + Mth.sin(a) * r1, y1, z + Mth.cos(a) * r1,
						Mth.sin(m) * flat, up, Mth.cos(m) * flat, color, light);
			}
		}
	}
}
