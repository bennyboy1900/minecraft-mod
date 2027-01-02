package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.Board;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/** Surfing on a shield: how it moves, because players move themselves in Minecraft, and what it looks like. */
public final class SurfView {
	// ---- the ride, in blocks per tick
	/** As fast as it gets, about 38 blocks per second. */
	private static final double FASTEST = 1.9;
	/** Pushing with the foot helps up to here, a bit more than sprinting. */
	private static final double PUSHED = 0.42;
	/** From here on water and lava carry the shield. */
	private static final double SKIMS = 0.45;
	/** Below this a block in the way is a wall. */
	private static final double BUMPS = 0.3;
	private static final int KICK = 14;
	/** Thickness of the shield under the feet. */
	private static final float THICK = 0.1F;
	private static final RandomSource RANDOM = RandomSource.create();

	private static boolean riding, fresh, sneakHeld, jumpHeld, skims;
	private static Input raw = Input.EMPTY;
	private static Vec3 way = new Vec3(0, 0, 1), last = Vec3.ZERO, set = Vec3.ZERO, shove;
	private static double pace, fall;
	private static int air, wants, kick;

	/** How somebody on a shield looks, on every screen. Calculated from what can be seen of them. */
	private static final class Rider {
		float yaw, yawO, lean, leanO, pitch, pitchO, up, upO, sway, swayO;
		double height, climb, pace;
		Vec3 last;
		int kick, air, seen, age;
		boolean fluid;
		ItemStack shield = ItemStack.EMPTY;
	}

	private record Look(float yaw, float lean, float pitch, float up, float kick, float sway, float time) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:surf");
	private static final Map<Integer, Rider> RIDERS = new HashMap<>();
	private static float rolled, zoomed;

	private SurfView() {
	}

	static void clear() {
		riding = false;
		Board.climbs = false;
		RIDERS.clear();
		Board.clear(true);
		rolled = zoomed = 0;
		shove = null;
	}

	static boolean any() {
		return riding || Math.abs(rolled) > 0.02F || Math.abs(zoomed) > 0.002F;
	}

	static boolean accept(String what, CompoundTag tag) {
		if (!what.equals("surf")) return false;
		var level = Minecraft.getInstance().level;
		Entity e = level == null ? null : level.getEntity(tag.getIntOr("entity", -1));
		int value = tag.getIntOr("value", 0);
		if (e == Minecraft.getInstance().player) {
			// The own ride is known here first. Only a no counts.
			if (value == Board.OFF && riding && e != null && Board.hand((LocalPlayer) e) == null) stop((LocalPlayer) e, false);
			return true;
		}
		if (!(e instanceof Player p)) return true;
		if (value == Board.OFF) {
			RIDERS.remove(p.getId());
			Board.set(p, false);
		} else {
			Rider r = rider(p);
			r.seen = 0;
			if (value == Board.KICK) r.kick = KICK;
		}
		return true;
	}

	private static Rider rider(Player p) {
		Board.set(p, true);
		return RIDERS.computeIfAbsent(p.getId(), id -> {
			Rider r = new Rider();
			r.yaw = r.yawO = p.getYRot();
			r.height = p.getY();
			r.last = p.position();
			play(p, SoundEvents.SHIELD_BLOCK.value(), 0.5F, 1.5F);
			play(p, SoundEvents.ARMOR_EQUIP_IRON.value(), 0.8F, 1.3F);
			return r;
		});
	}

	private static void play(Entity at, SoundEvent sound, float loud, float pitch) {
		at.level().playLocalSound(at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, loud, pitch, false);
	}

	// ------------------------------------------------------------------ keys

	/** While surfing the keys steer the shield, so the legs get none of them. */
	static Input walk(Input in) {
		raw = in;
		return riding ? Input.EMPTY : in;
	}

	private static boolean can(LocalPlayer p) {
		return ClientMatch.present && ClientMatch.isEvents() && ClientMatch.state.isPlaying() && ClientMatch.team >= 0 && p.isAlive() && !p.isSpectator() && !p.isPassenger() && !p.isFallFlying() && !p.isSleeping()
				&& !p.getAbilities().flying && !p.isInWater() && !p.isInLava() && HeroView.hero() == null && !Bodies.tumbles(p.getId()) && Board.hand(p) != null;
	}

