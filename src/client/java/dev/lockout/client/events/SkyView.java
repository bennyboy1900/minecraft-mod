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
import dev.lockout.core.Flight;
import dev.lockout.events.Phase;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/** Supersonic: how somebody flies, because players move themselves in Minecraft, and the wings, trails and flashes around them. */
public final class SkyView {
	/** Ticks straight up after the second jump. */
	private static final int LIFT = 14;
	/** One turn around the own axis. */
	private static final int ROLL = 12;
	private static final RandomSource RANDOM = RandomSource.create();

	// ---- the own flight
	private static boolean flying, jumpHeld, sneakHeld;
	private static int air, age, form, side, beep, waits;
	private static double pace;
	private static Vec3 way = new Vec3(0, 1, 0), last = Vec3.ZERO;
	private static Input raw = Input.EMPTY;
	// ---- the own picture
	private static float mix, shown, rolled, zoomed, punch, dusk, reached = -100;
	private static Vec3 lag;

	private record Step(Vec3 at, Vec3 side, float when, int form) {
		float life() {
			return form == Flight.BOLT ? 38 : form == Flight.JETS ? 24 : 9;
		}
	}

	/** The moment in which somebody becomes something faster. */
	private record Burst(Vec3 at, Vec3 way, float when, int form, int color) {
		float life() {
			return form == Flight.BOLT ? 34 : form == Flight.JETS ? 18 : 12;
		}
	}

	/** How a flyer looks on every screen, calculated from what can be seen of them. */
	private static final class Flyer {
		int form = Flight.FREE, seen, rollSide = 1;
		float since, rollSince = -100, yaw, yawO, pitch = -90, pitchO = -90, lean, leanO, flat, flatO, wings, wingsO;
		double pace;
		Vec3 last, way = new Vec3(0, 1, 0);
		final Deque<Step> trail = new ArrayDeque<>();
	}

	private record Look(float yaw, float pitch, float flat, float turn, float wings, int form, float time) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:sky");
	private static final Map<Integer, Flyer> FLYERS = new HashMap<>();
	private static final List<Burst> BURSTS = new ArrayList<>();

	private SkyView() {
	}

	static void clear() {
		flying = false;
		FLYERS.clear();
		BURSTS.clear();
		mix = shown = rolled = zoomed = punch = dusk = 0;
		reached = -100;
		lag = null;
	}

	/** After a crash nothing is left of the flight. */
	static void halt() {
		flying = false;
		mix = 0;
		lag = null;
		LocalPlayer p = Minecraft.getInstance().player;
		if (p != null) {
			FLYERS.remove(p.getId());
			Phase.rustle(p, false);
		}
	}

	public static boolean flying() {
		return flying;
	}

	static boolean any() {
		return flying || mix > 0.001F || dusk > 0.001F || Math.abs(rolled) > 0.02F || zoomed > 0.002F || punch > 0.002F;
	}

	static int form() {
		return flying ? form : Flight.OFF;
	}

	/** Blocks per tick, smoothed for the display. */
	static float shown() {
		return shown;
	}

	/** The host is still building what lies ahead. */
	static boolean loading() {
		return flying && waits > 42;
	}

	static float heat() {
		return flying ? (float) Flight.heat(form, pace) : 0;
	}

	/** When the own form has changed for the last time. */
	static float reached() {
		return reached;
	}

	static int color(Entity e) {
		EventView.Live l = EventView.get("supersonic");
		return l == null || e == null ? 0xFFBFE4FF : l.data().getCompoundOrEmpty("colors").getIntOr(e.getUUID().toString(), 0xFFBFE4FF);
	}

	static boolean accept(String what, CompoundTag tag, float now) {
		if (!what.equals("sky") && !what.equals("sky_roll")) return false;
		Minecraft client = Minecraft.getInstance();
		if (!(client.level.getEntity(tag.getIntOr("entity", -1)) instanceof Player p)) return true;
		if (what.equals("sky_roll")) {
			Flyer f = FLYERS.get(p.getId());
			if (f != null) roll(f, tag.getIntOr("side", 1), now);
			return true;
		}
		int next = tag.getIntOr("form", Flight.OFF);
		if (p == client.player) {
			// The own flight is known here first. Only a no counts.
			if (next == Flight.OFF && flying && age > 20) stop(client.player, 0.5);
			return true;
		}
		if (next == Flight.OFF) {
			FLYERS.remove(p.getId());
			Phase.rustle(p, false);
			return true;
		}
		Flyer f = flyer(p);
		f.seen = 0;
		become(p, f, next, now);
		Phase.rustle(p, true);
		return true;
	}

	private static Flyer flyer(Player p) {
		return FLYERS.computeIfAbsent(p.getId(), id -> {
			Flyer f = new Flyer();
			f.last = p.position();
			f.yaw = f.yawO = p.getYRot();
			f.since = EventView.now();
			return f;
		});
	}

	private static void become(Player p, Flyer f, int next, float now) {
		if (next == f.form) return;
		if (next > f.form) {
			BURSTS.add(new Burst(p.position().add(0, 0.9, 0), f.way, now, next, color(p)));
			// The wings come out in the middle of a turn.
			if (next == Flight.JETS) roll(f, RANDOM.nextBoolean() ? 1 : -1, now);
		}
		f.form = next;
		f.since = now;
	}

	private static void roll(Flyer f, int side, float now) {
		f.rollSide = side;
		f.rollSince = now;
	}

	private static void play(Entity at, SoundEvent sound, float loud, float pitch) {
		at.level().playLocalSound(at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, loud, pitch, false);
	}

	// ------------------------------------------------------------------ keys

	/** In the air the keys steer the flight, so the legs get none of them. */
	static Input walk(Input in) {
		raw = in;
		return flying ? Input.EMPTY : in;
	}

	static void hints(List<EventKeys.Hint> list) {
		var o = Minecraft.getInstance().options;
		if (!flying) {
			list.add(new EventKeys.Hint(o.keyJump, "sky_start"));
			return;
		}
		list.add(new EventKeys.Hint(o.keyUp, "sky_gas"));
		list.add(new EventKeys.Hint(o.keyJump, "sky_up"));
		list.add(new EventKeys.Hint(o.keyDown, "sky_brake"));
		list.add(new EventKeys.Hint(o.keyShift, "sky_drop"));
	}

