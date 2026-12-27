package dev.lockout.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.lockout.Lockout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;
import java.util.function.Consumer;

/** Soft light whose shape is worked out for every pixel by the shader core/sky_light, so nothing of it has corners. */
public enum SkyLight {
	/** In the order in which the shader counts them. */
	GLOW, HAZE, RAY, FIRE, STREAM, CLOUD, BUBBLE, VAPOUR;

	private final RenderType type = type();

	/** Takes in one face after the other, u runs from the first two corners to the last two, v from the first to the second. */
	public interface Faces {
		void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float v0, float u1, float v1, int ab, int cd);

		/** A flat picture around a point. */
		default void sheet(Vec3 at, Vec3 right, Vec3 up, int color) {
			quad(at.subtract(right).subtract(up), at.subtract(right).add(up), at.add(right).add(up), at.add(right).subtract(up), -1, -1, 1, 1, color, color);
		}
	}

	/** One point of a ribbon: how wide it is there, how far along, and its colour. */
	public record Knot(Vec3 at, double wide, float along, int color) {
	}

	private RenderType type() {
		String name = name().toLowerCase(java.util.Locale.ROOT);
		var builder = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET, RenderPipelines.GLOBALS_SNIPPET)
				.withLocation(Lockout.id("pipeline/sky_" + name))
				.withVertexShader("core/position_tex_color")
				.withFragmentShader(Lockout.id("core/sky_light"))
				.withShaderDefine("KIND", ordinal())
				.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
				.withPrimitiveTopology(PrimitiveTopology.QUADS)
				.withCull(false)
				.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
				.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA));
		boolean cloud = ordinal() == 5;
		if (cloud) builder.withBindGroupLayout(BindGroupLayouts.SAMPLER0);
		var setup = RenderSetup.nonOitBuilder(builder.build());
		if (cloud) setup.withTexture("Sampler0", Lockout.id("textures/event/sky_clouds.png"), () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
		return RenderType.create("lockout_sky_" + name, setup.createRenderSetup());
	}

	public void draw(PoseStack pose, SubmitNodeCollector out, Vec3 camera, int order, Consumer<Faces> draw) {
		out.order(order).submitCustomGeometry(pose, type, (p, to) -> draw.accept((a, b, c, d, u0, v0, u1, v1, ab, cd) -> {
			to.addVertex(p, (float) (a.x - camera.x), (float) (a.y - camera.y), (float) (a.z - camera.z)).setUv(u0, v0).setColor(ab);
			to.addVertex(p, (float) (b.x - camera.x), (float) (b.y - camera.y), (float) (b.z - camera.z)).setUv(u0, v1).setColor(ab);
			to.addVertex(p, (float) (c.x - camera.x), (float) (c.y - camera.y), (float) (c.z - camera.z)).setUv(u1, v1).setColor(cd);
			to.addVertex(p, (float) (d.x - camera.x), (float) (d.y - camera.y), (float) (d.z - camera.z)).setUv(u1, v0).setColor(cd);
		}));
	}

	/** A strip that turns towards the camera, without gaps at its joints. */
	public static void ribbon(Faces to, Vec3 camera, List<Knot> knots) {
		int n = knots.size();
		if (n < 2) return;
		Vec3 before = null;
		Knot last = null;
		for (int i = 0; i < n; i++) {
			Knot k = knots.get(i);
			Vec3 along = knots.get(Math.min(n - 1, i + 1)).at.subtract(knots.get(Math.max(0, i - 1)).at), side = along.cross(k.at.subtract(camera));
			if (side.lengthSqr() < 1e-9) continue;
			side = side.normalize().scale(k.wide);
			if (last != null) {
				// Where the way passes the camera the side can jump over. Then the strip would be twisted.
				if (side.dot(before) < 0) side = side.scale(-1);
				to.quad(last.at.subtract(before), last.at.add(before), k.at.add(side), k.at.subtract(side), last.along, -1, k.along, 1, last.color, k.color);
			}
			before = side;
			last = k;
		}
	}

	/** Direction on the screen. */
	public static Vec3 screen(double x, double y) {
		Vector3f v = new Vector3f((float) x, (float) y, 0).rotate(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
		return new Vec3(v.x, v.y, v.z);
	}
}
