package dev.lockout.client.events;

import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The ride as the passenger feels it: the head turns with the rails, and the wind gets louder. */
public final class Coaster {
	private static final class Wind extends AbstractTickableSoundInstance {
		Wind() {
			super(SoundEvents.ELYTRA_FLYING, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
			looping = true;
			relative = true;
			attenuation = Attenuation.NONE;
			volume = 0.01F;
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public void tick() {
			if (!riding()) {
				stop();
				return;
			}
			volume = Math.clamp((shown - 0.35F) * 0.8F, 0.01F, 1);
			pitch = 0.7F + shown * 0.5F;
		}
	}

	private static Vec3 before;
	private static float heading;
	private static boolean headed;
	private static float shown;
	private static boolean humming;

	private Coaster() {
	}

	static void clear() {
		before = null;
		headed = false;
		shown = 0;
		humming = false;
	}

	public static boolean riding() {
		LocalPlayer player = Minecraft.getInstance().player;
		EventView.Live l = EventView.get("rollercoaster");
		if (player == null || l == null || !l.started() || player.getVehicle() == null) return false;
		return l.data().getIntOr("cart", -1) == player.getVehicle().getId();
	}

	static void tick() {
		if (!riding()) {
			if (before != null) clear();
			return;
		}
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		Entity cart = player.getVehicle();
		Vec3 now = cart.position();
		if (before == null) before = now;
		Vec3 way = now.subtract(before);
		before = now;
		if (way.length() > 6) return;
		shown += ((float) way.length() - shown) * 0.2F;
		if (!humming) {
			humming = true;
			client.getSoundManager().play(new Wind());
		}
		if (way.horizontalDistance() < 0.04) return;
		// Many small corners make one curve, so the head follows them slowly. Looking around stays possible.
		float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
		if (!headed) {
			headed = true;
			heading = yaw;
			return;
		}
		float turn = Mth.wrapDegrees(yaw - heading) * 0.16F;
		heading += turn;
		player.setYRot(player.getYRot() + turn);
		player.setYHeadRot(player.getYRot());
	}

	/** A little wider when it goes down. */
	static float zoom() {
		return riding() && !EventView.calm() ? 1 + Math.clamp((shown - 0.6F) * 0.3F, 0, 0.25F) : 1;
	}

	static void draw(Draw d, EventView.Live l) {
		float mid = d.width() / 2F;
		if (!l.started()) d.centeredShadowed(Component.translatable("event.lockout.rollercoaster.wait"), mid, d.height() * 0.68F, 1.1F, Style.WARM);
		else if (riding()) d.centeredShadowed(Component.translatable("event.lockout.rollercoaster.speed", Math.round(shown * 72)), mid, d.height() - 74, 1.3F, shown > 1 ? Style.GOLD : Style.WARM);
	}
}
