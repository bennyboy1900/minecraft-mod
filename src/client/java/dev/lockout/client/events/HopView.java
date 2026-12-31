package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.Phase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Bunny Hop: the jumps, because players move themselves in Minecraft, the ring that shows when to press, and the sounds. */
public final class HopView {
	/** Ticks before and after the landing in which a jump counts. */
	private static final int WINDOW = 4;
	/** Three times within so many ticks is hammering, not timing. */
	private static final int HAMMER = 9;
	/** After so many good jumps in a row it gets no faster. */
	private static final int MOST = 14;
	/** The ring starts to close this many ticks before the landing. */
	private static final int CLOSING = 16;
	/** Major pentatonic scale over two octaves. No jump ever sounds wrong after the one before. */
	private static final int[] TUNE = {0, 2, 4, 7, 9, 12, 14, 16, 19, 21, 24};

	private record Ring(Vec3 at, float since, int chain) {
	}

	private record Note(Holder<SoundEvent> sound, float loud, float pitch, int at) {
	}

	private static final List<Ring> RINGS = new ArrayList<>();
	private static final List<Note> NOTES = new ArrayList<>();
	private static final int[] PRESSES = {-100, -100, -100};
	private static boolean held;
	private static int pressed = 100, air, ground, chain, best, ticks;
	private static double pace;
	private static Vec3 way = new Vec3(0, 0, 1), spot;
	private static int landing = -1;
	private static float praised = -100, missed = -100, dipped = -100, zoomed;
	private static boolean perfect, through;

	private HopView() {
	}

	static void clear() {
		RINGS.clear();
		NOTES.clear();
		rest();
		best = 0;
		praised = missed = dipped = -100;
		zoomed = 0;
	}

	private static void rest() {
		chain = 0;
		pace = 0;
		air = 0;
		ground = 100;
		pressed = 100;
		spot = null;
		landing = -1;
	}

	/** Ticks until the feet touch the ground, or -1 while nobody can tell. */
	public static int due() {
		return landing;
	}

	public static int chain() {
		return chain;
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		if (!what.equals("hop")) return false;
		Entity who = Minecraft.getInstance().level.getEntity(tag.getIntOr("entity", -1));
		int value = tag.getIntOr("value", 0);
		if (who == null || who == Minecraft.getInstance().player || value == 0) return true;
		RINGS.add(new Ring(at, now, value));
		play(who, SoundEvents.NOTE_BLOCK_CHIME, 0.7F, pitch(value));
		play(who, SoundEvents.BREEZE_JUMP, 0.5F, 1.3F);
		return true;
	}

	private static void play(Entity at, Holder<SoundEvent> sound, float loud, float pitch) {
		play(at, sound.value(), loud, pitch);
	}

	private static void play(Entity at, SoundEvent sound, float loud, float pitch) {
		at.level().playLocalSound(at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, loud, pitch, false);
	}

	private static float pitch(int chain) {
		return tone(TUNE[Math.clamp(chain - 1, 0, TUNE.length - 1)]);
	}

	/** Half steps above the lowest note, up to 24. */
	private static float tone(int step) {
		return (float) Math.pow(2, (Math.min(24, step) - 12) / 12.0);
	}

	// ------------------------------------------------------------------ the jumps

	/** After the tick of the player: whether that was a good jump, and the movement of the next tick. */
	static void move(LocalPlayer p) {
		boolean jump = p.input.keyPresses.jump(), tap = false;
		// A quick tap can begin and end between two ticks. It counts just as much.
		while (Minecraft.getInstance().options.keyJump.consumeClick()) tap = true;
		boolean press = !held && (jump || tap);
		held = jump;
		if (!EventView.active("bunny_hop") || p.isPassenger() || p.getAbilities().flying || p.isFallFlying() || p.isSpectator() || RideView.riding()) {
			rest();
			if (through) leaves(p, false);
			return;
		}
		ticks++;
		// Treetops are no ceiling, only something to land on.
		if (!through || ticks % 20 == 0) leaves(p, true);
		if (press) {
			PRESSES[0] = PRESSES[1];
			PRESSES[1] = PRESSES[2];
			PRESSES[2] = ticks;
			pressed = 0;
		} else pressed = Math.min(100, pressed + 1);
		boolean clean = PRESSES[2] - PRESSES[0] > HAMMER;
		ground = Math.min(100, ground + 1);
		if (p.onGround() || skims(p)) {
			if (air > (chain > 0 ? 0 : 2)) {
				ground = 0;
				dipped = EventView.now();
				if (clean && pressed <= WINDOW) {
					hop(p, pressed);
					return;
				}
			}
			air = 0;
			if (ground <= WINDOW && press && clean) {
				hop(p, ground);
				return;
			}
			if (ground > WINDOW && chain > 0) miss(p);
		} else {
			// The game itself has just jumped, or the speed has carried over an edge right after the landing. Both still count.
			if (ground <= WINDOW && press && clean) {
				hop(p, ground);
				return;
			}
			if (air == 0 && jump && p.getDeltaMovement().y > 0.2 && chain > 0) miss(p);
			air++;
			if (chain > 0 && (p.isInWater() || p.isInLava())) miss(p);
			if (chain > 0) glide(p);
		}
		foresee(p);
	}

