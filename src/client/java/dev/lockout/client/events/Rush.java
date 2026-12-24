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
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Running without a limit, dashing and running along walls: controls, camera and trails. */
public final class Rush {
	private record Streak(Vec3 from, Vec3 to, float yaw, float at, int entity) {
	}

	private record Boom(Vec3 pos, Vec3 dir, float at, float force, boolean crash) {
	}

	private static final int DASH = 5;
	private static final List<Streak> STREAKS = new ArrayList<>();
	private static final List<Boom> BOOMS = new ArrayList<>();
	private static final RandomSource RANDOM = RandomSource.create();
	private static double speed;
	private static double kept;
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
		BOOMS.clear();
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
			case "boom" -> {
				BOOMS.add(new Boom(at, new Vec3(tag.getDoubleOr("dx", 0), 0, tag.getDoubleOr("dz", 1)), now, 1, false));
				EventCamera.shake(0.8F);
			}
			case "crash" -> {
				float force = (float) tag.getDoubleOr("force", 1);
				BOOMS.add(new Boom(at, Vec3.ZERO, now, force, true));
				double far = Minecraft.getInstance().player.position().distanceTo(at);
				EventCamera.shake((float) Math.clamp(force * 1.4 - far * 0.05, 0, 2.4));
				if (far < 3 && force > 0.75) EventsHud.flash(0xFFFFF0D0, 300);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	// ------------------------------------------------------------------ controls

	/** At the end of the player's own tick, when it is clear where the way has led. */
	public static void move(LocalPlayer player) {
		boolean jump = player.input.keyPresses.jump(), pressed = jump && !jumpHeld;
		jumpHeld = jump;
		if (EventView.active("no_limit") && !player.isPassenger() && !player.getAbilities().flying) noLimit(player);
		else speed = 0;
		if (EventView.active("wall_run") && !player.isPassenger() && !player.isInWater() && !player.getAbilities().flying) wallRun(player, pressed);
		else let(player, 0);
	}

	private static void noLimit(LocalPlayer player) {
		double before = speed;
		speed = player.position().subtract(player.xo, player.yo, player.zo).horizontalDistance();
		if (before > 4.5) before = 4.5;
		if (before > 0.42 && player.horizontalCollision && speed < before * 0.55) {
			ClientMatch.send("event", "crash", (int) (before * 100));
			speed = 0;
			kept = 0;
			return;
		}
		Vec3 v = player.getDeltaMovement();
		boolean ahead = player.input.hasForwardImpulse();
		if (player.onGround()) kept = speed;
		else if (ahead && kept > 0.35) {
			// In the air nothing is lost, so hills and jumps do not end the run.
			kept *= 0.995;
			Vec3 look = Vec3.directionFromRotation(0, player.getYRot()).scale(kept);
			player.setDeltaMovement(look.x, v.y, look.z);
		}
		if (speed < 0.45 || v.y > 0.1) return;
		// Water and lava are too slow to give way.
		for (int down = 0; down <= 1; down++) {
			BlockPos pos = BlockPos.containing(player.getX(), player.getY() + 0.4 - down, player.getZ());
			var fluid = player.level().getFluidState(pos);
			if (fluid.isEmpty()) continue;
			if (!player.level().getFluidState(pos.above()).isEmpty()) return;
			double top = pos.getY() + fluid.getHeight(player.level(), pos) + 0.01;
			if (player.getY() > top + 0.12 || player.getY() < top - 1.3) return;
			player.setPos(player.getX(), top, player.getZ());
			player.setDeltaMovement(player.getDeltaMovement().multiply(1, 0, 1));
			player.setOnGround(true);
			player.fallDistance = 0;
			return;
		}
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
		return 1 + calm * (Math.min(0.32F, Math.max(0, shown - 0.4F) * 0.13F) + 0.28F * dash * dash);
	}

	static float shake() {
		return Math.min(0.55F, Math.max(0, shown - 0.9F) * 0.2F);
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
		BOOMS.removeIf(b -> now > b.at + 24);
		if (!EventView.active("no_limit")) return;
		for (var p : level.players()) {
			double fast = p.position().subtract(p.xo, p.yo, p.zo).horizontalDistance();
			if (fast < 0.7) continue;
			for (int i = 0; i < Math.min(12, fast * 4); i++) {
				double back = RANDOM.nextDouble();
				Vec3 at = new Vec3(Mth.lerp(back, p.getX(), p.xo), p.getY() + 0.1, Mth.lerp(back, p.getZ(), p.zo)).add(RANDOM.nextGaussian() * 0.15, 0, RANDOM.nextGaussian() * 0.15);
				// Shoes begin to glow, later they burn.
				level.addAlwaysVisibleParticle(fast > 2 ? ParticleTypes.SOUL_FIRE_FLAME : fast > 1.15 ? ParticleTypes.FLAME : ParticleTypes.CLOUD, true, at.x, at.y, at.z, 0, 0.03, 0);
			}
		}
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		for (Streak s : STREAKS) streak(pose, out, camera, s, now);
		for (Boom b : BOOMS) boom(pose, out, camera, b, now);
		if (EventView.active("no_limit") && shown > 0.55F) lines(pose, out, camera, now);
	}

	/** Lines that shoot past the face. */
	private static void lines(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		LocalPlayer player = Minecraft.getInstance().player;
		Vec3 dir = player.getDeltaMovement().multiply(1, 0, 1);
		if (dir.lengthSqr() < 0.01) dir = Vec3.directionFromRotation(0, player.getYRot());
		dir = dir.normalize();
		Vec3 side = new Vec3(-dir.z, 0, dir.x);
		int count = (int) Math.min(46, (shown - 0.4F) * 26);
		float alpha = Math.min(0.75F, (shown - 0.5F) * 0.7F);
		for (int i = 0; i < count; i++) {
			double angle = i * 2.399963, r = 2.6 + i * 7 % 5 * 0.8;
			double pass = (now * (0.05 + shown * 0.045) + i * 0.618) % 1;
			Vec3 at = camera.add(side.scale(Math.cos(angle) * r)).add(0, Math.sin(angle) * r, 0).add(dir.scale(22 - pass * 30));
			int color = shown > 2 ? 0xFF7FD8FF : shown > 1.15F ? 0xFFFFC27A : 0xFFFFFFFF;
			World3D.strip(pose, out, camera, at, at.add(dir.scale(1.5 + shown * 2.2)), 0.025F, Style.alpha(color, alpha), Style.alpha(color, 0));
		}
	}

	private static void boom(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Boom b, float now) {
		float t = (now - b.at) / 24;
		if (t < 0 || t > 1) return;
		float fade = 1 - t, grow = Style.easeOut(t);
		if (b.crash) {
			World3D.flare(pose, out, camera, b.pos, b.force * 4 * Math.max(0, 1 - t * 3), 0xFFFFF4D0, 0x00FF7A20);
			for (int i = 0; i < 3; i++) {
				double r = grow * (3 + b.force * 4) * (1 - i * 0.25);
				World3D.ring(pose, out, camera, b.pos.add(0, -0.8 + i * 0.5, 0), Math.max(0, r - 0.9), r, Style.alpha(0xFFFFB060, 0), Style.alpha(0xFFFFE0B0, fade * 0.8F));
			}
			return;
		}
		// The cone of air that everybody knows from jets.
		Vec3 side = new Vec3(-b.dir.z, 0, b.dir.x);
		for (int ring = 0; ring < 3; ring++) {
			double r = (0.8 + grow * 7) * (1 - ring * 0.26);
			Vec3 middle = b.pos.subtract(b.dir.scale(ring * 1.4 - grow * 2));
			for (int i = 0; i < 28; i++) {
				double a = Math.PI * 2 * i / 28, c = Math.PI * 2 * (i + 1) / 28;
				Vec3 pa = side.scale(Math.cos(a)).add(0, Math.sin(a), 0), pc = side.scale(Math.cos(c)).add(0, Math.sin(c), 0);
				World3D.glow(pose, out, camera, middle.add(pa.scale(r)), middle.add(pc.scale(r)), middle.add(pc.scale(r * 0.78)).subtract(b.dir.scale(0.7)), middle.add(pa.scale(r * 0.78)).subtract(b.dir.scale(0.7)), Style.alpha(0xFFEAF8FF, fade * 0.8F), Style.alpha(0xFF8FD0FF, 0));
			}
		}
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
			case "no_limit" -> {
				float kmh = shown * 72;
				if (kmh < 12) return true;
				int color = shown > 2 ? 0xFF7FD8FF : shown > 1.15F ? 0xFFFF8A3C : shown > 0.6F ? Style.GOLD : Style.WARM;
				float jitter = EventView.calm() ? 0 : Math.min(2, Math.max(0, shown - 0.8F)) * Mth.sin(EventView.now() * 3.1F);
				d.centeredShadowed(Component.literal(String.format(java.util.Locale.ROOT, "%.0f km/h", kmh)), d.width() / 2F + jitter, d.height() - 78, 1.3F + Math.min(1, shown * 0.35F), color);
			}
			case "number_swap" -> {
				int age = ClientMatch.running - l.begin();
				if (age < 0 || age >= 60) return true;
				// All numbers of the hotbar spin at once.
				var bar = Minecraft.getInstance().player.getInventory();
				for (int i = 0; i < 9; i++) {
					if (bar.getItem(i).isEmpty()) continue;
					float x = d.width() / 2F - 90 + i * 20;
					int number = 1 + Math.floorMod((age / 2 + i * 31) * 7919, 64);
					d.rect(x + 1, d.height() - 38, 18, 13, 0xF0101217);
					d.centeredShadowed(Component.literal(Integer.toString(number)), x + 10, d.height() - 35, 0.95F, Style.GOLD);
				}
			}
			default -> {
				return false;
			}
		}
		return true;
	}
}
