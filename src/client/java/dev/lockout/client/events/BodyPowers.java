package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.CameraRig;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.Gene;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.animal.chicken.ChickenModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ChickenRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.ChickenRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Shows on the body what an event does to it: long arms are long, magnets hang on the back, and whoever jumps like a spring looks like one. */
public final class BodyPowers {
	/** What a player looks like because of the events that run, as grown parts of the gene doctor. */
	private static final Map<String, Gene> GROWN = Map.of("spider", Gene.SPIDER, "frog", Gene.FROG, "speed_boost", Gene.CHEETAH, "force_fists", Gene.HANDS, "thunder_hands", Gene.STORM);
	/** Everybody in these is made of rubber. */
	private static final List<String> SPRINGY = List.of("frog", "super_jump", "hiccups", "moon", "gravity_pulse", "jupiter", "bunny_hop");

	/** @param reach how far an arm stretches at a blow, in blocks @param pack size of the backpack, 1 to 10 */
	private record Look(float squash, float crouch, boolean arms, List<String> worn, float reach, float time, float pack) {
	}

	/** Things that sit on the body while an event runs. The crown belongs to one player only. */
	private static final List<String> WORN = List.of("magnet", "vampire", "moon", "jupiter", "ice_rink", "super_jump", "multi_jump", "player_magnet", "bulldozer", "heavy_load", "home_run", "bunny_hop");

	private static final class Body {
		private float squash, before, speed, crouch, crouchBefore, reach = 5;
		private boolean ground = true, swung;
	}

	private record Gust(Vec3 from, Vec3 look, float since) {
	}

	private record Moved(ItemStack stack, int from, int to) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:body_powers");
	private static final RenderStateDataKey<Boolean> HELMET = RenderStateDataKey.create(() -> "lockout:chicken_helmet");
	private static final Map<Integer, Body> BODIES = new HashMap<>();
	/** Size of every backpack one tick ago and now. */
	private static final Map<java.util.UUID, float[]> PACKS = new HashMap<>();
	private static final List<Gust> GUSTS = new ArrayList<>();
	private static final List<Moved> MOVED = new ArrayList<>();
	private static final ItemStack[] BAR = new ItemStack[9];
	private static float shuffled = -100, heat, heatBefore;

	private BodyPowers() {
	}