	/** Before the tick of the player: whatever has changed the movement since then has pushed the shield. */
	static void before(LocalPlayer p) {
		Vec3 now = p.getDeltaMovement();
		shove = riding && now.distanceToSqr(set) > 1e-6 ? now : null;
		// With every little damage, also that of a landing, the server sends its own idea of the movement, which is next to nothing. Only real pushes count.
		if (shove != null && shove.horizontalDistance() <= 0.1 && shove.y <= 0.1) {
			shove = null;
			p.setDeltaMovement(set);
		}
	}

	// ------------------------------------------------------------------ the ride

	private static void start(LocalPlayer p) {
		riding = fresh = true;
		Vec3 went = new Vec3(p.getX() - p.xo, 0, p.getZ() - p.zo), look = Vec3.directionFromRotation(0, p.getYRot());
		double speed = went.length();
		way = speed > 0.08 ? went.normalize() : look;
		pace = Math.max(0.16, Math.min(FASTEST, speed * 1.1));
		fall = Math.min(0.2, p.getY() - p.yo);
		air = 5;
		kick = wants = 0;
		skims = false;
		last = p.position();
		rider(p);
		if (p.isUsingItem()) Minecraft.getInstance().gameMode.releaseUsingItem(p);
		ClientMatch.send("event", "surf", Board.ON);
	}

	private static void stop(LocalPlayer p, boolean tell) {
		riding = false;
		Board.climbs = false;
		Board.set(p, false);
		RIDERS.remove(p.getId());
		if (tell) ClientMatch.send("event", "surf", Board.OFF);
	}

	/** After the tick of the player: the movement of the next one. */
	static void move(LocalPlayer p) {
		boolean press = raw.shift() && !sneakHeld, jump = raw.jump() && !jumpHeld;
		sneakHeld = raw.shift();
		jumpHeld = raw.jump();
		if (!riding) {
			if (press && !p.onGround() && !p.onClimbable() && can(p)) start(p);
			else return;
		} else if (press || !can(p)) {
			stop(p, true);
			return;
		}
		Vec3 at = p.position(), went = at.subtract(last);
		last = at;
		if (fresh) {
			// It has only just begun, so nothing can have been in the way. All of the momentum comes along.
			fresh = false;
		} else if (shove != null) {
			double push = shove.horizontalDistance();
			if (push > 0.1) {
				pace = Math.min(FASTEST, push);
				way = shove.multiply(1, 0, 1).normalize();
			}
			fall = shove.y;
			air = Math.max(air, 5);
			shove = null;
		} else {
			// Something was in the way. What is left of the momentum goes along the wall.
			double left = went.horizontalDistance(), ahead = went.dot(way);
			if (ahead < pace * 0.75) {
				double lost = pace - Math.max(0, ahead);
				if (p.horizontalCollision && left > 0.06 && ahead > 0) way = went.multiply(1, 0, 1).normalize();
				pace = ahead > 0 ? Math.min(pace, left) : 0;
				if (lost > 0.4) {
					play(p, SoundEvents.SHIELD_BLOCK.value(), 0.9F, 0.8F);
					EventCamera.shake((float) Math.min(0.7, lost * 0.5));
				}
			}
		}
		boolean ground = p.onGround() || skims;
		if (ground) {
			if (air > 3) land(p);
			// Up over a bump costs momentum, otherwise a shield would climb mountains.
			if (went.y > 0.3 && went.y < 1.2) pace = Math.max(0, pace - went.y * 0.2);
			air = 0;
		} else air++;
		steer(p, ground);
		wants = jump ? 5 : Math.max(0, wants - 1);
		boolean hop = wants > 0 && air <= 3;
		if (ground) slide(p);
		else glide();
		pace = Math.min(FASTEST, pace);
		Vec3 next = at.add(way.scale(pace));
		if (hop) {
			fall = 0.42 + 0.12 * Math.min(1, pace);
			wants = 0;
			air = 4;
			play(p, SoundEvents.ARMOR_EQUIP_IRON.value(), 0.6F, 1.6F);
			ClientMatch.send("event", "surf", Board.JUMP);
		} else if (ground) {
			// Glued to the slope as long as it goes down in steps.
			double drop = at.y - floor(p.level(), p, next, at.y, 1.2);
			fall = drop < 1.15 ? -Math.max(0.5, pace * 1.15) : 0;
		}
		boolean afloat = skims;
		skims = false;
		double top = surface(p.level(), next, at.y, fall);
		if (!Double.isNaN(top) && pace >= SKIMS && at.y + fall <= top + 0.02 && !hop) {
			fall = Math.min(0.5, top + 0.02 - at.y);
			skims = true;
		}
		if (afloat && !hop) {
			// Out of a lake again, although nothing there is firm enough to step up from.
			double shore = floor(p.level(), p, next.add(way.scale(p.getBbWidth())), at.y, 0) - at.y;
			if (shore > 0 && shore <= Board.BUMP) fall = Math.max(fall, shore + 0.01);
		}
		Board.climbs = pace > BUMPS;
		set = way.scale(pace).add(0, fall, 0);
		p.setDeltaMovement(set);
		p.fallDistance = 0;
		if (p.isUsingItem() && p.getUseItem() == Board.shield(p)) Minecraft.getInstance().gameMode.releaseUsingItem(p);
	}