	private static void leaves(LocalPlayer p, boolean on) {
		through = on;
		Phase.perch(p, on);
	}

	/** @param off how many ticks it was away from the landing */
	private static void hop(LocalPlayer p, int off) {
		chain++;
		best = Math.max(best, chain);
		perfect = off <= 1;
		int n = Math.min(MOST, chain);
		Vec3 v = p.getDeltaMovement(), wish = wish(p);
		if (wish == null) wish = v.horizontalDistance() > 0.05 ? v.multiply(1, 0, 1).normalize() : Vec3.directionFromRotation(0, p.getYRot());
		way = wish;
		pace = 0.3 + 0.13 * n;
		air = 1;
		// One press is good for one jump.
		ground = pressed = 100;
		p.setDeltaMovement(way.x * pace, 0.42 + 0.11 * n, way.z * pace);
		p.setOnGround(false);
		p.fallDistance = 0;
		ClientMatch.send("event", "hop", chain);
		float now = EventView.now();
		praised = now;
		RINGS.add(new Ring(p.position(), now, chain));
		sing(p);
		if (chain >= 4) EventCamera.shake(Math.min(0.5F, chain * 0.035F));
		foresee(p);
	}

	/** Every good jump is one note higher. A soft thud and a gust below it, and a little run upwards for every fifth. */
	private static void sing(LocalPlayer p) {
		float tone = pitch(chain);
		play(p, SoundEvents.NOTE_BLOCK_CHIME, 1, tone);
		play(p, SoundEvents.NOTE_BLOCK_BELL, perfect ? 0.7F : 0.35F, tone);
		play(p, SoundEvents.NOTE_BLOCK_BASEDRUM, 0.8F, 0.8F);
		play(p, SoundEvents.BREEZE_JUMP, 0.45F + 0.03F * Math.min(10, chain), 1.5F - 0.04F * Math.min(12, chain));
		if (perfect) later(SoundEvents.AMETHYST_BLOCK_CHIME, 0.9F, Math.min(2, tone * 1.2F), 2);
		if (chain % 5 == 0) {
			int base = TUNE[Math.clamp(chain - 1, 0, TUNE.length - 1)] - 12;
			for (int i = 0; i < 4; i++) later(SoundEvents.NOTE_BLOCK_BELL.value(), 0.8F, tone(Math.max(0, base) + new int[]{0, 4, 7, 12}[i]), 2 + i * 2);
			later(SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.6F, 1.2F, 8);
		}
	}

	private static void later(SoundEvent sound, float loud, float pitch, int in) {
		NOTES.add(new Note(Holder.direct(sound), loud, pitch, ticks + in));
	}

	private static void miss(LocalPlayer p) {
		if (chain >= 2) {
			missed = EventView.now();
			play(p, SoundEvents.NOTE_BLOCK_BASS, 0.9F, 0.6F);
			play(p, SoundEvents.FIRE_EXTINGUISH, 0.35F, 1.4F);
		}
		chain = 0;
		pace = 0;
		p.setDeltaMovement(p.getDeltaMovement().multiply(0.2, 1, 0.2));
		ClientMatch.send("event", "hop", 0);
	}

	/** Where the keys point to, or null without any. */
	private static Vec3 wish(LocalPlayer p) {
		Input in = p.input.keyPresses;
		int ahead = (in.forward() ? 1 : 0) - (in.backward() ? 1 : 0), side = (in.left() ? 1 : 0) - (in.right() ? 1 : 0);
		return ahead == 0 && side == 0 ? null : Vec3.directionFromRotation(0, p.getYRot() - (float) Math.toDegrees(Math.atan2(side, ahead)));
	}

