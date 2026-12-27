package dev.lockout.client.events;

import dev.lockout.client.ClientMatch;
import dev.lockout.core.Grips;
import dev.lockout.events.Exoskeleton;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/**
 * How eight arms carry the own body. Nothing here flies: every tick the arms that hold something pull and push as hard as they can, and what
 * they do not manage is done by the ground. Where there is nothing to hold there is only the fall.
 */
final class ExoMotion {
	/** Up to so many ticks a key counts as tapped. */
	private static final int TAP = 6;
	/** At least so many arms stay where they are while another one looks for a new place. */
	private static final int KEEP = 3;
	/** How high the arms carry over open ground. */
	private static final double HIGH = 1.7;
	/** How far the body stays away from a wall and from a ceiling, and how fast it climbs. */
	private static final double GAP = 0.8, UNDER = 0.45, CLIMB = 0.42;

	private static final class Hold {
		Vec3 at, face;
		BlockPos block;
		/** Ticks until it carries, and since then. */
		double reaching;
		int held;
	}

	private static final Hold[] HOLDS = new Hold[Exoskeleton.ARMS];
	private static boolean walks, landing, uses, digs, pressed, spoiled, ours;
	private static Input raw = Input.EMPTY;
	private static Vec3 speed = Vec3.ZERO;
	private static int down, age, sent, next, landed, built = -100;
	private static float roll, lean;
	/** Under a ceiling, until somebody wants to go down or there is none any more. */
	private static boolean hanging;
	private static int bare;
	/** Where the surface is the body moves along, or null in the open. */
	private static Vec3 surface;

	private ExoMotion() {
	}

	static boolean walks() {
		return walks;
	}

	/** Ticks a hand needs for its way. */
	static double reach(double far) {
		return 2.5 + far * 0.16;
	}

	static void stop() {
		LocalPlayer p = Minecraft.getInstance().player;
		if (p != null && ours) p.setNoGravity(false);
		built = -100;
		surface = null;
		ours = hanging = walks = landing = uses = digs = pressed = false;
		for (int i = 0; i < HOLDS.length; i++) drop(i, false);
		speed = Vec3.ZERO;
	}

	/** Time is up: everybody is put down before the arms go in. */
	static void land() {
		landing = true;
		landed = 0;
		surface = null;
		hanging = false;
		LocalPlayer p = Minecraft.getInstance().player;
		if (!walks && !p.onGround() && !p.isInWater() && !p.isPassenger() && !p.getAbilities().flying) begin(p);
	}

	/** The arm has to work, so it cannot hold on. */
	static void lose(int arm) {
		drop(arm, true);
	}

	private static void drop(int arm, boolean tell) {
		if (HOLDS[arm] == null) return;
		HOLDS[arm] = null;
		ExoView.free(arm);
		if (tell) ClientMatch.send("event", "exo_free", arm);
	}

	// ------------------------------------------------------------------ keys

	static Input walk(Input in) {
		raw = in;
		if (walks) return Input.EMPTY;
		// Nobody has to sneak on a bridge that is still growing: at its end the feet wait for the next block.
		LocalPlayer p = Minecraft.getInstance().player;
		if (!uses || in.jump() || p == null || !p.onGround() || !(ExoView.builds() || p.tickCount - built < 12)) return in;
		if (ExoView.builds()) built = p.tickCount;
		Vec3 ahead = Vec3.directionFromRotation(0, p.getYRot()), side = Vec3.directionFromRotation(0, p.getYRot() + 90);
		Vec3 way = ahead.scale((in.forward() ? 1 : 0) - (in.backward() ? 1 : 0)).add(side.scale((in.right() ? 1 : 0) - (in.left() ? 1 : 0)));
		if (way.lengthSqr() < 0.1) return in;
		way = way.normalize().scale(0.35).add(p.getDeltaMovement().multiply(1, 0, 1));
		if (!p.level().noCollision(p, p.getBoundingBox().move(way.x, -1.1, way.z))) return in;
		return new Input(false, false, false, false, false, in.shift(), false);
	}

