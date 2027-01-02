package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Running without a limit, dashing and running along walls: controls, camera and trails. */
public final class Rush {
	private record Streak(Vec3 from, Vec3 to, float yaw, float at, int entity) {
	}

	private static final int DASH = 5;
	private static final List<Streak> STREAKS = new ArrayList<>();
	private static double speed;
	private static double kept;
	private static boolean skims;
	/** The tick before last. Right in front of a wall the last one is cut short. */
	private static double earlier;
	private static float shown;
	private static Direction wall;
	private static Direction left;
	private static int wallTicks;
	private static int pause;
	private static boolean jumpHeld;
	private static float roll;
	private static float dashed = -100;

	private Rush() {
	}

	static void clear() {
		STREAKS.clear();
		Sonic.clear();
		speed = 0;
		kept = 0;
		shown = 0;
		wall = null;
		left = null;
		roll = 0;
		dashed = -100;
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		switch (what) {
			case "dash" -> {
				Entity who = Minecraft.getInstance().level.getEntity(tag.getIntOr("entity", -1));
				STREAKS.add(new Streak(EventView.point(tag.getCompoundOrEmpty("from")), at, who == null ? 0 : who.getYRot(), now, tag.getIntOr("entity", -1)));
				if (who == Minecraft.getInstance().player) {
					dashed = now;
					EventsHud.flash(0xFFBDEBFF, 160);
				}
			}
			default -> {
				return Sonic.accept(what, tag, at, now);
			}
		}
		return true;
	}

	/** Blocks per tick of the own player, smoothed for the picture. */
	static float shown() {
		return shown;
	}

	/** After a crash nothing is left of the speed. */
	static void halt() {
		speed = 0;
		earlier = 0;
		kept = 0;
		skims = false;
	}

	// ------------------------------------------------------------------ controls

	/** At the end of the player's own tick, when it is clear where the way has led. */
	public static void move(LocalPlayer player) {
		boolean jump = player.input.keyPresses.jump(), pressed = jump && !jumpHeld;
		jumpHeld = jump;
		if (EventView.active("no_limit") && !player.isPassenger() && !player.getAbilities().flying) noLimit(player);
		else speed = earlier = 0;
		if (EventView.active("wall_run") && !player.isPassenger() && !player.isInWater() && !player.getAbilities().flying) wallRun(player, pressed);
		else let(player, 0);
	}

	private static void noLimit(LocalPlayer player) {
		double before = Math.max(speed, earlier);
		earlier = speed;
		speed = player.position().subtract(player.xo, player.yo, player.zo).horizontalDistance();
		if (before > 0.42 && player.horizontalCollision && speed < before * 0.55) {
			ClientMatch.send("event", "crash", (int) (before * 100));
			halt();
			return;
		}
		Vec3 v = player.getDeltaMovement();
		boolean ahead = player.input.hasForwardImpulse();
		if (player.onGround() || skims) kept = speed;
		else if (ahead && kept > 0.35) {
			// In the air nothing is lost, so hills and jumps do not end the run. They do not hold it up either.
			double goal = player.getAttributeValue(Attributes.MOVEMENT_SPEED) * 2.15;
			kept = goal > kept && speed > kept * 0.5 && !player.isInWater() && !player.isInLava() ? kept + (goal - kept) * 0.12 : kept * 0.995;
		}
		boolean ground = player.onGround();
		skims = false;
		if (!ground && ahead && kept > 0.35) {
			Vec3 look = Vec3.directionFromRotation(0, player.getYRot()).scale(kept);
			player.setDeltaMovement(look.x, v.y, look.z);
		}
		if (speed < 0.45 || v.y > 0.1) return;
		skims = skim(player, ahead);
		// The next step starts on the ground, so it pushes like one. Without the friction of the ground it would push too hard.
		if (skims && !ground && ahead) player.setDeltaMovement(player.getDeltaMovement().multiply(0.546, 1, 0.546));
	}

