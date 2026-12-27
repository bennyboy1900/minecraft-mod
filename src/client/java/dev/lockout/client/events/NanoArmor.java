package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.Lockout;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.ItemStack;

/**
 * Bots that have closed around a body. Plate by plate from the feet to the head, none of them ever quite still, and at the
 * end only the eyes look out.
 */
public final class NanoArmor {
	private record Look(float cover, float time, float hit, boolean slim) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:nanobots");
	private static final Identifier SKIN = Lockout.id("textures/entity/nanobot_plate.png");
	private static final Identifier VISOR = Lockout.id("textures/gui/nano/visor.png");

	private NanoArmor() {
	}

	static void init() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) helper.register(new Shell(avatar));
		});
	}

	public static void extract(Entity entity, EntityRenderState state) {
		if (!(entity instanceof Player p) || !(state instanceof AvatarRenderState body)) return;
		float cover = NanoView.cover(p.getId());
		state.setData(LOOK, cover <= 0 ? null : new Look(cover, EventView.now(), NanoView.hit(p.getId()), body.skin.model() == PlayerModelType.SLIM));
	}

	private static final class Shell extends RenderLayer<AvatarRenderState, PlayerModel> {
		Shell(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
			super(parent);
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, float yRot, float xRot) {
			Look l = state.getData(LOOK);
			if (l == null || state.isInvisible || HeroView.is(state) || Morphs.is(state)) return;
			PlayerModel model = getParentModel();
			pose.pushPose();
			model.root().translateAndRotate(pose);
			for (int i = 0; i < 6; i++) {
				ModelPart part = switch (i) {
					case 0 -> model.rightLeg;
					case 1 -> model.leftLeg;
					case 2 -> model.body;
					case 3 -> model.rightArm;
					case 4 -> model.leftArm;
					default -> model.head;
				};
				ItemStack worn = i < 2 ? state.legsEquipment : i == 5 ? state.headEquipment : state.chestEquipment;
				boolean bulky = !worn.isEmpty() || i < 2 && !state.feetEquipment.isEmpty();
				int limb = i;
				pose.pushPose();
				part.translateAndRotate(pose);
				out.submitCustomGeometry(pose, RenderTypes.entityCutout(SKIN), (p, buffer) -> shell(new Plates(p, buffer, light, l), limb, bulky));
				pose.popPose();
			}
			pose.popPose();
		}
	}

	/** The own arm in front of the eyes. */
	public static void hand(ModelPart arm, PoseStack pose, SubmitNodeCollector out, int light) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) return;
		float cover = NanoView.cover(client.player.getId());
		if (cover <= 0) return;
		boolean left = arm.getInitialPose().x() > 0;
		Look l = new Look(cover, EventView.now(), NanoView.hit(client.player.getId()), client.player.getSkin().model() == PlayerModelType.SLIM);
		pose.pushPose();
		arm.translateAndRotate(pose);
		out.order(4).submitCustomGeometry(pose, RenderTypes.entityCutout(SKIN), (p, buffer) -> shell(new Plates(p, buffer, light, l), left ? 4 : 3, false));
		pose.popPose();
	}

	/** Around the edges of the screen: one looks out of a slit now. */
	public static void visor(Draw d) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || !client.options.getCameraType().isFirstPerson()) return;
		float cover = NanoView.cover(client.player.getId()), a = Style.easeInOut(Math.clamp((cover - 0.7F) / 0.3F, 0, 1));
		if (a <= 0) return;
		int w = d.width(), h = d.height();
		float s = 1.28F - 0.28F * a, jolt = Math.max(0, 1 - (EventView.now() - NanoView.hit(client.player.getId())) / 6);
		d.at(w / 2F, h / 2F, s + 0.02F * jolt, () -> d.g.blit(GuiPipeline.TEXTURED, VISOR, -w / 2, -h / 2, 0F, 0F, w, h, w, h, Style.alpha(0xFFFFFFFF, a)));
	}

	// ------------------------------------------------------------------ plates

	/** @param limb 0 and 1 the legs, 2 the body, 3 and 4 the arms, 5 the head */
	private static void shell(Plates p, int limb, boolean bulky) {
		float off = bulky ? 1.45F : 0.62F;
		switch (limb) {
			case 0, 1 -> p.box(limb, -2, 0, -2, 4, 12, 4, off, 0.0F, 0.36F, true);
			case 2 -> p.box(limb, -4, 0, -2, 8, 12, 4, off + 0.05F, 0.34F, 0.68F, true);
			case 3 -> p.box(limb, p.look.slim ? -2 : -3, -2, -2, p.look.slim ? 3 : 4, 12, 4, off, 0.42F, 0.76F, false);
			case 4 -> p.box(limb, -1, -2, -2, p.look.slim ? 3 : 4, 12, 4, off, 0.42F, 0.76F, false);
			default -> p.box(limb, -4, -8, -4, 8, 8, 8, off + 0.1F, 0.7F, 0.89F, true);
		}
	}

	private static final class Plates {
		private final PoseStack.Pose pose;
		private final VertexConsumer to;
		private final int light;
		final Look look;

		Plates(PoseStack.Pose pose, VertexConsumer to, int light, Look look) {
			this.pose = pose;
			this.to = to;
			this.light = light;
			this.look = look;
		}

		/** All six sides of a limb. @param from when the lowest plates come, till when the highest ones do */
		void box(int limb, float x, float y, float z, float w, float h, float t, float off, float from, float till, boolean up) {
			for (int side = 0; side < 6; side++) {
				// 0 front, 1 back, 2 right, 3 left, 4 top, 5 bottom
				float wide = side < 2 ? w : side < 4 ? t : w, high = side < 4 ? h : t;
				int columns = Math.max(2, Math.round((wide + off * 2) / 1.9F)), rows = Math.round(high / 1.7F);
				float cw = (wide + off * 2) / columns, ch = (high + (side < 4 ? 0 : off * 2)) / rows;
				for (int r = 0; r < rows; r++) for (int c = 0; c < columns; c++) {
					// Every other row is shifted, like scales.
					float a0 = -off + c * cw, b0 = (side < 4 ? 0 : -off) + r * ch;
					float cx = a0 + cw / 2, cy = b0 + ch / 2;
					int seed = limb * 7919 + side * 911 + r * 131 + c * 17;
					float luck = hash(seed), high01 = side == 4 ? 1 : side == 5 ? 0 : 1 - cy / high;
					float begin = Mth.lerp(high01, from, till) + (luck - 0.5F) * 0.07F, grown = Math.clamp((look.cover - begin) / 0.06F, 0, 1);
					if (grown <= 0) continue;
					boolean face = limb == 5 && side == 0;
					if (face && cy > 3.5F && cy < 5.4F && cx > 0.7F && cx < 7.3F) continue;
					if (limb == 2 && side == 0 && Math.abs(cx - 4) < 1.1F && cy > 2 && cy < 5) continue;
					float jolt = Math.max(0, 1 - (look.time - look.hit) / 8);
					float lift = 0.32F + 0.34F * luck + 0.1F * Mth.sin(look.time * 0.21F + luck * 50) + jolt * 0.5F * hash(seed + 5) + (1 - grown) * 2.4F;
					float slit = hash(seed + 3) > 0.8F ? 1 : 0;
					plate(side, x, y, z, w, h, t, off, cx, cy, cw * 0.51F * (0.3F + 0.7F * grown), ch * 0.51F * (0.3F + 0.7F * grown), lift, luck, slit);
				}
			}
			if (limb == 2 && look.cover > 0.62F) heart(off + 0.55F);
		}

		/** A cut gem: a flat top and four slanted sides. */
		private void plate(int side, float x, float y, float z, float w, float h, float t, float off, float cx, float cy, float hw, float hh, float lift, float luck, float slit) {
			float in = 0.62F;
			float[][] low = {{cx - hw, cy - hh}, {cx + hw, cy - hh}, {cx + hw, cy + hh}, {cx - hw, cy + hh}};
			float[][] top = {{cx - hw * in, cy - hh * in}, {cx + hw * in, cy - hh * in}, {cx + hw * in, cy + hh * in}, {cx - hw * in, cy + hh * in}};
			int tile = (int) (luck * 4), color = 0xFF000000 | 0x010101 * (int) (200 + 55 * hash((int) (luck * 1e6F)));
			float u = tile % 2 * 0.25F, v = tile / 2 * 0.25F;
			float[] n = NORMAL[side];
			for (int i = 0; i < 4; i++) {
				int j = (i + 1) % 4;
				float ex = (low[i][0] + low[j][0]) / 2 - cx, ey = (low[i][1] + low[j][1]) / 2 - cy, l = Mth.invSqrt(ex * ex + ey * ey);
				float[] lean = direction(side, ex * l * 0.8F, ey * l * 0.8F, 0.6F);
				corner(side, x, y, z, w, h, t, off, low[i], -0.2F, u, v + 0.25F, lean, color, light);
				corner(side, x, y, z, w, h, t, off, low[j], -0.2F, u + 0.25F, v + 0.25F, lean, color, light);
				corner(side, x, y, z, w, h, t, off, top[j], lift, u + 0.2F, v + 0.05F, lean, color, light);
				corner(side, x, y, z, w, h, t, off, top[i], lift, u + 0.05F, v + 0.05F, lean, color, light);
			}
			for (int i = 0; i < 4; i++) corner(side, x, y, z, w, h, t, off, top[i], lift, u + (i == 1 || i == 2 ? 0.25F : 0), v + (i > 1 ? 0.25F : 0), n, color, light);
			if (slit <= 0) return;
			float a = 0.6F + 0.4F * Mth.sin(look.time * 0.12F + luck * 40), sw = hw * 0.13F, sh = hh * 0.42F;
			int glow = Style.mix(0xFF0A3A44, NanoModel.CYAN, a);
			float[][] line = {{cx - sw, cy - sh}, {cx + sw, cy - sh}, {cx + sw, cy + sh}, {cx - sw, cy + sh}};
			for (float[] q : line) corner(side, x, y, z, w, h, t, off, q, lift + 0.05F, 0.75F, 0.75F, UP, glow, LightCoordsUtil.FULL_BRIGHT);
		}

		/** The light on the chest. */
		private void heart(float off) {
			float s = Style.easeOut((look.cover - 0.62F) / 0.1F), beat = 0.85F + 0.15F * Mth.sin(look.time * 0.25F);
			for (int ring = 0; ring < 2; ring++) {
				float r = (ring == 0 ? 1.5F : 0.85F * beat) * s, deep = ring == 0 ? 0.25F : 0.42F;
				int color = ring == 0 ? 0xFF2A2D33 : Style.mix(NanoModel.CYAN, 0xFFFFFFFF, 0.35F);
				for (int half = 0; half < 6; half += 3) for (int k = 0; k < 4; k++) {
					float a = (half + k) * Mth.PI / 3 + Mth.PI / 6;
					corner(0, -4, 0, -2, 8, 12, 4, off, new float[]{4 + Mth.cos(a) * r, 3.5F + Mth.sin(a) * r}, deep, ring == 0 ? 0.1F : 0.75F, ring == 0 ? 0.1F : 0.75F, ring == 0 ? NORMAL[0] : UP, color, ring == 0 ? light : LightCoordsUtil.FULL_BRIGHT);
				}
			}
		}

		private static final float[] UP = {0, -1, 0};
		private static final float[][] NORMAL = {{0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}};

		private static float[] direction(int side, float a, float b, float out) {
			return switch (side) {
				case 0 -> new float[]{a, b, -out};
				case 1 -> new float[]{a, b, out};
				case 2 -> new float[]{-out, b, a};
				case 3 -> new float[]{out, b, a};
				case 4 -> new float[]{a, -out, b};
				default -> new float[]{a, out, b};
			};
		}

		private void corner(int side, float x, float y, float z, float w, float h, float t, float off, float[] at, float lift, float u, float v, float[] n, int color, int light) {
			float o = off + lift, px, py, pz;
			switch (side) {
				case 0 -> {
					px = x + at[0];
					py = y + at[1];
					pz = z - o;
				}
				case 1 -> {
					px = x + at[0];
					py = y + at[1];
					pz = z + t + o;
				}
				case 2 -> {
					px = x - o;
					py = y + at[1];
					pz = z + at[0];
				}
				case 3 -> {
					px = x + w + o;
					py = y + at[1];
					pz = z + at[0];
				}
				case 4 -> {
					px = x + at[0];
					py = y - o;
					pz = z + at[1];
				}
				default -> {
					px = x + at[0];
					py = y + h + o;
					pz = z + at[1];
				}
			}
			to.addVertex(pose, px / 16, py / 16, pz / 16).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, n[0], n[1], n[2]);
		}

		private static float hash(int n) {
			n = (n ^ 61) ^ (n >>> 16);
			n *= 9;
			n ^= n >>> 4;
			n *= 0x27d4eb2d;
			n ^= n >>> 15;
			return (n & 0xFFFF) / 65536F;
		}
	}
}