	private static void keys(LocalPlayer p) {
		Minecraft client = Minecraft.getInstance();
		boolean free = client.gui.screen() == null, use = free && client.options.keyUse.isDown(), hit = free && client.options.keyAttack.isDown();
		// The key itself, because with a switch for sneaking the game only tells every second press.
		boolean shift = free && raw.shift() != pressed || free && pressed && raw.shift();
		if (client.options.toggleCrouch().get() ? free && raw.shift() != pressed : !raw.shift() && pressed) {
			if (free && !spoiled && down <= TAP && !p.isPassenger() && !p.getAbilities().flying) toggle(p);
		}
		pressed = raw.shift();
		down = shift && raw.shift() ? down + 1 : 0;
		if (down == 0) spoiled = !free;
		spoiled |= use || hit;
		boolean building = use && (p.getMainHandItem().getItem() instanceof BlockItem || p.getOffhandItem().getItem() instanceof BlockItem);
		if (building != uses) ClientMatch.send("event", "exo_use", building ? 1 : 0);
		uses = building;
		boolean digging = hit && p.getMainHandItem().is(ItemTags.PICKAXES) && client.hitResult instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK;
		if (digging && (--sent <= 0 || !digs)) {
			BlockHitResult b = (BlockHitResult) client.hitResult;
			ClientMatch.send("event", String.format(Locale.ROOT, "exo_dig:%d,%d,%d", b.getBlockPos().getX(), b.getBlockPos().getY(), b.getBlockPos().getZ()), b.getDirection().get3DDataValue());
			sent = 4;
		} else if (!digging && digs && !hit) ClientMatch.send("event", "exo_dig", 0);
		digs = digging || digs && hit;
	}

	private static void toggle(LocalPlayer p) {
		if (landing) return;
		if (!walks) begin(p);
		else {
			walks = false;
			p.setNoGravity(false);
			ours = false;
			for (int i = 0; i < HOLDS.length; i++) drop(i, false);
			ClientMatch.send("event", "exo_walk", 0);
			HardwareView.play(p, "exo.servo", 0.6F, 0.75F);
		}
	}

	private static void begin(LocalPlayer p) {
		walks = true;
		hanging = false;
		age = 0;
		speed = p.getDeltaMovement();
		// Off the ground, so that the arms get room.
		if (p.onGround()) speed = new Vec3(speed.x, 0.45, speed.z);
		ClientMatch.send("event", "exo_walk", 1);
		HardwareView.play(p, "exo.servo", 0.7F, 1.2F);
	}

	// ------------------------------------------------------------------ the way

