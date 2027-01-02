package dev.lockout.client.hud;

import dev.lockout.client.ui.Draw;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.util.Util;
import org.joml.Vector2f;

import java.util.HashMap;
import java.util.Map;

/** Where F3 or another mod writes coordinates into the corners. The own HUD moves below that instead of lying on top of it. */
public final class Room {
	/** So long a block keeps its size when its text gets shorter, or everything would jump with every step. */
	private static final int HOLD = 1500;
	private static final Map<Object, Taken> TAKEN = new HashMap<>();
	private static int frame;

	private static final class Taken {
		float x, y, right, bottom;
		int seen;
		long since;
	}

	private Room() {
	}

	/** Once per picture, before anything of the own HUD is drawn. */
	static void frame() {
		frame++;
		// The text of F3 comes after the HUD, so what counts is where it was in the last picture.
		TAKEN.values().removeIf(t -> t.seen < frame - 1);
		overlay();
	}

	/** F3 may have a size of its own, so the place is taken from the picture itself. */
	public static void debug(GuiGraphicsExtractor g, Object group, Rect2i r) {
		if (r.getWidth() <= 0 || r.getHeight() <= 0) return;
		Vector2f from = g.pose().transformPosition(new Vector2f(r.getX(), r.getY())), to = g.pose().transformPosition(new Vector2f(r.getX() + r.getWidth(), r.getY() + r.getHeight()));
		take(group, from.x, from.y, to.x, to.y);
	}

	private static void take(Object who, float x, float y, float right, float bottom) {
		Taken t = TAKEN.computeIfAbsent(who, k -> new Taken());
		long now = Util.getMillis();
		if (now - t.since > HOLD) {
			t.x = x;
			t.y = y;
			t.right = right;
			t.bottom = bottom;
			t.since = now;
		} else {
			t.x = Math.min(t.x, x);
			t.y = Math.min(t.y, y);
			t.right = Math.max(t.right, right);
			t.bottom = Math.max(t.bottom, bottom);
		}
		t.seen = frame;
	}

	/** How far something at the top has to move down to be out of the way. */
	public static float below(Draw d, float x, float w) {
		float down = 0;
		for (Taken t : TAKEN.values()) if (t.x < x + w && t.right > x) down = Math.max(down, t.bottom - 2);
		return (float) Math.ceil(down);
	}

	public static void aside(Draw d, float x, float w, Runnable action) {
		float down = below(d, x, w);
		if (down <= 0) {
			action.run();
			return;
		}
		d.g.pose().pushMatrix();
		d.g.pose().translate(0, down);
		action.run();
		d.g.pose().popMatrix();
	}

	static void left(Draw d, float w, Runnable action) {
		aside(d, 0, w + 5, action);
	}

	public static void right(Draw d, float w, Runnable action) {
		aside(d, d.width() - w - 5, w + 5, action);
	}

	public static void middle(Draw d, float w, Runnable action) {
		aside(d, d.width() / 2F - w / 2, w, action);
	}

	// ------------------------------------------------------------------ Sodium Extra

	private static boolean there = FabricLoader.getInstance().isModLoaded("sodium-extra");

	/** Sodium Extra can show coordinates and pictures per second in a corner. */
	private static void overlay() {
		Minecraft mc = Minecraft.getInstance();
		if (!there || mc.debugEntries.isOverlayVisible()) return;
		try {
			Object all = Class.forName("me.flashyreese.mods.sodiumextra.client.SodiumExtraClientMod").getMethod("options").invoke(null);
			Object extra = all.getClass().getField("extraSettings").get(all);
			int lines = (extra.getClass().getField("showFps").getBoolean(extra) ? 1 : 0) + (extra.getClass().getField("showCoords").getBoolean(extra) ? 1 : 0);
			String corner = extra.getClass().getField("overlayCorner").get(extra).toString();
			if (lines == 0 || !corner.startsWith("TOP")) return;
			float width = mc.getWindow().getGuiScaledWidth();
			boolean left = corner.endsWith("LEFT");
			take("sodium-extra", left ? 0 : width - 170, 0, left ? 170 : width, 2 + 11 * lines);
		} catch (ReflectiveOperationException | RuntimeException e) {
			there = false;
		}
	}
}
