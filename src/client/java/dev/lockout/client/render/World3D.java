package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Panel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Free floating things in the world. */
public final class World3D {
	/** Set while the props of the events are drawn: they stand in the world and get its light. Stages and walls light themselves. */
	private static boolean lit;
	private static final java.util.Set<String> SHINING = java.util.Set.of("jack_o_lantern", "sea_lantern", "glowstone", "redstone_block", "shroomlight", "magma_block", "beacon", "lava_bucket", "end_rod", "crying_obsidian", "amethyst_block",
			"ochre_froglight", "verdant_froglight", "pearlescent_froglight", "torch", "lantern", "soul_lantern", "redstone_torch", "blaze_rod", "fire_charge", "nether_star");
	private static final java.util.Map<Long, Integer> LIGHT = new java.util.HashMap<>();
	private static long lightAt;

	private World3D() {
	}

	public static void lit(boolean on) {
		lit = on;
	}

	/** Light of the surroundings. Props often stand half in the ground, so the brightest of the neighbours counts. */
	public static int around(Vec3 at) {
		var level = Minecraft.getInstance().level;
		if (level == null) return LightCoordsUtil.FULL_BRIGHT;
		long time = level.getGameTime() / 4;
		if (time != lightAt || LIGHT.size() > 4000) {
			lightAt = time;
			LIGHT.clear();
		}
		return LIGHT.computeIfAbsent(net.minecraft.core.BlockPos.containing(at).asLong(), key -> {
			var pos = net.minecraft.core.BlockPos.of(key);
			int sky = 0, block = 0;
			for (int i = -1; i < 6; i++) {
				var here = i < 0 ? pos : pos.relative(net.minecraft.core.Direction.from3DDataValue(i));
				sky = Math.max(sky, level.getBrightness(net.minecraft.world.level.LightLayer.SKY, here));
				block = Math.max(block, level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, here));
			}
			return LightCoordsUtil.pack(block, sky);
		});
	}

	private static int light(Vec3 at, boolean shines) {
		return lit && !shines ? around(at) : LightCoordsUtil.FULL_BRIGHT;
	}

	/** A colour as it looks in the light of a place, for faces that do not know about light. */
	public static int tone(Vec3 at, int color) {
		if (!lit) return color;
		var level = Minecraft.getInstance().level;
		int light = around(at), sky = Math.max(0, LightCoordsUtil.sky(light) - level.getSkyDarken()), block = LightCoordsUtil.block(light);
		float k = Math.max(sky, block) / 15F;
		return Style.alpha(Style.mix(Style.mix(0xFF000000, color, 0.16F), color, k * k * 0.4F + k * 0.6F), (color >>> 24) / 255F);
	}

	/** Soft dark spot below something, so that it stands on the ground instead of hanging in front of it. */
	public static void shadow(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, double radius, float strength) {
		if (strength <= 0.01F || radius <= 0 || at.distanceTo(camera) > 90) return;
		tints(pose, out, camera, -1, to -> {
			int parts = 20;
			for (int ring = 0; ring < 3; ring++) {
				double r0 = radius * ring / 3, r1 = radius * (ring + 1) / 3;
				int c0 = Style.alpha(0xFF000000, strength * (1 - ring / 3F) * (1 - ring / 6F)), c1 = Style.alpha(0xFF000000, strength * (1 - (ring + 1) / 3F) * (1 - (ring + 1) / 6F));
				for (int i = 0; i < parts; i++) {
					double a = Math.PI * 2 * i / parts, b = Math.PI * 2 * (i + 1) / parts;
					to.quad(at.add(Math.cos(a) * r0, 0, Math.sin(a) * r0), at.add(Math.cos(b) * r0, 0, Math.sin(b) * r0), at.add(Math.cos(b) * r1, 0, Math.sin(b) * r1), at.add(Math.cos(a) * r1, 0, Math.sin(a) * r1), c0, c1);
				}
			}
		});
	}

	/** Height of the ground below a point, for shadows of things that hang or fly. */
	public static Vec3 ground(Vec3 at, double deep) {
		var level = Minecraft.getInstance().level;
		for (double y = 0; y < deep; y += 0.5) {
			var pos = net.minecraft.core.BlockPos.containing(at.x, at.y - y, at.z);
			var shape = level.getBlockState(pos).getCollisionShape(level, pos);
			if (!shape.isEmpty() && pos.getY() + shape.max(net.minecraft.core.Direction.Axis.Y) <= at.y + 0.3) return new Vec3(at.x, pos.getY() + shape.max(net.minecraft.core.Direction.Axis.Y) + 0.02, at.z);
		}
		return null;
	}

	public static void item(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, ItemStack stack, float size, float spin) {
		if (stack.isEmpty()) return;
		Minecraft client = Minecraft.getInstance();
		ItemStackRenderState state = new ItemStackRenderState();
		client.getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.FIXED, client.level, null, 0);
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		pose.rotate(Axis.YP.rotationDegrees(spin));
		pose.scale(size, size, size);
		state.submit(pose, out, light(at, false), OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
	}

	/** Block model stretched to the given size, centred on a point. */
	public static void block(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, String id, float sx, float sy, float sz, float yaw, float pitch) {
		if (sx <= 0.01F || sy <= 0.01F || sz <= 0.01F) return;
		Minecraft client = Minecraft.getInstance();
		ItemStackRenderState state = new ItemStackRenderState();
		client.getItemModelResolver().updateForTopItem(state, Panel.stack(id), ItemDisplayContext.NONE, client.level, null, 0);
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		pose.rotate(Axis.YP.rotationDegrees(yaw));
		pose.rotate(Axis.XP.rotationDegrees(pitch));
		pose.scale(sx, sy, sz);
		state.submit(pose, out, light(at, SHINING.contains(id)), OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
	}

	/** Block model inside a pose that is already in place, with the light of its surroundings. */
	public static void part(PoseStack pose, SubmitNodeCollector out, ItemStack block, float x, float y, float z, float sx, float sy, float sz, int light) {
		Minecraft client = Minecraft.getInstance();
		ItemStackRenderState state = new ItemStackRenderState();
		client.getItemModelResolver().updateForTopItem(state, block, ItemDisplayContext.NONE, client.level, null, 0);
		pose.pushPose();
		pose.translate(x, y, z);
		pose.scale(sx, sy, sz);
		state.submit(pose, out, light, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
	}

	/** For big things out of coloured faces. They hide what is behind them, clouds and water too, like any block does. */
	public static net.minecraft.client.renderer.rendertype.RenderType solid() {
		return net.minecraft.client.renderer.rendertype.RenderTypes.entityCutout(WHITE);
	}

	private static final net.minecraft.resources.Identifier WHITE = dev.lockout.Lockout.id("textures/event/white.png");

	/** One face for {@link #solid()}, visible from both sides. */
	public static void face(PoseStack.Pose p, com.mojang.blaze3d.vertex.VertexConsumer buffer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
		face(p, buffer, a, b, c, d, color, LightCoordsUtil.FULL_BRIGHT);
	}

	public static void face(PoseStack.Pose p, com.mojang.blaze3d.vertex.VertexConsumer buffer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, int light) {
		Vec3[] v = {a, b, c, d};
		for (int side = 0; side < 2; side++) for (int i = 0; i < 4; i++) {
			Vec3 at = v[side == 0 ? i : 3 - i];
			buffer.addVertex(p, (float) at.x, (float) at.y, (float) at.z).setColor(color | 0xFF000000).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
		}
	}

	/** One face of a small closed body, only from the outside. Two sides in the same place would shine through each other in stripes from close up. */
	public static void outside(PoseStack.Pose p, com.mojang.blaze3d.vertex.VertexConsumer buffer, Vec3 middle, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
		boolean turned = c.subtract(a).cross(d.subtract(b)).dot(a.add(c).scale(0.5).subtract(middle)) < 0;
		for (Vec3 at : turned ? new Vec3[]{d, c, b, a} : new Vec3[]{a, b, c, d}) {
			buffer.addVertex(p, (float) at.x, (float) at.y, (float) at.z).setColor(color | 0xFF000000).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(p, 0, 1, 0);
		}
	}

	/** Round flash that always faces the camera. */
	public static void flare(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, float radius, int inner, int outer) {
		if (radius <= 0) return;
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		pose.rotate(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
		out.order(30).submitCustomGeometry(pose, Glow.TYPE, (p, buffer) -> {
			int parts = 24;
			for (int i = 0; i < parts; i++) {
				double a = Math.PI * 2 * i / parts;
				double b = Math.PI * 2 * (i + 1) / parts;
				for (int side = 0; side < 2; side++) {
					double one = side == 0 ? a : b;
					double two = side == 0 ? b : a;
					buffer.addVertex(p, 0, 0, 0).setColor(inner);
					buffer.addVertex(p, (float) Math.cos(one) * radius, (float) Math.sin(one) * radius, 0).setColor(outer);
					buffer.addVertex(p, (float) Math.cos(two) * radius, (float) Math.sin(two) * radius, 0).setColor(outer);
					buffer.addVertex(p, 0, 0, 0).setColor(inner);
				}
			}
		});
		pose.popPose();
	}

	/** Additive light, for beams, rings and flashes. */
	public static void glow(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ab, int cd) {
		pose.pushPose();
		pose.translate(-camera.x, -camera.y, -camera.z);
		// After the walls of text: light in front of a panel would otherwise cut holes into its upper layers.
		out.order(30).submitCustomGeometry(pose, Glow.TYPE, (p, buffer) -> {
			corner(p, buffer, a, ab);
			corner(p, buffer, b, ab);
			corner(p, buffer, c, cd);
			corner(p, buffer, d, cd);
			corner(p, buffer, d, cd);
			corner(p, buffer, c, cd);
			corner(p, buffer, b, ab);
			corner(p, buffer, a, ab);
		});
		pose.popPose();
	}

	/** Flat ring of light on the floor. */
	public static void ring(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 center, double inner, double outer, int innerColor, int outerColor) {
		pose.pushPose();
		pose.translate(center.x - camera.x, center.y - camera.y, center.z - camera.z);
		// After the walls of text: light in front of a panel would otherwise cut holes into its upper layers.
		out.order(30).submitCustomGeometry(pose, Glow.TYPE, (p, buffer) -> {
			int parts = 48;
			for (int i = 0; i < parts; i++) {
				double a = Math.PI * 2 * i / parts;
				double b = Math.PI * 2 * (i + 1) / parts;
				buffer.addVertex(p, (float) (Math.sin(a) * outer), 0, (float) (Math.cos(a) * outer)).setColor(outerColor);
				buffer.addVertex(p, (float) (Math.sin(b) * outer), 0, (float) (Math.cos(b) * outer)).setColor(outerColor);
				buffer.addVertex(p, (float) (Math.sin(b) * inner), 0, (float) (Math.cos(b) * inner)).setColor(innerColor);
				buffer.addVertex(p, (float) (Math.sin(a) * inner), 0, (float) (Math.cos(a) * inner)).setColor(innerColor);
			}
		});
		pose.popPose();
	}

	/** Text that always faces the camera. */
	public static void label(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, Component text, float size, int color) {
		Minecraft client = Minecraft.getInstance();
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		pose.rotate(client.gameRenderer.mainCamera().rotation());
		pose.scale(size, -size, size);
		out.order(1).submitText(pose, -client.font.width(text) / 2F, 0, text.getVisualOrderText(), true, Font.DisplayMode.NORMAL,
				LightCoordsUtil.FULL_BRIGHT, color, 0, 0);
		pose.popPose();
	}

	/** Additive light with a colour of its own in every corner. */
	public static void light(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ca, int cb, int cc, int cd) {
		pose.pushPose();
		pose.translate(-camera.x, -camera.y, -camera.z);
		out.order(30).submitCustomGeometry(pose, Glow.TYPE, (p, buffer) -> {
			corner(p, buffer, a, ca);
			corner(p, buffer, b, cb);
			corner(p, buffer, c, cc);
			corner(p, buffer, d, cd);
			corner(p, buffer, d, cd);
			corner(p, buffer, c, cc);
			corner(p, buffer, b, cb);
			corner(p, buffer, a, ca);
		});
		pose.popPose();
	}

	/** Takes in one glowing face after the other. */
	public interface Lights {
		/** The first two corners get one colour, the last two the other. */
		void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ab, int cd);

		/** A colour of its own in every corner. */
		default void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ca, int cb, int cc, int cd) {
			quad(a, b, c, d, ca, cd);
		}
	}

	/** Many glowing faces at once. Far cheaper than each on its own, so this is the way for everything that has hundreds of them. */
	public static void lights(PoseStack pose, SubmitNodeCollector out, Vec3 camera, java.util.function.Consumer<Lights> draw) {
		faces(pose, out, camera, 30, Glow.TYPE, draw);
	}

	/** Like {@link #lights}, but it covers what is behind it. Light on a bright sky is always white, so whatever needs its own colour gets it from here. */
	public static void tints(PoseStack pose, SubmitNodeCollector out, Vec3 camera, int order, java.util.function.Consumer<Lights> draw) {
		faces(pose, out, camera, order, Glow.TINT, draw);
	}

	private static void faces(PoseStack pose, SubmitNodeCollector out, Vec3 camera, int order, net.minecraft.client.renderer.rendertype.RenderType type, java.util.function.Consumer<Lights> draw) {
		out.order(order).submitCustomGeometry(pose, type, (p, buffer) -> draw.accept(new Lights() {
			@Override
			public void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ab, int cd) {
				quad(a, b, c, d, ab, ab, cd, cd);
			}

			@Override
			public void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ca, int cb, int cc, int cd) {
				Vec3 u = a.subtract(camera), v = b.subtract(camera), w = c.subtract(camera), x = d.subtract(camera);
				corner(p, buffer, u, ca);
				corner(p, buffer, v, cb);
				corner(p, buffer, w, cc);
				corner(p, buffer, x, cd);
				corner(p, buffer, x, cd);
				corner(p, buffer, w, cc);
				corner(p, buffer, v, cb);
				corner(p, buffer, u, ca);
			}
		}));
	}

	/** A ray that is equally wide from everywhere: bright in the middle, gone at the edges. */
	public static void ray(Lights to, Vec3 camera, Vec3 from, Vec3 end, double width, int fromColor, int endColor) {
		Vec3 side = end.subtract(from).cross(from.add(end).scale(0.5).subtract(camera));
		if (side.lengthSqr() < 1e-9) return;
		side = side.normalize().scale(width);
		// Along the length the colour changes from corner to corner, so each half is cut into strips from the middle outwards.
		int parts = 3;
		for (int i = -parts; i < parts; i++) {
			double a = i / (double) parts, b = (i + 1) / (double) parts;
			float bright = 1 - (float) Math.abs((a + b) / 2);
			to.quad(from.add(side.scale(a)), from.add(side.scale(b)), end.add(side.scale(b)), end.add(side.scale(a)), dev.lockout.client.Style.alpha(fromColor, bright * bright), dev.lockout.client.Style.alpha(endColor, bright * bright));
		}
	}

	/** Flat glowing strip on the floor between two points. */
	public static void strip(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 from, Vec3 to, float width, int fromColor, int toColor) {
		Vec3 dir = to.subtract(from);
		Vec3 side = new Vec3(-dir.z, 0, dir.x).normalize().scale(width / 2);
		quad(pose, out, camera, from.add(side), from.subtract(side), to.subtract(side), to.add(side), fromColor, toColor);
	}

	/** Two sided quad; the first two corners get one colour, the last two the other. */
	public static void quad(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ab, int cd) {
		pose.pushPose();
		pose.translate(-camera.x, -camera.y, -camera.z);
		out.submitCustomGeometry(pose, RenderTypes.debugQuads(), (p, buffer) -> {
			corner(p, buffer, a, ab);
			corner(p, buffer, b, ab);
			corner(p, buffer, c, cd);
			corner(p, buffer, d, cd);
		});
		pose.popPose();
	}

	/** A picture on a wall, always lit. The corners run from top left to bottom left. */
	public static void picture(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Identifier texture, Vec3 topLeft, Vec3 topRight, Vec3 bottomRight, Vec3 bottomLeft) {
		pose.pushPose();
		pose.translate(-camera.x, -camera.y, -camera.z);
		out.submitCustomGeometry(pose, RenderTypes.text(texture), (p, buffer) -> {
			corner(p, buffer, topLeft, 0, 0);
			corner(p, buffer, bottomLeft, 0, 1);
			corner(p, buffer, bottomRight, 1, 1);
			corner(p, buffer, topRight, 1, 0);
		});
		pose.popPose();
	}

	/** A picture that always looks at the camera. */
	public static void sprite(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Identifier texture, Vec3 at, float size, float turn, int color, int light) {
		var eye = net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera().rotation();
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		pose.rotate(eye);
		pose.rotate(com.mojang.math.Axis.ZP.rotation(turn));
		float s = size / 2;
		out.submitCustomGeometry(pose, RenderTypes.text(texture), (p, buffer) -> {
			buffer.addVertex(p, -s, s, 0).setColor(color).setUv(0, 0).setLight(light);
			buffer.addVertex(p, -s, -s, 0).setColor(color).setUv(0, 1).setLight(light);
			buffer.addVertex(p, s, -s, 0).setColor(color).setUv(1, 1).setLight(light);
			buffer.addVertex(p, s, s, 0).setColor(color).setUv(1, 0).setLight(light);
		});
		pose.popPose();
	}

	private static void corner(PoseStack.Pose pose, VertexConsumer buffer, Vec3 at, float u, float v) {
		buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(0xFFFFFFFF).setUv(u, v).setLight(LightCoordsUtil.FULL_BRIGHT);
	}

	private static void corner(PoseStack.Pose pose, VertexConsumer buffer, Vec3 at, int color) {
		buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(color);
	}
}
