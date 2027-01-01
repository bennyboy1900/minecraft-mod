package dev.lockout.client.events;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.render.Orbit;
import net.minecraft.client.Minecraft;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The map service can be zoomed: first the camera really goes up, as far as chunks are loaded. Further out the world as it
 * looks from space comes in, from the same place and in the same size, until one sees all of the ball.
 */
public final class MapsView {
	static final float FOV = 52;
	private static final double LOWEST = 9, USUAL = 46, HIGHEST = 23000;
	/** How many times as high in a second. */
	private static final double FASTEST = 1.5;
	private static double goal = Math.log(USUAL), zoom = goal, speed;

	private MapsView() {
	}

	public static boolean on() {
		return ClientMatch.present && ClientMatch.isEvents() && ClientOptions.get().cameraEvents && EventView.active("google_maps");
	}

	static void clear() {
		goal = zoom = Math.log(USUAL);
		speed = 0;
	}

	static float height() {
		return (float) Math.exp(zoom);
	}

	/** @return 1 while zooming in, -1 while zooming out */
	static int pressed() {
		Minecraft client = Minecraft.getInstance();
		if (client.gui.screen() != null) return 0;
		boolean in = InputConstants.isKeyDown(InputConstants.KEY_UP), out = InputConstants.isKeyDown(InputConstants.KEY_DOWN);
		return in == out ? 0 : in ? 1 : -1;
	}

	/** The last height from which the loaded chunks fill the picture. */
	private static double edge() {
		Minecraft client = Minecraft.getInstance();
		double side = Math.tan(Math.toRadians(FOV / 2)) * Math.max(1, client.getWindow().getWidth() / (double) Math.max(1, client.getWindow().getHeight()));
		return Math.clamp((client.options.getEffectiveRenderDistance() - 1) * 16 / side, 60, 420);
	}

	/** @return how high the real camera is now */
	static double step(float seconds) {
		float s = Math.min(seconds, 0.1F);
		// Far up it goes faster, the way is long.
		speed += (pressed() * -FASTEST * (1 + 0.5 * Math.clamp((zoom - 5) / 4, 0, 1)) - speed) * (1 - Math.exp(-s * 7));
		goal = Math.clamp(goal + speed * s, Math.log(LOWEST), Math.log(HIGHEST));
		zoom += (goal - zoom) * (1 - Math.exp(-s * 9));
		return Math.min(height(), edge() * 1.1);
	}

	/** How much of the picture comes from space. */
	static float space() {
		return Style.easeInOut((float) Math.clamp((zoom - Math.log(edge() * 0.58)) / 0.65, 0, 1));
	}

	static void pictures(java.util.List<net.minecraft.resources.Identifier> list) {
		if (!on() || EventView.strength("google_maps", 10, 6) < 0.4F) return;
		// The colours of the map stay a while longer than the real world.
		int strong = Math.round(8 * (1 - Style.easeInOut((float) Math.clamp((zoom - Math.log(edge() * 0.85)) / 1.8, 0, 1))));
		if (strong > 0) list.add(dev.lockout.Lockout.id("maps_" + strong));
	}

	static void picture() {
		if (!on()) {
			clear();
			return;
		}
		float share = space();
		Minecraft client = Minecraft.getInstance();
		if (share <= 0 || client.player == null) return;
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		Vec3 at = client.player.getPosition(partial);
		float day = client.level.dimension() == Level.OVERWORLD ? Math.clamp(client.gameRenderer.mainCamera().attributeProbe().getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, 1), 0.1F, 1) : 0.6F;
		Orbit.globe(client.gameRenderer.mainRenderTarget(), height() + client.player.getEyeHeight(), share, FOV, client.player.getViewYRot(partial), EventView.now() / 20, at.x, at.z, day);
	}
}
