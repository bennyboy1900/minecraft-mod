package dev.lockout.client;

import dev.lockout.client.pillars.PillarsHud;
import dev.lockout.core.GameState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;

/**
 * Movement abilities. Players move themselves in Minecraft, so these have to run on the client; the server is told
 * afterwards, checks that the player owns the ability and takes care of fall damage and effects.
 */
public final class Movement {
	private static final int STAMINA = 100;
	private static final double CLIMB = 8;
	private static boolean jumpHeld;
	private static boolean usedJump;
	private static double climbed;
	private static int stamina = STAMINA;
	private static int jumps;
	private static boolean wasOnGround;
	/** Vertical speed of the last tick in the air, for the bounce. */
	private static double falling;

	private Movement() {
	}

	private static boolean has(String id) {
		return ClientMatch.state.isPlaying() && ClientMatch.team >= 0 && ClientMatch.loadout(ClientMatch.team).has(id);
	}

	public static boolean staminaVisible() {
		return has("air_glider") && stamina < STAMINA;
	}

	public static float stamina() {
		return stamina / (float) STAMINA;
	}

	/** Riding time that is left, from the snapshot. */
	private static boolean riding() {
		if (!has("magic_carpet")) return false;
		for (var tag : ClientMatch.raw.getListOrEmpty("abilities")) {
			if (tag instanceof net.minecraft.nbt.CompoundTag t && t.getStringOr("id", "").equals("magic_carpet")) return t.getIntOr("until", 0) > ClientMatch.running;
		}
		return false;
	}

	/** Flies where the player looks. Letting go of forward means hovering, sneaking sinks and jumping climbs. */
	private static void carpet(LocalPlayer player, boolean jump) {
		Vec3 v = player.getDeltaMovement();
		Vec3 look = player.getLookAngle();
		Vec3 goal = player.input.hasForwardImpulse() ? look.scale(player.isSprinting() ? 0.62 : 0.5) : Vec3.ZERO;
		double lift = player.isShiftKeyDown() ? -0.3 : jump ? 0.32 : Math.sin(player.tickCount * 0.18) * 0.012;
		goal = goal.add(0, lift, 0);
		player.setDeltaMovement(v.lerp(goal, 0.22));
		player.fallDistance = 0;
	}

	/** Rubber gives back most of a fall. With jump held it gives back all of it. */
	private static void bounce(LocalPlayer player, boolean jump) {
		if (falling > -0.55 || player.isShiftKeyDown() || player.isInWater() || player.isInLava() || player.isPassenger()) return;
		Vec3 v = player.getDeltaMovement();
		player.setDeltaMovement(v.x * 1.1, Math.min(2.2, -falling * (jump ? 0.98 : 0.78)), v.z * 1.1);
		player.setOnGround(false);
		player.fallDistance = 0;
		ClientMatch.send("moved", "bounce", 0);
	}

