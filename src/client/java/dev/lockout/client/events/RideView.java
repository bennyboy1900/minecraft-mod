package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.ArrowRide;
import dev.lockout.events.Phase;
import dev.lockout.game.Marks;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.object.projectile.ArrowModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.ArrowRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/** Riding on an arrow: how it flies, because players move themselves in Minecraft, and what it looks like. */
public final class RideView {
	// ---- the flight, in blocks per tick
	private static final double FASTEST = 3.4, CRUISE = 1.2, SLOWEST = 0.5;
	/** Below this the nose goes down by itself. */
	private static final double STALLS = 0.75;
	/** Hitting something flatter than this only scrapes along. */
	private static final double GRAZE = 0.45;
	private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/entity/projectiles/arrow.png");
	/** How much bigger than a real one, and how high above the feet of the rider it lies. */
	private static final float BIG = 1.7F, UNDER = 0.2F;
	private static final int TRAIL = 16;
	private static final RandomSource RANDOM = RandomSource.create();

	private static boolean riding, jumpHeld, sneakHeld;
	private static Input raw = Input.EMPTY;
	private static Vec3 way = new Vec3(0, 0, 1), last = Vec3.ZERO;
	private static double pace, cruise = CRUISE;
	private static int age, near, rustled, hang, leafy;
	private static int chain;
	private static float chained = -100, mix, rolled, zoomed, punch, shown;
	private static ArrowModel model;

	/** How a rider looks on every screen, calculated from what can be seen of them. */
	private static final class Rider {
		Vec3 last, way;
		float yaw, yawO, pitch, pitchO, lean, leanO, spin;
		int seen;
		/** Where the body is drawn in this picture, so that the arrow is exactly below it. */
		Vec3 drawn;
		float partial, drawnAt;
		double pace;
		final Deque<Vec3> trail = new ArrayDeque<>();
	}

	private record Look(float yaw, float pitch, float lean, float time) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:ride");
	private static final Map<Integer, Rider> RIDERS = new HashMap<>();

	private RideView() {
	}

	static void clear() {
		riding = false;
		RIDERS.clear();
		mix = rolled = zoomed = punch = 0;
		chain = hang = leafy = 0;
		chained = -100;
		model = null;
	}

	static boolean riding() {
		return riding;
	}

	static boolean any() {
		return riding || mix > 0.001F || Math.abs(rolled) > 0.02F || zoomed > 0.002F || punch > 0.002F;
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		if (what.equals("ride_chain")) {
			chain = tag.getIntOr("chain", 1);
			chained = now;
			return true;
		}
		if (!what.equals("ride")) return false;
		var client = Minecraft.getInstance();
		if (!(client.level.getEntity(tag.getIntOr("entity", -1)) instanceof Player p)) return true;
		boolean on = tag.getBooleanOr("on", false);
		float power = tag.getFloatOr("power", 0);
		if (p == client.player) {
			if (on && power > 0) start(client.player, power);
			else if (!on && riding) stop(client.player);
		} else if (on) {
			rider(p).seen = 0;
			Phase.rustle(p, true);
		} else {
			RIDERS.remove(p.getId());
			Phase.rustle(p, false);
		}
		return true;
	}

	private static Rider rider(Player p) {
		return RIDERS.computeIfAbsent(p.getId(), id -> {
			Rider r = new Rider();
			r.last = p.position();
			r.way = p.getLookAngle();
			r.yaw = r.yawO = p.getYRot();
			r.pitch = r.pitchO = p.getXRot();
			return r;
		});
	}

	private static void play(Entity at, SoundEvent sound, float loud, float pitch) {
		at.level().playLocalSound(at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, loud, pitch, false);
	}

	// ------------------------------------------------------------------ keys

	/** The keys only get somebody off. Everything else is done with the eyes. */
	static Input walk(Input in) {
		raw = in;
		return riding ? Input.EMPTY : in;
	}

	// ------------------------------------------------------------------ the flight