	// ------------------------------------------------------------------ the flight

	private static void start(LocalPlayer p) {
		Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
		flying = true;
		form = Flight.FREE;
		age = side = waits = 0;
		pace = Math.max(Flight.START, Math.min(2, p.getDeltaMovement().length()));
		way = look.scale(0.25).add(0, 1, 0).normalize();
		last = p.position();
		punch = 0.25F;
		p.stopFallFlying();
		Phase.rustle(p, true);
		FLYERS.remove(p.getId());
		Flyer f = flyer(p);
		f.way = way;
		BURSTS.add(new Burst(p.position().add(0, 0.2, 0), new Vec3(0, 1, 0), EventView.now(), Flight.FREE, color(p)));
		ClientMatch.send("event", "sky", Flight.FREE);
		set(p);
	}

	/** @param keep how much of the speed is left for the fall */
	private static void stop(LocalPlayer p, double keep) {
		flying = false;
		FLYERS.remove(p.getId());
		Phase.rustle(p, false);
		p.setDeltaMovement(way.scale(Math.min(1.4, pace * keep)));
		p.fallDistance = 0;
		ClientMatch.send("event", "sky", Flight.OFF);
	}

	private static void set(LocalPlayer p) {
		p.setDeltaMovement(way.scale(pace));
		p.setOnGround(false);
		p.fallDistance = 0;
	}

	/** After the tick of the player: the movement of the next one. */
	static void move(LocalPlayer p) {
		boolean jump = raw.jump(), pressed = jump && !jumpHeld, sneak = raw.shift() && !sneakHeld;
		jumpHeld = jump;
		sneakHeld = raw.shift();
		boolean can = EventView.active("supersonic") && p.isAlive() && !p.isPassenger() && !p.isSpectator() && !p.getAbilities().flying && !Bodies.tumbles(p.getId());
		if (!flying) {
			air = p.onGround() ? 0 : air + 1;
			if (can && pressed && (air > 1 || p.isInWater())) start(p);
			return;
		}
		if (!can) {
			stop(p, 0.4);
			return;
		}
		age++;
		if (sneak) {
			play(p, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7F, 0.7F);
			stop(p, 0.5);
			return;
		}
		Vec3 at = p.position(), went = at.subtract(last);
		last = at;
		if (age > 2 && pace > 0.1 && went.dot(way) < pace * 0.8 && bump(p, went)) return;
		steer(p, jump);
		int next = Flight.form(form, pace);
		// Slow only because the world is not there yet: that takes the light from nobody.
		if (waits > 0 && form == Flight.BOLT && pace > 0.5) next = form;
		if (next != form) {
			float now = EventView.now();
			if (next > form) {
				reached = now;
				punch = next == Flight.BOLT ? 0.75F : 0.4F;
				EventCamera.shake(next == Flight.BOLT ? 2.2F : 0.9F);
				EventsHud.flash(next == Flight.BOLT ? Style.mix(0xFFFFFFFF, color(p), 0.35F) : 0xFFFFFFFF, next == Flight.BOLT ? 650 : 180);
			}
			form = next;
			become(p, flyer(p), next, now);
			ClientMatch.send("event", "sky", form);
		} else if (age % 20 == 0) ClientMatch.send("event", "sky", form);
		alarm(p);
		set(p);
	}

	/** Quicker and higher until it happens. */
	private static void alarm(LocalPlayer p) {
		float heat = heat();
		if (heat <= 0) {
			beep = 0;
			return;
		}
		EventCamera.shake(heat * 0.6F);
		if (--beep > 0) return;
		beep = Math.round(Mth.lerp(heat, 9, 2));
		play(p, SoundEvents.NOTE_BLOCK_BIT.value(), 0.35F + 0.3F * heat, 0.8F + 1.1F * heat);
	}

	private static boolean loaded(LocalPlayer p, double ticks) {
		Vec3 there = p.position().add(way.scale(pace * ticks));
		return p.level().getChunkSource().hasChunk(Mth.floor(there.x) >> 4, Mth.floor(there.z) >> 4);
	}

	private static void steer(LocalPlayer p, boolean up) {
		Vec3 look = p.getLookAngle(), right = Vec3.directionFromRotation(0, p.getYRot() + 90), goal = look;
		boolean ahead = raw.forward();
		if (up) goal = ahead ? look.add(0, 1.3, 0) : look.scale(0.12).add(0, 1, 0);
		if (age < LIFT) goal = goal.scale(0.3).add(0, 1, 0);
		int turn = (raw.right() ? 1 : 0) - (raw.left() ? 1 : 0);
		if (turn != 0) goal = goal.normalize().add(right.scale(turn * 0.45));
		float now = EventView.now();
		Flyer f = flyer(p);
		if (turn != 0 && turn != side && now - f.rollSince > ROLL + 4) {
			roll(f, turn, now);
			play(p, SoundEvents.TRIDENT_RIPTIDE_1.value(), 0.35F, 1.7F);
			ClientMatch.send("event", "sky_roll", turn);
		}
		side = turn;
		// There is nothing up there any more.
		double roof = p.level().getMaxY() + 330 - p.getY();
		if (roof < 60 && goal.y > 0) goal = new Vec3(goal.x, goal.y * Math.max(0, roof / 60), goal.z).add(look.multiply(0.3, 0, 0.3));
		goal = goal.lengthSqr() < 1e-4 ? way : goal.normalize();
		double angle = Math.acos(Math.clamp(way.dot(goal), -1, 1));
		if (angle > 0.001) {
			double step = Math.min(angle * 0.28, Math.toRadians(Flight.turn(pace)));
			Vec3 across = goal.subtract(way.scale(goal.dot(way)));
			// Straight back has no side of its own.
			across = across.lengthSqr() < 1e-6 ? right : across.normalize();
			way = way.scale(Math.cos(step)).add(across.scale(Math.sin(step))).normalize();
		}
		pace = Flight.next(pace, ahead || up || age < LIFT, raw.backward(), way.y);
		if (p.isInWater() || p.isInLava()) pace *= 0.93;
		// Faster than the world can load: slower for a moment, but whoever is light stays light.
		boolean near = pace > 0.5 && !loaded(p, 3), far = pace > 1 && !loaded(p, 9);
		if (near) pace *= 0.8;
		else if (far) pace = Math.min(pace, Math.max(Flight.LIGHT * 0.66, pace * 0.95));
		else if (waits > 0 && form == Flight.BOLT && (ahead || up)) pace = Math.min(Flight.FASTEST, pace + 0.09);
		waits = near || far ? 50 : Math.max(0, waits - 1);
	}