	/** Nothing is lost in the air, and the way follows the eyes in a wide curve. */
	private static void glide(LocalPlayer p) {
		if (p.horizontalCollision) pace = Math.min(pace, Math.max(0.12, p.position().subtract(p.xo, p.yo, p.zo).horizontalDistance()));
		Vec3 wish = wish(p);
		if (wish == null) pace *= 0.985;
		else {
			float now = yaw(way), turn = Mth.wrapDegrees(yaw(wish) - now);
			// Backwards is the brake.
			if (Math.abs(turn) > 130) pace *= 0.92;
			else way = Vec3.directionFromRotation(0, now + Math.clamp(turn, -7, 7));
		}
		p.setDeltaMovement(way.x * pace, p.getDeltaMovement().y, way.z * pace);
		p.fallDistance = 0;
	}

	private static float yaw(Vec3 way) {
		return (float) Math.toDegrees(Math.atan2(-way.x, way.z));
	}

	/** With some speed water and lava carry for as long as the window is open, like a stone that skips. */
	private static boolean skims(LocalPlayer p) {
		if (chain < 2 || ground >= WINDOW && air == 0 || p.getDeltaMovement().y > 0.05) return false;
		double fell = Math.max(0, p.yo - p.getY());
		for (int y = Mth.floor(p.getY() + fell + 0.1); y >= Mth.floor(p.getY() - 0.1); y--) {
			BlockPos pos = BlockPos.containing(p.getX(), y, p.getZ());
			var fluid = p.level().getFluidState(pos);
			if (fluid.isEmpty()) continue;
			if (!p.level().getFluidState(pos.above()).isEmpty()) return false;
			double top = y + fluid.getHeight(p.level(), pos) + 0.01;
			if (top > p.getY() + fell + 0.1 || top < p.getY() - 0.1) return false;
			p.setPos(p.getX(), top, p.getZ());
			p.setDeltaMovement(p.getDeltaMovement().multiply(1, 0, 1));
			p.setOnGround(true);
			p.fallDistance = 0;
			return true;
		}
		return false;
	}

