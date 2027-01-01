package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.events.Phase;
import dev.lockout.events.Shape;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Players in the body of a monster: the monster from the game, with the face of the player. */
public final class Morphs {
	/** Everything the picture needs, taken down while the player is still at hand. */
	private record Look(String kind, int id, float puff, float squash, float charge, ItemStack load, boolean digging, float duck, int phase) {
	}

	private static final class Motion {
		private float puff, puffBefore, puffSpeed;
		private float squash, squashBefore, squashSpeed;
		private float charge, chargeBefore;
		private float duck, duckBefore;
		private final Map<String, Float> played = new HashMap<>();
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:morph");
	private static final Map<Integer, Motion> MOTIONS = new HashMap<>();
	private static final Map<ModelLayerLocation, ModelPart> PARTS = new HashMap<>();
	private static final int FULL = LightCoordsUtil.FULL_BRIGHT;
	private static final ModelPart HEAD = own(root -> {
		root.addOrReplaceChild("skull", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -4, -4, 8, 8, 8), PartPose.ZERO);
		root.addOrReplaceChild("hat", CubeListBuilder.create().texOffs(32, 0).addBox(-4, -4, -4, 8, 8, 8, new CubeDeformation(0.5F)), PartPose.ZERO);
	});
	/** Single pieces of a skin, centred, to be stretched over something else. */
	private static final ModelPart TORSO = own(root -> root.addOrReplaceChild("a", CubeListBuilder.create().texOffs(16, 16).addBox(-4, -6, -2, 8, 12, 4).texOffs(16, 32).addBox(-4, -6, -2, 8, 12, 4, new CubeDeformation(0.2F)), PartPose.ZERO));
	private static final ModelPart ARM = own(root -> root.addOrReplaceChild("a", CubeListBuilder.create().texOffs(40, 16).addBox(-2, -6, -2, 4, 12, 4).texOffs(40, 32).addBox(-2, -6, -2, 4, 12, 4, new CubeDeformation(0.2F)), PartPose.ZERO));
	private static final ModelPart LEG = own(root -> root.addOrReplaceChild("a", CubeListBuilder.create().texOffs(0, 16).addBox(-2, -6, -2, 4, 12, 4).texOffs(0, 32).addBox(-2, -6, -2, 4, 12, 4, new CubeDeformation(0.2F)), PartPose.ZERO));

	private static boolean jumpHeld;
	private static boolean inside;
	private static int shooting;

	private Morphs() {
	}

	private static ModelPart own(Consumer<PartDefinition> build) {
		MeshDefinition mesh = new MeshDefinition();
		build.accept(mesh.getRoot());
		return LayerDefinition.create(mesh, 64, 64).bakeRoot();
	}

	private static ModelPart model(ModelLayerLocation layer) {
		return PARTS.computeIfAbsent(layer, l -> Minecraft.getInstance().getEntityModels().bakeLayer(l));
	}

	static void clear() {
		MOTIONS.clear();
		PARTS.clear();
		Loose.clear();
		inside = false;
		shooting = 0;
		Phase.clear(true);
	}

	// ------------------------------------------------------------------ who is what

	/** @return the body of this player, or null for the own one */
	public static String kind(Entity entity) {
		// The copies of an illusionist are puppets.
		if (!(entity instanceof net.minecraft.world.entity.Avatar) || !ClientMatch.present || !ClientMatch.isEvents()) return null;
		for (EventView.Live live : EventView.live()) {
			if (!live.id().startsWith("be_") || !EventView.active(live.id())) continue;
			if (live.id().equals("be_creeper")) return "creeper";
			String kind = live.data().getCompoundOrEmpty("bodies").getStringOr(Integer.toString(entity.getId()), "");
			if (!kind.isEmpty()) return kind;
		}
		return null;
	}

	private static BlockState load(Entity entity) {
		for (EventView.Live live : EventView.live()) {
			int id = live.data().getCompoundOrEmpty("loads").getIntOr(Integer.toString(entity.getId()), 0);
			if (id != 0) return Block.stateById(id);
		}
		return null;
	}

	/** Which part of a skeleton that has thrown its head this player is right now. */
	private static int phase(Entity entity) {
		for (EventView.Live live : EventView.live()) {
			int phase = live.data().getCompoundOrEmpty("heads").getIntOr(Integer.toString(entity.getId()), 0);
			if (phase != 0) return phase;
		}
		return 0;
	}