	/** Keeps the runner on hills and on top of water. */
	private static boolean skim(LocalPlayer player, boolean ahead) {
		if (speed > 1.5 && ahead && !player.onGround() && !player.input.keyPresses.jump() && hug(player)) return true;
		// Water and lava are too slow to give way.
		for (int down = 0; down <= 1; down++) {
			BlockPos pos = BlockPos.containing(player.getX(), player.getY() + 0.4 - down, player.getZ());
			var fluid = player.level().getFluidState(pos);
			if (fluid.isEmpty()) continue;
			if (!player.level().getFluidState(pos.above()).isEmpty()) return false;
			double top = pos.getY() + fluid.getHeight(player.level(), pos) + 0.01;
			if (player.getY() > top + 0.12 || player.getY() < top - 1.3) return false;
			player.setPos(player.getX(), top, player.getZ());
			player.setDeltaMovement(player.getDeltaMovement().multiply(1, 0, 1));
			player.setOnGround(true);
			player.fallDistance = 0;
			return true;
		}
		return false;
	}

	/** Air presses the runner to the ground. Otherwise every hill would be a ramp, and the next one a wall. */
	private static boolean hug(LocalPlayer player) {
		double reach = Math.min(9, 0.6 + speed * 0.65);
		for (int down = 0; down <= reach + 1; down++) if (!player.level().getFluidState(player.blockPosition().below(down)).isEmpty()) return false;
		AABB box = player.getBoundingBox();
		if (player.level().noBlockCollision(player, box.expandTowards(0, -reach, 0))) return false;
		double low = 0, high = reach;
		for (int i = 0; i < 12; i++) {
			double middle = (low + high) / 2;
			if (player.level().noBlockCollision(player, box.expandTowards(0, -middle, 0))) low = middle;
			else high = middle;
		}
		player.setPos(player.getX(), player.getY() - low, player.getZ());
		player.setDeltaMovement(player.getDeltaMovement().multiply(1, 0, 1));
		player.setOnGround(true);
		player.fallDistance = 0;
		return true;
	}

	private static boolean touches(LocalPlayer player, Direction side) {
		AABB box = player.getBoundingBox().deflate(0.02, 0.3, 0.02).move(side.getStepX() * 0.4, 0, side.getStepZ() * 0.4);
		return !player.level().noBlockCollision(player, box);
	}

	private static int side(LocalPlayer player, Direction wall) {
		Vec3 right = Vec3.directionFromRotation(0, player.getYRot() + 90);
		return right.x * wall.getStepX() + right.z * wall.getStepZ() > 0 ? 1 : -1;
	}

	private static void let(LocalPlayer player, int how) {
		if (wall == null) return;
		left = wall;
		wall = null;
		pause = how == 2 ? 7 : 3;
		Bodies.lean(player.getId(), 0);
		ClientMatch.send("event", "wall", how);
	}

	private static void wallRun(LocalPlayer player, boolean pressed) {
		if (pause > 0) pause--;
		if (player.onGround()) {
			let(player, 0);
			left = null;
			return;
		}
		Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
		boolean ahead = player.input.hasForwardImpulse();
		if (wall != null && (!ahead || player.isShiftKeyDown() || !touches(player, wall))) {
			// At the end of a wall the swing carries on.
			player.setDeltaMovement(player.getDeltaMovement().add(0, 0.18, 0));
			let(player, 0);
		}
		if (wall == null && ahead && !player.isShiftKeyDown()) for (Direction d : Direction.Plane.HORIZONTAL) {
			if (d == left && pause > 0 || Math.abs(look.x * d.getStepX() + look.z * d.getStepZ()) > 0.86 || !touches(player, d)) continue;
			wall = d;
			wallTicks = 0;
			int side = side(player, d);
			Bodies.lean(player.getId(), side);
			ClientMatch.send("event", "wall", side);
			break;
		}
		if (wall == null) return;
		wallTicks++;
		Vec3 out = new Vec3(-wall.getStepX(), 0, -wall.getStepZ());
		player.fallDistance = 0;
		if (pressed) {
			Vec3 off = out.scale(0.46).add(look.scale(0.42));
			player.setDeltaMovement(off.x, 0.56, off.z);
			let(player, 2);
			return;
		}
		Vec3 along = look.subtract(out.scale(look.dot(out))).normalize().scale(0.46);
		double y = wallTicks < 5 ? Math.max(0.14, player.getDeltaMovement().y * 0.75) : wallTicks < 26 ? 0.01 : Math.max(-0.22, -0.012 * (wallTicks - 26));
		player.setDeltaMovement(along.x - out.x * 0.08, y, along.z - out.z * 0.08);
		if (wallTicks % 3 == 0) {
			BlockPos at = BlockPos.containing(player.position().add(0, 0.4, 0)).relative(wall);
			player.level().addDestroyBlockEffect(at, player.level().getBlockState(at).isAir() ? net.minecraft.world.level.block.Blocks.QUARTZ_BLOCK.defaultBlockState() : player.level().getBlockState(at));
		}
	}

