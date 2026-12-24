package dev.lockout.client.render;

import dev.lockout.Lockout;
import dev.lockout.events.VapeKid;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** The bones of a player, but with the big head of a child and both hands full. */
public final class VapeKidRenderer extends LivingEntityRenderer<VapeKid, VapeKidRenderer.State, VapeKidRenderer.Model> {
	private static final Identifier SKIN = Lockout.id("textures/entity/vape_kid.png");

	public static final class State extends HumanoidRenderState {
		float vape, can;
	}

	static final class Model extends HumanoidModel<State> {
		Model(ModelPart root) {
			super(root);
		}

		@Override
		public void setupAnim(State s) {
			super.setupAnim(s);
			head.xScale = head.yScale = head.zScale = VapeKid.HEAD;
			// Nobody runs with a drink in a swinging arm. It is carried in front, upright.
			leftArm.xRot = -1.05F + leftArm.xRot * 0.22F;
			leftArm.yRot = 0.12F;
			raise(rightArm, s.vape, -1);
			raise(leftArm, s.can, 1);
		}

		/** Up to the mouth, wherever the head points. */
		private void raise(ModelPart arm, float up, int side) {
			if (up < 0.01F) return;
			arm.xRot = Mth.lerp(up, arm.xRot, -1.42F + head.xRot * 0.7F);
			arm.yRot = Mth.lerp(up, arm.yRot, side * 0.62F + head.yRot * 0.7F);
			arm.zRot = Mth.lerp(up, arm.zRot, 0);
		}
	}

	public VapeKidRenderer(EntityRendererProvider.Context context) {
		super(context, new Model(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
		addLayer(new ItemInHandLayer<>(this));
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return SKIN;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(VapeKid entity, State state, float partial) {
		super.extractRenderState(entity, state, partial);
		HumanoidMobRenderer.extractHumanoidRenderState(entity, state, partial, itemModelResolver);
		state.rightArmPose = state.leftArmPose = HumanoidModel.ArmPose.ITEM;
		state.vape = Mth.lerp(partial, entity.vapeBefore, entity.vape);
		state.can = Mth.lerp(partial, entity.canBefore, entity.can);
		// Short legs have to make more steps.
		state.walkAnimationPos *= 1.45F;
	}

	@Override
	protected void scale(State state, com.mojang.blaze3d.vertex.PoseStack pose) {
		// As with every player.
		pose.scale(0.9375F, 0.9375F, 0.9375F);
	}

	@Override
	protected boolean shouldShowName(VapeKid entity, double distance) {
		return false;
	}
}
