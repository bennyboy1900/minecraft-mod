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

/** The faces of a gun as tools/make_cyber.py has written them, one mesh for every part. x is left, y is up, z is where it shoots, in pixels from the grip. */
public final class GunModel {
	private record Mesh(int[] colours, float[] at, float[] normals) {
	}

	private final String name;
	private Mesh[] meshes;

	public GunModel(String name) {
		this.name = name;
	}

	private Mesh[] load() {
		if (meshes != null) return meshes;
		try (var in = new DataInputStream(new java.io.BufferedInputStream(Minecraft.getInstance().getResourceManager().open(Lockout.id("guns/" + name + ".bin"))))) {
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

	public int parts() {
		return load().length;
	}

	/** In blocks, with the grip at the origin of the pose. @param tint multiplied with the colours of the file, white for none */
	public void draw(int part, PoseStack pose, SubmitNodeCollector out, int light, boolean bright, int tint) {
		Mesh mesh = load()[part];
		int glow = bright ? LightCoordsUtil.FULL_BRIGHT : light, tr = tint >> 16 & 255, tg = tint >> 8 & 255, tb = tint & 255;
		out.submitCustomGeometry(pose, World3D.solid(), (p, b) -> {
			for (int i = 0; i < mesh.colours.length; i++) {
				int c = mesh.colours[i];
				if (tint != -1) c = 0xFF000000 | (c >> 16 & 255) * tr / 255 << 16 | (c >> 8 & 255) * tg / 255 << 8 | (c & 255) * tb / 255;
				for (int k = 0; k < 4; k++) {
					int o = i * 12 + k * 3;
					// What glows has no side that lies in the shadow.
					b.addVertex(p, mesh.at[o], mesh.at[o + 1], mesh.at[o + 2]).setColor(c).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(glow)
							.setNormal(p, bright ? 0 : mesh.normals[i * 3], bright ? 1 : mesh.normals[i * 3 + 1], bright ? 0 : mesh.normals[i * 3 + 2]);
				}
			}
		});
	}
}