	// ------------------------------------------------------------------ camera

	static void frame(float seconds) {
		shown = Mth.lerp(1 - (float) Math.exp(-seconds * 6), shown, (float) speed);
		LocalPlayer player = Minecraft.getInstance().player;
		float goal = wall == null || player == null ? 0 : side(player, wall) * (EventView.calm() ? -5 : -15);
		roll = Mth.lerp(1 - (float) Math.exp(-seconds * 9), roll, goal);
	}

	static float roll() {
		return Math.abs(roll) < 0.05F ? 0 : roll;
	}

	static float zoom() {
		float now = EventView.now(), dash = Math.max(0, 1 - (now - dashed) / 9F);
		float calm = EventView.calm() ? 0.3F : 1;
		return 1 + calm * (Math.min(0.2F, Math.max(0, shown - 0.4F) * 0.07F) + Math.clamp((shown - 5.5F) * 0.03F, 0, 0.24F) + 0.28F * dash * dash);
	}

	static float shake() {
		return Math.min(1.1F, Math.max(0, shown - 0.9F) * 0.2F) + Math.clamp((shown - 6.9F) * 0.08F, 0, 0.5F);
	}

	/** The eye flies the whole way instead of jumping to its end. */
	static CameraRig.Shot shot(LocalPlayer player, float partial) {
		float t = (EventView.now() - dashed) / DASH;
		if (t < 0 || t >= 1 || EventView.calm() || STREAKS.isEmpty() || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return null;
		Streak own = null;
		for (Streak s : STREAKS) if (s.entity == player.getId()) own = s;
		if (own == null) return null;
		Vec3 eye = own.from.add(0, player.getEyeHeight(), 0).lerp(player.getEyePosition(partial), Style.easeOut(t));
		return new CameraRig.Shot(eye, player.getViewYRot(partial), player.getViewXRot(partial), Minecraft.getInstance().options.fov().get());
	}

	// ------------------------------------------------------------------ picture

	static void tick(ClientLevel level, float now) {
		STREAKS.removeIf(s -> now > s.at + 16);
		Sonic.tick(level, now);
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		for (Streak s : STREAKS) streak(pose, out, camera, s, now);
		Sonic.render(pose, out, camera, now);
	}

	/** Copies of the runner along the way, and the wind that is left. */
	private static void streak(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Streak s, float now) {
		float t = (now - s.at) / 16;
		if (t < 0 || t > 1) return;
		boolean own = s.entity == Minecraft.getInstance().player.getId() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
		Vec3 way = s.to.subtract(s.from), dir = way.normalize();
		Vec3 side = dir.cross(new Vec3(0, 1, 0));
		side = side.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : side.normalize();
		Vec3 up = side.cross(dir);
		for (int i = 0; i < 9; i++) {
			double a = i * 2.4, r = 0.25 + i % 3 * 0.22;
			Vec3 off = side.scale(Math.cos(a) * r).add(up.scale(Math.sin(a) * r * 1.6)).add(0, 0.95, 0);
			World3D.strip(pose, out, camera, s.from.lerp(s.to, Math.min(0.95, t * 1.3)).add(off), s.to.add(off), 0.03F, 0x0060C8FF, Style.alpha(0xFFBDEBFF, 0.8F * (1 - t)));
		}
		if (own && t < 0.35F) return;
		Vec3 face = Vec3.directionFromRotation(0, s.yaw + 90);
		int copies = (int) Math.clamp(way.length() / 1.6, 3, 9);
		for (int i = 0; i < copies; i++) {
			float k = i / (float) copies, a = Math.max(0, 0.65F * (1 - t * (1.7F - k * 0.7F)));
			if (a > 0.02F && s.from.lerp(s.to, k).add(0, 1, 0).distanceTo(camera) > 3) figure(pose, out, camera, s.from.lerp(s.to, k), face, Style.alpha(0xFF6FD0FF, a * 0.45F * (0.35F + 0.65F * k)));
		}
	}

	/** A person made of light: head, body, arms, and legs in mid stride. */
	static void figure(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, Vec3 side, int color) {
		Vec3 ahead = new Vec3(side.z, 0, -side.x);
		box(pose, out, camera, at.add(0, 1.62, 0), side, ahead, 0.25, 0.25, 0.25, color);
		box(pose, out, camera, at.add(0, 1.05, 0), side, ahead, 0.25, 0.36, 0.13, color);
		box(pose, out, camera, at.add(side.scale(0.36)).add(ahead.scale(0.16)).add(0, 1.1, 0), side, ahead, 0.1, 0.32, 0.12, color);
		box(pose, out, camera, at.add(side.scale(-0.36)).add(ahead.scale(-0.16)).add(0, 1.1, 0), side, ahead, 0.1, 0.32, 0.12, color);
		box(pose, out, camera, at.add(side.scale(0.13)).add(ahead.scale(-0.2)).add(0, 0.36, 0), side, ahead, 0.11, 0.35, 0.12, color);
		box(pose, out, camera, at.add(side.scale(-0.13)).add(ahead.scale(0.2)).add(0, 0.36, 0), side, ahead, 0.11, 0.35, 0.12, color);
	}

	private static void box(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 c, Vec3 side, Vec3 ahead, double w, double h, double d, int color) {
		Vec3 x = side.scale(w), y = new Vec3(0, h, 0), z = ahead.scale(d);
		for (int s = -1; s <= 1; s += 2) {
			face(pose, out, camera, c.add(z.scale(s)), x, y, color);
			face(pose, out, camera, c.add(x.scale(s)), z, y, color);
		}
		face(pose, out, camera, c.add(y), x, z, color);
	}

	private static void face(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 c, Vec3 a, Vec3 b, int color) {
		World3D.glow(pose, out, camera, c.add(a).add(b), c.subtract(a).add(b), c.subtract(a).subtract(b), c.add(a).subtract(b), color, color);
	}

	// ------------------------------------------------------------------ display

	static boolean draw(Draw d, EventView.Live l) {
		switch (l.id()) {
			case "no_limit" -> Sonic.draw(d);
			default -> {
				return false;
			}
		}
		return true;
	}

	/**
	 * While the amounts swap places, the numbers on the things themselves rattle: in the hotbar, in the inventory and in every open chest.
	 *
	 * @return what the game should write on this one, or null for what it always writes
	 */
	public static String rattle(ItemStack stack) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || stack.isEmpty() || !ClientMatch.present || !ClientMatch.isEvents() || !EventView.active("number_swap")) return null;
		float age = EventView.now() - EventView.get("number_swap").begin();
		if (age < 0 || age >= 60) return null;
		var bag = player.getInventory();
		int own = -1;
		List<Integer> counts = new ArrayList<>();
		for (int i = 0; i < 36; i++) {
			ItemStack other = bag.getItem(i);
			if (other == stack) own = i;
			if (!other.isEmpty()) counts.add(other.getCount());
		}
		if (own < 0) return null;
		// Quick at first, then slower and slower like a wheel of fortune.
		int step = (int) (26 * (1 - Math.pow(1 - age / 60, 2.4)) + (own * 7 % 10) / 10F);
		return Integer.toString(counts.get(Math.floorMod((own * 31 + step) * 7919 + step * step, counts.size())));
	}
}
