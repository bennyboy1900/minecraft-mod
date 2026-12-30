package dev.lockout.client.ui.gamble;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.lockout.Lockout;
import dev.lockout.client.mixin.ModelPartAccessor;
import dev.lockout.client.Style;
import dev.lockout.client.events.EventView;
import dev.lockout.client.ui.Draw;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.*;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.illager.AbstractIllager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

/**
 * A living creature in a frame of the screen. It is the real model with the real skin, only the pose is made up. Before it
 * is drawn, the same model is put through all its motions once without a picture, and that tells where its face is. This way
 * the green points stick to the face of anything that has a head, and of the rest as well.
 */
public final class MogPortrait {
	/**
	 * Where the eyes are, as shares of the face: height from the top, distance from the middle. And the colour of the eyebrows.
	 *
	 * @param part which box of the head is the face, if it is not the biggest one, or -1
	 * @param room how much of the picture is for the head, less than usual if the face is only a small part of it
	 * @param out  how far the skin stands out over the box, in pixels
	 */
	private record Look(float eyes, float apart, int brows, int part, float room, float out) {
		Look(double eyes, double apart, int brows) {
			this((float) eyes, (float) apart, brows, -1, 1, 0.55F);
		}

		Look(double eyes, double apart) {
			this(eyes, apart, BROWN);
		}
	}

	private static final int BROWN = 0xFF2B1B12, PALE = 0xFFB9BDC9, SOOT = 0xFF55565E;
	private static final Look USUAL = new Look(0.56, 0.5);
	private static final Map<String, Look> LOOKS = new HashMap<>();

	static {
		look("creeper", new Look(0.42, 0.5, 0xFF16300F));
		look("enderman", new Look(0.56, 0.56, 0xFF7D3BA6));
		look("wither_skeleton wither", new Look(0.56, 0.5, PALE));
		look("ender_dragon", new Look(0.42, 0.5, 0xFFB04BE8));
		look("warden", new Look(0.5, 0.45, 0xFF2CC9C2));
		look("ghast happy_ghast", new Look(0.55, 0.45, SOOT));
		look("slime", new Look(0.3F, 0.55F, 0xFF1D4414, -1, 0.85F, 1.4F));
		look("magma_cube", new Look(0.42, 0.45, 0xFFFFA42B));
		look("villager wandering_trader witch evoker illusioner pillager vindicator zombie_villager dealer", new Look(0.65, 0.45));
		look("iron_golem", new Look(0.62, 0.42, 0xFF4B3A2E));
		look("spider cave_spider", new Look(0.5, 0.4, PALE));
		look("bee", new Look(0.4, 0.6));
		look("chicken", new Look(0.27F, 0.7F, BROWN, -1, 1, 1.2F));
		look("parrot", new Look(0.4, 0.6));
		look("frog", new Look(0.2, 0.55));
		look("cat ocelot", new Look(0.42, 0.55));
		look("pig cow mooshroom sheep piglin piglin_brute zombified_piglin wolf", new Look(0.48, 0.6));
		look("ravager", new Look(0.68, 0.45, SOOT));
		look("strider", new Look(0.68, 0.78));
		look("sulfur_cube", new Look(0.63, 0.55));
		look("vex", new Look(0.68, 0.45, 0xFF3C4A5C));
		look("axolotl", new Look(0.54, 0.8));
		look("snow_golem", new Look(0.36F, 0.45F, BROWN, -1, 1, 1.4F));
		look("hoglin zoglin", new Look(0.36, 0.8));
		look("llama trader_llama", new Look(0.5F, 0.5F, BROWN, 0, 0.6F, 0.4F));
		look("camel camel_husk", new Look(0.36F, 0.7F, BROWN, 2, 0.75F, 0.4F));
	}

	private static void look(String kinds, Look look) {
		for (String kind : kinds.split(" ")) LOOKS.put(kind, look);
	}

	/** What the model hook needs to know while the creature is drawn. */
	private static final RenderStateDataKey<MogPose> POSE = RenderStateDataKey.create(() -> "lockout:mog");
	/** The part a model turns when it turns its head, or itself if it has none. */
	private static final Map<Model<?>, ModelPart> NECKS = new WeakHashMap<>();
	private static final Map<Model<?>, List<Loose>> LOOSE = new WeakHashMap<>();
	private static final float PIXEL = 1 / 16F;

	/** A point on the face. @param u from one side (-1) to the other (1) @param v from top to bottom @param w from the front to the back */
	private record Spot(float u, float v, float w) {
	}

	/** Two numbers of {@link #spots}. */
	private static final int[][] LINES = {{12, 6}, {6, 8}, {8, 10}, {10, 11}, {11, 9}, {9, 7}, {7, 13}, {0, 1}, {2, 3}, {1, 4}, {4, 2}, {4, 5}, {8, 14}, {14, 16}, {16, 6}, {9, 15}, {15, 17}, {17, 7}, {12, 0}, {3, 13}};
	/** Which points a category is about. */
	private static final int[][] ABOUT = {{0, 1, 2, 3}, {6, 7, 16, 17}, {8, 9, 10, 11, 14, 15}, {0, 1, 2, 3, 4}, {0, 3, 6, 7, 8, 9, 10, 11}, {5, 8, 9, 12, 13}, {}};

	final LivingEntity entity;
	final String kind;
	private final MogPose.Style style;
	private final Look look;
	private final MogPose pose = new MogPose();
	/** Where the head is, and how big. */
	private Vector3f middle;
	private float align, faceWidth, faceHeight;
	/** What the mouse has done. */
	float dragYaw, dragPitch, closer = 1;

	/** Seconds since the last score, and how it went. */
	private float reaction = 9, rival;
	private boolean ahead;
	/** Points of the face on the screen, x, y and how well they can be seen. */
	private final float[][] points = new float[18][3];
	private float[] line = new float[4];
	float cx, cy, scale;

	MogPortrait(LivingEntity entity, String kind) {
		this.entity = entity;
		this.kind = kind;
		style = MogPose.style(kind);
		look = LOOKS.getOrDefault(kind, USUAL);
	}