	/** A head without arms has nothing to hold. */
	public static boolean armless() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null && "headless".equals(kind(player)) && phase(player) != 0;
	}

	static boolean accept(String what, CompoundTag tag) {
		if (!what.equals("form")) return false;
		Loose.accept(tag);
		Motion m = MOTIONS.computeIfAbsent(tag.getIntOr("entity", -1), i -> new Motion());
		String anim = tag.getStringOr("anim", "");
		m.played.put(anim, EventView.now());
		if (anim.equals("squish")) m.squashSpeed = -0.42F;
		if (anim.equals("eat")) m.squashSpeed = 0.3F;
		if (anim.equals("burst")) {
			m.puffSpeed += 0.35F;
			near(tag, 0.7F);
		}
		if (anim.equals("boom")) near(tag, 1.2F);
		return true;
	}

	private static void near(CompoundTag tag, float strength) {
		Entity who = Minecraft.getInstance().level.getEntity(tag.getIntOr("entity", -1));
		if (who != null && who.distanceTo(Minecraft.getInstance().player) < 14) EventCamera.shake(strength);
	}

	/** Ticks since an animation began, or a lot. */
	private static float since(int id, String anim) {
		Motion m = MOTIONS.get(id);
		return m == null ? 1000 : EventView.now() - m.played.getOrDefault(anim, -1000F);
	}

	static void tick() {
		var level = Minecraft.getInstance().level;
		if (level == null) return;
		for (AbstractClientPlayer p : level.players()) {
			String kind = kind(p);
			if (kind == null) {
				if (MOTIONS.remove(p.getId()) != null) Shape.become(p, null);
				continue;
			}
			Motion m = MOTIONS.computeIfAbsent(p.getId(), i -> new Motion());
			boolean down = p.isShiftKeyDown() || p.isCrouching();
			m.puffBefore = m.puff;
			m.puffSpeed = (m.puffSpeed + ((down ? 1 : 0) - m.puff) * 0.3F) * 0.66F;
			m.puff += m.puffSpeed;
			m.squashBefore = m.squash;
			float goal = p.onGround() ? 0 : (float) Math.clamp((p.getY() - p.yo) * 0.55, -0.25, 0.35);
			m.squashSpeed = (m.squashSpeed + (goal - m.squash) * 0.35F) * 0.72F;
			m.squash += m.squashSpeed;
			// The body gets the measurements of what is drawn, exactly like on the server.
			Shape.become(p, switch (kind) {
				case "puffer" -> m.puff > 0.55F ? "ball" : null;
				case "headless" -> switch (phase(p)) {
					case 0 -> null;
					case 3 -> "bones";
					default -> "skull";
				};
				default -> kind;
			});
			m.duckBefore = m.duck;
			m.duck += ((p.hasPose(net.minecraft.world.entity.Pose.SWIMMING) ? 1 : 0) - m.duck) * 0.4F;
			m.chargeBefore = m.charge;
			m.charge = down ? Math.min(1, m.charge + 1 / 24F) : Math.max(0, m.charge - 0.12F);
		}
	}

	/** While the entity is still known. */
	public static void extract(Entity entity, EntityRenderState state) {
		String kind = kind(entity);
		if (kind == null) {
			state.setData(LOOK, null);
			return;
		}
		Motion m = MOTIONS.getOrDefault(entity.getId(), new Motion());
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		BlockState load = kind.equals("enderman") || kind.equals("sulfur") ? load(entity) : null;
		boolean dig = kind.equals("silverfish") && entity.level().getBlockState(BlockPos.containing(entity.getX(), entity.getY() + 0.4, entity.getZ())).isSolidRender();
		state.setData(LOOK, new Look(kind, entity.getId(), Math.max(0, Mth.lerp(partial, m.puffBefore, m.puff)), Mth.lerp(partial, m.squashBefore, m.squash), Mth.lerp(partial, m.chargeBefore, m.charge),
				load == null ? ItemStack.EMPTY : new ItemStack(load.getBlock()), dig, Mth.lerp(partial, m.duckBefore, m.duck), kind.equals("headless") ? phase(entity) : 0));
		if (kind.equals("ghast") || kind.equals("blaze") || kind.equals("wither")) {
			// Whoever flies does not run.
			if (state instanceof LivingEntityRenderState living) living.walkAnimationSpeed = 0;
		}
	}

	/** Something moves: that is all a warden needs to know. */
	public static int aura(Entity entity) {
		Minecraft client = Minecraft.getInstance();
		if (entity == client.player || !"warden".equals(kind(client.player)) || !(entity instanceof LivingEntity e)) return 0;
		boolean moves = e.position().distanceToSqr(e.xo, e.yo, e.zo) > 0.0004 || Math.abs(e.yHeadRot - e.yHeadRotO) > 1.5F || e.isSwinging() || e.hurtTime > 0;
		if (moves) NOTICED.put(e.getId(), EventView.now());
		float ago = EventView.now() - NOTICED.getOrDefault(e.getId(), -1000F);
		return ago > 16 ? 0 : Style.mix(0xFF0A3A46, 0xFF3DF0FF, Math.max(0, 1 - ago / 16));
	}

	private static final Map<Integer, Float> NOTICED = new HashMap<>();

	public static boolean is(LivingEntityRenderState state) {
		Look look = state.getData(LOOK);
		return look != null && !(look.kind.equals("puffer") && look.puff < 0.04F);
	}

	// ------------------------------------------------------------------ drawing

	private record Brush(PoseStack pose, SubmitNodeCollector out, int light, int overlay, Identifier skin) {
		void part(ModelPart part, RenderType type, int color, int light, Consumer<ModelPart> set) {
			out.submitCustomGeometry(pose, type, (p, buffer) -> {
				PoseStack stack = new PoseStack();
				stack.last().set(p);
				// The same model serves everybody, so it is put into position right before it is drawn.
				part.getAllParts().forEach(ModelPart::resetPose);
				set.accept(part);
				part.render(stack, buffer, light, overlay, color);
			});
		}

		void part(ModelPart part, String texture, Consumer<ModelPart> set) {
			part(part, RenderTypes.entityCutout(texture(texture)), -1, light, set);
		}

		/** Head of the player around a point, in pixels of the model. */
		void head(float x, float y, float z, float size, float yaw, float pitch, float roll, int color, int light) {
			pose.pushPose();
			pose.translate(x / 16, y / 16, z / 16);
			pose.scale(size, size, size);
			part(HEAD, RenderTypes.entityCutout(skin), color, light, r -> r.setRotation(pitch * Mth.DEG_TO_RAD, yaw * Mth.DEG_TO_RAD, roll * Mth.DEG_TO_RAD));
			pose.popPose();
		}

		void piece(ModelPart part, float x, float y, float z, float sx, float sy, float sz, float rx, float ry, float rz, int color) {
			pose.pushPose();
			pose.translate(x / 16, y / 16, z / 16);
			part(part, RenderTypes.entityCutout(skin), color, light, r -> {
				r.setRotation(rx, ry, rz);
				r.xScale = sx;
				r.yScale = sy;
				r.zScale = sz;
			});
			pose.popPose();
		}
	}

	private static Identifier texture(String path) {
		return Identifier.withDefaultNamespace("textures/entity/" + path + ".png");
	}

	/** Called where the game would draw the model of the player. Feet are at 24 pixels, up is negative. */
	public static void draw(LivingEntityRenderState state, PoseStack pose, SubmitNodeCollector out, int overlay) {
		Look look = state.getData(LOOK);
		if (look == null || !(state instanceof AvatarRenderState s)) return;
		Brush b = new Brush(pose, out, state.lightCoords, overlay, s.skin.body().texturePath());
		pose.pushPose();
		if (look.duck > 0.01F) {
			// Too big for this gap: thinner and lower, until it fits.
			switch (look.kind) {
				case "ghast", "wither" -> scale(pose, 1 - 0.55F * look.duck, 1 - 0.25F * look.duck);
				case "enderman", "warden" -> scale(pose, 1 - 0.15F * look.duck, 1 - 0.24F * look.duck);
				case "slime", "sulfur", "puffer" -> scale(pose, 1 - 0.6F * look.duck, 1);
				default -> {
				}
			}
		}
		switch (look.kind) {
			case "enderman" -> enderman(b, s, look);
			case "ghast" -> ghast(b, s, look);
			case "warden" -> warden(b, s, look);
			case "puffer" -> puffer(b, s, look);
			case "slime" -> slime(b, s, look);
			case "silverfish" -> silverfish(b, s, look);
			case "blaze" -> blaze(b, s, look);
			case "mage" -> mage(b, s, look);
			case "wither" -> wither(b, s, look);
			case "illusionist" -> illusionist(b, s, look);
			case "headless" -> headless(b, s, look);
			case "sulfur" -> sulfur(b, s, look);
			case "witch" -> witch(b, s, look);
			default -> creeper(b, s, look);
		}
		pose.popPose();
	}

	/** Makes everything smaller or bigger without lifting the feet off the ground. */
	private static void scale(PoseStack pose, float xz, float y) {
		pose.translate(0, 1.5F * (1 - y), 0);
		pose.scale(xz, y, xz);
	}

	private static void legs(ModelPart root, LivingEntityRenderState s, float most, String... names) {
		for (int i = 0; i < names.length; i++) root.getChild(names[i]).xRot = Mth.cos(s.walkAnimationPos * 0.6662F + (i % 2 == 0 ? 0 : Mth.PI)) * 1.4F * s.walkAnimationSpeed * most;
	}

	private static void enderman(Brush b, AvatarRenderState s, Look look) {
		scale(b.pose, 0.86F, 0.86F);
		boolean carries = !look.load.isEmpty();
		float hurl = Math.max(0, 1 - since(look.id, "throw") / 9);
		float reach = carries ? -0.75F : 0;
		Consumer<ModelPart> set = r -> {
			// The eyes use the same model and leave it without limbs.
			r.getAllParts().forEach(p -> p.visible = true);
			r.getChild("head").visible = false;
			legs(r, s, 0.45F, "right_leg", "left_leg");
			for (String arm : new String[]{"right_arm", "left_arm"}) {
				ModelPart a = r.getChild(arm);
				a.xRot = reach - hurl * 2.6F * Mth.sin(hurl * Mth.PI) + (carries ? 0 : Mth.cos(s.walkAnimationPos * 0.6662F + (arm.startsWith("r") ? Mth.PI : 0)) * 0.5F * s.walkAnimationSpeed);
				a.zRot = (arm.startsWith("r") ? 1 : -1) * (carries ? 0.05F : 0.03F + 0.03F * Mth.sin(s.ageInTicks * 0.07F));
			}
		};
		b.part(model(ModelLayers.ENDERMAN), "enderman/enderman", set);
		float shiver = carries ? Mth.sin(s.ageInTicks * 2.2F) * 0.25F : 0;
		b.head(shiver, -18, 0, 1, s.yRot, s.xRot, 0, 0xFFB8A8C8, b.light);
		// The eyes of the game on the face of the player.
		b.pose.pushPose();
		b.pose.translate(shiver / 16, -18 / 16F, 0);
		b.part(model(ModelLayers.ENDERMAN), RenderTypes.eyes(texture("enderman/enderman_eyes")), -1, FULL, r -> {
			for (String name : new String[]{"body", "right_arm", "left_arm", "right_leg", "left_leg"}) r.getChild(name).visible = false;
			ModelPart head = r.getChild("head");
			head.visible = true;
			head.setPos(0, 0, 0);
			head.setRotation(s.xRot * Mth.DEG_TO_RAD, s.yRot * Mth.DEG_TO_RAD, 0);
			head.xScale = head.yScale = head.zScale = 1.14F;
			// The cube sits above its joint, the face sits around it.
			head.y = 4.6F;
		});
		b.pose.popPose();
		if (carries) {
			b.pose.pushPose();
			b.pose.scale(1, -1, -1);
			World3D.part(b.pose, b.out, look.load, 0, 0.02F + Mth.sin(s.ageInTicks * 0.1F) * 0.02F, 1.05F, 0.8F, 0.8F, 0.8F, b.light);
			b.pose.popPose();
		}
	}

	private static void ghast(Brush b, AvatarRenderState s, Look look) {
		float shot = since(look.id, "shoot");
		float blow = shot < 12 ? Mth.sin(shot / 12 * Mth.PI) : 0;
		float bob = Mth.sin(s.ageInTicks * 0.12F) * 0.09F;
		b.pose.translate(0, bob, 0);
		b.pose.rotateDegrees(com.mojang.math.Axis.XP, s.xRot * 0.35F);
		b.pose.pushPose();
		// The model of the game is four and a half blocks wide.
		float k = 0.4F, body = 16 * 4.5F * k;
		b.pose.translate(0, 0.6F - 1.5F * k, 0);
		b.pose.scale(k * (1 + blow * 0.12F), k * (1 - blow * 0.08F), k * (1 - blow * 0.18F));
		b.part(model(ModelLayers.GHAST), shot < 14 ? "ghast/ghast_shooting" : "ghast/ghast", r -> {
			for (int i = 0; i < 9; i++) {
				ModelPart arm = r.getChild(net.minecraft.client.model.geom.PartNames.tentacle(i));
				arm.xRot = 0.25F * Mth.sin(s.ageInTicks * 0.3F + i) + 0.4F - blow * 0.8F;
				arm.zRot = 0.14F * Mth.sin(s.ageInTicks * 0.23F + i * 2);
			}
		});
		b.pose.popPose();
		// The front is the face of the player, as wide as the whole body.
		float half = body / 2 / 16;
		b.out.submitCustomGeometry(b.pose, RenderTypes.entityCutout(b.skin), (p, v) -> {
			float z = -half * (1 - blow * 0.18F) - 0.012F, w = half * (1 + blow * 0.12F) * 0.995F, y0 = CENTER - half * (1 - blow * 0.08F), y1 = CENTER + half * (1 - blow * 0.08F);
			face(p, v, -w, y0, w, y1, z, 8, 8, 16, 16, b.light, b.overlay);
			face(p, v, -w, y0, w, y1, z - 0.02F, 40, 8, 48, 16, b.light, b.overlay);
		});
	}

	/** Height of the middle of the ghast in the pose of the player. */
	private static final float CENTER = -0.12F;

	private static void face(PoseStack.Pose p, VertexConsumer v, float x0, float y0, float x1, float y1, float z, float u0, float v0, float u1, float v1, int light, int overlay) {
		vertex(p, v, x0, y1, z, u0, v1, light, overlay);
		vertex(p, v, x1, y1, z, u1, v1, light, overlay);
		vertex(p, v, x1, y0, z, u1, v0, light, overlay);
		vertex(p, v, x0, y0, z, u0, v0, light, overlay);
	}

	private static void vertex(PoseStack.Pose p, VertexConsumer v, float x, float y, float z, float tu, float tv, int light, int overlay) {
		v.addVertex(p, x, y, z).setColor(-1).setUv(tu / 64, tv / 64).setOverlay(overlay).setLight(light).setNormal(p, 0, 0, -1);
	}

	private static void warden(Brush b, AvatarRenderState s, Look look) {
		scale(b.pose, 0.78F, 0.78F);
		float boom = Math.max(0, 1 - since(look.id, "boom") / 10), charge = look.charge, sway = Mth.sin(s.ageInTicks * 0.1F);
		Consumer<ModelPart> set = r -> {
			ModelPart bone = r.getChild("bone"), body = bone.getChild("body"), head = body.getChild("head");
			legs(bone, s, 0.7F, "right_leg", "left_leg");
			body.xRot = 0.04F * sway - charge * 0.45F + boom * 0.75F + 0.12F * s.walkAnimationSpeed;
			body.zRot = Mth.cos(s.walkAnimationPos * 0.6662F) * 0.12F * s.walkAnimationSpeed;
			head.skipDraw = true;
			head.xRot = s.xRot * Mth.DEG_TO_RAD - body.xRot;
			head.yRot = s.yRot * Mth.DEG_TO_RAD;
			float flutter = Mth.cos(s.ageInTicks * (charge > 0.05F ? 2.4F : 0.25F)) * (0.15F + charge * 0.4F);
			head.getChild("left_tendril").xRot = flutter;
			head.getChild("right_tendril").xRot = -flutter;
			float swing = s.swingAnimation > 0 ? Mth.sin(s.swingAnimation * Mth.PI) : 0;
			body.getChild("right_arm").xRot = Mth.cos(s.walkAnimationPos * 0.6662F + Mth.PI) * 0.8F * s.walkAnimationSpeed + charge * 0.7F - boom * 1.3F - swing * 1.9F;
			body.getChild("left_arm").xRot = Mth.cos(s.walkAnimationPos * 0.6662F) * 0.8F * s.walkAnimationSpeed + charge * 0.7F - boom * 1.3F - swing * 1.9F;
			body.getChild("right_arm").zRot = charge * 0.5F;
			body.getChild("left_arm").zRot = -charge * 0.5F;
		};
		ModelPart warden = model(ModelLayers.WARDEN);
		b.part(warden, "warden/warden", set);
		b.part(warden, RenderTypes.entityTranslucentEmissive(texture("warden/warden_bioluminescent_layer")), -1, FULL, set);
		float beat = Math.max(0, Mth.cos(s.ageInTicks * (charge > 0.05F ? 0.6F : 0.22F)));
		b.part(warden, RenderTypes.entityTranslucentEmissive(texture("warden/warden_heart")), Style.alpha(-1, Math.max(beat, charge)), FULL, set);
		b.part(warden, RenderTypes.entityTranslucentEmissive(texture("warden/warden_pulsating_spots_1")), Style.alpha(-1, 0.25F + 0.6F * Math.max(beat, charge)), FULL, set);
		// Twice as big as usual, right between the feelers.
		float lean = 0.04F * sway - charge * 0.45F + boom * 0.75F + 0.12F * s.walkAnimationSpeed;
		float up = 21;
		b.head(0, 24 - 21 - Mth.cos(lean) * up, -Mth.sin(lean) * up, 1.95F, s.yRot, s.xRot, sway * 2, 0xFF9CC4CC, b.light);
	}

	/** The skin blown up into a ball: the upper half is the head, the lower half the shirt. */
	private static void puffer(Brush b, AvatarRenderState s, Look look) {
		float t = Math.min(1.35F, look.puff), size = 0.42F + 0.95F * t;
		float wobble = Mth.sin(s.ageInTicks * 0.9F) * 0.03F * t;
		float y = 1.5F - size * 0.98F;
		b.pose.translate(0, y, 0);
		b.pose.rotateDegrees(com.mojang.math.Axis.ZP, Mth.sin(s.ageInTicks * 0.13F) * 7 * t);
		b.pose.pushPose();
		b.pose.scale(size * (1 + wobble), size * (1 - wobble), size * (1 + wobble));
		b.out.submitCustomGeometry(b.pose, RenderTypes.entityCutout(b.skin), (p, v) -> {
			ball(p, v, 1, b.light, b.overlay, false);
			ball(p, v, 1.035F, b.light, b.overlay, true);
		});
		b.pose.popPose();
		// Arms and legs are only stumps, they flap helplessly.
		float flap = Mth.sin(s.ageInTicks * 1.1F) * 0.5F * t, limb = 0.75F + 0.35F * t;
		for (int side = -1; side <= 1; side += 2) {
			b.piece(ARM, side * size * 16 * 1.02F, -1, 0, limb, 0.6F, limb, 0, 0, side * (-1.25F + flap), -1);
			b.piece(LEG, side * size * 6.5F, size * 15.5F, 0, limb, 0.42F, limb, flap * 0.5F * side, 0, side * -0.25F, -1);
		}
		// Spines come out of the ball as it grows.
		if (t < 0.15F) return;
		float r = size, sharp = Math.min(1, t) * 0.34F;
		b.out.submitCustomGeometry(b.pose, RenderTypes.entityCutout(texture("fish/pufferfish")), (p, v) -> {
			int n = 46;
			for (int i = 0; i < n; i++) {
				double h = 1 - 2 * (i + 0.5) / n, a = i * 2.399963, ring = Math.sqrt(1 - h * h);
				Vec3 dir = new Vec3(Math.cos(a) * ring, h, Math.sin(a) * ring);
				// Not in the middle of the face.
				if (dir.z < -0.75 && dir.y < 0.45 && dir.y > -0.75) continue;
				spine(p, v, dir, r, sharp, b.light, b.overlay);
			}
		});
	}

	private static void spine(PoseStack.Pose p, VertexConsumer v, Vec3 dir, float r, float length, int light, int overlay) {
		Vec3 side = dir.cross(Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize(), other = dir.cross(side);
		Vec3 base = dir.scale(r * 0.97), tip = dir.scale(r + length);
		Vec3[] corners = {base.add(side.scale(0.07)), base.add(other.scale(0.07)), base.subtract(side.scale(0.07)), base.subtract(other.scale(0.07))};
		for (int i = 0; i < 4; i++) {
			Vec3 a = corners[i], c = corners[(i + 1) % 4], n = a.add(c).scale(0.5).subtract(base).normalize();
			Vec3[] quad = {a, c, tip, tip};
			for (int k = 0; k < 4; k++) v.addVertex(p, (float) quad[k].x, (float) quad[k].y, (float) quad[k].z).setColor(k > 1 ? 0xFFFFF0B0 : 0xFFE8A030).setUv(12.5F / 32, 8.5F / 32).setOverlay(overlay).setLight(light).setNormal(p, (float) n.x, (float) n.y, (float) n.z);
		}
	}

	private static void ball(PoseStack.Pose p, VertexConsumer v, float r, int light, int overlay, boolean hat) {
		int around = 32, down = 16;
		for (int i = 0; i < down; i++) for (int k = 0; k < around; k++) {
			float[][] corners = {{k, i}, {k + 1, i}, {k + 1, i + 1}, {k, i + 1}};
			for (float[] c : corners) {
				double lon = c[0] / around * Math.PI * 2, lat = c[1] / down * Math.PI;
				float x = (float) (Math.sin(lat) * Math.sin(lon)), y = (float) -Math.cos(lat), z = (float) (Math.sin(lat) * Math.cos(lon));
				// The skin starts at the back. A head goes right, front, left, back, and so does a shirt.
				float turn = c[0] / around, part = c[1] / down;
				float tu, tv;
				boolean top = i < down * 0.62F;
				if (top) {
					float strip = (turn * 32 + 28) % 32;
					if (c[0] == k + 1 && strip == 0) strip = 32;
					tu = (hat ? 32 : 0) + strip;
					tv = 8 + 8 * Math.min(1, part / 0.625F);
				} else {
					float strip = (turn * 24 + 20) % 24;
					if (c[0] == k + 1 && strip == 0) strip = 24;
					tu = 16 + strip;
					tv = (hat ? 36 : 20) + 11.9F * (part - 0.625F) / 0.375F;
				}
				v.addVertex(p, x * r, y * r, z * r).setColor(-1).setUv(tu / 64, tv / 64).setOverlay(overlay).setLight(light).setNormal(p, x, y, z);
			}
		}
	}

	private static void slime(Brush b, AvatarRenderState s, Look look) {
		float tall = 1 + look.squash, wide = 1 / Mth.sqrt(Math.max(0.3F, tall));
		scale(b.pose, wide, Math.max(0.35F, tall));
		// Two blocks high like a player, so the crown of the head stays inside.
		float k = 3.5F;
		float jelly = Mth.sin(s.ageInTicks * 0.35F) * 0.04F;
		b.head(0, 24 - 14 + jelly * 10, 0, 2.05F * (1 + jelly), s.yRot * 0.6F, s.xRot * 0.5F, Mth.sin(s.ageInTicks * 0.2F) * 4, 0xFFE0FFD8, FULL);
		b.pose.pushPose();
		b.pose.translate(0, 1.5F * (1 - k), 0);
		b.pose.scale(k, k, k);
		RenderType type = RenderTypes.entityTranslucent(texture("slime/slime"));
		b.out.order(1).submitCustomGeometry(b.pose, type, (p, buffer) -> {
			PoseStack stack = new PoseStack();
			stack.last().set(p);
			ModelPart cube = model(ModelLayers.SLIME_OUTER);
			cube.getAllParts().forEach(ModelPart::resetPose);
			cube.render(stack, buffer, b.light, b.overlay, 0xB0FFFFFF);
		});
		b.pose.popPose();
	}

	private static void silverfish(Brush b, AvatarRenderState s, Look look) {
		float k = 2.1F;
		if (look.digging) {
			b.pose.translate(0, 1.2F, 0);
			b.pose.rotateDegrees(com.mojang.math.Axis.XP, s.xRot);
			b.pose.translate(0, -1.2F, 0);
		}
		scale(b.pose, k, k);
		float fast = 0.5F + Math.min(1, s.walkAnimationSpeed) * 1.1F + (look.digging ? 1 : 0);
		b.part(model(ModelLayers.SILVERFISH), "silverfish/silverfish", r -> {
			for (int i = 0; i < 7; i++) {
				ModelPart piece = r.getChild("segment" + i);
				piece.yRot = Mth.cos(s.ageInTicks * 0.9F * fast + i * 0.15F * Mth.PI) * Mth.PI * 0.05F * (1 + Math.abs(i - 2));
				piece.x = Mth.sin(s.ageInTicks * 0.9F * fast + i * 0.15F * Mth.PI) * Mth.PI * 0.2F * Math.abs(i - 2);
			}
		});
		b.head(Mth.sin(s.ageInTicks * 0.9F * fast) * 0.6F, 24 - 3.4F, -5.6F, 0.8F, s.yRot, look.digging ? 0 : s.xRot, 0, -1, b.light);
	}

	private static void blaze(Brush b, AvatarRenderState s, Look look) {
		float shot = since(look.id, "shoot"), open = shot < 16 ? Mth.sin(shot / 16 * Mth.PI) : 0;
		float bob = Mth.sin(s.ageInTicks * 0.15F) * 0.06F;
		b.pose.translate(0, bob, 0);
		b.part(model(ModelLayers.BLAZE), RenderTypes.entityCutout(texture("blaze/blaze")), -1, FULL, r -> {
			r.getChild("head").visible = false;
			for (int i = 0; i < 12; i++) {
				ModelPart rod = r.getChild("part" + i);
				int row = i / 4;
				float turn = row == 0 ? s.ageInTicks * Mth.PI * -0.1F + i : row == 1 ? Mth.PI / 4 + s.ageInTicks * Mth.PI * 0.03F + i - 4 : 0.4712F - s.ageInTicks * Mth.PI * 0.05F + i - 8;
				float far = (row == 0 ? 10 : row == 1 ? 7.5F : 5) + open * 7;
				rod.x = Mth.cos(turn * (1 + open * 0.1F)) * far;
				rod.z = Mth.sin(turn * (1 + open * 0.1F)) * far;
				rod.y = (row == 0 ? -2 : row == 1 ? 3 : 12) + Mth.cos((i * 2 + s.ageInTicks) * 0.25F);
				rod.xRot = open * 0.6F * Mth.sin(turn);
				rod.zRot = open * -0.6F * Mth.cos(turn);
			}
		});
		b.head(0, -1, 0, 1.25F + open * 0.1F, s.yRot, s.xRot, 0, Style.mix(0xFFFFF0C8, 0xFFFFB050, open), FULL);
	}

	private static void mage(Brush b, AvatarRenderState s, Look look) {
		float cast = since(look.id, "cast");
		boolean up = cast < 22;
		float in = up ? Style.easeOut(cast / 4) * Math.min(1, (22 - cast) / 5) : 0;
		b.part(model(ModelLayers.EVOKER), "illager/evoker", r -> {
			r.getAllParts().forEach(p -> p.visible = true);
			r.getChild("head").visible = false;
			r.getChild("arms").visible = !up;
			r.getChild("right_arm").visible = r.getChild("left_arm").visible = up;
			legs(r, s, 0.5F, "right_leg", "left_leg");
			for (int side = -1; side <= 1; side += 2) {
				ModelPart arm = r.getChild(side < 0 ? "right_arm" : "left_arm");
				arm.xRot = Mth.cos(s.ageInTicks * 0.6662F) * 0.25F;
				arm.zRot = side * -2.35F * in;
			}
		});
		b.head(0, -4, 0, 1.02F, s.yRot, s.xRot - in * 14, 0, -1, b.light);
		if (!up) return;
		// Sparks between the raised hands.
		b.pose.pushPose();
		b.pose.scale(1, -1, -1);
		for (int i = 0; i < 6; i++) {
			double a = s.ageInTicks * 0.5 + i * Math.PI / 3;
			Vec3 at = new Vec3(Math.cos(a) * 0.55, 1.05 + Math.sin(a * 1.7) * 0.12, Math.sin(a) * 0.55);
			Glows.dot(b.pose, b.out, at, 0.12F * in, 0xFFB070FF);
		}
		b.pose.popPose();
	}

	/** The bones of a wither, wrapped in the skin of the player, and the same head three times. */
	private static void wither(Brush b, AvatarRenderState s, Look look) {
		float charge = look.charge, boom = Math.max(0, 1 - since(look.id, "boom") / 14);
		float breathe = Mth.cos(s.ageInTicks * 0.1F), shake = charge > 0.1F ? Mth.sin(s.ageInTicks * 3.1F) * charge * 0.6F : 0;
		b.pose.translate(shake / 16, -0.12F + breathe * 0.05F, 0);
		float swell = 1 + charge * 0.14F + boom * 0.25F;
		scale(b.pose, 1.15F * swell, 1.15F * swell);
		int bone = Style.mix(0xFFFFFFFF, 0xFF9AB8FF, charge);
		b.piece(TORSO, 0, 5.5F, 1, 2.9F, 0.42F, 1.05F, 0.12F * breathe, 0, 0, bone);
		float rib = (0.065F + 0.05F * breathe) * Mth.PI;
		b.piece(LEG, 0, 6.9F + Mth.cos(rib) * 5, 1 + Mth.sin(rib) * 5, 0.85F, 0.88F, 0.85F, rib, 0, 0, bone);
		for (int i = 0; i < 3; i++) {
			float down = 2.8F + i * 2.9F;
			b.piece(ARM, 0, 6.9F + Mth.cos(rib) * down, 0.4F + Mth.sin(rib) * down, 0.55F, 1.12F - i * 0.14F, 0.75F, rib, 0, Mth.HALF_PI, bone);
		}
		float tail = (0.265F + 0.1F * breathe) * Mth.PI;
		b.piece(LEG, 0, 6.9F + Mth.cos(rib) * 10 + Mth.cos(tail) * 3, 1 + Mth.sin(rib) * 10 + Mth.sin(tail) * 3, 0.7F, 0.6F, 0.7F, tail, 0, 0, bone);
		for (int i = 0; i < 3; i++) {
			// Order of the shots: right, middle, left.
			float kick = Math.max(0, 1 - since(look.id, "head" + i) / 6);
			float x = i == 1 ? 0 : i == 0 ? -10.5F : 10.5F, y = i == 1 ? -1.2F : 2, size = i == 1 ? 1 : 0.78F;
			float own = i == 1 ? 0 : Mth.sin(s.ageInTicks * 0.11F + i * 2) * 14 * (1 - charge);
			float wild = charge * 9 * Mth.sin(s.ageInTicks * 2.3F + i * 2);
			b.head(x, y, kick * 4, size * (1 + kick * 0.16F), s.yRot + own + wild, s.xRot - kick * 22 - boom * 40, wild, bone, charge > 0.5F ? FULL : b.light);
		}
	}

	private static void creeper(Brush b, AvatarRenderState s, Look look) {
		float charge = look.charge, shiver = 1 + Mth.sin(charge * 100) * charge * 0.01F;
		float swell = charge * charge * charge;
		scale(b.pose, (1 + swell * 0.4F) * shiver, (1 + swell * 0.1F) / shiver);
		boolean white = charge > 0.15F && (int) (charge * 24) % 4 < 2;
		Brush w = white ? new Brush(b.pose, b.out, b.light, OverlayTexture.pack(OverlayTexture.u(0.7F), OverlayTexture.v(false)), b.skin) : b;
		w.part(model(ModelLayers.CREEPER), "creeper/creeper", r -> {
			r.getChild("head").visible = false;
			legs(r, s, 1, "right_hind_leg", "left_hind_leg");
			legs(r, s, 1, "left_front_leg", "right_front_leg");
		});
		w.head(0, 2, 0, 1.02F, s.yRot, s.xRot, 0, white ? -1 : 0xFFC0F0B8, b.light);
	}

	/** What a hand holds, in the same place where the game would put it. */
	private static void held(Brush b, net.minecraft.client.renderer.item.ItemStackRenderState item, float x, float y, float xr, float yr, float zr, boolean left) {
		if (item.isEmpty()) return;
		b.pose.pushPose();
		b.pose.translate(x / 16, y / 16, 0);
		b.pose.rotate(new org.joml.Quaternionf().rotationZYX(zr, yr, xr));
		b.pose.rotateDegrees(com.mojang.math.Axis.XP, -90);
		b.pose.rotateDegrees(com.mojang.math.Axis.YP, 180);
		b.pose.translate((left ? -1 : 1) / 16F, 0.125F, -0.625F);
		item.submit(b.pose, b.out, b.light, OverlayTexture.NO_OVERLAY, 0);
		b.pose.popPose();
	}

	/** How far an arm is raised: swinging, walking, and a bit forward when it carries something. */
	private static float arm(AvatarRenderState s, boolean left, boolean full) {
		boolean main = (s.mainArm == net.minecraft.world.entity.HumanoidArm.LEFT) == left;
		if (draws(s)) return -Mth.HALF_PI + s.xRot * Mth.DEG_TO_RAD;
		float walk = Mth.cos(s.walkAnimationPos * 0.6662F + (left ? 0 : Mth.PI)) * s.walkAnimationSpeed;
		return walk * (full ? 0.4F : 0.9F) - (full ? 0.31F : 0) - (main ? Mth.sin(s.swingAnimation * Mth.PI) * 1.5F : 0);
	}

	/** Both arms up at a drawn bow. */
	private static boolean draws(AvatarRenderState s) {
		var bow = net.minecraft.client.model.HumanoidModel.ArmPose.BOW_AND_ARROW;
		return s.rightArmPose == bow || s.leftArmPose == bow;
	}

	/** The arm without the bow reaches across to the string. */
	private static float across(AvatarRenderState s, boolean left) {
		if (!draws(s) || (s.leftArmPose == net.minecraft.client.model.HumanoidModel.ArmPose.BOW_AND_ARROW) == left) return 0;
		return left ? 0.6F : -0.6F;
	}

	private static void illusionist(Brush b, AvatarRenderState s, Look look) {
		boolean first = !s.rightHandItemState.isEmpty(), second = !s.leftHandItemState.isEmpty();
		float right = arm(s, false, first), left = arm(s, true, second), breath = 0.05F + 0.03F * Mth.sin(s.ageInTicks * 0.08F);
		b.part(model(ModelLayers.ILLUSIONER), "illager/illusioner", r -> {
			r.getAllParts().forEach(p -> p.visible = true);
			ModelPart head = r.getChild("head");
			// Only the hood stays, the face underneath is the one of the player.
			head.skipDraw = true;
			head.getChild("nose").visible = false;
			head.getChild("hat").visible = true;
			head.setRotation(s.xRot * Mth.DEG_TO_RAD, s.yRot * Mth.DEG_TO_RAD, 0);
			head.y = 1.4F;
			r.getChild("arms").visible = false;
			legs(r, s, 0.6F, "right_leg", "left_leg");
			r.getChild("right_arm").setRotation(right, across(s, false), breath);
			r.getChild("left_arm").setRotation(left, across(s, true), -breath);
		});
		b.head(0, -4, 0, 1.02F, s.yRot, s.xRot, 0, -1, b.light);
		held(b, s.rightHandItemState, -5, 2, right, 0, breath, false);
		held(b, s.leftHandItemState, 5, 2, left, 0, -breath, true);
	}

	private static void headless(Brush b, AvatarRenderState s, Look look) {
		if (look.phase == 1 || since(look.id, "gather") > 60 && look.phase != 0) {
			// Nothing but a head, tumbling while it flies and rolling while it looks for room.
			float roll = look.phase == 1 ? s.ageInTicks * -34 : s.walkAnimationPos * 30;
			b.head(0, 20, 0, 1.02F, s.yRot, look.phase == 1 ? roll : s.xRot + roll % 360, 0, -1, b.light);
			return;
		}
		float t = look.phase == 0 ? 1000 : since(look.id, "gather");
		float right = arm(s, false, !s.rightHandItemState.isEmpty()), left = arm(s, true, !s.leftHandItemState.isEmpty());
		for (int i = 0; i < Loose.BONES.length; i++) {
			if (t < Loose.arrives(i)) continue;
			String bone = Loose.BONES[i];
			b.part(model(ModelLayers.SKELETON), "skeleton/skeleton", r -> {
				r.getAllParts().forEach(p -> p.visible = false);
				r.visible = true;
				r.getChild(bone).visible = true;
				if (bone.endsWith("leg")) legs(r, s, 1, "right_leg", "left_leg");
				r.getChild("right_arm").setRotation(right, across(s, false), 0);
				r.getChild("left_arm").setRotation(left, across(s, true), 0);
			});
		}
		// The head climbs with every piece that arrives.
		float high = 20;
		if (t >= Loose.arrives(1)) high = Mth.lerp(Style.easeOut(Math.min(1, (t - Loose.arrives(1)) / 3)), 20, 8);
		if (t >= Loose.arrives(2)) high = Mth.lerp(Style.easeOut(Math.min(1, (t - Loose.arrives(2)) / 3)), 8, -4);
		b.head(0, high, 0, 1.02F, s.yRot, s.xRot, 0, -1, b.light);
		if (look.phase != 0) return;
		held(b, s.rightHandItemState, -5, 2, right, 0, 0, false);
		held(b, s.leftHandItemState, 5, 2, left, 0, 0, true);
	}

	private static void sulfur(Brush b, AvatarRenderState s, Look look) {
		boolean full = !look.load.isEmpty(), lit = full && look.load.is(net.minecraft.world.item.Items.TNT);
		float ate = since(look.id, "eat"), tall = 1 + look.squash * (full && ate > 12 ? 0.45F : 1);
		if (lit && ate > 60) tall *= 1 + (ate - 60) * 0.03F;
		scale(b.pose, lit && ate > 60 ? tall : 1 / Mth.sqrt(Math.max(0.3F, tall)), Math.max(0.35F, tall));
		float k = 1.327F;
		b.pose.pushPose();
		b.pose.translate(0, (24 - 9 * k) / 16, 0);
		if (full) {
			float in = Math.min(1, ate / 8), size = k * 0.985F * (in < 1 ? 0.25F + 0.75F * Style.easeOut(in) : 1);
			b.pose.pushPose();
			b.pose.scale(1, -1, -1);
			World3D.part(b.pose, b.out, look.load, 0, 0, 0, size, size, size, b.light);
			b.pose.popPose();
		}
		b.pose.pushPose();
		b.pose.scale(k, k, k);
		if (!full) b.part(model(ModelLayers.SULFUR_CUBE_INNER), RenderTypes.entityTranslucent(texture("sulfur_cube/sulfur_cube_inner")), -1, b.light, r -> {
		});
		b.out.order(1).submitCustomGeometry(b.pose, RenderTypes.entityTranslucent(texture("sulfur_cube/sulfur_cube_outer")), (p, buffer) -> {
			PoseStack stack = new PoseStack();
			stack.last().set(p);
			ModelPart cube = model(ModelLayers.SULFUR_CUBE);
			cube.getAllParts().forEach(ModelPart::resetPose);
			cube.render(stack, buffer, b.light, b.overlay, -1);
		});
		if (lit && (int) (ate / (ate > 45 ? 3 : 6)) % 2 == 1) b.out.order(2).submitCustomGeometry(b.pose, RenderTypes.entityTranslucent(dev.lockout.Lockout.id("textures/event/white.png")), (p, buffer) -> {
			PoseStack stack = new PoseStack();
			stack.last().set(p);
			stack.scale(1.01F, 1.01F, 1.01F);
			model(ModelLayers.SULFUR_CUBE).render(stack, buffer, FULL, OverlayTexture.NO_OVERLAY, 0xB0FFFFFF);
		});
		b.pose.popPose();
		// The face lies on the front and slides to where the player looks.
		b.piece(HEAD, Math.clamp(s.yRot, -50F, 50F) * 0.07F, Math.clamp(s.xRot, -60F, 60F) * 0.05F, -9 * k - 0.1F, 1.75F, 1.75F, 0.12F, 0, 0, 0, -1);
		b.pose.popPose();
	}

	private static void witch(Brush b, AvatarRenderState s, Look look) {
		float toss = since(look.id, "toss"), up = toss < 12 ? Mth.sin(Math.min(1, toss / 12) * Mth.PI) : 0;
		float laugh = toss < 30 ? Mth.sin(toss * 1.1F) * 5 * (1 - toss / 30) : 0;
		b.part(model(ModelLayers.WITCH), "witch/witch", r -> {
			r.getAllParts().forEach(p -> p.visible = true);
			ModelPart head = r.getChild("head"), nose = head.getChild("nose");
			head.skipDraw = true;
			head.setRotation((s.xRot + laugh) * Mth.DEG_TO_RAD, s.yRot * Mth.DEG_TO_RAD, 0);
			// A villager has a longer head than a player.
			head.y = 1.8F;
			nose.y = -4.4F;
			nose.xRot = Mth.sin(s.ageInTicks * 0.06F) * 0.08F;
			nose.zRot = Mth.cos(s.ageInTicks * 0.06F) * 0.05F;
			r.getChild("arms").xRot = -0.75F - up * 1.5F;
			legs(r, s, 0.5F, "right_leg", "left_leg");
		});
		b.head(0, -4, 0, 1.02F, s.yRot, s.xRot + laugh, 0, -1, b.light);
		b.pose.pushPose();
		b.pose.translate(0, 3 / 16F, -1 / 16F);
		b.pose.rotateDegrees(com.mojang.math.Axis.XP, -up * 86);
		if (!s.leftHandItemStack.isEmpty()) {
			b.pose.pushPose();
			b.pose.scale(1, -1, -1);
			World3D.part(b.pose, b.out, s.leftHandItemStack, 0, -0.2F, 0.52F, 0.55F, 0.55F, 0.55F, b.light);
			b.pose.popPose();
		}
		b.pose.popPose();
		held(b, s.rightHandItemState, -5, 2, -0.6F, 0.25F, 0, false);
	}

	/** Bones on their way back to their head, and blocks on their way into a cube. */
	private static final class Loose {
		static final String[] BONES = {"right_leg", "left_leg", "body", "right_arm", "left_arm"};
		private static final float FLIES = 7;
		/** The middle of every bone, in pixels of the model. */
		private static final float[][] MIDDLE = {{-2, 18}, {2, 18}, {0, 6}, {-5, 6}, {5, 6}};

		private record Body(int id, Vec3 at, float yaw, float from) {
		}

		private record Bite(int id, Vec3 at, ItemStack block, float from) {
		}

		private static final Map<Integer, Body> BODIES = new HashMap<>();
		private static final java.util.List<Bite> BITES = new java.util.ArrayList<>();

		static float arrives(int bone) {
			return FLIES + bone * 5;
		}

		static void accept(CompoundTag tag) {
			int id = tag.getIntOr("entity", -1);
			Vec3 at = new Vec3(tag.getDoubleOr("x", 0), tag.getDoubleOr("y", 0), tag.getDoubleOr("z", 0));
			switch (tag.getStringOr("anim", "")) {
				case "behead" -> BODIES.put(id, new Body(id, at, tag.getFloatOr("yaw", 0), EventView.now()));
				case "eat" -> BITES.add(new Bite(id, at, new ItemStack(Block.stateById(tag.getIntOr("block", 0)).getBlock()), EventView.now()));
				default -> {
				}
			}
		}

		static void clear() {
			BODIES.clear();
			BITES.clear();
		}

		static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
			var level = Minecraft.getInstance().level;
			BITES.removeIf(b -> now - b.from > 6 || level.getEntity(b.id) == null);
			for (Bite b : BITES) {
				Entity to = level.getEntity(b.id);
				float t = (now - b.from) / 6, size = 1 - 0.7F * t;
				Vec3 at = b.at.lerp(to.getPosition(partial).add(0, 0.75, 0), t * t).subtract(camera);
				pose.pushPose();
				pose.translate(at.x, at.y, at.z);
				pose.rotateDegrees(com.mojang.math.Axis.YP, t * 160);
				World3D.part(pose, out, b.block, 0, 0, 0, size, size, size, FULL);
				pose.popPose();
			}
			BODIES.values().removeIf(b -> {
				Entity to = level.getEntity(b.id);
				return to == null || kind(to) == null || now - b.from > 5 && phase(to) == 0;
			});
			for (Body b : BODIES.values()) {
				Entity to = level.getEntity(b.id);
				float t = since(b.id, "gather");
				if (t > now - b.from) t = -1;
				for (int i = 0; i < BONES.length; i++) {
					float way = t < 0 ? 0 : (t - (arrives(i) - FLIES)) / FLIES;
					if (way >= 1) continue;
					way = Math.max(0, way);
					Vec3 at = b.at.lerp(to.getPosition(partial), way).add(0, Mth.sin(way * Mth.PI) * 1.6, 0);
					int light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(at.add(0, 0.8, 0)));
					// The body has lost its head and still wobbles.
					float shake = way == 0 ? Mth.sin((now - b.from) * 0.9F) * 4 * Math.max(0, 1 - (now - b.from) / 25) : 0;
					pose.pushPose();
					pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
					pose.rotateDegrees(com.mojang.math.Axis.YP, 180 - b.yaw);
					pose.rotateDegrees(com.mojang.math.Axis.ZP, shake);
					pose.scale(-0.9375F, -0.9375F, 0.9375F);
					pose.translate(0, -1.501F, 0);
					pose.translate(MIDDLE[i][0] / 16, MIDDLE[i][1] / 16, 0);
					pose.rotateDegrees(com.mojang.math.Axis.XP, way * 720);
					pose.rotateDegrees(com.mojang.math.Axis.ZP, way * (i % 2 == 0 ? 360 : -360));
					pose.translate(-MIDDLE[i][0] / 16, -MIDDLE[i][1] / 16, 0);
					String bone = BONES[i];
					new Brush(pose, out, light, OverlayTexture.NO_OVERLAY, null).part(model(ModelLayers.SKELETON), "skeleton/skeleton", r -> {
						r.getAllParts().forEach(p -> p.visible = false);
						r.visible = true;
						r.getChild(bone).visible = true;
					});
					pose.popPose();
				}
			}
		}
	}

	// ------------------------------------------------------------------ own body

	private static String own() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player == null ? null : kind(player);
	}

	/** How some bodies get around. At the end of the player's own tick. */
	public static void move(LocalPlayer player) {
		String kind = kind(player);
		boolean jump = player.input.keyPresses.jump();
		if (kind == null || player.isPassenger() || player.isSpectator()) {
			if (inside) dig(player, false);
			return;
		}
		switch (kind) {
			case "ghast" -> fly(player, jump, 0.27, 0.07);
			case "blaze" -> fly(player, jump, 0.34, 0.12);
			case "wither" -> fly(player, jump, 0.42, 0.12);
			case "slime" -> hop(player);
			case "sulfur" -> cube(player);
			case "silverfish" -> swim(player);
			default -> {
			}
		}
		if (!kind.equals("silverfish") && inside) dig(player, false);
		jumpHeld = jump;
	}

	/** Forward goes where the player looks, jumping goes up. Without a key it hangs in the air. */
	private static void fly(LocalPlayer player, boolean jump, double speed, double pull) {
		if (player.getAbilities().flying) return;
		Vec3 look = player.getLookAngle(), side = Vec3.directionFromRotation(0, player.getYRot() + 90), goal = Vec3.ZERO;
		var keys = player.input.keyPresses;
		if (keys.forward()) goal = goal.add(look);
		if (keys.backward()) goal = goal.subtract(look);
		if (keys.right()) goal = goal.add(side);
		if (keys.left()) goal = goal.subtract(side);
		goal = goal.lengthSqr() > 0 ? goal.normalize().scale(speed) : goal;
		goal = goal.add(0, jump ? speed * 0.9 : Math.sin(player.tickCount * 0.12) * 0.012, 0);
		player.setDeltaMovement(player.getDeltaMovement().add(0, 0.0784, 0).lerp(goal, pull));
		player.fallDistance = 0;
	}

	private static void hop(LocalPlayer player) {
		if (player.isInWater()) return;
		double s = player.getScale();
		if (!player.onGround()) {
			// On the way down it drifts towards whoever is close, so that it really lands on them.
			if (player.getDeltaMovement().y > 0.1) return;
			var prey = player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(2.2 + s, 0, 2.2 + s).expandTowards(0, -8, 0), e -> e != player && e.isAlive() && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand));
			prey.stream().min(java.util.Comparator.comparingDouble(e -> e.position().subtract(player.position()).horizontalDistanceSqr())).ifPresent(e -> {
				Vec3 way = e.position().subtract(player.position()).multiply(1, 0, 1);
				if (way.length() > 0.2) player.setDeltaMovement(player.getDeltaMovement().add(way.normalize().scale(Math.min(0.07, way.length() * 0.05))));
			});
			return;
		}
		Vec3 v = player.getDeltaMovement(), look = Vec3.directionFromRotation(0, player.getYRot());
		boolean ahead = player.input.hasForwardImpulse();
		double far = ahead ? 0.3 + 0.1 * s : 0, up = 0.68 + 0.14 * s;
		// In a tunnel, and on the way into one, it only makes little hops. A high one would end at the wall above the hole.
		boolean tight = Shape.squeeze(player, 1, ahead) < 0.72;
		if (tight) {
			up = 0.26;
			far = ahead ? 0.24 : 0;
		}
		AABB head = player.getBoundingBox();
		for (double room = 0; room < 3; room += 0.25) if (!player.level().noBlockCollision(player, head.deflate(0.05, 0, 0.05).expandTowards(0, room + 0.25, 0))) {
			up = Math.min(up, 0.12 + Math.sqrt(0.16 * room));
			break;
		}
		player.setDeltaMovement(ahead ? look.x * far : v.x, up, ahead ? look.z * far : v.z);
		player.setOnGround(false);
	}

	/** An empty cube hops along, one with a block inside rolls. Honey sticks to walls. */
	private static void cube(LocalPlayer player) {
		BlockState block = load(player);
		if (block == null) {
			if (player.onGround() && !player.isInWater() && player.input.hasForwardImpulse() && !player.isShiftKeyDown()) {
				Vec3 v = player.getDeltaMovement(), look = Vec3.directionFromRotation(0, player.getYRot());
				player.setDeltaMovement(v.x * 0.5 + look.x * 0.22, 0.36, v.z * 0.5 + look.z * 0.22);
				player.setOnGround(false);
			}
			return;
		}
		boolean sticks = block.is(net.minecraft.world.level.block.Blocks.HONEY_BLOCK) || block.is(net.minecraft.world.level.block.Blocks.HONEYCOMB_BLOCK);
		if (sticks && player.horizontalCollision) {
			Vec3 v = player.getDeltaMovement();
			player.setDeltaMovement(v.x, player.input.hasForwardImpulse() ? 0.22 : player.isShiftKeyDown() ? 0 : -0.04, v.z);
			player.fallDistance = 0;
		}
	}

	private static boolean within(LocalPlayer player, double more) {
		AABB box = player.getBoundingBox().inflate(more);
		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
			BlockState state = player.level().getBlockState(pos);
			if (Phase.soft(state) && !state.getCollisionShape(player.level(), pos).isEmpty() && state.getCollisionShape(player.level(), pos).bounds().move(pos).intersects(box)) return true;
		}
		return false;
	}

	private static void dig(LocalPlayer player, boolean on) {
		inside = on;
		Phase.set(player, on);
		ClientMatch.send("event", "dig", on ? 1 : 0);
	}

	private static void swim(LocalPlayer player) {
		boolean down = Minecraft.getInstance().options.keyShift.isDown() && Minecraft.getInstance().gui.screen() == null;
		if (down && !inside) dig(player, true);
		if (!inside) return;
		boolean stuck = within(player, -0.02);
		if (down) {
			shooting = 0;
			if (!within(player, 0.35)) return;
			// Always keeps going, like something that eats its way.
			Vec3 goal = player.getLookAngle().scale(player.input.keyPresses.backward() ? -0.2 : 0.5);
			player.setDeltaMovement(player.getDeltaMovement().add(0, 0.0784, 0).lerp(goal, 0.35));
			player.fallDistance = 0;
			return;
		}
		if (stuck && shooting < 60) {
			// Let go: out, as fast as possible, and up when it takes too long.
			shooting++;
			Vec3 look = player.getLookAngle();
			double lift = Math.max(look.y, shooting > 6 ? 0.6 + shooting * 0.04 : 0.15);
			player.setDeltaMovement(new Vec3(look.x, lift, look.z).normalize().scale(1.15));
			player.fallDistance = 0;
			return;
		}
		if (shooting > 0) {
			Vec3 look = player.getLookAngle();
			player.setDeltaMovement(look.x * 0.7, Math.max(0.75, look.y * 1.1), look.z * 0.7);
			ClientMatch.send("event", "out", 0);
			EventCamera.kick(4);
		}
		shooting = 0;
		dig(player, false);
	}

	/** Fog of earth, so that nobody can look through the whole world from down there. */
	public static boolean buried() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null && (inside || dev.lockout.events.Phase.ghosts(player)) && player.level().getBlockState(BlockPos.containing(player.getEyePosition())).isSolidRender();
	}

	/** The block in the own hands, or what else belongs in front of the own eyes. */
	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (client.level != null) Loose.render(pose, out, camera, now, partial);
		if (player == null || client.options.getCameraType() != CameraType.FIRST_PERSON || !"enderman".equals(own())) return;
		BlockState load = load(player);
		if (load == null) return;
		float yaw = player.getViewYRot(partial);
		Vec3 look = player.getViewVector(partial), side = Vec3.directionFromRotation(0, yaw + 90), up = side.cross(look);
		double walk = player.walkAnimation.position(partial) * 0.66, swing = Math.min(1, player.walkAnimation.speed(partial)) * 0.03;
		Vec3 at = camera.add(look.scale(0.95)).subtract(up.scale(0.72 + Math.abs(Math.cos(walk)) * swing)).add(side.scale(Math.sin(walk) * swing));
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		pose.rotateDegrees(com.mojang.math.Axis.YP, -yaw);
		pose.rotateDegrees(com.mojang.math.Axis.XP, player.getViewXRot(partial));
		World3D.part(pose, out, new ItemStack(load.getBlock()), 0, 0, 0, 0.7F, 0.7F, 0.7F, FULL);
		pose.popPose();
	}
}
