package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Earth, air, water and fire: how the masters move and what comes out of their hands. */
public final class Bending {
	private static final int EARTH = 0, AIR = 1, WATER = 2, FIRE = 3;
	private static final Identifier STILL = Identifier.withDefaultNamespace("textures/block/water_still.png"), FLAMES = Identifier.withDefaultNamespace("textures/block/fire_0.png");
	private static final String[][] ICONS = {{"dirt", "cobblestone", "piston", "stone_bricks"}, {"feather", "breeze_rod", "wind_charge", "shield"},
			{"water_bucket", "ice", "oak_boat", "nautilus_shell"}, {"fire_charge", "lightning_rod", "firework_rocket", "blaze_powder"}};

	/** What a body does right now. */
	private record Pose(int element, int power, float since, int ticks) {
	}

	/** Goes on for a while: surfing, flying, a shield. */
	private record Lasting(int element, float since, float until) {
	}

	private record Whip(int entity, Vec3 dir, boolean left, float since) {
	}

	private record Bolt(Vec3 from, Vec3 dir, float since) {
	}

	private record Zap(List<Vec3> points, float since) {
	}

	private record Puff(Vec3 at, float since, boolean fire) {
	}

	private static final class Tornado {
		Vec3 before, at;
		float since, seen, over = -1;
	}

	private record Look(Pose pose, float age, Lasting ride, int kind, float now) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:bending");
	private static final Map<Integer, Pose> POSES = new HashMap<>();
	private static final Map<Integer, Lasting> RIDES = new HashMap<>(), GUARDS = new HashMap<>();
	private static final Map<Integer, Float> CHARGES = new HashMap<>();
	private static final Map<Integer, Bolt> BOLTS = new HashMap<>();
	private static final Map<Integer, Tornado> TORNADOS = new HashMap<>();
	private static final List<Whip> WHIPS = new ArrayList<>();
	private static final List<Zap> ZAPS = new ArrayList<>();
	private static final List<Puff> PUFFS = new ArrayList<>();
	private static final RandomSource RANDOM = RandomSource.create();
	private static float fast;

	private Bending() {
	}

	static void clear() {
		POSES.clear();
		RIDES.clear();
		GUARDS.clear();
		CHARGES.clear();
		BOLTS.clear();
		TORNADOS.clear();
		WHIPS.clear();
		ZAPS.clear();
		PUFFS.clear();
		fast = 0;
	}

	/** The own element, or -1. */
	public static int element() {
		for (EventView.Live l : EventView.live()) {
			if (l.started() && (l.id().startsWith("bend_") || l.id().equals("avatar"))) return l.data().getIntOr("element", -1);
		}
		return -1;
	}

