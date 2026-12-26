package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.events.BangView;
import dev.lockout.events.Cracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;

/** A firecracker on its way. Tumbles in the air and swells a little before the end. */
public final class CrackerRenderer extends EntityRenderer<Cracker, CrackerRenderer.State> {
	public static final class State extends EntityRenderState {
		final ItemStackRenderState item = new ItemStackRenderState();
		float yaw, rolled, burnt;
	}

	public CrackerRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0.15F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Cracker c, State s, float partial) {
		super.extractRenderState(c, s, partial);
		s.yaw = c.getYRot();
		s.rolled = Mth.lerp(partial, c.rolledBefore, c.rolled);
		s.burnt = Math.clamp(c.burnt(partial), 0, 1);
		BangView.burning(s.burnt, () -> Minecraft.getInstance().getItemModelResolver().updateForTopItem(s.item, c.item(), ItemDisplayContext.NONE, c.level(), null, 0));
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		float swell = 0.42F * (1 + (s.burnt > 0.8F ? 0.18F * (s.burnt - 0.8F) / 0.2F * (0.6F + 0.4F * Mth.sin(s.ageInTicks * 2.4F)) : 0));
		pose.pushPose();
		pose.translate(0, 0.17F, 0);
		pose.rotate(Axis.YP.rotationDegrees(180 - s.yaw));
		pose.rotate(Axis.XP.rotationDegrees(-s.rolled));
		pose.scale(swell, swell, swell);
		s.item.submit(pose, out, s.lightCoords, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
		super.submit(s, pose, out, camera);
	}
}
