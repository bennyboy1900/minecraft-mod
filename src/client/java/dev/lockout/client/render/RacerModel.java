package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.Lockout;
import dev.lockout.events.Racer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;

/** The surface of a sports car as tools/make_racers.py has written it, and where everything on it is. x is left, y is up, z is ahead, in blocks from the road. */
public final class RacerModel {
	/** In the order of the file. */
	public enum Part {
		BODY, GLASS, FRONT, REAR, CALIPER_FRONT, CALIPER_REAR, STEER
	}

	public static final int HEAD = 1, TAIL = 2;

	/** Eight numbers per corner: place, normal, texture. */
	private record Mesh(float[] at, float[] shine, byte[] lit) {
	}

	/** Out of the json next to it. */
	public record Plan(float[] axles, float[] radius, float[] track, float[] seat, float[] wheel, float[][] pipes, float[][] lamps, float[] size) {
	}

	private static final Map<Racer.Car, RacerModel> ALL = new EnumMap<>(Racer.Car.class);
	/** Where the sun of the reflections stands. */
	private static final Vector3f SUN = new Vector3f(0.5F, 0.8F, 0.35F).normalize();

	private final Mesh[] meshes = new Mesh[Part.values().length];
	public final Plan plan;

	private RacerModel(String id) throws IOException {
		var resources = Minecraft.getInstance().getResourceManager();
		try (var reader = resources.openAsReader(Lockout.id("racers/" + id + ".json"))) {
			plan = new com.google.gson.Gson().fromJson(reader, Plan.class);
		}
		try (var in = new DataInputStream(new java.io.BufferedInputStream(resources.open(Lockout.id("racers/" + id + ".bin"))))) {
			int parts = in.readInt();
			for (int p = 0; p < parts; p++) {
				int n = in.readInt();
				float[] at = new float[n * 32], shine = new float[n];
				byte[] lit = new byte[n];
				for (int i = 0; i < n; i++) {
					shine[i] = in.readUnsignedByte() / 255F;
					lit[i] = in.readByte();
					for (int k = 0; k < 4; k++) {
						int o = i * 32 + k * 8;
						for (int j = 0; j < 3; j++) at[o + j] = in.readFloat();
						for (int j = 3; j < 6; j++) at[o + j] = in.readShort() / 32767F;
						at[o + 6] = in.readFloat();
						at[o + 7] = in.readFloat();
					}
				}
				meshes[p] = new Mesh(at, shine, lit);
			}
		}
	}

