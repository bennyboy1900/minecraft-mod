package dev.lockout.client.mole;

import dev.lockout.Lockout;
import dev.lockout.client.ui.Panel;
import dev.lockout.client.Style;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.mole.Plan;
import dev.lockout.mole.Town;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Util;

import java.util.Arrays;
import java.util.concurrent.CompletableFuture;

/** The map on the tablet. It is painted once from the same plan the town is built from. */
public final class TownMap {
	private static final Identifier WHITE = Lockout.id("textures/event/white.png");
	private static CompletableFuture<int[][]> work;
	private static long skipped;

	private TownMap() {
	}

	static void prepare() {
		if (work == null) work = CompletableFuture.supplyAsync(() -> {
			Plan plan = Plan.draw();
			return new int[][] {strips(plan.above()), strips(plan.below())};
		}, Util.backgroundExecutor());
	}

	/** Neighbours of the same colour become one piece: x, y, width, colour. */
	private static int[] strips(int[] pixels) {
		int[] out = new int[pixels.length * 4];
		int n = 0;
		for (int y = 0; y < Plan.HIGH; y++) for (int x = 0; x < Plan.WIDE; ) {
			int color = pixels[y * Plan.WIDE + x], from = x;
			while (x < Plan.WIDE && pixels[y * Plan.WIDE + x] == color) x++;
			out[n++] = from;
			out[n++] = y;
			out[n++] = x - from;
			out[n++] = color;
		}
		return Arrays.copyOf(out, n);
	}

	static void forget() {
		if (work != null && work.isDone()) work = null;
	}

	/** Place of the map on a panel, and how the numbers of the town become pixels. */
	record Frame(float x, float y, float w) {
		float h() {
			return w * Plan.HIGH / Plan.WIDE;
		}

		float px(double townX) {
			return (float) (x + (townX + 0.5 - Plan.X) * w / Plan.WIDE);
		}

		float py(double townZ) {
			return (float) (y + (townZ + 0.5 - Plan.Z) * w / Plan.WIDE);
		}
	}

	/** For the board in the lobby: town and mine take turns, a click turns the page at once. */
	public static void preview(Panel p) {
		prepare();
		long page = (Util.getMillis() + skipped) / 9000;
		boolean mine = page % 2 == 1;
		p.rect(0, 0, p.width, p.height, Style.INK, 0);
		float h = p.widget("preview_town", 0, 0, p.width, p.height, d -> {
			UiSounds.click();
			skipped += 9000 - (Util.getMillis() + skipped) % 9000;
		});
		Component title = Component.translatable("lockout.mole.level." + (mine ? "mine" : "town"));
		p.item(mine ? "iron_pickaxe" : "oak_sapling", 15, 13, 14, 2);
		p.text(title, 26, 7, 1.5F, MoleView.PINK, 2);
		for (int i = 0; i < 2; i++) p.rect(p.width - 26 + i * 9, 11, 6, 3, i == page % 2 ? MoleView.PINK : Style.LINE, 2);
		float w = Math.min(p.width - 16, (p.height - 32) * Plan.WIDE / Plan.HIGH);
		Frame f = new Frame((p.width - w) / 2, 25, w);
		draw(p, f, mine, 0.8F + 0.2F * h, 2);
		p.frame(f.x - 1, f.y - 1, f.w + 2, f.h() + 2, 1, Style.mix(0xFF8A5A3A, MoleView.PINK, h), 4);
		for (Town.Room room : Town.ROOMS) {
			if (room.deep() != mine || room.id().equals("tunnels") || room.id().equals("streets")) continue;
			Component name = Component.translatable("lockout.mole.room." + room.id());
			float wide = Panel.font().width(name) * 0.5F, x = Math.clamp(f.px((room.x0() + room.x1()) / 2.0), f.x + wide / 2 + 2, f.x + f.w - wide / 2 - 2), y = f.py((room.z0() + room.z1()) / 2.0);
			p.rect(x - wide / 2 - 1.5F, y - 3, wide + 2, 6, 0xA0101218, 5);
			p.centered(name, x, y - 2, 0.5F, Style.WARM, 6);
		}
	}

	/** @param dim 0 to 1, how much of its light is left */
	static void draw(Panel p, Frame f, boolean deep, float dim, int layer) {
		if (work == null || !work.isDone()) {
			p.rect(f.x, f.y, f.w, f.h(), 0xFF17151C, layer);
			return;
		}
		int[] strips = work.join()[deep ? 1 : 0];
		float s = f.w / Plan.WIDE;
		p.pose().pushPose();
		p.pose().translate(f.x, f.y, layer * p.gap() * p.scale());
		p.out().order(layer).submitCustomGeometry(p.pose(), RenderTypes.text(WHITE), (pose, buffer) -> {
			for (int i = 0; i < strips.length; i += 4) {
				int c = strips[i + 3];
				int color = 0xFF000000 | (int) ((c >> 16 & 255) * dim) << 16 | (int) ((c >> 8 & 255) * dim) << 8 | (int) ((c & 255) * dim);
				float x0 = strips[i] * s, y0 = strips[i + 1] * s, x1 = x0 + strips[i + 2] * s, y1 = y0 + s;
				buffer.addVertex(pose, x0, y0, 0).setColor(color).setUv(0.5F, 0.5F).setLight(LightCoordsUtil.FULL_BRIGHT);
				buffer.addVertex(pose, x0, y1, 0).setColor(color).setUv(0.5F, 0.5F).setLight(LightCoordsUtil.FULL_BRIGHT);
				buffer.addVertex(pose, x1, y1, 0).setColor(color).setUv(0.5F, 0.5F).setLight(LightCoordsUtil.FULL_BRIGHT);
				buffer.addVertex(pose, x1, y0, 0).setColor(color).setUv(0.5F, 0.5F).setLight(LightCoordsUtil.FULL_BRIGHT);
			}
		});
		p.pose().popPose();
	}
}
