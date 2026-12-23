package dev.lockout.client;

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
		if (free && !ground) {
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

	private static boolean canGlide(LocalPlayer player) {
		return player.getItemBySlot(EquipmentSlot.CHEST).has(net.minecraft.core.component.DataComponents.GLIDER);
	}

	/** Factor for the player's own strokes in water. */
	public static float swim() {
		return ClientMatch.present && (ClientMatch.state.isPlaying() || ClientMatch.state == GameState.COUNTDOWN) ? ClientMatch.raw.getFloatOr("swim", 1) : 1;
	}
}
