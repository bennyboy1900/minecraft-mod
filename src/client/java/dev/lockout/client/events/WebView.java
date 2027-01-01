package dev.lockout.client.events;

import dev.lockout.client.ClientMatch;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

/** Swinging on a web: as long as the left button is held it pulls, and the longer, the harder. */
final class WebView {
	private static Vec3 anchor;
	private static boolean asked;
	private static int held;

	private WebView() {
	}

	static void clear() {
		anchor = null;
		asked = false;
		held = 0;
	}

	/** The web sticks somewhere. */
	static void accept(CompoundTag tag) {
		anchor = asked ? EventView.point(tag) : null;
		held = 0;
	}

	static void move(LocalPlayer p) {
		Minecraft client = Minecraft.getInstance();
		boolean down = EventView.active("web_swing") && client.gui.screen() == null && client.options.keyAttack.isDown() && p.isAlive() && !p.isSpectator();
		if (!down) {
			if (asked) ClientMatch.send("event", "web", 0);
			clear();
			return;
		}
		if (!asked) {
			asked = true;
			ClientMatch.send("event", "web", 1);
		}
		if (anchor == null || p.isPassenger()) return;
		held++;
		Vec3 way = anchor.subtract(p.getEyePosition()), v = p.getDeltaMovement();
		double far = way.length();
		// Arrived: a last bit up, over the edge.
		if (far < 2.6) {
			p.setDeltaMovement(v.x * 0.8, Math.max(v.y * 0.6, 0.62), v.z * 0.8);
			anchor = null;
			ClientMatch.send("event", "web", 0);
			return;
		}
		double pull = Math.min(0.2, 0.07 + held * 0.0045), most = Math.min(2.9, 1 + held * 0.05);
		// The eyes bend the way a bit. That makes a swing out of a straight pull.
		Vec3 goal = way.scale(1 / far).add(p.getLookAngle().scale(0.35)).normalize();
		Vec3 next = v.add(goal.scale(pull)).add(0, 0.045, 0);
		if (p.onGround()) next = next.add(0, 0.3, 0);
		if (next.length() > most) next = next.scale(Math.max(most, v.length() * 0.96) / next.length());
		p.setDeltaMovement(next);
		p.fallDistance = 0;
	}
}
