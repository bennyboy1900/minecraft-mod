package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.events.Hero;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Who is which hero, how the new skin grows over the old one, and what the body does right now. */
public final class HeroView {
	/** Everything the pictures need to know about one player. */
	static final class Figure {
		final UUID id;
		Hero hero;
		/** When the change begins, and when it goes back. */
		float since, gone = -1;
		int entity = -1;
		String act = "";
		float actSince = -100, actTicks;
		/** During a hard hit the picture stands still for a moment. */
		float stopSince = -100, stopTicks;
		String mode = "";
		Vec3 anchor;
		float modeSince = -100;
		Vec3 before = Vec3.ZERO, way = Vec3.ZERO, seen;
		boolean ground = true;
		int air, still;
		float phase, phaseBefore, landed = -100, landHard, fell;
		float wall;
		float[] shown;
		float shownAt;
		/** How fast the parts of the body are on their way to where they should be. */
		final float[] speed = new float[HeroPose.SIZE];
		/** What was seen last, and what is still left of it since the body began to do something else. */
		float[] out, rest;
		float outAt = -100, restSince = -100, restLong;
		String doing = "";
		/** How much it runs and how fast, and how much it speeds up. */
		float moves, hurry, push, wet, stroke, strokeBefore;
		/** From the space of the model to the world around the camera, as it was drawn last. */
		final Matrix4f place = new Matrix4f();
		Vec3 placeCamera = Vec3.ZERO;
		float placed = -100;
		HeroBody.Rig rig;
		float scale = 1;
		/** The cape: angle and speed of each piece. */
		final float[] cape = new float[7], capeBefore = new float[7], capeSpeed = new float[7];
		float capeSide, capeSideBefore, capeSideSpeed;
		final Deque<Ghost> ghosts = new ArrayDeque<>();
		float night = -100, nightUntil = -100, fire = -100, fireUntil = -100, swarm = -100, swarmUntil = -100, slime = -100, slimeUntil = -100, slimeWide, frozen = -100, frozenUntil = -100, parry = -100, ulti = -100;
		int flurry;

		Figure(UUID id) {
			this.id = id;
		}

		/** 0 the own skin, 1 the hero. */
		float grown(float now) {
			if (gone >= 0) return 1 - Style.easeInOut((now - gone) / BACK);
			return Math.clamp((now - since) / Hero.CHANGE, 0, 1);
		}

		boolean awake(float now) {
			return gone < 0 && now >= since + Hero.CHANGE;
		}

		boolean is(Hero h) {
			return hero == h;
		}

		boolean acts(String name, float now) {
			return act.equals(name) && now < actSince + actTicks;
		}

		boolean flies() {
			return mode.startsWith("fly");
		}

		boolean slimy(float now) {
			return now < slimeUntil;
		}

		boolean swarms(float now) {
			return now < swarmUntil;
		}

		/** The clock of the act, which a hard hit holds for a moment. */
		float age(float now) {
			if (now < stopSince + stopTicks) return Math.max(0, stopSince - actSince);
			return now - actSince - (stopSince > actSince ? stopTicks : 0);
		}
	}

	/** A picture of a body that stays behind. */
	record Ghost(Vec3 at, float yaw, float[] pose, float headYaw, float headPitch, float scale, float since) {
	}

	/** What one frame of a player looks like. */
	private static final class Look {
		Figure figure;
		float now, grown;
		HeroBody.Rig rig;
		boolean plain;
	}

	private record Shake(float since, float ticks) {
	}

	record Grip(int by, double r, double u, double f, float tilt, float spin, float since, float until, boolean hand, boolean eaten) {
	}

	private static final int BACK = 24;
	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:hero");
	private static final RenderStateDataKey<Vec3> TURN = RenderStateDataKey.create(() -> "lockout:hero_grip");
	private static final Map<UUID, Figure> FIGURES = new HashMap<>();
	private static final Map<Integer, Shake> SHAKES = new HashMap<>();
	static final Map<Integer, Grip> GRIPS = new HashMap<>();
	/** Nothing of them is drawn any more, not even what they wear. */
	private static final Map<Integer, Float> GONE = new HashMap<>();
	/** When somebody who is eaten is taken to the mouth, and when the teeth close behind them. As in VenomKit. */
	static final int LIFT = 9, FEED = 26, BITE = 36;
	private static final Map<Hero, PlayerSkin> SKINS = new HashMap<>();
	private static int energy;
	private static boolean lottery;
	private static volatile boolean small;

	private HeroView() {
	}

	static void clear() {
		FIGURES.clear();
		SHAKES.clear();
		GRIPS.clear();
		GONE.clear();
		energy = 0;
		lottery = false;
		small = false;
		var player = Minecraft.getInstance().player;
		if (player != null) dev.lockout.events.Phase.ghost(player, 0);
		HeroMotion.clear();
		HeroCamera.clear();
		HeroEffects.clear();
		HeroHud.clear();
	}

	static Identifier texture(Hero hero) {
		return Lockout.id("textures/entity/hero/" + hero.key() + ".png");
	}

	static Identifier order(Hero hero) {
		return Lockout.id("textures/entity/hero/" + hero.key() + "_order.png");
	}

	// ------------------------------------------------------------------ who

	private static EventView.Live event() {
		for (EventView.Live l : EventView.live()) if (l.id().startsWith("hero_")) return l;
		return null;
	}

	public static boolean any() {
		return !FIGURES.isEmpty();
	}

	static boolean lottery() {
		return lottery;
	}

	static int energy() {
		return energy;
	}

	static Iterable<Figure> figures() {
		return FIGURES.values();
	}

	static Figure of(Entity e) {
		return e instanceof Player && !FIGURES.isEmpty() ? FIGURES.get(e.getUUID()) : null;
	}

	static Figure of(int entity) {
		ClientLevel level = Minecraft.getInstance().level;
		return level == null ? null : of(level.getEntity(entity));
	}

	static Figure own() {
		return of(Minecraft.getInstance().player);
	}

	/** The own hero once the skin has grown, as long as the event runs; or null. */
	public static Hero hero() {
		Figure f = own();
		return f != null && f.awake(EventView.now()) && ClientMatch.team >= 0 ? f.hero : null;
	}

	/** The skin everybody sees, also in the own hand and in the inventory. The real one is only asked for something else, never changed. */
	public static PlayerSkin skin(Player player, PlayerSkin real) {
		if (FIGURES.isEmpty()) return real;
		Figure f = FIGURES.get(player.getUUID());
		if (f == null || f.hero == null || f.grown(EventView.now()) < 0.5F) return real;
		return SKINS.computeIfAbsent(f.hero, h -> new PlayerSkin(new ClientAsset.ResourceTexture(Lockout.id("entity/hero/" + h.key())), null, null, PlayerModelType.WIDE, true));
	}