	private Spot[] spots() {
		float e = look.eyes, a = look.apart;
		// The outer corners of the eyes lie a little higher. Everybody here has a positive tilt.
		return new Spot[]{new Spot(-a - 0.25F, e - 0.03F, 0), new Spot(-a + 0.25F, e + 0.02F, 0), new Spot(a - 0.25F, e + 0.02F, 0), new Spot(a + 0.25F, e - 0.03F, 0),
				new Spot(0, e + 0.05F, 0), new Spot(0, e + 0.2F, 0), new Spot(-1, e + 0.17F, 0), new Spot(1, e + 0.17F, 0),
				new Spot(-1, 0.93F, 0), new Spot(1, 0.93F, 0), new Spot(-0.45F, 1, 0), new Spot(0.45F, 1, 0),
				new Spot(-1, e - 0.28F, 0), new Spot(1, e - 0.28F, 0),
				new Spot(-1, 0.88F, 0.55F), new Spot(1, 0.88F, 0.55F), new Spot(-1, e + 0.08F, 0.5F), new Spot(1, e + 0.08F, 0.5F)};
	}

	// ------------------------------------------------------------------ pose

	/** What hangs on a creature and moves on its own. */
	private enum Limb {
		EAR, TAIL, WING, JAW, GILL, TENTACLE, NOSE, PAW
	}

	/** @param side 1 for the left one, -1 for the right one, 0 in the middle @param number to let several of them move one after the other */
	private record Loose(ModelPart part, Limb limb, float side, int number) {
	}

	/** Called after every model has struck its usual pose, whether it is drawn or only measured. */
	public static void model(Model<?> model, Object state) {
		if (!(state instanceof EntityRenderState s)) return;
		MogPose p = s.getData(POSE);
		if (p == null) return;
		float age = s.ageInTicks / 20;
		ModelPart neck = neck(model);
		if (neck != model.root()) {
			// A head counts the other way round than the picture.
			neck.yRot -= p.yaw * Mth.DEG_TO_RAD;
			neck.xRot += p.pitch * Mth.DEG_TO_RAD;
			neck.zRot += p.roll * Mth.DEG_TO_RAD;
			neck.z -= p.forward;
			neck.y -= p.up;
			neck.xScale *= 1 - p.pinch;
			neck.yScale *= 1 + p.stretch;
		}
		for (Loose l : LOOSE.computeIfAbsent(model, MogPortrait::loose)) loose(l, p, age);
		arms(model, p);
	}

	/** Ears, tails and wings follow the head a little later than they should, and swing on for a while. */
	private static void loose(Loose l, MogPose p, float age) {
		ModelPart part = l.part;
		float late = age * 3 + l.number * 0.9F;
		switch (l.limb) {
			case EAR -> {
				// Now and then one of them twitches.
				float twitch = Math.max(0, Mth.sin(age * 1.7F + l.side * 2) - 0.86F) * Mth.sin(age * 40) * 2.2F;
				part.zRot += p.sway * 0.55F + l.side * (twitch + p.nod * 0.3F - 0.25F * p.wag);
				part.xRot += p.nod * 0.7F;
			}
			case TAIL -> {
				part.yRot += 0.16F * Mth.sin(late) + 0.75F * p.wag * Mth.sin(age * 14 - l.number * 0.7F) + p.sway * 0.5F;
				part.xRot += p.nod * 0.4F;
			}
			case WING -> part.zRot += l.side * p.flap * (0.35F + 0.45F * Mth.sin(age * 16 - l.number * 0.9F));
			case JAW -> part.xRot += 0.6F * p.jaw;
			case GILL -> {
				part.yRot += 0.2F * Mth.sin(late) + p.sway * 0.8F;
				part.zRot += l.side * 0.25F * p.wag * Mth.sin(age * 17);
			}
			case TENTACLE -> {
				part.xRot += 0.22F * Mth.sin(late) + p.nod * 0.8F;
				part.zRot += p.sway * 0.8F + 0.12F * p.wag * Mth.sin(age * 13 + l.number);
			}
			case NOSE -> {
				part.zRot += p.sway * 0.4F;
				part.xRot -= 0.12F * p.jaw + 0.1F * Math.max(0, p.nod);
			}
			case PAW -> {
				float up = p.paw * Math.max(0, l.side * Mth.sin(age * 9));
				part.xRot = Mth.lerp(Math.min(1, up * 1.6F), part.xRot, -1.5F);
			}
		}
	}

	private static List<Loose> loose(Model<?> model) {
		List<Loose> list = new ArrayList<>();
		loose(model.root(), list, model instanceof HumanoidModel);
		return list;
	}

	private static void loose(ModelPart in, List<Loose> list, boolean human) {
		((ModelPartAccessor) (Object) in).lockout$children().forEach((name, part) -> {
			float side = name.startsWith("left") ? 1 : name.startsWith("right") ? -1 : name.endsWith("1") ? 1 : name.endsWith("2") ? -1 : 0;
			// Parts that are only a piece of another one already move with it.
			Limb limb = name.endsWith("_r1") || name.endsWith("_cube") ? null
					: name.matches("(left|right)_?ear|ear[12]") ? Limb.EAR
					: name.matches("(real_)?tail[0-9]?|tail_(base|tip|fin)") ? Limb.TAIL
					: name.matches("(left|right)_wing(_base|_tip)?") ? Limb.WING
					: name.matches("jaw|mouth|lower_mouth|lower_beak") ? Limb.JAW
					: name.matches("(left|right|top)_(gills|antenna)|(left|right)_fin") ? Limb.GILL
					: name.startsWith("tentacle") && !name.equals("tentacles") ? Limb.TENTACLE
					: name.equals("nose") ? Limb.NOSE
					: !human && name.matches("(left|right)_front_leg") ? Limb.PAW : null;
			if (limb != null) list.add(new Loose(part, limb, side, list.size()));
			loose(part, list, human);
		});
	}

