package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.Style;
import dev.lockout.events.Hero;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Set;

/** The own arms and legs in front of the own eyes, as soon as a hero does more with them than hold something. */
public final class HeroArms {
	private static final Set<String> KICKS = Set.of("spider_dive", "bat_melee_2", "spider_2", "spider_3", "spider_5", "flash_kick_l", "flash_kick_r", "bat_kick", "ant_2");
	private static final float[] FLY = HeroPose.full("ra -168 -4 2 0; la 20 0 -20 0"), SWING = HeroPose.full("ra -148 -10 6 6; la 10 0 -30 30"),
			GRAB = HeroPose.full("ra -100 0 0 0; la -60 0 0 60"), REST = HeroPose.full("ra 0 0 14 10; la 0 0 -14 10; rl 0 0 0 0; ll 0 0 0 0");
	private static final float[] JETS = HeroPose.full("ra 4 0 16 0; la 4 0 -16 0"), SOAR = HeroPose.full("ra -88 34 34 34; la -80 -34 -34 40");
	private static final Matrix4f[] HANDS = {new Matrix4f(), new Matrix4f()};
	/** Both hands on the rim of the cape, low enough to look over them. */
	private static final float[] HOLD = HeroPose.full("ra -46 34 0 14; la -46 -34 0 14");
	/** How each of them holds the hands when there is nothing in them. */
	private static final float[][] READY = {HeroPose.full("ra -46 -10 6 66; la -58 12 -6 60"), HeroPose.full("ra -34 -4 8 40; la -34 4 -8 40"), HeroPose.full("ra -44 -6 12 50; la -44 6 -12 50"),
			HeroPose.full("ra -34 -8 8 84; la -54 8 -8 78"), HeroPose.full("ra -50 -14 6 62; la -42 14 -6 66"), HeroPose.full("ra -34 -6 8 44; la -34 6 -8 44"),
			HeroPose.full("ra -46 -12 6 74; la -58 14 -6 70"), HeroPose.full("ra -50 -2 16 44; la -50 2 -16 44")};
	private static final Set<String> READY_MODES = Set.of("", "fly");
	private static final Matrix4f BASE = new Matrix4f();
	private static float drawn = -100, last, low;
	private static float[] shown = REST.clone();

	private HeroArms() {
	}

	/** Where the own hand is seen, in the world; or null while the game draws it. */
	static Vec3 hand(boolean left) {
		if (Math.abs(EventView.now() - drawn) > 1.5F) return null;
		Vector3f v = HANDS[left ? 1 : 0].transformPosition(new Vector3f(0, 1, 0));
		return new Vec3(v.x, v.y, v.z).add(Minecraft.getInstance().gameRenderer.mainCamera().position());
	}

	private static String did = "";
	private static float didSince;
	private static float[] before, seen;

	/** Nothing in the hands and nothing to do with them. */
	private static boolean free() {
		var player = Minecraft.getInstance().player;
		return player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty() && !player.isUsingItem();
	}

	/** Where a hand or a foot was at another moment of the clip, for the trail behind it. Two points: the end and a piece further up. */
	static Vec3[] tip(HeroPose.Clip clip, HeroView.Figure f, float age, int limb) {
		if (Math.abs(EventView.now() - drawn) > 1.5F) return null;
		float[] p = shown.clone();
		clip.apply(age, 1, p);
		p[HeroPose.TO] *= 0.35F;
		p[HeroPose.TO + 1] *= 0.55F;
		HeroBody.Rig rig = HeroBody.rig(p, f.hero.ordinal(), 0, 0);
		if (limb > 1 && !KICKS.contains(f.act)) return null;
		Matrix4f m = new Matrix4f(BASE).translate(0, limb > 1 ? -8 / 16F : 0, 0).scale(1 / 16F).mul(limb > 1 ? rig.foot(limb == 3) : rig.hand(limb == 1));
		Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
		Vector3f a = m.transformPosition(new Vector3f(0, 1, 0)), b = m.transformPosition(new Vector3f(0, -6, 0));
		return new Vec3[]{new Vec3(a.x, a.y, a.z).add(camera), new Vec3(b.x, b.y, b.z).add(camera)};
	}