	static void move(LocalPlayer p) {
		if (!ExoView.worn()) {
			if (walks || ours) stop();
			return;
		}
		if (!p.isAlive()) {
			stop();
			return;
		}
		keys(p);
		if (!walks) return;
		if (p.isPassenger() || p.isSleeping() || p.getAbilities().flying) {
			toggle(p);
			return;
		}
		age++;
		// What a wall or the ground has taken away is gone.
		Vec3 real = p.position().subtract(p.xo, p.yo, p.zo);
		boolean blocked = p.horizontalCollision;
		if (age > 1) {
			if (blocked) speed = new Vec3(Math.abs(real.x) < Math.abs(speed.x) * 0.5 ? real.x : speed.x, speed.y, Math.abs(real.z) < Math.abs(speed.z) * 0.5 ? real.z : speed.z);
			if (p.verticalCollision && !(p.onGround() && speed.y > 0)) speed = new Vec3(speed.x, real.y, speed.z);
		}
		Vec3 middle = p.position().add(0, p.getBbHeight() * 0.65, 0);
		boolean still = !landing && !raw.forward() && !raw.backward() && !raw.left() && !raw.right() && !raw.jump() && down <= TAP;
		// On the way down the arms climb like on every other way. If they take too long, they let go, and the server makes the fall a soft one.
		Vec3 wish = landing ? new Vec3(0, -1, 0) : wish(p);
		boolean tired = landing && ++landed > 110;
		Vec3 climb = landing ? null : climb(p, still, blocked);
		if (climb != null) wish = climb;
		Vec3 heading = wish.lengthSqr() > 0.0004 ? wish.normalize() : p.getLookAngle();
		int holding = 0, taken = 0;
		for (int i = 0; i < HOLDS.length; i++) {
			Hold h = HOLDS[i];
			if (h == null) continue;
			if (tired || !ExoView.spare(i) || h.at.distanceTo(middle) > Grips.REACH + 1.5 || p.level().getBlockState(h.block).getCollisionShape(p.level(), h.block).isEmpty()) {
				drop(i, true);
				continue;
			}
			taken++;
			if (h.reaching > 0) {
				if (--h.reaching <= 0 && !still) speed = speed.add(h.at.subtract(middle).normalize().scale(0.05));
			} else {
				h.held++;
				holding++;
			}
		}
		// Hand over hand: only one lets go at a time, always the one that is furthest behind.
		if (!still && holding > KEEP) {
			int last = -1;
			double least = holding > KEEP + 1 && speed.length() > 0.5 ? 1 : -1.8;
			for (int i = 0; i < HOLDS.length; i++) {
				Hold h = HOLDS[i];
				if (h == null || h.reaching > 0) continue;
				double before = h.at.subtract(middle).dot(heading);
				if (surface != null) before -= Math.max(0, h.at.distanceTo(middle) - 4.5);
				if (h.held > 70) before -= 20;
				else if (h.held > 34) before -= 1;
				if (before >= least) continue;
				least = before;
				last = i;
			}
			if (last >= 0) {
				drop(last, true);
				holding--;
				taken--;
				next = last;
			}
		}
		int looks = tired ? 0 : age < 3 ? HOLDS.length : 3;
		for (int k = 0; k < HOLDS.length && looks > 0; k++) {
			int i = next++ % HOLDS.length;
			if (HOLDS[i] != null || !ExoView.spare(i)) continue;
			looks--;
			if (search(p, i, middle, heading, still)) taken++;
		}
		double[][] arms = new double[holding][];
		int[] which = new int[holding];
		int n = 0;
		double floor = 0;
		for (int i = 0; i < HOLDS.length && n < holding; i++) {
			Hold h = HOLDS[i];
			if (h == null || h.reaching > 0) continue;
			which[n] = i;
			Vec3 way = h.at.subtract(middle);
			if (way.y < -0.5 && h.face.y > 0.5) floor++;
			arms[n++] = new double[]{way.x, way.y, way.z};
		}
		// Calm by itself, fast for whoever sprints.
		double pace = raw.sprint() ? Grips.pace(arms) * 1.15 : holding == 0 ? 0 : Math.max(0.38, Grips.pace(arms) * 0.6);
		Vec3 goal = climb != null ? climb.scale(raw.sprint() ? 1.5 : 1) : wish.scale(pace);
		if (landing) goal = new Vec3(0, height(p) < 2 ? -0.22 : -0.45, 0);
		else if (climb == null) {
			// Over open ground there is nothing above to hang on, so the arms are legs. Those want to be neither stretched nor folded.
			if (holding > 0 && floor / holding > 0.6 && Math.abs(goal.y) < 0.35 && down <= TAP && !raw.jump()) goal = new Vec3(goal.x, Math.clamp((HIGH - height(p)) * 0.16, -0.3, 0.3), goal.z);
			if (still && holding > 2 && !EventView.calm()) goal = goal.add(0, Math.sin(age * 0.07) * 0.006, 0);
		}
		double[] load = new double[n], v = Grips.step(new double[]{speed.x, speed.y, speed.z}, new double[]{goal.x, goal.y, goal.z}, arms, load);
		for (int k = 0; k < n; k++) ExoView.load(which[k], load[k]);
		speed = new Vec3(v[0], v[1], v[2]);
		if (speed.length() > 1.7) speed = speed.normalize().scale(1.7);
		if (landing && speed.y < -0.5) speed = new Vec3(speed.x, -0.5, speed.z);
		ours = true;
		p.setNoGravity(true);
		p.setDeltaMovement(speed);
		p.resetFallDistance();
		Vec3 side = Vec3.directionFromRotation(0, p.getYRot() + 90);
		lean = (float) Math.clamp(speed.dot(side) * 3, -2, 2);
	}

