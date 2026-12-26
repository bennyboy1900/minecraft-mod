package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.Feeding;
import dev.lockout.events.HighFive;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Two players face to face: the high five with its film, its light and what glows afterwards, and the food that finds its way into a friend. */
public final class DuoView {
	private static final String FIVE = "high_five", FEED = "feed_friends";
	/** Light of each strength, inside and outside. */
	private static final int[] CORE = {0xFFFFFFFF, 0xFFE6F8FF, 0xFFFFF4C8, 0xFFFFFFFF}, GLOW = {0xFFDCE6F0, 0xFF6CC4FF, 0xFFFFB428, 0xFFFF2A40};
	/** From the hands meeting on: until when the picture is painted, and how many ticks at the end are seen through the own eyes. */
	private static final float[] INK = {0, 3, 6.5F, 11};
	private static final int[] OWN = {0, 10, 15, 20};
	/** Pixels of a player model in one block. */
	private static final float PX = 16 / 0.9375F;
	private static final RandomSource RANDOM = RandomSource.create();
	private static final int[] BITES = {23, 27, 31};

	/** @param at where the hands meet, or the ground between both; @param dir from the first one to the second */
	private static final class Film {
		final boolean feeds;
		final int a, b, ticks, tier, apart;
		final Vec3 at, dir;
		final float since;
		final ItemStack food;
		Vec3 side;
		int done = -1;

		Film(boolean feeds, CompoundTag tag, Vec3 at, float now, ItemStack food) {
			this.feeds = feeds;
			this.at = at;
			this.food = food;
			a = tag.getIntOr("a", -1);
			b = tag.getIntOr("b", -1);
			ticks = tag.getIntOr("ticks", 20);
			tier = Math.clamp(tag.getIntOr("tier", 0), 0, 3);
			apart = tag.getIntOr("apart", 0);
			dir = new Vec3(tag.getDoubleOr("dx", 0), 0, tag.getDoubleOr("dz", 1));
			since = now;
		}

		boolean has(int entity) {
			return a == entity || b == entity;
		}

		float age() {
			return EventView.now() - since;
		}

		/** Ticks since the hands have met, below 0 before that. */
		float hit() {
			return age() - HighFive.WINDUP[tier];
		}

		/** 1 while both hold on to each other, 0 before and after. */
		float strong() {
			return Math.min(Style.easeInOut(age() / 3), Style.easeInOut((ticks - age()) / 6));
		}

		/** Up and down with the hands, like any good handshake. */
		float pump() {
			float t = hit() - INK[tier] - 2;
			return feeds || tier == 0 || t < 0 ? 0 : (0.05F + 0.02F * tier) * Mth.sin(t * 0.95F) * (float) Math.exp(-t * 0.1F);
		}
	}

	private record Raise(float at, int ticks, int other) {
	}

	private record Push(float at) {
	}

	/** Light that a high five leaves in the air. */
	private record Burst(Vec3 at, Vec3 dir, float since, int tier) {
	}

	/** @param first the one with the food, or the one whose hand comes from below */
	private record Look(boolean feeds, boolean first, float age, float hit, float strong, float high, float far, float side, boolean ink, float raise, float push) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:duo");
	private static final List<Film> FILMS = new ArrayList<>();
	private static final List<Burst> BURSTS = new ArrayList<>();
	private static final Map<Integer, Raise> RAISED = new HashMap<>();
	private static final Map<Integer, Push> PUSHED = new HashMap<>();

	private DuoView() {
	}