	private static void land(LocalPlayer p) {
		double hard = Math.max(0, -fall), slope = slope(p);
		// A landing on a slope gives the fall back as speed.
		if (slope > 0.1) pace += Math.min(0.3, hard * Math.min(1, slope) * 0.35);
		// On flat ground a part of a deep fall still comes along. A hop is too low for that.
		else if (slope > -0.1) pace += Math.clamp((hard - 0.6) * 0.3, 0, 0.3);
		if (hard < 0.25) return;
		play(p, SoundEvents.SHIELD_BLOCK.value(), (float) Math.min(1, hard * 0.8), 1.1F);
		EventCamera.shake((float) Math.min(0.6, hard * 0.4));
	}

	private static void steer(LocalPlayer p, boolean ground) {
		float now = yaw(way), goal = p.getYRot() + (raw.right() == raw.left() ? 0 : raw.right() ? 38 : -38);
		float most = pace < 0.08 ? 25 : Mth.lerp((float) Math.min(1, pace / 1.4), 11, 5) * (ground ? 1 : 0.55F);
		float turn = Math.clamp(Mth.wrapDegrees(goal - now), -most, most);
		way = Vec3.directionFromRotation(0, now + turn);
		if (ground) pace *= 1 - Math.abs(turn) * 0.0009;
	}

	private static float yaw(Vec3 way) {
		return (float) Math.toDegrees(Math.atan2(-way.x, way.z));
	}

