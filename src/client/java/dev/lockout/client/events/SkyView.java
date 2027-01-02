package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.render.JetWings;
import dev.lockout.client.render.SkyLight;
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
import net.minecraft.world.level.levelgen.Heightmap;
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

/** Supersonic: how somebody flies, because players move themselves in Minecraft, and the wings, trails and flashes around them. */
public final class SkyView {
	/** Ticks straight up after the second jump. */
	private static final int LIFT = 14;
	/** One turn around the own axis. */
	private static final int ROLL = 12;
	private static final RandomSource RANDOM = RandomSource.create();

	// ---- the own flight
	private static boolean flying, jumpHeld, sneakHeld, boost;
	private static int air, age, form, side, beep, waits, slides, passed;
	/** The boost from 0 to 1, and how low it is to the ground, 1 right above it. */
	private static double pace, fuel = 1, low;
	/** How the way is turning right now, and the push to the side that a roll gives. */
	private static Vec3 turning = Vec3.ZERO, dash = Vec3.ZERO;
	private static Vec3 way = new Vec3(0, 1, 0), last = Vec3.ZERO;
	private static Input raw = Input.EMPTY;
	// ---- the own picture
	private static float push, thrust, mix, shown, rolled, zoomed, punch, dusk, reached = -100;
	private static float cover, ground, lensYaw, lensPitch, hangYaw, hangPitch;
	/** The own speed as the camera has noticed it, and as it will notice it soon. */
	private static Vec3 slow, fast;

	private record Step(Vec3 at, Vec3 side, float when, int form, double run) {
		float life() {
			return form == Flight.BOLT ? 38 : form == Flight.JETS ? 30 : 10;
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
		boolean boost;
		float fire, since, rollSince = -100, yaw, yawO, pitch = -90, pitchO = -90, lean, leanO, flat, flatO, wings, wingsO;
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
		push = thrust = mix = shown = rolled = zoomed = punch = dusk = cover = ground = 0;
		reached = -100;
		slow = null;
	}

