package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.Drone;
import dev.lockout.events.Phase;
import dev.lockout.events.Shape;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The drone on every screen: how it flies, because players move themselves in Minecraft, what its pilot sees and what everybody else sees. */
public final class DroneView {
	// ---- the flight, in blocks per tick
	private static final double GAS = 0.08, PUNCH = 0.075, GRAVITY = 0.05, SIDE = 0.03;
	/** The air holds back a little when slow and a lot when fast. */
	private static final double AIR = 0.02, WIND = 0.022;
	/** In degrees per second: rolling with the keys, and coming back to level by itself. */
	private static final float SPIN = 420, LEVEL = 130;
	/** Meeting a wall with more than this is the end, everything below is only a bump. */
	private static final double BREAKS = 1, BUMPS = 0.16;
	/** From this share of the range on the picture gets worse. */
	private static final float WEAK = 0.72F;
	/** The wide lens. The picture is bent afterwards, so the middle does not look as far away as this sounds. */
	private static final float LENS = 120;
	private static final int WHITE = 0xFFF6F8FA, SOFT = 0xB0F6F8FA, RED = 0xFFFF5147;
	/** Ticks until goggles are in front of the eyes, and until a lost signal is gone from them. */
	private static final float SLIDE = 7, SNOW = 16;

	private static boolean booting, flying, shiftHeld;
	private static Input raw = Input.EMPTY;
	private static Vec3 v = Vec3.ZERO, last = Vec3.ZERO, home = Vec3.ZERO;
	/** The way the camera of the own drone lies in the air, all the way around, in the terms of the camera of the game: it looks along -z. */
	private static final Quaternionf ATTITUDE = new Quaternionf();
	/** Movement of the mouse that has not reached the drone yet, how fast it rolls, seconds since the last trick, and the motors from 0 to 1. */
	private static float mouseX, mouseY, spin, steady, gas;
	/** What the player was told last, to notice when somebody else turns them. */
	private static float yaw, pitch;
	private static int age, bombs = Drone.BOMBS;
	private static boolean loading;
	/** When something happened, on the clock of the events. */
	private static float booted = -100, started = -100, ended = -100, noted = -100, clicked = -100;
	private static boolean broken;
	private static Component note = Component.empty();
	private static boolean alarm;
	private static float glitch, noise, rolled, wide, dark, speed;

	/** A drone as it is seen. Its pilot says how it lies in the air. */
	private static final class Craft {
		Vec3 last;
		final Quaternionf now = new Quaternionf(), old = new Quaternionf(), goal = new Quaternionf();
		boolean told;
		float pace;
		int seen;

		Craft(Vec3 at) {
			last = at;
		}
	}

	/** A body without anybody inside, or somebody who is just putting on the goggles. */
	private record Doll(int carrier, boolean remote, int until) {
	}

	private record Gear(boolean remote, float time) {
	}

	private static final RenderStateDataKey<Gear> GEAR = RenderStateDataKey.create(() -> "lockout:drone");
	private static final Map<Integer, Craft> CRAFTS = new HashMap<>();
	private static final Map<Integer, Doll> DOLLS = new HashMap<>();

	private DroneView() {
	}

