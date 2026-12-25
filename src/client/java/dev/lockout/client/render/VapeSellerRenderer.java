package dev.lockout.client.render;

import dev.lockout.Lockout;
import dev.lockout.events.VapeSeller;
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

/** Looks like a player and not like a villager. */
public final class VapeSellerRenderer extends LivingEntityRenderer<VapeSeller, VapeSellerRenderer.State, VapeSellerRenderer.Model> {
	private static final Identifier SKIN = Lockout.id("textures/entity/vape_seller.png");

	public static final class State extends HumanoidRenderState {
		float vape;
	}

	static final class Model extends HumanoidModel<State> {
		Model(ModelPart root) {
			super(root);
		}

		@Override
		public void setupAnim(State s) {
			super.setupAnim(s);
			if (s.vape < 0.01F) return;
			rightArm.xRot = Mth.lerp(s.vape, rightArm.xRot, -1.42F + head.xRot * 0.7F);
			rightArm.yRot = Mth.lerp(s.vape, rightArm.yRot, -0.62F + head.yRot * 0.7F);
			rightArm.zRot = Mth.lerp(s.vape, rightArm.zRot, 0);
		}
	}

	public VapeSellerRenderer(EntityRendererProvider.Context context) {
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
	public void extractRenderState(VapeSeller entity, State state, float partial) {
		super.extractRenderState(entity, state, partial);
		HumanoidMobRenderer.extractHumanoidRenderState(entity, state, partial, itemModelResolver);
		state.rightArmPose = HumanoidModel.ArmPose.ITEM;
		state.vape = Mth.lerp(partial, entity.vapeBefore, entity.vape);
	}

	@Override
	protected void scale(State state, com.mojang.blaze3d.vertex.PoseStack pose) {
		// As with every player.
		pose.scale(0.9375F, 0.9375F, 0.9375F);
	}

	@Override
	protected boolean shouldShowName(VapeSeller entity, double distance) {
		return false;
	}
}