	/** After a crash nothing is left of the flight. */
	static void halt() {
		flying = false;
		mix = 0;
		slow = null;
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
		return flying || mix > 0.001F || dusk > 0.001F || cover > 0.001F || Math.abs(rolled) > 0.02F || zoomed > 0.002F || punch > 0.002F;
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

	/** What is left of the boost, from 0 to 1. */
	static float fuel() {
		return (float) fuel;
	}

	static boolean boosts() {
		return flying && boost;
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
		if (!what.equals("sky") && !what.equals("sky_roll") && !what.equals("sky_boost")) return false;
		Minecraft client = Minecraft.getInstance();
		if (!(client.level.getEntity(tag.getIntOr("entity", -1)) instanceof Player p)) return true;
		if (what.equals("sky_roll")) {
			Flyer f = FLYERS.get(p.getId());
			if (f != null) roll(f, tag.getIntOr("side", 1), now);
			return true;
		}
		if (what.equals("sky_boost")) {
			Flyer f = FLYERS.get(p.getId());
			if (f != null) ignite(p, f, tag.getBooleanOr("on", false));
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
		list.add(new EventKeys.Hint(o.keySprint, "sky_boost"));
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
		punch = 0.6F;
		boost = false;
		fuel = 1;
		slides = passed = 0;
		turning = dash = Vec3.ZERO;
		EventCamera.shake(0.9F);
		HardwareView.play(p, "racer.launch", 0.7F, 1.3F);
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
		p.setDeltaMovement(way.scale(Math.min(1.4, pace * keep)).add(dash));
		p.fallDistance = 0;
		ClientMatch.send("event", "sky", Flight.OFF);
	}

	private static void set(LocalPlayer p) {
		p.setDeltaMovement(way.scale(pace).add(dash));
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
		feel(p);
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
		if (turn != 0) goal = goal.normalize().add(right.scale(turn * 0.35));
		float now = EventView.now();
		Flyer f = flyer(p);
		// A roll throws one to the side, past whatever comes.
		dash = dash.scale(0.84);
		if (dash.lengthSqr() < 1e-4) dash = Vec3.ZERO;
		if (turn != 0 && turn != side && now - f.rollSince > ROLL) {
			roll(f, turn, now);
			dash = right.scale(turn * (0.7 + Math.min(0.6, pace * 0.15)));
			HardwareView.play(p, "exo.whoosh", 0.8F, 1.1F);
			EventCamera.shake(0.35F);
			ClientMatch.send("event", "sky_roll", turn);
		}
		side = turn;
		// There is nothing up there any more.
		double roof = p.level().getMaxY() + 330 - p.getY();
		if (roof < 60 && goal.y > 0) goal = new Vec3(goal.x, goal.y * Math.max(0, roof / 60), goal.z).add(look.multiply(0.3, 0, 0.3));
		goal = goal.lengthSqr() < 1e-4 ? way : goal.normalize();
		boolean brake = raw.backward() && !up;
		double angle = Math.acos(Math.clamp(way.dot(goal), -1, 1)), limit = Math.toRadians(Flight.turn(pace, brake)), step = Math.min(angle * 0.3, limit);
		Vec3 across = goal.subtract(way.scale(goal.dot(way)));
		// Straight back has no side of its own.
		across = across.lengthSqr() < 1e-6 ? angle > 1 ? right : Vec3.ZERO : across.normalize();
		// The body is heavy: a curve has to build up, and it swings out a little at the end.
		turning = turning.subtract(way.scale(turning.dot(way))).lerp(across.scale(step), 0.4);
		way = way.add(turning.scale(Math.tan(Math.min(0.6, turning.length())) / Math.max(1e-6, turning.length()))).normalize();
		double sharp = Math.min(1, turning.length() / Math.toRadians(7));

		boolean wants = raw.sprint() && !brake && fuel > (boost ? 0 : 0.12) && age >= LIFT;
		if (wants != boost) {
			boost = wants;
			ignite(p, f, boost);
			ClientMatch.send("event", "sky_boost", boost ? 1 : 0);
			if (boost) {
				punch = Math.max(punch, 0.55F);
				EventCamera.shake(1.1F);
				push = 1;
			}
		}
		low = near(p);
		fuel = Flight.fuel(fuel, boost, pace > 1.6 && (low > 0 || way.y < -0.55 || passed > 0) || brake && sharp > 0.4);
		// Sliding around a curve with the brake winds a spring, and letting go throws one out of it.
		if (brake && pace > 1.2 && sharp > 0.25) {
			slides++;
			EventCamera.shake(0.25F + (float) Math.min(0.35, slides * 0.015));
			if (slides % 5 == 1) HardwareView.play(p, "exo.whoosh", 0.35F, 0.6F + Math.min(0.8F, slides * 0.03F));
		} else if (!brake) {
			double kick = Flight.sling(slides);
			if (kick > 0) {
				pace = Math.min(Flight.FASTEST, pace + kick);
				punch = Math.max(punch, 0.2F + (float) kick * 0.35F);
				push = 1;
				EventCamera.shake(0.6F + (float) kick * 0.6F);
				HardwareView.play(p, "racer.launch", 0.9F, 1.1F + (float) kick * 0.3F);
				BURSTS.add(new Burst(p.position().add(0, 0.9, 0), way, now, Flight.FREE, color(p)));
			}
			slides = 0;
		}
		double was = pace;
		pace = Flight.next(pace, ahead || up || age < LIFT, brake, boost, sharp, way.y);
		push += ((float) Math.clamp((pace - was) * 9, -1, 1) - push) * 0.25F;
		if (p.isInWater() || p.isInLava()) pace *= 0.93;
		// Faster than the world can load: slower for a moment, but whoever is light stays light.
		boolean near = pace > 0.5 && !loaded(p, 3), far = pace > 1 && !loaded(p, 9);
		if (near) pace *= 0.8;
		else if (far) pace = Math.min(pace, Math.max(Flight.LIGHT * 0.66, pace * 0.95));
		else if (waits > 0 && form == Flight.BOLT && (ahead || up)) pace = Math.min(Flight.FASTEST, pace + 0.09);
		waits = near || far ? 50 : Math.max(0, waits - 1);
	}

	/** 0 to 1: how close the ground or the water below is. */
	private static double near(LocalPlayer p) {
		Vec3 from = p.position();
		var hit = p.level().clip(new ClipContext(from, from.add(0, -10, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
		return hit.getType() == HitResult.Type.MISS ? 0 : 1 - Math.min(1, from.distanceTo(hit.getLocation()) / 10);
	}

	/** What the air does to somebody: it trembles with the speed, close to the ground it rumbles, and what rushes past can be heard. */
	private static void feel(LocalPlayer p) {
		float fast = (float) (pace / Flight.FASTEST), rough = 0;
		if (form >= Flight.JETS) rough = 0.05F + 0.12F * fast * fast;
		if (boost) rough = Math.max(rough, 0.42F);
		if (pace > 1.6 && low > 0) rough = Math.max(rough, 0.12F + 0.35F * (float) low * Math.min(1, fast * 1.5F));
		if (way.y < -0.6 && pace > 2) rough = Math.max(rough, 0.1F + 0.25F * fast);
		boolean cloud = SkyClouds.inside() > 0.35F && pace > 1.3;
		if (cloud) rough = Math.max(rough, 0.3F);
		if (cloud && age % 9 == 0) HardwareView.play(p, "exo.whoosh", 0.45F, 0.55F + RANDOM.nextFloat() * 0.2F);
		if (rough > 0) EventCamera.shake(rough);
		if (passed > 0) passed--;
		if (pace < 1.8 || passed > 14 || age % 2 != 0) return;
		// Walls, trees and rocks right beside the way.
		Vec3 middle = p.position().add(0, 0.9, 0).add(way.scale(pace * 0.5)), u = across(way), v = u.cross(way).normalize();
		for (Vec3 to : new Vec3[]{u, u.scale(-1), v, v.scale(-1)}) {
			if (to.y < -0.7) continue;
			if (p.level().clip(new ClipContext(middle, middle.add(to.scale(5)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS) continue;
			passed = 26;
			Vec3 at = middle.add(to.scale(3));
			p.level().playLocalSound(at.x, at.y, at.z, HardwareView.sound("exo.whoosh"), SoundSource.PLAYERS, 1.2F, 0.8F + 0.5F * fast, false);
			EventCamera.shake(0.55F);
			return;
		}
	}

	private static void ignite(Player p, Flyer f, boolean on) {
		if (f.boost == on) return;
		f.boost = on;
		if (!on) {
			HardwareView.play(p, "racer.blowoff", 0.6F, 0.8F);
			return;
		}
		HardwareView.play(p, "racer.nitro", 1, 0.9F);
		dev.lockout.client.ui.UiSounds.playAt(HardwareView.sound("hero.sonic"), p.position(), 1.3F, 0.5F);
		BURSTS.add(new Burst(p.position().add(0, 0.9, 0), f.way, EventView.now(), f.form == Flight.FREE ? Flight.FREE : Flight.JETS, color(p)));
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
		// Nobody blows themselves up under a tree at the start.
		if (pace < Flight.SOFT || age <= LIFT) {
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
		f.lean += (Math.clamp(turn * 9.5F * (float) f.way.horizontalDistance(), -78, 78) - f.lean) * 0.3F;
		f.flat += (Style.easeInOut((float) (f.pace - 0.15) / 0.7F) - f.flat) * 0.3F;
		f.fire += ((f.boost ? 1 : 0) - f.fire) * 0.35F;
		f.wings = Mth.approach(f.wings, f.form >= Flight.JETS ? 1 : 0, 0.11F);
		Vec3 here = p.position().add(0, 0.9, 0);
		f.trail.addFirst(new Step(here, across(f.way), now, f.form, f.trail.isEmpty() ? 0 : f.trail.getFirst().run + here.distanceTo(f.trail.getFirst().at)));
		while (f.trail.size() > 40) f.trail.removeLast();
		f.trail.removeIf(s -> now > s.when + s.life());
		int id = p.getId();
		var wind = HardwareView.loop(p, "wind", (float) Math.min(1, 0.12 + f.pace * 0.2), () -> FLYERS.containsKey(id));
		if (wind != null) wind.tone = 0.7F + (float) Math.min(1.1, f.pace * 0.17) + f.fire * 0.15F;
		if (f.form >= Flight.JETS) {
			var jet = HardwareView.loop(p, "hero.jet_loop", (float) Math.min(1, 0.35 + f.pace * 0.1), () -> FLYERS.containsKey(id) && FLYERS.get(id).form >= Flight.JETS);
			if (jet != null) jet.tone = 0.8F + (float) Math.min(1.1, f.pace * 0.17) + f.fire * 0.3F;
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
		Minecraft client = Minecraft.getInstance();
		SkyClouds.render(pose, out, camera, hidden(), client.level);
		if (dusk > 0.01F) night(pose, out, camera, color(client.player));
		for (Burst b : BURSTS) burst(pose, out, camera, b, now);
		FLYERS.forEach((id, f) -> {
			if (!(client.level.getEntity(id) instanceof Player p)) return;
			boolean mine = p == client.player;
			Vec3 feet = p.getPosition(partial), middle = feet.add(0, 0.9, 0);
			int color = color(p);
			Look l = look(f, partial, now, p.tickCount + partial);
			Matrix4f frame = frame(feet, camera, l);
			trail(pose, out, camera, List.copyOf(f.trail), middle, color, now);
			if (f.form == Flight.BOLT) bolt(pose, out, camera, middle, f, color, now);
			else if (l.wings > 0.01F) {
				int light = LightCoordsUtil.getLightCoords(client.level, BlockPos.containing(middle));
				float heat = (float) Flight.heat(f.form, f.pace);
				pose.pushPose();
				pose.mulPose(frame);
				out.submitCustomGeometry(pose, World3D.solid(), (q, to) -> JetWings.draw(q, to, l.wings, Math.clamp(f.lean / 45, -1, 1), heat, color, light));
				pose.popPose();
				flames(pose, out, camera, frame, f, l.wings, color, now);
			} else {
				float beat = 1 + 0.08F * Mth.sin(now * 0.4F);
				Vec3 at = middle.subtract(f.way.scale(0.6 * Math.min(1, f.pace)));
				SkyLight.HAZE.draw(pose, out, camera, 20, to -> to.sheet(at, SkyLight.screen(1.5 * beat, 0), SkyLight.screen(0, 1.5 * beat), Style.alpha(color, 0.38F)));
			}
			if (mine) {
				if (shown > 1.6F) lines(pose, out, camera, now, color);
			} else {
				double far = middle.distanceTo(camera);
				if (far > 6) World3D.label(pose, out, camera, middle.add(0, 1 + far * 0.03, 0), p.getDisplayName(), (float) Math.max(0.025, far * 0.0016), color);
			}
		});
	}

	/** Fire out of both engines, and shortly before the flash a star that is about to be born in front of the head. */
	private static void flames(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Matrix4f frame, Flyer f, float open, int color, float now) {
		float heat = (float) Flight.heat(f.form, f.pace), lit = Style.easeInOut(Math.clamp(open * 2 - 1, 0, 1));
		if (lit <= 0) return;
		Vec3 back = spot(frame, camera, 0, 0, 0).subtract(spot(frame, camera, 0, 16, 0)).normalize();
		double far = (1.6 + f.pace * 1.15 + heat * 2.5) * lit * (1 + f.fire * 0.9);
		for (int s = -1; s <= 1; s += 2) {
			Vector3f n = JetWings.nozzle(s, open);
			Vec3 from = spot(frame, camera, n.x, n.y, n.z), end = from.add(back.scale(far * (1 + 0.05 * Math.sin(now * 5.3 + s))));
			Vec3 side = end.subtract(from).cross(from.subtract(camera));
			if (side.lengthSqr() > 1e-6) {
				Vec3 wide = side.normalize().scale(0.24 + 0.05 * f.pace + 0.2 * heat + 0.22 * f.fire);
				SkyLight.FIRE.draw(pose, out, camera, 22, to -> to.quad(from.subtract(wide), from.add(wide), end.add(wide), end.subtract(wide), 0, -1, 1, 1, color, color));
			}
			glow(pose, out, camera, from.add(back.scale(0.06)), 0.42 * lit + heat * 0.35 + f.fire * 0.5, Style.alpha(color, 0.9F));
		}
		if (heat <= 0 || EventView.calm()) return;
		// It flares up again and again, each time brighter.
		float beat = heat * (0.55F + 0.45F * (float) Math.pow(0.5 + 0.5 * Math.sin(now * (0.5 + heat * 0.9)), 2));
		Vec3 nose = spot(frame, camera, 0, 27, 0);
		star(pose, out, camera, nose, 0.55 + 2.2 * beat, 3.5 * beat, 7 * beat, color, beat);
		cone(pose, out, camera, nose.add(back.scale(0.5)), f.way, 0.9 + heat * 1.3, 0.5F * heat, now);
	}

	private static void glow(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, double wide, int color) {
		SkyLight.GLOW.draw(pose, out, camera, 24, to -> to.sheet(at, SkyLight.screen(wide, 0), SkyLight.screen(0, wide), color));
	}

	/** A light so bright that the lens throws rays: one up and down, a longer one to the sides. */
	private static void star(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, double wide, double high, double broad, int color, float alpha) {
		int c = Style.alpha(color, Math.min(1, alpha));
		Vec3 right = SkyLight.screen(1, 0), up = SkyLight.screen(0, 1);
		SkyLight.HAZE.draw(pose, out, camera, 23, to -> {
			to.sheet(at, right.scale(wide * 2.6), up.scale(wide * 2.6), Style.alpha(color, 0.42F * Math.min(1, alpha)));
			to.sheet(at, right.scale(broad * 1.5), up.scale(wide * 0.9), Style.alpha(color, 0.4F * Math.min(1, alpha)));
		});
		glow(pose, out, camera, at, wide, c);
		SkyLight.RAY.draw(pose, out, camera, 25, to -> {
			to.sheet(at, right.scale(broad), up.scale(wide * 0.3), c);
			to.quad(at.subtract(up.scale(high)).subtract(right.scale(wide * 0.3)), at.subtract(up.scale(high)).add(right.scale(wide * 0.3)), at.add(up.scale(high)).add(right.scale(wide * 0.3)), at.add(up.scale(high)).subtract(right.scale(wide * 0.3)), -1, -1, 1, 1, c, c);
		});
	}

	/** The cone of vapour around everything that breaks through the sound. */
	private static void cone(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, Vec3 way, double wide, float alpha, float now) {
		Vec3 u = across(way), v = u.cross(way).normalize();
		int c = Style.alpha(0xFFFFFFFF, alpha);
		SkyLight.VAPOUR.draw(pose, out, camera, 21, to -> {
			int parts = 32;
			for (int i = 0; i < parts; i++) {
				double p = Math.PI * 2 * i / parts, q = Math.PI * 2 * (i + 1) / parts;
				Vec3 one = u.scale(Math.cos(p)).add(v.scale(Math.sin(p))), two = u.scale(Math.cos(q)).add(v.scale(Math.sin(q))), back = at.subtract(way.scale(wide * 1.1));
				to.quad(at.add(one.scale(wide * 0.35)), back.add(one.scale(wide * 1.25)), back.add(two.scale(wide * 1.25)), at.add(two.scale(wide * 0.35)), i, -1, i + 1, 1, c, c);
			}
		});
	}

	/** The world around a flash of light sinks into the night, only the horizon keeps its colour. */
	private static void night(PoseStack pose, SubmitNodeCollector out, Vec3 camera, int color) {
		int deep = Style.mix(0xFF010208, color, 0.08F), rim = Style.mix(0xFF050818, color, 0.36F);
		World3D.tints(pose, out, camera, 10, to -> {
			for (int shell = 0; shell < 5; shell++) {
				double wide = 14 * Math.pow(1.6, shell);
				for (int row = 0; row < 24; row++) {
					double low = Math.PI * row / 24 - Math.PI / 2, high = Math.PI * (row + 1) / 24 - Math.PI / 2;
					int a = shade(deep, rim, low), b = shade(deep, rim, high);
					for (int i = 0; i < 20; i++) {
						double p = Math.PI * 2 * i / 20, q = Math.PI * 2 * (i + 1) / 20;
						to.quad(ball(camera, p, low, wide), ball(camera, q, low, wide), ball(camera, q, high, wide), ball(camera, p, high, wide), a, b);
					}
				}
			}
		});
	}

	private static int shade(int deep, int rim, double lift) {
		return Style.alpha(Style.mix(deep, rim, (float) Math.exp(-lift * lift * 9)), Mth.lerp(ground, 0.37F, 0.1F) * dusk);
	}

	private static Vec3 ball(Vec3 middle, double turn, double lift, double wide) {
		return middle.add(Math.cos(turn) * Math.cos(lift) * wide, Math.sin(lift) * wide, Math.sin(turn) * Math.cos(lift) * wide);
	}

	// ---- trails

	private static void trail(PoseStack pose, SubmitNodeCollector out, Vec3 camera, List<Step> steps, Vec3 middle, int color, float now) {
		if (steps.isEmpty()) return;
		int from = 0;
		// Every form has its own trail, and where it changes the next one begins.
		while (from < steps.size()) {
			int form = steps.get(from).form, end = from;
			while (end + 1 < steps.size() && steps.get(end + 1).form == form) end++;
			List<Step> part = steps.subList(from, Math.min(steps.size(), end + 2));
			boolean first = from == 0;
			if (form == Flight.BOLT) {
				strip(pose, out, camera, SkyLight.HAZE, 19, part, middle, now, first, 0, 0, a -> 2.4 + (1 - a) * 2.5, a -> Style.alpha(color, 0.4F * a));
				strip(pose, out, camera, SkyLight.STREAM, 20, part, middle, now, first, 0, 0, a -> 1.1 + (1 - a) * 1.5, a -> Style.alpha(color, a * a));
				strip(pose, out, camera, SkyLight.STREAM, 21, part, middle, now, first, 0, 0, a -> 0.3 + (1 - a) * 0.5, a -> Style.alpha(Style.mix(color, 0xFFFFFFFF, 0.65F), a * a));
			} else if (form == Flight.JETS) for (int s = -1; s <= 1; s += 2) {
				strip(pose, out, camera, SkyLight.VAPOUR, 18, part, middle, now, first, s * 1.33, 0.12, a -> 0.035 + (1 - a) * 0.22, a -> Style.alpha(0xFFFFFFFF, 0.45F * a * a * Math.min(1, (1 - a) * 9)));
				strip(pose, out, camera, SkyLight.STREAM, 19, part, middle, now, first, s * 0.32, 0.12, a -> 0.16 + (1 - a) * 0.5, a -> Style.alpha(color, 0.5F * a * a * Math.min(1, (1 - a) * 5)));
			} else strip(pose, out, camera, SkyLight.VAPOUR, 19, part, middle, now, first, 0, 0, a -> 0.25 + (1 - a) * 0.3, a -> Style.alpha(color, 0.5F * a));
			from = end + 1;
		}
	}

	/** An old trail does not break off, it thins out towards the place where the new one begins. */
	private static int fade(int color, float share) {
		return Style.alpha(color, Math.min(1, share));
	}

	private interface Wide {
		double at(float life);
	}

	private interface Tone {
		int at(float life);
	}

	/** @param side how far beside the way, up how far above it */
	private static void strip(PoseStack pose, SubmitNodeCollector out, Vec3 camera, SkyLight kind, int order, List<Step> steps, Vec3 middle, float now, boolean first, double side, double up, Wide wide, Tone tone) {
		List<SkyLight.Knot> knots = new ArrayList<>();
		Vec3 before = middle;
		boolean flat = kind == SkyLight.HAZE;
		for (int i = first ? -1 : 0; i < steps.size(); i++) {
			Step s = steps.get(Math.max(0, i));
			Vec3 at = i < 0 ? middle : s.at;
			if (i > 0 && at.distanceTo(before) > 24) break;
			// The picture runs a little behind the last tick, so the newest step can already lie ahead of the body.
			if (i == 0 && first && (at.distanceToSqr(before) < 0.01 || steps.size() > 1 && at.subtract(before).dot(at.subtract(steps.get(1).at)) > 0)) continue;
			float life = i < 0 ? 1 : Math.clamp(1 - (now - s.when) / s.life(), 0, 1);
			double gone = i < 0 ? steps.getFirst().run : s.run;
			knots.add(new SkyLight.Knot(at.add(s.side.scale(side)).add(0, up, 0), wide.at(life), flat ? 0 : (float) (gone % 4096), first ? tone.at(life) : fade(tone.at(life), i / 5F)));
			before = at;
		}
		kind.draw(pose, out, camera, order, to -> SkyLight.ribbon(to, camera, knots));
	}

	// ---- the flash of light

	private static void bolt(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, Flyer f, int color, float now) {
		float age = now - f.since, grow = Style.easeOut(Math.clamp(age / 5, 0, 1)), birth = (float) Math.exp(-age * 0.16), beat = EventView.calm() ? 1 : 1 + 0.05F * Mth.sin(now * 1.9F) + 0.04F * Mth.sin(now * 4.7F);
		// From far away it has to be seen as well, like a star.
		double far = at.distanceTo(camera), size = Math.max(1, far * 0.07) * grow * beat;
		star(pose, out, camera, at, (2.3 + birth * 4) * size, (6 + birth * 22) * size, (11 + birth * 34) * size, color, 1);
		// A band of light over the whole horizon, as if the air itself was burning.
		SkyLight.HAZE.draw(pose, out, camera, 18, to -> to.sheet(at, SkyLight.screen(far * 2.4, 0), SkyLight.screen(0, far * 0.34), Style.alpha(color, 0.34F * grow)));
		cone(pose, out, camera, at.add(f.way.scale(1.3 * size)), f.way, 1.5 * size, 0.22F, now);
	}

	/** The moment itself: a bubble of pressed air that races away, a cone of vapour, and for the light a star over the whole picture. */
	private static void burst(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Burst b, float now) {
		float age = now - b.when, t = age / b.life();
		if (t < 0 || t > 1) return;
		boolean light = b.form == Flight.BOLT, jets = b.form == Flight.JETS;
		float grow = Style.easeOut(t), fade = (1 - t) * (1 - t);
		if (light || jets) {
			double wide = light ? 2 + grow * 46 : 1 + grow * 9;
			int c = Style.alpha(Style.mix(b.color, 0xFFFFFFFF, light ? 0.15F : 0.5F), fade * (light ? 0.95F : 0.6F));
			SkyLight.BUBBLE.draw(pose, out, camera, 17, to -> {
				int rows = 18, parts = 32;
				for (int row = 0; row < rows; row++) for (int i = 0; i < parts; i++) {
					double l0 = Math.PI * row / rows - Math.PI / 2, l1 = Math.PI * (row + 1) / rows - Math.PI / 2, p = Math.PI * 2 * i / parts, q = Math.PI * 2 * (i + 1) / parts;
					// One colour per side of a face, so the edge comes from the angle to the camera.
					bubble(to, camera, b.at, wide, p, q, l0, l1, c);
				}
			});
		}
		cone(pose, out, camera, b.at.add(b.way.scale(jets || light ? 1.5 : 0)), b.way, (light ? 3 + grow * 16 : jets ? 1.4 + grow * 5 : 0.6 + grow * 1.8), fade * 0.8F, now);
		float blink = Math.max(0, 1 - age / (light ? 9 : 6));
		if (blink > 0 && b.form != Flight.FREE) star(pose, out, camera, b.at, (light ? 7 : 1.8) * blink, (light ? 30 : 5) * blink, (light ? 44 : 9) * blink, b.color, blink);
	}

	private static void bubble(SkyLight.Faces to, Vec3 camera, Vec3 middle, double wide, double p, double q, double low, double high, int color) {
		Vec3 a = ball(middle, p, low, wide), b = ball(middle, q, low, wide), c = ball(middle, q, high, wide), d = ball(middle, p, high, wide);
		float bottom = edge(camera, middle, a.add(b).scale(0.5)), top = edge(camera, middle, c.add(d).scale(0.5));
		to.quad(a, b, c, d, bottom, 0, top, 0, color, color);
	}

	/** 1 where one looks along the skin of the bubble. */
	private static float edge(Vec3 camera, Vec3 middle, Vec3 at) {
		return 1 - (float) Math.abs(at.subtract(middle).normalize().dot(at.subtract(camera).normalize()));
	}

	/** Fine lines that shoot past, more and longer the faster it gets. */
	private static void lines(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, int color) {
		if (EventView.calm()) return;
		Vec3 dir = way, u = across(dir), v = u.cross(dir).normalize();
		int count = (int) Math.min(46, (shown - 1.4F) * 11), c = Style.mix(color, 0xFFFFFFFF, form == Flight.BOLT ? 0.45F : 0.9F);
		float alpha = Math.min(0.5F, (shown - 1.5F) * 0.16F);
		SkyLight.RAY.draw(pose, out, camera, 26, to -> {
			for (int i = 0; i < count; i++) {
				double angle = i * 2.399963, r = 5 + i * 7 % 13 * 0.9, pass = Mth.frac(now * (0.05 + shown * 0.022) + i * 0.618);
				Vec3 at = camera.add(u.scale(Math.cos(angle) * r)).add(v.scale(Math.sin(angle) * r)).add(dir.scale(44 - pass * 56)), end = at.add(dir.scale(2 + shown * 2.2)), side = dir.cross(at.subtract(camera));
				if (side.lengthSqr() < 1e-4) continue;
				side = side.normalize().scale(0.06);
				int tone = Style.alpha(c, alpha * (float) Math.min(1, Math.min(pass, 1 - pass) * 5));
				to.quad(at.subtract(side), at.add(side), end.add(side), end.subtract(side), -1, -1, 1, 1, tone, tone);
			}
		});
	}

	static void pictures(List<Identifier> list) {
		if (!flying || EventView.calm()) return;
		int fast = Math.min(10, Math.round((shown - 0.8F) * 1.6F));
		if (fast > 0) list.add(Lockout.id("fast_" + fast));
	}

	// ------------------------------------------------------------------ camera

	static void frame(float seconds) {
		boolean calm = EventView.calm();
		LocalPlayer p = Minecraft.getInstance().player;
		Flyer f = flying && p != null ? FLYERS.get(p.getId()) : null;
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		float lean = f == null || calm ? 0 : Mth.lerp(partial, f.leanO, f.lean) * 0.34F, wide = f == null ? 0 : (float) Math.max(0, pace - 0.8) * (calm ? 0.012F : 0.04F) + (calm ? 0 : Math.max(-0.05F, thrust * 0.16F));
		thrust += ((f == null ? 0 : push) - thrust) * (1 - (float) Math.exp(-seconds * 7));
		if (f != null && !calm) lean += (float) (dash.dot(Vec3.directionFromRotation(0, p.getYRot() + 90)) * 9);
		rolled += (lean - rolled) * (1 - (float) Math.exp(-seconds * 7));
		zoomed += (wide - zoomed) * (1 - (float) Math.exp(-seconds * 4));
		punch *= (float) Math.exp(-seconds * 2.6);
		dusk = Mth.approach(dusk, form() == Flight.BOLT ? 1 : 0, seconds * 1.8F);
		cover = Mth.approach(cover, flying ? 1 : 0, seconds * 0.7F);
		// Close to the ground one has to see it.
		float above = p == null ? 200 : (float) p.getY() - p.level().getHeight(Heightmap.Types.MOTION_BLOCKING, p.getBlockX(), p.getBlockZ());
		ground += (Math.clamp((130 - above) / 70, 0, 1) - ground) * (1 - (float) Math.exp(-seconds * 3));
		shown += ((flying ? (float) pace : 0) - shown) * (1 - (float) Math.exp(-seconds * 8));
		mix = calm ? flying ? 1 : 0 : Mth.approach(mix, flying ? 1 : 0, seconds * 2.6F);
	}

	static float roll() {
		return Math.abs(rolled) < 0.02F ? 0 : rolled;
	}

	static float zoom() {
		return 1 + zoomed + (EventView.calm() ? 0 : punch * 0.35F);
	}

	/** How much of the game's own clouds has made room for the soft ones. */
	public static float hidden() {
		return EventView.calm() ? flying ? 1 : 0 : cover;
	}

	/**
	 * Far behind the flyer, in every perspective of the F5 key. The camera hangs on a rubber band: it turns later than the head,
	 * and it falls back when the flyer speeds up and comes close again when they brake.
	 */
	static CameraRig.Shot shot(LocalPlayer p, float seconds, float partial) {
		Minecraft client = Minecraft.getInstance();
		if (mix < 0.01F || !ClientOptions.get().cameraEvents) {
			slow = null;
			return null;
		}
		var type = client.options.getCameraType();
		boolean front = type.isMirrored(), calm = EventView.calm(), light = flying && form == Flight.BOLT;
		float yaw = p.getViewYRot(partial) + (front ? 180 : 0), pitch = p.getViewXRot(partial) * (front ? -1 : 1);
		Vec3 eye = p.getEyePosition(partial), body = p.getPosition(partial).add(0, 0.9, 0), going = flying ? way.scale(pace) : p.getDeltaMovement();
		if (slow == null || calm) {
			slow = fast = going;
			lensYaw = hangYaw = yaw;
			lensPitch = hangPitch = pitch;
		}
		// The lens follows the head a moment later, and the place of the camera later still. So in every curve the flyer slides to the side.
		float lens = calm ? 1 : 1 - (float) Math.exp(-seconds * 8), hang = calm ? 1 : 1 - (float) Math.exp(-seconds * 3.6);
		lensYaw += Mth.wrapDegrees(yaw - lensYaw) * lens;
		lensPitch += (pitch - lensPitch) * lens;
		hangYaw += Mth.wrapDegrees(yaw - hangYaw) * hang;
		hangPitch += (pitch - hangPitch) * hang;
		// Never so late that the flyer leaves the picture.
		hangYaw = lensYaw + Math.clamp(Mth.wrapDegrees(hangYaw - lensYaw), -26, 26);
		hangPitch = lensPitch + Math.clamp(hangPitch - lensPitch, -16, 16);
		fast = fast.lerp(going, 1 - Math.exp(-seconds * 9));
		slow = slow.lerp(going, 1 - Math.exp(-seconds * 1.5));
		Vec3 pull = slow.subtract(fast).scale(2.2);
		if (pull.length() > 6) pull = pull.normalize().scale(6);
		Vec3 right = Vec3.directionFromRotation(0, lensYaw + 90), up = right.cross(Vec3.directionFromRotation(lensPitch, lensYaw)).normalize();
		double back = 7 + shown * 0.55 + punch * 5 + thrust * 2.2;
		// From a little above one sees the wings.
		float over = front ? 0 : 11 * Mth.cos((float) Math.toRadians(lensPitch));
		Vec3 at = body.subtract(Vec3.directionFromRotation(hangPitch + over, hangYaw).scale(back)).add(right.scale(front ? 0 : light ? -2.6 : -1.5)).add(up.scale(light ? 0.7 : 0.2)).add(pull);
		// Where the camera of the game would be: there it begins and ends.
		if (!type.isFirstPerson()) eye = eye.subtract(Vec3.directionFromRotation(pitch, yaw).scale(4));
		var hit = client.level.clip(new ClipContext(body, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
		if (hit.getType() != HitResult.Type.MISS) at = hit.getLocation().lerp(body, 0.12);
		float t = Style.easeInOut(mix);
		return new CameraRig.Shot(eye.lerp(at, t).add(EventCamera.offset(partial)), yaw + Mth.wrapDegrees(lensYaw - yaw) * t, Mth.lerp(t, pitch, lensPitch + over * 1.1F), client.options.fov().get());
	}
}