	/** Follows the flight ahead of time until it meets the ground. */
	private static void foresee(LocalPlayer p) {
		landing = -1;
		if (p.onGround() || p.isInWater()) {
			spot = null;
			return;
		}
		Vec3 at = p.position(), v = p.getDeltaMovement();
		for (int i = 1; i < 160; i++) {
			Vec3 next = at.add(v);
			BlockHitResult hit = p.level().clip(new ClipContext(at, next, ClipContext.Block.COLLIDER, chain >= 2 ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE, p));
			// One corner of the body on an edge is enough to land.
			if (v.y < 0 && (hit.getType() == HitResult.Type.MISS || hit.getDirection() != Direction.UP)) for (int k = 0; k < 4; k++) {
				double half = p.getBbWidth() / 2 - 0.02;
				Vec3 corner = new Vec3(k % 2 == 0 ? half : -half, 0, k < 2 ? half : -half);
				BlockHitResult edge = p.level().clip(new ClipContext(at.add(corner), next.add(corner), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
				if (edge.getType() == HitResult.Type.MISS || edge.isInside() || edge.getDirection() != Direction.UP) continue;
				spot = edge.getLocation().subtract(corner);
				landing = i;
				return;
			}
			if (hit.getType() != HitResult.Type.MISS && !hit.isInside() && !(v.y > 0 && p.level().getBlockState(hit.getBlockPos()).is(BlockTags.LEAVES))) {
				if (hit.getDirection() == Direction.UP) {
					spot = hit.getLocation();
					landing = i;
					return;
				}
				// Down along the wall, or down from the ceiling.
				v = hit.getDirection() == Direction.DOWN ? new Vec3(v.x, 0, v.z) : new Vec3(0, v.y, 0);
				at = hit.getLocation().add(hit.getDirection().getUnitVec3().scale(0.01));
			} else at = next;
			double drag = chain > 0 ? 1 : 0.91;
			v = new Vec3(v.x * drag, (v.y - p.getGravity()) * 0.98, v.z * drag);
		}
		spot = null;
	}

	// ------------------------------------------------------------------ picture

	static void tick(ClientLevel level) {
		float now = EventView.now();
		RINGS.removeIf(r -> now > r.since + 14 || now < r.since - 5);
		LocalPlayer p = Minecraft.getInstance().player;
		if (p == null) return;
		NOTES.removeIf(n -> {
			if (n.at > ticks) return false;
			play(p, n.sound, n.loud, n.pitch);
			return true;
		});
		if (chain >= 3 && air > 1) {
			Vec3 v = p.getDeltaMovement();
			for (int i = 0; i < Math.min(3, chain / 3); i++) level.addParticle(chain >= 10 ? ParticleTypes.END_ROD : ParticleTypes.CLOUD, p.getRandomX(0.6), p.getY() + 0.1, p.getRandomZ(0.6), -v.x * 0.1, 0.01, -v.z * 0.1);
		}
	}

	private static int color(int chain) {
		return chain >= 10 ? 0xFFFF7AE0 : chain >= 5 ? Style.GOLD : 0xFF7FE8FF;
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		for (Ring r : RINGS) {
			float t = (now - r.since) / 14;
			if (t < 0 || t > 1) continue;
			double far = (1.2 + Math.min(14, r.chain) * 0.3) * Style.easeOut(t) + 0.3;
			int c = color(r.chain);
			World3D.ring(pose, out, camera, r.at.add(0, 0.06, 0), far * 0.72, far, Style.alpha(c, 0), Style.alpha(c, 0.9F * (1 - t)));
		}
		if (!EventView.active("bunny_hop") || spot == null || landing < 0) return;
		float left = landing - partial;
		// Where it goes down, seen from far away, and the ring that closes exactly at the landing.
		double size = 0.7 + Math.min(1.6, spot.distanceTo(camera) * 0.025);
		boolean open = left <= WINDOW;
		int c = open ? 0xFF8CFF7A : color(chain + 1);
		World3D.ring(pose, out, camera, spot.add(0, 0.07, 0), size * 0.8, size, Style.alpha(c, 0.9F), Style.alpha(c, 0.9F));
		World3D.ring(pose, out, camera, spot.add(0, 0.05, 0), 0, size * 0.8, Style.alpha(c, open ? 0.5F : 0.1F), Style.alpha(c, open ? 0.5F : 0.25F));
		if (left < CLOSING) {
			double wide = size * (1 + left * 0.22);
			World3D.ring(pose, out, camera, spot.add(0, 0.08, 0), wide * 0.92, wide, Style.alpha(0xFFFFFFFF, 0.8F), Style.alpha(0xFFFFFFFF, 0.8F));
		}
	}

	static void frame(float seconds) {
		float goal = chain > 0 && !EventView.calm() ? (float) Math.min(0.32, pace * 0.15) : 0;
		zoomed += (goal - zoomed) * (1 - (float) Math.exp(-seconds * 5));
	}

	static float zoom() {
		return 1 + zoomed;
	}

	/** The knees give way for a moment. */
	static double dip() {
		float t = (EventView.now() - dipped) / 6;
		return t < 0 || t > 1 || EventView.calm() ? 0 : -0.14 * Mth.sin(t * Mth.PI);
	}

	static void draw(Draw d) {
		float now = EventView.now(), x = d.width() / 2F, y = d.height() / 2F;
		if (landing >= 0) {
			float left = landing - Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
			// Two brackets close around the crosshair: together at the landing, green while it counts.
			if (left < CLOSING) {
				float gap = 7 + Math.max(0, left) * 2.6F, in = 1 - Math.max(0, left - WINDOW) / CLOSING;
				int c = left <= WINDOW ? 0xFF8CFF7A : Style.alpha(0xFFFFFFFF, 0.25F + 0.6F * in);
				for (int s = -1; s <= 1; s += 2) {
					d.rect(x + s * gap - 1, y - 7, 2, 14, c);
					d.rect(x + s * gap - (s > 0 ? 3 : 0) - (s < 0 ? 0 : -1) , y - 7, 3, 2, c);
					d.rect(x + s * gap - (s > 0 ? 3 : 0) - (s < 0 ? 0 : -1), y + 5, 3, 2, c);
				}
			}
		}
		float praise = now - praised;
		if (chain > 0) {
			float pop = praise < 0 ? 0 : 1 + 0.7F * Math.max(0, 1 - praise / 6);
			d.centeredShadowed(Component.literal("×" + chain), x, y + 24 - 4 * pop, 1.7F * (EventView.calm() ? 1 : pop), color(chain));
			if (praise < 16) d.centeredShadowed(Component.translatable("event.lockout.bunny_hop." + (perfect ? "perfect" : "good")), x, y + 42, 0.9F, Style.alpha(perfect ? 0xFF8CFF7A : 0xFFFFFFFF, Math.min(1, (16 - praise) / 6)));
			d.shadowed(Component.translatable("event.lockout.rollercoaster.speed", Math.round(pace * 72)), x + 100, d.height() - 16, 1.3F, color(chain));
		} else if (now - missed < 24) {
			d.centeredShadowed(Component.translatable("event.lockout.bunny_hop.missed"), x, y + 26, 1.1F, Style.alpha(Style.BAD, Math.min(1, (24 - now + missed) / 8)));
		} else if (best == 0) d.centeredShadowed(Component.translatable("event.lockout.bunny_hop.how"), x, y + 26, 0.9F, Style.WARM);
	}
}
