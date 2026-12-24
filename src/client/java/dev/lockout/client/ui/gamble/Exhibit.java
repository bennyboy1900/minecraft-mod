package dev.lockout.client.ui.gamble;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.Lockout;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector2f;

import java.util.function.Consumer;

/** Real models inside of a flat screen: the crates and the rocket. The pictures of the crates come from tools/make_cases.py, which knows the same boxes. */
public final class Exhibit extends PictureInPictureRenderer<Exhibit.State> {
	/** @param crate id of a crate, or empty for an item */
	public record State(String crate, ItemStack item, float yaw, float pitch, float roll, float open, int x0, int y0, int x1, int y1, float scale, ScreenRectangle bounds) implements PictureInPictureRenderState {
		@Override
		public ScreenRectangle scissorArea() {
			return null;
		}
	}

	private static final float ROOM = 1.8F;

	private final ModelPart body = bake(root -> {
		part(root, "body", 0, 0, -9, -10, -7, 18, 10, 14);
		for (int i = 0; i < 4; i++) part(root, "post_" + i, 64, 0, i % 2 == 0 ? -10 : 7, -10.5F, i < 2 ? -8 : 5, 3, 11, 3);
		part(root, "handle_1", 80, 0, 9, -7, -3, 1, 3, 6);
		part(root, "handle_2", 80, 0, -10, -7, -3, 1, 3, 6);
	});
	/** Everything that moves with the lid, as seen from the hinge. */
	private final ModelPart lid = bake(root -> {
		part(root, "lid", 0, 24, -9, -6, -14, 18, 6, 14);
		part(root, "band_1", 64, 16, -8, -6.5F, -14.5F, 3, 7, 15);
		part(root, "band_2", 64, 16, 5, -6.5F, -14.5F, 3, 7, 15);
		part(root, "lock", 64, 40, -2.5F, -3, -15.5F, 5, 7, 2);
		part(root, "gem", 80, 40, -1.5F, -1.5F, -16.2F, 3, 3, 1);
	});
	/** Crystals of the noble crates, all on the lid. */
	private final ModelPart crystals = bake(root -> {
		tilted(root, "a", -1, -12, -8, 0.05F, 0.1F);
		tilted(root, "b", -3.6F, -10.5F, -7, -0.1F, -0.5F);
		tilted(root, "c", 1.6F, -10.8F, -6.5F, 0.1F, 0.45F);
		tilted(root, "d", -0.6F, -10, -4.5F, -0.5F, 0.1F);
		tilted(root, "e", -0.4F, -10, -10.5F, 0.5F, -0.1F);
	});
	private final ModelPart horns = bake(root -> {
		tilted(root, "a", -9.5F, -10, -8, 0, -0.75F);
		tilted(root, "b", -12.5F, -14.5F, -8, 0, -0.15F);
		tilted(root, "c", 7.5F, -10, -8, 0, 0.75F);
		tilted(root, "d", 10.5F, -14.5F, -8, 0, 0.15F);
	});

	public static void init() {
		PictureInPictureRendererRegistry.register(context -> new Exhibit());
	}

	private static ModelPart bake(Consumer<PartDefinition> build) {
		MeshDefinition mesh = new MeshDefinition();
		build.accept(mesh.getRoot());
		return LayerDefinition.create(mesh, 128, 64).bakeRoot();
	}

	private static void part(PartDefinition root, String name, int u, int v, float x, float y, float z, int w, int h, int d) {
		root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d), PartPose.ZERO);
	}

	private static void tilted(PartDefinition root, String name, float x, float y, float z, float pitch, float roll) {
		root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(96, 0).addBox(-1, -7, -1, 2, 7, 2), PartPose.offsetAndRotation(x + 1, y + 6, z + 1, pitch, 0, roll));
	}

	/** @param size edge of the picture, in the units of the current pose */
	private static void add(GuiGraphicsExtractor g, String crate, ItemStack item, float x, float y, float size, float scale, float yaw, float pitch, float roll, float open) {
		Vector2f a = g.pose().transformPosition(x - size / 2, y - size / 2, new Vector2f()), b = g.pose().transformPosition(x + size / 2, y + size / 2, new Vector2f());
		int x0 = Math.round(a.x), y0 = Math.round(a.y), x1 = Math.round(b.x), y1 = Math.round(b.y);
		if (x1 - x0 < 2 || y1 - y0 < 2) return;
		g.guiRenderState.addPicturesInPictureState(new State(crate, item, yaw, pitch, roll, open, x0, y0, x1, y1, (x1 - x0) * scale, new ScreenRectangle(x0, y0, x1 - x0, y1 - y0)));
	}

	/**
	 * The picture is wider than the crate needs, otherwise its edge would cut off an open lid, crystals and horns.
	 *
	 * @param size edge of the place for the closed crate
	 * @param open 0 to 1
	 */
	public static void crate(GuiGraphicsExtractor g, String crate, float x, float y, float size, float yaw, float pitch, float open) {
		add(g, crate, ItemStack.EMPTY, x, y, size * ROOM, 0.47F / ROOM, yaw, pitch, 0, open);
	}

	/** @param roll in the plane of the screen, clockwise */
	public static void item(GuiGraphicsExtractor g, ItemStack item, float x, float y, float size, float yaw, float roll) {
		add(g, "", item, x, y, size, 0.66F, yaw, 0, roll, 0);
	}

	@Override
	public Class<State> getRenderStateClass() {
		return State.class;
	}

	@Override
	protected float getTranslateY(int height, int guiScale) {
		return height / 2F;
	}

	@Override
	protected void renderToTexture(State s, PoseStack pose, SubmitNodeCollector out) {
		Minecraft client = Minecraft.getInstance();
		int light = LightCoordsUtil.FULL_BRIGHT;
		if (s.crate.isEmpty()) {
			client.gameRenderer.lighting().setupFor(Lighting.Entry.ITEMS_FLAT);
			ItemStackRenderState state = new ItemStackRenderState();
			client.getItemModelResolver().updateForTopItem(state, s.item, ItemDisplayContext.NONE, client.level, null, 0);
			pose.rotateDegrees(Axis.ZP, s.roll);
			pose.rotateDegrees(Axis.XP, 180);
			pose.rotateDegrees(Axis.YP, s.yaw);
			state.submit(pose, out, light, OverlayTexture.NO_OVERLAY, 0);
			return;
		}
		client.gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
		var type = RenderTypes.entityCutout(Identifier.fromNamespaceAndPath(Lockout.MOD_ID, "textures/entity/case_" + s.crate + ".png"));
		pose.rotateDegrees(Axis.XP, s.pitch);
		pose.rotateDegrees(Axis.YP, s.yaw);
		pose.translate(0, 0.62F, 0);
		out.submitModelPart(body, pose, type, light, OverlayTexture.NO_OVERLAY, null);
		pose.translate(0, -10 / 16F, 7 / 16F);
		pose.rotateDegrees(Axis.XP, -78 * s.open);
		out.submitModelPart(lid, pose, type, light, OverlayTexture.NO_OVERLAY, null);
		if (s.crate.equals("emerald") || s.crate.equals("diamond")) out.submitModelPart(crystals, pose, type, light, OverlayTexture.NO_OVERLAY, null);
		if (s.crate.equals("netherite")) out.submitModelPart(horns, pose, type, light, OverlayTexture.NO_OVERLAY, null);
	}

	@Override
	protected String getTextureLabel() {
		return "lockout exhibit";
	}
}
