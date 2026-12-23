package dev.lockout.client.pillars;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.pillars.Prop;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Draws thrown and placed things as the model of their item and moves it the way the server asked for. */
public final class PropRenderer extends EntityRenderer<Prop, PropRenderer.State> {
	private final ItemModelResolver models;

	public PropRenderer(EntityRendererProvider.Context context) {
		super(context);
		models = context.getItemModelResolver();
	}

	public static final class State extends EntityRenderState {
		final ItemStackRenderState item = new ItemStackRenderState();
		int motion;
		int tint;
		float size;
		float middle;
		float yaw;
		float pitch;
		float bar;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Prop prop, State state, float partial) {
		super.extractRenderState(prop, state, partial);
		models.updateForNonLiving(state.item, prop.item(), ItemDisplayContext.NONE, prop);
		state.motion = prop.motion();
		state.tint = prop.tint();
		state.size = prop.size();
		state.middle = prop.getBbHeight() / 2;
		state.yaw = Mth.rotLerp(partial, prop.yRotO, prop.getYRot());
		state.pitch = Mth.rotLerp(partial, prop.xRotO, prop.getXRot());
		state.bar = prop.bar();
		if (state.tint != 0) state.outlineColor = 0xFF000000 | state.tint;
	}

	@Override
	protected AABB getBoundingBoxForCulling(Prop prop, float partial) {
		return prop.getBoundingBox().inflate(prop.size() * 0.8);
	}

	@Override
	protected int getBlockLightLevel(Prop prop, BlockPos pos) {
		return Math.max(9, super.getBlockLightLevel(prop, pos));
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		float t = state.ageInTicks;
		float grown = Math.max(0.05F, Style.easeBack(Math.min(1, t / 6F)));
		float size = state.size * grown;
		pose.pushPose();
		pose.translate(0, state.middle, 0);
		switch (state.motion) {
			case Prop.SPIN -> pose.rotate(Axis.YP.rotationDegrees(180 - state.yaw + t * 14));
			case Prop.TUMBLE -> {
				pose.rotate(Axis.YP.rotationDegrees(180 - state.yaw + t * 9));
				pose.rotate(Axis.XP.rotationDegrees(-t * 21));
			}
			case Prop.HOVER -> {
				pose.translate(0, 0.09F * Mth.sin(t / 9F), 0);
				pose.rotate(Axis.YP.rotationDegrees(180 - state.yaw + t * 2.4F));
			}
			case Prop.FORWARD -> {
				pose.rotate(Axis.YP.rotationDegrees(180 - state.yaw));
				pose.rotate(Axis.XP.rotationDegrees(-state.pitch));
			}
			case Prop.WOBBLE -> {
				pose.rotate(Axis.YP.rotationDegrees(180 - state.yaw));
				pose.rotate(Axis.ZP.rotationDegrees(7 * Mth.sin(t / 2.6F)));
				float squash = 1 + 0.07F * Mth.sin(t / 1.3F);
				pose.scale(1 / squash, squash, 1 / squash);
			}
			default -> pose.rotate(Axis.YP.rotationDegrees(180 - state.yaw));
		}
		pose.scale(size, size, size);
		state.item.submit(pose, out, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		pose.popPose();
		Vec3 zero = Vec3.ZERO;
		if (state.tint != 0) {
			World3D.label(pose, out, zero, new Vec3(0, state.middle + size * 0.62 + 0.45 + 0.08 * Mth.sin(t / 5F), 0), Component.literal("▼"), 0.045F, 0xFF000000 | state.tint);
		}
		if (state.bar >= 0) bar(state, pose, out, camera, state.middle + size * 0.62 + 0.55);
		super.submit(state, pose, out, camera);
	}

	private static void bar(State state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera, double y) {
		pose.pushPose();
		pose.translate(0, y, 0);
		pose.rotate(camera.orientation);
		int color = state.tint == 0 ? Style.GOLD : 0xFF000000 | state.tint;
		double half = 0.6, full = Math.clamp(state.bar, 0, 1) * 2 * half;
		World3D.quad(pose, out, Vec3.ZERO, new Vec3(-half - 0.04, 0.12, 0), new Vec3(half + 0.04, 0.12, 0), new Vec3(half + 0.04, -0.04, 0), new Vec3(-half - 0.04, -0.04, 0), 0xFF14151A, 0xFF14151A);
		if (full > 0) World3D.quad(pose, out, Vec3.ZERO, new Vec3(-half, 0.08, 0.01), new Vec3(-half + full, 0.08, 0.01), new Vec3(-half + full, 0, 0.01), new Vec3(-half, 0, 0.01), color, color);
		pose.popPose();
	}
}
