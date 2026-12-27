package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.GeneScreen;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.events.Gene;
import dev.lockout.events.GeneChair;
import dev.lockout.events.GeneLab;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Everything one sees of new genes: what grows on the players, how a patient lies on the chair, and what that is like from the inside. */
public final class GeneView {
	/** How far back the patient lies, in radians. */
	private static final float BACK = 0.6F;
	/** How long the head still spins afterwards. */
	private static final int DIZZY = 80;
	/** Without one of these the skin stays as it is. */
	private static final Set<Gene> BARE = Set.of(Gene.MOUSE, Gene.BIRD, Gene.BRAIN, Gene.OWL, Gene.RHINO, Gene.HANDS, Gene.HEAD, Gene.LEGS, Gene.ARMS, Gene.EYE, Gene.CRYSTAL, Gene.PLANT, Gene.HORNS);
	/** What shines through the skin, and gets brighter and darker. */
	private static final Set<Gene> SHINES = Set.of(Gene.EMBER, Gene.GLOW);

	/** One chair as the server describes it. */
	public record Case(String who, int chair, int doctor, int phase, int since, Gene gene) {
		public float age() {
			return EventView.now() - since;
		}
	}

	/** @param lies 0 to 1  @param work ticks since the operation began, or -1 */
	private record Look(Map<Gene, Float> genes, GeneBody.Mood mood, float lies, float work, boolean asleep) {
		float grown(Gene gene) {
			return genes.getOrDefault(gene, 0F);
		}
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:genes");
	private static final Map<UUID, Map<Gene, Integer>> GENES = new HashMap<>();
	private static List<Case> cases = List.of();
	private static CompoundTag read;
	/** What the menu wants to show on the own body, before it is true. */
	private static Gene tried;
	private static float trying;
	private static boolean mirror;
	private static float woke = -1000, closed;
	private static float turned;

	private GeneView() {
	}

