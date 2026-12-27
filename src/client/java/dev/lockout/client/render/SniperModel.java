package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Lockout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import org.joml.Vector3f;

import java.io.DataInputStream;
import java.io.IOException;

/** The faces of the rifle as tools/make_sniper.py has written them. x is left, y is up, z is where it shoots, in pixels from the grip. */
public final class SniperModel {
	/** In the order of the file. */
	public enum Part {
		BODY, BOLT, MAGAZINE, ROUND, CASING, GLASS
	}

	/** Twelve numbers per face for its corners, three for its normal. */
	private record Mesh(int[] colours, float[] at, float[] normals) {
	}

	private static Mesh[] meshes;

	private SniperModel() {
	}

	private static Mesh[] load() {
		if (meshes != null) return meshes;
		try (var in = new DataInputStream(new java.io.BufferedInputStream(Minecraft.getInstance().getResourceManager().open(Lockout.id("guns/sniper.bin"))))) {
			Mesh[] all = new Mesh[in.readInt()];
			for (int m = 0; m < all.length; m++) {
				int n = in.readInt();
				Mesh mesh = all[m] = new Mesh(new int[n], new float[n * 12], new float[n * 3]);
				for (int i = 0; i < n; i++) {
					mesh.colours[i] = in.readInt();
					Vector3f[] c = new Vector3f[4];
					for (int k = 0; k < 4; k++) {
						c[k] = new Vector3f(in.readFloat(), in.readFloat(), in.readFloat());
						for (int j = 0; j < 3; j++) mesh.at[i * 12 + k * 3 + j] = c[k].get(j) / 16;
					}
					Vector3f normal = c[2].sub(c[0]).cross(c[3].sub(c[1])).normalize();
					for (int j = 0; j < 3; j++) mesh.normals[i * 3 + j] = normal.get(j);
				}
			}
			return meshes = all;
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	/** In blocks, with the grip at the origin of the pose. */
	public static void draw(Part part, PoseStack pose, SubmitNodeCollector out, int light) {
		Mesh mesh = load()[part.ordinal()];
		int bright = part == Part.GLASS ? LightCoordsUtil.FULL_BRIGHT : light;
		out.submitCustomGeometry(pose, World3D.solid(), (p, b) -> {
			for (int i = 0; i < mesh.colours.length; i++) for (int k = 0; k < 4; k++) {
				int o = i * 12 + k * 3;
				b.addVertex(p, mesh.at[o], mesh.at[o + 1], mesh.at[o + 2]).setColor(mesh.colours[i]).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(bright)
						.setNormal(p, mesh.normals[i * 3], mesh.normals[i * 3 + 1], mesh.normals[i * 3 + 2]);
			}
		});
	}

	/** All of it, for a slot, a hand or the ground. */
	public static void whole(PoseStack pose, SubmitNodeCollector out, int light) {
		for (Part part : new Part[]{Part.BODY, Part.BOLT, Part.MAGAZINE, Part.GLASS}) draw(part, pose, out, light);
	}
}