	private static void start(LocalPlayer p, float power) {
		Vec3 look = p.getLookAngle();
		if (!riding) {
			// Off the ground first, otherwise it would scrape along it.
			if (p.onGround() && look.y < 0.14) look = new Vec3(look.x, 0.14, look.z).normalize();
			pace = 0;
			RIDERS.remove(p.getId());
		}
		riding = true;
		way = look;
		// Half drawn it only hops along, fully drawn it is off.
		pace = Mth.lerp(Math.pow(power, 1.3), 0.6, FASTEST * 0.94);
		cruise = Mth.lerp(power, 0.6, CRUISE * 1.25);
		last = p.position();
		age = near = 0;
		jumpHeld = sneakHeld = true;
		punch = 0.35F * power;
		Phase.rustle(p, true);
		Rider r = rider(p);
		r.way = way;
		play(p, SoundEvents.TRIDENT_RIPTIDE_1.value(), 0.5F, 1.5F);
		set(p);
	}

	private static void stop(LocalPlayer p) {
		riding = false;
		RIDERS.remove(p.getId());
		leafy = 12;
		hang = 0;
	}

	private static void set(LocalPlayer p) {
		p.setDeltaMovement(way.scale(pace));
		p.setOnGround(false);
		p.fallDistance = 0;
	}

	private static void off(LocalPlayer p, String what, int value, Vec3 throwTo) {
		ClientMatch.send("event", what, value);
		stop(p);
		p.setDeltaMovement(throwTo);
		p.setOnGround(false);
		p.fallDistance = 0;
	}

	/** After the tick of the player: the movement of the next one. */
	static void move(LocalPlayer p) {
		boolean jump = raw.jump() && !jumpHeld, sneak = raw.shift() && !sneakHeld;
		jumpHeld = raw.jump();
		sneakHeld = raw.shift();
		if (!riding) {
			if (leafy > 0 && --leafy == 0) Phase.rustle(p, false);
			hang(p);
			return;
		}
		if (!EventView.active("arrow_rider") || !p.isAlive() || p.isPassenger() || p.isSpectator()) {
			stop(p);
			return;
		}
		age++;
		Vec3 flat = way.multiply(1, 0, 1);
		if (jump || sneak) {
			// All of the speed, and a bit up. The arrow goes on without its rider.
			off(p, "ride_off", ArrowRide.JUMP, flat.scale(pace * 0.75).add(0, Math.max(0.55, way.y * pace * 0.6 + 0.4), 0));
			play(p, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7F, 1.4F);
			return;
		}
		Vec3 at = p.position(), went = at.subtract(last);
		last = at;
		if (age > 2 && went.dot(way) < pace * 0.8 && bump(p, went)) return;
		steer(p);
		LivingEntity victim = victim(p);
		if (victim != null) {
			strike(p, victim);
			return;
		}
		set(p);
	}

	/** The arrow is heavy: it follows the eyes, but only so fast. */
	private static void steer(LocalPlayer p) {
		Vec3 look = p.getLookAngle();
		double angle = Math.acos(Math.clamp(way.dot(look), -1, 1));
		if (angle > 0.001) {
			double most = Math.toRadians(Mth.lerp(Math.min(1, pace / FASTEST), 7.5, 4.6)), turn = Math.min(angle * 0.2, most);
			Vec3 side = look.subtract(way.scale(look.dot(way)));
			// Straight back has no side of its own.
			side = side.lengthSqr() < 1e-6 ? Vec3.directionFromRotation(0, p.getYRot() + 90) : side.normalize();
			way = way.scale(Math.cos(turn)).add(side.scale(Math.sin(turn))).normalize();
		}
		// Down gives speed, up costs it.
		pace -= way.y * (way.y > 0 ? 0.035 : 0.05);
		pace += (cruise - pace) * 0.01;
		if (p.isInWater() || p.isInLava()) pace *= 0.93;
		if (pace < STALLS) way = way.add(0, -(STALLS - pace) * 0.16, 0).normalize();
		// Close past something is what makes it fast.
		if (age > 10 && !p.level().noBlockCollision(p, p.getBoundingBox().inflate(1.1))) {
			pace += 0.022;
			if (near++ % 9 == 0) play(p, SoundEvents.PLAYER_ATTACK_SWEEP, 0.25F + (float) pace * 0.12F, 0.9F + Math.min(1, near * 0.02F));
		} else if (near > 0) near = Math.max(0, near - 2);
		pace = Math.clamp(pace, SLOWEST, FASTEST);
	}