	private static void arms(Model<?> model, MogPose p) {
		ModelPart right = part(model.root(), "right_arm"), left = part(model.root(), "left_arm"), crossed = part(model.root(), "arms");
		if (crossed != null) {
			// Hands that never leave their sleeves can at least shrug.
			crossed.xRot -= (p.shrug * 0.07F + Math.max(0, -p.rightX - 60) * 0.004F) * p.arms;
			crossed.y -= p.shrug * 0.4F;
			crossed.yRot -= p.twist * 0.4F * Mth.DEG_TO_RAD;
		}
		if (right == null || left == null) return;
		if (model instanceof HumanoidModel<?> human) {
			float twist = -p.twist * Mth.DEG_TO_RAD;
			human.body.yRot += twist;
			right.z += Mth.sin(twist) * 5;
			right.x += (1 - Mth.cos(twist)) * 5;
			left.z -= Mth.sin(twist) * 5;
			left.x -= (1 - Mth.cos(twist)) * 5;
		}
		// The arms of an iron golem hang on its middle, they only go forward and back.
		boolean golem = model.getClass().getSimpleName().contains("IronGolem");
		right.y -= p.shrug;
		left.y -= p.shrug;
		if (p.arms < 0.01F) return;
		arm(right, p.arms, p.rightX, golem ? 0 : p.rightY, golem ? 0 : p.rightZ);
		arm(left, p.arms, p.leftX, golem ? 0 : p.leftY, golem ? 0 : p.leftZ);
	}

	private static void arm(ModelPart arm, float share, float x, float y, float z) {
		arm.xRot = Mth.lerp(share, arm.xRot, x * Mth.DEG_TO_RAD);
		arm.yRot = Mth.lerp(share, arm.yRot, y * Mth.DEG_TO_RAD);
		arm.zRot = Mth.lerp(share, arm.zRot, z * Mth.DEG_TO_RAD);
	}

	private static ModelPart neck(Model<?> model) {
		return NECKS.computeIfAbsent(model, m -> {
			for (String name : new String[]{"head_parts", "center_head", "head"}) {
				ModelPart part = part(m.root(), name);
				if (part != null) return part;
			}
			return m.root();
		});
	}

	private static ModelPart part(ModelPart in, String name) {
		Map<String, ModelPart> children = ((ModelPartAccessor) (Object) in).lockout$children();
		if (children.containsKey(name)) return children.get(name);
		for (ModelPart child : children.values()) {
			ModelPart found = part(child, name);
			if (found != null) return found;
		}
		return null;
	}