	public static void init() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) helper.register(new Goggles(avatar));
		});
	}

	static void clear() {
		booting = flying = loading = false;
		CRAFTS.clear();
		DOLLS.clear();
		booted = started = ended = noted = clicked = -100;
		glitch = noise = rolled = wide = dark = speed = spin = gas = 0;
		bombs = Drone.BOMBS;
	}

	/** Whether the own eyes are somewhere else, or about to be. */
	public static boolean flying() {
		return flying;
	}

	static boolean busy() {
		return flying || booting;
	}

	static boolean any() {
		return flying || wide > 0.002F;
	}

	/** Nothing of the player is left where the drone is. */
	public static boolean hides(Entity entity) {
		return !CRAFTS.isEmpty() && entity instanceof Player && CRAFTS.containsKey(entity.getId());
	}

	/** How dark it is around the own drone, 0 to 1. Its camera sees a little more than the eye. */
	public static float night() {
		return flying ? dark : 0;
	}

	static boolean accept(String what, CompoundTag tag, float now) {
		switch (what) {
			case "drone" -> {
				if (Minecraft.getInstance().level.getEntity(tag.getIntOr("entity", -1)) instanceof Player p) who(p, tag, now);
				else if (tag.getBooleanOr("flies", false)) doll(tag);
				if (!tag.getBooleanOr("on", false)) DOLLS.remove(tag.getIntOr("entity", -1));
			}
			case "drone_state" -> {
				home = EventView.point(tag);
				bombs = tag.getIntOr("bombs", 0);
			}
			case "drone_tilt" -> {
				Craft c = CRAFTS.get(tag.getIntOr("entity", -1));
				if (c != null) {
					int packed = tag.getIntOr("tilt", 0);
					attitude(c.goal, (packed & 1023) * 360F / 1024, (packed >> 10 & 1023) * 180F / 1023 - 90, (packed >> 20 & 1023) * 360F / 1024);
					c.told = true;
				}
			}
			case "drone_note" -> {
				String key = tag.getStringOr("key", "place");
				alarm = !key.equals("place") && !key.equals("hat");
				note = key.equals("place") ? Component.translatable("event.lockout.drone.osd.place", Component.translatable("event.lockout.drone.place." + tag.getStringOr("place", "village")))
						: Component.translatable("event.lockout.drone.osd." + key, tag.getStringOr("name", ""));
				noted = now;
				LocalPlayer p = Minecraft.getInstance().player;
				play(p, alarm ? SoundEvents.NOTE_BLOCK_BIT.value() : SoundEvents.NOTE_BLOCK_CHIME.value(), 0.7F, alarm ? 0.8F : 1.4F);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	private static void doll(CompoundTag tag) {
		DOLLS.put(tag.getIntOr("body", -1), new Doll(tag.getIntOr("carrier", -1), true, ClientMatch.running + 60));
	}

	private static void who(Player p, CompoundTag tag, float now) {
		boolean on = tag.getBooleanOr("on", false), flies = tag.getBooleanOr("flies", false), own = p == Minecraft.getInstance().player;
		if (on && !flies) {
			DOLLS.put(p.getId(), new Doll(-1, false, ClientMatch.running + 40));
			if (own) {
				booting = true;
				booted = now;
			}
			return;
		}
		DOLLS.remove(p.getId());
		if (on) {
			doll(tag);
			Craft c = CRAFTS.computeIfAbsent(p.getId(), id -> new Craft(p.position()));
			c.seen = 0;
			Shape.become(p, "drone");
			// Whoever has just come into view again is a new object with the old number.
			p.refreshDimensions();
			Phase.rustle(p, true);
			if (own && !flying) start((LocalPlayer) p, now);
			return;
		}
		boolean flew = CRAFTS.remove(p.getId()) != null;
		Shape.become(p, null);
		Phase.rustle(p, false);
		if (own) {
			String why = tag.getStringOr("why", "");
			broken = why.equals("crash") || why.equals("hit") || why.equals("water") || why.equals("signal");
			if (flew || booting) ended = now;
			if (flew && broken) play(p, SoundEvents.NOTE_BLOCK_BIT.value(), 0.6F, 0.5F);
			stop();
		}
	}

	private static void start(LocalPlayer p, float now) {
		flying = true;
		booting = false;
		started = now;
		age = 0;
		v = Vec3.ZERO;
		last = p.position();
		home = p.position();
		glitch = mouseX = mouseY = spin = gas = rolled = 0;
		steady = 1;
		yaw = p.getYRot();
		pitch = p.getXRot();
		attitude(ATTITUDE, yaw, pitch, 0);
		shiftHeld = true;
		if (p.getAbilities().flying) {
			p.getAbilities().flying = false;
			p.onUpdateAbilities();
		}
	}

	private static void stop() {
		flying = booting = loading = false;
		shiftHeld = true;
		glitch = 0;
		LocalPlayer p = Minecraft.getInstance().player;
		if (p != null) p.setDeltaMovement(Vec3.ZERO);
	}

	private static void play(Entity at, SoundEvent sound, float loud, float pitch) {
		at.level().playLocalSound(at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, loud, pitch, false);
	}

	// ------------------------------------------------------------------ keys

	static Input walk(Input in) {
		raw = in;
		if (busy()) return Input.EMPTY;
		// The key that has just meant "down" must not put the goggles on again.
		if (shiftHeld && in.shift()) return new Input(in.forward(), in.backward(), in.left(), in.right(), in.jump(), false, in.sprint());
		shiftHeld = false;
		return in;
	}

	/** @return true if the mouse has turned the drone and not the head */
	public static boolean mouse(double x, double y) {
		if (!flying) return false;
		// As far as the head would turn.
		mouseX += (float) x * 0.15F;
		mouseY += (float) y * 0.15F;
		return true;
	}

	/** @return true if the click was meant for a drone or a doll */
	static boolean click(boolean attack, boolean pressed) {
		if (!EventView.active("drone")) return false;
		if (busy()) {
			if (pressed && attack && flying) {
				ClientMatch.send("event", "drone_bomb", 0);
				clicked = EventView.now();
				if (bombs <= 0) play(Minecraft.getInstance().player, SoundEvents.DISPENSER_FAIL, 0.6F, 1.4F);
			}
			return true;
		}
		int doll = attack ? -1 : aimed();
		if (doll < 0) return false;
		if (pressed) ClientMatch.send("event", "drone_touch", doll);
		return true;
	}

	/** The doll in front of the own eyes, or -1. */
	private static int aimed() {
		return Minecraft.getInstance().hitResult instanceof EntityHitResult hit && DOLLS.containsKey(hit.getEntity().getId()) && DOLLS.get(hit.getEntity().getId()).remote ? hit.getEntity().getId() : -1;
	}

	static void hints(List<EventKeys.Hint> list) {
		var o = Minecraft.getInstance().options;
		LocalPlayer p = Minecraft.getInstance().player;
		if (flying) {
			list.add(new EventKeys.Hint(o.keyUp, "drone_gas"));
			if (!EventView.calm()) {
				list.add(new EventKeys.Hint(Component.empty().append(EventKeys.name(o.keyLeft)).append(" ").append(EventKeys.name(o.keyRight)), "drone_roll"));
				list.add(new EventKeys.Hint(Component.translatable("lockout.key.mouse"), "drone_flip"));
			}
			list.add(new EventKeys.Hint(o.keyJump, "up"));
			list.add(new EventKeys.Hint(o.keyShift, "drone_cut"));
			if (bombs > 0) list.add(new EventKeys.Hint(o.keyAttack, "bomb"));
			list.add(new EventKeys.Hint(Keys.SKILL, "goggles_off"));
			return;
		}
		if (booting) return;
		if (DOLLS.values().stream().anyMatch(d -> d.carrier == p.getId())) {
			list.add(new EventKeys.Hint(o.keyShift, "drone_toss"));
			return;
		}
		if (aimed() >= 0) list.add(new EventKeys.Hint(o.keyUse, p.getMainHandItem().isEmpty() ? "drone_carry" : "drone_hat"));
		list.add(new EventKeys.Hint(o.keyShift, "goggles"));
	}

	// ------------------------------------------------------------------ the flight

	/** After the tick of the player: the movement of the next one. */
	static void move(LocalPlayer p) {
		if (busy() && !EventView.active("drone")) {
			if (flying) {
				CRAFTS.remove(p.getId());
				Shape.become(p, null);
				Phase.rustle(p, false);
			}
			stop();
		}
		if (booting) {
			p.setDeltaMovement(0, p.getDeltaMovement().y, 0);
			if (EventView.now() - booted > 60) booting = false;
		}
		if (!flying) return;
		age++;
		Vec3 at = p.position(), went = at.subtract(last), miss = v.subtract(went);
		// What of the speed went into the wall. Only part of the last step may be missing, but the hit is as hard as the flight was fast.
		Vec3 hit = new Vec3(Math.abs(miss.x) > 0.01 ? v.x : 0, Math.abs(miss.y) > 0.01 ? v.y : 0, Math.abs(miss.z) > 0.01 ? v.z : 0);
		last = at;
		if (age > 3 && (p.horizontalCollision || p.verticalCollision)) {
			double hard = hit.length();
			if (hard > BREAKS) {
				ClientMatch.send("event", "drone_lost", Drone.CRASH);
				glitch = 1;
				v = Vec3.ZERO;
				p.setDeltaMovement(v);
				return;
			}
			if (hard > BUMPS) {
				glitch = Math.max(glitch, (float) hard);
				EventCamera.shake((float) hard);
				play(p, SoundEvents.COPPER_TRAPDOOR_CLOSE, 0.5F, 1.7F);
				for (int i = 0; i < 6; i++) p.level().addParticle(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY() + 0.2, p.getZ(), p.getRandom().nextGaussian() * 0.4, 0.3, p.getRandom().nextGaussian() * 0.4);
				// It springs off a little instead of sticking to the wall.
				v = v.subtract(hit.scale(1.3));
			} else v = went;
		}
		push();
		// Where there is no ground yet, it has to wait.
		Vec3 ahead = at.add(v.scale(14));
		loading = !p.level().getChunkSource().hasChunk(Mth.floor(ahead.x) >> 4, Mth.floor(ahead.z) >> 4) || !p.level().getChunkSource().hasChunk(Mth.floor(at.x) >> 4, Mth.floor(at.z) >> 4);
		if (loading) v = v.multiply(0.75, 1, 0.75);
		if (v.lengthSqr() < 1e-5) v = Vec3.ZERO;
		p.setDeltaMovement(v);
		p.setOnGround(false);
		p.fallDistance = 0;
		if (age % 2 == 0) ClientMatch.send("event", "drone_tilt", Math.floorMod(Math.round(yaw * 1024 / 360), 1024) | Math.round((Math.clamp(pitch, -90, 90) + 90) * 1023 / 180) << 10 | Math.floorMod(Math.round(rolled * 1024 / 360), 1024) << 20);
	}

	/**
	 * What motors, weight and air do to the drone within a tick. The motors push along the drone and not along the ground: whoever
	 * leans into a curve is pulled around it, and whoever is upside down falls. Nothing stops at once.
	 */
	private static void push() {
		Vec3 nose = axis(0, 0, -1), top = axis(0, 1, 0), right = axis(1, 0, 0);
		boolean forward = raw.forward() && !raw.backward(), brake = raw.backward() && !raw.forward(), up = raw.jump() && !raw.shift(), cut = raw.shift() && !raw.jump();
		gas += ((forward ? 1 : 0) - gas) * 0.35F;
		v = v.add(0, -GRAVITY, 0);
		// The flight controller keeps the height by itself, as long as the drone is more or less the right way up.
		if (!cut) v = v.add(0, GRAVITY * Math.clamp(top.y / 0.35, -0.15, 1), 0).add(new Vec3(right.x, 0, right.z).scale(GRAVITY * right.dot(top.multiply(1, 0, 1))));
		// After a trick it catches itself, but whoever looks down wants to dive.
		if (!cut && v.y < 0 && top.y > 0.5) v = v.multiply(1, 0.86, 1);
		v = v.add(nose.scale(GAS * gas));
		if (up) v = v.add(top.scale(PUNCH));
		// Falling without the motors ends in a bump, not in a wreck.
		if (cut && !forward && top.y > 0.3) v = v.multiply(1, 0.97, 1);
		if (EventView.calm() && raw.left() != raw.right()) v = v.add(right.scale(raw.right() ? SIDE : -SIDE));
		if (brake) v = v.multiply(0.91, 0.95, 0.91).add(new Vec3(nose.x, 0, nose.z).scale(-GAS * 0.4));
		else if (!forward && !up && !cut && top.y > 0.3 && steady > 0.4F) v = v.multiply(0.965, 0.95, 0.965);
		v = v.subtract(right.scale(v.dot(right) * 0.03));
		v = v.scale(1 - AIR - WIND * Math.min(4, v.length()));
	}

	private static Vec3 axis(float x, float y, float z) {
		return new Vec3(ATTITUDE.transform(new Vector3f(x, y, z)));
	}

	private static void attitude(Quaternionf q, float yaw, float pitch, float roll) {
		q.rotationYXZ((float) Math.toRadians(180 - yaw), (float) Math.toRadians(-pitch), (float) Math.toRadians(roll));
	}

	/** Every frame, because nothing may lie between the mouse and the picture. */
	private static void steer(LocalPlayer p, float seconds) {
		// Something else has turned the player, for example the server.
		if (Math.abs(Mth.wrapDegrees(p.getYRot() - yaw)) > 0.01F || Math.abs(p.getXRot() - pitch) > 0.01F) attitude(ATTITUDE, p.getYRot(), p.getXRot(), rolled);
		boolean calm = EventView.calm();
		float share = 1 - (float) Math.exp(-seconds * 22), x = mouseX * share, y = mouseY * share;
		mouseX -= x;
		mouseY -= y;
		// A flick of the mouse is enough for a flip, small movements stay exact.
		float quick = Math.abs(y) / Math.max(0.001F, seconds);
		if (!calm) y *= 1 + 1.4F * Math.clamp((quick - 120) / 500, 0, 1);
		if (quick > 90) steady = Math.min(steady, 0);

		float lean = Math.abs(rolled), body = calm ? 0 : Math.clamp((lean - 20) / 40, 0, 1);
		// Level it turns like a head, on its side around itself.
		ATTITUDE.rotateLocalY((float) Math.toRadians(-x * (1 - body)));
		ATTITUDE.rotateY((float) Math.toRadians(-x * body));
		ATTITUDE.rotateX((float) Math.toRadians(-y));

		boolean keys = !calm && raw.left() != raw.right();
		spin += ((keys ? raw.right() ? SPIN : -SPIN : 0) - spin) * (1 - (float) Math.exp(-seconds * 11));
		if (Math.abs(spin) > 60) steady = Math.min(steady, 0);
		steady += seconds;
		float turn = -spin * seconds;
		if (!calm) {
			// Into the curve, but never over by the mouse alone.
			boolean deeper = rolled * -x > 0;
			turn -= x * 1.2F * (deeper ? Math.max(0, 1 - lean / 60) : 1);
			if (steady > (lean > 90 ? 0.7F : 0.25F)) {
				float level = 1 - Mth.square((float) axis(0, 0, -1).y);
				turn -= Math.clamp(rolled * 1.7F, -LEVEL, LEVEL) * level * Math.min(1, seconds);
			}
		}
		ATTITUDE.rotateZ((float) Math.toRadians(turn));
		ATTITUDE.normalize();
		read();
		if (calm) {
			pitch = Math.clamp(pitch, -88, 88);
			rolled = 0;
			attitude(ATTITUDE, yaw, pitch, 0);
		}
		p.setYRot(yaw);
		p.setXRot(pitch);
		p.yRotO = p.getYRot();
		p.xRotO = p.getXRot();
		yaw = p.getYRot();
		pitch = p.getXRot();
	}

	/** The same attitude in the three angles that the game knows. Over the top both the direction and the roll jump, but never the picture. */
	private static void read() {
		Vec3 nose = axis(0, 0, -1), top = axis(0, 1, 0);
		pitch = (float) -Math.toDegrees(Math.asin(Math.clamp(nose.y, -1, 1)));
		if (nose.horizontalDistanceSqr() > 1e-8) yaw += Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-nose.x, nose.z)) - yaw);
		Quaternionf flat = new Quaternionf();
		attitude(flat, yaw, pitch, 0);
		Vec3 right0 = new Vec3(flat.transform(new Vector3f(1, 0, 0))), top0 = new Vec3(flat.transform(new Vector3f(0, 1, 0)));
		rolled = (float) Math.toDegrees(Math.atan2(-top.dot(right0), top.dot(top0)));
	}

	// ------------------------------------------------------------------ every tick

	static void tick(ClientLevel level) {
		LocalPlayer own = Minecraft.getInstance().player;
		DOLLS.values().removeIf(d -> ClientMatch.running > d.until);
		CRAFTS.entrySet().removeIf(e -> {
			boolean mine = own.getId() == e.getKey();
			Entity p = level.getEntity(e.getKey());
			if (p == null || !p.isAlive() || !(mine ? flying : ++e.getValue().seen < 60)) {
				if (p != null) {
					Shape.become(p, null);
					Phase.rustle(p, false);
				}
				return true;
			}
			one(p, e.getValue(), mine);
			return false;
		});
		if (flying) {
			float light = level.getMaxLocalRawBrightness(BlockPos.containing(own.getEyePosition()));
			dark += (Math.clamp((9 - light) / 5F, 0, 1) - dark) * 0.12F;
			if (EventView.get("drone") != null && EventView.get("drone").left() <= 200 && ClientMatch.running % 20 == 0) play(own, SoundEvents.NOTE_BLOCK_BIT.value(), 0.35F, 1.2F);
		}
	}

	private static void one(Entity p, Craft c, boolean mine) {
		Vec3 went = p.position().subtract(c.last);
		c.last = p.position();
		c.pace += ((float) went.length() - c.pace) * 0.4F;
		c.old.set(c.now);
		if (mine) c.goal.set(ATTITUDE);
		else if (!c.told) attitude(c.goal, p.getYRot(), 0, 0);
		c.now.slerp(c.goal, mine ? 1 : 0.6F);
		int id = p.getId();
		var rotors = HardwareView.loop(p, "drone", mine ? 0.28F + 0.14F * Math.min(1, c.pace) : 0.75F, () -> CRAFTS.containsKey(id));
		if (rotors != null) rotors.tone = 1.25F + Math.min(0.6F, c.pace * 0.35F) + (mine ? (raw.shift() ? -0.35F : 0) + 0.16F * gas + (raw.jump() ? 0.25F : 0) + 0.2F * Math.min(1, Math.abs(spin) / SPIN) : 0);
	}

	// ------------------------------------------------------------------ the picture of the pilot

	private static float partial() {
		return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
	}

	/** 1 right at the drone, 0 where the connection breaks. */
	private static float signal() {
		LocalPlayer p = Minecraft.getInstance().player;
		return p == null ? 1 : 1 - Math.clamp((float) p.position().subtract(home).horizontalDistance() / Drone.RANGE, 0, 1);
	}

	static void frame(float seconds) {
		boolean calm = EventView.calm();
		Craft c = flying ? CRAFTS.get(Minecraft.getInstance().player.getId()) : null;
		float now = EventView.now();
		glitch *= (float) Math.exp(-seconds * 4);
		wide += ((c == null || calm ? 0 : Math.min(1.3F, c.pace) * 0.07F) - wide) * (1 - (float) Math.exp(-seconds * 4));
		if (flying) steer(Minecraft.getInstance().player, seconds);
		else if (wide < 0.002F) wide = 0;
		speed += ((float) v.length() * 72 - speed) * (1 - (float) Math.exp(-seconds * 9));
		float far = 1 - signal(), weak = far < WEAK ? 0 : 0.2F + 0.8F * (far - WEAK) / (1 - WEAK);
		noise = flying ? Math.max(Math.max(1 - (now - started) / SNOW, weak * 0.85F), glitch) : broken ? 1 - (now - ended) / SNOW : 0;
		if (calm) noise = Math.min(noise, 0.5F);
	}

	static float roll() {
		return flying && own() ? rolled : 0;
	}

	static float zoom() {
		return 1 + wide;
	}

	static void pictures(List<Identifier> list) {
		if (flying && own()) list.add(Lockout.id("drone"));
		int strong = Math.clamp((int) Math.ceil(noise * 4 - 0.1F), 0, 4);
		if (strong > 0) list.add(Lockout.id("drone_static_" + strong));
	}

	private static boolean own() {
		return Minecraft.getInstance().options.getCameraType().isFirstPerson();
	}

	static CameraRig.Shot shot(LocalPlayer p, float partial) {
		if (!flying || !own()) return null;
		float lens = ClientOptions.get().cameraEvents ? LENS : Minecraft.getInstance().options.fov().get();
		return new CameraRig.Shot(p.getEyePosition(partial), yaw, pitch, lens);
	}

	// ------------------------------------------------------------------ display

	/** The goggles in front of the eyes, above everything of the game and below everything of the event. */
	static void cover(Draw d) {
		float now = EventView.now();
		float w = d.width(), h = d.height();
		if (booting) {
			float down = Style.easeInOut((now - booted) / SLIDE);
			mask(d, h * (down - 1), 1);
			if (down >= 1 && (int) now / 5 % 2 == 0) d.centered(Component.translatable("event.lockout.drone.osd.start"), w / 2, h / 2 - 4, 1, SOFT);
			return;
		}
		if (flying) {
			float black = 1 - (now - started) / 5;
			if (black > 0) d.rect(0, 0, w, h, Style.alpha(0xFF000000, black));
			return;
		}
		float t = now - ended;
		if (t < 0 || t > SNOW + SLIDE) return;
		if (broken && t < SNOW) {
			d.rect(0, 0, w, h, 0xA0000000);
			if ((int) t / 3 % 3 != 2) d.centered(Component.translatable("event.lockout.drone.osd.lost"), w / 2, h / 2 - 8, 2, RED);
			return;
		}
		float up = Style.easeInOut((t - (broken ? SNOW : 0)) / SLIDE);
		if (up < 1) mask(d, -h * up, 1);
	}

	/** Black, with the soft foam at the lower edge. */
	private static void mask(Draw d, float y, float alpha) {
		float w = d.width(), h = d.height();
		d.rect(0, y, w, h, Style.alpha(0xFF050506, alpha));
		for (int i = 0; i < 10; i++) d.rect(0, y + h + i, w, 1, Style.alpha(0xFF17181C, alpha * (1 - i / 10F)));
	}

	static void draw(Draw d) {
		if (!flying) return;
		LocalPlayer p = Minecraft.getInstance().player;
		float now = EventView.now(), w = d.width(), h = d.height(), x = w / 2, in = Math.clamp((now - started - 6) / 8, 0, 1);
		if (in <= 0) return;
		int white = Style.alpha(WHITE, in), soft = Style.alpha(SOFT, in);
		EventView.Live l = EventView.get("drone");
		int left = l == null ? 0 : l.left();

		reticle(d, p, x, h / 2, soft);
		frame(d, w, h, soft);

		// ---- the data at the bottom
		float y = h - 33;
		d.centeredShadowed(Component.literal(Integer.toString(Math.round(speed))), x, y - 5, 2.4F, white);
		d.centeredShadowed(osd("speed"), x, y + 15, 0.65F, soft);
		value(d, x - 48, y, Math.round(height(p)) + " m", "height", white, soft);
		value(d, x - 94, y, Math.round(p.position().subtract(home).horizontalDistance()) + " m", "home", white, soft);
		arrow(d, x - 94, y - 9, p, soft);
		boolean low = left <= 200;
		int power = low && (int) now / 8 % 2 == 0 ? RED : white;
		value(d, x + 48, y, Style.time(left), null, power, soft);
		battery(d, x + 48, y + 15, Math.clamp(left / 1200F, 0, 1), low ? Style.alpha(RED, in) : soft);
		boolean empty = bombs <= 0;
		float jolt = Math.max(0, 1 - (now - clicked) / 6);
		value(d, x + 94, y - 2 * jolt, "×" + bombs, "tnt", empty ? Style.alpha(RED, in) : white, soft);
		d.centeredShadowed(Component.literal("X " + p.getBlockX() + "   Y " + p.getBlockY() + "   Z " + p.getBlockZ()), x, h - 9, 0.65F, soft);

		// ---- top right
		float r = w - 10;
		int time = Math.max(0, (int) (now - started));
		Component rec = Component.empty().append(osd("rec")).append(" " + Style.time(time));
		d.right(rec, r, 10, 0.8F, white);
		if (time / 10 % 2 == 0) d.round(r - d.font.width(rec) * 0.8F - 9, 10.5F, 5, 5, 2, Style.alpha(RED, in));
		bars(d, r, 27, 1 - Math.clamp((1 - signal()) / 0.95F, 0, 1), white, soft);
		if (dark > 0.4F) d.right(osd("night"), r, 34, 0.65F, soft);

		// ---- what the pilot should know
		float line = h * 0.68F;
		if (now - noted < 50) {
			float a = Math.min(1, (50 - now + noted) / 8);
			if (!alarm || (int) (now - noted) / 6 % 2 == 0 || now - noted > 24) d.centeredShadowed(note, x, line, d.fit(note, 1.2F, w * 0.6F), Style.alpha(alarm ? RED : Style.GOLD, a));
			line -= 13;
		}
		String warn = loading && age > 10 ? "loading" : 1 - signal() > WEAK ? "weak" : low ? "battery" : empty && now - clicked < 25 ? "empty" : null;
		if (warn != null && (int) now / 7 % 3 != 2) d.centeredShadowed(osd(warn), x, line, 0.9F, Style.alpha(warn.equals("loading") ? WHITE : RED, in));
	}

	/** Down to whatever is below, in a cave as well. */
	private static double height(LocalPlayer p) {
		Vec3 at = p.position().add(0, 0.1, 0);
		var hit = p.level().clip(new ClipContext(at, at.add(0, -320, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
		return Math.max(0, at.y - hit.getLocation().y);
	}

	private static Component osd(String key) {
		return Component.translatable("event.lockout.drone.osd." + key);
	}

	private static void value(Draw d, float x, float y, String text, String label, int white, int soft) {
		d.centeredShadowed(Component.literal(text), x, y + 3, 1.25F, white);
		if (label != null) d.centeredShadowed(osd(label), x, y + 15, 0.65F, soft);
	}

	/** Crosshair of a camera, and the horizon, where it really is. */
	private static void reticle(Draw d, LocalPlayer p, float x, float y, int color) {
		d.rect(x - 0.5F, y - 5, 1, 3.5F, color);
		d.rect(x - 0.5F, y + 1.5F, 1, 3.5F, color);
		d.rect(x - 5, y - 0.5F, 3.5F, 1, color);
		d.rect(x + 1.5F, y - 0.5F, 3.5F, 1, color);
		float rise = Math.clamp(-p.getViewXRot(partial()) * 1.1F, -48, 48);
		var pose = d.g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.rotate((float) Math.toRadians(rolled));
		int thin = Style.alpha(color, 0.75F);
		for (int side = -1; side <= 1; side += 2) {
			float from = side < 0 ? -58 : 26;
			d.rect(from, rise - 0.5F, 32, 1, thin);
			d.rect(side < 0 ? -26 : 25, rise - 0.5F, 1, 4, thin);
		}
		pose.popMatrix();
	}

	private static void frame(Draw d, float w, float h, int color) {
		float mx = w * 0.27F, my = h * 0.2F, long_ = 12;
		int thin = Style.alpha(color, 0.6F);
		for (int i = 0; i < 4; i++) {
			float x = i % 2 == 0 ? mx : w - mx, y = i < 2 ? my : h - my;
			d.rect(i % 2 == 0 ? x : x - long_, i < 2 ? y : y - 1, long_, 1, thin);
			d.rect(i % 2 == 0 ? x : x - 1, i < 2 ? y : y - long_, 1, long_, thin);
		}
	}

	/** Points to the own body. */
	private static void arrow(Draw d, float x, float y, LocalPlayer p, int color) {
		Vec3 way = home.subtract(p.position());
		if (way.horizontalDistance() < 3) return;
		var pose = d.g.pose();
		pose.pushMatrix();
		pose.translate(x, y + 3);
		pose.rotate((float) Math.toRadians(Mth.wrapDegrees(Math.toDegrees(Math.atan2(-way.x, way.z)) - p.getViewYRot(partial()))));
		for (int i = 0; i < 5; i++) d.rect(-0.5F - i * 0.75F, -4 + i * 1.5F, 1 + i * 1.5F, 1.5F, color);
		pose.popMatrix();
	}

	private static void battery(Draw d, float x, float y, float full, int color) {
		d.frame(x - 11, y, 21, 7, color);
		d.rect(x + 10, y + 2, 1.5F, 3, color);
		d.rect(x - 9, y + 2, 17 * full, 3, color);
	}

	private static void bars(Draw d, float right, float bottom, float good, int white, int soft) {
		for (int i = 0; i < 5; i++) {
			float high = 2 + i * 1.5F;
			d.rect(right - 19 + i * 4, bottom - high, 3, high, i < Math.ceil(good * 5) ? white : Style.alpha(soft, 0.3F));
		}
		d.right(osd("signal"), right - 23, bottom - 6, 0.65F, soft);
	}

	// ------------------------------------------------------------------ what everybody else sees

	public static void extract(Entity entity, EntityRenderState state) {
		if (!(state instanceof AvatarRenderState body)) return;
		Doll doll = DOLLS.isEmpty() ? null : DOLLS.get(entity.getId());
		if (doll == null) {
			state.setData(GEAR, null);
			return;
		}
		state.setData(GEAR, new Gear(doll.remote, state.ageInTicks));
		if (!doll.remote) return;
		HardwareView.empty(body);
		if (doll.carrier < 0 || !(entity.level().getEntity(doll.carrier) instanceof Player by)) return;
		// Exactly on the head of whoever carries it, not where the server had it a moment ago.
		float partial = partial();
		Vec3 at = by.getPosition(partial);
		state.x = at.x;
		state.y = at.y + by.getBbHeight() - 0.55;
		state.z = at.z;
		body.bodyRot = Mth.rotLerp(partial, by.yBodyRotO, by.yBodyRot);
		body.yRot = 0;
		body.isPassenger = true;
	}

	public static void model(Model<?> model, Object state) {
		if (!(state instanceof AvatarRenderState body) || !(model instanceof PlayerModel m)) return;
		Gear g = body.getData(GEAR);
		if (g == null || !g.remote) return;
		// Both thumbs are busy, and the head follows what only the goggles show.
		float sway = EventView.calm() ? 0 : Mth.sin(g.time * 0.11F);
		m.rightArm.setRotation(-0.95F + 0.03F * Mth.sin(g.time * 0.7F), -0.42F, 0);
		m.leftArm.setRotation(-0.95F + 0.03F * Mth.sin(g.time * 0.9F), 0.42F, 0);
		m.head.yRot += sway * 0.16F;
		m.head.xRot = 0.05F + 0.07F * Mth.sin(g.time * 0.073F);
		m.head.zRot = sway * 0.09F;
	}

	/** Goggles in front of the eyes, and the remote control in both hands. */
	private static final class Goggles extends RenderLayer<AvatarRenderState, PlayerModel> {
		Goggles(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
			super(parent);
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, float yRot, float xRot) {
			Gear g = state.getData(GEAR);
			if (g == null || state.isInvisible) return;
			PlayerModel model = getParentModel();
			pose.pushPose();
			model.root().translateAndRotate(pose);
			if (g.remote) {
				pose.pushPose();
				pose.translate(0, 8.1F / 16, -8.4F / 16);
				pose.rotate(Axis.XP.rotationDegrees(24));
				out.submitCustomGeometry(pose, World3D.solid(), (p, to) -> {
					box(p, to, -3.4F, -0.8F, -1.8F, 3.4F, 0.8F, 1.8F, 0x2B2E35, light);
					box(p, to, -2.2F, -2, -0.4F, -1.6F, -0.8F, 0.2F, 0xD6D9DE, light);
					box(p, to, 1.6F, -2, -0.4F, 2.2F, -0.8F, 0.2F, 0xD6D9DE, light);
					box(p, to, -0.6F, -1, -1, 0.6F, -0.8F, 0.4F, 0xFF7A1A, light);
					box(p, to, -0.3F, -0.6F, -5.4F, 0.3F, 0, -1.8F, 0x17181C, light);
				});
				pose.popPose();
			}
			model.head.translateAndRotate(pose);
			boolean blink = ((int) g.time / 12 & 1) == 0;
			out.submitCustomGeometry(pose, World3D.solid(), (p, to) -> {
				// Strap, housing, front, a light and two antennas.
				box(p, to, -4.7F, -5.2F, -4.2F, 4.7F, -3.6F, 4.7F, 0x17181C, light);
				box(p, to, -4.5F, -6, -6.6F, 4.5F, -2, -4.2F, 0x30343C, light);
				box(p, to, -3.9F, -5.4F, -6.9F, 3.9F, -2.6F, -6.6F, 0x0B0C0F, light);
				box(p, to, -3.9F, -2.9F, -7, 3.9F, -2.6F, -6.9F, 0xFF7A1A, LightCoordsUtil.FULL_BRIGHT);
				box(p, to, 2.9F, -5.2F, -7, 3.4F, -4.7F, -6.9F, blink ? 0x4CFF6A : 0x174D22, LightCoordsUtil.FULL_BRIGHT);
				box(p, to, -4.2F, -9, -5.6F, -3.7F, -6, -5.1F, 0x17181C, light);
				box(p, to, 3.7F, -9, -5.6F, 4.2F, -6, -5.1F, 0x17181C, light);
			});
			pose.popPose();
		}
	}

	/** In pixels, like every model. */
	private static void box(PoseStack.Pose p, VertexConsumer to, float x0, float y0, float z0, float x1, float y1, float z1, int color, int light) {
		float s = 1 / 16F;
		x0 *= s; y0 *= s; z0 *= s; x1 *= s; y1 *= s; z1 *= s;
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

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float partial) {
		if (CRAFTS.isEmpty()) return;
		Minecraft client = Minecraft.getInstance();
		float time = Util.getMillis() % 100000 / 50F;
		CRAFTS.forEach((id, c) -> {
			if (!(client.level.getEntity(id) instanceof Player p) || p == client.player && own()) return;
			Vec3 at = p.getPosition(partial).add(0, 0.2, 0);
			int light = LightCoordsUtil.getLightCoords(client.level, BlockPos.containing(at));
			pose.pushPose();
			pose.translate(at.x - camera.x, at.y - camera.y + (EventView.calm() ? 0 : Mth.sin(time * 0.13F) * 0.02F), at.z - camera.z);
			// Forward is +z from here on.
			pose.rotate(new Quaternionf(c.old).slerp(c.now, partial).rotateY((float) Math.PI));
			// The camera sits at an angle, so whoever is fast flies with the nose down.
			pose.rotate(Axis.XP.rotationDegrees(24 * Math.min(1, c.pace)));
			out.submitCustomGeometry(pose, World3D.solid(), (q, to) -> hull(q, to, light, time));
			for (int i = 0; i < 4; i++) {
				float x = i % 2 == 0 ? 5.6F : -5.6F, z = i < 2 ? 5.6F : -5.6F;
				pose.pushPose();
				pose.translate(x / 16, 1.9F / 16, z / 16);
				pose.rotate(Axis.YP.rotationDegrees((i == 0 || i == 3 ? 1 : -1) * (time * 97 + i * 40)));
				out.submitCustomGeometry(pose, World3D.solid(), (q, to) -> {
					box(q, to, -4, -0.1F, -0.4F, 4, 0.1F, 0.4F, 0x3A3F49, light);
					box(q, to, -4, -0.12F, -0.4F, -3.2F, 0.12F, 0.4F, 0xFF7A1A, light);
					box(q, to, 3.2F, -0.12F, -0.4F, 4, 0.12F, 0.4F, 0xFF7A1A, light);
				});
				pose.popPose();
			}
			pose.popPose();
			if (p.distanceTo(client.player) < 48) World3D.label(pose, out, camera, at.add(0, 0.62, 0), p.getDisplayName(), 0.02F, 0xFFFFFFFF);
		});
	}

	private static void hull(PoseStack.Pose p, VertexConsumer to, int light, float time) {
		box(p, to, -1.9F, -1, -3.4F, 1.9F, 0.9F, 3.4F, 0x2B2E35, light);
		box(p, to, -1.5F, 0.9F, -2.6F, 1.5F, 1.9F, 1.6F, 0x464B56, light);
		box(p, to, -0.5F, 1.9F, -2.4F, 0.5F, 2, 1.4F, 0xFF7A1A, light);
		// The camera at the front.
		box(p, to, -1.1F, -0.8F, 3.4F, 1.1F, 1, 4.6F, 0x17181C, light);
		box(p, to, -0.6F, -0.4F, 4.6F, 0.6F, 0.6F, 4.8F, 0x3FA7E0, LightCoordsUtil.FULL_BRIGHT);
		for (int i = 0; i < 4; i++) {
			float x = i % 2 == 0 ? 1 : -1, z = i < 2 ? 1 : -1;
			// Arms out of steps: blocks do not have diagonals either.
			for (int k = 0; k < 4; k++) box(p, to, x * (1.9F + k) - 0.6F, -0.4F, z * (1.9F + k) - 0.6F, x * (1.9F + k) + 0.6F, 0.5F, z * (1.9F + k) + 0.6F, 0x1E2026, light);
			box(p, to, x * 5.6F - 0.9F, -0.6F, z * 5.6F - 0.9F, x * 5.6F + 0.9F, 1.7F, z * 5.6F + 0.9F, 0x464B56, light);
			boolean on = i < 2 || (int) time / 10 % 2 == 0;
			box(p, to, x * 5.6F - 0.5F, -1.1F, z * 5.6F - 0.5F, x * 5.6F + 0.5F, -0.6F, z * 5.6F + 0.5F, i < 2 ? 0x54FF7A : on ? 0xFF3A2E : 0x5A1612, LightCoordsUtil.FULL_BRIGHT);
			box(p, to, x * 2.2F - 0.3F, -2.6F, z * 1.8F - 0.3F, x * 2.2F + 0.3F, -1, z * 1.8F + 0.3F, 0x1E2026, light);
		}
	}
}