	/** @return true if that was the end of the ride */
	private static boolean bump(LocalPlayer p, Vec3 went) {
		Vec3 middle = p.position().add(0, UNDER, 0);
		BlockHitResult hit = p.level().clip(new ClipContext(middle.subtract(way.scale(0.4)), middle.add(way.scale(pace + 0.6)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
		Vec3 wall = hit.getType() != HitResult.Type.MISS ? hit.getDirection().getUnitVec3() : p.horizontalCollision ? went.subtract(way.scale(went.dot(way))) : new Vec3(0, way.y > 0 ? -1 : 1, 0);
		wall = wall.lengthSqr() < 1e-4 ? way.scale(-1) : wall.normalize();
		double into = -way.dot(wall);
		if (into < GRAZE) {
			way = way.add(wall.scale(Math.max(0, into) + 0.1)).normalize();
			pace = Math.max(SLOWEST, pace * 0.97);
			play(p, SoundEvents.GRINDSTONE_USE, 0.25F, 1.7F);
			for (int i = 0; i < 8; i++) p.level().addParticle(ParticleTypes.ELECTRIC_SPARK, middle.x, middle.y - 0.1, middle.z, -way.x + RANDOM.nextGaussian() * 0.4, 0.3 + RANDOM.nextDouble() * 0.4, -way.z + RANDOM.nextGaussian() * 0.4);
			return false;
		}
		// The arrow sticks, its rider does not. Up a wall there is enough height to get over the edge.
		Vec3 flat = way.multiply(1, 0, 1);
		boolean floor = wall.y > 0.5;
		play(p, SoundEvents.ARROW_HIT, 1, 0.7F);
		play(p, SoundEvents.WOODEN_TRAPDOOR_CLOSE, 0.7F, 0.6F);
		EventCamera.shake((float) Math.min(1, pace * 0.35));
		if (hit.getType() != HitResult.Type.MISS) for (int i = 0; i < 24; i++) p.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, p.level().getBlockState(hit.getBlockPos())), hit.getLocation().x, hit.getLocation().y, hit.getLocation().z, wall.x + RANDOM.nextGaussian(), wall.y + RANDOM.nextGaussian(), wall.z + RANDOM.nextGaussian());
		off(p, "ride_off", ArrowRide.WALL, floor ? flat.scale(pace * 0.6).add(0, 0.62, 0) : flat.scale(0.22).add(0, wall.y < -0.5 ? -0.1 : 0.92, 0));
		return true;
	}

	/** Whoever is next in the way. */
	private static LivingEntity victim(LocalPlayer p) {
		if (age < 2) return null;
		Vec3 go = way.scale(pace), from = p.position().add(0, UNDER, 0);
		LivingEntity best = null;
		double nearest = Double.MAX_VALUE;
		for (Entity e : p.level().getEntities(p, p.getBoundingBox().expandTowards(go).inflate(1), e -> e instanceof LivingEntity l && l.isAlive() && e.isPickable() && !e.isSpectator())) {
			AABB box = e.getBoundingBox().inflate(0.45);
			double far = box.contains(from) ? 0 : box.clip(from, from.add(go)).map(from::distanceToSqr).orElse(Double.MAX_VALUE);
			if (far >= nearest) continue;
			nearest = far;
			best = (LivingEntity) e;
		}
		return best;
	}

	private static void strike(LocalPlayer p, LivingEntity victim) {
		play(p, SoundEvents.TRIDENT_HIT, 1, 1.1F);
		play(p, SoundEvents.PLAYER_ATTACK_CRIT, 1, 0.8F);
		play(p, SoundEvents.ARROW_HIT_PLAYER, 0.6F, Math.min(2, 0.8F + 0.15F * chain));
		play(p, SoundEvents.MACE_SMASH_AIR, 0.8F, 1.2F);
		EventCamera.shake((float) Math.min(1, 0.35 + pace * 0.2));
		punch = 0.3F;
		Vec3 flat = way.multiply(1, 0, 1).normalize();
		double fast = pace;
		off(p, "ride_hit", victim.getId(), flat.scale(Math.max(0.7, fast * 0.6)).add(0, 0.78, 0));
		// Time enough to draw the bow once more.
		hang = 60;
	}

	/** After a hit the bow can be drawn again in the air, and as long as it is drawn the fall is slow. */
	private static void hang(LocalPlayer p) {
		if (hang <= 0) return;
		hang = p.onGround() || p.isInWater() ? 0 : hang - 1;
		Vec3 v = p.getDeltaMovement();
		if (hang > 0 && p.isUsingItem() && p.getUseItem().has(Marks.RIDING) && v.y < -0.08) p.setDeltaMovement(v.x, -0.08, v.z);
	}

	// ------------------------------------------------------------------ every tick

	static void tick(ClientLevel level) {
		LocalPlayer own = Minecraft.getInstance().player;
		if (riding && !EventView.active("arrow_rider")) stop(own);
		RIDERS.entrySet().removeIf(e -> {
			boolean mine = own.getId() == e.getKey();
			if (!(level.getEntity(e.getKey()) instanceof Player p) || !p.isAlive() || !(mine ? riding : ++e.getValue().seen < 60)) return true;
			one(level, p, e.getValue(), mine);
			return false;
		});
	}

	private static void one(ClientLevel level, Player p, Rider r, boolean mine) {
		Vec3 went = p.position().subtract(r.last);
		r.last = p.position();
		r.pace = went.length();
		if (mine) r.way = way;
		else if (r.pace > 0.1) r.way = r.way.lerp(went.normalize(), 0.5).normalize();
		r.yawO = r.yaw;
		r.pitchO = r.pitch;
		r.leanO = r.lean;
		float turn = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-r.way.x, r.way.z)) - r.yaw);
		r.yaw += turn;
		r.pitch = (float) -Math.toDegrees(Math.asin(Math.clamp(r.way.y, -1, 1)));
		r.lean += (Math.clamp(turn * 8, -55, 55) - r.lean) * 0.22F;
		r.spin += 6 + (float) r.pace * 9;
		r.trail.addFirst(p.position().add(0, UNDER, 0).subtract(r.way.scale(0.7)));
		while (r.trail.size() > TRAIL) r.trail.removeLast();
		int id = p.getId();
		var wind = HardwareView.loop(p, "wind", (float) Math.min(1, 0.15 + r.pace * 0.3), () -> RIDERS.containsKey(id));
		if (wind != null) wind.tone = 0.7F + (float) Math.min(0.9, r.pace * 0.28);
		// Leaves burst when somebody flies through them.
		BlockPos pos = BlockPos.containing(p.position().add(0, UNDER, 0));
		BlockState in = level.getBlockState(pos);
		if (in.is(BlockTags.LEAVES) && rustled++ % 2 == 0) {
			SoundEvents.GRASS.breakSound().ifPresent(sound -> play(p, sound.value(), 0.6F, 1.1F + RANDOM.nextFloat() * 0.3F));
			for (int i = 0; i < 10; i++) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, in), p.getRandomX(2), p.getRandomY(), p.getRandomZ(2), r.way.x * 2, 0.4, r.way.z * 2);
		}
		if (r.pace > 1.9 && RANDOM.nextInt(2) == 0) level.addParticle(ParticleTypes.CRIT, p.getX(), p.getY() + UNDER, p.getZ(), -r.way.x * 0.4, 0, -r.way.z * 0.4);
	}

	// ------------------------------------------------------------------ the picture

	private static float partial() {
		return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
	}

	public static void extract(Entity entity, EntityRenderState state) {
		if (!(entity instanceof Player p) || !(state instanceof AvatarRenderState body)) return;
		Rider r = RIDERS.get(p.getId());
		if (r == null) {
			state.setData(LOOK, null);
			return;
		}
		float partial = Math.clamp(state.ageInTicks - p.tickCount, 0, 1), yaw = Mth.rotLerp(partial, r.yawO, r.yaw), head = body.bodyRot + body.yRot;
		state.setData(LOOK, new Look(yaw, Mth.lerp(partial, r.pitchO, r.pitch), Mth.lerp(partial, r.leanO, r.lean), p.tickCount + partial));
		r.drawn = new Vec3(state.x, state.y, state.z);
		r.partial = partial;
		r.drawnAt = p.tickCount;
		body.bodyRot = yaw;
		body.yRot = Math.clamp(Mth.wrapDegrees(head - yaw), -80, 80);
		// The body already leans with the arrow.
		body.xRot = Math.clamp(body.xRot - Mth.lerp(partial, r.pitchO, r.pitch), -50, 50);
		body.walkAnimationSpeed = 0;
		body.isCrouching = false;
		body.isPassenger = true;
	}

	/** Tips and leans together with the arrow, around the place where both touch. */
	static void pose(LivingEntityRenderState state, PoseStack pose) {
		Look l = state.getData(LOOK);
		if (l == null) return;
		float at = UNDER / Math.max(0.05F, state.scale);
		pose.translate(0, at, 0);
		pose.rotate(Axis.ZP.rotationDegrees(-l.lean));
		pose.rotate(Axis.XP.rotationDegrees(-l.pitch));
		pose.translate(0, -at, 0);
	}

	public static void model(Model<?> model, Object state) {
		if (!(state instanceof AvatarRenderState body) || !(model instanceof PlayerModel m)) return;
		Look l = body.getData(LOOK);
		if (l == null) return;
		// Astride, legs down on both sides, trailing in the wind.
		float flutter = EventView.calm() ? 0 : Mth.sin(l.time * 1.3F) * 0.08F;
		m.rightLeg.setRotation(-0.55F + flutter, 0.25F, 0.42F);
		m.leftLeg.setRotation(-0.55F - flutter, -0.25F, -0.42F);
		if (!body.isUsingItem) {
			// One hand on the shaft, the other one up.
			m.leftArm.setRotation(-0.75F, 0.25F, 0);
			m.rightArm.setRotation(-2.7F + flutter * 1.5F, 0, 0.35F + flutter);
		}
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float partial) {
		if (RIDERS.isEmpty()) return;
		Minecraft client = Minecraft.getInstance();
		if (model == null) model = new ArrowModel(client.getEntityModels().bakeLayer(ModelLayers.ARROW));
		RIDERS.forEach((id, r) -> {
			Entity e = client.level.getEntity(id);
			if (e == null) return;
			boolean drawn = r.drawn != null && r.drawnAt == e.tickCount;
			float part = drawn ? r.partial : partial;
			Vec3 at = (drawn ? r.drawn : e.getPosition(partial)).add(0, UNDER, 0);
			float yaw = Mth.rotLerp(part, r.yawO, r.yaw), pitch = Mth.lerp(part, r.pitchO, r.pitch);
			pose.pushPose();
			pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
			pose.rotate(Axis.YP.rotationDegrees(-yaw - 90));
			pose.rotate(Axis.ZP.rotationDegrees(-pitch));
			pose.rotate(Axis.XP.rotationDegrees(Mth.lerp(part, r.leanO, r.lean)));
			pose.scale(BIG, BIG, BIG);
			// The rider sits behind the middle.
			pose.translate(0.22F, 0, 0);
			int light = LightCoordsUtil.getLightCoords(client.level, BlockPos.containing(at));
			out.submitModel(model, new ArrowRenderState(), pose, RenderTypes.entityCutout(TEXTURE), light, OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
			trail(pose, out, camera, r, at.subtract(r.way.scale(0.7)));
		});
	}

	/** Two bands of light behind the feathers. */
	private static void trail(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Rider r, Vec3 tail) {
		int color = Style.mix(0xFFBFEFFF, 0xFFFFC24A, (float) Math.clamp((r.pace - 1.4) / 1.5, 0, 1));
		Vec3 side = Vec3.directionFromRotation(0, r.yaw + 90).scale(0.13);
		World3D.lights(pose, out, camera, to -> {
			Vec3 before = tail;
			int i = 0;
			for (Vec3 p : r.trail) {
				float a = 1 - i / (float) TRAIL, b = 1 - (i + 1F) / TRAIL;
				if (before.distanceToSqr(p) > 1e-4) for (int s = -1; s <= 1; s += 2) World3D.ray(to, camera, before.add(side.scale(s)), p.add(side.scale(s)), 0.05 + 0.05 * a, Style.alpha(color, 0.7F * a), Style.alpha(color, 0.7F * b));
				before = p;
				i++;
			}
		});
	}

	// ------------------------------------------------------------------ camera

	static void frame(float seconds) {
		boolean calm = EventView.calm();
		Rider r = riding ? RIDERS.get(Minecraft.getInstance().player.getId()) : null;
		float lean = r == null || calm ? 0 : Mth.lerp(partial(), r.leanO, r.lean) * 0.28F, wide = r == null ? 0 : (float) Math.max(0, pace - 0.9) * (calm ? 0.04F : 0.17F);
		rolled += (lean - rolled) * (1 - (float) Math.exp(-seconds * 8));
		zoomed += (wide - zoomed) * (1 - (float) Math.exp(-seconds * 4));
		punch *= (float) Math.exp(-seconds * 5);
		shown += ((float) pace - shown) * (1 - (float) Math.exp(-seconds * 6));
		mix = calm ? riding ? 1 : 0 : Mth.approach(mix, riding ? 1 : 0, seconds * 4);
	}

	static float roll() {
		return Math.abs(rolled) < 0.02F ? 0 : rolled;
	}

	static float zoom() {
		return 1 + zoomed + (EventView.calm() ? 0 : punch);
	}

	/** On the way out of the head nobody wants to see it from inside. */
	static boolean inside() {
		return mix < 0.45F && Minecraft.getInstance().options.getCameraType().isFirstPerson();
	}

	/** Close behind the small rider. The look goes where the mouse goes, the arrow comes after. */
	static CameraRig.Shot shot(LocalPlayer p, float partial) {
		Minecraft client = Minecraft.getInstance();
		boolean own = client.options.getCameraType().isFirstPerson(), front = client.options.getCameraType().isMirrored();
		if (mix < 0.01F || own && !ClientOptions.get().cameraEvents) return null;
		Vec3 eye = p.getEyePosition(partial), look = p.getViewVector(partial).scale(front ? -1 : 1), head = p.getPosition(partial).add(0, 0.55, 0);
		// The usual four blocks of the other views end in the middle of the feathers.
		if (!own) eye = eye.subtract(look.scale(4));
		Vec3 goal = own ? head.subtract(look.scale(2.1 + Math.min(1, zoomed * 1.5))).add(0, 0.3, 0) : head.subtract(look.scale(6)).add(0, 1.9, 0);
		var hit = client.level.clip(new ClipContext(head, goal, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
		if (hit.getType() != HitResult.Type.MISS && !client.level.getBlockState(hit.getBlockPos()).is(BlockTags.LEAVES)) goal = hit.getLocation().lerp(head, 0.12);
		return new CameraRig.Shot(eye.lerp(goal, Style.easeInOut(mix)), p.getViewYRot(partial) + (front ? 180 : 0), p.getViewXRot(partial) * (front ? -1 : 1), client.options.fov().get());
	}

	// ------------------------------------------------------------------ display

	static void draw(Draw d) {
		float age = EventView.now() - chained;
		if (chain > 1 && age >= 0 && age < 30) {
			float pop = EventView.calm() ? 1 : 1 + 0.8F * Math.max(0, 1 - age / 6);
			d.centeredShadowed(Component.literal("×" + chain), d.width() / 2F, d.height() / 2F + 24 - 4 * pop, 1.9F * pop, Style.alpha(Style.GOLD, Math.min(1, (30 - age) / 8)));
		}
		if (riding) d.shadowed(Component.translatable("event.lockout.rollercoaster.speed", Math.round(shown * 72)), d.width() / 2F + 100, d.height() - 16, 1.3F, shown > 2 ? Style.GOLD : Style.WARM);
	}
}
