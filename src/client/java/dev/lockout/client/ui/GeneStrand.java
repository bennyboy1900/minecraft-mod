package dev.lockout.client.ui;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.Style;
import dev.lockout.client.events.Pen;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import org.joml.Vector2f;
import org.joml.Vector3f;

/** A real strand of DNA inside of a flat screen: two rows of balls that wind around each other, and steps between them. */
public final class GeneStrand extends PictureInPictureRenderer<GeneStrand.State> {
	/** @param nodes the steps with something on them, as colours, from top to bottom  @param chosen the one that shines, or -1 */
	public record State(float turn, int[] nodes, int chosen, float shine, float high, int x0, int y0, int x1, int y1, float scale, ScreenRectangle bounds) implements PictureInPictureRenderState {
		@Override
		public ScreenRectangle scissorArea() {
			return null;
		}
	}

	/** Everything in the units of the menu. */
	static final float RADIUS = 27, STEP = 6.2F, TWIST = 0.36F;
	private static final int[] BASES = {0xE8705C, 0x5CA8E8, 0xF0C850, 0x7CCB6A};

	public static void init() {
		PictureInPictureRendererRegistry.register(context -> new GeneStrand());
	}

	/** How many steps fit into a height. */
	static int steps(float high) {
		return (int) (high / STEP);
	}

	/** Which step an icon hangs on. */
	static int step(int node, int nodes, int steps) {
		return Math.round((node + 0.5F) * steps / nodes);
	}

	/** Where a step is at the moment, as an angle. 0 is to the right, a quarter further is in front. */
	static float angle(int step, float turn) {
		return turn + step * TWIST;
	}

	static void draw(GuiGraphicsExtractor g, float x, float y, float wide, float high, float turn, int[] nodes, int chosen, float shine) {
		Vector2f a = g.pose().transformPosition(x - wide / 2, y - high / 2, new Vector2f()), b = g.pose().transformPosition(x + wide / 2, y + high / 2, new Vector2f());
		int x0 = Math.round(a.x), y0 = Math.round(a.y), x1 = Math.round(b.x), y1 = Math.round(b.y);
		if (x1 - x0 < 2 || y1 - y0 < 2) return;
		g.guiRenderState.addPicturesInPictureState(new State(turn, nodes, chosen, shine, high, x0, y0, x1, y1, (y1 - y0) / high * 16, new ScreenRectangle(x0, y0, x1 - x0, y1 - y0)));
	}

	@Override
	public Class<State> getRenderStateClass() {
		return State.class;
	}

	@Override
	protected float getTranslateY(int height, int guiScale) {
		return height / 2F;
	}

	@Override
	protected void renderToTexture(State s, PoseStack pose, SubmitNodeCollector out) {
		Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
		out.submitCustomGeometry(pose, Pen.ink(), (p, buffer) -> strand(new Pen(p, buffer, LightCoordsUtil.FULL_BRIGHT), s));
	}

	private static void strand(Pen p, State s) {
		int steps = steps(s.high);
		int[] on = new int[steps];
		java.util.Arrays.fill(on, -1);
		for (int n = 0; n < s.nodes.length; n++) on[Math.min(steps - 1, step(n, s.nodes.length, steps))] = n;
		Vector3f[] before = null;
		for (int i = -2; i < steps + 2; i++) {
			float a = angle(i, s.turn), y = (i + 0.5F) * STEP - s.high / 2, r = RADIUS;
			Vector3f one = new Vector3f(Mth.cos(a) * r, y, -Mth.sin(a) * r), two = new Vector3f(-one.x, y, -one.z), middle = new Vector3f(0, y, 0);
			int node = i < 0 || i >= steps ? -1 : on[i];
			boolean lit = node >= 0 && node == s.chosen;
			int gold = 0xE8B23A, blue = 0x4CC4C0;
			if (before != null) {
				p.rod(before[0], one, 1.5F, gold);
				p.rod(before[1], two, 1.5F, blue);
			}
			p.ball(one.x, one.y, one.z, node >= 0 ? 3.1F + s.shine * (lit ? 1.2F : 0) : 2.5F, node >= 0 ? s.nodes[node] : gold);
			p.ball(two.x, two.y, two.z, 2.5F, blue);
			if (node >= 0) {
				int color = lit ? Style.mix(0xFF000000 | s.nodes[node], 0xFFFFFFFF, 0.35F * s.shine) : s.nodes[node];
				p.glow(lit).rod(one, two, 1.35F + (lit ? 0.7F * s.shine : 0), color).glow(false);
			} else {
				int pair = Math.floorMod(i * 7 + i / 3, 4);
				p.rod(one, middle, 0.95F, BASES[pair]);
				p.rod(middle, two, 0.95F, BASES[pair ^ 1]);
			}
			before = new Vector3f[]{one, two};
		}
	}

	@Override
	protected String getTextureLabel() {
		return "gene strand";
	}
}
