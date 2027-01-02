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
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
	private static final Set<Gene> BARE = Set.of(Gene.MUSCLES, Gene.MOUSE, Gene.BIRD, Gene.BRAIN, Gene.OWL, Gene.RHINO, Gene.HANDS, Gene.HEAD, Gene.LEGS, Gene.ARMS, Gene.EYE, Gene.CRYSTAL, Gene.PLANT, Gene.HORNS, Gene.DRAGON, Gene.TENTACLES, Gene.METAL, Gene.SPIDER, Gene.ANTLERS, Gene.FOX, Gene.BONES, Gene.STORM);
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
		Flesh.forget();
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
		Map<Gene, Integer> mine = CameraRig.onStage() ? Map.of() : mirror ? GENES.getOrDefault(p.getUUID(), Map.of()) : with(p.getUUID());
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
		// Real muscles bring their own size. Only what lies over them has to become wider.
		boolean ripped = ripped(state, l), firm = ripped && m instanceof PlayerModel, thighs = thighs(state, l) && m instanceof PlayerModel;
		float bulk = firm ? 0 : strong, wide = 1 + 0.08F * bulk + 0.03F * heavy, arm = 1 + 0.2F * bulk + 0.06F * long_ + 0.03F * heavy, leg = 1 + (thighs ? 0 : 0.08F * strong) + 0.04F * heavy;
		m.body.xScale *= wide;
		m.body.zScale *= 1 + 0.1F * bulk + 0.05F * heavy;
		for (int i = -1; i <= 1; i += 2) {
			ModelPart a = i > 0 ? m.leftArm : m.rightArm, b = i > 0 ? m.leftLeg : m.rightLeg;
			a.x += i * (4 * (wide - 1) + (arm - 1) * 1.6F + (firm ? 0.7F * strong : 0));
			a.xScale *= arm;
			a.zScale *= arm;
			a.yScale *= 1 + 0.1F * long_;
			// Whoever has such arms can not press them against the body.
			a.zRot -= i * (0.12F * strong + 0.03F * long_);
			b.xScale *= leg;
			b.zScale *= leg;
			if (firm) a.visible = false;
			if (thighs) b.visible = false;
		}
		if (firm) m.body.visible = false;
		if (l.grown(Gene.METAL) > 0 && m instanceof PlayerModel) m.rightArm.visible = false;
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

	/** Under armour nobody sees them. */
	private static boolean ripped(Object state, Look l) {
		return l.grown(Gene.MUSCLES) > 0 && state instanceof AvatarRenderState body && plainly(body) && (body.chestEquipment.isEmpty() || body.chestEquipment.is(Items.ELYTRA));
	}

	private static boolean thighs(Object state, Look l) {
		return l.grown(Gene.MUSCLES) > 0 && state instanceof AvatarRenderState body && plainly(body) && body.legsEquipment.isEmpty();
	}

	/** Still has a body of its own. */
	private static boolean plainly(AvatarRenderState body) {
		return !body.isInvisible && !HeroView.is(body) && !Morphs.is(body) && !FatView.is(body) && !BoneBody.is(body);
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

	/** The colour of the face, right below the eye. Whoever is that strong has torn the sleeves off. */
	private static final Flesh.Cloth SKIN = Flesh.plain(10.5F, 13.5F);

	/** What the hand of this skin looks like, with or without gloves. */
	private static Flesh.Cloth palm(boolean left) {
		return left ? Flesh.plain(37.5F, 62.5F) : Flesh.plain(45.5F, 30.5F);
	}

	private static Flesh.Cloth sleeve(AvatarRenderState body, boolean over, boolean left) {
		return Flesh.box(left ? over ? 48 : 32 : 40, left ? 48 : over ? 32 : 16, slim(body) ? 3 : 4, 12, 4, -2, left);
	}

	private static Flesh.Cloth shirt(boolean over) {
		return Flesh.box(16, over ? 32 : 16, 8, 12, 4, 0, false);
	}

	private static Flesh.Cloth trousers(boolean over, boolean left) {
		return Flesh.box(left ? over ? 0 : 16 : 0, left ? 48 : over ? 32 : 16, 4, 12, 4, 0, left);
	}

	private static boolean slim(AvatarRenderState body) {
		return body.skin.model() == PlayerModelType.SLIM;
	}

	private static Identifier own(AvatarRenderState body) {
		return body.skin.body().texturePath();
	}

	private static void flesh(Flesh.Part part, boolean left, Flesh.Cloth cloth, Identifier picture, int color, int order, PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState body) {
		boolean fine = body.distanceToCameraSq < 14 * 14;
		int hurt = LivingEntityRenderer.getOverlayCoords(body, 0);
		out.order(order).submitCustomGeometry(pose, RenderTypes.entityTranslucent(picture), (p, buffer) -> Flesh.draw(part, fine, left, cloth, p, buffer, light, hurt, color));
	}

	private static void hand(boolean left, Flesh.Cloth cloth, PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState body) {
		flesh(Flesh.Part.HAND, left, cloth, own(body), 0xFFFFFFFF, 0, pose, out, light, body);
		flesh(Flesh.Part.HAND, left, Flesh.DETAIL, Flesh.FINE, 0xFFFFFFFF, 1, pose, out, light, body);
	}

	/** Hands that are far too big. */
	private static void hands(boolean left, PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState body, float g, boolean ripped) {
		pose.pushPose();
		pose.translate(slim(body) ? (left ? 0.5F : -0.5F) / 16 : (left ? 1 : -1) / 16F, 6.6F / 16, 0);
		float s = Mth.lerp(g, 0.7F, 1);
		pose.scale(1.16F * s, 0.96F * s, 1.02F * s);
		pose.translate(0, -6.9F / 16, 0);
		hand(left, ripped ? SKIN : palm(left), pose, out, light, body);
		pose.popPose();
	}

	/** A second pair, slimmer than what muscle genes do. They swing against the ones above them. */
	private static void arms(PlayerModel model, PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState body, Look l, float g) {
		for (int s = -1; s <= 1; s += 2) {
			boolean left = s > 0;
			ModelPart above = left ? model.leftArm : model.rightArm;
			pose.pushPose();
			pose.translate(s * 4.2F / 16, 6.1F / 16, 0.2F / 16);
			pose.rotate(Axis.ZP.rotation(-s * (0.5F + 0.05F * Mth.sin(l.mood.time() * 0.06F))));
			pose.rotate(Axis.XP.rotation(-0.3F - above.xRot * 0.55F + 0.05F * Mth.sin(l.mood.time() * 0.05F + s)));
			pose.scale(0.7F * g, 0.76F * g, 0.7F * g);
			for (int i = 0; i < 2; i++) if (i == 0 || (left ? body.showLeftSleeve : body.showRightSleeve)) flesh(Flesh.Part.ARM, left, sleeve(body, i == 1, left), own(body), 0xFFFFFFFF, i, pose, out, light, body);
			flesh(Flesh.Part.ARM, left, Flesh.DETAIL, Flesh.FINE, 0xD0FFFFFF, 2, pose, out, light, body);
			wrist(left, 0.74F, pose);
			hand(left, palm(left), pose, out, light, body);
			pose.popPose();
		}
	}

	/** Where the hand begins on a {@link Flesh.Part#ARM}. */
	private static void wrist(boolean left, float size, PoseStack pose) {
		pose.translate((left ? 1 : -1) / 16F, 8.7F / 16, 0);
		pose.scale(size, size, size);
		pose.translate(0, -6.3F / 16, 0);
	}

	/** Everything the muscle genes do to one limb, made of the own skin and the own clothes. */
	private static void muscles(GeneBody.Bone bone, PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState body, Look l) {
		float strong = l.grown(Gene.MUSCLES), s = Flesh.size(strong);
		boolean left = bone == GeneBody.Bone.LEFT_ARM || bone == GeneBody.Bone.LEFT_LEG, arm = bone == GeneBody.Bone.RIGHT_ARM || bone == GeneBody.Bone.LEFT_ARM, leg = bone == GeneBody.Bone.RIGHT_LEG || bone == GeneBody.Bone.LEFT_LEG;
		if (bone == GeneBody.Bone.HEAD || (leg ? !thighs(body, l) : !ripped(body, l)) || bone == GeneBody.Bone.RIGHT_ARM && l.grown(Gene.METAL) > 0) return;
		Flesh.Part part = arm ? Flesh.Part.ARM : leg ? Flesh.Part.LEG : Flesh.Part.TORSO;
		pose.pushPose();
		pose.scale(s, arm ? 0.88F : 1, s);
		int order = 0;
		if (arm) {
			flesh(part, left, SKIN, own(body), 0xFFFFFFFF, order++, pose, out, light, body);
			// What is left of the sleeve.
			for (int i = 0; i < 2; i++) if (i == 0 || (left ? body.showLeftSleeve : body.showRightSleeve)) flesh(Flesh.Part.SLEEVE, left, sleeve(body, i == 1, left), own(body), 0xFFFFFFFF, i, pose, out, light, body);
		} else {
			for (int i = 0; i < 2; i++) if (i == 0 || (leg ? left ? body.showLeftPants : body.showRightPants : body.showJacket)) flesh(part, left, leg ? trousers(i == 1, left) : shirt(i == 1), own(body), 0xFFFFFFFF, order++, pose, out, light, body);
		}
		// The skin of other genes belongs over it.
		for (var g : l.genes.entrySet()) {
			if (BARE.contains(g.getKey()) || g.getValue() <= 0) continue;
			flesh(part, left, arm ? sleeve(body, false, left) : leg ? trousers(false, left) : shirt(false), hide(g.getKey()), Style.alpha(0xFFFFFFFF, Math.min(1, g.getValue()) * shine(g.getKey(), l.mood.time())), order++, pose, out, SHINES.contains(g.getKey()) ? LightCoordsUtil.FULL_BRIGHT : light, body);
		}
		flesh(part, left, Flesh.DETAIL, Flesh.FINE, 0xFFFFFFFF, order, pose, out, light, body);
		if (arm) {
			flesh(Flesh.Part.SLEEVE, left, Flesh.DETAIL, Flesh.FINE, 0xB0FFFFFF, 2, pose, out, light, body);
			if (l.grown(Gene.HANDS) <= 0) {
				wrist(left, 0.72F, pose);
				hand(left, SKIN, pose, out, light, body);
			}
		}
		pose.popPose();
	}

	/** Fingers of steel. */
	private static void steel(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState body) {
		pose.pushPose();
		wrist(false, 0.78F, pose);
		flesh(Flesh.Part.HAND, false, (t, y, s, v) -> Pen.Skin.METAL.at(0.3F + 0.2F * s, 0.2F + 0.25F * v), Lockout.id("textures/entity/gene_body.png"), 0xFFA8B4C4, 0, pose, out, light, body);
		flesh(Flesh.Part.HAND, false, Flesh.DETAIL, Flesh.FINE, 0xFF909CB0, 1, pose, out, light, body);
		pose.popPose();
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
					if (gene == Gene.SPIDER && g > 0 && bone == GeneBody.Bone.BODY) SpiderLegs.draw(pose, out, light, g, l.mood);
					else if (g > 0 && GeneBody.grows(gene, bone)) out.submitCustomGeometry(pose, Pen.hide(), (p, buffer) -> GeneBody.draw(gene, bone, new Pen(p, buffer, light), g, l.mood));
				});
				muscles(bone, pose, out, light, state, l);
				float big = l.grown(Gene.HANDS), more = l.grown(Gene.ARMS);
				boolean arm = bone == GeneBody.Bone.RIGHT_ARM || bone == GeneBody.Bone.LEFT_ARM, metal = bone == GeneBody.Bone.RIGHT_ARM && l.grown(Gene.METAL) > 0;
				if (big > 0 && arm && !metal) hands(bone == GeneBody.Bone.LEFT_ARM, pose, out, light, state, big, ripped(state, l));
				if (metal) steel(pose, out, light, state);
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

	// ------------------------------------------------------------------ the own arm

	private static Map<Gene, Integer> ownGenes() {
		LocalPlayer p = Minecraft.getInstance().player;
		read();
		return p == null || CameraRig.onStage() ? Map.of() : with(p.getUUID());
	}

	/** The own genes and those that an event lends for a while. */
	private static Map<Gene, Integer> with(UUID who) {
		Map<Gene, Integer> own = GENES.getOrDefault(who, Map.of());
		if (!BodyPowers.lends()) return own;
		Map<Gene, Integer> all = new EnumMap<>(Gene.class);
		all.putAll(own);
		BodyPowers.lend(all);
		return all;
	}

	/** Before it is drawn: as thick as the others see it, but not so thick that there is nothing else to see. */
	public static void swell(ModelPart arm) {
		if (ownGenes().containsKey(Gene.GORILLA)) arm.xScale = arm.zScale = 1.05F;
	}

	/** Whether something else is drawn in place of this arm. */
	public static boolean replaced(ModelPart arm) {
		Map<Gene, Integer> mine = ownGenes();
		return grownUp(mine, Gene.MUSCLES) || arm.getInitialPose().x() < 0 && grownUp(mine, Gene.METAL);
	}

	private static boolean grownUp(Map<Gene, Integer> mine, Gene gene) {
		return mine.containsKey(gene) && EventView.now() > mine.get(gene);
	}

	/** After it has been drawn: what lies over it and grows on it. */
	public static void hand(ModelPart arm, PoseStack pose, SubmitNodeCollector out, int light) {
		Map<Gene, Integer> mine = ownGenes();
		if (mine.isEmpty() || !(Minecraft.getInstance().getEntityRenderDispatcher().extractEntity(Minecraft.getInstance().player, 1) instanceof AvatarRenderState body)) return;
		boolean left = arm.getInitialPose().x() > 0, other = replaced(arm), metal = !left && grownUp(mine, Gene.METAL);
		GeneBody.Bone bone = left ? GeneBody.Bone.LEFT_ARM : GeneBody.Bone.RIGHT_ARM;
		// Armour does not cover the arm in front of the eyes.
		body.chestEquipment = ItemStack.EMPTY;
		body.distanceToCameraSq = 0;
		body.hasRedOverlay = false;
		Map<Gene, Float> genes = new EnumMap<>(Gene.class);
		mine.forEach((gene, since) -> genes.put(gene, GeneBody.grown(EventView.now() - since)));
		Look l = new Look(genes, new GeneBody.Mood(EventView.now(), 0, 0, false), 0, -1, false);
		int order = 1;
		for (var g : genes.entrySet()) {
			Gene gene = g.getKey();
			float grown = g.getValue();
			if (grown <= 0) continue;
			if (!BARE.contains(gene) && !other) out.order(order++).submitModelPart(arm, pose, RenderTypes.entityTranslucent(hide(gene)), SHINES.contains(gene) ? LightCoordsUtil.FULL_BRIGHT : light, OverlayTexture.NO_OVERLAY, null);
			pose.pushPose();
			arm.translateAndRotate(pose);
			if (gene == Gene.MUSCLES) muscles(bone, pose, out, light, body, l);
			else if (gene == Gene.HANDS && !metal) hands(left, pose, out, light, body, grown, grownUp(mine, Gene.MUSCLES));
			else if (GeneBody.grows(gene, bone)) out.submitCustomGeometry(pose, Pen.hide(), (p, buffer) -> GeneBody.draw(gene, bone, new Pen(p, buffer, light), grown, l.mood));
			if (gene == Gene.METAL && metal) steel(pose, out, light, body);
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
