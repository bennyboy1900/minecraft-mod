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

/** The man at the spit and the man with the boot full of firecrackers. Their skins come from tools/make_traders.py. */
public final class TraderRenderer extends LivingEntityRenderer<Trader, TraderRenderer.State, TraderRenderer.Model> {
	private final Identifier skin;

	public static final class State extends HumanoidRenderState {
		int act;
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
			if (s.isPassenger) {
				// Both hands on the wheel.
				rightArm.setRotation(-1.15F + 0.03F * Mth.sin(t * 1.9F), -0.18F, 0);
				leftArm.setRotation(-1.15F - 0.03F * Mth.sin(t * 1.9F), 0.18F, 0);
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