	/** @return true if that was the end of the flight */
	private static boolean bump(LocalPlayer p, Vec3 went) {
		Vec3 middle = p.position().add(0, 0.9, 0);
		BlockHitResult hit = p.level().clip(new ClipContext(middle.subtract(way.scale(0.5)), middle.add(way.scale(pace + 1.4)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
		Vec3 lost = way.scale(pace).subtract(went), wall;
		if (hit.getType() != HitResult.Type.MISS) wall = hit.getDirection().getUnitVec3();
		// Only the edge of the body has touched it: the wall is where the movement is missing.
		else if (Math.abs(lost.y) >= Math.max(Math.abs(lost.x), Math.abs(lost.z))) wall = new Vec3(0, lost.y > 0 ? -1 : 1, 0);
		else wall = Math.abs(lost.x) > Math.abs(lost.z) ? new Vec3(lost.x > 0 ? -1 : 1, 0, 0) : new Vec3(0, 0, lost.z > 0 ? -1 : 1);
		double into = -way.dot(wall);
		boolean floor = wall.y > 0.5;
		if (pace < Flight.SOFT) {
			if (floor && age > LIFT) {
				play(p, SoundEvents.PLAYER_SMALL_FALL, 0.8F, 0.9F);
				stop(p, 0.4);
				return true;
			}
			way = way.add(wall.scale(Math.max(0, into) + 0.05)).normalize();
			pace = Math.max(0.2, pace * 0.85);
			return false;
		}
		if (into < Flight.GRAZE) {
			way = way.add(wall.scale(Math.max(0, into) + 0.08)).normalize();
			pace *= 0.985;
			EventCamera.shake(0.7F);
			play(p, SoundEvents.GRINDSTONE_USE, 0.5F, 1.5F);
			for (int i = 0; i < 24; i++) p.level().addParticle(i % 3 == 0 ? ParticleTypes.LAVA : ParticleTypes.ELECTRIC_SPARK, middle.x - wall.x * 0.5, middle.y - wall.y * 0.8, middle.z - wall.z * 0.5, -way.x * 2 + RANDOM.nextGaussian() * 0.5, 0.3 + RANDOM.nextDouble() * 0.5, -way.z * 2 + RANDOM.nextGaussian() * 0.5);
			return false;
		}
		ClientMatch.send("event", String.format(Locale.ROOT, "sky_crash:%.3f,%.3f,%.3f", way.x, way.y, way.z), (int) (pace * 100));
		halt();
		p.setDeltaMovement(Vec3.ZERO);
		return true;
	}

	// ------------------------------------------------------------------ every tick

	static void tick(ClientLevel level, float now) {
		BURSTS.removeIf(b -> now > b.when + b.life() || now < b.when - 5);
		LocalPlayer own = Minecraft.getInstance().player;
		if (own == null) return;
		if (flying && !EventView.active("supersonic")) stop(own, 0.4);
		FLYERS.entrySet().removeIf(e -> {
			boolean mine = own.getId() == e.getKey();
			if (!(level.getEntity(e.getKey()) instanceof Player p) || !p.isAlive() || !(mine ? flying : ++e.getValue().seen < 60)) return true;
			one(level, p, e.getValue(), mine, now);
			return false;
		});
	}

	private static void one(ClientLevel level, Player p, Flyer f, boolean mine, float now) {
		Vec3 went = p.position().subtract(f.last);
		f.last = p.position();
		f.pace = mine ? pace : went.length() > 24 ? f.pace : Mth.lerp(0.5, f.pace, went.length());
		if (mine) f.way = way;
		else if (went.length() > 0.1) {
			Vec3 mixed = f.way.lerp(went.normalize(), 0.6);
			f.way = mixed.lengthSqr() < 0.01 ? went.normalize() : mixed.normalize();
		}
		f.yawO = f.yaw;
		f.pitchO = f.pitch;
		f.leanO = f.lean;
		f.flatO = f.flat;
		f.wingsO = f.wings;
		// Straight up has no direction of its own, so the body goes on looking where it did.
		float wish = f.way.horizontalDistance() > 0.15 && f.pace > 0.15 ? (float) Math.toDegrees(Math.atan2(-f.way.x, f.way.z)) : p.getYRot(), turn = Mth.wrapDegrees(wish - f.yaw);
		f.yaw += turn * 0.6F;
		f.pitch += ((float) -Math.toDegrees(Math.asin(Math.clamp(f.way.y, -1, 1))) - f.pitch) * 0.6F;
		f.lean += (Math.clamp(turn * 7 * (float) f.way.horizontalDistance(), -65, 65) - f.lean) * 0.25F;
		f.flat += (Style.easeInOut((float) (f.pace - 0.15) / 0.7F) - f.flat) * 0.3F;
		f.wings = Mth.approach(f.wings, f.form >= Flight.JETS ? 1 : 0, 0.11F);
		f.trail.addFirst(new Step(p.position().add(0, 0.9, 0), across(f.way), now, f.form));
		while (f.trail.size() > 40) f.trail.removeLast();
		f.trail.removeIf(s -> now > s.when + s.life());
		int id = p.getId();
		var wind = HardwareView.loop(p, "wind", (float) Math.min(1, 0.12 + f.pace * 0.2), () -> FLYERS.containsKey(id));
		if (wind != null) wind.tone = 0.7F + (float) Math.min(1.1, f.pace * 0.17);
		if (f.form >= Flight.JETS) {
			var jet = HardwareView.loop(p, "hero.jet", (float) Math.min(1, 0.35 + f.pace * 0.1), () -> FLYERS.containsKey(id) && FLYERS.get(id).form >= Flight.JETS);
			if (jet != null) jet.tone = 0.8F + (float) Math.min(1.1, f.pace * 0.17);
		}
		if (f.pace > 1.3) wake(level, p, f);
	}

	/** Low over the ground the pressed air tears up dust, and over water two walls of spray. */
	private static void wake(ClientLevel level, Player p, Flyer f) {
		var hit = level.clip(new ClipContext(p.position().add(0, 0.5, 0), p.position().add(0, -5.5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
		if (hit.getType() == HitResult.Type.MISS) return;
		Vec3 at = hit.getLocation(), out = across(f.way);
		var block = level.getBlockState(hit.getBlockPos());
		boolean wet = !block.getFluidState().isEmpty();
		for (int i = 0; i < Math.min(40, f.pace * 9); i++) {
			int s = i % 2 == 0 ? 1 : -1;
			Vec3 from = at.subtract(f.way.multiply(1, 0, 1).scale(RANDOM.nextDouble() * f.pace)).add(out.scale(s * (0.3 + RANDOM.nextDouble() * 0.6)));
			double push = 0.25 + RANDOM.nextDouble() * 0.35;
			level.addAlwaysVisibleParticle(wet ? i % 3 == 0 ? ParticleTypes.CLOUD : ParticleTypes.SPLASH : i % 4 == 0 ? ParticleTypes.CLOUD : new BlockParticleOption(ParticleTypes.BLOCK, block), true,
					from.x, from.y + 0.15, from.z, out.x * s * push, 0.2 + RANDOM.nextDouble() * 0.35, out.z * s * push);
		}
	}

	/** To the right of the way, level with the ground. */
	private static Vec3 across(Vec3 way) {
		Vec3 out = new Vec3(-way.z, 0, way.x);
		return out.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : out.normalize();
	}

	// ------------------------------------------------------------------ the body

	private static float turned(Flyer f, float now) {
		float t = (now - f.rollSince) / ROLL;
		return t < 0 || t > 1 ? 0 : f.rollSide * 360 * Style.easeInOut(t);
	}

	private static Look look(Flyer f, float partial, float now, float time) {
		return new Look(Mth.rotLerp(partial, f.yawO, f.yaw), Mth.lerp(partial, f.pitchO, f.pitch), Mth.lerp(partial, f.flatO, f.flat), Mth.lerp(partial, f.leanO, f.lean) + turned(f, now), Mth.lerp(partial, f.wingsO, f.wings), f.form, time);
	}

	/** Nothing is left of the body but light. */
	public static boolean hides(Entity entity) {
		Flyer f = FLYERS.get(entity.getId());
		return f != null && f.form == Flight.BOLT && EventView.now() - f.since > 2;
	}

	public static void extract(Entity entity, EntityRenderState state) {
		if (!(entity instanceof Player p) || !(state instanceof AvatarRenderState body)) return;
		Flyer f = FLYERS.get(p.getId());
		if (f == null) {
			state.setData(LOOK, null);
			return;
		}
		float partial = Math.clamp(state.ageInTicks - p.tickCount, 0, 1);
		Look l = look(f, partial, EventView.now(), p.tickCount + partial);
		state.setData(LOOK, l);
		float head = Mth.wrapDegrees(body.bodyRot + body.yRot - l.yaw);
		body.bodyRot = l.yaw;
		// The face looks ahead, whatever the body does.
		body.yRot = Math.clamp(head, -70, 70) * (1 - l.flat);
		body.xRot = Mth.lerp(l.flat, body.xRot, -62);
		body.walkAnimationSpeed = 0;
		body.isCrouching = false;
		body.isFallFlying = false;
		body.swimAmount = 0;
	}

	/** Lies down on the air, head first, and turns around the way it flies. */
	static void pose(LivingEntityRenderState state, PoseStack pose) {
		Look l = state.getData(LOOK);
		if (l == null) return;
		pose.translate(0, 0.9F, 0);
		pose.rotate(Axis.XP.rotationDegrees(-(90 + l.pitch) * l.flat));
		pose.rotate(Axis.YP.rotationDegrees(-l.turn));
		pose.translate(0, -0.9F, 0);
	}

	public static void model(Model<?> model, Object state) {
		if (!(state instanceof AvatarRenderState body) || !(model instanceof PlayerModel m)) return;
		Look l = body.getData(LOOK);
		if (l == null) return;
		boolean calm = EventView.calm();
		float wave = calm ? 0 : Mth.sin(l.time * 0.16F), flutter = calm ? 0 : Mth.sin(l.time * 1.5F) * 0.05F * l.flat, w = Style.easeInOut(l.wings), f = l.flat;
		// Hovering: arms a little out, one knee up. Free: one fist ahead. With wings: both arms swept back.
		float rx = Mth.lerp(w, Mth.lerp(f, 0.1F, -3.05F), 0.25F), rz = Mth.lerp(w, Mth.lerp(f, 0.35F + wave * 0.08F, 0.12F), 0.42F);
		float lx = Mth.lerp(f, 0.1F, 0.2F), lz = -Mth.lerp(w, Mth.lerp(f, 0.35F + wave * 0.08F, 0.14F), 0.42F);
		m.rightArm.setRotation(rx + flutter, 0, rz + flutter);
		m.leftArm.setRotation(lx - flutter, 0, lz + flutter);
		m.rightLeg.setRotation(Mth.lerp(f, 0.55F + wave * 0.08F, 0.08F) + flutter, 0, 0.05F);
		m.leftLeg.setRotation(Mth.lerp(f, 0.1F - wave * 0.06F, 0.16F) - flutter, 0, -0.05F);
	}

	// ------------------------------------------------------------------ the picture

	/** From the pixels of the body to the world around the camera: x to the side, y towards the head, z out of the back. */
	private static Matrix4f frame(Vec3 feet, Vec3 camera, Look l) {
		return new Matrix4f().translate((float) (feet.x - camera.x), (float) (feet.y - camera.y), (float) (feet.z - camera.z))
				.rotateY((float) Math.toRadians(180 - l.yaw)).translate(0, 0.9F, 0).rotateX((float) Math.toRadians(-(90 + l.pitch) * l.flat))
				.rotateY((float) Math.toRadians(-l.turn)).translate(0, -0.9F, 0).scale(0.9375F / 16);
	}

	private static Vec3 spot(Matrix4f frame, Vec3 camera, float x, float y, float z) {
		Vector3f v = frame.transformPosition(new Vector3f(x, y, z));
		return new Vec3(v.x + camera.x, v.y + camera.y, v.z + camera.z);
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		if (dusk > 0.01F) night(pose, out, camera, color(Minecraft.getInstance().player));
		for (Burst b : BURSTS) burst(pose, out, camera, b, now);
		if (FLYERS.isEmpty()) return;
		Minecraft client = Minecraft.getInstance();
		boolean inside = client.options.getCameraType().isFirstPerson() && mix < 0.3F;
		FLYERS.forEach((id, f) -> {
			if (!(client.level.getEntity(id) instanceof Player p)) return;
			boolean mine = p == client.player;
			Vec3 feet = p.getPosition(partial), middle = feet.add(0, 0.9, 0);
			int color = color(p);
			Look l = look(f, partial, now, p.tickCount + partial);
			Matrix4f frame = frame(feet, camera, l);
			List<Step> trail = List.copyOf(f.trail);
			World3D.tints(pose, out, camera, 20, to -> trail(to, camera, trail, middle, color, now, false));
			World3D.lights(pose, out, camera, to -> trail(to, camera, trail, middle, color, now, true));
			if (f.form == Flight.BOLT) bolt(pose, out, camera, middle, f, color, now, mine && inside);
			else if (!(mine && inside)) {
				if (l.wings > 0.01F) {
					int light = LightCoordsUtil.getLightCoords(client.level, BlockPos.containing(middle));
					pose.pushPose();
					pose.mulPose(frame);
					out.submitCustomGeometry(pose, World3D.solid(), (q, to) -> wings(q, to, l.wings, color, light));
					pose.popPose();
					flames(pose, out, camera, frame, f, l.wings, color, now);
				} else aura(pose, out, camera, middle, f, color, now);
			}
			if (mine) {
				if (shown > 1.6F) lines(pose, out, camera, now, color);
			} else {
				double far = middle.distanceTo(camera);
				if (far > 6) World3D.label(pose, out, camera, middle.add(0, 1 + far * 0.03, 0), p.getDisplayName(), (float) Math.max(0.025, far * 0.0016), color);
			}
		});
	}

	// ---- jet wings

	private static void wings(PoseStack.Pose p, VertexConsumer to, float open, int color, int light) {
		int metal = 0xB9C2CE, dark = 0x4A515C, deep = 0x262A31;
		float u = Style.easeBack(open);
		box(p, to, -3, 13.5F, 2, 3, 23, 4.6F, dark, light);
		box(p, to, -1, 14.5F, 4.6F, 1, 22, 5.2F, color, LightCoordsUtil.FULL_BRIGHT);
		for (int s = -1; s <= 1; s += 2) {
			// Engine: out of the pack to the side, with a dark mouth in front and a glowing one behind.
			float x = s * (2 + 4.2F * u), z = 4.6F;
			box(p, to, Math.min(s * 2, x), 17, 3.4F, Math.max(s * 2, x), 20, 4.6F, dark, light);
			box(p, to, x - 2, 12.5F, z - 2, x + 2, 22, z + 2, metal, light);
			box(p, to, x - 2.3F, 20.2F, z - 2.3F, x + 2.3F, 21.6F, z + 2.3F, color, LightCoordsUtil.FULL_BRIGHT);
			box(p, to, x - 1.5F, 22, z - 1.5F, x + 1.5F, 22.4F, z + 1.5F, deep, light);
			box(p, to, x - 1.6F, 10.8F, z - 1.6F, x + 1.6F, 12.5F, z + 1.6F, dark, light);
			box(p, to, x - 1.2F, 10.6F, z - 1.2F, x + 1.2F, 10.9F, z + 1.2F, 0xFFFFFF, LightCoordsUtil.FULL_BRIGHT);
			// Wing: swept back, thinner towards the tip, pushed out piece by piece.
			int pieces = 7;
			for (int i = 0; i < pieces; i++) {
				float own = Math.clamp(open * 1.8F - i * 0.13F, 0, 1);
				if (own <= 0) continue;
				float wide = 2.5F * own, a = x + s * (1.8F + i * 2.5F * Math.min(1, u)), b = a + s * wide, front = 20 - i * 1.35F, back = 14 - i * 0.75F;
				float left = Math.min(a, b), right = Math.max(a, b);
				box(p, to, left, back, z - 0.35F, right, front, z + 0.35F, i % 2 == 0 ? metal : 0xA7B1BE, light);
				box(p, to, left, front, z - 0.45F, right, front + 0.7F, z + 0.45F, color, LightCoordsUtil.FULL_BRIGHT);
				box(p, to, left, back - 0.9F, z - 0.25F, right, back, z + 0.25F, dark, light);
				if (i == pieces - 1) box(p, to, s > 0 ? right - 0.5F : left, back - 2.4F, z - 0.6F, s > 0 ? right : left + 0.5F, front + 0.8F, z + 2.8F, color, LightCoordsUtil.FULL_BRIGHT);
			}
		}
	}

	private static void box(PoseStack.Pose p, VertexConsumer to, float x0, float y0, float z0, float x1, float y1, float z1, int color, int light) {
		side(p, to, light, color, 0, -1, 0, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
		side(p, to, light, color, 0, 1, 0, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0);
		side(p, to, light, color, 0, 0, -1, x0, y1, z0, x1, y1, z0, x1, y0, z0, x0, y0, z0);
		side(p, to, light, color, 0, 0, 1, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
		side(p, to, light, color, -1, 0, 0, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
		side(p, to, light, color, 1, 0, 0, x1, y1, z0, x1, y1, z1, x1, y0, z1, x1, y0, z0);
	}

	/** One face, seen from outside. */
	private static void side(PoseStack.Pose p, VertexConsumer to, int light, int color, float nx, float ny, float nz, float... c) {
		for (int i = 0; i < 12; i += 3) to.addVertex(p, c[i], c[i + 1], c[i + 2]).setColor(0xFF000000 | color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
	}

	/** Fire out of both engines: white inside, coloured outside, with the bright knots that real ones have. */
	private static void flames(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Matrix4f frame, Flyer f, float open, int color, float now) {
		float u = Style.easeBack(open), heat = (float) Flight.heat(f.form, f.pace);
		for (int s = -1; s <= 1; s += 2) {
			float x = s * (2 + 4.2F * u);
			Vec3 from = spot(frame, camera, x, 10.8F, 4.6F), back = spot(frame, camera, x, -5.2F, 4.6F).subtract(from);
			double far = (1.1 + f.pace * 0.75) * open * (1 + 0.1 * Math.sin(now * 5.3 + s));
			World3D.tints(pose, out, camera, 21, to -> {
				World3D.ray(to, camera, from, from.add(back.scale(far * 1.5)), 0.32 + heat * 0.2, Style.alpha(color, 0.7F), Style.alpha(color, 0));
				World3D.ray(to, camera, from, from.add(back.scale(far)), 0.2, color, Style.alpha(color, 0));
			});
			World3D.lights(pose, out, camera, to -> {
				World3D.ray(to, camera, from, from.add(back.scale(far * 0.6)), 0.11, 0xFFFFFFFF, 0x00FFFFFF);
			});
			World3D.flare(pose, out, camera, from, 0.42F * open + heat * 0.4F, Style.alpha(0xFFFFFFFF, 0.8F * open), Style.alpha(color, 0));
			for (int k = 1; k <= 4; k++) World3D.flare(pose, out, camera, from.add(back.scale(far * k * 0.17)), 0.17F * open * (1.2F - k * 0.15F), Style.alpha(0xFFFFFFFF, 0.75F - k * 0.12F), Style.alpha(color, 0));
		}
		if (heat <= 0) return;
		// Shortly before the flash the air in front begins to glow, and sparks run over the body.
		Vec3 middle = spot(frame, camera, 0, 15.4F, 0);
		World3D.flare(pose, out, camera, middle.add(f.way.scale(0.9)), 0.8F + heat * 1.8F, Style.alpha(0xFFFFFFFF, heat * 0.5F), Style.alpha(color, 0));
		for (boolean core : new boolean[]{false, true}) layer(pose, out, camera, core, to -> sparks(to, camera, middle, f.way, 3 + (int) (heat * 8), 0.6 + heat * 0.5, color, now, heat, core));
	}

	private static void layer(PoseStack pose, SubmitNodeCollector out, Vec3 camera, boolean core, Consumer<World3D.Lights> draw) {
		if (core) World3D.lights(pose, out, camera, draw);
		else World3D.tints(pose, out, camera, 21, draw);
	}

	/** Round spot that faces the camera, for layers that take in many of them. */
	private static void disc(World3D.Lights to, Vec3 at, Vec3 right, Vec3 up, double radius, int inner, int outer) {
		int parts = 28;
		for (int i = 0; i < parts; i++) {
			double a = Math.PI * 2 * i / parts, b = Math.PI * 2 * (i + 1) / parts;
			to.quad(at, at, at.add(right.scale(Math.cos(b) * radius)).add(up.scale(Math.sin(b) * radius)), at.add(right.scale(Math.cos(a) * radius)).add(up.scale(Math.sin(a) * radius)), inner, outer);
		}
	}

	private static Vec3 screen(float x, float y) {
		Vector3f v = new Vector3f(x, y, 0).rotate(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
		return new Vec3(v.x, v.y, v.z);
	}

	/** The world around a flash of light sinks into the night: the further away, the darker. */
	private static void night(PoseStack pose, SubmitNodeCollector out, Vec3 camera, int color) {
		int dark = Style.alpha(Style.mix(0xFF05070F, color, 0.16F), 0.19F * dusk);
		World3D.tints(pose, out, camera, 10, to -> {
			for (int shell = 0; shell < 5; shell++) {
				double wide = 14 * Math.pow(1.6, shell);
				int rows = 8, parts = 16;
				for (int row = 0; row < rows; row++) for (int i = 0; i < parts; i++)
					to.quad(ball(camera, i, row, wide), ball(camera, i + 1, row, wide), ball(camera, i + 1, row + 1, wide), ball(camera, i, row + 1, wide), dark, dark);
			}
		});
	}

	private static Vec3 ball(Vec3 middle, int part, int row, double wide) {
		double turn = Math.PI * 2 * part / 16, lift = Math.PI * row / 8 - Math.PI / 2;
		return middle.add(Math.cos(turn) * Math.cos(lift) * wide, Math.sin(lift) * wide, Math.sin(turn) * Math.cos(lift) * wide);
	}

	/** Lightning around the flyer, a new picture every two ticks. */
	private static void sparks(World3D.Lights to, Vec3 camera, Vec3 middle, Vec3 way, int count, double wide, int color, float now, float alpha, boolean core) {
		Vec3 u = across(way), v = u.cross(way).normalize();
		for (int i = 0; i < count; i++) {
			RandomSource r = RandomSource.create((long) (now / 2) * 31 + i * 977L);
			double a = r.nextDouble() * Math.PI * 2;
			Vec3 from = middle.add(u.scale(Math.cos(a) * wide * 0.5)).add(v.scale(Math.sin(a) * wide * 0.5)).add(way.scale(r.nextDouble() - 0.3));
			for (int k = 0; k < 5; k++) {
				Vec3 next = from.add(u.scale(Math.cos(a) * wide * 0.25)).add(v.scale(Math.sin(a) * wide * 0.25)).subtract(way.scale(0.35 + wide * 0.2)).add(r.nextGaussian() * 0.2 * wide, r.nextGaussian() * 0.2 * wide, r.nextGaussian() * 0.2 * wide);
				int c = Style.alpha(core ? 0xFFFFFFFF : color, alpha);
				World3D.ray(to, camera, from, next, core ? 0.03 : 0.1, c, c);
				from = next;
			}
		}
	}

	/** Bare hands: a soft shine in the own colour, so that everybody can be told apart from the first moment on. */
	private static void aura(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 middle, Flyer f, int color, float now) {
		float beat = 1 + 0.12F * Mth.sin(now * 0.4F);
		Vec3 at = middle.subtract(f.way.scale(0.5 * Math.min(1, f.pace)));
		World3D.tints(pose, out, camera, 20, to -> disc(to, at, screen(1, 0), screen(0, 1), 1.3 * beat, Style.alpha(color, 0.5F), Style.alpha(color, 0)));
	}

	// ---- trails

	/** @param core the white inside, which is light; the coloured outside covers the sky behind it */
	private static void trail(World3D.Lights to, Vec3 camera, List<Step> steps, Vec3 middle, int color, float now, boolean core) {
		Vec3 before = middle;
		float when = now;
		for (int i = 0; i < steps.size(); i++) {
			Step s = steps.get(i);
			Vec3 at = s.at;
			if (at.distanceToSqr(before) > 1e-4 && at.distanceTo(before) < 24) {
				float a = Math.max(0, 1 - (now - when) / s.life()), b = Math.max(0, 1 - (now - s.when) / s.life());
				switch (s.form) {
					case Flight.BOLT -> beam(to, camera, before, at, a, b, i, color, now, core);
					case Flight.JETS -> {
						for (int k = -1; k <= 1; k += 2) {
							Vec3 engine = s.side.scale(k * 0.4), tip = s.side.scale(k * 1.45);
							if (core) World3D.ray(to, camera, before.add(engine), at.add(engine), 0.05, Style.alpha(0xFFFFFFFF, 0.8F * a * a), Style.alpha(0xFFFFFFFF, 0.8F * b * b));
							else {
								World3D.ray(to, camera, before.add(engine), at.add(engine), 0.2, Style.alpha(color, 0.9F * a), Style.alpha(color, 0.9F * b));
								World3D.ray(to, camera, before.add(tip), at.add(tip), 0.06, Style.alpha(color, 0.8F * a), Style.alpha(color, 0.8F * b));
							}
						}
					}
					default -> {
						if (!core) World3D.ray(to, camera, before, at, 0.32, Style.alpha(color, 0.6F * a), Style.alpha(color, 0.6F * b));
					}
				}
			}
			before = at;
			when = s.when;
		}
	}

	/** The way of the light: a white core in a coloured stream, and two threads that wind around it. */
	private static void beam(World3D.Lights to, Vec3 camera, Vec3 from, Vec3 end, float a, float b, int index, int color, float now, boolean core) {
		float a2 = a * a, b2 = b * b;
		if (core) {
			World3D.ray(to, camera, from, end, 0.5, Style.alpha(color, 0.45F * a), Style.alpha(color, 0.45F * b));
			World3D.ray(to, camera, from, end, 0.17, Style.alpha(0xFFFFFFFF, a2), Style.alpha(0xFFFFFFFF, b2));
		} else {
			World3D.ray(to, camera, from, end, 1.1, Style.alpha(color, 0.6F * a2), Style.alpha(color, 0.6F * b2));
			World3D.ray(to, camera, from, end, 0.5, Style.alpha(color, a), Style.alpha(color, b));
		}
		Vec3 way = end.subtract(from).normalize(), u = across(way), v = u.cross(way).normalize();
		int turns = 6;
		int s = core ? 0 : 1;
		for (int k = 0; k < turns; k++) {
			double p = k / (double) turns, q = (k + 1) / (double) turns, w1 = (index + p) * 2.1 - now * 0.5 + s * Math.PI, w2 = (index + q) * 2.1 - now * 0.5 + s * Math.PI;
			float fade = Mth.lerp((float) p, a, b);
			double r = 0.75 + (1 - fade) * 1.3;
			World3D.ray(to, camera, from.lerp(end, p).add(u.scale(Math.cos(w1) * r)).add(v.scale(Math.sin(w1) * r)), from.lerp(end, q).add(u.scale(Math.cos(w2) * r)).add(v.scale(Math.sin(w2) * r)), 0.07,
					Style.alpha(s == 0 ? 0xFFFFFFFF : color, fade * 0.8F), Style.alpha(s == 0 ? 0xFFFFFFFF : color, fade * 0.8F));
		}
	}

	// ---- the flash of light

	private static void bolt(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, Flyer f, int color, float now, boolean inside) {
		if (inside) return;
		float grow = Style.easeBack(Math.min(1, (now - f.since) / 8)), beat = 1 + 0.1F * Mth.sin(now * 1.9F) + 0.06F * Mth.sin(now * 4.7F);
		// From far away it has to be seen as well, like a star.
		float size = (float) Math.max(1, at.distanceTo(camera) * 0.045) * grow * beat;
		Vec3 right = screen(1, 0), up = screen(0, 1);
		for (boolean core : new boolean[]{false, true}) layer(pose, out, camera, core, to -> {
			if (core) {
				disc(to, at, right, up, 2.2 * size, Style.alpha(color, 0.5F), Style.alpha(color, 0));
				disc(to, at, right, up, 0.75 * size, 0xFFFFFFFF, Style.alpha(color, 0));
			} else {
				disc(to, at, right, up, 2.8 * size, Style.alpha(color, 0.6F), Style.alpha(color, 0));
				disc(to, at, right, up, 1.2 * size, color, Style.alpha(color, 0));
			}
			// Four long rays like in a lens, and shorter ones that turn slowly between them.
			for (int i = 0; i < 4; i++) {
				Vec3 ray = (i < 2 ? up : right).scale((i % 2 == 0 ? 1 : -1) * size * (i < 2 ? 7.5 : 5.5));
				if (core) World3D.ray(to, camera, at, at.add(ray.scale(0.8)), 0.08 * size, 0xFFFFFFFF, 0x00FFFFFF);
				else World3D.ray(to, camera, at, at.add(ray), 0.26 * size, color, Style.alpha(color, 0));
			}
			if (!core) for (int i = 0; i < 8; i++) {
				double a = Math.PI * 2 * i / 8 + now * 0.07, far = size * (1.5 + Math.abs(Math.sin(now * 0.6 + i * 2.7)) * 1.4);
				World3D.ray(to, camera, at, at.add(right.scale(Math.cos(a) * far)).add(up.scale(Math.sin(a) * far)), 0.12 * size, color, Style.alpha(color, 0));
			}
			sparks(to, camera, at, f.way, 7, 1.3, color, now, 1, core);
		});
	}

	/** Rings of pressed air across the way, a flash, and rays in all directions. */
	private static void burst(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Burst b, float now) {
		float age = now - b.when, t = age / b.life();
		if (t < 0 || t > 1) return;
		boolean light = b.form == Flight.BOLT;
		float fade = 1 - t, grow = Style.easeOut(t), big = light ? 1 : b.form == Flight.JETS ? 0.38F : 0.18F;
		Vec3 u = across(b.way), v = u.cross(b.way).normalize();
		World3D.tints(pose, out, camera, 21, to -> {
			int rings = light ? 5 : 2;
			for (int ring = 0; ring < rings; ring++) {
				double wide = (1 + grow * 26 * big) * (1 - ring * 0.17), thick = 0.4 + 2.6 * big;
				Vec3 middle = b.at.subtract(b.way.scale(ring * 2.2 * big - grow * 2 * big));
				int c = Style.alpha(ring % 2 == 0 ? b.color : 0xFFFFFFFF, fade * fade * 0.85F);
				for (int i = 0; i < 40; i++) {
					double p = Math.PI * 2 * i / 40, q = Math.PI * 2 * (i + 1) / 40;
					Vec3 one = u.scale(Math.cos(p)).add(v.scale(Math.sin(p))), two = u.scale(Math.cos(q)).add(v.scale(Math.sin(q)));
					Vec3 back = middle.subtract(b.way.scale(thick * 0.5));
					to.quad(middle.add(one.scale(wide)), middle.add(two.scale(wide)), back.add(two.scale(Math.max(0, wide - thick))), back.add(one.scale(Math.max(0, wide - thick))), c, Style.alpha(c, 0));
				}
			}
			if (b.form == Flight.FREE) return;
			RandomSource r = RandomSource.create((long) (b.when * 100));
			for (int i = 0; i < (light ? 46 : 16); i++) {
				Vec3 dir = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
				double far = grow * (8 + r.nextDouble() * 26) * big;
				World3D.ray(to, camera, b.at.add(dir.scale(far * 0.55)), b.at.add(dir.scale(far)), 0.05 + 0.16 * big, Style.alpha(b.color, 0), Style.alpha(i % 3 == 0 ? 0xFFFFFFFF : b.color, fade));
			}
		});
		float blink = Math.max(0, 1 - age / (light ? 11 : 6));
		World3D.flare(pose, out, camera, b.at, (light ? 12 : 2.2F) * blink, Style.alpha(0xFFFFFFFF, (light ? 0.85F : 0.6F) * blink), Style.alpha(b.color, 0));
	}

	/** Lines that shoot past, more and longer the faster it gets. */
	private static void lines(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, int color) {
		if (EventView.calm()) return;
		Vec3 dir = way, u = across(dir), v = u.cross(dir).normalize();
		int count = (int) Math.min(90, (shown - 1.4F) * 20);
		float alpha = Math.min(0.75F, (shown - 1.5F) * 0.3F);
		World3D.tints(pose, out, camera, 19, to -> {
			for (int i = 0; i < count; i++) {
				double angle = i * 2.399963, r = 4.5 + i * 7 % 13 * 0.7, pass = Mth.frac(now * (0.05 + shown * 0.022) + i * 0.618);
				Vec3 at = camera.add(u.scale(Math.cos(angle) * r)).add(v.scale(Math.sin(angle) * r)).add(dir.scale(34 - pass * 46));
				float soft = alpha * (float) Math.min(1, Math.min(pass, 1 - pass) * 6);
				int c = i % 3 == 0 || form != Flight.BOLT && i % 3 == 1 ? 0xFFFFFFFF : color;
				World3D.ray(to, camera, at, at.add(dir.scale(1.5 + shown * 1.6)), 0.035, Style.alpha(c, soft), Style.alpha(c, 0));
			}
		});
	}

	static void pictures(List<Identifier> list) {
		if (!flying || EventView.calm()) return;
		int tear = Math.min(9, Math.round((shown - 1.9F) * 1.7F));
		if (tear > 0) list.add(Lockout.id("warp_" + tear));
	}

	// ------------------------------------------------------------------ camera

	static void frame(float seconds) {
		boolean calm = EventView.calm();
		LocalPlayer p = Minecraft.getInstance().player;
		Flyer f = flying && p != null ? FLYERS.get(p.getId()) : null;
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		float lean = f == null || calm ? 0 : Mth.lerp(partial, f.leanO, f.lean) * 0.2F, wide = f == null ? 0 : (float) Math.max(0, pace - 0.8) * (calm ? 0.015F : 0.062F);
		rolled += (lean - rolled) * (1 - (float) Math.exp(-seconds * 7));
		zoomed += (wide - zoomed) * (1 - (float) Math.exp(-seconds * 4));
		punch *= (float) Math.exp(-seconds * 2.6);
		dusk = Mth.approach(dusk, form() == Flight.BOLT ? 1 : 0, seconds * 1.8F);
		shown += ((flying ? (float) pace : 0) - shown) * (1 - (float) Math.exp(-seconds * 8));
		mix = calm ? flying ? 1 : 0 : Mth.approach(mix, flying ? 1 : 0, seconds * 2.6F);
	}

	static float roll() {
		return Math.abs(rolled) < 0.02F ? 0 : rolled;
	}

	static float zoom() {
		return 1 + zoomed + (EventView.calm() ? 0 : punch * 0.35F);
	}

	/** Behind the flyer and a bit to the left, so that neither the body nor its light covers the way ahead. */
	static CameraRig.Shot shot(LocalPlayer p, float seconds, float partial) {
		Minecraft client = Minecraft.getInstance();
		if (mix < 0.01F || !ClientOptions.get().cameraEvents || !client.options.getCameraType().isFirstPerson()) {
			lag = null;
			return null;
		}
		Vec3 eye = p.getEyePosition(partial), look = p.getViewVector(partial), body = p.getPosition(partial).add(0, 0.9, 0), right = Vec3.directionFromRotation(0, p.getViewYRot(partial) + 90);
		Vec3 up = right.cross(look).normalize();
		boolean light = flying && form == Flight.BOLT;
		double back = 3.9 + shown * 0.42 + punch * 5;
		Vec3 goal = look.scale(-back).add(right.scale(light ? -2 : -1.6)).add(up.scale(light ? 1.1 : 0.7));
		// It swings after the mouse a little, that makes every curve feel heavy.
		lag = lag == null || EventView.calm() ? goal : lag.lerp(goal, 1 - Math.exp(-seconds * 9));
		Vec3 at = body.add(lag);
		var hit = client.level.clip(new ClipContext(body, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
		if (hit.getType() != HitResult.Type.MISS) at = hit.getLocation().lerp(body, 0.12);
		return new CameraRig.Shot(eye.lerp(at, Style.easeInOut(mix)).add(EventCamera.offset(partial)), p.getViewYRot(partial), p.getViewXRot(partial), client.options.fov().get());
	}
}