	/** @return true if the hands of the game are not needed */
	public static boolean draw(PoseStack pose, SubmitNodeCollector out, int light) {
		HeroView.Figure f = HeroView.own();
		float now = EventView.now();
		if (f == null || !f.awake(now)) return false;
		if (f.slimy(now) || f.swarms(now)) return true;
		boolean acts = now < f.actSince + f.actTicks;
		HeroPose.Clip clip = acts ? HeroPose.clip(f.act) : null;
		float[] base = REST.clone();
		boolean own = true;
		switch (f.mode) {
			case "fly_fast" -> {
				base = f.is(Hero.SUPERMAN) ? FLY.clone() : JETS.clone();
			}
			case "swing" -> base = HeroMotion.left(f) ? HeroPose.mirror(SWING) : SWING.clone();
			case "soar" -> base = SOAR.clone();
			case "glide" -> base = HOLD.clone();
			case "climb", "ceil" -> {
				base = GRAB.clone();
				float s = Mth.sin(f.phase);
				base[HeroPose.RA] = -104 - 26 * s;
				base[HeroPose.LA] = -104 + 26 * s;
				base[HeroPose.RE] = base[HeroPose.LE] = 14;
			}
			default -> {
				own = free();
				base = READY[f.hero.ordinal()].clone();
				float s = Mth.sin(f.phase), c = Math.abs(Mth.cos(f.phase)), k = f.moves * (0.4F + 0.6F * f.hurry), breath = Mth.sin(now * 0.09F);
				base[HeroPose.RA] += breath * 1.6F + 13 * s * k + 6 * c * k;
				base[HeroPose.LA] += breath * 1.6F - 13 * s * k + 6 * c * k;
				if (!f.ground && f.air > 3) {
					base[HeroPose.RA] += 14 + Math.clamp((float) f.way.y * -30, -16, 12);
					base[HeroPose.LA] += 14 + Math.clamp((float) f.way.y * -30, -16, 12);
					base[HeroPose.RA + 2] += 12;
					base[HeroPose.LA + 2] -= 12;
				}
			}
		}
		float dt = Math.clamp((now - last) / 20, 0, 0.2F);
		last = now;
		HeroPose.mix(shown, base, 1 - (float) Math.exp(-dt * 13));
		// Hands that do nothing stay at the edge of the picture and do not hide what is in front of them.
		boolean idle = clip == null && READY_MODES.contains(f.mode) || acts && f.actTicks - f.age(now) < 3;
		low += ((idle ? 1 : (clip == null || !KICKS.contains(f.act)) && f.mode.equals("swing") ? 1.9F : clip == null && (f.mode.equals("soar") || f.mode.equals("climb") || f.mode.equals("ceil")) ? 1.3F : 0) - low) * (1 - (float) Math.exp(-dt * (idle ? 9 : 34)));
		if (!own && clip == null) return false;
		if (acts && !f.act.equals(did) || acts && f.actSince != didSince) {
			did = f.act;
			didSince = f.actSince;
			before = seen;
		}
		float[] p = shown.clone();
		if (clip != null) {
			float age = f.age(now), strong = Math.clamp((f.actTicks - age) / 3.5F, 0, 1);
			if (f.act.startsWith("flurry")) HeroView.flurry(p, now, 0);
			else clip.apply(age, Style.easeInOut(strong), p);
			// Goes on from wherever the hands were.
			if (before != null && age < 2.2F && !f.act.startsWith("flurry")) HeroPose.mix(p, before, 1 - Style.easeInOut((age + 0.3F) / 2.5F));
		}
		seen = p.clone();
		// The body itself is not in the picture, only what it does with the arms. They are held a little closer to the eyes.
		p[HeroPose.TO] *= 0.35F;
		p[HeroPose.TO + 1] *= 0.55F;
		if (now < f.stopSince + f.stopTicks) p[HeroPose.RA] += Mth.sin(now * 12) * 1.5F;
		HeroBody.Rig rig = HeroBody.rig(p, f.hero.ordinal(), 0, 0);
		boolean kick = KICKS.contains(f.act) && acts;
		pose.pushPose();
		pose.scale(-1, -1, 1);
		pose.translate(0, (3.4F + 2.7F * low) / 16, (-8.5F - 1.2F * low) / 16);
		drawn = now;
		BASE.set(pose.last().pose());
		for (int i = 0; i < 2; i++) HANDS[i].set(pose.last().pose()).scale(1 / 16F).mul(rig.hand(i == 1));
		var paint = new HeroBody.Paint(RenderTypes.entityCutout(HeroView.texture(f.hero)), false, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, 0, f.is(Hero.VENOM) ? 0.16F : 0, now, true, HeroBody.ARMS);
		HeroBody.draw(pose, out, 0, rig, paint);
		if (acts && f.act.startsWith("flurry")) for (int i = 1; i <= 4; i++) {
			float[] q = p.clone();
			HeroView.flurry(q, now, i * 0.62F);
			q[HeroPose.TO] = p[HeroPose.TO];
			q[HeroPose.TO + 1] *= 0.55F;
			HeroBody.draw(pose, out, 1 + i, HeroBody.rig(q, f.hero.ordinal(), 0, 0), new HeroBody.Paint(RenderTypes.entityTranslucent(HeroView.texture(f.hero)), false, light, OverlayTexture.NO_OVERLAY, 0xFFFFFF | (150 - i * 26) << 24, 0, 0, now, false, HeroBody.ARMS));
		}
		HeroProps.hands(f, rig, pose, out, light, now);
		if (kick) {
			pose.translate(0, -8 / 16F, 0);
			HeroBody.draw(pose, out, 0, rig, new HeroBody.Paint(paint.type(), false, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, 0, 0, now, true, HeroBody.LEGS));
		}
		pose.popPose();
		return true;
	}
}