	public static void tick(LocalPlayer player) {
		boolean jump = player.input.keyPresses.jump();
		boolean pressed = jump && !jumpHeld;
		boolean ground = player.onGround();
		boolean free = !player.isInWater() && !player.isInLava() && !player.isPassenger() && !player.getAbilities().flying && !player.isFallFlying() && !player.isSpectator()
				&& Minecraft.getInstance().gui.screen() == null;
		if (ground || player.isInWater() || player.onClimbable()) {
			usedJump = false;
			climbed = 0;
			if (stamina < STAMINA) stamina = Math.min(STAMINA, stamina + 2);
		}
		if (ground && !wasOnGround && has("rubber_body")) bounce(player, jump);
		falling = ground ? 0 : player.getDeltaMovement().y;
		if (!player.isInWater() && !player.isInLava() && !player.isPassenger() && riding()) {
			carpet(player, jump);
		} else if (free && PillarsHud.climbs() && (ground ? player.horizontalCollision && player.input.hasForwardImpulse() : touches(player))) {
			// Up while going forwards, slowly down without, and sneaking hangs on.
			Vec3 v = player.getDeltaMovement();
			boolean up = player.input.hasForwardImpulse() || jump;
			player.setDeltaMovement(v.x * 0.9, player.isShiftKeyDown() ? 0 : up ? 0.3 : -0.1, v.z * 0.9);
			player.fallDistance = 0;
		} else if (free && !ground) {
			boolean climbing = has("wall_climber") && player.horizontalCollision && player.input.hasForwardImpulse() && climbed < CLIMB && !player.onClimbable();
			boolean spider = dev.lockout.client.events.EventView.active("spider") && player.horizontalCollision && !player.onClimbable();
			if (spider) {
				Vec3 v = player.getDeltaMovement();
				boolean up = player.input.hasForwardImpulse() || jump;
				player.setDeltaMovement(v.x * 0.9, up ? 0.26 : player.isShiftKeyDown() ? 0 : -0.12, v.z * 0.9);
				player.fallDistance = 0;
			} else if (climbing) {
				Vec3 v = player.getDeltaMovement();
				player.setDeltaMovement(v.x, 0.2, v.z);
				player.fallDistance = 0;
				climbed += 0.2;
				if (player.tickCount % 4 == 0) ClientMatch.send("moved", "climb", 0);
			} else if (pressed && !wasOnGround && dev.lockout.client.events.EventView.active("multi_jump")) {
				Vec3 v = player.getDeltaMovement();
				Vec3 look = player.getViewVector(1).multiply(1, 0, 1).normalize().scale(player.input.hasForwardImpulse() ? 0.14 : 0);
				player.setDeltaMovement(v.x + look.x, 0.52, v.z + look.z);
				player.fallDistance = 0;
				ClientMatch.send("event", "air", 0);
			} else if (pressed && !wasOnGround && dev.lockout.client.events.EventShow.canFlap()) {
				Vec3 v = player.getDeltaMovement();
				Vec3 look = player.getViewVector(1).multiply(1, 0, 1).normalize().scale(player.input.hasForwardImpulse() ? 0.24 : 0);
				player.setDeltaMovement(v.x + look.x, 0.6, v.z + look.z);
				player.fallDistance = 0;
				dev.lockout.client.events.EventShow.flap(player.getId());
				ClientMatch.send("event", "flap", 0);
			} else if (jump && dev.lockout.client.events.EventView.active("phoenix") && player.getDeltaMovement().y < -0.1) {
				Vec3 v = player.getDeltaMovement();
				Vec3 look = player.getViewVector(1).multiply(1, 0, 1).normalize().scale(0.035);
				player.setDeltaMovement(v.x * 0.98 + look.x, -0.1, v.z * 0.98 + look.z);
				player.fallDistance = 0;
			} else if (pressed && !wasOnGround && !usedJump && has("double_jump") && !canGlide(player)) {
				usedJump = true;
				Vec3 v = player.getDeltaMovement();
				Vec3 look = player.getViewVector(1).multiply(1, 0, 1).normalize().scale(player.isSprinting() ? 0.12 : 0.04);
				player.setDeltaMovement(v.x + look.x, 0.5, v.z + look.z);
				player.fallDistance = 0;
				ClientMatch.send("moved", "double", 0);
			} else if (jump && has("air_glider") && player.getDeltaMovement().y < -0.08 && stamina > 0) {
				Vec3 v = player.getDeltaMovement();
				Vec3 look = player.getViewVector(1).multiply(1, 0, 1).normalize().scale(0.03);
				player.setDeltaMovement(v.x * 0.98 + look.x, Math.max(v.y, -0.11), v.z * 0.98 + look.z);
				player.fallDistance = 0;
				stamina--;
				if (player.tickCount % 5 == 0) ClientMatch.send("moved", "glide", 0);
			}
		}
		if (has("spring_boots") && wasOnGround && !ground && player.getDeltaMovement().y > 0.3 && ++jumps % 3 == 0) {
			player.setDeltaMovement(player.getDeltaMovement().add(0, 0.27, 0));
			ClientMatch.send("moved", "spring", 0);
		}
		if (ClientMatch.state.isPlaying() && ClientMatch.raw.getBooleanOr("noSprint", false)) player.setSprinting(false);
		wasOnGround = ground;
		jumpHeld = jump;
	}

	/** Whether there is a wall close enough to hold on to. */
	private static boolean touches(LocalPlayer player) {
		return player.horizontalCollision || !player.level().noBlockCollision(player, player.getBoundingBox().inflate(0.12, -0.1, 0.12));
	}

	private static boolean canGlide(LocalPlayer player) {
		return player.getItemBySlot(EquipmentSlot.CHEST).has(net.minecraft.core.component.DataComponents.GLIDER);
	}

	/** Factor for the player's own strokes in water. */
	public static float swim() {
		return ClientMatch.present && (ClientMatch.state.isPlaying() || ClientMatch.state == GameState.COUNTDOWN) ? ClientMatch.raw.getFloatOr("swim", 1) : 1;
	}
}