	static void powers(List<EventKeys.Power> list) {
		int element = element();
		if (element < 0) return;
		var options = Minecraft.getInstance().options;
		String name = new String[]{"earth", "air", "water", "fire"}[element];
		// Drawn from the bottom up.
		list.add(new EventKeys.Power(name + "_3", ICONS[element][3], options.keySwapOffhand));
		list.add(new EventKeys.Power(name + "_2", ICONS[element][2], options.keyShift));
		list.add(new EventKeys.Power(name + "_1", ICONS[element][1], Keys.SKILL));
		list.add(new EventKeys.Power(name + "_0", ICONS[element][0], options.keyAttack));
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		int id = tag.getIntOr("entity", -1), ticks = tag.getIntOr("ticks", 0), n = tag.getIntOr("n", 0);
		Vec3 dir = new Vec3(tag.getDoubleOr("dx", 0), tag.getDoubleOr("dy", 0), tag.getDoubleOr("dz", 0));
		LocalPlayer own = Minecraft.getInstance().player;
		switch (what) {
			case "bender" -> {
				int element = tag.getIntOr("element", 0);
				PUFFS.add(new Puff(at, now, false));
				for (int i = 0; i < 40; i++) {
					double a = RANDOM.nextDouble() * Math.PI * 2;
					var type = element == FIRE ? ParticleTypes.FLAME : element == WATER ? ParticleTypes.SPLASH : element == AIR ? ParticleTypes.CLOUD : ParticleTypes.POOF;
					own.level().addParticle(type, at.x + Math.cos(a), at.y + RANDOM.nextDouble() * 2, at.z + Math.sin(a), -Math.sin(a) * 0.2, 0.12, Math.cos(a) * 0.2);
				}
			}
			case "bend" -> {
				POSES.put(id, new Pose(tag.getIntOr("element", 0), tag.getIntOr("power", 0), now, ticks));
				if (id == own.getId() && tag.getIntOr("power", 0) != 1) EventCamera.shake(0.15F);
			}
			case "quake" -> {
				double far = own.position().distanceTo(at);
				if (far < 28) EventCamera.shake(tag.getFloatOr("hard", 0.5F) * (float) (1 - far / 28));
			}
			case "bend_tornado" -> {
				Tornado t = TORNADOS.computeIfAbsent(n, i -> {
					Tornado made = new Tornado();
					made.at = at;
					made.since = now;
					return made;
				});
				t.before = t.at;
				t.at = at;
				t.seen = now;
				if (tag.getBooleanOr("over", false)) t.over = now;
			}
			case "puff" -> {
				PUFFS.add(new Puff(at, now, false));
				for (int i = 0; i < 24; i++) {
					double a = Math.PI * 2 * i / 24;
					own.level().addParticle(ParticleTypes.CLOUD, at.x, at.y + 0.1, at.z, Math.cos(a) * 0.35, 0.02, Math.sin(a) * 0.35);
				}
			}
			case "whip" -> WHIPS.add(new Whip(id, dir, tag.getBooleanOr("left", false), now));
			case "bend_surf", "rocket" -> {
				if (ticks == 0) RIDES.remove(id);
				else RIDES.put(id, new Lasting(what.equals("bend_surf") ? WATER : FIRE, now, now + ticks));
			}
			case "guard" -> GUARDS.put(id, new Lasting(tag.getIntOr("element", 0), now, now + ticks));
			case "bolt" -> BOLTS.put(n, new Bolt(at, dir, now));
			case "boltend" -> {
				BOLTS.remove(n);
				PUFFS.add(new Puff(at, now, true));
				if (own.position().distanceTo(at) < 10) EventCamera.shake(0.25F);
			}
			case "charge" -> CHARGES.put(id, now);
			case "bend_zap" -> {
				List<Vec3> points = new ArrayList<>();
				tag.getListOrEmpty("points").forEach(t -> {
					if (t instanceof CompoundTag c) points.add(EventView.point(c));
				});
				if (points.size() > 1) ZAPS.add(new Zap(points, now));
				if (own.position().distanceTo(at) < 40) EventCamera.shake(0.8F);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	// ------------------------------------------------------------------ movement

	/** Rides on a wave or flies on fire. Only this client knows how fast its player really is, so it steers. */
	static void move(LocalPlayer player) {
		Lasting ride = RIDES.get(player.getId());
		float now = EventView.now(), goal = 0;
		if (ride != null && now < ride.until && player.input.keyPresses.shift() && !player.isPassenger()) {
			goal = 1;
			Vec3 v = player.getDeltaMovement(), look = player.getLookAngle();
			if (ride.element == WATER) {
				Vec3 way = Vec3.directionFromRotation(0, player.getYRot()).scale(0.92);
				double above = player.getY() - ground(player);
				double rise = player.horizontalCollision ? 0.62 : Math.clamp((1.25 - above) * 0.28, -0.6, 0.5);
				player.setDeltaMovement(v.x + (way.x - v.x) * 0.3, rise, v.z + (way.z - v.z) * 0.3);
			} else {
				Vec3 way = look.scale(1.05).add(0, 0.16, 0);
				player.setDeltaMovement(v.lerp(way, 0.2));
			}
			player.fallDistance = 0;
		}
		fast += (goal - fast) * 0.2F;
	}

	/** The next ground or water below. */
	private static double ground(Entity e) {
		Vec3 from = e.position().add(0, 0.6, 0);
		HitResult hit = e.level().clip(new ClipContext(from, from.subtract(0, 14, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, e));
		return hit.getType() == HitResult.Type.MISS ? from.y - 14 : hit.getLocation().y;
	}

	static float zoom() {
		return 1 + (EventView.calm() ? 0.04F : 0.16F) * fast;
	}

	static void tick(ClientLevel level, float now) {
		POSES.values().removeIf(p -> now > p.since + p.ticks);
		RIDES.values().removeIf(r -> now > r.until);
		GUARDS.values().removeIf(r -> now > r.until + 6);
		CHARGES.values().removeIf(c -> now > c + 13);
		WHIPS.removeIf(w -> now > w.since + 13);
		ZAPS.removeIf(z -> now > z.since + 12);
		PUFFS.removeIf(p -> now > p.since + 14);
		BOLTS.values().removeIf(b -> now > b.since + 24);
		TORNADOS.values().removeIf(t -> t.over >= 0 && now > t.over + 14 || now > t.seen + 30);
		for (Tornado t : TORNADOS.values()) for (int i = 0; i < 7; i++) {
			double a = RANDOM.nextDouble() * Math.PI * 2, y = RANDOM.nextDouble() * 7, r = 0.8 + y * 0.45;
			level.addParticle(y < 1.5 ? ParticleTypes.CLOUD : ParticleTypes.WHITE_ASH, t.at.x + Math.cos(a) * r, t.at.y + y, t.at.z + Math.sin(a) * r, -Math.sin(a) * 0.45, 0.1, Math.cos(a) * 0.45);
		}
		RIDES.forEach((id, ride) -> {
			Entity e = level.getEntity(id);
			if (e == null) return;
			Vec3 at = e.position(), back = Vec3.directionFromRotation(0, e.getYRot()).scale(-1);
			for (int i = 0; i < 10 && ride.element == WATER; i++) {
				Vec3 p = at.add(back.scale(0.5 + RANDOM.nextDouble() * 1.6)).add(RANDOM.nextGaussian() * 0.8, 0.1 - RANDOM.nextDouble(), RANDOM.nextGaussian() * 0.8);
				level.addParticle(i % 4 == 0 ? ParticleTypes.CLOUD : ParticleTypes.SPLASH, p.x, p.y, p.z, back.x * 0.2, 0.16, back.z * 0.2);
			}
			for (int i = 0; i < 6 && ride.element == FIRE; i++) level.addParticle(i % 3 == 0 ? ParticleTypes.SMOKE : ParticleTypes.FLAME, at.x + RANDOM.nextGaussian() * 0.15, at.y - 0.1, at.z + RANDOM.nextGaussian() * 0.15, RANDOM.nextGaussian() * 0.04, -0.35, RANDOM.nextGaussian() * 0.04);
		});
		GUARDS.forEach((id, g) -> {
			Entity e = level.getEntity(id);
			if (e == null || now > g.until) return;
			for (int i = 0; i < 3; i++) {
				double a = RANDOM.nextDouble() * Math.PI * 2, r = g.element == FIRE ? 3 : 2.3;
				var type = g.element == FIRE ? ParticleTypes.FLAME : g.element == WATER ? ParticleTypes.FALLING_WATER : ParticleTypes.WHITE_ASH;
				level.addParticle(type, e.getX() + Math.cos(a) * r, e.getY() + RANDOM.nextDouble() * 1.8, e.getZ() + Math.sin(a) * r, -Math.sin(a) * 0.2, 0.05, Math.cos(a) * 0.2);
			}
		});
	}

	// ------------------------------------------------------------------ bodies

	public static void extract(Entity entity, EntityRenderState state) {
		float now = EventView.now();
		Pose pose = POSES.get(entity.getId());
		Lasting ride = RIDES.get(entity.getId()), guard = GUARDS.get(entity.getId());
		if (guard != null && now > guard.until) guard = null;
		if (pose == null && ride == null && guard == null) {
			state.setData(LOOK, null);
			return;
		}
		state.setData(LOOK, new Look(pose, pose == null ? 0 : now - pose.since, ride, guard == null ? -1 : guard.element, now));
		if (state instanceof HumanoidRenderState human && (ride != null || pose != null)) human.isCrouching = false;
	}

	private static ModelPart part(ModelPart root, String name) {
		return root.hasChild(name) ? root.getChild(name) : null;
	}

	private static void set(ModelPart part, float strong, double x, double y, double z) {
		part.xRot += (float) (x - part.xRot) * strong;
		part.yRot += (float) (y - part.yRot) * strong;
		part.zRot += (float) (z - part.zRot) * strong;
	}

	/** After the game has put arms and legs in place. */
	public static void model(Model<?> model, Object state) {
		if (!(state instanceof EntityRenderState creature)) return;
		Look look = creature.getData(LOOK);
		if (look == null) return;
		ModelPart root = model.root(), right = part(root, "right_arm"), left = part(root, "left_arm"), rleg = part(root, "right_leg"), lleg = part(root, "left_leg");
		if (right == null || left == null || rleg == null || lleg == null) return;
		float now = look.now;
		if (look.ride != null) {
			float s = Math.min(1, (now - look.ride.since) / 4);
			double sway = Math.sin(now * 0.35) * 0.12;
			if (look.ride.element == WATER) {
				set(right, s, -0.5 + sway, 0, 1.25 + sway);
				set(left, s, -0.5 - sway, 0, -1.25 + sway);
				set(rleg, s, 0.55, 0.3, 0.12);
				set(lleg, s, -0.6, -0.3, -0.12);
			} else {
				set(right, s, 0.35, 0, 0.55 + sway);
				set(left, s, 0.35, 0, -0.55 - sway);
				set(rleg, s, 0.25 + sway, 0, 0.06);
				set(lleg, s, 0.45 - sway, 0, -0.06);
			}
			return;
		}
		if (look.pose != null) {
			Pose p = look.pose;
			float t = Math.clamp(look.age / p.ticks, 0, 1), s = Math.min(1, look.age / 2) * Math.min(1, (p.ticks - look.age) / 3);
			double hit = Style.easeOut(Math.min(1, t * 2.2F));
			switch (p.element * 4 + p.power) {
				case EARTH * 4 -> {
					// Stamps and pulls the ground up with both fists.
					set(right, s, 0.6 - 2.6 * hit, -0.25, 0.1);
					set(left, s, 0.6 - 2.6 * hit, 0.25, -0.1);
					set(rleg, s, -1.3 * Math.sin(Math.PI * Math.min(1, t * 2.5)), 0, 0.1);
				}
				case EARTH * 4 + 1 -> {
					if (p.ticks > 20) {
						double up = Style.easeOut(Math.min(1, look.age / 14));
						set(right, s, 0.3 - 3.2 * up, 0, 0.28);
						set(left, s, 0.3 - 3.2 * up, 0, -0.28);
						set(rleg, s, 0, 0.3, 0.2);
						set(lleg, s, 0, -0.3, -0.2);
					} else {
						set(right, s, -2.9 + 2.2 * hit, 0, 0.1);
						set(left, s, -2.9 + 2.2 * hit, 0, -0.1);
						set(lleg, s, -0.7 * hit, 0, 0);
					}
				}
				case EARTH * 4 + 2 -> {
					set(right, s, 0.5 - 2.9 * hit, 0, 0.3);
					set(left, s, 0.5 - 2.9 * hit, 0, -0.3);
				}
				case EARTH * 4 + 3 -> {
					set(right, s, -0.2 - 1.6 * hit, -0.4, 0.5 - 0.4 * hit);
					set(left, s, -0.2 - 1.6 * hit, 0.4, -0.5 + 0.4 * hit);
					set(rleg, s, 0.35, 0.4, 0.15);
					set(lleg, s, -0.35, -0.4, -0.15);
				}
				case AIR * 4 -> {
					// Both arms sweep across.
					set(right, s, -1.5, 1.1 - 1.7 * hit, 0);
					set(left, s, -1.5, 0.4 - 1.4 * hit, 0);
				}
				case AIR * 4 + 1 -> {
					set(right, s, -2.7 + Math.sin(now * 1.1) * 0.35, 0, Math.cos(now * 1.1) * 0.5 + 0.2);
					set(left, s, -2.7 + Math.cos(now * 1.1) * 0.35, 0, Math.sin(now * 1.1) * 0.5 - 0.2);
				}
				case AIR * 4 + 2 -> {
					set(right, s, 1.0, 0, 0.5);
					set(left, s, 1.0, 0, -0.5);
					set(rleg, s, 0.7, 0, 0);
					set(lleg, s, 0.4, 0, 0);
				}
				case WATER * 4 -> {
					set(right, s, -2.6 + 1.5 * hit, 0.8 - 1.3 * hit, 0.3);
					set(left, s, -0.8, 0.5, -0.6);
					set(lleg, s, -0.4, 0, 0);
				}
				case WATER * 4 + 1 -> {
					set(right, s, 0.7 - 2.6 * hit, -0.1, 0.15);
					set(left, s, 0.7 - 2.6 * hit, 0.1, -0.15);
					set(rleg, s, 0.5, 0.2, 0);
					set(lleg, s, -0.5, -0.2, 0);
				}
				case FIRE * 4 -> {
					boolean other = (int) (p.since / 8) % 2 == 0;
					set(other ? left : right, s, -1.57, other ? 0.1 : -0.1, 0);
					set(other ? right : left, s, 0.75, 0, other ? 0.25 : -0.25);
					set(other ? lleg : rleg, s, -0.55, 0, 0);
				}
				case FIRE * 4 + 1 -> {
					if (look.age < 10 * p.ticks / 12F) {
						// The big circle before it strikes.
						double a = look.age * 0.62;
						set(right, s, -1.6 + Math.sin(a) * 1.3, 0, 0.5 + Math.cos(a) * 0.9);
						set(left, s, -1.6 - Math.sin(a) * 1.3, 0, -0.5 + Math.cos(a) * 0.9);
					} else {
						set(right, 1, -1.57, 0, 0);
						set(left, 1, 0.4, 0, -0.5);
					}
				}
				default -> {
					// Shields: the arms open to both sides.
					double turn = Math.sin(now * 0.5) * 0.2;
					set(right, s, -0.6 - 0.6 * hit + turn, 0, 1.4 * hit);
					set(left, s, -0.6 - 0.6 * hit - turn, 0, -1.4 * hit);
				}
			}
			return;
		}
		if (look.kind >= 0) {
			double turn = Math.sin(now * 0.4) * 0.25;
			set(right, 0.85F, -1 + turn, 0, 0.9);
			set(left, 0.85F, -1 - turn, 0, -0.9);
		}
	}

	// ------------------------------------------------------------------ picture

	private static Vec3 hand(Entity e, float partial, boolean left, double forward) {
		// The own hand sits where one sees it.
		boolean own = e == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
		Vec3 look = own ? e.getViewVector(partial) : Vec3.directionFromRotation(0, e.getViewYRot(partial)), side = Vec3.directionFromRotation(0, e.getViewYRot(partial) + (left ? -90 : 90));
		return e.getPosition(partial).add(0, own ? e.getEyeHeight() - 0.42 : 1.25, 0).add(side.scale(0.42)).add(look.scale(forward));
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		ClientLevel level = Minecraft.getInstance().level;
		for (Tornado t : TORNADOS.values()) {
			Vec3 at = t.before.lerp(t.at, Math.clamp((now - t.seen) / 2, 0, 1));
			float strong = Math.min(1, (now - t.since) / 10) * (t.over < 0 ? 1 : Math.max(0, 1 - (now - t.over) / 14));
			// Three skins of wind, each a little wider and slower than the one inside.
			Wonders.whirl(pose, out, camera, at, strong, now * 0.75F, 3.2F, 8, 0xFFFFFFFF);
			Wonders.whirl(pose, out, camera, at.add(0, 0.3, 0), strong, now * 0.55F + 2, 4.4F, 8.6F, 0xFFD5E8F6);
			Wonders.whirl(pose, out, camera, at.add(0, 0.1, 0), strong, now * 0.95F + 4, 1.9F, 7, 0xFFE8E2D4);
		}
		for (Puff p : PUFFS) {
			float t = (now - p.since) / (p.fire ? 9 : 14);
			if (t < 0 || t > 1) continue;
			if (p.fire) World3D.flare(pose, out, camera, p.at, 0.5F + 2.2F * Style.easeOut(t), Style.alpha(0xFFFFD27A, 1 - t), Style.alpha(0xFFFF5A10, 0));
			else World3D.ring(pose, out, camera, p.at.add(0, 0.15, 0), 4.5 * Style.easeOut(t) * 0.75, 4.5 * Style.easeOut(t), Style.alpha(0xFFFFFFFF, 0), Style.alpha(0xFFFFFFFF, 0.6F * (1 - t)));
		}
		for (Bolt b : BOLTS.values()) {
			Vec3 at = b.from.add(b.dir.scale(now - b.since + 0.6));
			for (int i = 0; i < 5; i++) {
				float k = 1 - i / 5F;
				if (i * 0.35 > now - b.since + 0.6) break;
				World3D.flare(pose, out, camera, at.subtract(b.dir.scale(i * 0.35)), 0.62F * k + 0.1F, Style.alpha(i == 0 ? 0xFFFFF0B8 : 0xFFFFA838, 0.95F * k), Style.alpha(0xFFFF4A0A, 0));
			}
		}
		for (Zap z : ZAPS) {
			float t = (now - z.since) / 12, fade = (1 - t) * ((int) (now * 0.8F) % 3 == 0 ? 0.65F : 1);
			RandomSource r = RandomSource.create((long) (now / 1.5F) * 7919);
			for (int i = 1; i < z.points.size(); i++) {
				if (now - z.since < (i - 1) * 0.8F) break;
				bolt(pose, out, camera, z.points.get(i - 1), z.points.get(i), r, i == 1 ? 0.16 : 0.1, fade, i == 1 ? 3 : 1);
				World3D.flare(pose, out, camera, z.points.get(i), 1.7F * fade, Style.alpha(0xFFE8F6FF, fade), Style.alpha(0xFF4A8CFF, 0));
			}
		}
		CHARGES.forEach((id, since) -> {
			Entity e = level.getEntity(id);
			if (e == null) return;
			RandomSource r = RandomSource.create((long) (now / 1.5F) * 104729);
			float t = Math.min(1, (now - since) / 12);
			Vec3 right = hand(e, partial, false, 0.6), left = hand(e, partial, true, 0.6), middle = right.lerp(left, 0.5).add(0, 0.1, 0);
			for (int i = 0; i < 4; i++) {
				double a = now * 0.7 + i * Math.PI / 2;
				Vec3 side = right.subtract(left).normalize(), at = middle.add(side.scale(Math.cos(a) * 0.55)).add(0, Math.sin(a) * 0.5, 0);
				bolt(pose, out, camera, at, middle.add(side.scale(Math.cos(a + 1.6) * 0.55)).add(0, Math.sin(a + 1.6) * 0.5, 0), r, 0.03, t, 0);
			}
			World3D.flare(pose, out, camera, middle, 0.35F * t, Style.alpha(0xFFE8F6FF, t * 0.8F), Style.alpha(0xFF4A8CFF, 0));
		});
		water(pose, out, camera, now, partial, level);
		flames(pose, out, camera, now, partial, level);
		GUARDS.forEach((id, g) -> {
			Entity e = level.getEntity(id);
			if (e == null || g.element != AIR) return;
			float strong = Math.min(1, (now - g.since) / 5) * Math.clamp((g.until + 6 - now) / 6, 0, 1);
			Vec3 foot = e.getPosition(partial).add(0, -0.2, 0);
			// Seen from the inside there is less of it, so that one can still aim.
			boolean own = e == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
			Wonders.whirl(pose, out, camera, foot, strong * (own ? 0.9F : 1), now * 0.5F, 2.9F, 2.8F, 0xFFFFFFFF);
			if (!own) Wonders.whirl(pose, out, camera, foot, strong, -now * 0.4F, 2.6F, 3.1F, 0xFFCFE6F8);
		});
	}

	/** Jagged, always turned to the camera, with a bright core. */
	private static void bolt(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 from, Vec3 to, RandomSource r, double wide, float fade, int branches) {
		double length = from.distanceTo(to);
		int parts = Math.clamp((int) (length * 1.4), 4, 34);
		Vec3 before = from;
		double off = Math.min(0.55, length * 0.12);
		for (int i = 1; i <= parts; i++) {
			Vec3 next = from.lerp(to, i / (double) parts);
			if (i < parts) next = next.add((r.nextDouble() - 0.5) * 2 * off, (r.nextDouble() - 0.5) * 2 * off, (r.nextDouble() - 0.5) * 2 * off);
			Vec3 side = next.subtract(before).cross(before.subtract(camera));
			side = side.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : side.normalize();
			glow(pose, out, camera, before, next, side.scale(wide * 2.6), Style.alpha(0xFF3F86FF, 0.55F * fade));
			glow(pose, out, camera, before, next, side.scale(wide * 0.55), Style.alpha(0xFFFFFFFF, fade));
			if (branches > 0 && r.nextInt(9) == 0) {
				branches--;
				Vec3 way = to.subtract(from).normalize().scale(1.4).add((r.nextDouble() - 0.5) * 3, (r.nextDouble() - 0.5) * 3, (r.nextDouble() - 0.5) * 3);
				bolt(pose, out, camera, next, next.add(way), r, wide * 0.5, fade * 0.8F, 0);
			}
			before = next;
		}
	}

	private static void glow(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 a, Vec3 b, Vec3 side, int color) {
		int none = color & 0xFFFFFF;
		World3D.glow(pose, out, camera, a, b, b.add(side), a.add(side), color, none);
		World3D.glow(pose, out, camera, a, b, b.subtract(side), a.subtract(side), color, none);
	}

	// ------------------------------------------------------------------ water

	private static int tint(ClientLevel level, Vec3 at, int alpha) {
		// The raw picture is grey, and thin water is lighter than the sea.
		return Style.mix(0xFF000000 | BiomeColors.getAverageWaterColor(level, BlockPos.containing(at)), 0xFFFFFFFF, 0.1F) & 0xFFFFFF | alpha << 24;
	}

	/** Bright streaks that run along moving water. */
	private static int streak(int color, double along, double around) {
		double wave = 0.5 + 0.5 * Math.sin(along + Math.sin(around) * 1.7);
		return Style.mix(color, 0xF4FFFFFF, (float) (0.62 * Math.pow(wave, 4)));
	}

	private static void vertex(PoseStack.Pose p, VertexConsumer buffer, Vec3 at, float u, float v, int color, int light, Vec3 normal) {
		buffer.addVertex(p, (float) at.x, (float) at.y, (float) at.z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, (float) normal.x, (float) normal.y, (float) normal.z);
	}

	private static void water(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial, ClientLevel level) {
		boolean surf = RIDES.values().stream().anyMatch(r -> r.element == WATER), bubble = GUARDS.values().stream().anyMatch(g -> g.element == WATER);
		if (WHIPS.isEmpty() && !surf && !bubble) return;
		// The picture of the game itself holds 32 steps one below the other.
		float frame = (int) (now / 2) % 32 / 32F;
		pose.pushPose();
		pose.translate(-camera.x, -camera.y, -camera.z);
		out.submitCustomGeometry(pose, RenderTypes.entityTranslucent(STILL), (p, buffer) -> {
			for (Whip w : WHIPS) whip(p, buffer, w, now, partial, frame, level);
			RIDES.forEach((id, r) -> {
				Entity e = level.getEntity(id);
				if (e != null && r.element == WATER) wave(p, buffer, e, Math.min(1, (now - r.since) / 5), now, partial, frame, level);
			});
			GUARDS.forEach((id, g) -> {
				Entity e = level.getEntity(id);
				if (e != null && g.element == WATER) bubble(p, buffer, e, Style.easeBack(Math.min(1, (now - g.since) / 7)) * Math.clamp((g.until + 6 - now) / 6, 0, 1), now, partial, frame, level);
			});
		});
		pose.popPose();
	}

	/** A long arm of water that lashes out in a curve and comes back. */
	private static void whip(PoseStack.Pose p, VertexConsumer buffer, Whip w, float now, float partial, float frame, ClientLevel level) {
		Entity e = level.getEntity(w.entity);
		if (e == null) return;
		float t = (now - w.since) / 13;
		double length = 9.5 * Style.easeOut(Math.min(1, t * 2.4F)) * (t < 0.6F ? 1 : 1 - Style.easeInOut((t - 0.6F) / 0.4F));
		Vec3 from = hand(e, partial, false, 0.7), side = w.dir.cross(new Vec3(0, 1, 0));
		side = side.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : side.normalize();
		Vec3 up = side.cross(w.dir);
		int parts = 26, round = 10, color = tint(level, from, 225);
		double swing = (w.left ? -1 : 1) * Math.cos(Math.PI * Math.min(1, t * 1.5)) * 2.4;
		Vec3[][] rings = new Vec3[parts + 1][round];
		for (int i = 0; i <= parts; i++) {
			double s = i / (double) parts, wave = Math.sin(s * 7 - now * 0.9) * 0.28 * s;
			Vec3 at = from.add(w.dir.scale(length * s)).add(side.scale(swing * Math.sin(Math.PI * s * 0.8) + wave)).add(up.scale(0.42 * Math.min(1, s * 5) * 0.9 + Math.cos(s * 6 - now * 0.8) * 0.2 * s));
			double thick = Math.min(1, 0.25 + s * 5) * (0.1 + 0.2 * Math.sin(Math.PI * Math.min(1, s * 1.15 + 0.12))) * (1 - 0.35 * Math.max(0, t - 0.6)) * (s > 0.97 ? 0.3 : 1);
			for (int k = 0; k < round; k++) {
				double a = Math.PI * 2 * k / round;
				rings[i][k] = at.add(side.scale(Math.cos(a) * thick)).add(up.scale(Math.sin(a) * thick));
			}
		}
		for (int i = 0; i < parts; i++) {
			int light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(rings[i][0]));
			for (int k = 0; k < round; k++) {
				int n = (k + 1) % round;
				float u = k / (float) round, v = frame + (i % 4) / 4F / 32;
				Vec3 normal = rings[i][k].subtract(rings[i][(k + round / 2) % round]).normalize();
				double turn = Math.PI * 2 / round, flow = now * 1.1;
				vertex(p, buffer, rings[i][k], u, v, streak(color, i * 0.7 - flow, k * turn), light, normal);
				vertex(p, buffer, rings[i][n], u + 1F / round, v, streak(color, i * 0.7 - flow, n * turn), light, normal);
				vertex(p, buffer, rings[i + 1][n], u + 1F / round, v + 0.25F / 32, streak(color, i * 0.7 + 0.7 - flow, n * turn), light, normal);
				vertex(p, buffer, rings[i + 1][k], u, v + 0.25F / 32, streak(color, i * 0.7 + 0.7 - flow, k * turn), light, normal);
			}
		}
	}

	/** The wave under a surfer: a long back, a crest right behind the feet and a steep front. Looks like the water of the game, so no white in it. */
	private static void wave(PoseStack.Pose p, VertexConsumer buffer, Entity e, float grown, float now, float partial, float frame, ClientLevel level) {
		Vec3 feet = e.getPosition(partial), way = Vec3.directionFromRotation(0, e.getViewYRot(partial)), side = new Vec3(-way.z, 0, way.x);
		double floor = Math.max(feet.y - 5, ground(e)), high = Math.max(0.4, feet.y - floor) * grown;
		int rows = 20, columns = 16, color = 0xFF000000 | BiomeColors.getAverageWaterColor(level, BlockPos.containing(feet)), light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(feet.add(0, 0.5, 0)));
		Vec3[][] grid = new Vec3[rows + 1][columns + 1];
		for (int i = 0; i <= rows; i++) {
			// From far behind to just in front.
			double z = -3.4 + 5.2 * i / rows, body = z < 0 ? Math.exp(-z * z * 0.22) : Math.exp(-z * z * 1.1);
			double crest = 0.75 * Math.exp(-(z + 1.15) * (z + 1.15) * 3.2);
			for (int k = 0; k <= columns; k++) {
				double x = -1.9 + 3.8 * k / columns, edge = 1 - Math.pow(Math.abs(x) / 1.9, 3);
				double y = (high * 1.02 * body + crest * grown) * edge + Math.sin(x * 3 + now * 0.6 + z * 2) * 0.05 * edge;
				grid[i][k] = new Vec3(feet.x, floor, feet.z).add(way.scale(z + crest * 0.45)).add(side.scale(x)).add(0, y + 0.02, 0);
			}
		}
		Vec3[][] normals = new Vec3[rows + 1][columns + 1];
		for (int i = 0; i <= rows; i++) for (int k = 0; k <= columns; k++) {
			Vec3 along = grid[Math.min(rows, i + 1)][k].subtract(grid[Math.max(0, i - 1)][k]), across = grid[i][Math.min(columns, k + 1)].subtract(grid[i][Math.max(0, k - 1)]);
			Vec3 n = along.cross(across).normalize();
			normals[i][k] = n.y < 0 ? n.reverse() : n;
		}
		// Four parts are about a block, as large as the picture is on a lake.
		for (int i = 0; i < rows; i++) for (int k = 0; k < columns; k++) {
			float u = k % 4 / 4F, v = frame + (i + (int) (now * 0.6F)) % 4 / 4F / 32;
			vertex(p, buffer, grid[i][k], u, v, color, light, normals[i][k]);
			vertex(p, buffer, grid[i][k + 1], u + 0.25F, v, color, light, normals[i][k + 1]);
			vertex(p, buffer, grid[i + 1][k + 1], u + 0.25F, v + 0.25F / 32, color, light, normals[i + 1][k + 1]);
			vertex(p, buffer, grid[i + 1][k], u, v + 0.25F / 32, color, light, normals[i + 1][k]);
		}
	}

	private static void bubble(PoseStack.Pose p, VertexConsumer buffer, Entity e, float grown, float now, float partial, float frame, ClientLevel level) {
		boolean own = e == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
		Vec3 middle = e.getPosition(partial).add(0, 1, 0);
		int rows = 12, columns = 20, color = tint(level, middle, own ? 70 : 150), light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(middle));
		Vec3[][] grid = new Vec3[rows + 1][columns + 1];
		for (int i = 0; i <= rows; i++) for (int k = 0; k <= columns; k++) {
			double a = Math.PI * i / rows, b = Math.PI * 2 * k / columns + now * 0.02;
			double r = 2.35 * grown * (1 + 0.035 * Math.sin(a * 5 + now * 0.35) + 0.03 * Math.sin(b * 4 - now * 0.3));
			grid[i][k] = middle.add(Math.sin(a) * Math.cos(b) * r, Math.cos(a) * r, Math.sin(a) * Math.sin(b) * r);
		}
		for (int i = 0; i < rows; i++) for (int k = 0; k < columns; k++) {
			float u = k % 2 / 2F, v = frame + i % 2 / 2F / 32;
			Vec3 normal = grid[i][k].subtract(middle).normalize();
			vertex(p, buffer, grid[i][k], u, v, color, light, normal);
			vertex(p, buffer, grid[i][k + 1], u + 0.5F, v, color, light, normal);
			vertex(p, buffer, grid[i + 1][k + 1], u + 0.5F, v + 0.5F / 32, color, light, normal);
			vertex(p, buffer, grid[i + 1][k], u, v + 0.5F / 32, color, light, normal);
		}
	}

	// ------------------------------------------------------------------ fire

	/** Real flames of the game: the ring around a master and the jet below the feet. */
	private static void flames(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial, ClientLevel level) {
		if (GUARDS.values().stream().noneMatch(g -> g.element == FIRE) && RIDES.values().stream().noneMatch(r -> r.element == FIRE)) return;
		pose.pushPose();
		pose.translate(-camera.x, -camera.y, -camera.z);
		out.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(FLAMES), (p, buffer) -> {
			GUARDS.forEach((id, g) -> {
				Entity e = level.getEntity(id);
				if (e == null || g.element != FIRE) return;
				float grown = Style.easeBack(Math.min(1, (now - g.since) / 8)) * Math.clamp((g.until + 6 - now) / 6, 0, 1);
				Vec3 foot = e.getPosition(partial);
				int parts = 20;
				for (int i = 0; i < parts; i++) for (int layer = 0; layer < 2; layer++) {
					double a = Math.PI * 2 * (i + layer * 0.5) / parts + now * (layer == 0 ? 0.035 : -0.025), b = a + Math.PI * 2 / parts * 1.1, r = (3.1 - layer * 0.35) * Math.max(0.1, grown);
					double h = (1.35 + 0.35 * Math.sin(i * 2.3 + now * 0.4)) * grown;
					Vec3 one = foot.add(Math.cos(a) * r, -0.05, Math.sin(a) * r), two = foot.add(Math.cos(b) * r, -0.05, Math.sin(b) * r);
					// Nothing right in front of the eyes.
					if (one.distanceTo(camera) < 1.8) continue;
					flame(p, buffer, one, two, new Vec3(-Math.cos(a) * 0.25, h, -Math.sin(a) * 0.25), now, i * 5 + layer * 11);
				}
			});
			RIDES.forEach((id, ride) -> {
				Entity e = level.getEntity(id);
				if (e == null || ride.element != FIRE) return;
				Vec3 feet = e.getPosition(partial).add(0, 0.1, 0), back = e.getViewVector(partial).scale(-0.5).add(0, -1, 0).normalize();
				float grown = Math.min(1, (now - ride.since) / 4);
				double length = (1.5 + 0.3 * Math.sin(now * 1.7)) * grown;
				for (int k = 0; k < 4; k++) {
					double a = Math.PI * k / 4 + now * 0.2;
					Vec3 side = new Vec3(Math.cos(a) * 0.34, 0, Math.sin(a) * 0.34);
					flame(p, buffer, feet.subtract(side), feet.add(side), back.scale(length), now, k * 7);
				}
			});
		});
		pose.popPose();
		RIDES.forEach((id, ride) -> {
			Entity e = level.getEntity(id);
			if (e != null && ride.element == FIRE) World3D.flare(pose, out, camera, e.getPosition(partial).subtract(0, 0.2, 0), 1.1F + 0.15F * Mth.sin(now * 1.9F), 0xB0FFB648, 0x00FF5A10);
		});
	}