	private static void slide(LocalPlayer p) {
		if (skims) {
			pace *= 0.994;
			kick = 0;
			return;
		}
		double slope = slope(p);
		BlockState below = p.level().getBlockState(BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ()));
		boolean ice = below.getBlock().getFriction() > 0.9F, stuck = below.getBlock().getSpeedFactor() < 1;
		pace += slope * (slope > 0 ? 0.05 : 0.03);
		pace *= stuck ? 0.94 : ice ? 0.999 : 0.993;
		if (raw.backward()) pace *= 0.9;
		if (kick > 0) kick--;
		else if (raw.forward() && !raw.backward() && pace < PUSHED - 0.04 && slope > -0.6) {
			kick = KICK;
			rider(p).kick = KICK;
			ClientMatch.send("event", "surf", Board.KICK);
		}
		// The foot is on the ground for a part of the step only.
		if (kick > 3 && kick <= 9) pace = Math.max(pace, Math.min(PUSHED, pace + 0.032));
		pace = Math.max(0, pace);
		if (pace < 0.01) pace = 0;
	}

	/** Momentum carries: the faster, the flatter the flight. Not like Slow Falling, one always comes down. */
	private static void glide() {
		double strong = Math.min(1, pace / 0.9);
		double most = -Mth.lerp(strong, 3, 0.8);
		// Who already falls faster is not stopped in the air. The fall bends forward and becomes speed.
		if (fall < most) {
			double bend = (most - fall) * 0.15;
			fall += bend;
			pace += bend * 0.5;
		} else fall = Math.max((fall - (0.08 - 0.045 * strong)) * 0.98, most);
		pace *= 0.998;
		if (fall < 0 && pace > 0.2) pace += Math.min(0.011, -fall * 0.013) * strong;
		kick = 0;
	}

	/** Height of the ground at a place, at most so far below. */
	private static double floor(net.minecraft.world.level.Level level, Entity who, Vec3 at, double y, double deep) {
		var hit = level.clip(new ClipContext(new Vec3(at.x, y + 1.25, at.z), new Vec3(at.x, y - deep, at.z), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who));
		return hit.getType() == HitResult.Type.MISS ? y - deep : hit.getLocation().y;
	}

	/** Positive downhill, 1 for a block per block. */
	private static double slope(Entity p) {
		Vec3 at = p.position(), ahead = p == Minecraft.getInstance().player ? way : Vec3.directionFromRotation(0, RIDERS.get(p.getId()).yaw);
		double here = floor(p.level(), p, at.subtract(ahead.scale(0.7)), at.y, 3.5), there = floor(p.level(), p, at.add(ahead.scale(2.5)), at.y, 3.5);
		return Math.clamp((here - there) / 3.2, -1.2, 1.2);
	}

	/** The top of water or lava that the shield would dip into, or NaN. */
	private static double surface(net.minecraft.world.level.Level level, Vec3 at, double y, double falls) {
		for (int by = Mth.floor(y + 0.6); by >= Mth.floor(y + Math.min(0, falls) - 0.05); by--) {
			BlockPos pos = BlockPos.containing(at.x, by, at.z);
			FluidState fluid = level.getFluidState(pos);
			if (!fluid.isEmpty()) return by + fluid.getHeight(level, pos);
			if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) return Double.NaN;
		}
		return Double.NaN;
	}

	// ------------------------------------------------------------------ every tick

	static void tick(ClientLevel level) {
		LocalPlayer own = Minecraft.getInstance().player;
		if (riding && !can(own)) stop(own, true);
		RIDERS.entrySet().removeIf(e -> {
			boolean mine = own.getId() == e.getKey();
			Rider r = e.getValue();
			if (level.getEntity(e.getKey()) instanceof Player p && p.isAlive() && (mine ? riding : ++r.seen < 60)) {
				one(level, p, r, mine);
				return false;
			}
			if (level.getEntity(e.getKey()) instanceof Player p) Board.set(p, false);
			return true;
		});
	}

	private static void one(ClientLevel level, Player p, Rider r, boolean mine) {
		Vec3 at = p.position(), went = at.subtract(r.last);
		r.last = at;
		r.age++;
		ItemStack shield = Board.shield(p);
		if (!shield.isEmpty()) r.shield = shield;
		r.yawO = r.yaw;
		r.leanO = r.lean;
		r.pitchO = r.pitch;
		r.upO = r.up;
		r.swayO = r.sway;
		r.pace = went.horizontalDistance();
		float goal = mine ? yaw(way) : r.pace > 0.04 ? yaw(went) : r.yaw;
		float turn = Mth.wrapDegrees(goal - r.yaw) * (mine ? 0.8F : 0.5F);
		r.yaw += turn;
		r.lean += (Math.clamp(turn * (1.2F + (float) r.pace * 2.6F), -32, 32) - r.lean) * 0.28F;
		BlockPos under = BlockPos.containing(at.x, at.y - 0.2, at.z);
		r.fluid = !level.getFluidState(under).isEmpty();
		boolean ground = r.fluid || p.onGround() || !mine && at.y - floor(level, p, at, at.y, 0.3) < 0.2;
		boolean landed = ground && r.air > 4;
		r.air = ground ? 0 : r.air + 1;
		// The slope is made of steps, but nobody wants to feel them.
		if (r.air > 2 || Math.abs(went.y) > 2) {
			r.climb = went.y;
			r.height = Mth.lerp(0.5, r.height + went.y, at.y);
		} else {
			r.climb += (went.y - r.climb) * 0.25;
			r.height += r.climb;
			r.height += (at.y - r.height) * 0.3;
		}
		// Never into the ground, neither all of it nor the edge in a curve.
		r.height = Math.clamp(r.height, ground ? at.y : at.y - 0.45, at.y + 0.6);
		r.up = (float) (r.height - at.y) + (ground ? 0.3F * Mth.sin(Math.abs(r.lean) * Mth.DEG_TO_RAD) : 0);
		double steep = r.air > 2 ? Math.atan2(-went.y, Math.max(0.35, r.pace)) * 0.6 : Math.atan(slope(p)) * 0.8;
		r.pitch += ((float) Math.toDegrees(steep) - r.pitch) * 0.25F;
		r.sway += ((r.air > 2 ? 1 : 0) - r.sway) * 0.25F;
		if (r.kick > 0) {
			r.kick--;
			if (r.kick == 9) {
				BlockState floor = level.getBlockState(under);
				if (!floor.isAir()) floor.getSounds(level).stepSound().ifPresent(s -> play(p, s.value(), 0.6F, 0.8F));
			}
		}
		sound(p, r);
		dust(level, p, r, under, ground, landed);
	}

	private static void sound(Player p, Rider r) {
		int id = p.getId();
		var loop = HardwareView.loop(p, "surf", 0, () -> RIDERS.containsKey(id));
		if (loop == null) return;
		// In the air there is only the wind.
		loop.loud = r.air > 1 ? (float) Math.min(0.25, r.pace * 0.2) : (float) Math.min(0.9, r.pace * 1.1);
		loop.tone = (r.air > 1 ? 1.4F : r.fluid ? 1.2F : 0.75F) + (float) Math.min(0.5, r.pace * 0.35);
	}

	private static void dust(ClientLevel level, Player p, Rider r, BlockPos under, boolean ground, boolean landed) {
		Vec3 ahead = Vec3.directionFromRotation(0, r.yaw), side = Vec3.directionFromRotation(0, r.yaw + 90), tail = p.position().subtract(ahead.scale(0.55)).add(0, 0.1, 0);
		if (!ground) return;
		int many = landed ? 14 : r.pace > 0.12 ? 1 + (int) (r.pace * 3) + (int) (Math.abs(r.lean) * 0.12) : 0;
		// The edge that cuts into the ground throws up the most.
		double edge = Math.signum(r.lean) * Math.min(0.3, Math.abs(r.lean) * 0.02);
		BlockState floor = level.getBlockState(under);
		boolean lava = level.getFluidState(under).is(FluidTags.LAVA);
		for (int i = 0; i < many; i++) {
			Vec3 at = tail.add(side.scale(edge + RANDOM.nextGaussian() * 0.16)).add(ahead.scale(RANDOM.nextDouble() * 0.5));
			Vec3 fly = ahead.scale(-0.1 - r.pace * 0.15).add(side.scale(-edge * 0.6 + RANDOM.nextGaussian() * 0.06)).add(0, 0.12 + RANDOM.nextDouble() * 0.14, 0);
			if (lava) {
				level.addParticle(i % 3 == 0 ? ParticleTypes.LAVA : ParticleTypes.FLAME, at.x, at.y, at.z, fly.x, fly.y * 0.6, fly.z);
				if (i % 2 == 0) level.addParticle(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 0, 0.04, 0);
			} else if (r.fluid) {
				level.addParticle(ParticleTypes.SPLASH, at.x, at.y + 0.1, at.z, fly.x * 2, fly.y, fly.z * 2);
				if (i % 2 == 0) level.addParticle(ParticleTypes.CLOUD, at.x, at.y, at.z, fly.x * 0.3, 0.02, fly.z * 0.3);
			} else if (!floor.isAir()) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, floor), at.x, at.y, at.z, fly.x * 6, fly.y * 8, fly.z * 6);
		}
		// Iron on stone.
		if (!r.fluid && r.pace > 0.6 && !floor.isAir() && floor.requiresCorrectToolForDrops() && RANDOM.nextInt(2) == 0) level.addParticle(ParticleTypes.ELECTRIC_SPARK, tail.x + side.x * edge, tail.y, tail.z + side.z * edge, -ahead.x * 2, 1, -ahead.z * 2);
	}

	// ------------------------------------------------------------------ the picture

	private static float partial() {
		return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
	}

	/** One push of the foot from 0 to 1, below 0 for none. */
	private static float kick(Rider r, float partial) {
		return r.kick <= 0 ? -1 : (KICK - r.kick + partial) / KICK;
	}

	public static void extract(Entity entity, EntityRenderState state) {
		if (!(entity instanceof Player p) || !(state instanceof AvatarRenderState body)) return;
		Rider r = RIDERS.get(p.getId());
		if (r == null) {
			state.setData(LOOK, null);
			return;
		}
		float partial = partial(), yaw = Mth.rotLerp(partial, r.yawO, r.yaw), kick = kick(r, partial), head = body.bodyRot + body.yRot;
		Look look = new Look(yaw, Mth.lerp(partial, r.leanO, r.lean), Mth.lerp(partial, r.pitchO, r.pitch), Mth.lerp(partial, r.upO, r.up), kick, Mth.lerp(partial, r.swayO, r.sway), r.age + partial);
		state.setData(LOOK, look);
		// Sideways on the board, one foot in front. To push off, the body turns to where it goes.
		body.bodyRot = yaw + Mth.lerp(turned(kick), 68, 18);
		body.yRot = Math.clamp(Mth.wrapDegrees(head - body.bodyRot), -95, 95);
		body.walkAnimationSpeed = 0;
		body.isCrouching = false;
		boolean right = (Board.hand(p) == InteractionHand.MAIN_HAND) == (body.mainArm == HumanoidArm.RIGHT);
		if (right) {
			body.rightHandItemState.clear();
			body.rightArmPose = HumanoidModel.ArmPose.EMPTY;
		} else {
			body.leftHandItemState.clear();
			body.leftArmPose = HumanoidModel.ArmPose.EMPTY;
		}
	}

	private static float turned(float kick) {
		return kick < 0 ? 0 : Style.easeInOut(Math.min(1, Math.min(kick, 1 - kick) * 3.4F));
	}

	/** Leans and tips together with the board, around the ground below it. */
	static void pose(LivingEntityRenderState state, PoseStack pose) {
		Look l = state.getData(LOOK);
		if (l == null) return;
		float turn = l.yaw - state.bodyRot, crouch = 0.055F + 0.05F * l.sway;
		pose.translate(0, l.up + THICK - crouch, 0);
		pose.rotate(Axis.YP.rotationDegrees(-turn));
		pose.rotate(Axis.ZP.rotationDegrees(-l.lean));
		pose.rotate(Axis.XP.rotationDegrees(-l.pitch * 0.45F));
		pose.rotate(Axis.YP.rotationDegrees(turn));
	}

	public static void model(Model<?> model, Object state) {
		if (!(state instanceof AvatarRenderState body) || !(model instanceof PlayerModel m)) return;
		Look l = body.getData(LOOK);
		if (l == null) return;
		float kick = turned(l.kick), wave = EventView.calm() ? 0 : Mth.sin(l.time * 0.23F) * 0.07F, lean = l.lean * Mth.DEG_TO_RAD;
		// Wide on the board, and lower than usual.
		float wide = Mth.lerp(kick, 0.4F + 0.1F * l.sway, 0.06F);
		m.rightLeg.setRotation(0.05F, 0, wide);
		m.leftLeg.setRotation(-0.05F, 0, -wide);
		m.body.xRot = 0.1F + 0.2F * kick;
		if (kick > 0) {
			// The rear foot swings forward, touches the ground next to the board and pushes it away.
			float swing = l.kick < 0.35F ? Mth.lerp(l.kick / 0.35F, 0, -0.75F) : l.kick < 0.72F ? Mth.lerp((l.kick - 0.35F) / 0.37F, -0.75F, 0.95F) : Mth.lerp((l.kick - 0.72F) / 0.28F, 0.95F, 0);
			m.rightLeg.xRot = swing;
			m.rightLeg.x -= 1.6F * kick;
			m.rightLeg.y += 1.2F * kick;
			m.leftLeg.xRot = -0.1F * kick;
		}
		// Arms out for the balance, higher in the air and against the curve.
		float out = Mth.lerp(kick, 0.95F, 0.45F) + 0.55F * l.sway;
		if (body.rightArmPose == HumanoidModel.ArmPose.EMPTY || !body.isUsingItem) {
			m.rightArm.setRotation(-0.15F - kick * 0.5F * Mth.sin(l.kick * Mth.TWO_PI), 0, out + wave - lean * 0.6F);
			m.leftArm.setRotation(-0.25F + kick * 0.7F * Mth.sin(l.kick * Mth.TWO_PI), 0, -out - 0.15F + wave - lean * 0.6F);
		}
	}

	/** The shields themselves, handle up, also under the own feet. */
	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float partial) {
		if (RIDERS.isEmpty()) return;
		Minecraft client = Minecraft.getInstance();
		RIDERS.forEach((id, r) -> {
			Entity e = client.level.getEntity(id);
			if (e == null || r.shield.isEmpty() || EventCamera.hidden() == id) return;
			Vec3 at = e.getPosition(partial).subtract(camera);
			pose.pushPose();
			pose.translate(at.x, at.y + Mth.lerp(partial, r.upO, r.up) + 0.145, at.z);
			pose.rotate(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, r.yawO, r.yaw)));
			pose.rotate(Axis.ZP.rotationDegrees(Mth.lerp(partial, r.leanO, r.lean)));
			pose.rotate(Axis.XP.rotationDegrees(Mth.lerp(partial, r.pitchO, r.pitch)));
			// The long side points ahead, the painted one down.
			pose.mulPose(new Matrix4f(new Matrix3f(new Vector3f(1, 0, 0), new Vector3f(0, 0, 1), new Vector3f(0, -1, 0))));
			pose.scale(1.05F, 1.05F, 1.05F);
			// Items are drawn from their corner, the shield from its middle.
			pose.translate(0.5F, 0.5F, 0.5F);
			ItemStackRenderState state = new ItemStackRenderState();
			client.getItemModelResolver().updateForTopItem(state, r.shield, ItemDisplayContext.NONE, client.level, null, 0);
			state.submit(pose, out, LightCoordsUtil.getLightCoords(client.level, BlockPos.containing(e.getX(), e.getY() + 0.5, e.getZ())), OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		});
	}

	/** Nothing to see in the hand while it is under the feet. */
	public static boolean hides(InteractionHand hand) {
		LocalPlayer p = Minecraft.getInstance().player;
		return riding && p != null && Board.hand(p) == hand;
	}

	// ------------------------------------------------------------------ camera

	static void frame(float seconds) {
		LocalPlayer p = Minecraft.getInstance().player;
		Rider r = p == null || !riding ? null : RIDERS.get(p.getId());
		boolean calm = EventView.calm();
		float lean = r == null || calm ? 0 : Mth.lerp(partial(), r.leanO, r.lean) * 0.3F;
		float wide = r == null ? 0 : (float) Math.max(0, pace - 0.3) * (calm ? 0.04F : 0.15F);
		rolled += (lean - rolled) * (1 - (float) Math.exp(-seconds * 10));
		zoomed += (wide - zoomed) * (1 - (float) Math.exp(-seconds * 5));
	}

	static float roll() {
		return Math.abs(rolled) < 0.02F ? 0 : rolled;
	}

	static float zoom() {
		return 1 + zoomed;
	}

	/** The eyes glide down the slope with the shield instead of falling from step to step. */
	static double up(LocalPlayer p, float partial) {
		Rider r = riding ? RIDERS.get(p.getId()) : null;
		if (r == null) return 0;
		float kick = kick(r, partial);
		return Mth.lerp(partial, r.upO, r.up) + THICK - (kick < 0 || EventView.calm() ? 0 : 0.06 * Mth.sin(kick * Mth.PI));
	}

	static void hints(java.util.List<EventKeys.Hint> list) {
		LocalPlayer p = Minecraft.getInstance().player;
		if (p == null || Board.hand(p) == null || !riding && !EventView.active("shield_surf")) return;
		list.add(new EventKeys.Hint(Minecraft.getInstance().options.keyShift, riding ? "get_off" : "surf"));
	}

	static void draw(Draw d) {
		if (!riding) return;
		// Red over lava when it will not last much longer.
		int color = skims && pace < SKIMS + 0.15 ? Style.BAD : pace > 1.1 ? Style.GOLD : Style.WARM;
		// Beside the hotbar, where it covers neither the hints nor the rider.
		d.shadowed(Component.translatable("event.lockout.rollercoaster.speed", Math.round(pace * 72)), d.width() / 2F + 100, d.height() - 16, 1.3F, color);
	}
}