	private static void read() {
		EventView.Live live = event();
		float now = EventView.now();
		if (live != null && live.started()) {
			CompoundTag heroes = live.data().getCompoundOrEmpty("heroes");
			lottery = live.data().getBooleanOr("lottery", false);
			for (String key : heroes.keySet()) {
				CompoundTag t = heroes.getCompoundOrEmpty(key);
				Hero hero = Hero.of(t.getIntOr("hero", -1));
				if (hero == null) continue;
				UUID id;
				try {
					id = UUID.fromString(key);
				} catch (IllegalArgumentException e) {
					continue;
				}
				Figure f = FIGURES.computeIfAbsent(id, Figure::new);
				f.hero = hero;
				f.gone = -1;
				f.since = live.begin() + t.getIntOr("since", 0);
			}
			return;
		}
		// The event is over: the old skin comes back in the same way.
		for (Figure f : FIGURES.values()) if (f.gone < 0) {
			f.gone = now;
			f.mode = "";
			f.act = "";
			f.ghosts.clear();
			f.slimeUntil = f.swarmUntil = f.nightUntil = f.fireUntil = f.frozenUntil = -100;
			if (f == own()) {
				dev.lockout.events.Phase.ghost(Minecraft.getInstance().player, 0);
				HeroMotion.clear();
				HeroCamera.clear();
				HeroHud.clear();
				energy = 0;
			}
			HeroEffects.clear();
			GRIPS.clear();
		GONE.clear();
		}
		FIGURES.values().removeIf(f -> now > f.gone + BACK);
	}