	public static void init() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) helper.register(new Growth(avatar));
		});
	}

	static void clear() {
		GENES.clear();
		cases = List.of();
		read = null;
		woke = -1000;
		closed = turned = 0;
	}

	private static void read() {
		if (read == ClientMatch.raw) return;
		read = ClientMatch.raw;
		GENES.clear();
		if (!ClientMatch.isEvents()) {
			cases = List.of();
			return;
		}
		CompoundTag all = ClientMatch.raw.getCompoundOrEmpty("events").getCompoundOrEmpty("genes");
		for (String id : all.keySet()) {
			CompoundTag mine = all.getCompoundOrEmpty(id);
			Map<Gene, Integer> genes = new EnumMap<>(Gene.class);
			for (Gene g : Gene.values()) if (mine.contains(g.id)) genes.put(g, mine.getIntOr(g.id, 0));
			GENES.put(UUID.fromString(id), genes);
		}
		List<Case> list = new ArrayList<>();
		EventView.Live l = EventView.get(GeneLab.ID);
		if (l != null) for (Tag entry : l.data().getListOrEmpty("cases")) {
			CompoundTag t = (CompoundTag) entry;
			Gene gene = null;
			for (Gene g : Gene.values()) if (g.id.equals(t.getStringOr("gene", ""))) gene = g;
			list.add(new Case(t.getStringOr("who", ""), t.getIntOr("chair", -1), t.getIntOr("doctor", -1), t.getIntOr("phase", 0), t.getIntOr("since", 0), gene));
		}
		cases = list;
	}

	public static List<Gene> genes(UUID who) {
		read();
		return List.copyOf(GENES.getOrDefault(who, Map.of()).keySet());
	}

	public static Case own() {
		LocalPlayer p = Minecraft.getInstance().player;
		if (p == null) return null;
		read();
		for (Case c : cases) if (c.who.equals(p.getUUID().toString())) return c;
		return null;
	}

	/** Whose chair this is, or null. */
	public static Case at(int chair) {
		read();
		for (Case c : cases) if (c.chair == chair) return c;
		return null;
	}

	static boolean accept(String what, CompoundTag tag) {
		if (!what.equals("gene_menu")) return false;
		GeneScreen.open(tag.getIntArray("offer").orElse(new int[0]));
		return true;
	}

	/** A picture of the own body for the menu, standing, with one more gene if one is given. @param amount how much of it is there */
	public static EntityRenderState mirror(Player player, Gene gene, float amount) {
		tried = gene;
		trying = amount;
		mirror = true;
		try {
			return Minecraft.getInstance().getEntityRenderDispatcher().extractEntity(player, 1);
		} finally {
			tried = null;
			mirror = false;
		}
	}

	// ------------------------------------------------------------------ the players

	public static void extract(Entity entity, EntityRenderState state) {
		if (!(entity instanceof Player p) || !(state instanceof AvatarRenderState body)) return;
		read();
		Map<Gene, Integer> mine = CameraRig.onStage() ? Map.of() : GENES.getOrDefault(p.getUUID(), Map.of());
		boolean lies = !mirror && p.getVehicle() instanceof GeneChair;
		if (mine.isEmpty() && !lies && tried == null) {
			state.setData(LOOK, null);
			return;
		}
		float now = EventView.now(), work = -1, back = 1;
		Case c = lies ? at(p.getVehicle().getId()) : null;
		if (c != null && c.phase == GeneLab.BENDS) back = Style.easeInOut(c.age() / 12);
		if (c != null && c.phase == GeneLab.WORKS) work = c.age();
		Map<Gene, Float> genes = new EnumMap<>(Gene.class);
		mine.forEach((g, since) -> genes.put(g, mirror ? 1 : GeneBody.grown(now - since)));
		if (tried != null) genes.put(tried, trying);
		boolean asleep = work > GeneLab.SHUT * 0.7F && work < GeneLab.OPENS + 4;
		float air = mirror || lies || p.onGround() || p.isInWater() ? 0 : 1, seed = p.getId() * 37 % 200;
		state.setData(LOOK, new Look(genes, new GeneBody.Mood(now + seed, air, body.walkAnimationSpeed, asleep || (now + seed) % 83 < 3), lies ? back : 0, work, asleep));
	}

	private static Look look(Object state) {
		return state instanceof EntityRenderState s ? s.getData(LOOK) : null;
	}

	/** Lies down around the hips. */
	public static void pose(LivingEntityRenderState state, PoseStack pose) {
		Look l = look(state);
		if (l == null || l.lies <= 0) return;
		pose.translate(0, 0.75F, 0);
		pose.rotate(Axis.XP.rotation(-BACK * l.lies));
		pose.translate(0, -0.75F, 0);
	}

	/** Limbs of another size, and the way a patient lies there. Armour follows, because it hangs on the same limbs. */
	public static void model(Model<?> model, Object state) {
		Look l = look(state);
		if (l == null || !(model instanceof HumanoidModel<?> m)) return;
		if (l.lies > 0) lie(m, l);
		float strong = l.grown(Gene.MUSCLES), long_ = l.grown(Gene.GORILLA), neck = l.grown(Gene.GIRAFFE), clever = l.grown(Gene.BRAIN), heavy = l.grown(Gene.ELEPHANT) + l.grown(Gene.RHINO) * 0.6F;
		float wide = 1 + 0.07F * strong + 0.03F * heavy, arm = 1 + 0.14F * strong + 0.06F * long_ + 0.03F * heavy, leg = 1 + 0.04F * strong + 0.04F * heavy;
		m.body.xScale *= wide;
		m.body.zScale *= 1 + 0.1F * strong + 0.05F * heavy;
		for (int i = -1; i <= 1; i += 2) {
			ModelPart a = i > 0 ? m.leftArm : m.rightArm, b = i > 0 ? m.leftLeg : m.rightLeg;
			a.x += i * (4 * (wide - 1) + (arm - 1) * 1.6F);
			a.xScale *= arm;
			a.zScale *= arm;
			a.yScale *= 1 + 0.1F * long_ + 0.02F * strong;
			// Whoever has such arms can not press them against the body.
			a.zRot -= i * (0.07F * strong + 0.03F * long_);
			b.xScale *= leg;
			b.zScale *= leg;
		}
		m.head.y -= GeneBody.NECK * neck;
		// Everything else moves up, so the feet stay on the ground.
		float tall = 0.2F * l.grown(Gene.LEGS), up = 12 * tall * (1 - l.lies);
		m.leftLeg.yScale *= 1 + tall;
		m.rightLeg.yScale *= 1 + tall;
		for (ModelPart part : new ModelPart[]{m.head, m.body, m.leftArm, m.rightArm, m.leftLeg, m.rightLeg}) part.y -= up;
		float head = 1 + 0.05F * clever + 0.27F * l.grown(Gene.HEAD);
		m.head.xScale *= head;
		m.head.yScale *= head;
		m.head.zScale *= head;
	}

	private static void lie(HumanoidModel<?> m, Look l) {
		float a = l.lies, breath = Mth.sin(l.mood.time() * 0.08F), twitch = l.work > GeneLab.SHUT && l.work < GeneLab.SPLICED + 10 ? 0.03F * Mth.sin(l.work * 1.9F) * Math.max(0, Mth.sin(l.work * 0.29F)) : 0;
		for (int i = -1; i <= 1; i += 2) {
			ModelPart arm = i > 0 ? m.leftArm : m.rightArm, leg = i > 0 ? m.leftLeg : m.rightLeg;
			arm.xRot = Mth.lerp(a, arm.xRot, -0.41F + twitch);
			arm.yRot = Mth.lerp(a, arm.yRot, 0);
			arm.zRot = Mth.lerp(a, arm.zRot, -i * (0.1F + 0.012F * breath));
			leg.xRot = Mth.lerp(a, leg.xRot, -0.62F + twitch * i);
			leg.yRot = Mth.lerp(a, leg.yRot, -i * 0.05F);
			leg.zRot = Mth.lerp(a, leg.zRot, -i * 0.03F);
		}
		if (!l.asleep) return;
		m.head.xRot = 0.06F + 0.02F * breath + twitch;
		m.head.yRot = 0.12F;
		m.head.zRot = 0.08F;
	}

	/** The skin itself has changed as well. */
	public static void skin(LivingEntityRenderState state, Model<?> model, PoseStack pose, SubmitNodeCollector out, int light) {
		Look l = look(state);
		if (l == null || state.isInvisible || !(model instanceof PlayerModel player) || !(state instanceof AvatarRenderState body)) return;
		int order = 1;
		for (var g : l.genes.entrySet()) {
			if (BARE.contains(g.getKey()) || g.getValue() <= 0) continue;
			out.order(order++).submitModel(player, body, pose, RenderTypes.entityTranslucent(hide(g.getKey())), SHINES.contains(g.getKey()) ? LightCoordsUtil.FULL_BRIGHT : light, OverlayTexture.NO_OVERLAY, Style.alpha(0xFFFFFFFF, Math.min(1, g.getValue()) * shine(g.getKey(), l.mood.time())), null, 0);
		}
	}

	private static float shine(Gene gene, float time) {
		return gene == Gene.EMBER ? 0.82F + 0.18F * Mth.sin(time * 0.11F) : gene == Gene.GLOW ? 0.72F + 0.28F * Mth.sin(time * 0.07F) : 1;
	}

	private static Identifier hide(Gene gene) {
		return Lockout.id("textures/entity/gene_" + gene.id + ".png");
	}

	/** Muscles are made of the same skin as the rest, so they fit everybody. */
	private record Flesh(ModelPart right, ModelPart left, ModelPart chest, ModelPart neck) {
		static Flesh of(boolean slim, boolean clothes) {
			int w = slim ? 3 : 4, over = clothes ? 16 : 0;
			float more = clothes ? 0.25F : 0;
			return new Flesh(bulge(40, 16 + over, slim ? -2 : -3, -2, -2, w, 6, 4, 0.3F + more), bulge(clothes ? 48 : 32, 48, -1, -2, -2, w, 6, 4, 0.3F + more),
					bulge(16, 16 + over, -4, 0, -2.2F, 8, 5, 4, 0.34F + more), bulge(16, 16 + over, -3, -1.1F, -1, 6, 2, 3, 0.2F + more));
		}

		private static ModelPart bulge(int u, int v, float x, float y, float z, int w, int h, int d, float thick) {
			MeshDefinition mesh = new MeshDefinition();
			mesh.getRoot().addOrReplaceChild("bulge", CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d, new CubeDeformation(thick)), PartPose.ZERO);
			return LayerDefinition.create(mesh, 64, 64).bakeRoot();
		}
	}

	/** Hands that are far too big, and a second pair of arms. Cut out of the own skin as well. */
	private record Limbs(List<ModelPart> hand, ModelPart arm) {
		static Limbs of(boolean slim, boolean clothes, boolean left) {
			int w = slim ? 3 : 4, u = left ? clothes ? 48 : 32 : 40, v = left ? 48 : clothes ? 32 : 16;
			float x = left ? -1 : slim ? -2 : -3, more = clothes ? 0.25F : 0;
			return new Limbs(List.of(Flesh.bulge(u, v + 6, x, 4, -2, w, 6, 4, 0.8F + more), Flesh.bulge(u, v + 11, x + (w - 2) / 2F, 5.4F, -4.1F, 2, 3, 2, 0.3F + more)),
					Flesh.bulge(u, v, x, -2, -2, w, 12, 4, more));
		}
	}

	private static final Limbs[] LIMBS = new Limbs[8];

	private static Limbs limbs(AvatarRenderState body, boolean clothes, boolean left) {
		boolean slim = body.skin.model() == PlayerModelType.SLIM;
		int i = (slim ? 4 : 0) + (clothes ? 2 : 0) + (left ? 1 : 0);
		if (LIMBS[i] == null) LIMBS[i] = Limbs.of(slim, clothes, left);
		return LIMBS[i];
	}

	private static void own(ModelPart part, int order, PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState body) {
		out.order(order).submitModelPart(part, pose, RenderTypes.entityTranslucent(body.skin.body().texturePath()), light, OverlayTexture.NO_OVERLAY, null);
	}

	private static void hands(boolean left, PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState body, float g) {
		pose.pushPose();
		// From the wrist on.
		pose.translate(0, 0.4F, 0);
		pose.scale(Mth.lerp(g, 0.75F, 1), Mth.lerp(g, 0.8F, 1), Mth.lerp(g, 0.75F, 1));
		pose.translate(0, -0.4F, 0);
		for (int i = 0; i < 2; i++) if (i == 0 || (left ? body.showLeftSleeve : body.showRightSleeve)) for (ModelPart part : limbs(body, i == 1, left).hand) own(part, i, pose, out, light, body);
		pose.popPose();
	}

	/** They swing against the ones above them. */
	private static void arms(PlayerModel model, PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState body, Look l, float g) {
		for (int s = -1; s <= 1; s += 2) {
			boolean left = s > 0;
			ModelPart above = left ? model.leftArm : model.rightArm;
			pose.pushPose();
			pose.translate(s * 3.9F / 16, 6.4F / 16, 0.4F / 16);
			pose.rotate(Axis.ZP.rotation(-s * (0.42F + 0.05F * Mth.sin(l.mood.time() * 0.06F))));
			pose.rotate(Axis.XP.rotation(-0.22F - above.xRot * 0.55F + 0.05F * Mth.sin(l.mood.time() * 0.05F + s)));
			pose.scale(0.8F * g, 0.8F * g, 0.8F * g);
			for (int i = 0; i < 2; i++) if (i == 0 || (left ? body.showLeftSleeve : body.showRightSleeve)) own(limbs(body, i == 1, left).arm, i, pose, out, light, body);
			pose.popPose();
		}
	}

	private static final Flesh[] FLESH = {Flesh.of(false, false), Flesh.of(false, true), Flesh.of(true, false), Flesh.of(true, true)};

	private static Flesh flesh(AvatarRenderState body, boolean clothes) {
		return FLESH[(body.skin.model() == PlayerModelType.SLIM ? 2 : 0) + (clothes ? 1 : 0)];
	}

	/** Ears, tails, horns and everything else that nobody is born with. */
	private static final class Growth extends RenderLayer<AvatarRenderState, PlayerModel> {
		Growth(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
			super(parent);
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, float yRot, float xRot) {
			Look l = look(state);
			if (l == null || state.isInvisible || HeroView.is(state) || Morphs.is(state)) return;
			PlayerModel model = getParentModel();
			pose.pushPose();
			model.root().translateAndRotate(pose);
			for (GeneBody.Bone bone : GeneBody.Bone.values()) {
				ModelPart part = switch (bone) {
					case HEAD -> model.head;
					case BODY -> model.body;
					case RIGHT_ARM -> model.rightArm;
					case LEFT_ARM -> model.leftArm;
					case RIGHT_LEG -> model.rightLeg;
					case LEFT_LEG -> model.leftLeg;
				};
				pose.pushPose();
				part.translateAndRotate(pose);
				l.genes.forEach((gene, g) -> {
					if (g > 0 && GeneBody.grows(gene, bone)) out.submitCustomGeometry(pose, Pen.hide(), (p, buffer) -> GeneBody.draw(gene, bone, new Pen(p, buffer, light), g, l.mood));
				});
				float strong = l.grown(Gene.MUSCLES);
				if (strong > 0) muscles(bone, pose, out, light, state, strong);
				float big = l.grown(Gene.HANDS), more = l.grown(Gene.ARMS);
				if (big > 0 && (bone == GeneBody.Bone.RIGHT_ARM || bone == GeneBody.Bone.LEFT_ARM)) hands(bone == GeneBody.Bone.LEFT_ARM, pose, out, light, state, big);
				if (more > 0 && bone == GeneBody.Bone.BODY) arms(model, pose, out, light, state, l, more);
				if (bone == GeneBody.Bone.HEAD && l.asleep) {
					pose.scale(1.014F, 1.014F, 1.014F);
					out.order(2).submitCustomGeometry(pose, RenderTypes.entityTranslucent(Lockout.id("textures/entity/ill_shut.png")), (p, buffer) -> FeastView.Face.face(p, buffer, light, 0xFFFFFFFF));
				}
				pose.popPose();
			}
			pose.popPose();
		}
	}

	private static void muscles(GeneBody.Bone bone, PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState body, float strong) {
		boolean arm = bone == GeneBody.Bone.RIGHT_ARM || bone == GeneBody.Bone.LEFT_ARM;
		if (!arm && bone != GeneBody.Bone.BODY) return;
		pose.pushPose();
		pose.scale(Mth.lerp(strong, 0.85F, 1), 1, Mth.lerp(strong, 0.8F, 1));
		for (int i = 0; i < 2; i++) {
			if (i == 1 && !(bone == GeneBody.Bone.BODY ? body.showJacket : bone == GeneBody.Bone.LEFT_ARM ? body.showLeftSleeve : body.showRightSleeve)) continue;
			Flesh flesh = flesh(body, i == 1);
			for (ModelPart part : arm ? List.of(bone == GeneBody.Bone.LEFT_ARM ? flesh.left : flesh.right) : List.of(flesh.chest, flesh.neck)) {
				out.order(i).submitModelPart(part, pose, RenderTypes.entityTranslucent(body.skin.body().texturePath()), light, OverlayTexture.NO_OVERLAY, null);
				if (i == 0) out.order(1).submitModelPart(part, pose, RenderTypes.entityTranslucent(hide(Gene.MUSCLES)), light, OverlayTexture.NO_OVERLAY, null);
			}
		}
		pose.popPose();
	}

	// ------------------------------------------------------------------ the own arm

	private static Map<Gene, Integer> ownGenes() {
		LocalPlayer p = Minecraft.getInstance().player;
		read();
		return p == null || CameraRig.onStage() ? Map.of() : GENES.getOrDefault(p.getUUID(), Map.of());
	}

	/** Before it is drawn: as thick as the others see it, but not so thick that there is nothing else to see. */
	public static void swell(ModelPart arm) {
		Map<Gene, Integer> mine = ownGenes();
		if (mine.containsKey(Gene.MUSCLES) || mine.containsKey(Gene.GORILLA)) arm.xScale = arm.zScale = mine.containsKey(Gene.MUSCLES) ? 1.12F : 1.05F;
	}

	/** After it has been drawn: what lies over it and grows on it. */
	public static void hand(ModelPart arm, PoseStack pose, SubmitNodeCollector out, int light) {
		LocalPlayer player = Minecraft.getInstance().player;
		int order = 1;
		for (var g : ownGenes().entrySet()) {
			Gene gene = g.getKey();
			float grown = GeneBody.grown(EventView.now() - g.getValue());
			if (grown <= 0) continue;
			if (!BARE.contains(gene)) out.order(order++).submitModelPart(arm, pose, RenderTypes.entityTranslucent(hide(gene)), SHINES.contains(gene) ? LightCoordsUtil.FULL_BRIGHT : light, OverlayTexture.NO_OVERLAY, null);
			GeneBody.Bone bone = arm.getInitialPose().x() > 0 ? GeneBody.Bone.LEFT_ARM : GeneBody.Bone.RIGHT_ARM;
			if (!GeneBody.grows(gene, bone) && gene != Gene.MUSCLES && gene != Gene.HANDS) continue;
			pose.pushPose();
			arm.translateAndRotate(pose);
			if (gene == Gene.MUSCLES || gene == Gene.HANDS) {
				if (Minecraft.getInstance().getEntityRenderDispatcher().extractEntity(player, 1) instanceof AvatarRenderState body) {
					if (gene == Gene.MUSCLES) muscles(bone, pose, out, light, body, grown);
					else hands(bone == GeneBody.Bone.LEFT_ARM, pose, out, light, body, grown);
				}
			} else out.submitCustomGeometry(pose, Pen.hide(), (p, buffer) -> GeneBody.draw(gene, bone, new Pen(p, buffer, light), grown, new GeneBody.Mood(EventView.now(), 0, 0, false)));
			pose.popPose();
		}
	}

	// ------------------------------------------------------------------ from the inside

	static void frame(float seconds) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer p = client.player;
		Case c = own();
		float want = 0;
		if (c != null && p != null) {
			float t = c.age();
			if (c.phase == GeneLab.WAKES) woke = c.since;
			if (c.phase == GeneLab.BENDS && p.getVehicle() instanceof GeneChair && client.level.getEntity(c.doctor) != null) face(p, client.level.getEntity(c.doctor).getEyePosition().add(0, -0.18, 0), seconds);
			else turned = 0;
			// They fall shut twice before they stay shut.
			if (c.phase == GeneLab.WORKS) want = t < 5 ? 0.55F : t < 8 ? 0.25F : t < GeneLab.OPENS ? 1.02F : t < GeneLab.OPENS + 5 ? 0.5F : 0.15F;
			if (c.phase == GeneLab.WAKES) want = t < 4 ? 0.2F : t < 9 ? 0.75F : t < 26 ? 0.08F : t < 30 ? 0.5F : 0;
		}
		closed += (want - closed) * (1 - (float) Math.exp(-seconds * (want > 1 ? 11 : 9)));
		if (want == 0 && closed < 0.01F) closed = 0;
	}

	/** Looks up at whoever bends down. */
	private static void face(LocalPlayer p, Vec3 at, float seconds) {
		Vec3 way = at.subtract(p.getEyePosition().add(offset()));
		float yaw = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-way.x, way.z)) - p.getYRot()), pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())) - p.getXRot();
		turned = Math.min(1, turned + seconds * 1.6F);
		float step = (1 - (float) Math.exp(-seconds * 7)) * turned;
		p.setYRot(p.getYRot() + yaw * step);
		p.setXRot(Math.clamp(p.getXRot() + pitch * step, -90, 90));
		p.yRotO += yaw * step;
		p.xRotO += pitch * step;
	}

	/** 1 right after waking up, 0 when everything stands still again. */
	private static float dizzy() {
		float t = EventView.now() - woke;
		return t < 0 || t > DIZZY ? 0 : Style.easeInOut((DIZZY - t) / DIZZY) * Math.min(1, t / 8) * (EventView.calm() ? 0.25F : 1);
	}

	static boolean any() {
		return closed > 0 || dizzy() > 0;
	}

	static float roll() {
		return 3.4F * dizzy() * Mth.sin((EventView.now() - woke) * 0.17F);
	}

	static float zoom() {
		return 1 + 0.03F * dizzy() * Mth.sin((EventView.now() - woke) * 0.12F);
	}

	/** The head of somebody who lies back is further behind. */
	static Vec3 offset() {
		LocalPlayer p = Minecraft.getInstance().player;
		if (p == null || !(p.getVehicle() instanceof GeneChair chair) || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return Vec3.ZERO;
		return Vec3.directionFromRotation(0, chair.getYRot()).scale(-0.3).add(0, -0.1, 0);
	}

	/** The own eyelids, and what one dreams of. */
	public static void lids(Draw d) {
		if (closed <= 0 || CameraRig.onStage() || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
		SickView.lids(d, closed);
		Case c = own();
		if (c == null || c.phase != GeneLab.WORKS || c.gene == null) return;
		float t = c.age(), in = Math.min(Style.easeInOut((t - GeneLab.SHUT - 6) / 20), Style.easeInOut((GeneLab.OPENS - 4 - t) / 14));
		if (in <= 0) return;
		float cx = d.width() / 2F, cy = d.height() / 2F, turn = t * (EventView.calm() ? 0.03F : 0.09F), beat = 0.75F + 0.25F * Mth.sin(t * 0.33F);
		int color = 0xFF4CD87E;
		for (int i = -13; i <= 13; i++) {
			float a = turn + i * 0.42F, x = Mth.cos(a) * 21, z = Mth.sin(a), y = cy + i * 5, fade = in * beat * (1 - Math.abs(i) / 15F);
			boolean new_ = Math.abs(i - (t - 40) * 0.5F + 13) < 3;
			for (float r = -0.8F; r <= 0.8F; r += 0.2F) d.rect(cx + x * r, y, 2, 1, Style.alpha(new_ ? 0xFFFFFFFF : color, 0.6F * fade));
			d.rect(cx + x - 2, y - 2, 4, 4, Style.alpha(new_ ? 0xFFFFFFFF : color, fade * (0.7F + 0.3F * z)));
			d.rect(cx - x - 2, y - 2, 4, 4, Style.alpha(0xFF1F9A58, fade * (0.7F - 0.3F * z)));
		}
	}

	static void tick(ClientLevel level) {
		LocalPlayer me = Minecraft.getInstance().player;
		read();
		for (Case c : cases) {
			int t = (int) c.age();
			if (c.phase == GeneLab.WAKES && t == 1 && me != null && c.who.equals(me.getUUID().toString())) UiSounds.play(Sounds.GENE_WAKE, 1, 0.8F);
			if (c.phase != GeneLab.WORKS || t < GeneLab.SHUT || t > GeneLab.OPENS || t % 24 != 0) continue;
			Entity chair = level.getEntity(c.chair);
			if (chair != null && !(chair.getFirstPassenger() == me && Minecraft.getInstance().options.getCameraType().isFirstPerson()))
				Trip.picture(chair.position().add(Vec3.directionFromRotation(0, chair.getYRot()).scale(-0.6)).add(0, 1.8, 0), new Vec3(0.02, 0.045, 0.01), Lockout.id("textures/entity/sick_z.png"), 0.16F, 30);
		}
	}
}
