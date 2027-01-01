package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** The eight legs of the spider of the game, straight and square as they are, on the back of a player. */
final class SpiderLegs {
	private static final Identifier SKIN = Identifier.withDefaultNamespace("textures/entity/spider/spider.png");
	/** From the shoulders down: height on the back, how far down it points, how far back. */
	private static final float[][] PAIRS = {{1.6F, -0.85F, 0.5F}, {3.8F, -0.35F, 0.32F}, {6, 0.15F, 0.32F}, {8.2F, 0.62F, 0.5F}};
	private static ModelPart right, left;

	private SpiderLegs() {
	}

	private static ModelPart leg(boolean mirror) {
		MeshDefinition mesh = new MeshDefinition();
		mesh.getRoot().addOrReplaceChild("leg", CubeListBuilder.create().texOffs(18, 0).mirror(mirror).addBox(mirror ? -1 : -15, -1, -1, 16, 2, 2), PartPose.ZERO);
		return LayerDefinition.create(mesh, 64, 32).bakeRoot();
	}

	/** Expects to stand at the top of the body. @param g 1 when they are fully grown */
	static void draw(PoseStack pose, SubmitNodeCollector out, int light, float g, GeneBody.Mood m) {
		if (right == null) {
			right = leg(false);
			left = leg(true);
		}
		float walk = Math.min(1, m.step());
		for (int i = 0; i < PAIRS.length; i++) for (int side = -1; side <= 1; side += 2) {
			float[] p = PAIRS[i];
			// Like the spider walks: neighbours take turns. At rest they only breathe a little.
			float beat = m.time() * 0.67F + i * Mth.HALF_PI + (side > 0 ? Mth.PI : 0);
			float swing = 0.35F * walk * Mth.cos(beat) + 0.05F * Mth.sin(m.time() * 0.09F + i * 1.7F + side), lift = 0.3F * walk * Math.abs(Mth.sin(beat / 2)) + 0.05F * Mth.sin(m.time() * 0.07F + i * 2.3F);
			pose.pushPose();
			pose.translate(side * 1.2F / 16, p[0] / 16, 2.6F / 16);
			pose.rotate(Axis.ZP.rotation(side * (p[1] - lift)));
			pose.rotate(Axis.YP.rotation(-side * (p[2] + swing)));
			pose.scale(g, Math.min(1, g), Math.min(1, g));
			out.submitModelPart(side < 0 ? right : left, pose, RenderTypes.entityCutout(SKIN), light, OverlayTexture.NO_OVERLAY, null);
			pose.popPose();
		}
	}
}
