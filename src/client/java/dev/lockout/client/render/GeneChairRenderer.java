package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.Style;
import dev.lockout.client.events.EventView;
import dev.lockout.client.events.GeneView;
import dev.lockout.client.events.Pen;
import dev.lockout.events.GeneChair;
import dev.lockout.events.GeneLab;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;

/** The chair of the gene doctor, with a lamp above it and a screen that knows more than the patient. */
public final class GeneChairRenderer extends EntityRenderer<GeneChair, GeneChairRenderer.State> {
	public static final class State extends EntityRenderState {
		float yaw, time, lamp, grows;
		int color;
	}

	private static final int LEATHER = 0x2FA39B, SEAM = 0x237F79, STEEL = 0xC4CCD4, DARK = 0x5C6672, WHITE = 0xF2F5F7;

	public GeneChairRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0.7F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(GeneChair chair, State s, float partial) {
		super.extractRenderState(chair, s, partial);
		s.yaw = chair.getYRot(partial);
		s.time = EventView.now();
		s.grows = Style.easeBack((chair.tickCount + partial) / 9);
		GeneView.Case c = GeneView.at(chair.getId());
		boolean works = c != null && c.phase() == GeneLab.WORKS, busy = c != null && c.phase() != GeneLab.WAITS;
		s.lamp = works ? 1 : busy ? 0.7F : 0.25F;
		s.color = works && c.gene() != null ? c.gene().color : 0x58F07C;
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		pose.pushPose();
		pose.rotate(Axis.YP.rotationDegrees(-s.yaw));
		float g = Math.max(0.05F, s.grows);
		pose.scale(g, g, g);
		out.submitCustomGeometry(pose, Pen.ink(), (p, buffer) -> chair(new Pen(p, buffer, s.lightCoords), s));
		pose.popPose();
		super.submit(s, pose, out, camera);
	}

	/** Y up, z to where the feet point, the doctor stands at minus x. */
	private static void chair(Pen p, State s) {
		p.box(-5.5F, 0, -7, 5.5F, 1, 6, DARK).box(-4.5F, 1, -6, 4.5F, 1.6F, 5, STEEL);
		p.box(-1.9F, 1.6F, -2.6F, 1.9F, 5, 1.6F, STEEL).box(-1.4F, 5, -2.1F, 1.4F, 7.4F, 1.1F, DARK);
		p.box(-5.2F, 7.2F, -5.4F, 5.2F, 8.2F, 4.4F, DARK).box(-5.4F, 8.1F, -5, 5.4F, 10, 4.2F, LEATHER);
		// Back and head.
		p.push().move(0, 12.2F, -1.3F).turn(-0.6F, 0, 0);
		p.box(-5, -2.6F, -4.9F, 5, 13, -4.2F, DARK).box(-5.2F, -2.8F, -4.3F, 5.2F, 12.6F, -2.2F, LEATHER);
		for (int i = 0; i < 4; i++) p.box(-5.3F, 0.6F + i * 3.2F, -2.5F, 5.3F, 0.95F + i * 3.2F, -2.1F, SEAM);
		p.box(-1, 12.4F, -5.2F, 1, 15, -4.6F, STEEL).box(-3.7F, 13.6F, -5.4F, 3.7F, 19.6F, -3.9F, LEATHER).box(-3.7F, 13.6F, -4, -2.8F, 19.2F, -3, SEAM).box(2.8F, 13.6F, -4, 3.7F, 19.2F, -3, SEAM);
		p.pop();
		// Under the legs.
		p.push().move(0, 12.2F, -1.3F).turn(-1.22F, 0, 0);
		p.box(-5, -13.6F, -4.8F, 5, -2.4F, -4.1F, DARK).box(-5.2F, -13.4F, -4.2F, 5.2F, -2.6F, -2.2F, LEATHER);
		for (int i = 0; i < 3; i++) p.box(-5.3F, -11 + i * 3, -2.5F, 5.3F, -10.65F + i * 3, -2.1F, SEAM);
		p.box(-5, -14.2F, -4.2F, 5, -13.2F, 0, DARK).pop();
		for (int i = -1; i <= 1; i += 2) p.box(i * 5.6F, 8.4F, -2, i * 6.6F, 14, -1, STEEL).box(i * 5.2F, 13.6F, -5.6F, i * 8.4F, 14.9F, 4.6F, LEATHER).box(i * 5.4F, 13, -5.2F, i * 8.2F, 13.7F, 4.2F, DARK);
		stand(p, s);
	}

	private static void stand(Pen p, State s) {
		p.box(10, 0, -12, 15, 0.8F, -7, DARK).box(12, 0.8F, -10, 13, 33, -9, STEEL);
		// The lamp hangs over the patient.
		float sway = 0.03F * Mth.sin(s.time * 0.05F);
		p.push().move(12.5F, 32.6F, -9.5F).turn(sway, 0, 0).box(-0.6F, -0.6F, -0.6F, 0.6F, 6, 0.6F, STEEL).move(0, 5.6F, 0);
		p.box(-11, -0.5F, -0.5F, 0.5F, 0.6F, 0.6F, STEEL).move(-11.6F, -0.6F, 0).turn(0.35F, 0, -0.12F);
		p.box(-4, -0.4F, -3, 4, 1, 3, WHITE).box(-3, -0.4F, -4, 3, 1, 4, WHITE).box(-1.4F, 0.9F, -1.4F, 1.4F, 2, 1.4F, DARK);
		int light = 0xFF000000 | Style.mix(0xFF6A7078, 0xFFFFF6D0, s.lamp);
		p.glow(true);
		for (int i = 0; i < 5; i++) {
			float a = i * Mth.TWO_PI / 4;
			p.cube(i == 4 ? 0 : Mth.cos(a) * 2.2F, -0.6F, i == 4 ? 0 : Mth.sin(a) * 2.2F, 1.5F, 0.5F, 1.5F, light);
		}
		p.glow(false).pop();
		// A tray with glasses.
		p.box(8.6F, 15.4F, -13, 15.6F, 16, -7.4F, STEEL);
		int[] juice = {0x58F07C, 0xF58BB8, 0x4FC3F0};
		for (int i = 0; i < 3; i++) {
			float x = 9.8F + i * 1.9F;
			p.box(x - 0.6F, 16, -8.8F, x + 0.6F, 18.4F, -7.6F, 0xDCEAF2).glow(true).box(x - 0.7F, 16, -8.9F, x + 0.7F, 17 + 0.3F * i, -7.5F, juice[i]).glow(false).box(x - 0.35F, 18.4F, -8.55F, x + 0.35F, 19, -7.85F, DARK);
		}
		// The screen looks at the doctor and shows what is being built in.
		p.push().move(12.5F, 25, -8.4F).turn(0, -0.55F, 0).box(-5, -3.6F, -0.6F, 5, 3.6F, 0.4F, DARK).glow(true).box(-4.4F, -3, 0.3F, 4.4F, 3, 0.55F, 0x0C2420);
		for (int i = 0; i < 15; i++) {
			float x = -4 + i * 0.57F, a = s.time * 0.09F + i * 0.55F, y = Mth.sin(a) * 1.9F;
			if (i % 2 == 0) p.box(x - 0.08F, -Math.abs(y), 0.5F, x + 0.08F, Math.abs(y), 0.62F, 0x2C6A58);
			p.cube(x, y, 0.65F, 0.5F, 0.5F, 0.25F, s.color).cube(x, -y, 0.65F, 0.5F, 0.5F, 0.25F, 0xE8F4F8);
		}
		p.glow(false).pop();
	}
}