	/** One flame from its foot to its tip, seen from both sides. */
	private static void flame(PoseStack.Pose p, VertexConsumer buffer, Vec3 a, Vec3 b, Vec3 up, float now, int number) {
		float v = ((int) now + number) % 32 / 32F, end = v + 1 / 32F;
		Vec3 normal = new Vec3(0, 1, 0);
		vertex(p, buffer, a.add(up), 0, v, -1, LightCoordsUtil.FULL_BRIGHT, normal);
		vertex(p, buffer, b.add(up), 1, v, -1, LightCoordsUtil.FULL_BRIGHT, normal);
		vertex(p, buffer, b, 1, end, -1, LightCoordsUtil.FULL_BRIGHT, normal);
		vertex(p, buffer, a, 0, end, -1, LightCoordsUtil.FULL_BRIGHT, normal);
		vertex(p, buffer, a, 0, end, -1, LightCoordsUtil.FULL_BRIGHT, normal);
		vertex(p, buffer, b, 1, end, -1, LightCoordsUtil.FULL_BRIGHT, normal);
		vertex(p, buffer, b.add(up), 1, v, -1, LightCoordsUtil.FULL_BRIGHT, normal);
		vertex(p, buffer, a.add(up), 0, v, -1, LightCoordsUtil.FULL_BRIGHT, normal);
	}
}
