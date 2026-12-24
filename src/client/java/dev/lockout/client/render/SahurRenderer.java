package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Lockout;
import dev.lockout.events.Sahur;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** A round log with a face, thin arms and legs, and eyes that glow in the dark. */
public final class SahurRenderer extends LivingEntityRenderer<Sahur, HumanoidRenderState, SahurRenderer.Log> {
	private static final Identifier SKIN = Lockout.id("textures/entity/sahur.png");
	private static final RenderType EYES = RenderTypes.eyes(Lockout.id("textures/entity/sahur_eyes.png"));

	public static final class Log extends HumanoidModel<HumanoidRenderState> {
		Log() {
			super(layer().bakeRoot());
		}

		private static LayerDefinition layer() {
			MeshDefinition mesh = new MeshDefinition();
			var root = mesh.getRoot();
			root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.ZERO).addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
			// Two boxes through each other look like a round trunk.
			root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-5, -23, -4, 10, 23, 8).texOffs(40, 0).addBox(-4, -23, -5, 8, 23, 10)
					.texOffs(80, 32).addBox(-4.2F, -20.2F, -5.7F, 4, 5, 1).texOffs(80, 32).mirror().addBox(0.2F, -20.2F, -5.7F, 4, 5, 1).mirror(false)
					.texOffs(80, 40).addBox(-4.4F, -21.2F, -6.4F, 4, 1, 2).texOffs(80, 40).mirror().addBox(0.4F, -21.2F, -6.4F, 4, 1, 2).mirror(false)
					.texOffs(94, 40).addBox(-1, -16.6F, -7.6F, 2, 4, 3), PartPose.offset(0, 13, 0));
			root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(80, 0).addBox(-2, -1, -1, 2, 11, 2).texOffs(92, 0).addBox(-2.5F, 8.5F, -1.5F, 3, 3, 3), PartPose.offset(-4.8F, 2, 0));
			root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(80, 0).mirror().addBox(0, -1, -1, 2, 11, 2).texOffs(92, 0).addBox(-0.5F, 8.5F, -1.5F, 3, 3, 3), PartPose.offset(4.8F, 2, 0));
			root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(80, 16).addBox(-1, 0, -1, 2, 10, 2).texOffs(92, 16).addBox(-1.5F, 10, -4.5F, 3, 2, 6), PartPose.offset(-2.4F, 12, 0));
			root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(80, 16).mirror().addBox(-1, 0, -1, 2, 10, 2).texOffs(92, 16).addBox(-1.5F, 10, -4.5F, 3, 2, 6), PartPose.offset(2.4F, 12, 0));
			return LayerDefinition.create(mesh, 128, 64);
		}

		@Override
		public void setupAnim(HumanoidRenderState state) {
			super.setupAnim(state);
			float run = Math.min(1, state.walkAnimationSpeed), step = state.walkAnimationPos * 0.6662F;
			float strike = body.yRot;
			// The whole log is his head. It leans into the run and wobbles from leg to leg.
			body.yRot = strike * 0.8F + head.yRot * 0.7F;
			body.xRot = head.xRot * 0.35F + 0.16F * run;
			body.zRot = Mth.sin(step) * 0.11F * run + Mth.sin(state.ageInTicks * 0.09F) * 0.02F;
			float hop = Math.abs(Mth.cos(step)) * 1.6F * run;
			for (var part : java.util.List.of(body, rightArm, leftArm)) part.y -= hop;
			if (state.swingAnimation <= 0) {
				// Bat over the shoulder, ready.
				rightArm.xRot = -1.9F + Mth.sin(step * 2) * 0.1F * run;
				rightArm.yRot = -0.35F;
				rightArm.zRot = -0.1F;
			}
		}
	}

	public SahurRenderer(EntityRendererProvider.Context context) {
		super(context, new Log(), 0.5F);
		addLayer(new ItemInHandLayer<>(this));
		addLayer(new EyesLayer<>(this) {
			@Override
			public RenderType renderType() {
				return EYES;
			}
		});
	}

	@Override
	public Identifier getTextureLocation(HumanoidRenderState state) {
		return SKIN;
	}

	@Override
	public HumanoidRenderState createRenderState() {
		return new HumanoidRenderState();
	}

	@Override
	public void extractRenderState(Sahur entity, HumanoidRenderState state, float partial) {
		super.extractRenderState(entity, state, partial);
		HumanoidMobRenderer.extractHumanoidRenderState(entity, state, partial, itemModelResolver);
		state.rightArmPose = HumanoidModel.ArmPose.ITEM;
	}

	/** Everybody knows who that is. */
	@Override
	protected boolean shouldShowName(Sahur entity, double distance) {
		return false;
	}

	@Override
	protected void scale(HumanoidRenderState state, PoseStack pose) {
		pose.scale(1.02F, 1.02F, 1.02F);
	}
}