	private static double free(LocalPlayer p, Vec3 from, Vec3 way, double far) {
		BlockHitResult hit = p.level().clip(new ClipContext(from, from.add(way.scale(far)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
		return hit.getType() == HitResult.Type.MISS ? far + 1 : hit.getLocation().distanceTo(from);
	}

	/**
	 * Along walls and ceilings the keys mean what a climber expects: forward goes up a wall and over its edge, and hand over hand
	 * along a ceiling.
	 *
	 * @return the speed the body should have, or null where there is nothing to climb
	 */
	private static Vec3 climb(LocalPlayer p, boolean still, boolean blocked) {
		Vec3 up = new Vec3(0, 1, 0), flat = Vec3.directionFromRotation(0, p.getYRot()), side = Vec3.directionFromRotation(0, p.getYRot() + 90), feet = p.position();
		double ahead = (raw.forward() ? 1 : 0) - (raw.backward() ? 1 : 0), aside = (raw.right() ? 1 : 0) - (raw.left() ? 1 : 0);
		boolean sinks = down > TAP, looksDown = p.getXRot() > 40;
		double wide = 1.5 + Math.min(1.5, speed.horizontalDistance() * 3);
		double low = free(p, feet.add(0, 0.15, 0), flat, wide), mid = free(p, feet.add(0, 1.1, 0), flat, wide), wall = Math.min(low, mid), above = free(p, feet.add(0, p.getBbHeight(), 0), up, 3.5);
		surface = null;
		if (above > 3.5) {
			if (hanging && ++bare > 4) hanging = false;
		} else {
			bare = 0;
			if (raw.jump() && above < 2.5 || above < 1.4 && (raw.forward() && p.getXRot() < -12 || wall <= wide && speed.y > 0.1)) hanging = true;
		}
		if (sinks || looksDown && raw.forward()) hanging = false;
		if (hanging) {
			surface = up;
			Vec3 way = flat.scale(ahead).add(side.scale(aside));
			if (way.lengthSqr() > 0.01) way = way.normalize().scale(0.38);
			double y = Math.clamp((above > 3.5 ? 0 : above - UNDER) * 0.25, -0.3, 0.3);
			// A beam in the way: under it and up again behind it.
			if (blocked && ahead > 0 && free(p, feet.add(0, -1.3, 0), flat, 1.5) > 1.5) y = -0.3;
			// The end of the ceiling, and the eyes are up: around the edge and on top of it.
			if (above > 3.5 && p.getXRot() < -12 && ahead > 0) y = 0.34;
			return way.add(0, y, 0);
		}
		if (wall > wide) return null;
		surface = flat;
		if (sinks) return flat.scale((wall - GAP) * 0.2).add(0, -CLIMB, 0);
		if (raw.jump()) return flat.scale((wall - GAP) * 0.2).add(side.scale(aside * 0.3)).add(0, CLIMB, 0);
		if (still) return Vec3.ZERO;
		if (ahead < 0 && !looksDown) {
			// Backwards is down, and away from the wall on the ground.
			return height(p) < 1 ? null : flat.scale((wall - GAP) * 0.2).add(side.scale(aside * 0.3)).add(0, -CLIMB, 0);
		}
		double y = ahead <= 0 ? 0 : looksDown ? -CLIMB : CLIMB, in = Math.clamp((wall - GAP) * 0.25, -0.15, 0.4);
		// Only the feet still see the wall: the body is over the edge.
		if (y > 0 && mid > wide) {
			in = 0.24;
			y = low < 0.75 ? 0.3 : 0.2;
		}
		return flat.scale(in).add(side.scale(aside * 0.3)).add(0, y, 0);
	}

	private static double height(LocalPlayer p) {
		Vec3 from = p.position().add(0, 0.2, 0);
		BlockHitResult hit = p.level().clip(new ClipContext(from, from.add(0, -9, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
		return hit.getType() == HitResult.Type.MISS ? 9 : from.y - hit.getLocation().y;
	}

	private static Vec3 wish(LocalPlayer p) {
		Vec3 look = p.getLookAngle(), side = Vec3.directionFromRotation(0, p.getYRot() + 90), goal = Vec3.ZERO;
		if (raw.forward()) goal = goal.add(look);
		if (raw.backward()) goal = goal.subtract(look.multiply(1, 0.4, 1));
		if (raw.right()) goal = goal.add(side);
		if (raw.left()) goal = goal.subtract(side);
		if (raw.jump()) goal = goal.add(0, 0.9, 0);
		if (down > TAP) goal = goal.add(0, -0.9, 0);
		return goal.lengthSqr() > 0.01 ? goal.normalize() : Vec3.ZERO;
	}

	/** To the right along the surface, across the way. */
	private static Vec3 span(Vec3 heading) {
		Vec3 right = Vec3.directionFromRotation(0, Minecraft.getInstance().player.getYRot() + 90);
		return surface.y > 0.5 || Math.abs(heading.y) > 0.5 ? right : new Vec3(0, 1, 0);
	}

	/** The faster, the further ahead: an arm that is beside the body as soon as it has got there helps nobody. */
	private static double ahead() {
		return surface != null ? 3 + speed.length() * 3 : Math.min(15, 5 + speed.length() * 10);
	}

	/** An arm feels around on its own side for the best place ahead. */
	private static boolean search(LocalPlayer p, int arm, Vec3 middle, Vec3 heading, boolean still) {
		var random = p.getRandom();
		Vec3 side = heading.cross(new Vec3(0, 1, 0));
		side = side.lengthSqr() < 0.04 ? Vec3.directionFromRotation(0, p.getYRot() + 90) : side.normalize();
		Vec3 up = side.cross(heading);
		double s = arm % 2 == 0 ? 1 : -1, row = arm / 2;
		BlockHitResult best = null;
		double most = -99;
		for (int k = 0; k < 9; k++) {
			double a = still ? random.nextDouble() * 1.4 - 0.7 : 0.4 + random.nextDouble() * 1.1, b = 0.1 + random.nextDouble() * (still || row > 1 ? 1 : 0.7), c = still || k % 3 == 0 ? 1.1 - row * 0.7 + random.nextGaussian() * 0.55 : 0.5 - row * 0.3 + random.nextGaussian() * 0.25;
			Vec3 way = heading.scale(a).add(side.scale(s * b)).add(up.scale(c));
			// Along a surface the hands go there and nowhere else.
			if (surface != null && k < 6) way = surface.scale(1).add(heading.scale(still ? random.nextDouble() * 2 - 1 : 0.2 + random.nextDouble() * 1.7)).add(span(heading).scale(s * (0.25 + random.nextDouble() * 1.1)));
			// Something under the feet is better than nothing at all.
			if (k == 8) way = heading.scale(0.6).add(side.scale(s * 0.5)).add(0, -1.2, 0);
			if (way.lengthSqr() < 0.01) continue;
			way = way.normalize();
			BlockHitResult hit = p.level().clip(new ClipContext(middle, middle.add(way.scale(Grips.REACH - 1)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
			if (hit.getType() != HitResult.Type.BLOCK) continue;
			Vec3 to = hit.getLocation().subtract(middle);
			double far = to.length();
			boolean ground = hit.getDirection() == Direction.UP && to.y < -0.5;
			if (far < (surface != null ? 0.9 : 1.3) || ground && far > 6.5) continue;
			double score = still ? -Math.abs(far - (surface != null ? 2.5 : 4.5)) * 0.4 : Math.min(ahead(), to.dot(heading)) - Math.abs(far - ahead()) * 0.25;
			score += surface != null ? to.normalize().dot(surface) * 2.5 : to.y > 1 ? 2.2 : 0;
			if (ground) score -= 2.5;
			for (Hold h : HOLDS) if (h != null) score -= Math.max(0, (surface != null ? 1.3 : 2.2) - h.at.distanceTo(hit.getLocation())) * 2.5;
			if (score <= most) continue;
			most = score;
			best = hit;
		}
		if (best == null || !still && best.getLocation().subtract(middle).dot(heading) < -1) return false;
		Hold h = new Hold();
		h.at = best.getLocation();
		h.face = Vec3.atLowerCornerOf(best.getDirection().getUnitVec3i());
		h.block = best.getBlockPos();
		h.reaching = reach(h.at.distanceTo(middle));
		HOLDS[arm] = h;
		ExoView.grip(arm, h.at, h.face);
		ClientMatch.send("event", String.format(Locale.ROOT, "exo_grip:%d:%.2f,%.2f,%.2f", arm, h.at.x, h.at.y, h.at.z), best.getDirection().get3DDataValue());
		return true;
	}

	static void frame(float seconds) {
		float goal = walks && !EventView.calm() ? lean : 0;
		roll = Mth.lerp(1 - (float) Math.exp(-seconds * 5), roll, goal);
	}

	/** The horizon tips a little into the curve. */
	static float roll() {
		return Math.abs(roll) < 0.01F ? 0 : roll;
	}
}