	/** A studio portrait: light from everywhere, no helmet, nothing in the hands. */
	private EntityRenderState state(MogPose pose) {
		Minecraft client = Minecraft.getInstance();
		EntityRenderState s = client.getEntityRenderDispatcher().extractEntity(entity, entity.isRemoved() ? 1 : client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
		s.lightCoords = LightCoordsUtil.FULL_BRIGHT;
		s.outlineColor = 0;
		s.isInvisible = false;
		s.displayFireAnimation = false;
		s.nameTag = null;
		s.scoreText = null;
		s.leashStates = null;
		s.shadowPieces.clear();
		s.setData(POSE, pose);
		if (s instanceof LivingEntityRenderState l) {
			l.bodyRot = 180;
			l.yRot = l.xRot = 0;
			l.deathTime = 0;
			// Fish on land lie on their side.
			l.isInWater = style == MogPose.Style.FISH;
			l.pose = Pose.STANDING;
			l.bedOrientation = null;
			l.hasRedOverlay = l.isAutoSpinAttack = l.isUpsideDown = l.isFullyFrozen = false;
			l.headItem.clear();
			l.wornHeadType = null;
			l.walkAnimationSpeed = pose.walk;
			l.walkAnimationPos = l.ageInTicks * 0.7F;
		}
		if (s instanceof ArmedEntityRenderState a) {
			a.rightArmPose = a.leftArmPose = HumanoidModel.ArmPose.EMPTY;
			a.rightHandItemState.clear();
			a.leftHandItemState.clear();
			a.rightHandItemStack = a.leftHandItemStack = ItemStack.EMPTY;
			a.currentSwing = null;
			a.swingAnimation = 0;
		}
		// Crossed arms can not do anything.
		if (s instanceof IllagerRenderState i) i.armPose = AbstractIllager.IllagerArmPose.NEUTRAL;
		if (s instanceof HoldingEntityRenderState h) h.heldItem.clear();
		if (s instanceof HumanoidRenderState h) {
			h.isCrouching = h.isFallFlying = h.isVisuallySwimming = h.isPassenger = h.isUsingItem = false;
			h.swimAmount = 0;
			h.headEquipment = ItemStack.EMPTY;
		}
		special(s, pose.special);
		return s;
	}

	/** Things only one kind can do. */
	private static void special(EntityRenderState s, float much) {
		boolean on = much > 0.5F;
		float age = s.ageInTicks;
		switch (s) {
			case CreeperRenderState c -> c.swelling = 0.7F * much;
			case EndermanRenderState e -> e.isCreepy = on;
			case GhastRenderState g -> g.isCharging = on;
			case VexRenderState v -> v.isCharging = on;
			case ChickenRenderState c -> {
				c.flap = age * 1.4F;
				c.flapSpeed = much;
			}
			case ShulkerRenderState h -> {
				// Otherwise there would be nothing but a lid.
				h.attachFace = Direction.DOWN;
				h.renderOffset = Vec3.ZERO;
				h.peekAmount = 0.75F + 0.25F * Mth.sin(age * 0.1F);
				h.yBodyRot = 180;
				h.yHeadRot = 360;
			}
			case PufferfishRenderState p -> p.puffState = on ? 2 : 1;
			case RavagerRenderState r -> r.roarAnimation = on ? 0.5F + 0.4F * Mth.sin(age * 0.5F) : 0;
			case EquineRenderState h -> {
				h.eatAnimation = 0;
				h.standAnimation = 0;
				h.feedingAnimation = on ? 0.5F + 0.5F * Mth.sin(age) : 0;
			}
			case WardenRenderState w -> w.tendrilAnimation = 0.5F + 0.5F * Mth.sin(age * 0.8F);
			case FoxRenderState f -> {
				f.isSleeping = f.isSitting = f.isFaceplanted = f.isPouncing = f.isCrouching = false;
				f.headRollAngle = f.crouchAmount = 0;
			}
			case WolfRenderState w -> w.isSitting = false;
			case BatRenderState b -> b.isResting = false;
			case WitherRenderState w -> {
				w.invulnerableTicks = 0;
				for (int i = 0; i < 2; i++) {
					w.yHeadRots[i] = 180 + (i == 0 ? 20 : -20) + 12 * Mth.sin(age * 0.12F + i);
					w.xHeadRots[i] = 8 * Mth.sin(age * 0.17F + i * 2);
				}
			}
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ measuring

	/** What the front of the head is painted with. */
	private record Skin(RenderType type, UvMapping mapping, int tint, float u0, float u1, float v0, float v1) {
	}

	/** The box of the face and how it lies in the world of the creature. */
	private record Face(float x0, float x1, float y0, float y1, float z0, float z1, Matrix4f at, boolean necked, Skin skin) {
		Vector3f point(float u, float v, float w) {
			return at.transformPosition(new Vector3f(Mth.lerp((u + 1) / 2, x0, x1) * PIXEL, Mth.lerp(v, y0, y1) * PIXEL, Mth.lerp(w, z0, z1) * PIXEL));
		}

		Vector3f way(float x, float y, float z) {
			return at.transformDirection(new Vector3f(x, y, z)).normalize();
		}

		Face seen(Matrix4f view) {
			return new Face(x0, x1, y0, y1, z0, z1, new Matrix4f(view).mul(at), necked, skin);
		}

		/** The top of the box is the face. */
		Face lying() {
			return new Face(x0, x1, -z1, -z0, y0, y1, new Matrix4f(at).rotateX(-Mth.HALF_PI), necked, null);
		}

		/** The back of the box is the face. */
		Face backwards() {
			return new Face(-x1, -x0, y0, y1, -z1, -z0, new Matrix4f(at).rotateY(Mth.PI), necked, null);
		}
	}

	/** Lets the renderer do everything it does, but only listens to what it wants to draw. */
	private Face measure(EntityRenderState state) {
		Face[] found = new Face[1];
		SubmitNodeCollector[] self = new SubmitNodeCollector[1];
		InvocationHandler listen = (proxy, method, args) -> {
			if (method.getName().equals("order")) return self[0];
			if (method.isDefault()) return InvocationHandler.invokeDefault(proxy, method, args);
			if (method.getName().equals("submitModel") && found[0] == null) {
				Face face = face((Model<?>) args[0], args[1], (PoseStack) args[2]);
				if (face != null && face.skin != null && args.length == 9 && args[3] instanceof RenderType type) {
					Skin k = face.skin;
					face = new Face(face.x0, face.x1, face.y0, face.y1, face.z0, face.z1, face.at, face.necked, new Skin(type, (UvMapping) args[7], (int) args[6], k.u0, k.u1, k.v0, k.v1));
				}
				found[0] = face;
			}
			return method.getName().equals("hashCode") ? (Object) 0 : method.getName().equals("equals") ? (Object) (proxy == args[0]) : null;
		};
		self[0] = (SubmitNodeCollector) Proxy.newProxyInstance(MogPortrait.class.getClassLoader(), new Class<?>[]{SubmitNodeCollector.class}, listen);
		Minecraft.getInstance().getEntityRenderDispatcher().submit(state, new CameraRenderState(), 0, 0, 0, new PoseStack(), self[0]);
		return found[0];
	}

	private record Box(String path, int index, ModelPart.Cube cube, Matrix4f at) {
		float volume() {
			return (cube.maxX - cube.minX) * (cube.maxY - cube.minY) * (cube.maxZ - cube.minZ);
		}
	}

	@SuppressWarnings("unchecked")
	private <S> Face face(Model<?> any, Object state, PoseStack stack) {
		Model<S> model = (Model<S>) any;
		model.setupAnim((S) state);
		model(model, state);
		boolean necked = neck(model) != model.root();
		List<Box> boxes = new ArrayList<>();
		model.root().visit(stack, (pose, path, index, cube) -> boxes.add(new Box(path + "/", index, cube, new Matrix4f(pose.pose()))));
		// A shell with a face at its other end.
		if (kind.endsWith("nautilus")) {
			Box body = biggest(boxes, "/body/", true);
			if (body != null) return whole(body, necked).backwards();
		}
		for (String name : new String[]{"/center_head/", "/head/", "/head_parts/", "/cube/", "/"}) {
			Box largest = biggest(boxes, name, false), best = biggest(boxes, name, true);
			if (largest == null || largest.volume() < 1) continue;
			// The head itself, before its nose, its horns and its hat. But some heads are nothing but ears and a nose.
			if (best == null || best.volume() < largest.volume() * 0.3F) best = largest;
			if (look.part >= 0) for (Box b : boxes) if (b.path.equals(best.path) && b.index == look.part) best = b;
			ModelPart.Cube c = best.cube;
			if (c.maxY - c.minY <= 1 && c.maxX - c.minX > 4) {
				// Cut into slices, all of them together are the face.
				float y0 = c.minY, y1 = c.maxY;
				for (Box b : boxes) if (b.volume() == best.volume()) {
					y0 = Math.min(y0, b.cube.minY);
					y1 = Math.max(y1, b.cube.maxY);
				}
				return new Face(c.minX, c.maxX, y0, y1, c.minZ, c.maxZ, best.at, necked, null);
			}
			Face face = whole(best, necked);
			return kind.endsWith("oglin") ? face.lying() : face;
		}
		return null;
	}

	private static Box biggest(List<Box> boxes, String name, boolean exact) {
		Box best = null;
		for (Box b : boxes) if ((exact ? b.path.endsWith(name) : b.path.contains(name)) && (best == null || b.volume() > best.volume())) best = b;
		return best;
	}

	private static Face whole(Box b, boolean necked) {
		ModelPart.Cube c = b.cube;
		Skin skin = null;
		for (ModelPart.Polygon side : c.polygons) {
			if (side.normal().z() > -0.9F) continue;
			// Which part of the picture lies on the front, corner by corner.
			float u0 = 0, u1 = 0, v0 = 0, v1 = 0;
			for (ModelPart.Vertex v : side.vertices()) {
				if (Math.abs(v.x() - c.minX) < 0.01F) u0 = v.u();
				else u1 = v.u();
				if (Math.abs(v.y() - c.minY) < 0.01F) v0 = v.v();
				else v1 = v.v();
			}
			skin = new Skin(null, null, -1, u0, u1, v0, v1);
		}
		return new Face(c.minX, c.maxX, c.minY, c.maxY, c.minZ, c.maxZ, b.at, necked, skin);
	}

	/** Once per picture, before anything is drawn. @return false if there is nothing to see */
	boolean step(MogPose aim, MogPose.Temper temper, float dt, float age, boolean frozen) {
		if (middle == null) {
			// Straight and still, to find out how big the head is and where it looks.
			Face still = measure(state(new MogPose()));
			if (still == null) return false;
			middle = still.point(0, 0.5F, 0.5F);
			Vector3f front = still.way(0, 0, -1);
			if (Math.abs(front.x) + Math.abs(front.z) > 0.3F) align = (float) Math.atan2(front.x, -front.z);
			faceWidth = still.point(1, 0.5F, 0).distance(still.point(-1, 0.5F, 0));
			faceHeight = still.point(0, 1, 0).distance(still.point(0, 0, 0));
		}
		boolean calm = EventView.calm();
		reaction += dt;
		aim.react(temper, reaction, ahead, rival, calm);
		if (!frozen) aim.alive(style, age, entity.getId() * 37 & 1023, calm);
		pose.follow(aim, dt, temper.spring * (style == MogPose.Style.HEAVY || style == MogPose.Style.BOSS ? 0.8F : style == MogPose.Style.BIRD || style == MogPose.Style.CRAWLER ? 1.3F : 1), calm);
		return true;
	}

	/** A score has landed. */
	void react(boolean ahead, float rival) {
		reaction = 0;
		this.ahead = ahead;
		this.rival = rival;
		if (ahead) pose.kick(-40, 1.2F);
		else pose.kick(-160, 2.2F);
	}

	void kick(float pitch, float squash) {
		if (!EventView.calm()) pose.kick(pitch, squash);
	}

	/** Forgets what the mouse has done. */
	void straighten() {
		dragYaw = dragPitch = 0;
		closer = 1;
	}

	MogPose.Style style() {
		return style;
	}

	/**
	 * Draws the creature into a frame and finds out where its face is.
	 *
	 * @param x in the units of the current pose, as everything here
	 */
	void draw(Draw d, float x, float y, float w, float h, float dt) {
		if (middle == null) return;
		EntityRenderState state = state(pose);
		Face face = measure(state);
		if (face == null) return;
		Vector3f now = face.point(0, 0.5F, 0.5F);
		// The camera stands still. It only gives way slowly when somebody holds the head somewhere else for good.
		middle.lerp(now, 1 - (float) Math.exp(-dt * 0.5F));
		if (middle.distance(now) > 3) middle.set(now);
		float yaw = pose.turn + dragYaw, pitch = pose.bow + dragPitch, roll = 0, lean = pose.lean * 0.7F * Mth.DEG_TO_RAD, feet = faceHeight * 1.4F;
		if (!face.necked) {
			yaw += pose.yaw;
			pitch += pose.pitch;
			roll += pose.roll;
		}
		float flat = pose.stretched();
		Matrix4f view = new Matrix4f().rotateZ(Mth.PI).translate(0, pose.hop * PIXEL * faceHeight * 2, 0).translate(0, -feet, 0).rotateZ(lean).translate(0, feet, 0).rotateZ(roll * Mth.DEG_TO_RAD).rotateX(-pitch * Mth.DEG_TO_RAD).rotateY(yaw * Mth.DEG_TO_RAD + align)
				.scale(1 + flat * 0.6F, 1 - flat, 1 + flat * 0.6F).translate(-middle.x, -middle.y, -middle.z);
		scale = Math.min(h * 0.46F / faceHeight, w * 0.42F / faceWidth) * look.room * pose.zoom * closer;
		cx = x + w / 2 + pose.shift * w / 100;
		cy = y + h * 0.47F;

		// Where everything is on the screen.
		Face seen = face.seen(view);
		Vector3f front = seen.way(0, 0, -1), right = seen.way(-1, 0, 0), left = seen.way(1, 0, 0);
		Spot[] spots = spots();
		for (int i = 0; i < spots.length; i++) {
			Spot s = spots[i];
			Vector3f p = seen.point(s.u, s.v, s.w);
			float side = s.u == -1 ? -right.z : s.u == 1 ? -left.z : -1, facing = s.w > 0 ? side : Math.max(-front.z, side);
			points[i][0] = cx + p.x * scale;
			points[i][1] = cy + p.y * scale;
			points[i][2] = Math.clamp(facing * 5, 0, 1);
		}
		Vector3f top = seen.point(0, 0, 0), chin = seen.point(0, 1, 0);
		line = new float[]{cx + top.x * scale, cy + top.y * scale, cx + chin.x * scale, cy + chin.y * scale};

		Vector2f a = d.g.pose().transformPosition(x, y, new Vector2f()), b = d.g.pose().transformPosition(x + w, y + h, new Vector2f());
		int x0 = Math.round(a.x), y0 = Math.round(a.y), x1 = Math.round(b.x), y1 = Math.round(b.y);
		if (x1 - x0 < 2 || y1 - y0 < 2) return;
		// The picture is centred on its own middle, the head is a little above it.
		Matrix4f put = new Matrix4f().translate((cx - x - w / 2) / scale, (cy - y - h / 2) / scale, 0).mul(view);
		Shot shot = new Shot(state, put, face, look, pose, x0, y0, x1, y1, scale * (x1 - x0) / w, new ScreenRectangle(x0, y0, x1 - x0, y1 - y0));
		d.g.guiRenderState.addPicturesInPictureState(shot);
	}

	// ------------------------------------------------------------------ points

	/** @param shown 0 to 1, they appear one after the other @param about category that is being looked at, or -1 */
	void points(Draw d, float shown, int about, int color, float age) {
		int[] hot = about >= 0 && about < ABOUT.length ? ABOUT[about] : new int[0];
		if (about == 4) {
			// The axis everything is mirrored at, and what belongs together.
			line(d, line[0], line[1], line[2], line[3], 0.6F, alpha(0xFFFFFFFF, 0.8F * points[5][2]));
			for (int[] pair : new int[][]{{0, 3}, {6, 7}, {8, 9}}) line(d, points[pair[0]][0], points[pair[0]][1], points[pair[1]][0], points[pair[1]][1], 0.4F, alpha(0xFFFFFFFF, 0.55F * Math.min(points[pair[0]][2], points[pair[1]][2])));
		}
		if (about == 5) for (float v : new float[]{0, 0.33F, 0.66F, 1}) {
			// The famous thirds.
			float mx = Mth.lerp(v, line[0], line[2]), my = Mth.lerp(v, line[1], line[3]), wx = points[9][0] - points[8][0], wy = points[9][1] - points[8][1];
			line(d, mx - wx * 0.62F, my - wy * 0.62F, mx + wx * 0.62F, my + wy * 0.62F, 0.5F, alpha(0xFFFFFFFF, 0.6F * points[5][2]));
		}
		for (int i = 0; i < LINES.length; i++) {
			float[] a = points[LINES[i][0]], b = points[LINES[i][1]];
			float in = Math.clamp(shown * (LINES.length + 5) - i - 4, 0, 1), see = Math.min(a[2], b[2]);
			boolean lit = in(hot, LINES[i][0]) && in(hot, LINES[i][1]);
			if (in > 0 && see > 0.02F) line(d, a[0], a[1], Mth.lerp(in, a[0], b[0]), Mth.lerp(in, a[1], b[1]), lit ? 1 : 0.55F, alpha(lit ? mix(color) : color, see * (lit ? 1 : hot.length > 0 ? 0.35F : 0.7F)));
		}
		for (int i = 0; i < points.length; i++) {
			float in = Math.clamp(shown * (points.length + 3) - i, 0, 1);
			if (in <= 0 || points[i][2] <= 0.02F) continue;
			boolean lit = in(hot, i);
			float size = (lit ? 3.4F + 0.7F * Mth.sin(age * 9) : 2.2F) * (2 - in), x = points[i][0], y = points[i][1];
			dot(d, x, y, size + 1.6F, alpha(color, 0.25F * points[i][2] * in));
			dot(d, x, y, size, alpha(lit ? mix(color) : color, points[i][2] * in));
			// A frame closes in on what counts.
			if (lit) box(d, x, y, 4.2F + 1.2F * Math.abs(Mth.sin(age * 5)), alpha(color, 0.8F * points[i][2]));
		}
	}

	/** Something small that flies away from the face. */
	private static final class Bit {
		static final int STAR = 0, DROP = 1, EMBER = 2, RING = 3;
		final int kind, color;
		final float life, size, vx, gravity;
		float x, y, vy, age;

		Bit(int kind, float x, float y, float vx, float vy, float gravity, float life, float size, int color) {
			this.kind = kind;
			this.x = x;
			this.y = y;
			this.vx = vx;
			this.vy = vy;
			this.gravity = gravity;
			this.life = life;
			this.size = size;
			this.color = color;
		}
	}

	private static final Random DICE = new Random();
	private final List<Bit> bits = new ArrayList<>();
	private final float[][][] past = new float[5][points.length][2];
	private float pastAge, dropping, burning;

	private static float some(float most) {
		return (DICE.nextFloat() * 2 - 1) * most;
	}

	/** The parts of the face that have just won sparkle. */
	void gleam(int about, int color) {
		if (about < 0 || about >= ABOUT.length) return;
		int[] where = ABOUT[about].length == 0 ? new int[]{0, 3, 5, 10, 11, 12, 13} : ABOUT[about];
		for (int i : where) if (points[i][2] > 0.3F && (about == 6 || (i & 1) == (where[0] & 1))) bits.add(new Bit(Bit.STAR, points[i][0], points[i][1], 0, 0, 0, 0.35F + DICE.nextFloat() * 0.35F, 9 + DICE.nextFloat() * 8, color));
	}

	void ring(int color) {
		bits.add(new Bit(Bit.RING, cx, cy, 0, 0, 0, 0.45F, 130, color));
	}

	void sweat(int count) {
		for (int i = 0; i < count; i++) bits.add(new Bit(Bit.DROP, cx + some(16), cy - 20 + some(8), some(45), -30 - DICE.nextFloat() * 35, 190, 0.7F, 2.6F, 0xFF7CC8FF));
	}

	/** Behind the head: what an aura looks like. */
	void burn(Draw d, float dt, float much, int color, float bottom) {
		burning += dt * much * 70;
		for (; burning > 1; burning--) {
			float side = some(1);
			bits.add(new Bit(Bit.EMBER, cx + side * 46, bottom - 10 * DICE.nextFloat(), -side * 14, -50 - 60 * DICE.nextFloat(), -30, 0.6F + 0.6F * DICE.nextFloat(), 4 + 7 * DICE.nextFloat(), color));
		}
		bits(d, dt, true);
	}

	void effects(Draw d, float dt, boolean crying) {
		if (crying && !EventView.calm()) {
			dropping += dt * 11;
			for (; dropping > 1; dropping--) {
				float[] eye = points[DICE.nextBoolean() ? 0 : 3];
				if (eye[2] > 0.1F) bits.add(new Bit(Bit.DROP, eye[0] + some(3), eye[1] + 3, some(9), 6, 120, 0.8F, 2.8F, 0xFF7CC8FF));
			}
		}
		bits(d, dt, false);
	}

	private void bits(Draw d, float dt, boolean behind) {
		bits.removeIf(b -> b.age >= b.life);
		for (Bit b : bits) {
			if ((b.kind == Bit.EMBER) != behind) continue;
			b.age += dt;
			b.vy += b.gravity * dt;
			b.x += b.vx * dt;
			b.y += b.vy * dt;
			float t = b.age / b.life;
			switch (b.kind) {
				case Bit.STAR -> {
					// Four thin rays that turn while they shrink.
					float reach = b.size * Mth.sin(Math.min(1, t * 1.15F) * Mth.PI), turn = t * 0.8F;
					for (int i = 0; i < 4; i++) {
						float a = turn + i * Mth.HALF_PI, ex = b.x + Mth.cos(a) * reach, ey = b.y + Mth.sin(a) * reach;
						line(d, b.x, b.y, ex, ey, 0.7F, alpha(0xFFFFFFFF, 0.95F));
						line(d, b.x, b.y, Mth.lerp(0.45F, b.x, ex), Mth.lerp(0.45F, b.y, ey), 1.8F, alpha(b.color, 0.9F));
					}
				}
				case Bit.RING -> {
					float r = b.size * Style.easeOut(t);
					for (int i = 0; i < 28; i++) {
						float a = i * Mth.TWO_PI / 28, c = (i + 1) * Mth.TWO_PI / 28;
						line(d, b.x + Mth.cos(a) * r, b.y + Mth.sin(a) * r, b.x + Mth.cos(c) * r, b.y + Mth.sin(c) * r, 3.5F * (1 - t), alpha(b.color, 0.8F * (1 - t)));
					}
				}
				case Bit.DROP -> {
					fill(d, b.x - b.size / 2, b.y, b.size, b.size * 1.3F, alpha(b.color, 1 - t * t));
					fill(d, b.x - b.size / 4, b.y - b.size * 0.6F, b.size / 2, b.size * 0.6F, alpha(b.color, 1 - t * t));
				}
				default -> {
					float size = b.size * (1 - t);
					fill(d, b.x - size / 2, b.y - size, size, size * 2, alpha(b.color, 0.5F * (1 - t)));
				}
			}
		}
	}

	/** Light that the points leave behind when the head moves fast. */
	void trails(Draw d, float dt, int color, float much) {
		pastAge += dt;
		for (int i : new int[]{0, 3, 6, 7, 8, 9, 5}) {
			float x = points[i][0], y = points[i][1];
			for (int n = 0; n < past.length; n++) {
				float[] old = past[n][i];
				float way = (float) Math.hypot(x - old[0], y - old[1]);
				// Too far means that it is not the same movement any more.
				if (way > 1.2F && way < 60 && old[0] != 0) line(d, x, y, old[0], old[1], 2.6F * (1 - n / 5F), alpha(color, much * points[i][2] * 0.5F * (1 - n / 5F) * Math.min(1, way / 7)));
				if (way >= 60) break;
				x = old[0];
				y = old[1];
			}
		}
		if (pastAge < 0.022F) return;
		pastAge = 0;
		for (int n = past.length - 1; n > 0; n--) for (int i = 0; i < points.length; i++) {
			past[n][i][0] = past[n - 1][i][0];
			past[n][i][1] = past[n - 1][i][1];
		}
		for (int i = 0; i < points.length; i++) {
			past[0][i][0] = points[i][0];
			past[0][i][1] = points[i][1];
		}
	}

	/** A bolt between two places, another one with every picture. */
	static void bolt(Draw d, float x0, float y0, float x1, float y1, float wild, int color) {
		float px = x0, py = y0;
		int parts = 8;
		for (int i = 1; i <= parts; i++) {
			float t = i / (float) parts, off = i == parts ? 0 : some(wild), nx = Mth.lerp(t, x0, x1) + some(wild * 0.3F), ny = Mth.lerp(t, y0, y1) + off;
			line(d, px, py, nx, ny, 3, alpha(color, 0.25F));
			line(d, px, py, nx, ny, 1, alpha(mix(color), 0.95F));
			px = nx;
			py = ny;
		}
	}

	/** Where the eyes look from. */
	float[] eye(boolean right) {
		return points[right ? 3 : 0];
	}

	/** Outer corner of the eye the angle is written next to. */
	float[] corner() {
		return points[3][2] >= points[0][2] ? points[3] : points[0];
	}

	private static boolean in(int[] list, int i) {
		for (int l : list) if (l == i) return true;
		return false;
	}

	private static int alpha(int color, float alpha) {
		return dev.lockout.client.Style.alpha(color, alpha);
	}

	private static int mix(int color) {
		return dev.lockout.client.Style.mix(color, 0xFFFFFFFF, 0.55F);
	}

	static void dot(Draw d, float x, float y, float size, int color) {
		d.g.pose().pushMatrix();
		d.g.pose().translate(x - size / 2, y - size / 2);
		d.g.pose().scale(size, size);
		d.g.fill(0, 0, 1, 1, color);
		d.g.pose().popMatrix();
	}

	private static void box(Draw d, float x, float y, float r, int color) {
		for (int i = 0; i < 4; i++) {
			float sx = i % 2 == 0 ? -1 : 1, sy = i < 2 ? -1 : 1;
			line(d, x + sx * r, y + sy * r, x + sx * r * 0.45F, y + sy * r, 0.5F, color);
			line(d, x + sx * r, y + sy * r, x + sx * r, y + sy * r * 0.45F, 0.5F, color);
		}
	}

	/** A rectangle that does not wait for the next whole pixel. */
	static void fill(Draw d, float x, float y, float w, float h, int color) {
		d.g.pose().pushMatrix();
		d.g.pose().translate(x, y);
		d.g.pose().scale(w, h);
		d.g.fill(0, 0, 1, 1, color);
		d.g.pose().popMatrix();
	}

	static void line(Draw d, float x0, float y0, float x1, float y1, float thick, int color) {
		float length = (float) Math.hypot(x1 - x0, y1 - y0);
		if (length < 0.05F) return;
		d.g.pose().pushMatrix();
		d.g.pose().translate(x0, y0);
		d.g.pose().rotate((float) Math.atan2(y1 - y0, x1 - x0));
		d.g.pose().translate(0, -thick / 2);
		d.g.pose().scale(length, thick);
		d.g.fill(0, 0, 1, 1, color);
		d.g.pose().popMatrix();
	}

	// ------------------------------------------------------------------ picture

	private record Shot(EntityRenderState state, Matrix4f view, Face face, Look look, MogPose how, int x0, int y0, int x1, int y1, float scale, ScreenRectangle bounds) implements PictureInPictureRenderState {
		@Override
		public ScreenRectangle scissorArea() {
			return null;
		}
	}

	public static void init() {
		PictureInPictureRendererRegistry.register(context -> new Studio());
	}

	private static ModelPart bake(float... boxes) {
		MeshDefinition mesh = new MeshDefinition();
		CubeListBuilder list = CubeListBuilder.create().texOffs(0, 0);
		for (int i = 0; i < boxes.length; i += 6) list.addBox(boxes[i], boxes[i + 1], boxes[i + 2], boxes[i + 3], boxes[i + 4], boxes[i + 5]);
		mesh.getRoot().addOrReplaceChild("all", list, PartPose.ZERO);
		return LayerDefinition.create(mesh, 16, 16).bakeRoot();
	}

	private static final class Studio extends PictureInPictureRenderer<Shot> {
		private static final RenderType PAINT = RenderTypes.entityCutout(Lockout.id("textures/event/white.png"));
		/** Made for a face eight pixels wide, seen from the middle between the eyes. */
		private final ModelPart brow = bake(-1.6F, -0.45F, -0.5F, 3.2F, 0.9F, 0.7F);
		private final ModelPart glasses = bake(
				-4.2F, -1.4F, -0.7F, 8.4F, 0.7F, 0.7F,
				-3.7F, -0.7F, -0.7F, 3.2F, 0.8F, 0.6F, -3.3F, 0.1F, -0.7F, 2.4F, 0.7F, 0.6F,
				0.5F, -0.7F, -0.7F, 3.2F, 0.8F, 0.6F, 0.9F, 0.1F, -0.7F, 2.4F, 0.7F, 0.6F,
				-4.3F, -1.4F, 0, 0.4F, 0.7F, 5, 3.9F, -1.4F, 0, 0.4F, 0.7F, 5);
		private final ModelPart shine = bake(-3.2F, -0.7F, -0.8F, 0.5F, 0.5F, 0.1F, -2.7F, -0.2F, -0.8F, 0.5F, 0.5F, 0.1F, 1, -0.7F, -0.8F, 0.5F, 0.5F, 0.1F, 1.5F, -0.2F, -0.8F, 0.5F, 0.5F, 0.1F);

		@Override
		public Class<Shot> getRenderStateClass() {
			return Shot.class;
		}

		@Override
		protected float getTranslateY(int height, int guiScale) {
			return height / 2F;
		}

		@Override
		protected void renderToTexture(Shot s, PoseStack stack, SubmitNodeCollector out) {
			Minecraft client = Minecraft.getInstance();
			client.gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
			stack.mulPose(s.view);
			stack.pushPose();
			client.getEntityRenderDispatcher().submit(s.state, new CameraRenderState(), 0, 0, 0, stack, out);
			stack.popPose();
			Face face = s.face;
			Look look = s.look;
			MogPose pose = s.how;
			float height = face.y1 - face.y0, unit = (face.x1 - face.x0) / 8;
			stack.mulPose(face.at);
			if (face.skin != null && face.skin.type != null && look.part < 0) for (int i = -1; i <= 1; i += 2) lid(stack, out, face, look, i, i < 0 ? pose.shutRight : pose.shutLeft);
			// The outer skin of a head sticks out a little.
			stack.translate((face.x0 + face.x1) / 2 * PIXEL, (face.y0 + look.eyes * height) * PIXEL, (face.z0 - look.out * unit) * PIXEL);
			stack.scale(unit, unit, unit);
			for (int i = -1; i <= 1; i += 2) {
				stack.pushPose();
				float lift = i < 0 ? pose.liftRight : pose.liftLeft, angle = i < 0 ? -pose.browRight : pose.browLeft;
				stack.translate(i * look.apart * 4 * PIXEL, (-1.25F - lift) * PIXEL, 0);
				stack.rotateDegrees(Axis.ZP, angle);
				out.submitModelPart(brow, stack, PAINT, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, null, look.brows);
				stack.popPose();
			}
			if (pose.glasses <= 0) return;
			// They fall from the sky, in steps like in the old pictures.
			float fall = Math.round((1 - pose.glasses) * 14) / 14F;
			stack.translate(0, (-16 * fall - 0.1F) * PIXEL, -0.25F * PIXEL);
			out.submitModelPart(glasses, stack, PAINT, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, null, 0xFF101114);
			out.submitModelPart(shine, stack, PAINT, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, null, 0xFFFFFFFF);
		}

		/** Eyelids are made of the skin just below the eye, so they fit everybody. They close from above and a little from below. */
		private static void lid(PoseStack stack, SubmitNodeCollector out, Face f, Look look, int side, float shut) {
			if (shut < 0.04F) return;
			Skin s = f.skin;
			float width = f.x1 - f.x0, height = f.y1 - f.y0, unit = width / 8;
			float middle = 0.5F + side * look.apart * 0.5F, half = 0.15F, eye = look.eyes, tall = Math.min(0.095F * width / height, 0.13F);
			float x0 = middle - half, x1 = middle + half, z = f.z0 - Math.max(0.14F, look.out - 0.45F) * unit;
			float low = Math.min(0.97F, eye + tall * 1.5F), lower = Math.min(0.99F, eye + tall * 2.4F);
			float edge = eye - tall + 2 * tall * 0.78F * shut, under = eye + tall - 2 * tall * 0.24F * shut;
			float u0 = Mth.lerp(x0, s.u0, s.u1), u1 = Mth.lerp(x1, s.u0, s.u1), v0 = Mth.lerp(low, s.v0, s.v1), v1 = Mth.lerp(lower, s.v0, s.v1);
			out.submitCustomGeometry(stack, s.type, (p, plain) -> {
				VertexConsumer to = s.mapping == null ? plain : s.mapping.wrap(plain);
				quad(p, to, f, x0, x1, eye - tall, edge, z, u0, u1, v0, v1, s.tint, 0.86F);
				quad(p, to, f, x0, x1, under, eye + tall, z, u0, u1, v0, v1, s.tint, 0.94F);
			});
			// The lashes.
			out.submitCustomGeometry(stack, PAINT, (p, to) -> quad(p, to, f, x0, x1, edge - tall * 0.22F, edge, z - 0.02F * unit, 0, 1, 0, 1, look.brows, 0.7F));
		}

		private static void quad(PoseStack.Pose p, VertexConsumer to, Face f, float x0, float x1, float y0, float y1, float z, float u0, float u1, float v0, float v1, int tint, float dark) {
			int color = ARGB.scaleRGB(tint | 0xFF000000, dark);
			float l = Mth.lerp(x0, f.x0, f.x1) * PIXEL, r = Mth.lerp(x1, f.x0, f.x1) * PIXEL, t = Mth.lerp(y0, f.y0, f.y1) * PIXEL, b = Mth.lerp(y1, f.y0, f.y1) * PIXEL, d = z * PIXEL;
			float[][] corners = {{r, t, u1, v0}, {l, t, u0, v0}, {l, b, u0, v1}, {r, b, u1, v1}};
			for (float[] c : corners) to.addVertex(p, c[0], c[1], d).setColor(color).setUv(c[2], c[3]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(p, 0, 0, -1);
		}

		@Override
		protected String getTextureLabel() {
			return "lockout mog battle";
		}
	}
}