	// ------------------------------------------------------------------ messages

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		if (!what.startsWith("hero_")) return false;
		int id = tag.getIntOr("entity", -1), ticks = tag.getIntOr("ticks", 0);
		Figure f = of(id);
		LocalPlayer own = Minecraft.getInstance().player;
		boolean mine = id == own.getId();
		switch (what) {
			case "hero_act" -> {
				if (f != null) act(f, tag.getStringOr("act", ""), ticks, now);
			}
			case "hero_flurry" -> {
				if (f == null) return true;
				boolean left = tag.getBooleanOr("left", false);
				act(f, left ? "flurry_l" : "flurry_r", 4, now);
				f.flurry++;
			}
			case "hero_energy" -> energy = tag.getIntOr("value", 0);
			case "hero_ulti" -> {
				if (f != null) f.ulti = now;
				if (mine) {
					energy = 0;
					HeroHud.ulti(now);
				}
			}
			case "hero_mode" -> {
				if (f == null || mine) return true;
				mode(f, tag.getStringOr("mode", ""), at, now);
			}
			case "hero_stop" -> {
				float hard = tag.getFloatOr("hard", 0.5F);
				if (f != null) {
					f.stopSince = now;
					f.stopTicks = ticks;
				}
				int other = tag.getIntOr("other", -1);
				if (other >= 0) {
					SHAKES.put(other, new Shake(now, ticks + 3));
					if (f != null) HeroEffects.impact(f, other, ticks, now);
				}
				if (mine || other == own.getId()) {
					// Only what is really hard moves the picture. Their fists are heavy enough to see, and the small one hits all the time.
					boolean light = ticks < 3 || f != null && (f.hero == Hero.SUPERMAN || f.hero == Hero.ANT);
					if (!light) EventCamera.tremble(0.2F + Math.min(0.5F, hard * 0.03F));
					HeroCamera.punch(light ? 0 : ticks);
				}
			}
			case "hero_grip" -> {
				int other = tag.getIntOr("other", -1);
				if (ticks <= 0) GRIPS.remove(other);
				else {
					Grip old = GRIPS.get(other);
					GRIPS.put(other, new Grip(id, tag.getDoubleOr("r", 0), tag.getDoubleOr("u", 0), tag.getDoubleOr("f", 0), tag.getFloatOr("tilt", 0), tag.getFloatOr("spin", 0), old == null ? now : old.since, now + ticks, tag.getBooleanOr("hand", false), tag.getBooleanOr("eaten", false)));
				}
			}
			case "hero_gone" -> GONE.put(tag.getIntOr("other", -1), now + ticks);
			case "hero_ghost" -> dev.lockout.events.Phase.ghost(own, tag.getIntOr("ghost", 0));
			case "hero_night" -> {
				if (f == null) return true;
				if (now > f.nightUntil) f.night = now;
				f.nightUntil = now + ticks;
			}
			case "hero_fire" -> {
				if (f == null) return true;
				f.fire = now;
				f.fireUntil = now + ticks;
			}
			case "hero_swarm" -> {
				if (f == null) return true;
				if (ticks > 0) {
					f.swarm = now;
					f.swarmUntil = now + ticks;
				} else f.swarmUntil = Math.min(f.swarmUntil, now + 6);
			}
			case "hero_slime" -> {
				if (f == null) return true;
				if (now > f.slimeUntil) f.slime = now;
				f.slimeWide = tag.getFloatOr("r", 1.6F);
				f.slimeUntil = now + ticks;
			}
			case "hero_frozen" -> {
				if (f == null) return true;
				if (ticks > 0) f.frozen = now;
				f.frozenUntil = now + ticks;
			}
			case "hero_parry" -> {
				if (f != null) f.parry = now;
				if (mine) EventCamera.tremble(0.4F);
			}
			default -> {
				return HeroMotion.accept(what, tag, at, now) || HeroCamera.accept(what, tag, at, now) || HeroHud.accept(what, tag, at, now) || HeroEffects.accept(what, tag, at, now);
			}
		}
		return true;
	}

	static void act(Figure f, String clip, int ticks, float now) {
		// Whoever still turns must not jump back.
		if (f.stopSince + f.stopTicks < now) f.stopSince = -100;
		f.act = clip.equals("none") ? "" : clip;
		f.actSince = now;
		f.actTicks = ticks;
	}

	static void mode(Figure f, String mode, Vec3 anchor, float now) {
		if (!mode.equals(f.mode)) f.modeSince = now;
		if (f.mode.equals("swing") && f.anchor != null) HeroEffects.loose(f, f.anchor, now);
		f.mode = mode;
		f.anchor = anchor;
	}

	// ------------------------------------------------------------------ every tick

	static void tick(ClientLevel level, float now) {
		read();
		if (FIGURES.isEmpty()) return;
		SHAKES.values().removeIf(s -> now > s.since + s.ticks);
		GRIPS.values().removeIf(g -> now > g.until);
		GONE.values().removeIf(until -> now > until);
		for (AbstractClientPlayer p : level.players()) {
			Figure f = of(p);
			if (f != null) follow(f, p, now);
		}
		HeroEffects.tick(level, now);
		small = hero() == Hero.ANT && own().scale < 0.7F;
	}

	/** Speed, steps and landings of a body, all taken from where it really was. */
	private static void follow(Figure f, AbstractClientPlayer p, float now) {
		Vec3 at = p.position();
		if (f.entity != p.getId() || f.seen == null || f.seen.distanceTo(at) > 12) {
			f.entity = p.getId();
			f.seen = at;
			f.way = Vec3.ZERO;
		}
		f.scale = p.getScale();
		f.before = f.way;
		Vec3 step = at.subtract(f.seen);
		f.way = f.way.lerp(step, p == Minecraft.getInstance().player ? 0.6 : 0.4);
		f.seen = at;
		// The game does not know that quick feet stand on water.
		boolean ground = p.onGround() || p.isPassenger() || f.is(Hero.FLASH) && f.way.horizontalDistance() > 0.25 && onWater(p);
		f.wet = Math.clamp(f.wet + (ground ? -0.34F : p.isInWater() || p.isInLava() ? 0.25F : -0.12F), 0, 1);
		f.strokeBefore = f.stroke;
		f.stroke += 0.2F + (float) Math.min(0.2, f.way.length() * 0.9);
		if (!ground) {
			f.air++;
			f.fell = Math.max(f.fell, (float) -f.way.y);
		} else {
			if (!f.ground && (f.air > 5 || f.fell > 0.3F)) {
				f.landed = now;
				f.landHard = Math.clamp(f.fell * 1.1F, 0.25F, 1);
				HeroEffects.landed(f, p, now);
			}
			f.air = 0;
			f.fell = 0;
		}
		f.ground = ground;
		double pace = f.way.horizontalDistance();
		Vec3 front = Vec3.directionFromRotation(0, p.yBodyRot);
		f.push = Mth.lerp(0.3F, f.push, (float) f.way.subtract(f.before).dot(front));
		f.still = pace < 0.02 && ground ? f.still + 1 : 0;
		f.phaseBefore = f.phase;
		// Short legs step more often, but nobody can see more than half a turn at once.
		float steps = (float) Math.min(1.75, pace * 2.5 / Math.pow(Math.max(0.3, f.scale), 0.8));
		if (f.mode.equals("climb")) steps = (float) Math.min(1.2, f.way.length() * 3.4);
		f.phase += steps;
		// Every piece of the cape hangs on the one above and comes a little later.
		if (f.is(Hero.BATMAN) || f.is(Hero.SUPERMAN)) cape(f, p, now);
		if (f.is(Hero.FLASH) && f.awake(now)) {
			boolean fast = pace > 0.32 || now < f.actSince + f.actTicks && f.act.startsWith("flurry");
			if (fast && f.shown != null) f.ghosts.addLast(new Ghost(at, p.yBodyRot, f.shown.clone(), Mth.wrapDegrees(p.getYHeadRot() - p.yBodyRot), p.getXRot(), f.scale, now));
		}
		while (!f.ghosts.isEmpty() && (f.ghosts.size() > 5 || now > f.ghosts.peekFirst().since + 6)) f.ghosts.removeFirst();
	}

	/** Feet on the surface and not under it. */
	private static boolean onWater(AbstractClientPlayer p) {
		var low = net.minecraft.core.BlockPos.containing(p.getX(), p.getY() - 0.3, p.getZ());
		var high = net.minecraft.core.BlockPos.containing(p.getX(), p.getY() + 0.4, p.getZ());
		return !p.level().getFluidState(low).isEmpty() && p.level().getFluidState(high).isEmpty();
	}

	private static void cape(Figure f, AbstractClientPlayer p, float now) {
		Vec3 ahead = Vec3.directionFromRotation(0, p.yBodyRot), side = Vec3.directionFromRotation(0, p.yBodyRot + 90);
		float forward = (float) f.way.dot(ahead), up = (float) f.way.y, across = (float) f.way.dot(side);
		if (f.flies()) {
			forward = 0.08F;
			up = 0;
		}
		float wind = Math.abs(forward) + Math.abs(up);
		for (int i = 0; i < f.cape.length; i++) {
			f.capeBefore[i] = f.cape[i];
			float goal = 4 + Math.clamp(forward * 150, -14, 84) + Math.clamp(-up * 90, -20, 120) + Mth.sin(now * (0.16F + Math.min(0.5F, wind * 0.6F)) - i * 0.9F) * (2.5F + Math.min(16, wind * 26)) * (i + 1) / 4F;
			if (i > 0) goal = f.cape[i - 1] * 0.35F + goal * 0.65F;
			f.capeSpeed[i] = (f.capeSpeed[i] + (Math.min(goal, 165) - f.cape[i]) * (0.3F - i * 0.025F)) * 0.68F;
			f.cape[i] += f.capeSpeed[i];
		}
		f.capeSideBefore = f.capeSide;
		f.capeSideSpeed = (f.capeSideSpeed + (Math.clamp(across * 90, -35, 35) + Mth.sin(now * 0.11F) * 3 - f.capeSide) * 0.2F) * 0.72F;
		f.capeSide += f.capeSideSpeed;
	}

	// ------------------------------------------------------------------ one frame of a body

	/** While it is still known who it is. */
	public static void extract(Entity entity, EntityRenderState state) {
		if (FIGURES.isEmpty()) {
			if (state.getData(LOOK) != null) state.setData(LOOK, null);
			if (state.getData(TURN) != null) state.setData(TURN, null);
			return;
		}
		float now = EventView.now();
		grip(entity, state, now);
		Figure f = of(entity);
		if (f == null || !(state instanceof AvatarRenderState avatar)) {
			state.setData(LOOK, null);
			return;
		}
		Look look = new Look();
		look.figure = f;
		look.now = now;
		look.grown = f.grown(now);
		state.setData(LOOK, look);
		if (look.grown <= 0) return;
		avatar.isCrouching = false;
		// What one wears still protects, but nobody sees it.
		if (look.grown > 0.35F) {
			avatar.headEquipment = avatar.chestEquipment = avatar.legsEquipment = avatar.feetEquipment = ItemStack.EMPTY;
			avatar.headItem.clear();
			avatar.wornHeadType = null;
			avatar.wornHeadProfile = null;
			avatar.arrowCount = avatar.stingerCount = 0;
			avatar.showCape = false;
			avatar.parrotOnLeftShoulder = avatar.parrotOnRightShoulder = null;
		}
		// Full hands: nothing else fits in there.
		if (f.acts("hulk_hold", now) || f.acts("hulk_throw", now) || f.acts("hulk_lift", now) || f.acts("flash_carry", now)) {
			avatar.rightHandItemState.clear();
			avatar.leftHandItemState.clear();
		}
		if (f.slimy(now) || f.swarms(now) && now > f.swarm + 8) {
			avatar.shadowRadius = 0;
			avatar.rightHandItemState.clear();
			avatar.leftHandItemState.clear();
		}
		look.plain = avatar.hasPose(net.minecraft.world.entity.Pose.SLEEPING) || avatar.isFallFlying || avatar.swimAmount > 0.5F || avatar.isPassenger || avatar.isAutoSpinAttack || avatar.deathTime > 0;
		if (!look.plain) {
			avatar.swimAmount = 0;
			if (f.mode.equals("climb")) turnTo(avatar, f.wall);
			else if (f.flies() || f.mode.equals("glide") || f.mode.equals("swing") || f.mode.equals("soar") || now < f.actSince + f.actTicks && f.gone < 0) turnTo(avatar, avatar.bodyRot + Mth.wrapDegrees(avatar.yRot));
		}
	}

	/** The whole body looks where it goes, not only the head. */
	private static void turnTo(LivingEntityRenderState s, float yaw) {
		float d = Mth.wrapDegrees(yaw - s.bodyRot);
		s.bodyRot += d;
		s.yRot = Mth.wrapDegrees(s.yRot - d);
	}

	/** Somebody in the grip of a hero hangs where the hand is and not where the last message left it. */
	private static void grip(Entity entity, EntityRenderState state, float now) {
		Shake shake = SHAKES.get(entity.getId());
		Grip g = GRIPS.get(entity.getId());
		Vec3 turn = null;
		if (g != null) {
			Entity by = g.by < 0 ? null : Minecraft.getInstance().level.getEntity(g.by);
			float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
			if (g.eaten && by != null) turn = eaten(entity, state, by, now - g.since, now, partial);
			else if (by != null) {
				float yaw = by.getViewYRot(partial);
				Vec3 at = by.getPosition(partial).add(Vec3.directionFromRotation(0, yaw + 90).scale(g.r)).add(0, g.u, 0).add(Vec3.directionFromRotation(0, yaw).scale(g.f));
				if (g.hand) {
					at = neck(by, entity, yaw, partial);
					if (state instanceof LivingEntityRenderState body) {
						body.bodyRot = yaw + 180;
						body.yRot = 0;
					}
				}
				float t = Math.min(1, (now - g.since) / 4);
				state.x += (at.x - state.x) * t;
				state.y += (at.y - state.y) * t;
				state.z += (at.z - state.z) * t;
			}
			if (!g.eaten) turn = new Vec3(g.tilt * Math.min(1, (now - g.since) / 5), g.spin * (now - g.since), 0);
		}
		if (shake != null) {
			float left = 1 - (now - shake.since) / shake.ticks;
			if (left > 0) {
				state.x += Mth.sin(now * 9.7F) * 0.07 * left;
				state.z += Mth.cos(now * 8.3F) * 0.07 * left;
			}
		}
		if (turn != null || state.getData(TURN) != null) state.setData(TURN, turn);
	}

	/** From the ground into both hands, up to the face and head first into the mouth. Whatever does not fit gets small on the way. @return how it is turned, and how much smaller it is */
	private static Vec3 eaten(Entity who, EntityRenderState state, Entity by, float age, float now, float partial) {
		Figure f = of(by);
		float yaw = by.getViewYRot(partial);
		Vec3 flat = Vec3.directionFromRotation(0, yaw);
		double tall = who.getBbHeight(), wide = who.getBbWidth(), long_ = Math.max(tall, wide);
		Vec3 inside = f == null || f.rig == null ? null : place(f, f.rig.head, 0, -2.6F, -1, now), lips = f == null || f.rig == null ? null : place(f, f.rig.head, 0, -2.6F, -6, now);
		if (inside == null || lips == null) {
			inside = by.getPosition(partial).add(0, by.getBbHeight() * 0.8, 0);
			lips = inside.add(flat.scale(by.getBbWidth() * 0.5));
		}
		Vec3 hands = hand(by, false, partial).lerp(hand(by, true, partial), 0.5).add(flat.scale(wide * 0.3));
		float lift = Style.easeInOut(age / LIFT), aim = Style.easeInOut((age - LIFT - 4) / (FEED - LIFT - 4)), in = Math.clamp((age - FEED) / (BITE - FEED), 0, 1);
		in *= in;
		float small = (float) Mth.lerp(in, 1, Math.min(0.45, by.getBbHeight() * 0.16 / Math.max(wide, tall * 0.5)));
		Vec3 out = lips.subtract(inside).normalize(), before = lips.add(out.scale(long_ * 0.5 + 0.1));
		Vec3 middle = new Vec3(state.x, state.y + tall * 0.5, state.z).lerp(hands, lift).lerp(before, aim).lerp(inside, in);
		state.x = middle.x;
		state.y = middle.y - tall * 0.5;
		state.z = middle.z;
		float fear = lift * (1 - in);
		if (state instanceof LivingEntityRenderState body) {
			body.bodyRot += Mth.wrapDegrees(yaw + 180 - body.bodyRot) * lift;
			body.yRot = Mth.sin(now * 1.1F) * 22 * fear;
			body.xRot = 0;
			body.walkAnimationPos = now * 1.3F;
			body.walkAnimationSpeed = 0.7F * fear;
		}
		// What walks on many legs goes in the way it is.
		return new Vec3(tall > wide ? -88 * aim : 0, Mth.sin(now * 0.9F) * 7 * fear, 1 - small);
	}

	/** Where somebody hangs whom a hand holds by the neck. */
	private static Vec3 neck(Entity by, Entity who, float yaw, float partial) {
		var client = Minecraft.getInstance();
		Vec3 hand = hand(by, false, partial), flat = Vec3.directionFromRotation(0, yaw);
		double wide = who.getBbWidth();
		if (by == client.player && client.options.getCameraType().isFirstPerson() && dev.lockout.client.CameraRig.shot() == null) {
			// The own hand is drawn right in front of the eyes and with a lens of its own. Behind it, on the same spot of the screen, is the neck.
			Vec3 eye = client.gameRenderer.mainCamera().position(), look = by.getViewVector(partial), off = hand.subtract(eye);
			double deep = Math.max(0.05, off.dot(look)), lens = Math.tan(Math.toRadians(client.options.fov().get() / 2.0)) / Math.tan(Math.toRadians(35));
			hand = eye.add(look.add(off.subtract(look.scale(deep)).scale(lens / deep)).scale(by.getBbHeight() * 0.55 + wide * 0.5));
		} else hand = hand.add(flat.scale(wide * 0.35));
		return hand.subtract(0, who.getBbHeight() * 0.76, 0);
	}

	private static Look look(Object state) {
		return state instanceof EntityRenderState s ? s.getData(LOOK) : null;
	}

	public static boolean is(EntityRenderState state) {
		Look look = state.getData(LOOK);
		return look != null && look.grown > 0;
	}

	/** Right after the creature has been turned to where it looks. */
	public static void pose(LivingEntityRenderState state, PoseStack pose) {
		Vec3 turn = state.getData(TURN);
		if (turn != null) {
			float middle = state.boundingBoxHeight / Math.max(0.01F, state.scale) * 0.5F;
			pose.translate(0, middle, 0);
			pose.rotate(Axis.XP.rotationDegrees((float) turn.x));
			pose.rotate(Axis.YP.rotationDegrees((float) turn.y));
			if (turn.z > 0) pose.scale((float) (1 - turn.z), (float) (1 - turn.z), (float) (1 - turn.z));
			pose.translate(0, -middle, 0);
		}
		Look look = look(state);
		if (look == null || look.grown <= 0 || look.plain) return;
		if (look.rig == null) solve(look, (AvatarRenderState) state, null);
		root(look.rig.pose, pose);
	}

	/** Turns and moves the whole body around its middle. */
	static void root(float[] p, PoseStack pose) {
		pose.translate(0, 0.95F, 0);
		pose.rotate(Axis.YP.rotationDegrees(p[HeroPose.RO + 1]));
		pose.rotate(Axis.XP.rotationDegrees(-p[HeroPose.RO]));
		pose.rotate(Axis.ZP.rotationDegrees(-p[HeroPose.RO + 2]));
		pose.translate(p[HeroPose.OF] / 16, -0.95F + (p[HeroPose.OF + 1] - HeroBody.sink(p)) / 16, -p[HeroPose.OF + 2] / 16);
	}

	/** After the game has put arms and legs in place: whatever hangs on the limbs goes with ours. */
	public static void model(Model<?> model, Object state) {
		Look look = look(state);
		if (look == null || look.grown <= 0 || !(model instanceof HumanoidModel<?> human) || !(state instanceof AvatarRenderState avatar)) return;
		if (look.rig == null || look.plain || look.rig.pose.length == 0) solve(look, avatar, human);
		else if (uses(avatar)) solve(look, avatar, human);
		set(human.rightArm, look.rig.rightPart);
		set(human.leftArm, look.rig.leftPart);
	}

	private static boolean uses(AvatarRenderState s) {
		return s.isUsingItem || s.swingAnimation > 0 || s.rightArmPose.isTwoHanded() || s.leftArmPose.isTwoHanded();
	}

	private static void set(ModelPart part, float[] at) {
		part.x = at[0];
		part.y = at[1];
		part.z = at[2];
		part.xRot = at[3];
		part.yRot = at[4];
		part.zRot = at[5];
	}

	/** Things in the hand sit behind the elbow. */
	public static void elbow(Object state, HumanoidArm arm, PoseStack pose) {
		Look look = look(state);
		if (look == null || look.rig == null) return;
		float bend = arm == HumanoidArm.RIGHT ? look.rig.right.bend() : look.rig.left.bend();
		if (Math.abs(bend) < 0.001F) return;
		pose.translate(0, 0.25F, 0);
		pose.rotate(Axis.XP.rotation(bend));
		pose.translate(0, -0.25F, 0);
	}

	private static void degrees(float[] p, int at, ModelPart part) {
		p[at] = part.xRot * Mth.RAD_TO_DEG;
		p[at + 1] = part.yRot * Mth.RAD_TO_DEG;
		p[at + 2] = part.zRot * Mth.RAD_TO_DEG;
		if (at < HeroPose.HD) p[at + 3] = 0;
	}

	private static void solve(Look look, AvatarRenderState s, HumanoidModel<?> model) {
		Figure f = look.figure;
		float[] p;
		if (look.plain) {
			// Swimming, sleeping, riding: as the game does it.
			p = new float[HeroPose.SIZE];
			if (model != null) {
				degrees(p, HeroPose.RA, model.rightArm);
				degrees(p, HeroPose.LA, model.leftArm);
				degrees(p, HeroPose.RL, model.rightLeg);
				degrees(p, HeroPose.LL, model.leftLeg);
				if (s.isPassenger) p[HeroPose.RK] = p[HeroPose.LK] = 75;
			}
			if (s.swimAmount > 0.5F && !s.isPassenger && !s.isFallFlying && !s.isAutoSpinAttack && s.deathTime <= 0) {
				// The game lays the body flat. Arms and legs of its own would stay stretched out for far too long.
				float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
				p = HeroPose.swim(Mth.lerp(partial, f.strokeBefore, f.stroke), 1);
				p[HeroPose.RO] = p[HeroPose.OF + 1] = 0;
			}
		} else {
			p = now(f, s, look.now);
			HeroPose.Clip clip = look.now < f.actSince + f.actTicks ? HeroPose.clip(f.act) : null;
			if (model != null && uses(s) && clip == null) {
				boolean both = s.isUsingItem || s.rightArmPose.isTwoHanded() || s.leftArmPose.isTwoHanded(), right = s.mainArm == HumanoidArm.RIGHT;
				if (both || right) degrees(p, HeroPose.RA, model.rightArm);
				if (both || !right) degrees(p, HeroPose.LA, model.leftArm);
				p[HeroPose.TO] *= 0.5F;
				p[HeroPose.TO + 1] = 0;
			}
			if (look.grown < 1) {
				// From the old way of standing into the new one.
				float[] old = new float[HeroPose.SIZE];
				float k = change(f, look.now, look.grown, p, old);
				HeroPose.mix(p, old, 1 - k);
			}
			if (look.now < f.stopSince + f.stopTicks) {
				p[HeroPose.OF] += Mth.sin(look.now * 11) * 0.35F;
				p[HeroPose.OF + 2] += Mth.cos(look.now * 13) * 0.35F;
			}
		}
		boolean over = f.mode.equals("ceil") && !look.plain;
		look.rig = HeroBody.rig(p, look.grown >= 0.5F ? f.hero.ordinal() : -1, over ? -s.yRot : s.yRot, over ? -s.xRot : s.xRot);
		f.rig = look.rig;
	}

	/** Each of them changes in another way. @return how much of the new pose is already there */
	private static float change(Figure f, float now, float grown, float[] p, float[] old) {
		float t = grown, wave = Mth.sin((float) Math.PI * t);
		if (f.gone >= 0) return t;
		String text = switch (f.hero) {
			case SPIDER -> "ra -80 60 40 60; la -80 -60 -40 60; to 10 0 0; pl 1; hd 20";
			case IRON -> "ra 10 0 62 6; la 10 0 -62 6; rl 0 0 14 0; ll 0 0 -14 0; to -6 0 0; hd -10; pl 1";
			case HULK -> "ra -60 -40 20 110; la -60 40 -20 110; to 54 0 0; hd 30; rl -40 0 12 60; ll -20 0 -12 50; pl 1";
			case FLASH -> "ra -40 0 10 90; la 40 0 -10 90; to 24 0 0; rl -40 0 4 60; ll 30 0 -4 40; pl 1";
			case BATMAN -> "ra -70 -50 10 110; la -70 50 -10 110; to 30 0 0; hd 30; rl -40 0 10 60; ll 0 0 -10 40; pl 1";
			case SUPERMAN -> "ra -80 -50 20 120; la -80 50 -20 120; to 6 0 0; hd 4; pl 1";
			case ANT -> "ra 0 -30 10 110; la 0 0 -10 6; to 4 0 0; hd 10; pl 1";
			default -> "ra -30 -20 50 100; la -30 20 -50 100; to 30 20 0; hd 20 30 20; rl -30 0 16 60; ll 0 0 -16 40; pl 1";
		};
		float[] act = HeroPose.full(text);
		float open = f.hero == Hero.HULK || f.hero == Hero.SUPERMAN || f.hero == Hero.BATMAN || f.hero == Hero.VENOM ? Math.clamp((t - 0.62F) * 5, 0, 1) : 0;
		if (open > 0) {
			// It bursts out of the old skin.
			float[] wide = HeroPose.full("ra -20 40 90 40; la -20 -40 -90 40; to -26 0 0; hd -24; rl 0 0 20 8; ll 0 0 -20 8; pl 1");
			HeroPose.mix(act, wide, Style.easeBack(open));
		}
		float shiver = f.hero == Hero.HULK || f.hero == Hero.VENOM ? 5 : f.hero == Hero.FLASH ? 9 : f.hero == Hero.IRON ? 2 : 0;
		act[HeroPose.TO + 2] += Mth.sin(now * (f.hero == Hero.FLASH ? 6.1F : 2.3F)) * shiver * wave;
		System.arraycopy(act, 0, old, 0, act.length);
		HeroPose.mix(old, new float[HeroPose.SIZE], 1 - Style.easeInOut(t * 5));
		return Style.easeInOut((t - 0.8F) * 5);
	}

	/** The pose of this moment: what the body does by itself, softly, and on top of it what it does on purpose. */
	static float[] now(Figure f, AvatarRenderState s, float now) {
		int hero = f.hero.ordinal();
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		Vec3 way = f.before.lerp(f.way, partial);
		double pace = way.horizontalDistance();
		float phase = Mth.lerp(partial, f.phaseBefore, f.phase), breath = Mth.sin(now * 0.09F);
		float[] goal;
		float quick = 13, runs = 0, hurry = f.hurry;
		switch (f.mode) {
			case "fly", "fly_fast" -> {
				boolean iron = f.is(Hero.IRON);
				float speed = (float) way.length();
				goal = (iron ? HeroPose.HOVER_IRON : HeroPose.HOVER_SUPER).clone();
				HeroPose.mix(goal, iron ? HeroPose.SLOW_IRON : HeroPose.SLOW_SUPER, Style.easeInOut(speed / 0.42F));
				HeroPose.mix(goal, iron ? HeroPose.FAST_IRON : HeroPose.FAST_SUPER, Style.easeInOut((speed - 0.75F) / 0.5F));
				float flat = goal[HeroPose.RO] / 82;
				// Up and down with the way, over to the side in curves.
				float climb = (float) Math.toDegrees(Math.atan2(way.y, Math.max(0.05, pace)));
				goal[HeroPose.RO] -= Math.clamp(climb, -85, 80) * Math.min(1, flat);
				goal[HeroPose.HD] += Math.clamp(climb, -85, 80) * 0.9F * Math.min(1, flat);
				float bank = lean(f, s);
				goal[HeroPose.RO + 2] += bank * (0.5F + flat);
				goal[HeroPose.OF + 1] += breath * 1.2F;
				quick = 8;
			}
			case "glide" -> {
				goal = HeroPose.GLIDE.clone();
				goal[HeroPose.RO] -= Math.clamp((float) Math.toDegrees(Math.atan2(way.y, Math.max(0.1, pace))), -60, 60) * 0.7F;
				goal[HeroPose.RO + 2] += lean(f, s) * 1.4F;
				quick = 10;
			}
			case "swing" -> {
				goal = swing(f, s, way);
				quick = 11;
			}
			case "soar" -> {
				goal = HeroPose.RISE.clone();
				HeroPose.mix(goal, HeroPose.APEX, Style.easeInOut(0.75F - (float) way.y * 1.5F));
				HeroPose.mix(goal, HeroPose.DIVE, Style.easeInOut(((float) -way.y - 0.45F) * 1.6F));
				if (HeroMotion.left(f)) goal = HeroPose.mirror(goal);
				goal[HeroPose.RO + 2] += lean(f, s) * 0.8F;
				quick = 8;
			}
			case "climb" -> goal = HeroPose.climb(phase);
			case "ceil" -> {
				goal = HeroPose.STAND[hero].clone();
				if (pace > 0.02) HeroPose.mix(goal, HeroPose.run(hero, phase, 0.4F), 0.8F);
				goal[HeroPose.TO] = 34;
				goal[HeroPose.RO + 2] = 180;
			}
			case "slide" -> goal = HeroPose.SLIDE;
			default -> {
				if (!f.ground && f.air > 2) {
					goal = HeroPose.FALL[hero].clone();
					HeroPose.mix(goal, HeroPose.JUMP[hero], Style.easeInOut((float) way.y * 3.2F + 0.45F));
					float flail = Math.clamp((float) -way.y - 0.5F, 0, 0.6F) * 18;
					goal[HeroPose.RA] += Mth.sin(now * 0.9F) * flail;
					goal[HeroPose.LA] += Mth.cos(now * 0.8F) * flail;
					if (f.wet > 0) {
						float ahead = Style.easeInOut((float) way.dot(Vec3.directionFromRotation(0, s.bodyRot)) / 0.09F);
						HeroPose.mix(goal, HeroPose.swim(Mth.lerp(partial, f.strokeBefore, f.stroke), ahead), Style.easeInOut(f.wet * 1.5F));
					}
					quick = 10;
				} else {
					goal = HeroPose.STAND[hero].clone();
					idle(f, goal, now, breath);
					runs = Math.min(1, (float) pace / 0.07F);
					hurry = Math.clamp(((float) pace - 0.12F * Math.max(0.5F, f.scale)) / (USUAL[hero] * Math.max(0.5F, f.scale)), 0, 1);
					quick = 12;
				}
			}
		}
		if (f.shown == null) {
			f.shown = goal.clone();
			f.shownAt = now;
		}
		float dt = Math.clamp((now - f.shownAt) / 20, 0, 0.2F);
		f.shownAt = now;
		for (float left = dt; left > 0; left -= 0.012F) spring(f, goal, quick, Math.min(left, 0.012F));
		f.moves = Mth.lerp(1 - (float) Math.exp(-dt * 14), f.moves, runs);
		f.hurry = Mth.lerp(1 - (float) Math.exp(-dt * 9), f.hurry, hurry);
		float[] p = f.shown.clone();
		if (f.moves > 0.02F && f.mode.isEmpty()) {
			// The steps themselves are never smoothed, otherwise quick feet would hardly move.
			HeroPose.mix(p, HeroPose.run(hero, phase, f.hurry), f.moves);
			p[HeroPose.TO] += Math.clamp(f.push * 160, -16, 14);
			p[HeroPose.RO + 2] += lean(f, s) * 0.35F * f.hurry;
		}
		// Down into the knees after a jump.
		float since = now - f.landed, long_ = 9 + 8 * f.landHard;
		if (since < long_ && f.ground && f.mode.isEmpty()) {
			float k = since < 2 ? since / 2 : 1 - Style.easeInOut((since - 2 - 4 * f.landHard) / (long_ - 2 - 4 * f.landHard));
			HeroPose.mix(p, HeroPose.LAND[hero], k * f.landHard * (pace > 0.15 ? 0.55F : 1));
		}
		String doing = f.mode;
		if (now < f.actSince + f.actTicks) {
			HeroPose.Clip clip = HeroPose.clip(f.act);
			if (clip != null) {
				if (f.act.startsWith("flurry")) {
					flurry(p, now, 0);
					doing = "flurry";
				} else {
					clip.apply(f.age(now), 1, p);
					doing = f.act + f.actSince;
				}
				if (f.act.equals("flash_phase") || f.act.equals("flash_start")) tremble(p, now);
			}
		}
		if (!doing.equals(f.doing)) {
			boolean blow = !doing.equals(f.mode);
			if (f.out != null && now - f.outAt < 3) {
				// Goes on from exactly where the body is, and forgets that bit by bit.
				f.rest = new float[HeroPose.SIZE];
				for (int i = 0; i < f.rest.length; i++) f.rest[i] = i >= HeroPose.OF ? f.out[i] - p[i] : Mth.wrapDegrees(f.out[i] - p[i]);
				f.restSince = now;
				HeroPose.Clip clip = blow ? HeroPose.clip(f.act) : null;
				// By the time it hits, nothing of the old pose may be in the way.
				f.restLong = clip == null ? 6.5F : clip.blows().isEmpty() ? 4 : Math.clamp(clip.blows().getFirst()[1], 1.1F, 3.6F);
			}
			f.doing = doing;
		}
		if (f.rest != null) {
			float t = (now - f.restSince) / f.restLong;
			if (t >= 1) f.rest = null;
			else for (int i = 0; i < p.length; i++) p[i] += f.rest[i] * (1 - Style.easeInOut(t));
		}
		f.out = p.clone();
		f.outAt = now;
		return p;
	}

	/** Fists like pistons. @param late how far behind the real ones the picture is */
	static void flurry(float[] p, float now, float late) {
		float a = Mth.sin((now - late) * 2.3F), wild = Mth.sin(now * 5.1F + late * 3);
		p[HeroPose.RA] = -88 + 7 * wild;
		p[HeroPose.RA + 1] = -9 + 6 * wild;
		p[HeroPose.RA + 2] = 4;
		p[HeroPose.RE] = 52 + 50 * a;
		p[HeroPose.LA] = -88 - 7 * wild;
		p[HeroPose.LA + 1] = 9 + 6 * wild;
		p[HeroPose.LA + 2] = -4;
		p[HeroPose.LE] = 52 - 50 * a;
		p[HeroPose.RA] += 34 * Math.max(0, a);
		p[HeroPose.LA] += 34 * Math.max(0, -a);
		p[HeroPose.TO] = 16;
		p[HeroPose.TO + 1] = 24 * a;
		p[HeroPose.RL] = 22;
		p[HeroPose.RK] = 22;
		p[HeroPose.LL] = -42;
		p[HeroPose.LK] = 48;
		p[HeroPose.PL] = 1;
	}

	/** Heavy parts come first, forearms, shins and the head swing after them. */
	private static void spring(Figure f, float[] goal, float quick, float dt) {
		for (int i = 0; i < goal.length; i++) {
			boolean end = i == HeroPose.RE || i == HeroPose.LE || i == HeroPose.RK || i == HeroPose.LK || i >= HeroPose.HD && i < HeroPose.TO;
			float w = quick * (end ? 1.25F : 1.7F), damp = end ? 0.62F : 0.86F;
			f.speed[i] += (w * w * (goal[i] - f.shown[i]) - 2 * damp * w * f.speed[i]) * dt;
			f.shown[i] += f.speed[i] * dt;
		}
	}

	private static final float[] USUAL = {0.2F, 0.16F, 0.2F, 0.55F, 0.18F, 0.2F, 0.26F, 0.2F};

	private static void tremble(float[] p, float now) {
		for (int i = 0; i < HeroPose.HD; i++) p[i] += Mth.sin(now * 17 + i * 2.3F) * 5;
		p[HeroPose.OF] += Mth.sin(now * 23) * 0.7F;
		p[HeroPose.OF + 2] += Mth.cos(now * 19) * 0.7F;
	}

	private static float lean(Figure f, AvatarRenderState s) {
		Vec3 a = f.before, b = f.way;
		double turn = a.x * b.z - a.z * b.x;
		return (float) Math.clamp(turn * 260 / Math.max(0.2, b.horizontalDistance()), -48, 48);
	}

	/** Along the rope with the whole body, the arm in line with it, and the legs lead or follow like those of somebody on a swing. */
	private static float[] swing(Figure f, AvatarRenderState s, Vec3 way) {
		Vec3 up = f.anchor == null ? new Vec3(0, 1, 0) : f.anchor.subtract(new Vec3(s.x, s.y + 1.5, s.z)).normalize(), ahead = Vec3.directionFromRotation(0, s.bodyRot + s.yRot), side = Vec3.directionFromRotation(0, s.bodyRot + s.yRot + 90);
		float back = (float) Math.toDegrees(Math.atan2(up.dot(ahead), Math.max(0.15, up.y))), over = (float) Math.toDegrees(Math.atan2(up.dot(side), Math.max(0.15, up.y)));
		boolean left = HeroMotion.left(f);
		float t = Math.clamp(back / 48, -1, 1);
		float[] goal = HeroPose.SWING.clone();
		HeroPose.mix(goal, HeroPose.SWING_DOWN, Style.easeInOut(t));
		HeroPose.mix(goal, HeroPose.SWING_UP, Style.easeInOut(-t));
		if (left) goal = HeroPose.mirror(goal);
		float ro = Math.clamp(back, -75, 75) * 0.78F, rest = Math.clamp(back, -75, 75) - ro, roll = Math.clamp(over, -60, 60) * 0.75F;
		goal[HeroPose.RO] += ro;
		goal[HeroPose.RO + 2] += roll;
		// What the body does not turn the arm has to.
		goal[left ? HeroPose.LA : HeroPose.RA] += rest;
		goal[HeroPose.HD] -= ro * 0.75F;
		goal[HeroPose.HD + 2] -= roll * 0.4F;
		return goal;
	}

	/** Nobody just stands there. */
	private static void idle(Figure f, float[] p, float now, float breath) {
		p[HeroPose.TO] += breath * 1.6F;
		p[HeroPose.RA + 2] += breath * 1.5F;
		p[HeroPose.LA + 2] -= breath * 1.5F;
		float slow = Mth.sin(now * 0.031F);
		switch (f.hero) {
			case SPIDER -> {
				p[HeroPose.TO + 1] += slow * 8;
				p[HeroPose.RL + 3] += breath * 5;
			}
			case HULK, VENOM -> {
				// Breathes with the whole body, the fingers want to do something.
				float deep = Mth.sin(now * 0.14F);
				p[HeroPose.TO] += deep * 4;
				p[HeroPose.RA] += deep * 5;
				p[HeroPose.LA] += deep * 5;
				p[HeroPose.RE] += Mth.sin(now * 0.4F) * 5;
				p[HeroPose.LE] += Mth.cos(now * 0.37F) * 5;
				if (f.hero == Hero.VENOM) p[HeroPose.HD + 2] += Mth.sin(now * 0.05F) * 9;
			}
			case FLASH -> {
				// Waiting is hard: a foot that taps, a look around, a jump on the spot.
				float t = now % 120;
				p[HeroPose.LL] -= t < 60 ? Math.max(0, Mth.sin(now * 1.5F)) * 14 : 0;
				if (t > 60 && t < 90) {
					float hop = Math.abs(Mth.sin(now * 0.7F));
					p[HeroPose.OF + 1] += hop * 2.2F;
					p[HeroPose.RA] += Mth.sin(now * 1.4F) * 14;
					p[HeroPose.LA] -= Mth.sin(now * 1.4F) * 14;
				}
			}
			case ANT -> {
				p[HeroPose.OF + 1] += Math.abs(Mth.sin(now * 0.28F)) * 1.1F;
				p[HeroPose.RA] += Mth.sin(now * 0.28F) * 6;
				p[HeroPose.LA] -= Mth.sin(now * 0.28F) * 6;
			}
			case IRON -> p[HeroPose.HD + 1] += Style.easeInOut(Mth.sin(now * 0.05F) * 3) * 8 - 4;
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ drawing

	/** @return true if the body was drawn here */
	public static boolean draw(LivingEntityRenderState state, Model<?> model, PoseStack pose, SubmitNodeCollector out, int light, int overlay, int tint, int outline) {
		Look look = look(state);
		if (look == null || look.grown <= 0 || !(state instanceof AvatarRenderState avatar)) return false;
		Figure f = look.figure;
		float now = look.now, t = look.grown;
		if (look.rig == null) solve(look, avatar, model instanceof HumanoidModel<?> human ? human : null);
		boolean shown = !avatar.isInvisible;
		if (shown) {
			f.place.set(pose.last().pose());
			f.placeCamera = Minecraft.getInstance().gameRenderer.mainCamera().position();
			f.placed = now;
		}
		if (!shown || f.slimy(now) || f.swarms(now) && now > f.swarm + 8) return true;
		// In the middle of the change skin() already answers with the new one, so the old one has to be asked for by hand.
		PlayerSkin old = real(f.id);
		boolean slim = old.model() == PlayerModelType.SLIM;
		if (t < 1) HeroBody.draw(pose, out, 0, look.rig, new HeroBody.Paint(RenderTypes.entityCutout(old.body().texturePath()), slim, light, overlay, tint, 0, 0, now, true, HeroBody.ALL));
		float swarm = f.swarms(now) ? 1 - (now - f.swarm) / 8 : 1;
		if (t < 1 || swarm < 1) {
			int seen = Math.clamp((int) (255 * Math.min(t, swarm)), 0, 255), edge = Math.min(255, seen + 14);
			int color = f.is(Hero.VENOM) ? 0xFF303648 : f.is(Hero.ANT) ? 0xFF3A2018 : f.hero.color;
			if (seen > 0) {
				HeroBody.draw(pose, out, 1, look.rig, new HeroBody.Paint(RenderTypes.entityCutoutDissolve(World3DWhite.TEXTURE, order(f.hero)), false, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color & 0xFFFFFF | edge << 24, 0.05F, 0, now, false, HeroBody.ALL));
				HeroBody.draw(pose, out, 2, look.rig, new HeroBody.Paint(RenderTypes.entityCutoutDissolve(texture(f.hero), order(f.hero)), false, light, overlay, tint & 0xFFFFFF | seen << 24, 0.09F, 0, now, true, HeroBody.ALL));
			}
		} else {
			boolean ghost = dev.lockout.events.Phase.ghosts(Minecraft.getInstance().player) && f == own() && f.is(Hero.FLASH) || f.acts("flash_phase", now);
			var type = ghost ? RenderTypes.entityTranslucent(texture(f.hero)) : outline != 0 ? RenderTypes.entityCutout(texture(f.hero), true) : RenderTypes.entityCutout(texture(f.hero));
			HeroBody.draw(pose, out, 0, look.rig, new HeroBody.Paint(type, false, light, overlay, ghost ? tint & 0xFFFFFF | 0xA0000000 : tint, 0, f.is(Hero.VENOM) ? 0.16F : 0, now, true, HeroBody.ALL));
		}
		if (t >= 1 && f.is(Hero.FLASH) && now < f.actSince + f.actTicks && f.act.startsWith("flurry")) for (int i = 1; i <= 4; i++) {
			// So many fists at once that nobody can count them.
			float[] p = look.rig.pose.clone();
			flurry(p, now, i * 0.62F);
			HeroBody.draw(pose, out, 2 + i, HeroBody.rig(p, f.hero.ordinal(), 0, 0), new HeroBody.Paint(RenderTypes.entityTranslucent(texture(f.hero)), false, light, overlay, 0xFFFFFF | (150 - i * 26) << 24, 0, 0, now, false, HeroBody.ARMS));
		}
		HeroProps.draw(f, look.rig, pose, out, light, overlay, now, Math.min(t, swarm));
		return true;
	}

	private static PlayerSkin real(UUID id) {
		var connection = Minecraft.getInstance().getConnection();
		var info = connection == null ? null : connection.getPlayerInfo(id);
		return info == null ? net.minecraft.client.resources.DefaultPlayerSkin.get(id) : info.getSkin();
	}

	/** A point of the body in the world, or null if it has not been drawn just now. */
	static Vec3 place(Figure f, Matrix4f part, float x, float y, float z, float now) {
		if (f.rig == null || Math.abs(now - f.placed) > 2) return null;
		Vector3f v = part.transformPosition(new Vector3f(x, y, z)).div(16);
		f.place.transformPosition(v);
		return new Vec3(v.x, v.y, v.z).add(f.placeCamera);
	}

	/** What lies between the turned body and the space of the model. */
	private static Matrix4f flipped() {
		return new Matrix4f().scale(-1, -1, 1).scale(0.9375F).translate(0, -1.501F, 0);
	}

	private static Matrix4f rooted(float[] p) {
		PoseStack pose = new PoseStack();
		root(p, pose);
		return new Matrix4f(pose.last().pose());
	}

	/** Where a hand or a foot was at another moment of the clip: the end of it and a piece further up. */
	static Vec3[] tip(HeroPose.Clip clip, Figure f, float age, int limb, float now) {
		if (f.rig == null || f.shown == null || Math.abs(now - f.placed) > 2) return null;
		float[] p = f.shown.clone();
		clip.apply(age, 1, p);
		HeroBody.Rig rig = HeroBody.rig(p, f.hero.ordinal(), 0, 0);
		Matrix4f model = flipped(), m = new Matrix4f(f.place).mul(new Matrix4f(model).invert()).mul(rooted(f.rig.pose).invert()).mul(rooted(p)).mul(model).scale(1 / 16F).mul(limb > 1 ? rig.foot(limb == 3) : rig.hand(limb == 1));
		Vector3f a = m.transformPosition(new Vector3f(0, 1.5F, 0)), b = m.transformPosition(new Vector3f(0, -7, 0));
		return new Vec3[]{new Vec3(a.x, a.y, a.z).add(f.placeCamera), new Vec3(b.x, b.y, b.z).add(f.placeCamera)};
	}

	/** Where the hand of somebody is. The own one sits where one sees it. */
	static Vec3 hand(Entity e, boolean left, float partial) {
		boolean first = e == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson() && dev.lockout.client.CameraRig.shot() == null;
		Figure f = of(e);
		if (first) {
			Vec3 arm = HeroArms.hand(left);
			if (arm != null) return arm;
		} else if (f != null) {
			Vec3 at = place(f, f.rig == null ? null : f.rig.hand(left), 0, 1, 0, EventView.now());
			if (at != null) return at;
		}
		Vec3 look = first ? e.getViewVector(partial) : Vec3.directionFromRotation(0, e.getViewYRot(partial)), side = Vec3.directionFromRotation(0, e.getViewYRot(partial) + (left ? -90 : 90));
		double s = e.getBbHeight() / 1.8;
		return e.getPosition(partial).add(0, first ? e.getEyeHeight() - 0.4 * s : 1.25 * s, 0).add(side.scale(0.38 * s)).add(look.scale(0.6 * s));
	}

	/** Stands in front of the camera while a hero is filmed from outside. */
	public static boolean hides(Entity entity) {
		if (GONE.containsKey(entity.getId())) return true;
		Grip g = GRIPS.get(entity.getId());
		if (g != null && g.eaten && EventView.now() - g.since >= BITE) return true;
		return HeroCamera.blocks(entity);
	}

	/** Somebody else in the grip of a hero, or a hero, is never seen too far to the side to be drawn. */
	public static boolean wide(Entity entity) {
		return !FIGURES.isEmpty() && (of(entity) != null || GRIPS.containsKey(entity.getId()));
	}

	/** The bat hears where everybody is, and at night even better. */
	public static boolean echo(Entity e) {
		if (!any() || hero() != Hero.BATMAN || !(e instanceof LivingEntity) || e == Minecraft.getInstance().player) return false;
		return e.distanceToSqr(Minecraft.getInstance().player) < (EventView.now() < own().nightUntil ? 48 * 48 : 20 * 20);
	}

	public static boolean nocturnal() {
		return any() && hero() == Hero.BATMAN;
	}

	private static float raised;

	/** A puddle has its eyes on the ground. From a little above one sees where it flows. */
	static double rise(LocalPlayer player, float partial) {
		Figure f = own();
		float now = EventView.now();
		boolean flat = f != null && f.slimy(now) && !HeroCamera.filming();
		raised = f == null ? 0 : Mth.lerp(0.12F, raised, flat ? 1 : 0);
		if (raised < 0.01F) return 0;
		Vec3 eye = player.getEyePosition(partial);
		double way = (f.mode.equals("ceil") ? -1.2 : 1.5) * raised;
		var hit = player.level().clip(new net.minecraft.world.level.ClipContext(eye, eye.add(0, way + Math.signum(way) * 0.3, 0), net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, player));
		return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? way : hit.getLocation().y - eye.y - Math.signum(way) * 0.3;
	}

	/** Asked by every sound, also from other threads. */
	public static boolean tiny(net.minecraft.sounds.SoundSource source) {
		return small && source != net.minecraft.sounds.SoundSource.MUSIC && source != net.minecraft.sounds.SoundSource.UI && source != net.minecraft.sounds.SoundSource.RECORDS && source != net.minecraft.sounds.SoundSource.VOICE;
	}

	static LivingEntity living(int id) {
		ClientLevel level = Minecraft.getInstance().level;
		return level != null && level.getEntity(id) instanceof LivingEntity e ? e : null;
	}

	/** The plain white picture for faces in one colour. */
	static final class World3DWhite {
		static final Identifier TEXTURE = Lockout.id("textures/event/white.png");
	}
}