	public static void init() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof ChickenRenderer chicken) helper.register(new Helmet(chicken));
		});
	}

	static void clear() {
		BODIES.clear();
		PACKS.clear();
		GUSTS.clear();
		TRAILS.clear();
		MOVED.clear();
		shuffled = -100;
		heat = heatBefore = 0;
	}

	private static boolean on(String id) {
		return !CameraRig.onStage() && EventView.active(id);
	}

	/** Parts that grow for as long as an event lasts. The number is the time they began to. */
	static void lend(Map<Gene, Integer> to) {
		if (CameraRig.onStage()) return;
		for (EventView.Live l : EventView.live()) {
			Gene gene = GROWN.get(l.id());
			if (gene == null || !l.started() || to.containsKey(gene)) continue;
			// Shrinks away again at the end.
			to.put(gene, l.def().seconds() > 0 && l.left() < 16 ? (int) (EventView.now() - l.left()) : l.begin());
		}
	}

	static boolean lends() {
		if (CameraRig.onStage()) return false;
		for (EventView.Live l : EventView.live()) if (l.started() && GROWN.containsKey(l.id())) return true;
		return false;
	}

	private static boolean springy() {
		for (String id : SPRINGY) if (on(id)) return true;
		return false;
	}

	// ------------------------------------------------------------------ every tick

	static void tick(ClientLevel level) {
		float now = EventView.now();
		GUSTS.removeIf(g -> now - g.since > 11);
		boolean heavy = on("jupiter");
		boolean springy = springy(), frog = on("frog"), long_ = on("long_arms"), fists = on("force_fists") || on("recoil");
		LocalPlayer own = Minecraft.getInstance().player;
		if (!springy && !long_ && !fists) BODIES.clear();
		else for (AbstractClientPlayer p : level.players()) {
			Body b = BODIES.computeIfAbsent(p.getId(), i -> new Body());
			b.before = b.squash;
			b.crouchBefore = b.crouch;
			if (springy) {
				double up = p.getY() - p.yo;
				if (p.onGround() && !b.ground) b.speed -= 0.34F;
				if (!p.onGround() && b.ground && up > 0) b.speed += 0.3F;
				b.speed = (b.speed + ((p.onGround() ? 0 : (float) Math.clamp(up * 0.45, -0.18, 0.3)) - (heavy && p.onGround() ? 0.13F : 0) - b.squash) * 0.34F) * 0.74F;
				b.squash = Math.clamp(b.squash + b.speed, -0.4F, 0.36F);
				b.ground = p.onGround();
				b.crouch = frog && p.isShiftKeyDown() && p.onGround() ? Math.min(1, b.crouch + 0.05F) : b.crouch * 0.4F;
			} else b.squash = b.crouch = 0;
			boolean swings = p.getSwingAnimation(1) > 0;
			if (swings && !b.swung) {
				HitResult hit = p.pick(16, 1, false);
				b.reach = (float) Math.clamp(hit.getLocation().distanceTo(p.getEyePosition()), 1.5, 15);
				if (p == own && Minecraft.getInstance().hitResult != null && Minecraft.getInstance().hitResult.getType() != HitResult.Type.MISS)
					b.reach = (float) Math.clamp(Minecraft.getInstance().hitResult.getLocation().distanceTo(p.getEyePosition()), 1.5, 15);
				if (fists) {
					GUSTS.add(new Gust(p.getEyePosition().add(0, -0.25, 0), p.getLookAngle(), now));
					if (p == own) EventCamera.shake(0.35F);
				}
			}
			b.swung = swings;
		}
		if (on("sonic") || on("speed_boost") || on("no_limit")) {
			for (AbstractClientPlayer p : level.players()) {
				var way = TRAILS.computeIfAbsent(p.getId(), i -> new java.util.ArrayDeque<>());
				if (!way.isEmpty() && way.getFirst().distanceTo(p.position()) > 8) way.clear();
				way.addFirst(p.position());
				while (way.size() > 14) way.removeLast();
			}
		} else TRAILS.clear();
		if (on("heavy_load")) {
			var sizes = EventView.get("heavy_load").data().getCompoundOrEmpty("packs");
			for (AbstractClientPlayer p : level.players()) {
				int size = sizes.getIntOr(p.getStringUUID(), 1);
				float[] pack = PACKS.computeIfAbsent(p.getUUID(), i -> new float[]{size, size});
				pack[0] = pack[1];
				pack[1] += Math.clamp((size - pack[1]) * 0.25F, -0.5F, 0.5F);
				if (Math.abs(size - pack[1]) < 0.01F) pack[1] = size;
			}
		} else PACKS.clear();
		heatBefore = heat;
		int[] gauge = on("hot_hand") ? EventView.gauge("hot_hand") : null;
		heat += ((gauge == null ? 0 : gauge[0] / 100F) - heat) * 0.3F;
		if (own != null && on("hotbar_shuffle")) {
			List<Moved> moved = new ArrayList<>();
			boolean[] taken = new boolean[9];
			boolean changed = false;
			for (int i = 0; i < 9; i++) {
				ItemStack is = own.getInventory().getItem(i);
				if (is.isEmpty()) continue;
				int from = i;
				// The same one from before, the nearest if there are several.
				for (int far = 0; far < 9; far++) {
					int a = i - far, b = i + far, hit = fits(is, a, taken) ? a : fits(is, b, taken) ? b : -1;
					if (hit < 0) continue;
					from = hit;
					taken[hit] = true;
					break;
				}
				changed |= from != i;
				moved.add(new Moved(is.copy(), from, i));
			}
			if (changed && moved.stream().filter(m -> m.from != m.to).count() > 0 && Minecraft.getInstance().gui.screen() == null) {
				MOVED.clear();
				MOVED.addAll(moved);
				shuffled = now;
			}
			for (int i = 0; i < 9; i++) BAR[i] = own.getInventory().getItem(i).copy();
		} else java.util.Arrays.fill(BAR, null);
	}

	private static boolean fits(ItemStack stack, int slot, boolean[] taken) {
		return slot >= 0 && slot < 9 && !taken[slot] && BAR[slot] != null && ItemStack.isSameItemSameComponents(BAR[slot], stack) && BAR[slot].getCount() == stack.getCount();
	}

	// ------------------------------------------------------------------ players

	public static void extract(Entity entity, EntityRenderState state) {
		if (entity instanceof Chicken c) {
			state.setData(HELMET, c.getItemBySlot(EquipmentSlot.HEAD).isEmpty() ? null : Boolean.TRUE);
			return;
		}
		BoneBody.extract(entity, state);
		if (!(entity instanceof Player) || !(state instanceof AvatarRenderState)) return;
		boolean arms = on("long_arms");
		List<String> worn = new ArrayList<>();
		for (String id : WORN) if (on(id)) worn.add(id);
		EventView.Live crown = CameraRig.onStage() ? null : EventView.get("crown");
		if (crown != null && crown.started() && crown.data().getIntOr("holderId", -1) == entity.getId()) worn.add("crown");
		Body b = BODIES.get(entity.getId());
		if (!arms && worn.isEmpty() && b == null) {
			state.setData(LOOK, null);
			return;
		}
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		float[] pack = PACKS.get(entity.getUUID());
		state.setData(LOOK, new Look(b == null ? 0 : Mth.lerp(partial, b.before, b.squash), b == null ? 0 : Mth.lerp(partial, b.crouchBefore, b.crouch), arms, worn, b == null ? 5 : b.reach, EventView.now(), pack == null ? 1 : Mth.lerp(partial, pack[0], pack[1])));
	}

	private static Look look(Object state) {
		return state instanceof EntityRenderState s ? s.getData(LOOK) : null;
	}

	/** As much as it gets longer it gets thinner. */
	public static void pose(LivingEntityRenderState state, PoseStack pose) {
		Look l = look(state);
		if (l == null) return;
		float tremble = l.crouch > 0.9F ? 0.02F * Mth.sin(l.time * 2.6F) : 0;
		float tall = (1 + l.squash) * (1 - 0.34F * l.crouch) + tremble;
		if (Math.abs(tall - 1) < 0.002F) return;
		float wide = 1 / Mth.sqrt(tall);
		pose.scale(wide, tall, wide);
	}

	/** Length of a long arm, 1 is a normal one. */
	private static float length(Look l, AvatarRenderState s, boolean main) {
		float swing = main ? Mth.sin(Math.min(1, s.swingAnimation) * Mth.PI) : 0;
		return Mth.lerp(swing, 1.8F, Math.max(1.8F, l.reach * 16 / 12 * 0.94F));
	}

	public static void model(Model<?> model, Object state) {
		BoneBody.model(model, state);
		Look l = look(state);
		if (l == null || !l.arms || !(model instanceof HumanoidModel<?> m) || !(state instanceof AvatarRenderState s)) return;
		for (int i = -1; i <= 1; i += 2) {
			ModelPart arm = i > 0 ? m.leftArm : m.rightArm;
			boolean main = (s.mainArm == HumanoidArm.LEFT) == i > 0;
			float swing = main ? Mth.sin(Math.min(1, s.swingAnimation) * Mth.PI) : 0;
			// At rest they are carried with bent shoulders, otherwise they would drag over the ground. They swing late, like rubber.
			float walk = s.walkAnimationSpeed;
			float x = arm.xRot * 0.8F - 0.42F + 0.16F * Mth.sin(l.time * 0.21F + i) * (0.3F + walk), z = i * -(0.34F + 0.1F * Mth.sin(l.time * 0.13F + i * 1.3F));
			float aim = Style.easeOut(swing * 1.6F);
			arm.xRot = Mth.lerp(aim, x, -Mth.HALF_PI + s.xRot * Mth.DEG_TO_RAD);
			arm.yRot = Mth.lerp(aim, arm.yRot, s.yRot * Mth.DEG_TO_RAD);
			arm.zRot = Mth.lerp(aim, z, 0);
			arm.yScale = length(l, s, main);
			arm.xScale *= Mth.lerp(aim, 0.9F, 0.78F);
			arm.zScale *= Mth.lerp(aim, 0.9F, 0.78F);
		}
	}

	/** What a long arm holds is at its end, and as large as ever. */
	public static void hand(Object state, HumanoidArm arm, PoseStack pose) {
		BoneBody.hold(state, arm, pose);
		Look l = look(state);
		if (l == null || !l.arms || !(state instanceof AvatarRenderState s)) return;
		float length = length(l, s, s.mainArm == arm), wide = Mth.lerp(Style.easeOut(Mth.sin(Math.min(1, s.mainArm == arm ? s.swingAnimation : 0) * Mth.PI) * 1.6F), 0.9F, 0.78F);
		pose.scale(1 / wide, 1 / length, 1 / wide);
		pose.translate(0, (length - 1) * 10 / 16, 0);
	}

	/** On top of the skin. */
	public static void skin(LivingEntityRenderState state, Model<?> model, PoseStack pose, SubmitNodeCollector out, int light) {
		BoneBody.skin(state, model, pose, out, light);
		Look l = look(state);
		if (l == null || l.worn.isEmpty() || state.isInvisible || !(model instanceof HumanoidModel<?> m)) return;
		for (String id : l.worn) switch (id) {
			case "magnet", "player_magnet" -> on(m.body, pose, out, light, pen -> magnet(pen, l.time));
			case "vampire" -> {
				float speed = Math.min(1, state.walkAnimationSpeed);
				boolean falls = state instanceof AvatarRenderState s && !s.isCrouching && Math.abs(l.squash) > 0.1F;
				on(m.body, pose, out, light, pen -> cape(pen, l.time, speed, falls));
				on(m.head, pose, out, light, BodyPowers::fangs);
			}
			case "moon" -> {
				on(m.head, pose, out, light, BodyPowers::astronaut);
				on(m.body, pose, out, light, pen -> tank(pen, l.time));
			}
			case "bulldozer" -> {
				on(m.body, pose, out, light, pen -> blade(pen, l.time, Math.min(1, state.walkAnimationSpeed)));
				on(m.head, pose, out, light, BodyPowers::helmet);
			}
			case "bunny_hop" -> {
				on(m.head, pose, out, light, pen -> ears(pen, l.time, l.squash));
				on(m.body, pose, out, light, pen -> pen.ball(0, 10.6F, 3.4F, 1.9F, 0xFFF7F3EE).ball(0.6F, 10.1F, 4.2F, 1.3F, 0xFFFFFFFF));
			}
			case "home_run" -> on(m.head, pose, out, light, BodyPowers::cap);
			case "heavy_load" -> on(m.body, pose, out, light, pen -> backpack(pen, l.pack, state.walkAnimationPos, Math.min(1, state.walkAnimationSpeed)));
			case "crown" -> on(m.head, pose, out, light, pen -> crown(pen, l.time));
			case "jupiter", "ice_rink", "super_jump", "multi_jump" -> {
				for (ModelPart leg : List.of(m.leftLeg, m.rightLeg)) on(leg, pose, out, light, pen -> sole(pen, id, l.time, l.squash));
			}
			default -> {
			}
		}
	}

	private static void on(ModelPart part, PoseStack pose, SubmitNodeCollector out, int light, java.util.function.Consumer<Pen> draw) {
		pose.pushPose();
		part.translateAndRotate(pose);
		out.submitCustomGeometry(pose, Pen.ink(), (p, buffer) -> draw.accept(new Pen(p, buffer, light)));
		pose.popPose();
	}

	/** Black outside, red inside, with a collar that stands up. It hangs in strips, so it can wave. */
	private static void cape(Pen pen, float time, float speed, boolean falls) {
		int black = 0xFF1B1620, edge = 0xFF2A2130, red = 0xFFB3162A, deep = 0xFF7E0F20, gold = 0xFFE5B93C;
		int strips = 6, rows = 6;
		for (int i = 0; i < strips; i++) {
			float x = (i - (strips - 1) / 2F);
			pen.push().move(x * 1.75F, 0.2F, 2.4F);
			for (int k = 0; k < rows; k++) {
				float wave = Mth.sin(time * (0.12F + 0.3F * speed) - k * 0.8F + i * 0.75F);
				float bend = (k == 0 ? 0.1F + 0.55F * speed + (falls ? 0.7F : 0) : 0.05F * speed) + wave * (0.035F + 0.1F * speed);
				pen.turn(bend, 0, 0);
				float w = 1 + k * 0.075F, long_ = k == rows - 1 ? 2.2F + (i % 2 == 0 ? 1.4F : 0) : 3.1F;
				pen.box(-w, 0, 0.12F, w, long_, 0.4F, i == 0 || i == strips - 1 ? edge : black);
				pen.box(-w, 0, -0.14F, w, long_, 0.12F, k == rows - 1 ? deep : red);
				pen.move(x * 0.16F, 3, 0);
			}
			pen.pop();
		}
		for (int i = -1; i <= 1; i += 2) {
			// The collar opens like a cup around the neck.
			pen.push().move(i * 4.1F, 0.4F, 0.6F).turn(0.1F, 0, i * 0.3F);
			pen.box(-0.3F, -4.6F, -1.6F, 0.3F, 0, 3, black);
			pen.box(i > 0 ? -0.55F : 0.3F, -4.3F, -1.4F, i > 0 ? -0.3F : 0.55F, 0, 2.8F, red);
			pen.pop();
			pen.box(i * 2.4F - 1.9F, -0.3F, -2.4F, i * 2.4F + 1.9F, 0.5F, 2.6F, black);
		}
		pen.push().move(0, 0.4F, 3.3F).turn(-0.28F, 0, 0);
		pen.box(-4.4F, -4.8F, -0.3F, 4.4F, 0, 0.3F, black);
		pen.box(-4.1F, -4.4F, -0.5F, 4.1F, 0, -0.3F, red);
		pen.pop();
		pen.box(-0.9F, -0.1F, -2.8F, 0.9F, 1.7F, -2.35F, gold);
		pen.box(-0.5F, 0.3F, -3, 0.5F, 1.3F, -2.75F, red);
	}

	private static void fangs(Pen pen) {
		for (int i = -1; i <= 1; i += 2) {
			pen.box(i * 1.1F - 0.35F, -1.75F, -4.3F, i * 1.1F + 0.35F, -0.9F, -3.95F, 0xFFFFFBF2);
			pen.box(i * 1.1F - 0.18F, -0.9F, -4.25F, i * 1.1F + 0.18F, -0.35F, -4, 0xFFFFFBF2);
		}
		pen.box(-1.5F, -2.05F, -4.2F, 1.5F, -1.7F, -3.95F, 0xFF5E0A16);
	}

	/** Open at the front, so everybody still sees who it is. */
	private static void astronaut(Pen pen) {
		int white = 0xFFF1F3F6, grey = 0xFFB9C0CB, gold = 0xFFF0B63A, red = 0xFFD8302C;
		pen.box(-5.2F, -9.4F, -4.6F, 5.2F, -8.6F, 5, white);
		pen.box(-5.2F, -8.6F, 4.6F, 5.2F, 0.4F, 5.4F, white);
		for (int i = -1; i <= 1; i += 2) {
			pen.box(i * 4.95F - 0.35F, -8.6F, -4.2F, i * 4.95F + 0.35F, 0.4F, 4.7F, white);
			pen.box(i * 4.6F - 0.6F, -8.8F, -5.2F, i * 4.6F + 0.6F, 0, -4.4F, grey);
			// Earphones and a lamp on each side.
			pen.box(i * 5.7F - 0.5F, -5.6F, -1.6F, i * 5.7F + 0.5F, -2.4F, 1.6F, red);
			pen.glow(true).box(i * 5.7F - 0.4F, -7.6F, -4.4F, i * 5.7F + 0.4F, -6.6F, -3.2F, 0xFFFFF3C0).glow(false);
		}
		pen.box(-5.2F, -9.2F, -5.2F, 5.2F, -8.4F, -4.4F, grey);
		pen.box(-5.2F, -0.5F, -5.2F, 5.2F, 0.4F, -4.4F, grey);
		// The visor is pushed up.
		pen.push().move(0, -9.2F, -4.4F).turn(-0.42F, 0, 0);
		pen.box(-4.6F, -0.3F, -0.6F, 4.6F, 0.25F, 5.6F, gold);
		pen.box(-3.9F, -0.34F, 0.4F, -1.4F, -0.28F, 4.6F, 0xFFFFE9A8);
		pen.pop();
	}

	private static void tank(Pen pen, float time) {
		int white = 0xFFE9ECF1, grey = 0xFFA9B1BE, dark = 0xFF5B6270;
		pen.box(-3.8F, 0.4F, 2.1F, 3.8F, 9.6F, 5.4F, white);
		pen.box(-3, 1.2F, 5.3F, 3, 4, 5.8F, grey);
		for (int i = -1; i <= 1; i += 2) {
			pen.box(i * 2 - 1.2F, 5, 5.2F, i * 2 + 1.2F, 10.6F, 7, grey);
			pen.box(i * 2 - 0.7F, 4.4F, 5.5F, i * 2 + 0.7F, 5, 6.7F, dark);
			pen.box(i * 3 - 0.6F, -0.2F, -2.4F, i * 3 + 0.6F, 0.4F, 2.4F, grey);
			pen.box(i * 3 - 0.6F, 0, -2.45F, i * 3 + 0.6F, 7.6F, -2.05F, grey);
		}
		pen.box(-2, 3.2F, -3, 2, 6, -2.1F, white);
		int[] lamps = {0xFFFF4A3C, 0xFF58E06A, 0xFF4AA8FF};
		for (int i = 0; i < 3; i++) {
			boolean lit = (Mth.floor(time / 9) + i) % 3 == 0;
			pen.glow(lit).box(-1.6F + i * 1.2F, 3.8F, -3.2F, -0.8F + i * 1.2F, 4.6F, -2.95F, lit ? lamps[i] : Style.mix(lamps[i], 0xFF000000, 0.5F)).glow(false);
		}
	}

	/** A shovel as wide as the way it clears, on two arms from the hips. */
	private static void blade(Pen pen, float time, float speed) {
		int yellow = 0xFFF6B81C, dark = 0xFF3A3D45, steel = 0xFFC9D0D9;
		float shake = speed * 0.25F * Mth.sin(time * 2.9F);
		pen.box(-4.4F, 9.4F, -2.5F, 4.4F, 11.4F, 2.5F, dark);
		for (int i = -1; i <= 1; i += 2) pen.box(i * 4.7F - 0.6F, 9.8F, -9, i * 4.7F + 0.6F, 11, 1.5F, yellow);
		pen.push().move(0, 7.6F + shake, -9.6F);
		for (int k = 0; k < 6; k++) {
			// Bent like a real one.
			float a = (k - 2.5F) / 2.5F;
			pen.box(-9, k * 1.7F, -1.7F * a * a, 9, k * 1.7F + 1.72F, 0.7F - 1.7F * a * a, k == 5 ? steel : k == 0 ? dark : yellow);
		}
		for (int i = 0; i < 6; i++) pen.box(-8.8F + i * 3.2F, 10.2F, -2.5F, -7.2F + i * 3.2F, 11.2F, -1.2F, steel);
		for (int i = 0; i < 9; i++) pen.box(-9.05F + i * 2.02F, 0.1F, -1.8F, -8.05F + i * 2.02F, 1.6F, -1.5F, 0xFFF2F2F2);
		pen.pop();
	}

	/** Half the width, upper edge, lower edge and depth of the bag for each of the ten sizes. */
	private static final float[][] BAGS = {{2.5F, 2.2F, 7.6F, 2.2F}, {3.2F, 1.4F, 9, 3.1F}, {3.9F, 0.8F, 10.2F, 3.9F}, {4.5F, 0.2F, 11, 4.8F}, {5.1F, -1.4F, 11.4F, 5.8F},
			{5.8F, -3.4F, 11.6F, 7}, {6.6F, -5.8F, 11.8F, 8.2F}, {7.6F, -8.6F, 12, 9.6F}, {8.8F, -11.8F, 12, 11.2F}, {10.2F, -15.4F, 12, 13}};

	/** How far something that belongs to the backpack from a size on has come out, a bit too large for a moment. */
	private static float grown(float size, int from) {
		float f = Math.clamp(size - from + 1, 0F, 1F);
		return f + 0.35F * Mth.sin(f * Mth.PI) * f;
	}

	/**
	 * From a small pouch to half a household. The bag sits tight, only what hangs on it swings along with the legs.
	 * @param size 1 to 10, anything between while it grows @param step how far the legs have walked
	 */
	private static void backpack(Pen pen, float size, float step, float speed) {
		int leather = 0xFF9A6236, light = 0xFFAE7445, dark = 0xFF6E4322, brass = 0xFFE2B94A, iron = 0xFF3C4048;
		int k = Math.clamp((int) size, 1, 9);
		float[] bag = new float[4];
		for (int i = 0; i < 4; i++) bag[i] = Mth.lerp(size - k, BAGS[k - 1][i], BAGS[k][i]);
		float w = bag[0], top = bag[1], low = bag[2], back = 2.1F + bag[3], swing = Mth.sin(step * 0.6662F) * 0.3F * speed;
		// What is higher than the shoulders stays behind the head.
		float front = top < 0 ? 5.4F : 2.1F, middle = (Math.max(front, 2.1F) + back) / 2, thick = Math.min(1, 0.45F + size * 0.06F);
		for (int i = -1; i <= 1; i += 2) {
			float x = i * 2.9F;
			pen.box(x - 0.7F, -0.35F, -2.45F, x + 0.7F, 0.35F, 2.6F, dark);
			pen.box(x - 0.7F, 0, -2.5F, x + 0.7F, Math.min(9, low), -2.05F, dark);
			pen.box(x - 0.7F, Math.min(9, low) - 0.7F, -2.5F, x + 0.7F, Math.min(9, low), 2.6F, dark);
		}
		pen.box(-w, Math.max(0, top), 2.1F, w, low, back, leather);
		if (top < 0) pen.box(-w, top, front, w, 0, back, leather);
		// Seams at the bottom and along the back.
		pen.box(-w - 0.15F, low - 1.1F, 2.2F, w + 0.15F, low + 0.1F, back + 0.15F, dark);
		// The lid with its two belts.
		float lid = top + (low - top) * 0.3F;
		pen.box(-w - 0.3F, top - 0.7F, front - 0.1F, w + 0.3F, top + 0.2F, back + 0.4F, dark);
		pen.box(-w - 0.3F, top, back - 0.2F, w + 0.3F, lid, back + 0.4F, dark);
		for (int i = -1; i <= 1; i += 2) {
			float x = i * w * 0.58F;
			pen.box(x - 0.55F * thick, top - 0.9F, back + 0.3F, x + 0.55F * thick, lid + 1.6F * thick, back + 0.75F, light);
			pen.box(x - 0.8F * thick, lid + 0.2F, back + 0.5F, x + 0.8F * thick, lid + 1.5F * thick, back + 1, brass);
		}
		// 2: a pocket at the back.
		piece(pen, size, 2, 0, low - 0.6F, back, p -> {
			float a = w * 0.62F, h = (low - lid) * 0.62F, d = 0.9F + size * 0.16F;
			p.box(-a, -h, 0, a, 0, d, light);
			p.box(-a - 0.2F, -h - 0.3F, 0, a + 0.2F, -h * 0.68F, d + 0.25F, dark);
			p.box(-0.6F, -h * 0.76F, d + 0.1F, 0.6F, -h * 0.52F, d + 0.5F, brass);
		});
		// 3: pockets on both sides.
		for (int i = -1; i <= 1; i += 2) {
			int side = i;
			piece(pen, size, 3, i * w, low - 0.8F, (2.1F + back) / 2, p -> {
				float d = (back - 2.1F) * 0.34F, h = 3.2F + size * 0.25F, out = side * (1 + size * 0.09F);
				p.box(Math.min(0, out), -h, -d, Math.max(0, out), 0, d, light);
				p.box(Math.min(0, out * 1.15F), -h - 0.3F, -d - 0.2F, Math.max(0, out * 1.15F), -h + 0.9F, d + 0.2F, dark);
			});
		}
		// 4: a rolled up blanket on top.
		float roll = 1.3F + size * 0.11F, ground = top - 0.7F;
		piece(pen, size, 4, 0, ground, Math.max(middle, 4.4F + roll), p -> roll(p, 0, -roll, 0, w + 1.4F, roll, 0xFFB23A34, 0xFF9C2F2B));
		// 5: a pan.
		piece(pen, size, 5, w + 0.4F, Math.max(top, -3) + 1.6F, middle + 0.8F, p -> {
			p.turn(swing, 0, -0.06F);
			p.box(0, -0.4F, -0.5F, 0.6F, 4, 0.5F, iron);
			p.box(0, 4, -2.6F, 1.1F, 9.2F, 2.6F, 0xFF4A4F59);
			p.box(1, 4.6F, -2, 1.25F, 8.6F, 2, 0xFF2E3138);
		});
		// 6: a lantern.
		piece(pen, size, 6, -w - 2, Math.max(top, -4) + 1.4F, middle + 0.8F, p -> {
			p.box(-0.3F, -0.5F, -0.3F, 2.2F, 0.1F, 0.3F, dark);
			p.turn(swing * 1.3F, 0, 0);
			p.box(-0.2F, 0, -0.2F, 0.2F, 2.4F, 0.2F, iron);
			p.box(-1.5F, 2.4F, -1.5F, 1.5F, 3, 1.5F, iron);
			p.glow(true).box(-1.2F, 3, -1.2F, 1.2F, 5.8F, 1.2F, 0xFFFFD27A).glow(false);
			p.box(-1.5F, 5.8F, -1.5F, 1.5F, 6.4F, 1.5F, iron);
		});
		// 7: a pickaxe across the back.
		piece(pen, size, 7, 0, (top + low) / 2 - 1, back + 1.1F, p -> {
			p.turn(0, 0, 0.72F);
			p.box(-0.6F, -9, 0, 0.6F, 8, 1.1F, 0xFF7A5230);
			p.box(-4.6F, -9.6F, -0.1F, 4.6F, -7.8F, 1.3F, 0xFF62DCD2);
			for (int i = -1; i <= 1; i += 2) p.box(i * 5.2F - 1, -8.9F, 0, i * 5.2F + 1, -6.6F, 1.2F, 0xFF3DB5AE);
		});
		// 8: a chest on top of the blanket.
		float chest = ground - roll * 2;
		piece(pen, size, 8, 0, chest, middle, p -> {
			p.box(-5, -7.4F, -3.9F, 5, 0, 3.9F, 0xFFA8752F);
			p.box(-5.2F, -5.2F, -4.1F, 5.2F, -4.5F, 4.1F, 0xFF4A3216);
			for (int i = -1; i <= 1; i += 2) {
				p.box(i * 4.8F - 0.5F, -7.6F, -4.1F, i * 4.8F + 0.5F, 0, 4.1F, 0xFF6B4A1E);
				p.box(i * 2.8F - 0.5F, -7.8F, -4.2F, i * 2.8F + 0.5F, 0.4F, 4.2F, dark);
			}
			p.box(-0.9F, -5.8F, 3.9F, 0.9F, -3.4F, 4.8F, 0xFFD9DDE4);
		});
		// 9: a barrel on each side.
		for (int i = -1; i <= 1; i += 2) {
			int side = i;
			piece(pen, size, 9, i * w, top + 1.2F, middle + 1, p -> {
				p.move(side * 2.9F, 0, 0);
				for (int j = 0; j < 2; j++) {
					p.push().turn(0, j * Mth.PI / 4, 0);
					p.box(-2.5F, -3.4F, -2.5F, 2.5F, 3.8F, 2.5F, j == 0 ? 0xFF8A6138 : 0xFF7B5530);
					p.box(-2.7F, -2.5F, -2.7F, 2.7F, -1.7F, 2.7F, iron);
					p.box(-2.7F, 2.1F, -2.7F, 2.7F, 2.9F, 2.7F, iron);
					p.pop();
				}
			});
		}
		// 10: and on top of everything an anvil.
		piece(pen, size, 10, 0, chest - 7.6F, middle, p -> {
			int steel = 0xFF50545E;
			p.box(-3.6F, -1.4F, -3.2F, 3.6F, 0, 3.2F, steel);
			p.box(-2.4F, -2.2F, -2.2F, 2.4F, -1.4F, 2.2F, 0xFF444851);
			p.box(-1.5F, -4.6F, -1.3F, 1.5F, -2.2F, 1.3F, steel);
			p.box(-5.2F, -8, -2.6F, 5.2F, -4.6F, 2.6F, 0xFF5E636E);
		});
	}

	/** Something on the backpack that is there from a size on. It grows out of the place where it is fixed. */
	private static void piece(Pen pen, float size, int from, float x, float y, float z, java.util.function.Consumer<Pen> draw) {
		float f = grown(size, from);
		if (f < 0.02F) return;
		pen.push().move(x, y, z).size(f);
		draw.accept(pen);
		pen.pop();
	}

	private static void roll(Pen pen, float x, float y, float z, float w, float r, int cloth, int shade) {
		for (int i = 0; i < 4; i++) {
			pen.push().move(x, y, z).turn(i * Mth.PI / 8, 0, 0);
			pen.box(-w, -r, -r, w, r, r, i % 2 == 0 ? cloth : shade);
			pen.box(-w - 0.1F, -r * 0.55F, -r * 0.55F, w + 0.1F, r * 0.55F, r * 0.55F, 0xFFE7CFA6);
			pen.pop();
		}
		for (int i = -1; i <= 1; i += 2) pen.box(x + i * w * 0.55F - 0.6F, y - r - 0.3F, z - r - 0.3F, x + i * w * 0.55F + 0.6F, y + r, z + r + 0.3F, 0xFF6E4322);
	}

	/** Long ears that lag behind every hop. */
	private static void ears(Pen pen, float time, float squash) {
		for (int i = -1; i <= 1; i += 2) {
			pen.push().move(i * 2.1F, -7.6F, 0.4F).turn(-0.12F - squash * 1.1F + 0.04F * Mth.sin(time * 0.17F + i), 0, i * 0.14F);
			for (int k = 0; k < 4; k++) {
				float w = k == 0 ? 1.1F : k == 3 ? 0.9F : 1.4F;
				pen.box(-w, -2.4F, -0.5F, w, 0.1F, 0.5F, 0xFFF4EDE4);
				pen.box(-w * 0.55F, -2.4F, -0.62F, w * 0.55F, 0.1F, -0.45F, 0xFFF3A9B5);
				pen.move(0, -2.3F, 0).turn(-squash * 0.7F - (i < 0 && k == 1 ? 0.35F : 0), 0, 0);
			}
			pen.pop();
		}
	}

	/** For the pros at the plate. */
	private static void cap(Pen pen) {
		int blue = 0xFF2350B8, dark = 0xFF1A3C8C;
		pen.box(-4.5F, -8.8F, -4.5F, 4.5F, -6.3F, 4.5F, blue);
		pen.box(-3.9F, -9.6F, -3.9F, 3.9F, -8.8F, 3.9F, blue);
		pen.box(-0.7F, -10.1F, -0.7F, 0.7F, -9.6F, 0.7F, 0xFFD8302C);
		pen.box(-4, -6.9F, -8, 4, -6.3F, -4.4F, 0xFFD8302C);
		pen.box(-4.55F, -6.8F, -4.6F, 4.55F, -6.2F, 4.6F, dark);
		pen.box(-1.5F, -8.6F, -4.75F, 1.5F, -8, -4.5F, 0xFFF5F5F5);
		pen.box(-0.4F, -8, -4.75F, 0.4F, -6.9F, -4.5F, 0xFFF5F5F5);
	}

	private static void helmet(Pen pen) {
		int yellow = 0xFFFFC62A, dark = 0xFFE09A12;
		pen.box(-4.5F, -9, -4.5F, 4.5F, -6.6F, 4.5F, yellow);
		pen.box(-3.8F, -9.9F, -3.8F, 3.8F, -9, 3.8F, yellow);
		pen.box(-0.9F, -10.3F, -4.2F, 0.9F, -9, 4.2F, dark);
		pen.box(-4.7F, -7, -6.4F, 4.7F, -6.4F, 4.7F, dark);
		pen.box(-0.8F, -8.8F, -5, 0.8F, -7.5F, -4.4F, 0xFF3A3D45);
		pen.glow(true).box(-0.5F, -8.5F, -5.15F, 0.5F, -7.8F, -4.9F, 0xFFFFF7D0).glow(false);
	}

	private static void crown(Pen pen, float time) {
		int gold = 0xFFF7C533, light = 0xFFFFE27A, dark = 0xFFC98B1C;
		int[] gems = {0xFFE8303C, 0xFF3A8CF0, 0xFF35C860};
		pen.push().move(0, -8.1F, 0).turn(-0.09F, 0, 0.06F);
		for (int i = 0; i < 4; i++) {
			pen.push().turn(0, i * Mth.HALF_PI, 0);
			pen.box(-4.9F, -2.1F, -4.9F, 4.9F, 0.2F, -4.1F, gold);
			pen.box(-5, -0.4F, -5.05F, 5, 0.35F, -4.05F, dark);
			pen.box(-5, -2.3F, -5.02F, 5, -1.9F, -4.08F, light);
			for (int k = -1; k <= 1; k++) {
				float high = k == 0 ? 2.9F : 2;
				pen.box(k * 3 - 0.85F, -2.3F - high * 0.6F, -4.85F, k * 3 + 0.85F, -2, -4.15F, gold);
				pen.box(k * 3 - 0.4F, -2.3F - high, -4.8F, k * 3 + 0.4F, -2.2F - high * 0.6F, -4.2F, light);
				boolean glint = (Mth.floor(time / 5) + i * 3 + k) % 11 == 0;
				pen.glow(glint).box(k * 3 - 0.55F, -1.6F, -5.2F, k * 3 + 0.55F, -0.6F, -4.85F, glint ? 0xFFFFFFFF : gems[Math.floorMod(i + k, 3)]).glow(false);
			}
			pen.box(-5, -4.1F, -5, -4, 0, -4, gold);
			pen.box(-4.8F, -4.7F, -4.8F, -4.2F, -4.1F, -4.2F, light);
			pen.pop();
		}
		// Red velvet inside.
		pen.box(-4.1F, -2.6F, -4.1F, 4.1F, -0.2F, 4.1F, 0xFFA3182C);
		pen.box(-2.9F, -3.3F, -2.9F, 2.9F, -2.6F, 2.9F, 0xFFB92036);
		pen.pop();
	}

	/** What is strapped to the feet. */
	private static void sole(Pen pen, String id, float time, float squash) {
		switch (id) {
			case "jupiter" -> {
				pen.box(-2.9F, 7.6F, -3.3F, 2.9F, 12.02F, 2.9F, 0xFF565D68);
				pen.box(-3.1F, 10.8F, -3.6F, 3.1F, 12.05F, 3.1F, 0xFF3E444E);
				pen.box(-2.6F, 6.9F, -2.6F, 2.6F, 7.6F, 2.6F, 0xFF7C8490);
				for (int i = -1; i <= 1; i += 2) for (int k = -1; k <= 1; k += 2) pen.box(i * 1.9F - 0.4F, 8.4F + (k + 1) * 0.8F, -3.6F, i * 1.9F + 0.4F, 9.2F + (k + 1) * 0.8F, -3.2F, 0xFFB7BEC9);
			}
			case "super_jump" -> {
				// A steel spring around each boot. In the air it hangs out long, on the ground it is pressed together.
				float long_ = Math.clamp(4.2F + squash * 16, 3, 8);
				pen.box(-2.6F, 7, -2.8F, 2.6F, 8, 2.6F, 0xFFD8302C);
				for (int i = 0; i < 22; i++) {
					float a = i * 0.86F, y = 8 + i / 22F * long_;
					pen.push().move(Mth.cos(a) * 2.9F, y, Mth.sin(a) * 2.9F).turn(0, -a, 0);
					pen.box(-0.35F, -0.3F, -1.35F, 0.35F, 0.3F, 1.35F, i % 2 == 0 ? 0xFFDDE3EA : 0xFFAAB3BF);
					pen.pop();
				}
				pen.box(-3.2F, 7.7F + long_, -3.2F, 3.2F, 8 + long_, 3.2F, 0xFFB3241F);
			}
			case "multi_jump" -> {
				// Small wings at the ankles that beat in the air.
				float beat = Math.abs(squash) > 0.05F ? 0.75F * Mth.sin(time * 1.6F) : 0.12F * Mth.sin(time * 0.2F);
				pen.box(-2.25F, 8.6F, -2.3F, 2.25F, 9.6F, 2.25F, 0xFFF0B63A);
				for (int i = -1; i <= 1; i += 2) {
					pen.push().move(i * 2.3F, 9.1F, 0.6F).turn(0, i * (0.75F + beat), 0);
					for (int k = 0; k < 4; k++) pen.box(i > 0 ? 0 : -5.4F + k * 1.05F, -3.2F + k * 0.95F, -0.2F + k * 0.03F, i > 0 ? 5.4F - k * 1.05F : 0, -2.2F + k * 0.95F, 0.25F + k * 0.03F, k % 2 == 0 ? 0xFFFFFFFF : 0xFFDCE6F2);
					pen.pop();
				}
			}
			default -> {
				pen.box(-2.3F, 8.4F, -2.5F, 2.3F, 11, 2.4F, 0xFFF2F6FA);
				pen.box(-2.35F, 10.4F, -2.7F, 2.35F, 11, 2.5F, 0xFF2F6FD0);
				for (int i = 0; i < 3; i++) pen.box(-1.2F, 8.7F + i * 0.6F, -2.7F, 1.2F, 8.95F + i * 0.6F, -2.45F, 0xFFD8302C);
				pen.box(-0.25F, 11, -3.2F, 0.25F, 12.02F, 2.9F, 0xFFC9D6E4);
				pen.box(-0.25F, 10.6F, -3.7F, 0.25F, 11.6F, -3.1F, 0xFFE6EEF6);
			}
		}
	}

	/** A horseshoe as large as the back, with two straps. The ends point up and hum. */
	private static void magnet(Pen pen, float time) {
		float hum = 0.12F * Mth.sin(time * 1.9F);
		int red = 0xFFD8302C, dark = 0xFFA51E20, steel = 0xFFDDE3EA, strap = 0xFF3A2A20;
		for (int i = -1; i <= 1; i += 2) {
			pen.box(i * 2.6F - 0.7F, -0.3F, -2.4F, i * 2.6F + 0.7F, 0.4F, 3, strap);
			pen.box(i * 2.6F - 0.7F, 0, -2.45F, i * 2.6F + 0.7F, 8, -2.05F, strap);
		}
		pen.push().move(hum, 0, 0);
		int parts = 7;
		for (int i = 0; i < parts; i++) {
			// The bow at the bottom.
			float a = Mth.PI * (i + 0.5F) / parts;
			pen.push().move(Mth.cos(a) * 4.2F, 6 + Mth.sin(a) * 4.2F, 3.4F).turn(0, 0, a);
			pen.box(-1.5F, -1.15F, -1.3F, 1.5F, 1.15F, 1.3F, i % 2 == 0 ? red : Style.mix(red, dark, 0.4F));
			pen.pop();
		}
		for (int i = -1; i <= 1; i += 2) {
			pen.box(i * 4.2F - 1.5F, -1, 2.1F, i * 4.2F + 1.5F, 6.4F, 4.7F, red);
			pen.box(i * 4.2F - 1.6F, -4, 2, i * 4.2F + 1.6F, -1, 4.8F, steel);
			pen.box(i * 4.2F - 1.62F, -1.4F, 1.98F, i * 4.2F + 1.62F, -1, 4.82F, 0xFFA9B1BC);
		}
		// A spark jumps from one end to the other now and then.
		float t = time * 0.35F % 6;
		if (t < 1.4F) {
			pen.glow(true);
			float x = -3.2F, y = -3;
			for (int i = 0; i < 6; i++) {
				float nx = -3.2F + 6.4F * (i + 1) / 6, ny = -3 - 1.6F * Mth.sin((i + 1) / 6F * Mth.PI) + 0.7F * Mth.sin(i * 12.9F + Mth.floor(time) * 7.7F);
				pen.box(Math.min(x, nx), Math.min(y, ny) - 0.12F, 3.25F, Math.max(x, nx), Math.max(y, ny) + 0.12F, 3.5F, 0xFFBFE8FF);
				x = nx;
				y = ny;
			}
			pen.glow(false);
		}
		pen.pop();
	}

	// ------------------------------------------------------------------ in front of the eyes

	/** The own arm at rest. Nothing else may still be stretched afterwards. */
	public static void swell(ModelPart arm) {
		LocalPlayer p = Minecraft.getInstance().player;
		if (p == null || !on("long_arms")) {
			if (arm.yScale > 1.2F) arm.yScale = 1;
			return;
		}
		arm.yScale = 1.25F;
	}

	/** The whole arm on its way to the target. Whatever it holds goes along.
	 * @return true if the hand is empty, then there is nothing left to draw */
	public static boolean reach(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState body, boolean main, float attack, boolean empty) {
		LocalPlayer p = Minecraft.getInstance().player;
		if (p == null || !main || attack <= 0 || !on("long_arms") || body.isInvisible) return false;
		Body b = BODIES.get(p.getId());
		float far = Mth.sin(attack * Mth.PI) * (b == null ? 4 : b.reach) * 0.8F;
		int side = body.mainArm == HumanoidArm.RIGHT ? 1 : -1;
		// Towards the middle of the picture, where the crosshair is.
		float k = Math.clamp(far / 4, 0, 1);
		Vec3 to = new Vec3(-side * 0.5 * k, 0.42 * k, -far);
		pose.translate(to.x, to.y, to.z);
		Vec3 end = new Vec3(side * 0.5, -0.55, -0.75), start = new Vec3(side * 0.75 - to.x, -0.85 - to.y, 0.4 - to.z);
		Vec3 way = end.subtract(start);
		pose.pushPose();
		pose.translate(start.x, start.y, start.z);
		pose.rotate(Axis.YP.rotation((float) Math.atan2(way.x, way.z)));
		pose.rotate(Axis.XP.rotation((float) Math.acos(Math.clamp(way.y / way.length(), -1, 1))));
		// The arm of the skin, stretched as long as it has to be.
		float length = (float) way.length() / (12 / 16F);
		pose.scale(0.72F, length, 0.72F);
		if (LIMB == null) LIMB = limb();
		out.submitModelPart(LIMB, pose, RenderTypes.entityTranslucent(body.skin.body().texturePath()), light, OverlayTexture.NO_OVERLAY, null);
		pose.popPose();
		return empty;
	}

	private static ModelPart LIMB;

	/** One arm that begins at its shoulder. */
	private static ModelPart limb() {
		var mesh = new net.minecraft.client.model.geom.builders.MeshDefinition();
		mesh.getRoot().addOrReplaceChild("arm", net.minecraft.client.model.geom.builders.CubeListBuilder.create().texOffs(40, 16).addBox(-2, 0, -2, 4, 12, 4).texOffs(40, 32)
				.addBox(-2, 0, -2, 4, 12, 4, new net.minecraft.client.model.geom.builders.CubeDeformation(0.2F, 0, 0.2F)), net.minecraft.client.model.geom.PartPose.ZERO);
		return net.minecraft.client.model.geom.builders.LayerDefinition.create(mesh, 64, 64).bakeRoot();
	}

	// ------------------------------------------------------------------ in the world

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		for (Gust g : GUSTS) gust(pose, out, camera, g, now);
		if (on("magnet")) field(pose, out, camera, now, partial);
		if (!TRAILS.isEmpty()) trails(pose, out, camera, partial);
		if (on("wind_storm")) wind(pose, out, camera, now);
		if (on("player_repulsion")) shove(pose, out, camera, now, partial);
		for (String id : List.of("legs_swap", "mouse_swap", "body_swap")) if (on(id)) puppets(id, pose, out, camera, now, partial);
		if (on("together")) hearth(pose, out, camera, now, partial);
		if (on("healing_rain")) balm(pose, out, camera, now);
		if (on("shared_health") || on("shared_damage")) bond(pose, out, camera, now, partial);
	}

	/** Whoever is steered hangs on the strings of a puppeteer's cross, and one more string leads to the hand that steers. */
	private static void puppets(String id, PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		var client = Minecraft.getInstance();
		var data = EventView.get(id).data();
		if (!data.contains("drive")) return;
		String boss = data.getStringOr("boss", "");
		if (client.level.getEntity(data.getIntOr("drive", -1)) instanceof AbstractClientPlayer mine) puppet(id, client.player, mine, pose, out, camera, now, partial);
		for (AbstractClientPlayer p : client.level.players())
			if (p != client.player && p.getGameProfile().name().equals(boss)) puppet(id, p, client.player, pose, out, camera, now, partial);
	}

	private static void puppet(String id, AbstractClientPlayer hand, AbstractClientPlayer doll, PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		if (hand.isSpectator() || doll.isSpectator() || !doll.isAlive() || doll.distanceToSqr(camera) > 60 * 60) return;
		float yaw = Mth.rotLerp(partial, doll.yBodyRotO, doll.yBodyRot), size = doll.getBbHeight() / 1.8F;
		boolean inside = doll.getEyePosition(partial).distanceToSqr(camera) < 0.4;
		Vec3 feet = doll.getPosition(partial), ahead = Vec3.directionFromRotation(0, yaw), side = ahead.cross(new Vec3(0, 1, 0));
		float swing = 0.09F * Mth.sin(now * 0.13F) + 0.25F * Mth.sin(now * 0.7F) * (float) Math.min(1, doll.getKnownMovement().horizontalDistance() * 6);
		Vec3 cross = feet.add(0, 3.1 * size + 0.05 * Mth.sin(now * 0.1F), 0);
		Vec3 left = side.scale(0.62).add(0, swing, 0), front = ahead.scale(0.5).add(0, 0, 0);
		if (!inside) {
			World3D.block(pose, out, camera, cross, "spruce_planks", 1.4F, 0.09F, 0.14F, yaw, 0);
			World3D.block(pose, out, camera, cross.add(0, 0.08, 0), "spruce_planks", 0.14F, 0.09F, 1.1F, yaw, 0);
		}
		Vec3 palm = hand.getPosition(partial).add(0, hand.getBbHeight() * 0.62, 0).add(Vec3.directionFromRotation(0, Mth.rotLerp(partial, hand.yBodyRotO, hand.yBodyRot)).scale(0.35));
		World3D.tints(pose, out, camera, 28, to -> {
			int thread = World3D.tone(cross, 0xFFF1EADC);
			if (!inside) {
				if (!id.equals("mouse_swap")) for (int i = -1; i <= 1; i += 2) World3D.ray(to, camera, cross.add(left.scale(i)), feet.add(side.scale(0.13 * i * size)).add(ahead.scale(0.16)).add(0, 0.35 * size, 0), 0.028, thread, thread);
				if (!id.equals("legs_swap")) for (int i = -1; i <= 1; i += 2) World3D.ray(to, camera, cross.add(front.scale(i)), feet.add(ahead.scale(0.22 * i * size)).add(0, 1.84 * size, 0), 0.028, thread, thread);
				if (id.equals("body_swap")) for (int i = -1; i <= 1; i += 2) World3D.ray(to, camera, cross.add(left.scale(i)), feet.add(side.scale(0.4 * i * size)).add(0, 0.85 * size, 0), 0.028, thread, thread);
			}
			double far = cross.distanceTo(palm);
			if (inside || far > 70) return;
			Vec3 last = cross;
			for (int k = 1; k <= 20; k++) {
				double q = k / 20.0;
				Vec3 at = cross.lerp(palm, q).add(0, -Math.sin(q * Math.PI) * Math.min(1, far * 0.06), 0);
				// What the hand does runs along the string.
				float pulse = (float) Math.exp(-Math.pow((1 - q - now % 26 / 26) * 8, 2));
				int color = Style.mix(thread, 0xFFFFC83D, pulse);
				// Right in front of the eyes it would be a beam.
				float a = Math.clamp((float) last.distanceTo(camera) - 0.7F, 0, 1), b = Math.clamp((float) at.distanceTo(camera) - 0.7F, 0, 1);
				World3D.ray(to, camera, last, at, 0.03 + 0.05 * pulse, Style.alpha(color, a), Style.alpha(color, b));
				last = at;
			}
		});
	}

	/** Half the distance that keeps warm, around everybody: where two circles touch, both glow. */
	private static void hearth(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		var all = Minecraft.getInstance().level.players().stream().filter(p -> !p.isSpectator() && p.isAlive()).toList();
		for (AbstractClientPlayer p : all) {
			Vec3 at = p.getPosition(partial), floor = World3D.ground(at, 8);
			if (floor == null || at.distanceToSqr(camera) > 60 * 60) continue;
			boolean warm = all.size() < 2 || all.stream().anyMatch(o -> o != p && o.distanceTo(p) < 7);
			int inner = warm ? 0xFFFFB23D : 0xFF7FD4FF, edge = warm ? 0xFFFF6A1E : 0xFFCDEFFF;
			float beat = 0.5F + 0.5F * Mth.sin(now * (warm ? 0.16F : 0.5F));
			Vec3 low = floor.add(0, 0.05, 0);
			World3D.ring(pose, out, camera, low, 0, 3.4, Style.alpha(inner, warm ? 0.05F : 0.02F), Style.alpha(inner, warm ? 0.2F + 0.08F * beat : 0.1F));
			World3D.ring(pose, out, camera, low.add(0, 0.01, 0), 3.4, 3.55, Style.alpha(edge, 0.55F + 0.35F * beat), Style.alpha(edge, 0.55F + 0.35F * beat));
			if (warm && !EventView.calm()) {
				float q = now / 34 % 1;
				World3D.ring(pose, out, camera, low.add(0, 0.02, 0), 3.4 * q, 3.4 * q + 0.35, Style.alpha(edge, 0), Style.alpha(inner, 0.5F * (1 - q)));
			}
		}
	}

	/** Rings of air that open on their way, and streaks between them. */
	private static void gust(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Gust g, float now) {
		float t = (now - g.since) / 11;
		Vec3 side = g.look.cross(new Vec3(0, 1, 0));
		if (side.lengthSqr() < 1e-3) side = new Vec3(1, 0, 0);
		Vec3 right = side.normalize(), up = right.cross(g.look).normalize();
		World3D.lights(pose, out, camera, to -> {
			for (int ring = 0; ring < 4; ring++) {
				float q = Style.easeOut(t * 1.25F - ring * 0.11F);
				if (q <= 0) continue;
				double far = 0.8 + q * (8 - ring * 1.1), r = 0.18 + far * 0.24, thick = 0.1 + 0.16 * q;
				float a = 0.5F * (1 - t) * (1 - ring * 0.17F);
				Vec3 at = g.from.add(g.look.scale(far));
				int parts = 26;
				for (int i = 0; i < parts; i++) {
					double x = Math.PI * 2 * i / parts, y = Math.PI * 2 * (i + 1) / parts;
					float flicker = 0.55F + 0.45F * Mth.sin((float) x * 3 + now * 0.9F + ring * 2);
					Vec3 u = right.scale(Math.cos(x)).add(up.scale(Math.sin(x))), v = right.scale(Math.cos(y)).add(up.scale(Math.sin(y)));
					Vec3 back = g.look.scale(-0.5 - q * 0.6);
					to.quad(at.add(u.scale(r)), at.add(v.scale(r)), at.add(v.scale(r + thick)).add(back), at.add(u.scale(r + thick)).add(back), Style.alpha(0xFFE8F6FF, a * flicker), Style.alpha(0xFFA8D8FF, 0));
					to.quad(at.add(u.scale(r)), at.add(v.scale(r)), at.add(v.scale(r * 0.55)), at.add(u.scale(r * 0.55)), Style.alpha(0xFFD8F0FF, a * 0.35F * flicker), 0);
				}
			}
			for (int i = 0; i < 9; i++) {
				double a = i * 2.4 + now * 0.12, start = 1 + t * 7 + (i % 3) * 0.7, r0 = 0.1 + start * 0.2;
				Vec3 u = right.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
				Vec3 from = g.from.add(g.look.scale(start - 1.4 * (1 - t))).add(u.scale(r0 * 0.82)), end = g.from.add(g.look.scale(start)).add(u.scale(r0));
				World3D.ray(to, camera, from, end, 0.03, Style.alpha(0xFFFFFFFF, 0), Style.alpha(0xFFFFFFFF, 0.75F * (1 - t)));
			}
		});
	}

	/** Long streaks of air with a curl at the end now and then. The stronger it blows, the faster and brighter they are. */
	private static void wind(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		EventView.Live live = EventView.get("wind_storm");
		Vec3 way = new Vec3(live.data().getDoubleOr("wx", 1), 0, live.data().getDoubleOr("wz", 0));
		if (way.lengthSqr() < 0.1 || Minecraft.getInstance().level.getBrightness(net.minecraft.world.level.LightLayer.SKY, net.minecraft.core.BlockPos.containing(camera)) < 10) return;
		Vec3 side = new Vec3(way.z, 0, -way.x);
		// It swells like the push of the server does.
		float force = (0.8F + 0.2F * Mth.sin((now - live.begin()) * 0.09F)) * Math.clamp((now - live.begin()) / 15, 0.2F, 1);
		World3D.tints(pose, out, camera, 28, to -> {
			for (int i = 0; i < 46; i++) {
				float life = 26 + i % 5 * 5, run = now / life + i * 0.377F, t = run % 1;
				int round = Mth.floor(run);
				double x = noise(i, round, 1) * 26 - 13, y = noise(i, round, 2) * 9 - 3.2, start = noise(i, round, 3) * 16 - 18;
				double length = 3 + 5 * force, head = start + t * (14 + 16 * force);
				float a = Mth.sin(t * Mth.PI) * (0.3F + 0.7F * force);
				boolean curls = i % 4 == 0;
				Vec3 last = null;
				int parts = 10;
				for (int k = 0; k <= parts; k++) {
					double q = k / (double) parts, along = head - length * (1 - q), up = y + Math.sin(along * 0.45 + i) * 0.35, off = x + Math.cos(along * 0.3 + i) * 0.4;
					if (curls && q > 0.6) {
						// The tip rolls in like on an old map.
						double c = (q - 0.6) / 0.4 * Math.PI * 1.7, r = 0.75 * (1 - (q - 0.6) / 0.4 * 0.6);
						along = head - length * 0.4 + Math.sin(c) * r;
						up += r * (1 - Math.cos(c));
					}
					Vec3 at = camera.add(way.scale(along)).add(side.scale(off)).add(0, up, 0);
					if (last != null) World3D.ray(to, camera, last, at, 0.05 + 0.07 * force, Style.alpha(0xFFFFFFFF, a * (float) Math.max(0, q - 0.1)), Style.alpha(0xFFFFFFFF, a * (float) q));
					last = at;
				}
			}
		});
	}

	/** Ribbons of light that hang in the air behind whoever runs. */
	private static void trails(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float partial) {
		LocalPlayer own = Minecraft.getInstance().player;
		boolean eyes = Minecraft.getInstance().options.getCameraType().isFirstPerson(), fast = on("sonic");
		World3D.tints(pose, out, camera, 28, to -> TRAILS.forEach((id, way) -> {
			if (!(Minecraft.getInstance().level.getEntity(id) instanceof AbstractClientPlayer p) || p.isSpectator() || p == own && eyes) return;
			int[] colors = fast ? new int[]{0xFF2F7CFF, 0xFF6FE0FF, 0xFFFFFFFF} : new int[]{0xFFF6A821, 0xFFFFD86A, 0xFFFF7A1E};
			for (int line = 0; line < 5; line++) {
				double high = p.getBbHeight() * (0.14 + line * 0.19);
				Vec3 last = p.getPosition(partial).add(0, high, 0);
				int k = 0;
				for (Vec3 at : way) {
					Vec3 next = at.add(0, high, 0);
					float a = 0.75F * (1 - k / 14F), b = 0.75F * (1 - (k + 1) / 14F);
					if (next.distanceToSqr(last) > 1e-4) World3D.ray(to, camera, last, next, 0.13 * (1 - k / 16.0), Style.alpha(colors[line % 3], a), Style.alpha(colors[line % 3], b));
					last = next;
					k++;
				}
			}
		}));
	}

	/** Everybody is in a bubble that throws off waves. The closer somebody else is, the harder it glows. */
	private static void shove(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		List<AbstractClientPlayer> all = Minecraft.getInstance().level.players();
		boolean eyes = Minecraft.getInstance().options.getCameraType().isFirstPerson();
		World3D.lights(pose, out, camera, to -> {
			for (AbstractClientPlayer p : all) {
				if (p.isSpectator()) continue;
				double near = 99;
				for (AbstractClientPlayer o : all) if (o != p && !o.isSpectator()) near = Math.min(near, o.distanceTo(p));
				float strong = (float) Math.clamp(1.2 - near / 8, 0.35, 1);
				Vec3 feet = p.getPosition(partial).add(0, 0.06, 0), mid = feet.add(0, p.getBbHeight() * 0.5, 0);
				for (int wave = 0; wave < 3; wave++) {
					float t = (now / 26 + wave / 3F) % 1;
					double r = 0.6 + 2.6 * t;
					for (int i = 0; i < 28; i++) {
						Vec3 a = new Vec3(Math.sin(i * Math.PI / 14), 0, Math.cos(i * Math.PI / 14)), b = new Vec3(Math.sin((i + 1) * Math.PI / 14), 0, Math.cos((i + 1) * Math.PI / 14));
						to.quad(feet.add(a.scale(r - 0.5)), feet.add(b.scale(r - 0.5)), feet.add(b.scale(r)), feet.add(a.scale(r)), 0, Style.alpha(0xFF7CF0B0, strong * (1 - t)));
					}
				}
				if (eyes && p == Minecraft.getInstance().player) continue;
				int rows = 8, columns = 18;
				for (int j = 0; j < rows; j++) for (int i = 0; i < columns; i++) {
					double a0 = Math.PI * j / rows, a1 = Math.PI * (j + 1) / rows, b0 = Math.PI * 2 * i / columns, b1 = Math.PI * 2 * (i + 1) / columns;
					Vec3[] c = {dome(a0, b0), dome(a0, b1), dome(a1, b1), dome(a1, b0)};
					// Only the rim can be seen, like with a soap bubble.
					Vec3 look = mid.subtract(camera).normalize();
					float rim = (float) Math.pow(1 - Math.abs(c[0].add(c[2]).normalize().dot(look)), 2.5);
					int color = Style.alpha(0xFF7CF0B0, 0.55F * rim * strong);
					to.quad(mid.add(c[0]), mid.add(c[1]), mid.add(c[2]), mid.add(c[3]), color, color);
				}
			}
		});
	}

	private static Vec3 dome(double a, double b) {
		return new Vec3(Math.sin(a) * Math.cos(b) * 1.25, Math.cos(a) * 1.35, Math.sin(a) * Math.sin(b) * 1.25);
	}

	/** Warm green drops that open to rings of light, with a small cross rising now and then. */
	private static void balm(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level.getBrightness(net.minecraft.world.level.LightLayer.SKY, net.minecraft.core.BlockPos.containing(camera)) < 8) return;
		World3D.tints(pose, out, camera, 28, to -> {
			for (int i = 0; i < 190; i++) {
				float run = now / 22 + i * 0.619F, t = run % 1;
				int round = Mth.floor(run);
				// Drops belong to a place in the world, not to the eye.
				double x = Math.floor(camera.x / 26) * 26 + noise(i, round, 1) * 26, z = Math.floor(camera.z / 26) * 26 + noise(i, round, 2) * 26;
				x += x - camera.x > 13 ? -26 : x - camera.x < -13 ? 26 : 0;
				z += z - camera.z > 13 ? -26 : z - camera.z < -13 ? 26 : 0;
				double floor = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z)) + 0.03;
				Vec3 end = new Vec3(x, floor, z);
				if (Math.abs(floor - camera.y) > 24) continue;
				int color = i % 3 == 0 ? 0xFFFFE27A : i % 3 == 1 ? 0xFF58E07A : 0xFF8CF5C0;
				if (t < 0.6F) {
					Vec3 at = end.add(0, 14 * (1 - t / 0.6), 0);
					World3D.ray(to, camera, at.add(0, 1.6, 0), at, 0.06, Style.alpha(color, 0), Style.alpha(color, 0.95F));
					continue;
				}
				float q = (t - 0.6F) / 0.4F;
				double r = 0.75 * Style.easeOut(q);
				for (int k = 0; k < 12; k++) {
					Vec3 a = new Vec3(Math.sin(k * Math.PI / 6), 0, Math.cos(k * Math.PI / 6)), b = new Vec3(Math.sin((k + 1) * Math.PI / 6), 0, Math.cos((k + 1) * Math.PI / 6));
					to.quad(end.add(a.scale(r * 0.7)), end.add(b.scale(r * 0.7)), end.add(b.scale(r)), end.add(a.scale(r)), Style.alpha(color, 0), Style.alpha(color, 0.85F * (1 - q)));
				}
				if (i % 4 == 0) {
					Vec3 mid = end.add(0, 0.3 + q * 0.9, 0);
					World3D.ray(to, camera, mid.add(0, 0.16, 0), mid.add(0, -0.16, 0), 0.09, Style.alpha(0xFF58E07A, 1 - q), Style.alpha(0xFF58E07A, 1 - q));
					Vec3 side = mid.subtract(camera).cross(new Vec3(0, 1, 0)).normalize().scale(0.16);
					World3D.ray(to, camera, mid.add(side), mid.subtract(side), 0.09, Style.alpha(0xFF58E07A, 1 - q), Style.alpha(0xFF58E07A, 1 - q));
				}
			}
		});
	}

	private static double noise(int a, int b, int c) {
		double v = Math.sin(a * 127.1 + b * 311.7 + c * 74.7) * 43758.5453;
		return v - Math.floor(v);
	}

	private static final Map<Integer, java.util.ArrayDeque<Vec3>> TRAILS = new HashMap<>();
	/** One heart for all: a vein runs from chest to chest and beats. */
	private static void bond(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		List<Vec3> chests = new ArrayList<>();
		boolean eyes = Minecraft.getInstance().options.getCameraType().isFirstPerson();
		for (AbstractClientPlayer p : Minecraft.getInstance().level.players())
			if (!p.isSpectator() && p.isAlive()) chests.add(p.getPosition(partial).add(0, p.getBbHeight() * (eyes && p == Minecraft.getInstance().player ? 0.4 : 0.68), 0));
		float t = now % 24 / 24, beat = (float) (Math.exp(-Math.pow((t - 0.1) * 18, 2)) + 0.7 * Math.exp(-Math.pow((t - 0.28) * 18, 2)));
		World3D.tints(pose, out, camera, 28, to -> {
			for (int i = 0; i < chests.size(); i++) for (int j = i + 1; j < chests.size(); j++) {
				Vec3 a = chests.get(i), b = chests.get(j);
				double far = a.distanceTo(b);
				if (far > 90) continue;
				Vec3 last = a;
				int parts = 22;
				for (int k = 1; k <= parts; k++) {
					double q = k / (double) parts, sag = Math.sin(q * Math.PI) * Math.min(1.2, far * 0.07);
					Vec3 at = a.lerp(b, q).add(0, -sag + Math.sin(q * 9 + now * 0.1) * 0.05, 0);
					// Every beat sends a lump of blood along.
					float lump = (float) Math.exp(-Math.pow((q - (now % 24) / 24) * 9, 2));
					World3D.ray(to, camera, last, at, 0.05 + 0.03 * beat + 0.09 * lump, Style.alpha(Style.mix(0xFFB01024, 0xFFFF6A70, lump), 0.85F), Style.alpha(Style.mix(0xFFB01024, 0xFFFF6A70, lump), 0.85F));
					last = at;
				}
			}
		});
	}

	/** Lines of force from everything that is being pulled. */
	private static void field(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		ClientLevel level = Minecraft.getInstance().level;
		List<Vec3[]> pulls = new ArrayList<>();
		for (AbstractClientPlayer p : level.players()) {
			if (p.isSpectator() || p.distanceToSqr(camera) > 60 * 60) continue;
			boolean own = p == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
			Vec3 to = p.getPosition(partial).add(0, own ? 0.7 : 1.35, 0);
			for (Entity e : level.getEntities(p, p.getBoundingBox().inflate(18), e -> e instanceof ItemEntity || e instanceof ExperienceOrb)) {
				if (pulls.size() > 28) break;
				Vec3 from = e.getPosition(partial).add(0, 0.25, 0);
				if (from.distanceTo(to) > 1.6) pulls.add(new Vec3[]{from, to});
			}
		}
		if (pulls.isEmpty()) return;
		World3D.lights(pose, out, camera, light -> {
			for (int n = 0; n < pulls.size(); n++) {
				Vec3 from = pulls.get(n)[0], to = pulls.get(n)[1], way = to.subtract(from);
				Vec3 side = way.cross(new Vec3(0, 1, 0)).normalize();
				double wide = Math.min(1.4, way.length() * 0.16);
				for (int s = -1; s <= 1; s++) {
					Vec3 last = from;
					int parts = 9;
					for (int i = 1; i <= parts; i++) {
						double q = i / (double) parts;
						Vec3 at = from.add(way.scale(q)).add(side.scale(s * Math.sin(q * Math.PI) * wide)).add(0, Math.sin(q * Math.PI) * wide * 0.35, 0);
						// Pulses run towards the magnet.
						float beat = (float) Math.pow(0.5 + 0.5 * Math.sin(q * 11 - now * 0.75 + n), 3);
						int color = s == 0 ? 0xFFFF6A5A : 0xFF8CC8FF;
						World3D.ray(light, camera, last, at, s == 0 ? 0.035 : 0.022, Style.alpha(color, 0.12F + 0.6F * beat), Style.alpha(color, 0.12F + 0.6F * beat));
						last = at;
					}
				}
			}
		});
	}

	// ------------------------------------------------------------------ hotbar

	static void draw(Draw d) {
		float now = EventView.now();
		float x = d.width() / 2F - 90, y = d.height() - 21;
		if (heat > 0.02F && on("hot_hand") && !CameraRig.onStage()) {
			float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true), h = Mth.lerp(partial, heatBefore, heat);
			int slot = Minecraft.getInstance().player.getInventory().getSelectedSlot();
			float sx = x + slot * 20, shake = h > 0.6F && !EventView.calm() ? Mth.sin(now * 3.1F) * (h - 0.6F) * 2.4F : 0;
			int color = h < 0.5F ? Style.mix(0xFFFFD23A, 0xFFFF8A1E, h * 2) : Style.mix(0xFFFF8A1E, 0xFFFF2A14, h * 2 - 1);
			// It fills with heat from below, flames lick over the edge.
			d.fade(sx + 2 + shake, y + 1 + 16 * (1 - h) + 2, 16, 16 * h, Style.alpha(color, 0.25F), Style.alpha(color, 0.8F));
			d.frame(sx + shake, y, 20, 20, Style.alpha(color, 0.35F + 0.65F * h));
			for (int i = 0; i < 9; i++) {
				float t = (now * 0.07F + i * 0.37F) % 1, up = (6 + 15 * h) * t, w = 3.2F * (1 - t) * (0.4F + h);
				d.rect(sx + 2 + i * 2 + shake + Mth.sin(now * 0.3F + i) * 1.2F - w / 2, y - up, w, w, Style.alpha(Style.mix(0xFFFFF0A0, color, t), (1 - t) * Math.min(1, h * 1.6F)));
			}
			// The heat gets into the corner of the eye where the hand is.
			boolean right = Minecraft.getInstance().player.getMainArm() == HumanoidArm.RIGHT;
			for (int i = 0; i < 10; i++) {
				float w = d.width() * 0.34F * (10 - i) / 10, tall = d.height() * 0.5F * (10 - i) / 10;
				d.fade(right ? d.width() - w : 0, d.height() - tall, w, tall, 0, Style.alpha(color, 0.045F * h));
			}
		}
		float t = (now - shuffled) / 9;
		if (t >= 0 && t < 1 && on("hotbar_shuffle") && !EventView.calm()) {
			for (int i = 0; i < 9; i++) d.rect(x + i * 20 + 2, y + 2, 16, 16, 0xFF2A2C31);
			for (int pass = 0; pass < 2; pass++) for (Moved m : MOVED) {
				boolean over = m.to >= m.from;
				if (over != (pass == 1)) continue;
				float q = Style.easeInOut(Math.clamp(t * 1.25F - m.to * 0.027F, 0, 1));
				float px = Mth.lerp(q, m.from, m.to) * 20 + x + 10, arc = Mth.sin(q * Mth.PI) * (m.from == m.to ? 5 : 7 + Math.abs(m.to - m.from) * 3.2F);
				d.g.pose().pushMatrix();
				d.g.pose().translate(px, y + 10 - (over ? arc : arc * 0.35F));
				d.g.pose().rotate((m.to - m.from) * 0.09F * Mth.sin(q * Mth.PI));
				d.item(m.stack, 0, 0, 16 * (1 + 0.2F * Mth.sin(q * Mth.PI)));
				d.g.pose().popMatrix();
			}
		}
	}

	/** Shortly before the bar is mixed it rattles. */
	static float rattle(EventView.Live l) {
		float phase = (EventView.now() - l.begin()) % 80;
		return EventView.calm() || phase < 50 || phase > 79 ? 0 : Mth.sin(phase * 2.8F) * (phase - 50) / 30;
	}

	// ------------------------------------------------------------------ chickens

	/** The game gives helmets to chickens, but it never shows them. */
	private static final class Helmet extends RenderLayer<ChickenRenderState, ChickenModel> {
		Helmet(RenderLayerParent<ChickenRenderState, ChickenModel> parent) {
			super(parent);
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector out, int light, ChickenRenderState state, float yRot, float xRot) {
			if (state.getData(HELMET) == null || state.isInvisible || !getParentModel().root().hasChild("head")) return;
			pose.pushPose();
			getParentModel().root().getChild("head").translateAndRotate(pose);
			out.submitCustomGeometry(pose, Pen.ink(), (p, buffer) -> {
				Pen pen = new Pen(p, buffer, light);
				int iron = 0xFFD6DAE0, dark = 0xFFA0A7B2, red = 0xFFD8302C;
				pen.box(-2.5F, -6.9F, -2.5F, 2.5F, -5.6F, 1.5F, iron);
				pen.box(-1.9F, -7.5F, -1.9F, 1.9F, -6.9F, 0.9F, iron);
				pen.box(-2.75F, -5.7F, -2.9F, 2.75F, -5.1F, 1.75F, dark);
				for (int i = -1; i <= 1; i += 2) pen.box(i * 2.45F - 0.3F, -5.2F, -0.9F, i * 2.45F + 0.3F, -2.9F, 1.6F, iron);
				pen.box(-2.4F, -5.2F, 1.15F, 2.4F, -3, 1.6F, iron);
				pen.box(-0.3F, -5.2F, -2.75F, 0.3F, -4.1F, -2.3F, dark);
				// A plume like that of a legionary.
				for (int i = 0; i < 6; i++) pen.box(-0.45F, -8.9F + Math.abs(i - 2) * 0.28F, -2 + i * 0.75F, 0.45F, -7.2F, -1.3F + i * 0.75F, i % 2 == 0 ? red : 0xFFB3241F);
			});
			pose.popPose();
		}
	}
}
