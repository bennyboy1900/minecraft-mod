package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.CameraRig;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;

/** Glass bones: the body of an ordinary skeleton with the own head on it. */
public final class BoneBody {
	private static final RenderStateDataKey<Boolean> BONES = RenderStateDataKey.create(() -> "lockout:bone_body");
	private static final Identifier PICTURE = Identifier.withDefaultNamespace("textures/entity/skeleton/skeleton.png");
	private static ModelPart root;
	private static Object baked;

	private BoneBody() {
	}

	private static boolean on() {
		return !CameraRig.onStage() && EventView.active("glass_bones");
	}

	static void extract(Entity entity, EntityRenderState state) {
		if (entity instanceof Player && state instanceof AvatarRenderState) state.setData(BONES, on() ? Boolean.TRUE : null);
	}

	/** Heroes, monsters and balls keep their own body. */
	static boolean is(Object state) {
		return state instanceof AvatarRenderState body && body.getData(BONES) != null && !HeroView.is(body) && !Morphs.is(body) && !FatView.is(body);
	}

	/** The skin keeps the head only. Armour uses the same kind of model, but has no jacket, and stays. */
	static void model(Model<?> model, Object state) {
		if (!(model instanceof PlayerModel m) || m.jacket.isEmpty() || !is(state)) return;
		for (ModelPart part : new ModelPart[]{m.body, m.leftArm, m.rightArm, m.leftLeg, m.rightLeg}) part.visible = false;
	}

	static void skin(LivingEntityRenderState state, Model<?> model, PoseStack pose, SubmitNodeCollector out, int light) {
		if (state.isInvisible || !(model instanceof HumanoidModel<?> m) || !is(state) || ((AvatarRenderState) state).isSpectator) return;
		int hurt = LivingEntityRenderer.getOverlayCoords(state, 0);
		part("body", m.body, pose, out, light, hurt, state.outlineColor);
		part("left_arm", m.leftArm, pose, out, light, hurt, state.outlineColor);
		part("right_arm", m.rightArm, pose, out, light, hurt, state.outlineColor);
		part("left_leg", m.leftLeg, pose, out, light, hurt, state.outlineColor);
		part("right_leg", m.rightLeg, pose, out, light, hurt, state.outlineColor);
	}

	/** A piece of the skeleton in the place of a piece of the player. */
	private static void part(String name, ModelPart like, PoseStack pose, SubmitNodeCollector out, int light, int overlay, int outline) {
		var models = Minecraft.getInstance().getEntityModels();
		if (root == null || baked != models) {
			root = models.bakeLayer(ModelLayers.SKELETON);
			baked = models;
		}
		ModelPart bone = root.getChild(name);
		var at = bone.getInitialPose();
		RenderType type = RenderTypes.entityCutout(PICTURE);
		pose.pushPose();
		like.translateAndRotate(pose);
		// It brings its own place along, and that is already in there.
		pose.translate(-at.x() / 16, -at.y() / 16, -at.z() / 16);
		out.submitModelPart(bone, pose, type, light, overlay, null, -1, outline);
		pose.popPose();
	}

	/** What a thin arm holds is closer to its middle. */
	static void hold(Object state, HumanoidArm arm, PoseStack pose) {
		if (is(state)) pose.translate((arm == HumanoidArm.RIGHT ? 1 : -1) / 16F, 0, 0);
	}

	/** @return true if the arm in front of the own eyes was drawn as a bone */
	public static boolean hand(ModelPart arm, PoseStack pose, SubmitNodeCollector out, int light) {
		if (!on()) return false;
		part(arm.getInitialPose().x() > 0 ? "left_arm" : "right_arm", arm, pose, out, light, OverlayTexture.NO_OVERLAY, 0);
		return true;
	}
}