	public static RacerModel of(Racer.Car car) {
		return ALL.computeIfAbsent(car, c -> {
			try {
				return new RacerModel(c.id);
			} catch (IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
		});
	}

	public static Identifier paint(Racer.Car car, int colour) {
		return Lockout.id("textures/entity/racer/" + car.id + "_" + colour + ".png");
	}

	public static Identifier glow(Racer.Car car) {
		return Lockout.id("textures/entity/racer/" + car.id + "_glow.png");
	}

	/** Dents: the same place always gives way by the same amount, the front most of all. */
	private static void bend(Vector3f p, float hurt) {
		float deep = 0.075F * hurt;
		float a = Mth.sin(p.z * 5.3F + p.y * 3.1F), b = Mth.sin(p.x * 6.1F + p.z * 7.7F), c = Mth.sin(p.y * 8.3F + p.x * 4.7F);
		p.x += deep * a * b;
		p.y += deep * b * c * 0.8F;
		if (p.z > 1.5F) {
			float in = (p.z - 1.5F) * hurt;
			p.y += in * 0.16F * a;
			p.z -= in * (0.26F + 0.1F * b);
		}
	}

	/** @param hurt 0 for a new car @param soot 1 for burnt out */
	public void draw(Part part, PoseStack.Pose pose, VertexConsumer out, int light, float hurt, float soot) {
		Mesh mesh = meshes[part.ordinal()];
		float[] at = mesh.at;
		int grey = Math.round(255 * (1 - 0.3F * hurt) * (1 - 0.85F * soot)), colour = 0xFF000000 | grey << 16 | grey << 8 | grey;
		boolean bent = hurt > 0.08F && (part == Part.BODY || part == Part.GLASS);
		Vector3f p = new Vector3f();
		for (int o = 0; o < at.length; o += 8) {
			p.set(at[o], at[o + 1], at[o + 2]);
			if (bent) bend(p, hurt);
			out.addVertex(pose, p.x, p.y, p.z).setColor(colour).setUv(at[o + 6], at[o + 7]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, at[o + 3], at[o + 4], at[o + 5]);
		}
	}

	/**
	 * The same for the shader that mirrors, see core/racer. Bytes are too coarse for the normals: one could see steps in the
	 * reflections. So what gets lost goes into the colour.
	 */
	public void polished(Part part, PoseStack.Pose pose, VertexConsumer out, int light, float hurt, float soot) {
		Mesh mesh = meshes[part.ordinal()];
		float[] at = mesh.at;
		int clean = Math.round(255 * (1 - 0.3F * hurt) * (1 - 0.95F * soot)) << 24;
		boolean bent = hurt > 0.08F && (part == Part.BODY || part == Part.GLASS), wheel = part == Part.FRONT || part == Part.REAR;
		Vector3f p = new Vector3f(), n = new Vector3f();
		for (int o = 0; o < at.length; o += 8) {
			int shine = Math.round(mesh.shine[o >> 5] * 255), kind = shine == MIRROR ? 2 : wheel && shine >= 200 ? 1 : 0;
			p.set(at[o], at[o + 1], at[o + 2]);
			if (bent) bend(p, hurt);
			pose.transformNormal(at[o + 3], at[o + 4], at[o + 5], n);
			// Dents make the reflections wobble.
			if (bent) n.add(Mth.sin(p.z * 23 + p.y * 9) * 0.16F * hurt, Mth.sin(p.x * 19 + p.z * 17) * 0.16F * hurt, Mth.sin(p.y * 21 + p.x * 13) * 0.16F * hurt).normalize();
			int x = (int) (n.x * 127), y = (int) (n.y * 127), z = (int) (n.z * 127);
			out.addVertex(pose, p.x, p.y, p.z).setColor(clean | rest(n.x, x) << 16 | rest(n.y, y) << 8 | rest(n.z, z)).setUv(at[o + 6], at[o + 7]).setUv1(kind == 0 ? shine : 255, kind).setLight(light).setNormal(whole(x), whole(y), whole(z));
		}
	}

	private static final int MIRROR = 201;

	private static float whole(int part) {
		return (part + 0.25F * Integer.signum(part)) / 127F;
	}

	/** A sixtieth is the whole range, that is a bit more than one step. */
	private static int rest(float value, int part) {
		return Math.clamp(128 + Math.round((value - part / 127F) * 60 * 255), 0, 255);
	}

	/** The lamps once more, a finger in front of themselves, and as bright as day. */
	public void lamps(int kind, PoseStack.Pose pose, VertexConsumer out, int colour, float hurt) {
		Mesh mesh = meshes[0];
		float[] at = mesh.at;
		Vector3f p = new Vector3f();
		for (int i = 0; i < mesh.lit.length; i++) {
			if (mesh.lit[i] != kind) continue;
			for (int k = 0; k < 4; k++) {
				int o = i * 32 + k * 8;
				p.set(at[o], at[o + 1], at[o + 2]);
				if (hurt > 0.08F) bend(p, hurt);
				out.addVertex(pose, p.x + at[o + 3] * 0.006F, p.y + at[o + 4] * 0.006F, p.z + at[o + 5] * 0.006F).setColor(colour).setUv(at[o + 6], at[o + 7]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(net.minecraft.util.LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
			}
		}
	}

	/**
	 * What the polished parts mirror: the sky, the horizon and the sun. A second thin layer over the paint.
	 *
	 * @param world turns the car into the world, with the camera at 0
	 */
	public void shine(Part part, PoseStack.Pose pose, VertexConsumer out, Matrix4f world, int light, float day, float hurt) {
		Mesh mesh = meshes[part.ordinal()];
		float[] at = mesh.at;
		Vector3f p = new Vector3f(), n = new Vector3f(), v = new Vector3f();
		int[] colours = new int[4];
		for (int i = 0; i < mesh.shine.length; i++) {
			if (mesh.shine[i] < 0.2F) continue;
			boolean any = false;
			for (int k = 0; k < 4; k++) {
				int o = i * 32 + k * 8;
				world.transformPosition(p.set(at[o], at[o + 1], at[o + 2]));
				world.transformDirection(n.set(at[o + 3], at[o + 4], at[o + 5]));
				v.set(p).normalize();
				float facing = v.dot(n);
				// Out of sight.
				if (facing > 0.15F) {
					colours[k] = 0;
					continue;
				}
				float edge = 1 - Math.max(0, -facing);
				edge *= edge;
				edge *= edge;
				v.sub(n.mul(2 * facing));
				float sky = Math.clamp((v.y + 0.05F) / 0.17F, 0, 1), up = Math.clamp(v.y, 0, 1);
				float sun = Math.max(0, v.dot(SUN));
				sun *= sun;
				sun *= sun;
				sun *= sun;
				sun *= sun;
				sun = sun * sun * 0.85F * day;
				float strong = Math.min(0.92F, (0.07F + 0.62F * edge) * (0.45F + 0.55F * sky) + sun) * mesh.shine[i] * (1 - 0.6F * hurt);
				float white = strong <= 0.001F ? 0 : Math.min(1, sun / strong);
				int r = tone(Mth.lerp(sky, 70, Mth.lerp(up, 225, 120)), white), g = tone(Mth.lerp(sky, 66, Mth.lerp(up, 238, 170)), white), b = tone(Mth.lerp(sky, 55, 250), white);
				colours[k] = Math.round(strong * 255) << 24 | r << 16 | g << 8 | b;
				any |= strong > 0.03F;
			}
			if (!any) continue;
			for (int k = 0; k < 4; k++) {
				int o = i * 32 + k * 8;
				p.set(at[o], at[o + 1], at[o + 2]);
				if (hurt > 0.08F && part != Part.FRONT && part != Part.REAR) bend(p, hurt);
				out.addVertex(pose, p.x + at[o + 3] * 0.002F, p.y + at[o + 4] * 0.002F, p.z + at[o + 5] * 0.002F).setColor(colours[k]).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
			}
		}
	}

	private static int tone(float base, float white) {
		return Math.round(Mth.lerp(white, base, 255));
	}
}
