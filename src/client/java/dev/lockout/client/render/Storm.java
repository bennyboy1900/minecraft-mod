package dev.lockout.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.lockout.Lockout;
import dev.lockout.client.Style;
import dev.lockout.events.Twister;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The smoke of the tornado and the clouds above it. The tornado is no surface but a volume: it is cut into slices that face
 * the camera, and the shader core/tornado walks through the smoke between one slice and the next. So blocks and creatures
 * can be in the middle of it. Shader packs and improved transparency know nothing of that and get walls of painted smoke instead.
 */
public final class Storm {
	private static final java.lang.reflect.Method SHADERS = iris();

	/** Shader packs of Iris replace all shaders and know nothing of those of this mod. */
	private static java.lang.reflect.Method iris() {
		if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("iris")) return null;
		try {
			return Class.forName("net.irisshaders.iris.api.v0.IrisApi").getMethod("isShaderPackInUse");
		} catch (ReflectiveOperationException e) {
			return null;
		}
	}

	private static boolean shaderPack() {
		if (SHADERS == null) return false;
		try {
			return (boolean) SHADERS.invoke(SHADERS.getDeclaringClass().getMethod("getInstance").invoke(null));
		} catch (ReflectiveOperationException e) {
			return true;
		}
	}

	private static final Identifier NOISE = Lockout.id("textures/event/storm_noise.png"), SMOKE = Lockout.id("textures/event/storm_smoke.png");
	private static final int SLICES = 14, RINGS = 26, PARTS = 32;
	private static final RenderPipeline FUNNEL = pipeline("tornado"), CLOUDS = pipeline("storm_clouds");
	private static final RenderType FUNNEL_TYPE = type(FUNNEL), CLOUDS_TYPE = type(CLOUDS);

	/**
	 * @param foot  where it touches the ground
	 * @param time  in ticks, the same as on the server
	 * @param grow  0 nothing, 1 all the way down to the ground
	 * @param gloom 0 for fair weather, 1 for a sky full of clouds
	 * @param flash 1 in the moment of a lightning
	 * @param light how bright the day is
	 * @param dust  colour of the ground
	 */
	public record Look(Vec3 foot, double time, float grow, float gloom, float flash, float light, int dust) {
	}

	private Storm() {
	}

	private static RenderPipeline pipeline(String name) {
		return RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
				.withLocation(Lockout.id("pipeline/" + name))
				.withVertexShader(Lockout.id("core/tornado"))
				.withFragmentShader(Lockout.id("core/" + name))
				.withVertexBinding(0, DefaultVertexFormat.ENTITY)
				.withPrimitiveTopology(PrimitiveTopology.QUADS)
				.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
				.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
				.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
				.withCull(false)
				.build();
	}

	private static RenderType type(RenderPipeline pipeline) {
		return RenderType.create("lockout_storm", RenderSetup.nonOitBuilder(pipeline).withTexture("Sampler0", NOISE, () -> RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR)).createRenderSetup());
	}

	/**
	 * With improved transparency everything see-through is sorted in another way that only the shaders of the game know, and the
	 * game crashes if one can not do it. So this asks what the frame is really drawn with, not what the options say by now.
	 */
	static boolean works() {
		return !shaderPack() && !Minecraft.getInstance().gameRenderer.gameRenderState().optionsRenderState.improvedTransparency;
	}

	public static void draw(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Look look) {
		sky(pose, out, camera, look);
		if (!works()) {
			paintedFunnel(pose, out, camera, look);
			return;
		}
		if (look.grow > 0.01F && look.foot.subtract(camera).horizontalDistance() < 450) out.order(21).submitCustomGeometry(pose, FUNNEL_TYPE, (p, buffer) -> funnel(p, buffer, camera, look));
	}

	/** Only the clouds. They turn around the foot. */
	public static void sky(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Look look) {
		if (look.gloom <= 0.01F) return;
		if (works()) out.order(20).submitCustomGeometry(pose, CLOUDS_TYPE, (p, buffer) -> clouds(p, buffer, camera, look));
		else paintedClouds(pose, out, camera, look);
	}

	// ---- for the shaders

	/** Whatever the shaders have to know travels with every corner. */
	private static void corner(PoseStack.Pose p, VertexConsumer out, double x, double y, double z, float extra, Vec3 camera, Look look, float strength) {
		Vec3 foot = look.foot.subtract(camera);
		int tint = Math.round(Math.clamp(look.light, 0, 1) * 255), flash = Math.round(Math.clamp(look.flash, 0, 1) * 255), much = Math.round(Math.clamp(strength, 0, 1) * 255);
		out.addVertex(p, (float) x, (float) y, (float) z).setColor(255 << 24 | tint << 16 | flash << 8 | much).setUv((float) (look.time / 20), extra)
				.setUv1(near(foot.x), near(foot.y)).setUv2(near(foot.z), 0)
				.setNormal((look.dust >> 16 & 255) / 255F, (look.dust >> 8 & 255) / 255F, (look.dust & 255) / 255F);
	}

	private static int near(double far) {
		return (int) Math.clamp(Math.round(far * 64), -32000, 32000);
	}

	private static void funnel(PoseStack.Pose p, VertexConsumer out, Vec3 camera, Look look) {
		Quaternionf turned = new Quaternionf(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
		Vector3f right = turned.transform(new Vector3f(1, 0, 0)), up = turned.transform(new Vector3f(0, 1, 0)), back = turned.transform(new Vector3f(0, 0, 1));
		Vec3 foot = look.foot.subtract(camera);
		float low = Float.MAX_VALUE, high = -Float.MAX_VALUE, left = low, far = high, bottom = low, top = high;
		for (int i = 0; i <= 8; i++) {
			double y = Twister.HEIGHT * i / 8;
			// Smoke hangs out of the wall, and at the ground there is a cloud of dust.
			double r = i == 0 ? 16 : Twister.radius(y) * 1.7 + 4;
			Vec3 middle = Twister.spine(foot, y, look.time);
			for (int k = 0; k < 8; k++) {
				Vector3f at = new Vector3f((float) (middle.x + ((k & 1) * 2 - 1) * r), (float) (middle.y + ((k >> 2 & 1) * 2 - 1) * 3), (float) (middle.z + ((k >> 1 & 1) * 2 - 1) * r));
				float x = at.dot(right), v = at.dot(up), z = -at.dot(back);
				low = Math.min(low, z);
				high = Math.max(high, z);
				left = Math.min(left, x);
				far = Math.max(far, x);
				bottom = Math.min(bottom, v);
				top = Math.max(top, v);
			}
		}
		if (high < 0.1F) return;
		low = Math.max(0.12F, low);
		// Thin slices close to the eye, thick ones behind.
		double bend = low < 4 ? 2 : 1;
		for (int i = SLICES - 1; i >= 0; i--) {
			float z = low + (high - low) * (float) Math.pow(i / (double) SLICES, bend), next = low + (high - low) * (float) Math.pow((i + 1) / (double) SLICES, bend);
			for (int k = 0; k < 4; k++) {
				float x = k == 0 || k == 3 ? left : far, y = k < 2 ? bottom : top;
				corner(p, out, right.x * x + up.x * y - back.x * z, right.y * x + up.y * y - back.y * z, right.z * x + up.z * y - back.z * z, next / z, camera, look, look.grow);
			}
		}
	}

	private static double ceiling(double far) {
		// The clouds hang down where it comes out of them.
		return Twister.HEIGHT - 3 - 9 * Math.exp(-far * far / 1900);
	}

	private static void clouds(PoseStack.Pose p, VertexConsumer out, Vec3 camera, Look look) {
		Vec3 foot = look.foot.subtract(camera);
		double[] far = {0, 12, 24, 36, 50, 70, 100, 150, 230, 360, 560, 900};
		// Two layers with a gap between them look deep when one walks.
		for (int layer = 1; layer >= 0; layer--) for (int i = far.length - 2; i >= 0; i--) for (int k = 0; k < PARTS; k++) {
			for (int c = 0; c < 4; c++) {
				double r = c == 0 || c == 3 ? far[i] : far[i + 1], a = (k + (c < 2 ? 0 : 1)) * Math.PI * 2 / PARTS;
				corner(p, out, foot.x + Math.sin(a) * r, foot.y + ceiling(r) + layer * 16, foot.z + Math.cos(a) * r, layer, camera, look, look.gloom);
			}
		}
	}

	// ---- for everything else

	private static void vertex(PoseStack.Pose p, VertexConsumer out, Vec3 at, float u, float v, int color) {
		out.addVertex(p, (float) at.x, (float) at.y, (float) at.z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_SKY).setNormal(p, 0, 1, 0);
	}

	private static void paintedFunnel(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Look look) {
		Vec3 foot = look.foot.subtract(camera);
		out.order(21).submitCustomGeometry(pose, RenderTypes.entityTranslucent(SMOKE), (p, buffer) -> {
			double[] wide = {0.7, 0.9, 1.08, 1.35};
			for (int layer = 0; layer < wide.length; layer++) for (int i = 0; i < RINGS; i++) {
				double a = Twister.HEIGHT * i / RINGS, b = Twister.HEIGHT * (i + 1) / RINGS;
				if (a / Twister.HEIGHT < 1 - look.grow) continue;
				Vec3 low = Twister.spine(foot, a, look.time), high = Twister.spine(foot, b, look.time);
				double ra = Twister.radius(a) * wide[layer], rb = Twister.radius(b) * wide[layer], spin = -look.time * (0.11 - layer * 0.02) + layer * 2;
				float strong = look.gloom * (layer == 3 ? 0.4F : 0.9F);
				for (int k = 0; k < PARTS; k++) {
					double one = spin + a * 0.05 + k * Math.PI * 2 / PARTS, two = one + Math.PI * 2 / PARTS, lean = (b - a) * 0.05;
					float shade = 0.5F + 0.5F * Mth.sin((float) ((one + two) / 2 + 0.8));
					int color = Style.alpha(Style.mix(0xFF4A5160, 0xFF98A0AC, shade), strong);
					float u = (float) k / PARTS, v = (float) i / RINGS;
					vertex(p, buffer, low.add(Math.sin(one) * ra, 0, Math.cos(one) * ra), u, v, color);
					vertex(p, buffer, low.add(Math.sin(two) * ra, 0, Math.cos(two) * ra), u + 1F / PARTS, v, color);
					vertex(p, buffer, high.add(Math.sin(two + lean) * rb, 0, Math.cos(two + lean) * rb), u + 1F / PARTS, v + 1F / RINGS, color);
					vertex(p, buffer, high.add(Math.sin(one + lean) * rb, 0, Math.cos(one + lean) * rb), u, v + 1F / RINGS, color);
				}
			}
		});
	}

	private static void paintedClouds(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Look look) {
		Vec3 foot = look.foot.subtract(camera);
		out.order(20).submitCustomGeometry(pose, RenderTypes.entityTranslucent(SMOKE), (p, buffer) -> {
			double[] far = {0, 24, 50, 90, 150, 240, 380};
			for (int layer = 1; layer >= 0; layer--) for (int i = far.length - 2; i >= 0; i--) for (int k = 0; k < PARTS; k++) for (int c = 0; c < 4; c++) {
				double r = c == 0 || c == 3 ? far[i] : far[i + 1], a = (k + (c < 2 ? 0 : 1)) * Math.PI * 2 / PARTS, spin = a - look.time * 0.004 * (2 - layer);
				float strong = look.gloom * (layer == 1 ? 0.95F : 0.7F) * (float) Math.clamp((380 - r) / 330, 0, 1);
				vertex(p, buffer, foot.add(Math.sin(spin) * r, ceiling(r) + layer * 14, Math.cos(spin) * r), 0.5F + (float) (Math.sin(a) * r / 780), 0.5F + (float) (Math.cos(a) * r / 780), Style.alpha(layer == 1 ? 0xFF565B66 : 0xFF737985, strong));
			}
		});
	}
}
