package dev.lockout.client.render;

import dev.lockout.Lockout;
import dev.lockout.events.Trader;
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

/** The man at the spit, the man with the boot full of firecrackers, and the doctor with the genes. Their skins come from tools/make_traders.py. */
public final class TraderRenderer extends LivingEntityRenderer<Trader, TraderRenderer.State, TraderRenderer.Model> {
	private final Identifier skin;

	public static final class State extends HumanoidRenderState {
		int act;
		float bend;
	}

	static final class Model extends HumanoidModel<State> {
		Model(ModelPart root) {
			super(root);
		}

		@Override
		public void setupAnim(State s) {
			super.setupAnim(s);
			float t = s.ageInTicks;
			if (s.act == Trader.CUTS) {
				// Long strokes down the meat, the other hand catches what falls.
				float stroke = Mth.sin(t * 0.7F);
				rightArm.setRotation(-1.75F + 0.32F * stroke, -0.18F, 0.1F);
				leftArm.setRotation(-1.05F + 0.05F * stroke, 0.3F, 0);
				head.xRot = 0.1F + 0.06F * stroke;
			} else if (s.act == Trader.SERVES) {
				leftArm.setRotation(-1.35F, 0.1F, 0);
				rightArm.setRotation(-0.5F, 0, 0.1F);
			}
			if (s.bend > 0.01F) stoop(s, t);
			if (s.act == Trader.CHEERS) {
				float wave = Mth.sin(t * 0.55F);
				rightArm.setRotation(-2.75F, 0, 0.3F + 0.28F * wave);
				leftArm.setRotation(-2.6F, 0, -0.35F - 0.18F * wave);
				head.xRot = -0.12F + 0.05F * wave;
			}
			if (s.isPassenger) {
				// Both hands on the wheel.
				rightArm.setRotation(-1.15F + 0.03F * Mth.sin(t * 1.9F), -0.18F, 0);
				leftArm.setRotation(-1.15F - 0.03F * Mth.sin(t * 1.9F), 0.18F, 0);
			}
		}

		/** Bent over a patient, with both hands on the job. The hips stay where they are. */
		private void stoop(State s, float t) {
			boolean works = s.act == Trader.OPERATES;
			float a = 0.62F * s.bend + (works ? 0.04F * Mth.sin(t * 0.31F) : 0), down = 12 - 12 * Mth.cos(a), ahead = -12 * Mth.sin(a);
			body.xRot += a;
			body.y += down;
			body.z += ahead;
			head.y += down;
			head.z += ahead;
			head.xRot = Mth.lerp(s.bend, head.xRot, 0.42F + (works ? 0.06F * Mth.sin(t * 0.5F) : 0));
			head.yRot *= 1 - s.bend;
			head.zRot = works ? 0.08F * Mth.sin(t * 0.13F) : 0.12F * s.bend;
			for (int i = -1; i <= 1; i += 2) {
				ModelPart arm = i > 0 ? leftArm : rightArm;
				arm.y += down;
				arm.z += ahead;
				// One hand holds the needle, the other one keeps the patient where they are.
				float x = works ? i < 0 ? -1.12F + 0.3F * Mth.sin(t * 0.62F) : -1.05F + 0.1F * Mth.sin(t * 0.29F) : -0.75F, y = works && i < 0 ? 0.12F * Mth.sin(t * 0.43F) - 0.1F : i * 0.12F;
				arm.setRotation(Mth.lerp(s.bend, arm.xRot, x), Mth.lerp(s.bend, arm.yRot, y), arm.zRot * (1 - s.bend));
			}
		}
	}

	public TraderRenderer(EntityRendererProvider.Context context, String skin) {
		super(context, new Model(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
		this.skin = Lockout.id("textures/entity/" + skin + ".png");
		addLayer(new ItemInHandLayer<>(this));
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return skin;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Trader entity, State state, float partial) {
		super.extractRenderState(entity, state, partial);
		HumanoidMobRenderer.extractHumanoidRenderState(entity, state, partial, itemModelResolver);
		state.act = entity.act();
		state.bend = Mth.lerp(partial, entity.bendBefore, entity.bend);
	}

	@Override
	protected void scale(State state, com.mojang.blaze3d.vertex.PoseStack pose) {
		// As with every player.
		pose.scale(0.9375F, 0.9375F, 0.9375F);
	}

	@Override
	protected boolean shouldShowName(Trader entity, double distance) {
		return false;
	}
}