	public static void init() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) helper.register(new Mouth(avatar));
		});
		// The game would begin to chew on its own before the server can say no.
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (!level.isClientSide() || !EventView.active(FEED) || !Feeding.food(player.getItemInHand(hand)) || level.players().size() < 2) return InteractionResult.PASS;
			if (!locked()) ClientMatch.send("event", "feed", hand == InteractionHand.OFF_HAND ? 1 : 0);
			return InteractionResult.FAIL;
		});
	}

	static void clear() {
		FILMS.clear();
		BURSTS.clear();
		RAISED.clear();
		PUSHED.clear();
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		switch (what) {
			case "five_up" -> {
				int id = tag.getIntOr("entity", -1);
				RAISED.put(id, new Raise(now, tag.getIntOr("ticks", 8), tag.getIntOr("other", -1)));
				Entity e = Minecraft.getInstance().level.getEntity(id);
				if (e != null) sound(e.getEyePosition(), "swish", 0.7F, 0.95F + RANDOM.nextFloat() * 0.15F);
			}
			case "five_push" -> {
				PUSHED.put(tag.getIntOr("entity", -1), new Push(now));
				sound(at, "push", 0.9F, 0.95F + RANDOM.nextFloat() * 0.1F);
				Vec3 way = new Vec3(tag.getDoubleOr("dx", 0), 0, tag.getDoubleOr("dz", 0));
				for (int i = 0; i < 9; i++) particle(ParticleTypes.CLOUD, at, way.scale(0.12 + RANDOM.nextDouble() * 0.12).add(RANDOM.nextGaussian() * 0.04, RANDOM.nextGaussian() * 0.04, RANDOM.nextGaussian() * 0.04));
			}
			case "five" -> {
				Film f = new Film(false, tag, at, now, ItemStack.EMPTY);
				begin(f);
				sound(at, "five_" + (f.tier + 1), new float[]{0.9F, 1.1F, 1.5F, 2.2F}[f.tier], 1);
			}
			case "feed" -> {
				var ops = Minecraft.getInstance().level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
				Film f = new Film(true, tag, at, now, tag.read("food", ItemStack.CODEC, ops).orElse(ItemStack.EMPTY));
				begin(f);
				sound(at.add(0, 1.4, 0), "plane", 0.8F, 1);
			}
			case "feed_growl" -> {
				LocalPlayer own = Minecraft.getInstance().player;
				if (own != null) sound(own.getEyePosition(), "growl", 0.9F, 1);
			}
			case "duo_over" -> FILMS.removeIf(f -> f.a == tag.getIntOr("a", -1) && f.b == tag.getIntOr("b", -1));
			default -> {
				return false;
			}
		}
		return true;
	}

	private static void begin(Film f) {
		FILMS.removeIf(o -> o.has(f.a) || o.has(f.b));
		RAISED.remove(f.a);
		RAISED.remove(f.b);
		FILMS.add(f);
	}

	private static void sound(Vec3 at, String name, float volume, float pitch) {
		Minecraft.getInstance().level.playLocalSound(at.x, at.y, at.z, SoundEvent.createVariableRangeEvent(Lockout.id("duo." + name)), SoundSource.PLAYERS, volume, pitch, false);
	}

	private static void particle(ParticleOptions type, Vec3 at, Vec3 way) {
		Minecraft.getInstance().level.addAlwaysVisibleParticle(type, true, at.x, at.y, at.z, way.x, way.y, way.z);
	}

	private static Film film(int entity) {
		for (Film f : FILMS) if (f.has(entity)) return f;
		return null;
	}

	private static Film own() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player == null || FILMS.isEmpty() || !player.isAlive() ? null : film(player.getId());
	}

	/** Neither the legs nor the head nor the hands belong to the player for the moment. */
	static boolean locked() {
		return own() != null;
	}

	static void move(LocalPlayer player) {
		if (locked()) player.setDeltaMovement(Vec3.ZERO);
	}

	// ------------------------------------------------------------------ camera

	private static boolean films() {
		return !EventView.calm() && ClientOptions.get().cameraEvents;
	}

	/** Ticks from the hands meeting until the own eyes take over. */
	private static float outside(Film f) {
		return f.ticks - HighFive.WINDUP[f.tier] - OWN[f.tier];
	}

	/** In front of the blow it creeps closer, at the blow it stands still, and then the light throws it back. */
	static CameraRig.Shot shot(LocalPlayer player) {
		Film f = own();
		if (f == null || f.feeds || !films()) return null;
		float hit = f.hit(), out = outside(f), wind = HighFive.WINDUP[f.tier];
		if (hit >= out) return null;
		if (f.side == null) {
			Vec3 side = new Vec3(-f.dir.z, 0, f.dir.x);
			f.side = room(player, f.at, side) >= room(player, f.at, side.scale(-1)) - 0.5 ? side : side.scale(-1);
		}
		double far, turn = 0, up;
		float view;
		if (hit < 0) {
			float t = Style.easeInOut(f.age() / wind);
			far = 4 - 1.1 * t;
			turn = 0.55 * (1 - t);
			up = -0.75 + 0.6 * t;
			view = 62 - 10 * t;
		} else if (hit < INK[f.tier]) {
			far = 2.9 - 0.03 * hit;
			up = -0.15;
			view = 52;
		} else {
			float t = Math.clamp((hit - INK[f.tier]) / Math.max(1, out - INK[f.tier]), 0, 1), back = 1 - (float) Math.exp(-t * 4.5F);
			far = 2.8 + (0.6 + f.tier * 0.75) * back;
			turn = (f.tier == 0 ? 0.25 : 0.5 + 0.3 * f.tier) * t;
			up = -0.15 + (0.15 + 0.4 * f.tier) * back;
			view = 52 + (4 + 5 * f.tier) * back;
		}
		Vec3 want = f.at.add(f.side.scale(Math.cos(turn) * far)).add(f.dir.scale(Math.sin(turn) * far)).add(0, up, 0);
		Vec3 at = HeroCamera.free(player, f.at, want);
		// In a hole there is no outside.
		if (at == null || at.distanceTo(f.at) < 1.1) return null;
		if (at.distanceTo(f.at) < far * 0.8) view = Math.min(95, view * (float) (far * 0.9 / at.distanceTo(f.at)));
		float quake = shaking(f), now = EventView.now();
		Vec3 way = f.at.subtract(at);
		at = at.add(Math.sin(now * 5.3) * 0.05 * quake, Math.sin(now * 7.1) * 0.05 * quake, Math.cos(now * 6.1) * 0.05 * quake);
		return new CameraRig.Shot(at, (float) Math.toDegrees(Math.atan2(-way.x, way.z)), (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())), view);
	}

	private static float shaking(Film f) {
		float t = f.hit();
		return f.feeds || t < 0 || EventView.calm() ? 0 : (0.4F + 0.7F * f.tier) * (float) Math.exp(-Math.max(0, t - INK[f.tier] * 0.6F) * 0.22F);
	}

	private static double room(LocalPlayer player, Vec3 from, Vec3 way) {
		var hit = player.level().clip(new net.minecraft.world.level.ClipContext(from, from.add(way.scale(5)), net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, player));
		return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? 5 : hit.getLocation().distanceTo(from);
	}

	static float roll() {
		Film f = own();
		if (f == null || !films()) return 0;
		if (!f.feeds) return f.hit() >= outside(f) ? 0 : (f.hit() < 0 ? -5 * (1 - Style.easeInOut(f.age() / HighFive.WINDUP[f.tier])) : 0) + shaking(f) * 2.2F * Mth.sin(EventView.now() * 4.1F);
		// The head of the one who is fed goes around with the food.
		return f.b == player() ? 4 * Mth.sin(f.age() * 0.55F) * f.strong() * (f.age() < Feeding.IN ? 1 : 0.3F) : 0;
	}

	static float zoom() {
		Film f = own();
		return f == null || !f.feeds || !films() ? 1 : 1 - (f.a == player() ? 0.12F : 0.04F) * f.strong();
	}

	private static int player() {
		return Minecraft.getInstance().player.getId();
	}

	/** Where the own eyes are while somebody eats: right in front of the other face. */
	static Vec3 lean() {
		Film f = own();
		if (f == null || !f.feeds || EventView.calm()) return Vec3.ZERO;
		float t = f.age(), chew = bite(t);
		return f.a == player() ? f.dir.scale(0.24 * f.strong() + 0.04 * chew).add(0, -0.1 * f.strong(), 0) : f.dir.scale(0.06 * f.strong() + 0.03 * chew).add(0, -0.03 * chew, 0);
	}

	static void pictures(List<Identifier> list) {
		Film f = own();
		if (f == null || f.feeds || !films() || CameraRig.shot() == null) return;
		float t = f.hit();
		if (!painted(f)) return;
		// Light, paint, the negative of it, and paint again.
		String name = t < 0 ? "five_ink" : t < 1.1F ? "five_light" : f.tier == 3 && t >= 5 && t < 6.6F || f.tier == 2 && t >= 4 && t < 5 ? "five_dark" : "five_ink";
		list.add(Lockout.id(name));
	}

	/** The strong ones are painted twice: with the arms still drawn back, and when the hands meet. */
	private static boolean painted(Film f) {
		float t = f.hit();
		return t >= 0 && t < INK[f.tier] || f.tier > 1 && t >= -4 - f.tier * 0.8F && t < -3;
	}

	private static boolean inked(Film f) {
		return f != null && f == own() && !f.feeds && filming() && painted(f);
	}

	/** While the camera is outside, nothing of the usual display is on the picture. */
	public static boolean filming() {
		Film f = own();
		return f != null && !f.feeds && films() && CameraRig.shot() != null && f.hit() < outside(f);
	}

	/** On the painted pictures both are nothing but shapes. The colour is one that the shader looks for. */
	public static int tint(EntityRenderState state) {
		Look look = state.getData(LOOK);
		return look != null && look.ink ? 0xFF000000 : 0;
	}

	public static boolean bare(EntityRenderState state) {
		Look look = state.getData(LOOK);
		return look != null && look.ink;
	}

	// ------------------------------------------------------------------ bodies

	public static void extract(Entity entity, EntityRenderState state) {
		if (!(entity instanceof Player) || !(state instanceof AvatarRenderState body)) return;
		Film f = FILMS.isEmpty() ? null : film(entity.getId());
		Raise raise = RAISED.get(entity.getId());
		Push push = PUSHED.get(entity.getId());
		if (f == null && raise == null && push == null) {
			state.setData(LOOK, null);
			return;
		}
		float now = EventView.now(), up = raise == null ? 0 : Style.easeInOut((now - raise.at) / 3) * (now - raise.at > raise.ticks + 3 ? 0 : 1), out = push == null ? 0 : now - push.at;
		out = push == null || out > 9 ? 0 : Math.min(Style.easeOut(out / 2), Style.easeInOut((9 - out) / 5));
		if (f == null) {
			state.setData(LOOK, new Look(false, false, 0, 0, 0, 0, 0, 0, false, up, out));
			return;
		}
		boolean first = f.a == entity.getId();
		Vec3 ahead = first ? f.dir : f.dir.scale(-1), goal = f.feeds ? food(f) : f.at.add(0, f.pump(), 0), way = goal.subtract(entity.getPosition(1));
		// The arms are told where to go in the pixels of the model, seen from the feet.
		float scale = PX / Math.max(0.1F, body.scale), right = (float) way.dot(new Vec3(-ahead.z, 0, ahead.x));
		state.setData(LOOK, new Look(f.feeds, first, f.age(), f.feeds ? 0 : f.hit(), f.strong(), (float) way.y * scale, (float) way.dot(ahead) * scale, right * scale, inked(f), 0, 0));
		float yaw = (float) Math.toDegrees(Math.atan2(-ahead.x, ahead.z));
		body.bodyRot = yaw;
		body.yRot = 0;
		body.xRot = 0;
		body.walkAnimationSpeed = 0;
		body.nameTag = null;
		body.rightHandItemState.clear();
		body.rightArmPose = HumanoidModel.ArmPose.EMPTY;
		if (f.feeds || inked(f)) {
			body.leftHandItemState.clear();
			body.leftArmPose = HumanoidModel.ArmPose.EMPTY;
		}
	}

	private static void turn(ModelPart part, float amount, float x, float y, float z) {
		part.xRot = Mth.lerp(amount, part.xRot, x);
		part.yRot = Mth.lerp(amount, part.yRot, y);
		part.zRot = Mth.lerp(amount, part.zRot, z);
	}

	/** Points an arm at a place, both in pixels of the model. */
	private static void reach(ModelPart arm, float amount, float x, float y, float z) {
		Vector3f way = new Vector3f(x - arm.x, y - arm.y, z - arm.z);
		float flat = (float) Math.hypot(way.x, way.z);
		turn(arm, amount, -(float) Math.atan2(flat, way.y), -(float) Math.atan2(way.x, -way.z), 0);
	}

	/** Slides an arm back into its shoulder until the hand ends that many pixels before the place it points at. */
	private static void shorten(ModelPart arm, float amount, float x, float y, float z, float before) {
		Vector3f way = new Vector3f(x - arm.x, y - arm.y, z - arm.z);
		float over = 10 + before - way.length();
		if (over <= 0) return;
		way.normalize(over * amount);
		arm.x -= way.x;
		arm.y -= way.y;
		arm.z -= way.z;
	}

	/** Turns the chest and takes the shoulders along. */
	private static void twist(PlayerModel m, float angle, float lean, float amount) {
		m.body.yRot = Mth.lerp(amount, m.body.yRot, angle);
		m.body.xRot = Mth.lerp(amount, m.body.xRot, lean);
		float s = Mth.sin(angle) * 5, c = Mth.cos(angle) * 5;
		m.rightArm.z = Mth.lerp(amount, m.rightArm.z, s);
		m.rightArm.x = Mth.lerp(amount, m.rightArm.x, -c);
		m.leftArm.z = Mth.lerp(amount, m.leftArm.z, -s);
		m.leftArm.x = Mth.lerp(amount, m.leftArm.x, c);
		for (ModelPart leg : new ModelPart[]{m.rightLeg, m.leftLeg}) {
			leg.z += amount * 12 * Mth.sin(lean);
			leg.y -= amount * 12 * (1 - Mth.cos(lean));
		}
	}

	public static void model(Model<?> model, Object state) {
		if (!(state instanceof AvatarRenderState body) || !(model instanceof PlayerModel m)) return;
		Look look = body.getData(LOOK);
		if (look == null) return;
		if (look.strong <= 0) {
			// The hand goes up, and out if nobody answers.
			if (look.raise > 0) turn(m.rightArm, look.raise, -2.7F, 0.1F, 0.25F);
			if (look.push > 0) turn(m.rightArm, look.push, -1.6F + m.head.xRot, m.head.yRot, 0);
			return;
		}
		if (look.feeds) {
			if (look.first) feeds(m, look);
			else fed(m, look);
		} else claps(m, look);
	}

	/** One hand comes from below, the other one from above. They pull back, meet, and hold on. */
	private static void claps(PlayerModel m, Look look) {
		float k = look.strong, t = look.hit, swing = t >= 0 ? 1 : (float) Math.pow(Math.clamp((t + 3) / 3, 0, 1), 2.2), back = 1 - swing;
		float ring = t < 0 ? 0 : 0.16F * (float) Math.exp(-t * 0.3F) * Mth.sin(t * 2.3F);
		twist(m, 0.85F * back - 0.52F * swing + ring * 0.6F, 0.2F * swing + (look.first ? 0.16F : -0.1F) * back, k);
		// The low hand is offered first, the high one comes down on it.
		if (look.first) turn(m.rightArm, k * back, 0.95F - 2.25F * Style.easeInOut((t + 9) / 4), 0, 0.2F);
		else turn(m.rightArm, k * back, -3.5F, 0, 0.3F);
		reach(m.rightArm, k * swing, look.side, 24 - look.high + ring * 7, -look.far);
		// The other fist is clenched behind the back.
		turn(m.leftArm, k, 0.65F, 0, -0.3F - 0.14F * swing);
		turn(m.rightLeg, k, 0.5F, 0, 0.06F);
		turn(m.leftLeg, k, -0.5F, 0, -0.06F);
		m.root().y += 1.4F * k;
		turn(m.head, k, 0.12F * back - 0.06F + ring, 0, 0);
	}

	/** Bent far over, with one hand behind the head of the other so that nobody gets away. */
	private static void feeds(PlayerModel m, Look look) {
		float k = look.strong, chew = bite(look.age);
		twist(m, -0.12F, 0.42F, k);
		m.root().z -= k * (4.6F + 0.8F * chew);
		float far = m.root().z;
		// From below, so that the one who is fed sees what is coming.
		float x = look.side, y = 24 - look.high + 2.5F, z = -look.far - far;
		reach(m.rightArm, k, x, y, z);
		shorten(m.rightArm, k, x, y, z, 2.5F);
		reach(m.leftArm, k, 6.4F, -3, -16 - far);
		turn(m.head, k, -0.12F + 0.1F * Mth.sin(look.age * 0.5F), 0, 0.22F * Mth.sin(look.age * 0.42F));
	}

	/** Stiff as a board, arms out, and cheeks like a hamster. */
	private static void fed(PlayerModel m, Look look) {
		float k = look.strong, t = look.age, panic = t < Feeding.IN ? Style.easeInOut(t / Feeding.IN) : 1 - 0.75F * Style.easeInOut((t - 34) / 6), shake = Mth.sin(t * 2.4F);
		turn(m.rightArm, k, -0.5F * panic, 0, 0.35F + 1.05F * panic + 0.22F * panic * shake);
		turn(m.leftArm, k, -0.5F * panic, 0, -0.35F - 1.05F * panic + 0.22F * panic * shake);
		m.body.xRot = Mth.lerp(k, m.body.xRot, -0.12F * panic);
		float chew = bite(t);
		// The eyes follow the food on its way.
		boolean flies = t < Feeding.IN;
		turn(m.head, k, flies ? -0.12F + 0.12F * Mth.cos(t * 0.65F) : -0.2F + 0.24F * chew, flies ? 0.28F * Mth.sin(t * 0.65F) : 0, flies ? 0 : 0.05F * shake * chew);
		float full = cheeks(t);
		m.head.xScale *= 1 + 0.26F * full;
		m.head.zScale *= 1 + 0.1F * full;
		m.head.yScale *= 1 - 0.07F * full + 0.05F * chew;
	}

	/** 0 to 1 around every bite. */
	private static float bite(float t) {
		float best = 0;
		for (int b : BITES) best = Math.max(best, 1 - Math.abs(t - b) / 2.4F);
		return Style.easeInOut(Math.max(0, best));
	}

	private static float cheeks(float t) {
		return Style.easeInOut((t - Feeding.IN) / 5) * Style.easeInOut((Feeding.SWALLOW + 2 - t) / 3);
	}

	/** How far the mouth is open, 0 to 1. It waits for the food and closes with every bite. */
	private static float open(float t) {
		if (t >= Feeding.SWALLOW) return 0;
		float wait = Style.easeInOut((t - 4) / 8);
		return t < BITES[0] - 2 ? wait * (0.75F + 0.25F * Style.easeInOut((t - 14) / 6)) : Math.max(0.12F, 0.9F - bite(t) * 0.85F) * (t > BITES[2] ? 0.35F + 0.25F * Mth.sin(t * 2.2F) : 1);
	}

	// ------------------------------------------------------------------ food

	/** Like a plane it comes around in loops, and then it goes straight in. */
	private static Vec3 food(Film f) {
		float t = f.age(), high = 1.5F;
		ClientLevel level = Minecraft.getInstance().level;
		Entity fed = level.getEntity(f.b);
		if (fed != null) high = fed.getEyeHeight() - 0.12F * fed.getBbHeight() / 1.8F;
		Vec3 mouth = (fed == null ? f.at.add(f.dir.scale(0.49)) : fed.position()).add(f.dir.scale(-0.27)).add(0, high, 0), side = new Vec3(-f.dir.z, 0, f.dir.x);
		float u = Math.clamp((t - 2) / (Feeding.IN - 2), 0, 1), away = 1 - Style.easeInOut(u), in = Style.easeInOut((t - Feeding.IN + 3) / 4);
		float turn = t * 0.65F;
		return mouth.add(f.dir.scale(-0.12 - 0.05 * away + 0.12 * in)).add(side.scale(Mth.sin(turn) * 0.3 * away)).add(0, Mth.cos(turn) * 0.2 * away + 0.03 * away, 0);
	}

	private static void food(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Film f) {
		float t = f.age(), size = 0.34F;
		for (int b : BITES) size -= 0.09F * Style.easeInOut((t - b + 1) / 2);
		if (t >= BITES[2] + 1 || f.food.isEmpty()) return;
		Minecraft client = Minecraft.getInstance();
		Vec3 at = food(f);
		ItemStackRenderState state = new ItemStackRenderState();
		client.getItemModelResolver().updateForTopItem(state, f.food, ItemDisplayContext.FIXED, client.level, null, 0);
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		pose.rotate(Axis.YP.rotationDegrees((float) Math.toDegrees(Math.atan2(f.dir.x, f.dir.z)) + 25));
		// It leans into its curves.
		pose.rotate(Axis.ZP.rotationDegrees(t < Feeding.IN ? 38 * Mth.cos(t * 0.65F) : 0));
		pose.scale(size, size, size);
		state.submit(pose, out, LightCoordsUtil.getLightCoords(client.level, BlockPos.containing(at)), OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
	}

	/** Painted on the face, over whatever the skin has there. */
	private static final class Mouth extends RenderLayer<AvatarRenderState, PlayerModel> {
		Mouth(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
			super(parent);
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, float yRot, float xRot) {
			Look look = state.getData(LOOK);
			if (look == null || !look.feeds || state.isInvisible) return;
			float open = look.first ? 0.25F * look.strong : open(look.age) * look.strong;
			if (open < 0.03F) return;
			PlayerModel model = getParentModel();
			pose.pushPose();
			model.root().translateAndRotate(pose);
			model.head.translateAndRotate(pose);
			pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
			boolean smiles = look.first;
			float w = smiles ? 2.2F : 1.1F + 0.9F * open, h = smiles ? 0.8F : 3.3F * open, top = smiles ? -2 : -1.9F - h * 0.42F, z = -4.62F;
			out.order(1).submitCustomGeometry(pose, World3D.solid(), (p, buffer) -> {
				rect(p, buffer, -w - 0.35F, top - 0.35F, w + 0.35F, top + h + 0.35F, z, 0xFF7A3B34, light);
				rect(p, buffer, -w, top, w, top + h, z - 0.02F, 0xFF2A0709, light);
				if (smiles) {
					rect(p, buffer, -w, top, w, top + h, z - 0.04F, 0xFFF4F0E6, light);
					return;
				}
				rect(p, buffer, -w * 0.72F, top + h * 0.62F, w * 0.72F, top + h, z - 0.04F, 0xFFD0505C, light);
				if (h > 1.2F) rect(p, buffer, -w * 0.8F, top, w * 0.8F, top + 0.55F, z - 0.04F, 0xFFF4F0E6, light);
			});
			pose.popPose();
		}

		private static void rect(PoseStack.Pose p, VertexConsumer buffer, float x0, float y0, float x1, float y1, float z, int color, int light) {
			float[][] v = {{x0, y0}, {x0, y1}, {x1, y1}, {x1, y0}};
			for (int side = 0; side < 2; side++) for (int i = 0; i < 4; i++) {
				float[] c = v[side == 0 ? i : 3 - i];
				buffer.addVertex(p, c[0], c[1], z).setColor(color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 0, -1);
			}
		}
	}

	// ------------------------------------------------------------------ first person

	/** @return true if the arm of the game is not needed */
	public static boolean hands(PoseStack pose, SubmitNodeCollector out, AvatarRenderState body, boolean main, TempoView.Arm hands) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) return false;
		Film f = own();
		if (f == null) return false;
		if (!main || body.isInvisible || f.feeds && f.b == player.getId()) return true;
		// Where the hand has to be, seen from the eyes.
		var camera = Minecraft.getInstance().gameRenderer.mainCamera();
		Vec3 goal = f.feeds ? food(f).add(f.dir.scale(-0.03)).add(0, -0.1, 0) : f.at.add(0, f.pump(), 0), way = goal.subtract(camera.position());
		Vector3f at = new Vector3f((float) way.x, (float) way.y, (float) way.z).rotate(camera.rotation().conjugate(new org.joml.Quaternionf()));
		// At the end it goes back down on its own.
		float down = 1 - Style.easeInOut((f.ticks - f.age()) / 5), early = f.feeds ? 1 - Style.easeInOut(f.age() / 4) : f.hit() < 0 ? 1 - Style.easeInOut((f.hit() + 3) / 3) : 0;
		float low = Math.max(down, early);
		boolean slim = body.skin.model() == PlayerModelType.SLIM;
		Vector3f shoulder = new Vector3f(0.42F, -0.62F, 0.1F);
		pose.pushPose();
		pose.translate(at.x + 0.2F * low, at.y - 0.9F * low, at.z + 0.25F * low);
		float size = f.feeds ? 0.5F : 0.9F;
		pose.scale(size, size, size);
		TempoView.arm(pose, new Vector3f(at).sub(shoulder), new Vector3f(1, 0.2F, 0.2F), -1, slim, 10, 0);
		hands.submit(pose, HumanoidArm.RIGHT);
		pose.popPose();
		return true;
	}

	// ------------------------------------------------------------------ every tick

	static void tick(ClientLevel level) {
		float now = EventView.now();
		FILMS.removeIf(f -> now > f.since + f.ticks || now < f.since - 40);
		BURSTS.removeIf(b -> now > b.since + 30);
		RAISED.values().removeIf(r -> now > r.at + r.ticks + 3);
		PUSHED.values().removeIf(p -> now > p.at + 9);
		for (Film f : FILMS) {
			int age = Math.round(now - f.since);
			for (int t = f.done + 1; t <= age; t++) if (f.feeds) feed(f, t);
			else clap(level, f, t - HighFive.WINDUP[f.tier]);
			f.done = Math.max(f.done, age);
		}
		aura(level);
	}

	private static void feed(Film f, int t) {
		Vec3 at = food(f);
		for (int i = 0; i < BITES.length; i++) if (t == BITES[i]) {
			sound(at, "bite_" + (i + 1), 1, 0.9F + RANDOM.nextFloat() * 0.2F);
			if (!f.food.isEmpty()) for (int n = 0; n < 4; n++) {
				// To the sides, because right in front there is an eye on either end.
				Vec3 way = new Vec3(-f.dir.z, 0, f.dir.x).scale((n % 2 == 0 ? 1 : -1) * (0.08 + RANDOM.nextDouble() * 0.08)).add(0, 0.02 + RANDOM.nextDouble() * 0.08, 0);
				particle(new ItemParticleOption(ParticleTypes.ITEM, net.minecraft.world.item.ItemStackTemplate.fromNonEmptyStack(f.food)), at.add(way.x, -0.08, way.z), way);
			}
		}
		if (t == Feeding.IN - 1) sound(at, "stuff", 0.9F, 1);
		if (t != Feeding.SWALLOW) return;
		sound(at, "swallow", 1, 0.95F + RANDOM.nextFloat() * 0.1F);
		for (int i = 0; i < 5; i++) particle(ParticleTypes.HEART, at.add(RANDOM.nextGaussian() * 0.35, 0.45 + RANDOM.nextDouble() * 0.3, RANDOM.nextGaussian() * 0.35), Vec3.ZERO);
	}

	private static Vec3 around() {
		return new Vec3(RANDOM.nextGaussian(), RANDOM.nextGaussian(), RANDOM.nextGaussian()).normalize();
	}

	private static void clap(ClientLevel level, Film f, int t) {
		// Nothing flies in front of the painted pictures, and the light breaks out of the last one.
		boolean seen = f == own() && filming();
		int boom = seen ? Mth.ceil(INK[f.tier]) : 0;
		if (seen && inked(f)) Minecraft.getInstance().particleEngine.clearParticles();
		if (t < 0) {
			// Light is pulled in from all sides.
			for (int i = 0; i < 1 + 3 * f.tier; i++) {
				Vec3 from = around().scale(0.9 + RANDOM.nextDouble() * 0.9);
				particle(f.tier == 3 && i % 3 == 0 ? new DustParticleOptions(0xFF2A40, 1) : ParticleTypes.ELECTRIC_SPARK, f.at.add(from), from.scale(-0.6));
			}
			return;
		}
		if (t < boom) return;
		if (t == boom) {
			BURSTS.add(new Burst(f.at, f.dir, f.since + HighFive.WINDUP[f.tier] + (seen ? INK[f.tier] : 0), f.tier));
			LocalPlayer me = Minecraft.getInstance().player;
			if (!f.has(me.getId())) {
				double far = me.position().distanceTo(f.at);
				if (far < 24) EventCamera.shake((float) ((0.15 + 0.4 * f.tier) * (1 - far / 24)));
			}
			// A shell of white crumbs that opens around both and leaves them free to be seen.
			int n = new int[]{10, 34, 80, 150}[f.tier];
			for (int i = 0; i < n; i++) particle(ParticleTypes.FIREWORK, f.at.add(around().scale(0.3)), around().scale((0.16 + 0.1 * f.tier) * (0.75 + RANDOM.nextDouble() * 0.5)));
			for (int i = 0; i < 6 + 10 * f.tier; i++) particle(ParticleTypes.CRIT, f.at, around().scale(0.4 + 0.25 * f.tier));
			if (f.tier > 1) for (int i = 0; i < 7 * f.tier; i++) particle(new DustParticleOptions(GLOW[f.tier] & 0xFFFFFF, 1.3F), f.at.add(around().multiply(1, 0.6, 1).normalize().scale(1.7 + RANDOM.nextDouble())), around().scale(1.5));
			if (f.tier > 0) ground(level, f);
			return;
		}
		if (f.tier > 0 && t < 26 && f.ticks - t - HighFive.WINDUP[f.tier] > 4) for (int i = 0; i < f.tier; i++) particle(ParticleTypes.FIREWORK, f.at.add(around().scale(1.3 + RANDOM.nextDouble() * 1.2)), new Vec3(0, 0.02, 0).add(around().scale(0.015)));
	}

	/** A ring of dust, made out of what they stand on. */
	private static void ground(ClientLevel level, Film f) {
		Vec3 feet = f.at.add(0, -1.25, 0);
		var state = level.getBlockState(BlockPos.containing(feet.x, feet.y - 0.3, feet.z));
		int n = 24 + 26 * f.tier;
		for (int i = 0; i < n; i++) {
			double a = Math.PI * 2 * i / n;
			Vec3 way = new Vec3(Math.sin(a), 0, Math.cos(a));
			particle(ParticleTypes.CLOUD, feet.add(way.scale(0.7)).add(0, 0.1, 0), way.scale(0.12 + 0.09 * f.tier).add(0, 0.01, 0));
			if (!state.isAir() && state.getFluidState().isEmpty() && f.tier > 1) particle(new BlockParticleOption(ParticleTypes.BLOCK, state), feet.add(way.scale(0.8)).add(0, 0.15, 0), way.scale(4).add(0, 5, 0));
		}
	}

	// ------------------------------------------------------------------ aura

	private static int tier(int entity) {
		EventView.Live live = EventView.get(FIVE);
		return live == null || !live.started() ? -1 : live.data().getCompoundOrEmpty("boosts").getIntOr(Integer.toString(entity), -1);
	}

	private static boolean unseen(Entity e) {
		return e.isInvisible() || e.isSpectator() || e == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson() && CameraRig.shot() == null;
	}

	private static void aura(ClientLevel level) {
		if (!EventView.active(FIVE)) return;
		for (Player p : level.players()) {
			int tier = tier(p.getId());
			if (tier < 0 || inked(film(p.getId()))) continue;
			boolean own = unseen(p) && p == Minecraft.getInstance().player;
			// Through the own eyes only a little of it rises at the edge of the picture.
			for (int i = 0; i < (own ? 1 : 1 + tier); i++) {
				if (own && RANDOM.nextInt(4 - Math.min(2, tier)) > 0) continue;
				double a = RANDOM.nextDouble() * Math.PI * 2, r = own ? 1.1 : 0.45 + RANDOM.nextDouble() * 0.25;
				Vec3 at = p.position().add(Math.sin(a) * r, RANDOM.nextDouble() * p.getBbHeight() * (own ? 0.5 : 0.9), Math.cos(a) * r);
				ParticleOptions type = i % 2 == 0 ? new DustParticleOptions(GLOW[tier] & 0xFFFFFF, 0.55F + 0.08F * tier) : ParticleTypes.ELECTRIC_SPARK;
				if (RANDOM.nextInt(tier == 0 ? 3 : 2) > 0) continue;
				particle(type, at, new Vec3(0, 0.05 + 0.02 * tier, 0));
			}
		}
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		if (!EventView.active(FIVE) && FILMS.isEmpty()) return;
		for (Film f : FILMS) if (f.feeds) food(pose, out, camera, f);
		Film own = own();
		// The painted pictures have a light of their own.
		if (inked(own)) return;
		ClientLevel level = Minecraft.getInstance().level;
		World3D.lights(pose, out, camera, l -> {
			for (Player p : level.players()) {
				int tier = tier(p.getId());
				if (tier >= 0 && !unseen(p)) flames(l, camera, p, tier, now, partial);
			}
			for (Burst b : BURSTS) rays(l, camera, b, now);
		});
		for (Film f : FILMS) if (!f.feeds && f.hit() < 0) {
			float t = Math.clamp(f.age() / HighFive.WINDUP[f.tier], 0, 1), r = (0.15F + 0.22F * f.tier) * t * t * (0.85F + 0.15F * Mth.sin(now * 3.3F));
			World3D.flare(pose, out, camera, f.at, r * 2.6F, Style.alpha(GLOW[f.tier], 0.5F * t), Style.alpha(GLOW[f.tier], 0));
			World3D.flare(pose, out, camera, f.at, r, Style.alpha(CORE[f.tier], t), Style.alpha(CORE[f.tier], 0));
		}
		for (Burst b : BURSTS) {
			float age = now - b.since, big = 0.7F + 0.75F * b.tier, t = age / (7 + 4 * b.tier);
			if (age < 0) continue;
			float flash = (float) Math.exp(-age * 0.42F);
			World3D.flare(pose, out, camera, b.at, big * (0.7F + 0.5F * flash), Style.alpha(CORE[b.tier], 0.9F * flash), Style.alpha(GLOW[b.tier], 0));
			if (t >= 1) continue;
			float grown = 1 - (1 - t) * (1 - t) * (1 - t), fades = (1 - t) * (1 - t);
			for (int i = 0; i <= b.tier; i++) {
				double r = (1 + 1.7 * b.tier) * grown * (1 - 0.22 * i);
				World3D.ring(pose, out, camera, b.at.add(0, i == 0 ? 0 : -1.18 + 0.02 * i, 0), r * 0.78, r, Style.alpha(GLOW[b.tier], 0), Style.alpha(i == 0 ? CORE[b.tier] : GLOW[b.tier], 0.75F * fades));
			}
		}
	}

	/** Spikes of light in all directions, and long ones to the left and right as in a lens. */
	private static void rays(World3D.Lights l, Vec3 camera, Burst b, float now) {
		float age = now - b.since, life = 6 + 5 * b.tier, t = age / life;
		if (t < 0 || t >= 1) return;
		RandomSource random = RandomSource.create((long) (b.since * 100));
		int n = 5 + 9 * b.tier;
		for (int i = 0; i < n; i++) {
			Vec3 way = new Vec3(random.nextGaussian(), random.nextGaussian() + 0.25, random.nextGaussian()).normalize();
			double long_ = (0.7 + random.nextDouble()) * (0.6 + 0.75 * b.tier), head = Style.easeOut(Math.min(1, t * 1.6F)) * long_, tail = Style.easeInOut(t) * long_;
			World3D.ray(l, camera, b.at.add(way.scale(tail)), b.at.add(way.scale(head)), 0.025 + 0.012 * b.tier, Style.alpha(CORE[b.tier], 1 - t), Style.alpha(GLOW[b.tier], 0));
		}
	}

	/** Tongues of light that lick up around a body, each at its own pace. */
	private static void flames(World3D.Lights l, Vec3 camera, Player p, int tier, float now, float partial) {
		Vec3 feet = p.getPosition(partial);
		double tall = p.getBbHeight(), wide = p.getBbWidth() * 0.62;
		int n = 9 + 3 * tier;
		float strong = 0.2F + 0.09F * tier;
		for (int i = 0; i < n; i++) {
			float speed = 0.05F + 0.012F * (i * 7 % 5), life = Mth.positiveModulo(now * speed + i * 0.381966F, 1), glow = Mth.sin(life * Mth.PI);
			double a = i * 2.39996 + Math.sin(now * 0.05 + i) * 0.3, r = wide * (1 - 0.35 * life);
			Vec3 low = feet.add(Math.sin(a) * r, tall * (life * 0.65 - 0.05), Math.cos(a) * r), high = feet.add(Math.sin(a + 0.25) * r * 0.55, tall * (life * 0.65 + 0.42 + 0.1 * tier), Math.cos(a + 0.25) * r * 0.55);
			World3D.ray(l, camera, low, high, 0.15 + 0.025 * tier, Style.alpha(GLOW[tier], strong * glow), Style.alpha(tier == 3 && i % 3 == 0 ? CORE[tier] : GLOW[tier], 0));
			if (tier > 0 && i % 2 == 0) World3D.ray(l, camera, low, low.lerp(high, 0.7), 0.05, Style.alpha(CORE[tier], strong * glow), Style.alpha(GLOW[tier], 0));
		}
		if (tier < 3) return;
		// Now and then a bolt runs over the strongest ones.
		RandomSource random = RandomSource.create((long) Math.floor(now / 2) * 31 + p.getId());
		if (random.nextInt(3) > 0) return;
		double a = random.nextDouble() * Math.PI * 2;
		Vec3 at = feet.add(Math.sin(a) * wide, random.nextDouble() * tall * 0.5, Math.cos(a) * wide);
		for (int i = 0; i < 5; i++) {
			a += random.nextGaussian() * 0.5;
			Vec3 to = feet.add(Math.sin(a) * wide * 1.15, at.y - feet.y + tall * (0.06 + random.nextDouble() * 0.12), Math.cos(a) * wide * 1.15);
			World3D.ray(l, camera, at, to, 0.022, 0xFFFFFFFF, 0xFFFF8090);
			at = to;
		}
	}

	// ------------------------------------------------------------------ display

	/** Black bars while the camera is outside, and how good it was. */
	static boolean draw(Draw d, EventView.Live live) {
		if (!live.id().equals(FIVE)) return false;
		Film f = own();
		if (f == null || f.feeds) return true;
		float t = f.hit(), out = outside(f);
		if (films() && CameraRig.shot() != null) {
			float in = Math.min(Style.easeInOut(f.age() / 4), Style.easeInOut((out - t) / 3)), h = d.height() * 0.1F * in;
			d.rect(0, 0, d.width(), h, 0xFF000000);
			d.rect(0, d.height() - h, d.width(), h, 0xFF000000);
		}
		float since = t - INK[f.tier];
		if (since < 0) return true;
		float gone = Style.easeInOut((f.ticks - f.age()) / 5), size = (1.8F + 0.4F * f.tier) * (EventView.calm() ? 1 : 1 + 1.4F * (1 - Style.easeOut(since / 4)));
		if (gone < 0.05F) return true;
		float x = d.width() / 2F, y = Math.min(d.height() * 0.77F, d.height() - 68);
		d.centeredShadowed(Component.translatable("event.lockout.high_five.tier" + (f.tier + 1)), x, y - size * 4, size, Style.alpha(GLOW[f.tier], gone));
		Component apart = f.apart == 0 ? Component.translatable("event.lockout.high_five.exact") : Component.translatable("event.lockout.high_five.apart", f.apart);
		if (since > 4) d.centeredShadowed(apart, x, y + 16, 1, Style.alpha(Style.WARM, gone));
		return true;
	}
}
